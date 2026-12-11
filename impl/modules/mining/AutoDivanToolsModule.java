package com.notmeower.client.impl.modules.mining;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.WorldWarps;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.hollows.CrystalBarrier;
import com.notmeower.client.impl.hollows.DivanStash;
import com.notmeower.client.impl.hollows.DivanTreasure;
import com.notmeower.client.impl.hollows.DivanTreasure.Mines;
import com.notmeower.client.impl.modules.dungeons.PuzzleHand;
import com.notmeower.client.impl.modules.mining.AutoDivanToolsModule.Plan;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.mixin.AccessorGui;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.CollisionContext;

public class AutoDivanToolsModule extends Module {
   public static AutoDivanToolsModule I;
   static final String DETECTOR = "DWARVEN_METAL_DETECTOR";
   static final String[] TOOLS = new String[]{"DWARVEN_LAPIS_SWORD", "DWARVEN_EMERALD_HAMMER", "DWARVEN_GOLD_HAMMER", "DWARVEN_DIAMOND_AXE"};
   private static final long SEARCH_EVERY_MS = 3000L;
   private static final int FRESH_READINGS = 2;
   private static final int STILL_TICKS = 4;
   private static final int NEAR = 3;
   private static final int CLICK_EVERY = 4;
   private static final int CHEST_WAIT_TICKS = 100;
   private final PuzzleHand hand = new PuzzleHand("divan", "divan");
   private Mines mines;
   private long searchedAt;
   private List<BlockPos> stands = List.of();
   private final Set<BlockPos> claimed = new HashSet();
   private AutoDivanToolsModule.Phase phase = AutoDivanToolsModule.Phase.READ;
   private BlockPos moveTo;
   private AutoDivanToolsModule.Phase after = AutoDivanToolsModule.Phase.READ;
   private BlockPos target;
   private List<BlockPos> narrowed;
   private Vec3 lastFeet;
   private int stillTicks;
   private int lastBarTime;
   private int freshReadings;
   private int claimTicks;
   private int sinceClick;
   private BlockPos clickedChest;
   private int chestClicks;
   private static final int CLICKS_BEFORE_OTHER = 2;
   private String waitingFor;
   private int claims;
   private final ModeSetting pathfinder = this.register(
      new ModeSetting("Pathfinder", "Default", "Default", "Advanced Test")
         .describe("How it etherwarps between spots. Advanced Test uses the .ew command's route finder.")
   );
   private final ActionSetting pickStorage = this.register(
      new ActionSetting("Divan Tool Storage", "Choose", DivanStash::survey)
         .describe(
            "Pick the ender chest pages and backpacks Auto Nucleus takes Mines of Divan tools from before the Jade run. The same list as Auto Nucleus's."
         )
   );
   private final BooleanSetting depositTools = this.register(
      new BooleanSetting("Deposit Tools", false)
         .describe(
            "Once all four tools are found, puts them in your Divan Tool Storage pages and digs up another set. Auto Nucleus takes them from there for the Jade crystal."
         )
   );
   private boolean deposited;
   private static final int MAX_EW_TRIPS = 3;
   private int ewTrips;
   private static final int MAX_ESCAPES = 2;
   private int escapes;
   private boolean escaping;
   private BlockPos stuckOn;
   private long stuckAt;
   private static final long STUCK_RETRY_MS = 10000L;
   private final Set<BlockPos> badStands = new HashSet();
   private static final int MAX_REPLANS = 4;
   private static final double HOP_REACH = 30.0;
   private static final int KEEP_PER_STEP = 8;
   private static final int TEST_PER_STEP = 40;
   private static final int LOOK_PER_STEP = 600;
   private static final int SEEN_PER_STEP = 40;
   private static final int PLAN_BUDGET = 2500;
   private List<BlockPos> route;
   private BlockPos routeFrom;
   private int landingsAtSend;
   private int replans;
   private final Set<Long> badHops = new HashSet();
   private final Map<Long, Boolean> hops = new HashMap();
   private static final int AIMS_PER_TICK = 16;
   private Plan planning;
   private static final int RISE = 24;
   private static final int DUG_OUT = 3;
   private static int floorY;
   private static final int HEADROOM = 4;
   private static final double CLICK_REACH = 4.0;

   public AutoDivanToolsModule() {
      super("Auto Divan Tools", "Finds and digs up Mines of Divan treasures until you have all four Scavenged tools", Category.MINING, -1);
      I = this;
      DivanStash.install();
   }

   public int claims() {
      return this.claims;
   }

   @Override
   protected void onEnable() {
      this.claims = 0;
      this.reset(true);
   }

   @Override
   protected void onDisable() {
      this.reset(true);
   }

   private void reset(boolean lobby) {
      this.hand.reset();
      if (WorldWarps.running()) {
         WorldWarps.stop();
      }

      if (lobby) {
         floorY = 0;
         this.mines = null;
         this.searchedAt = 0L;
         this.stands = List.of();
         this.claimed.clear();
         this.badHops.clear();
         this.badStands.clear();
         this.hops.clear();
         this.stuckOn = null;
      }

      this.phase = AutoDivanToolsModule.Phase.READ;
      this.moveTo = null;
      this.target = null;
      this.narrowed = null;
      this.stillTicks = 0;
      this.freshReadings = 0;
      this.claimTicks = 0;
      this.waitingFor = null;
   }

   @EventHandler
   private void onWorldChange(WorldEvent event) {
      this.reset(true);
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         String text = event.getMessage().replaceAll("§.", "");
         if (text.startsWith("You found ") && text.contains("with your Metal Detector!")) {
            BlockPos done = this.target;
            this.claims++;
            if (done != null) {
               this.claimed.add(done);
            }

            Logger.info("divan: claimed " + (done == null ? "?" : done.toShortString()) + " — " + text);
            this.phase = AutoDivanToolsModule.Phase.READ;
            this.target = null;
            this.narrowed = null;
            this.stuckOn = null;
            this.freshReadings = 0;
         }
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      ClientLevel level = minecraft.level;
      if (self != null && level != null && minecraft.gameMode != null && LocationUtils.isCurrentArea(Island.CRYSTAL_HOLLOWS)) {
         PuzzleHand.pumpWarps();
         this.trackStill(self);
         if (minecraft.screen == null || minecraft.screen instanceof ChatScreen) {
            if (!DivanStash.fetching()) {
               if (hasAllTools(self) && this.depositTools.get() && !DivanStash.digging()) {
                  if (DivanStash.parse(AutoNucleusModule.divanPages()).isEmpty()) {
                     Chat.warn("Auto Divan Tools: Deposit Tools has nowhere to put them. Pick pages under Divan Tool Storage.");
                     this.setEnabled(false);
                  } else if (this.deposited) {
                     Chat.warn("Auto Divan Tools: your tool pages are full, so it stopped with all four in your inventory.");
                     this.setEnabled(false);
                  } else {
                     this.deposited = true;
                     Chat.send("Auto Divan Tools: got all four tools, putting them away and digging another set.");
                     DivanStash.startToolDeposit(Set.of(TOOLS), () -> this.reset(false));
                  }
               } else if (hasAllTools(self)) {
                  Chat.success("Auto Divan Tools: you have all four Scavenged tools.");
                  this.setEnabled(false);
               } else {
                  this.deposited = false;
                  if (this.mines == null && !this.findMines(level, self)) {
                     this.waitFor("Auto Divan Tools: go into the Mines of Divan.");
                  } else {
                     Integer detector = Hotbar.slotOfId(self, "DWARVEN_METAL_DETECTOR");
                     if (detector == null) {
                        this.waitFor("Auto Divan Tools needs a Metal Detector in your hotbar.");
                     } else if (EtherwarpHandler.wandSlot(self) == null) {
                        this.waitFor("Auto Divan Tools needs an etherwarp item (Aspect of the Void) in your hotbar.");
                     } else if (!this.mines.inside(self.getX(), self.getZ())) {
                        this.waitFor("Auto Divan Tools: stand inside the Mines of Divan.");
                     } else {
                        switch (this.phase) {
                           case READ:
                              this.read(minecraft, level, self, detector);
                              break;
                           case MOVE:
                              this.move(level, self);
                              break;
                           case CLAIM:
                              this.claim(minecraft, level, self);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void read(Minecraft minecraft, ClientLevel level, LocalPlayer self, int detector) {
      if (self.getInventory().getSelectedSlot() != detector) {
         self.getInventory().setSelectedSlot(detector);
         this.freshReadings = 0;
      } else if (!this.hand.warping() || this.hand.finished(self)) {
         if (this.stillTicks >= 4 && PuzzleHand.settled(level, self) && this.freshReadings >= 2) {
            double reading = barReading(minecraft);
            if (!(reading < 0.0)) {
               Vec3 feet = self.position();
               if (this.stuckOn != null && Math.abs(DivanTreasure.shown(feet, this.stuckOn) - reading) < 0.05) {
                  this.freshReadings = 0;
                  if (System.currentTimeMillis() - this.stuckAt < 10000L) {
                     this.waitFor("Auto Divan Tools can't find a way to this treasure yet; trying again shortly.");
                  } else {
                     this.badStands.clear();
                     this.target = this.stuckOn;
                     this.stuckOn = null;
                     BlockPos stand = this.standNear(level, this.target);
                     if (stand != null) {
                        this.go(stand, AutoDivanToolsModule.Phase.CLAIM);
                     } else {
                        this.stuckOn = this.target;
                        this.stuckAt = System.currentTimeMillis();
                     }
                  }
               } else {
                  this.stuckOn = null;
                  List<BlockPos> found = DivanTreasure.candidates(this.mines.spots(), this.claimed, feet, reading);
                  if (this.narrowed != null) {
                     found.retainAll(this.narrowed);
                  }

                  if (found.isEmpty() && !this.claimed.isEmpty()) {
                     List<BlockPos> again = DivanTreasure.candidates(this.mines.spots(), Set.of(), feet, reading);
                     again.retainAll(this.claimed);
                     if (this.narrowed != null) {
                        again.retainAll(this.narrowed);
                     }

                     if (!again.isEmpty()) {
                        Logger.info("divan: the reading is a claimed place again: " + shortList(again));
                        this.claimed.removeAll(again);
                        found = again;
                     }
                  }

                  Logger.info(
                     "divan: read "
                        + reading
                        + "m at "
                        + String.format("%.2f %.2f %.2f", feet.x, feet.y, feet.z)
                        + " -> "
                        + found.size()
                        + " place(s)"
                        + (found.size() <= 4 ? " " + shortList(found) : "")
                  );
                  this.freshReadings = 0;
                  if (found.size() == 1) {
                     this.target = (BlockPos)found.getFirst();
                     this.narrowed = null;
                     BlockPos stand = this.standNear(level, this.target);
                     if (stand == null) {
                        Logger.warn("divan: no floor to stand on near " + this.target.toShortString() + ", ruling it out");
                        this.claimed.add(this.target);
                     } else {
                        this.go(stand, AutoDivanToolsModule.Phase.CLAIM);
                     }
                  } else if (found.isEmpty()) {
                     this.narrowed = null;
                     BlockPos elsewhere = this.farStand(self);
                     if (elsewhere != null) {
                        this.go(elsewhere, AutoDivanToolsModule.Phase.READ);
                     }
                  } else {
                     this.narrowed = found;
                     BlockPos split = this.separatingStand(level, self, found);
                     if (split == null) {
                        Logger.warn("divan: nowhere in reach tells " + found.size() + " places apart; trying the nearest");
                        this.target = nearest(self, found);
                        this.narrowed = null;
                        BlockPos stand = this.standNear(level, this.target);
                        if (stand != null) {
                           this.go(stand, AutoDivanToolsModule.Phase.CLAIM);
                        }
                     } else {
                        this.go(split, AutoDivanToolsModule.Phase.READ);
                     }
                  }
               }
            }
         }
      }
   }

   private void go(BlockPos stand, AutoDivanToolsModule.Phase next) {
      this.moveTo = stand;
      this.after = next;
      this.phase = AutoDivanToolsModule.Phase.MOVE;
      this.hand.reset();
      this.route = null;
      this.planning = null;
      this.replans = 0;
      this.escapes = 0;
      this.ewTrips = 0;
      Logger.info(
         "divan: going to "
            + stand.toShortString()
            + " to "
            + (next == AutoDivanToolsModule.Phase.CLAIM ? "claim " + this.target.toShortString() : "read again")
      );
   }

   private void move(ClientLevel level, LocalPlayer self) {
      BlockPos on = PuzzleHand.standingOn(self);
      if (!this.hand.warping() || this.hand.finished(self)) {
         if (on.equals(this.moveTo) && PuzzleHand.settled(level, self)) {
            this.hand.arrived();
            this.route = null;
            this.phase = this.after;
            this.claimTicks = 0;
            this.sinceClick = 0;
            this.clickedChest = null;
            this.freshReadings = 0;
         } else if (PuzzleHand.settled(level, self)) {
            if (this.pathfinder.is("Advanced Test")) {
               this.moveByEw(level, self, on);
            } else {
               if (this.route != null && this.escaping && on.equals(this.route.getLast())) {
                  this.route = null;
                  this.escaping = false;
                  this.hand.reset();
               }

               if (this.route != null) {
                  this.escaping = false;
                  int landed = Math.max(0, Math.min(this.route.size(), EtherwarpHandler.landings() - this.landingsAtSend));
                  int missedAt = Math.min(landed, this.route.size()) - (landed == this.route.size() ? 1 : 0);
                  BlockPos from = missedAt == 0 ? this.routeFrom : (BlockPos)this.route.get(missedAt - 1);
                  BlockPos missed = (BlockPos)this.route.get(missedAt);
                  this.badHops.add(hopKey(from, missed));
                  Logger.info(
                     "divan: the hop "
                        + from.toShortString()
                        + " -> "
                        + missed.toShortString()
                        + " landed at "
                        + on.toShortString()
                        + "; not planning it again"
                  );
                  this.route = null;
                  this.hand.reset();
                  if (++this.replans > 4) {
                     this.unreachable(level, self);
                     return;
                  }
               }

               if (this.planning == null || !this.planning.from.equals(on) || !this.planning.goal.equals(this.moveTo)) {
                  this.planning = new Plan(this, on, this.moveTo);
               }

               long started = System.nanoTime();
               boolean done = this.planning.step(level, 16);
               this.planning.nanos = this.planning.nanos + (System.nanoTime() - started);
               if (done) {
                  List<BlockPos> planned = this.planning.result;
                  Logger.info(
                     "divan: planned over "
                        + this.planning.ticks
                        + " tick(s), "
                        + this.planning.nanos / 1000000L
                        + " ms in all, "
                        + (2500 - this.planning.budget)
                        + " aims, "
                        + (planned == null ? "no way" : planned.size() + " hop(s)")
                  );
                  this.planning = null;
                  if (planned == null) {
                     Logger.warn("divan: no way onto " + this.moveTo.toShortString() + " from " + on.toShortString());
                     BlockPos out = this.escapes < 2 ? this.escape(level, on) : null;
                     if (out != null && this.hand.warpAlong(level, self, on, List.of(out))) {
                        this.escapes++;
                        this.escaping = true;
                        this.route = List.of(out);
                        this.routeFrom = on;
                        this.landingsAtSend = EtherwarpHandler.landings();
                        Logger.info("divan: out of " + on.toShortString() + " to " + out.toShortString() + " to plan again");
                     } else {
                        this.stuck();
                     }
                  } else {
                     int before = EtherwarpHandler.landings();
                     if (this.hand.warpAlong(level, self, on, planned)) {
                        this.route = planned;
                        this.routeFrom = on;
                        this.landingsAtSend = before;
                        Logger.info("divan: " + planned.size() + " hop(s) " + shortList(planned));
                     }
                  }
               }
            }
         }
      }
   }

   private void moveByEw(ClientLevel level, LocalPlayer self, BlockPos on) {
      if (!WorldWarps.running()) {
         if (this.ewTrips > 0) {
            Logger.info("divan: .ew trip " + this.ewTrips + " to " + this.moveTo.toShortString() + " ended at " + on.toShortString());
         }

         if (this.ewTrips >= 3) {
            this.stuck();
         } else {
            String refused = WorldWarps.start(this.moveTo, WorldWarps::show);
            if (refused != null) {
               Logger.warn("divan: .ew refused " + this.moveTo.toShortString() + ": " + refused);
               this.stuck();
            } else {
               this.ewTrips++;
               Logger.info("divan: .ew to " + this.moveTo.toShortString());
            }
         }
      }
   }

   private void stuck() {
      this.hand.reset();
      this.route = null;
      if (this.target != null && this.after == AutoDivanToolsModule.Phase.CLAIM) {
         Logger.warn("divan: no way to " + this.target.toShortString() + " yet; waiting");
         this.stuckOn = this.target;
         this.stuckAt = System.currentTimeMillis();
         this.target = null;
      }

      this.phase = AutoDivanToolsModule.Phase.READ;
   }

   private BlockPos escape(ClientLevel level, BlockPos from) {
      BlockPos best = null;
      double bestDistance = Double.MAX_VALUE;
      int tested = 0;
      List<BlockPos> sorted = new ArrayList(this.stands);
      sorted.sort(Comparator.comparingDouble(standx -> standx.distSqr(this.moveTo)));

      for (BlockPos stand : sorted) {
         double away = stand.distSqr(from);
         if (!(away < 9.0) && !(away > 900.0) && sees(level, from, stand)) {
            if (tested++ > 40) {
               break;
            }

            if (PuzzleHand.hopTo(level, from, stand) != null) {
               best = stand;
               break;
            }
         }
      }

      return best;
   }

   private void unreachable(ClientLevel level, LocalPlayer self) {
      this.badStands.add(this.moveTo);
      this.hand.reset();
      this.route = null;
      if (this.after == AutoDivanToolsModule.Phase.CLAIM && this.target != null) {
         BlockPos other = this.standNear(level, this.target);
         if (other != null) {
            Logger.info("divan: cannot get onto " + this.moveTo.toShortString() + "; claiming from " + other.toShortString() + " instead");
            this.go(other, AutoDivanToolsModule.Phase.CLAIM);
            return;
         }

         Logger.warn("divan: nowhere beside " + this.target.toShortString() + " can be got onto from here; waiting");
         this.stuckOn = this.target;
         this.stuckAt = System.currentTimeMillis();
         this.target = null;
      }

      this.phase = AutoDivanToolsModule.Phase.READ;
   }

   private static boolean sees(ClientLevel level, BlockPos from, BlockPos to) {
      Vec3 eye = PuzzleHand.feetOn(from).add(0.0, 1.27, 0.0);
      Vec3 top = new Vec3(to.getX() + 0.5, to.getY() + 0.99, to.getZ() + 0.5);
      BlockHitResult hit = level.clip(new ClipContext(eye, top, Block.COLLIDER, Fluid.NONE, CollisionContext.empty()));
      return hit.getType() == Type.MISS || hit.getBlockPos().equals(to);
   }

   private static long hopKey(BlockPos from, BlockPos to) {
      return from.asLong() * 31L + to.asLong();
   }

   private boolean hop(ClientLevel level, BlockPos from, BlockPos to, int[] budget) {
      long key = hopKey(from, to);
      if (this.badHops.contains(key)) {
         return false;
      } else {
         Boolean known = (Boolean)this.hops.get(key);
         if (known != null) {
            return known;
         } else {
            budget[0]--;
            boolean can = PuzzleHand.hopTo(level, from, to) != null;
            this.hops.put(key, can);
            return can;
         }
      }
   }

   private void claim(Minecraft minecraft, ClientLevel level, LocalPlayer self) {
      this.claimTicks++;
      BlockPos chest = chestNear(level, this.target);
      if (chest == null) {
         if (this.claimTicks > 100) {
            Logger.warn("divan: no chest appeared at " + this.target.toShortString() + ", reading again");
            this.phase = AutoDivanToolsModule.Phase.READ;
            this.target = null;
         }
      } else {
         EtherwarpHandler.standUpNow();
         if (!self.isShiftKeyDown()) {
            if (++this.sinceClick >= 4) {
               boolean hollow = level.getBlockState(chest.below()).getCollisionShape(level, chest.below()).isEmpty();
               if (!chest.equals(this.clickedChest)) {
                  this.clickedChest = chest.immutable();
                  this.chestClicks = 0;
               }

               if (this.chestClicks >= 2) {
                  if (this.chestClicks == 2) {
                     Logger.info(
                        "divan: 2 " + (hollow ? "left" : "right") + " clicks did not open the chest at " + chest.toShortString() + ", trying the other click"
                     );
                  }

                  hollow = !hollow;
               }

               boolean clicked = hollow ? CrystalBarrier.punch(minecraft, self, level, chest, "divan") : this.hand.click(minecraft, self, chest, 4.5);
               if (clicked) {
                  this.sinceClick = 0;
                  this.chestClicks++;
                  Logger.info("divan: " + (hollow ? "left" : "right") + " clicked the chest at " + chest.toShortString());
               }
            }
         }
      }
   }

   private static BlockPos chestNear(ClientLevel level, BlockPos spot) {
      BlockPos best = null;
      double bestDistance = Double.MAX_VALUE;

      for (BlockPos at : BlockPos.betweenClosed(spot.offset(-3, -3, -3), spot.offset(3, 3, 3))) {
         BlockState state = level.getBlockState(at);
         if (state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST)) {
            double distance = at.distSqr(spot);
            if (distance < bestDistance) {
               bestDistance = distance;
               best = at.immutable();
            }
         }
      }

      return best;
   }

   private boolean findMines(ClientLevel level, LocalPlayer self) {
      long now = System.currentTimeMillis();
      if (now - this.searchedAt < 3000L) {
         return false;
      } else {
         this.searchedAt = now;
         this.mines = DivanTreasure.find(level, self.blockPosition());
         if (this.mines == null) {
            return false;
         } else {
            this.stands = floorStands(level, this.mines);
            Logger.info(
               "divan: mines found, anchor="
                  + this.mines.anchor().toShortString()
                  + " crystal="
                  + String.format("%.1f %.1f %.1f", this.mines.crystal().x, this.mines.crystal().y, this.mines.crystal().z)
                  + " stands="
                  + this.stands.size()
            );
            return true;
         }
      }
   }

   private static List<BlockPos> floorStands(ClientLevel level, Mines mines) {
      int low = mines.spots().stream().mapToInt(Vec3i::getY).min().orElse(mines.anchor().getY() - 40) - 1;
      List<BlockPos> found = new ArrayList();
      Map<Integer, Integer> heights = new HashMap();

      for (double dx = -40.0; dx <= 50.0; dx += 2.0) {
         for (double dz = -47.0; dz <= 43.0; dz += 2.0) {
            int x = (int)Math.floor(mines.crystal().x + dx);
            int z = (int)Math.floor(mines.crystal().z + dz);
            BlockPos stand = floorAt(level, x, low, z, low + 12);
            if (stand != null) {
               found.add(stand);
               heights.merge(stand.getY(), 1, Integer::sum);
            }
         }
      }

      int floor = (Integer)heights.entrySet().stream().max(Map$Entry.comparingByValue()).map(Map$Entry::getKey).orElse(low);
      floorY = floor;
      List<BlockPos> out = new ArrayList();

      for (BlockPos column : found) {
         boolean floorKept = false;

         for (int y = floor + 24; y >= floor - 3; y--) {
            BlockPos at = new BlockPos(column.getX(), y, column.getZ());
            if (standable(level, at) && open(level, at)) {
               out.add(at);
               floorKept |= y <= floor;
            }
         }

         if (!floorKept) {
            BlockPos dug = openStand(level, column.getX(), column.getZ(), floor);
            if (dug != null) {
               out.add(dug);
            }
         }
      }

      return out;
   }

   private static BlockPos openStand(ClientLevel level, int x, int z, int floor) {
      for (int y = floor; y >= floor - 3; y--) {
         BlockPos at = new BlockPos(x, y, z);
         if (standable(level, at) && open(level, at)) {
            return at;
         }
      }

      return null;
   }

   private static boolean open(ClientLevel level, BlockPos stand) {
      for (int up = 1; up <= 4; up++) {
         BlockPos at = stand.above(up);
         if (!level.getBlockState(at).getCollisionShape(level, at).isEmpty()) {
            return false;
         }
      }

      return true;
   }

   private static BlockPos floorAt(ClientLevel level, int x, int fromY, int z, int toY) {
      for (int y = fromY; y <= toY; y++) {
         BlockPos at = new BlockPos(x, y, z);
         if (standable(level, at)) {
            return at;
         }
      }

      return null;
   }

   private static boolean standable(ClientLevel level, BlockPos at) {
      return !level.getBlockState(at).getCollisionShape(level, at).isEmpty()
         && level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()
         && level.getBlockState(at.above(2)).getCollisionShape(level, at.above(2)).isEmpty();
   }

   private BlockPos standNear(ClientLevel level, BlockPos spot) {
      int chestY = spot.getY() + 1;
      return this.besideAt(level, spot, chestY + 1, chestY - 3);
   }

   private static boolean seesLid(ClientLevel level, Vec3 eye, BlockPos spot) {
      BlockPos chestAt = spot.above();
      Vec3 lid = new Vec3(chestAt.getX() + 0.5, chestAt.getY() + 0.825, chestAt.getZ() + 0.5);
      BlockHitResult hit = level.clip(new ClipContext(eye, lid, Block.COLLIDER, Fluid.NONE, CollisionContext.empty()));
      return hit.getType() == Type.MISS || hit.getBlockPos().equals(chestAt);
   }

   private static double score(BlockPos stand, BlockPos spot) {
      int dx = stand.getX() - spot.getX();
      int dz = stand.getZ() - spot.getZ();
      int up = stand.getY() - (spot.getY() + 1);
      return dx * dx + dz * dz + (up > 0 ? 6.0 * up * up : 0.5 * up * up);
   }

   private BlockPos besideAt(ClientLevel level, BlockPos spot, int highY, int lowY) {
      Vec3 chest = Vec3.atCenterOf(spot.above());
      BlockPos best = null;
      double bestDistance = Double.MAX_VALUE;
      int bad = 0;
      int far = 0;
      int hidden = 0;

      for (int dx = -3; dx <= 3; dx++) {
         for (int dz = -3; dz <= 3; dz++) {
            if (dx != 0 || dz != 0) {
               for (int y = highY; y >= lowY; y--) {
                  BlockPos stand = new BlockPos(spot.getX() + dx, y, spot.getZ() + dz);
                  if (standable(level, stand) && open(level, stand) && this.mines.inside(stand.getX() + 0.5, stand.getZ() + 0.5)) {
                     Vec3 eye = PuzzleHand.feetOn(stand).add(0.0, 1.62, 0.0);
                     double distance = eye.distanceToSqr(chest);
                     if (this.badStands.contains(stand)) {
                        bad++;
                     } else if (distance > 16.0) {
                        far++;
                     } else if (!seesLid(level, eye, spot)) {
                        hidden++;
                     } else if (score(stand, spot) < bestDistance) {
                        bestDistance = score(stand, spot);
                        best = stand;
                     }
                     break;
                  }
               }
            }
         }
      }

      if (best == null) {
         Logger.info(
            "divan: no stand beside "
               + spot.toShortString()
               + " at y "
               + lowY
               + ".."
               + highY
               + " (struck off "
               + bad
               + ", out of reach "
               + far
               + ", no line to the lid "
               + hidden
               + ")"
         );
      }

      return best;
   }

   private BlockPos separatingStand(ClientLevel level, LocalPlayer self, List<BlockPos> places) {
      BlockPos on = PuzzleHand.standingOn(self);
      BlockPos best = null;
      double bestDistance = Double.MAX_VALUE;

      for (BlockPos stand : this.stands) {
         double distance = stand.distSqr(on);
         if (!(distance < 4.0)
            && !(distance >= bestDistance)
            && DivanTreasure.separates(PuzzleHand.feetOn(stand), places)
            && PuzzleHand.hopTo(level, on, stand, true) != null) {
            bestDistance = distance;
            best = stand;
         }
      }

      return best;
   }

   private BlockPos farStand(LocalPlayer self) {
      BlockPos on = PuzzleHand.standingOn(self);

      for (BlockPos stand : this.stands) {
         if (stand.distSqr(on) >= 100.0 && stand.distSqr(on) <= 900.0) {
            return stand;
         }
      }

      return this.stands.isEmpty() ? null : (BlockPos)this.stands.getFirst();
   }

   private void trackStill(LocalPlayer self) {
      Vec3 feet = self.position();
      if (this.lastFeet != null && feet.distanceToSqr(this.lastFeet) < 1.0E-6) {
         this.stillTicks++;
      } else {
         this.stillTicks = 0;
         this.freshReadings = 0;
      }

      this.lastFeet = feet;
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.gui instanceof AccessorGui gui) {
         int time = gui.ashfall$getOverlayMessageTime();
         if (time > this.lastBarTime && this.stillTicks >= 4) {
            this.freshReadings++;
         }

         this.lastBarTime = time;
      }
   }

   private static double barReading(Minecraft minecraft) {
      if (minecraft.gui instanceof AccessorGui gui && gui.ashfall$getOverlayMessageTime() > 0) {
         Component text = gui.ashfall$getOverlayMessage();
         return text == null ? -1.0 : DivanTreasure.reading(text.getString());
      } else {
         return -1.0;
      }
   }

   public static boolean hasAllTools(LocalPlayer self) {
      return missingTools(self).isEmpty();
   }

   public static List<String> missingTools(LocalPlayer self) {
      Set<String> have = new HashSet();

      for (int slot = 0; slot < self.getInventory().getContainerSize(); slot++) {
         have.add(ItemTags.skyblockId(self.getInventory().getItem(slot)));
      }

      List<String> missing = new ArrayList();

      for (String tool : TOOLS) {
         if (!have.contains(tool)) {
            missing.add(tool);
         }
      }

      return missing;
   }

   private void waitFor(String why) {
      if (!why.equals(this.waitingFor)) {
         this.waitingFor = why;
         Chat.warn(why);
      }
   }

   private static BlockPos nearest(LocalPlayer self, List<BlockPos> places) {
      BlockPos best = (BlockPos)places.getFirst();

      for (BlockPos place : places) {
         if (place.distToCenterSqr(self.position()) < best.distToCenterSqr(self.position())) {
            best = place;
         }
      }

      return best;
   }

   private static String shortList(List<BlockPos> places) {
      StringBuilder out = new StringBuilder();

      for (BlockPos place : places) {
         out.append(out.isEmpty() ? "" : ", ").append(place.toShortString());
      }

      return out.toString();
   }

   private static enum Phase {
      READ,
      MOVE,
      CLAIM;
   }
}
