package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.puzzles.ThreeWeirdosSolver;
import com.notmeower.client.impl.dungeon.puzzles.ThreeWeirdosSolver.Spoken;
import com.notmeower.client.impl.dungeon.puzzles.ThreeWeirdosSolver.Verdict;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.BlockInteraction;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class ThreeWeirdosPuzzle extends SubModule {
   public static final String DEBUG = "weirdos";
   private static final int CHEST_Y = 69;
   private static final Pattern FORMATTING = Pattern.compile("§.");
   private static final int STAND_RADIUS = 5;
   private static final int WEIRDOS = 3;
   private static final String CLICK = "CLICK";
   private static final int MAX_TALKS = 12;
   private final BooleanSetting showWrong = this.register(new BooleanSetting("Weirdos Show Wrong", true).describe("Also marks the wrong chests."));
   private final BooleanSetting autoOpen = this.register(
      new BooleanSetting("Weirdos Auto Open", false).describe("Talks to the three NPCs as you walk up, then opens the right chest.")
   );
   private final NumberSetting range = this.register(
      new NumberSetting("Weirdos Range", 6.0, 3.0, 8.0, 0.1, "b").describe("How far away the chest can be and still be opened without moving to it.")
   );
   private final NumberSetting talkRange = this.register(
      new NumberSetting("Weirdos Talk Range", 4.0, 2.0, 6.0, 0.1, "b").describe("How far away one of the three can be and still be talked to.")
   );
   private final NumberSetting talkDelay = this.register(
      new NumberSetting("Weirdos Talk Delay", 1.0, 0.0, 20.0, 1.0, "t").describe("Ticks to wait between talking to one of the three and the next.")
   );
   private final NumberSetting chestDelay = this.register(
      new NumberSetting("Weirdos Chest Delay", 0.0, 0.0, 40.0, 1.0, "t").describe("Ticks to wait after the last of the three before opening the chest.")
   );
   private final Map<BlockPos, Boolean> chests = new LinkedHashMap();
   private BlockPos inferredChest;
   private final PuzzleHand hand = new PuzzleHand("weirdos", "weirdos");
   private BlockPos openedChest;
   private final Set<UUID> talkedTo = new HashSet();
   private final Set<BlockPos> talkedColumns = new HashSet();
   private int talkCooldown;
   private int lastTalkTick = -1;
   private boolean warnedNoWand;
   private boolean warnedStuck;

   boolean automatic() {
      return this.driven() || this.autoOpen.get();
   }

   public ThreeWeirdosPuzzle() {
      super("Three Weirdos", true);
      this.show(this.range, this.autoOpen::get);
      this.range.revealedBy(this.autoOpen);
      this.show(this.talkRange, this.autoOpen::get);
      this.talkRange.revealedBy(this.autoOpen);
      this.show(this.talkDelay, this.autoOpen::get);
      this.talkDelay.revealedBy(this.autoOpen);
      this.show(this.chestDelay, this.autoOpen::get);
      this.chestDelay.revealedBy(this.autoOpen);
   }

   @Override
   protected void onEnable() {
      this.forget();
   }

   @Override
   protected void onDisable() {
      this.forget();
   }

   private void forget() {
      this.chests.clear();
      this.inferredChest = null;
      this.hand.reset();
      this.openedChest = null;
      this.talkedTo.clear();
      this.talkedColumns.clear();
      this.talkCooldown = 0;
      this.lastTalkTick = -1;
      this.warnedNoWand = false;
      this.warnedStuck = false;
   }

   public void boardChanged() {
      this.forget();
   }

   public Map<BlockPos, Boolean> resolvedChests() {
      return Map.copyOf(this.chests);
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.forget();
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         try {
            this.read(FORMATTING.matcher(event.getMessage()).replaceAll(""));
         } catch (RuntimeException var3) {
            this.chests.clear();
            PuzzleSolversModule.reportOnce("weirdos", var3);
         }
      }
   }

   private void read(String line) {
      Spoken spoken = ThreeWeirdosSolver.parse(line);
      if (spoken != null) {
         Verdict verdict = ThreeWeirdosSolver.verdictFor(spoken.line());
         if (verdict != Verdict.UNKNOWN) {
            Minecraft minecraft = Minecraft.getInstance();
            ClientLevel level = minecraft.level;
            Room room = DungeonScanner.current();
            if (level != null && room != null && "Three Weirdos".equals(room.data().name())) {
               BlockPos chest = chestOf(level, room, spoken.npc());
               if (chest == null) {
                  Debug.log("weirdos", "no stand called " + spoken.npc() + " to hang a chest off");
               } else {
                  this.chests.put(chest, verdict == Verdict.CORRECT);
                  Debug.log(
                     "weirdos",
                     spoken.npc()
                        + " -> "
                        + verdict
                        + " at "
                        + chest.toShortString()
                        + ", which holds "
                        + level.getBlockState(chest).getBlock().getName().getString()
                  );
               }
            }
         }
      }
   }

   private static BlockPos chestOf(ClientLevel level, Room room, String npc) {
      for (Entity entity : level.entitiesForRendering()) {
         if (entity instanceof ArmorStand stand && npc.equals(FORMATTING.matcher(stand.getName().getString()).replaceAll("").trim())) {
            return chestFor(level, room, stand);
         }
      }

      return null;
   }

   private static BlockPos chestFor(ClientLevel level, Room room, Entity stand) {
      BlockPos at = new BlockPos((int)Math.floor(stand.getX()), 69, (int)Math.floor(stand.getZ()));
      BlockPos derived = room.toWorld(room.toRelative(at).offset(1, 0, 0));
      if (level.getBlockState(derived).getBlock() instanceof ChestBlock) {
         return derived;
      } else {
         BlockPos found = chestBeside(level, stand);
         return found != null ? found : derived;
      }
   }

   private void inferByElimination(ClientLevel level, Room room) {
      int wrong = 0;

      for (Boolean right : this.chests.values()) {
         if (Boolean.TRUE.equals(right)) {
            return;
         }

         wrong++;
      }

      if (wrong == 2) {
         BlockPos remaining = null;

         for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof ArmorStand stand && "CLICK".equals(FORMATTING.matcher(stand.getName().getString()).replaceAll("").trim())) {
               BlockPos chest = chestFor(level, room, stand);
               if (!this.chests.containsKey(chest)) {
                  if (remaining != null && !remaining.equals(chest)) {
                     return;
                  }

                  remaining = chest;
               }
            }
         }

         if (remaining != null && !remaining.equals(this.inferredChest)) {
            this.inferredChest = remaining;
            Debug.chat(
               "weirdos", "the other two are wrong, so the chest at " + remaining.toShortString() + " is the answer — not waiting for the third to say so"
            );
         }
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      if (this.automatic()) {
         Minecraft minecraft = Minecraft.getInstance();
         ClientLevel level = minecraft.level;
         LocalPlayer self = minecraft.player;
         Room room = DungeonScanner.current();
         if (level != null && self != null && room != null && "Three Weirdos".equals(room.data().name())) {
            if (PuzzleStarts.ready(room)) {
               if (minecraft.screen == null) {
                  if (!this.talkTo(minecraft, level, self)) {
                     this.inferByElimination(level, room);
                     BlockPos chest = this.rightChest();
                     if (chest != null && !chest.equals(this.openedChest)) {
                        if (this.talkedColumns.size() < 3 && this.chests.size() < 3) {
                           Debug.state(
                              "weirdos", "waiting", "talked to " + this.talkedColumns.size() + ", heard " + this.chests.size() + " of 3; holding the chest"
                           );
                        } else if (this.lastTalkTick < 0 || !(self.tickCount - this.lastTalkTick <= this.chestDelay.get())) {
                           if (this.hand.click(minecraft, self, chest, this.range.get())) {
                              this.openedChest = chest;
                              Debug.chat("weirdos", "opened the right chest at " + chest.toShortString());
                           } else if (!PuzzleHand.inReach(self, chest, this.range.get())) {
                              this.travelTo(level, self, chest);
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private boolean talkTo(Minecraft minecraft, ClientLevel level, LocalPlayer self) {
      if (this.talkCooldown > 0) {
         this.talkCooldown--;
         return false;
      } else {
         MultiPlayerGameMode gameMode = minecraft.gameMode;
         if (gameMode != null && this.talkedTo.size() < 12) {
            if (!self.hasContainerOpen() && !BlockInteraction.active()) {
               Set<BlockPos> wanted = new HashSet();

               for (Entity entity : level.entitiesForRendering()) {
                  if (entity instanceof ArmorStand stand && "CLICK".equals(FORMATTING.matcher(stand.getName().getString()).replaceAll("").trim())) {
                     BlockPos column = columnOf(stand);
                     if (!this.talkedColumns.contains(column)) {
                        wanted.add(column);
                     }
                  }
               }

               if (wanted.isEmpty()) {
                  return false;
               } else {
                  Vec3 eye = sentEye(self);
                  Entity target = null;
                  BlockPos targetColumn = null;
                  double bestY = Double.MAX_VALUE;
                  double bestDistance = Double.MAX_VALUE;
                  double limit = this.talkRange.get();

                  for (Entity entityx : level.entitiesForRendering()) {
                     if (entityx instanceof ArmorStand standx && !standx.isMarker() && !this.talkedTo.contains(standx.getUUID())) {
                        BlockPos column = columnOf(standx);
                        if (wanted.contains(column)) {
                           double distance = Math.sqrt(standx.getBoundingBox().distanceToSqr(eye));
                           if (!(distance > limit)
                              && !(standx.getY() > bestY + 1.0E-4)
                              && (!(Math.abs(standx.getY() - bestY) <= 1.0E-4) || !(distance >= bestDistance))) {
                              bestY = standx.getY();
                              bestDistance = distance;
                              target = standx;
                              targetColumn = column;
                           }
                        }
                     }
                  }

                  if (target == null) {
                     return false;
                  } else {
                     AABB box = target.getBoundingBox();
                     Optional<Vec3> hit = box.clip(self.getEyePosition(), box.getCenter());
                     if (hit.isEmpty()) {
                        return false;
                     } else {
                        gameMode.interact(self, target, new EntityHitResult(target, (Vec3)hit.get()), InteractionHand.MAIN_HAND);
                        this.talkedTo.add(target.getUUID());
                        this.talkedColumns.add(targetColumn);
                        this.talkCooldown = (int)Math.round(this.talkDelay.get());
                        this.lastTalkTick = self.tickCount;
                        Debug.chat(
                           "weirdos",
                           "talked to weirdo "
                              + this.talkedColumns.size()
                              + " of 3 at "
                              + target.blockPosition().toShortString()
                              + " (y "
                              + String.format("%.2f", target.getY())
                              + ", "
                              + String.format("%.1f", bestDistance)
                              + "m away)"
                        );
                        return true;
                     }
                  }
               }
            } else {
               return false;
            }
         } else {
            return false;
         }
      }
   }

   private static BlockPos columnOf(Entity entity) {
      return new BlockPos((int)Math.floor(entity.getX()), 0, (int)Math.floor(entity.getZ()));
   }

   private static BlockPos chestBeside(ClientLevel level, Entity entity) {
      BlockPos at = new BlockPos((int)Math.floor(entity.getX()), 69, (int)Math.floor(entity.getZ()));

      for (BlockPos pos : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 0, 1))) {
         if (level.getBlockState(pos).getBlock() instanceof ChestBlock) {
            return pos.immutable();
         }
      }

      return null;
   }

   private static Vec3 sentEye(LocalPlayer self) {
      AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
      return new Vec3(sent.ashfall$lastSentX(), sent.ashfall$lastSentY() + self.getEyeHeight(), sent.ashfall$lastSentZ());
   }

   private void travelTo(ClientLevel level, LocalPlayer self, BlockPos chest) {
      if (EtherwarpHandler.wandSlot() == null) {
         if (!this.warnedNoWand) {
            this.warnedNoWand = true;
            Chat.warn(
               "Three Weirdos: the right chest is the boxed one, but it's out of reach and you don't have a \"Aspect of the Void\" on your hotbar to get there."
            );
         }
      } else {
         PuzzleHand.pumpWarps();
         if (!this.hand.warping() && this.hand.warpAttempts() >= 4) {
            if (!this.warnedStuck) {
               this.warnedStuck = true;
               Chat.warn("Three Weirdos: couldn't get to the right chest. It's the boxed one, open it yourself.");
               Logger.info("three weirdos gave up warping, attempts=" + this.hand.warpAttempts());
            }
         } else {
            List<BlockPos> stands = PuzzleHand.standsFor(level, self, chest, this.range.get(), 5, 1, 0);
            if (stands.isEmpty()) {
               Debug.state("weirdos", "stands", "nothing within 5 of " + chest.toShortString() + " both stands on and sees the chest");
            } else {
               for (BlockPos stand : stands) {
                  if (this.hand.warpOnto(level, self, stand)) {
                     return;
                  }
               }

               if (!this.hand.warping()) {
                  Debug.state("weirdos", "stands", "none of the " + stands.size() + " stand(s) by " + chest.toShortString() + " can be warped to from here");
               }
            }
         }
      }
   }

   private BlockPos rightChest() {
      for (Map$Entry<BlockPos, Boolean> chest : this.chests.entrySet()) {
         if (Boolean.TRUE.equals(chest.getValue())) {
            return chest.getKey();
         }
      }

      return this.inferredChest != null && Boolean.FALSE.equals(this.chests.get(this.inferredChest)) ? null : this.inferredChest;
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if ((!this.chests.isEmpty() || this.inferredChest != null) && Screens.worldOverlaysVisible()) {
         Room room = DungeonScanner.current();
         if (room != null && "Three Weirdos".equals(room.data().name())) {
            WorldRender$View view = WorldRender.camera();
            if (view != null) {
               for (Map$Entry<BlockPos, Boolean> chest : this.chests.entrySet()) {
                  boolean right = chest.getValue();
                  if (right || this.showWrong.get()) {
                     int colour = right ? -11141291 : -43691;
                     WorldRender.blocks(view, List.of(chest.getKey()), colour, right ? 2.5F : 1.5F, right ? 0.35F : 0.12F);
                     if (right) {
                        WorldRender.label(view, "open", Vec3.atCenterOf((Vec3i)chest.getKey()).add(0.0, 0.9, 0.0), 1.0F, colour);
                     }
                  }
               }

               if (this.inferredChest != null && !this.chests.containsKey(this.inferredChest)) {
                  WorldRender.blocks(view, List.of(this.inferredChest), -11141291, 2.5F, 0.35F);
                  WorldRender.label(view, "open", Vec3.atCenterOf(this.inferredChest).add(0.0, 0.9, 0.0), 1.0F, -11141291);
               }
            }
         }
      }
   }
}
