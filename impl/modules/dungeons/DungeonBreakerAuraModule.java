package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.gui.HudEditorScreen;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.practice.PracticeHooks;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.waypoints.WaypointNode;
import com.notmeower.client.impl.dungeon.waypoints.WaypointStore;
import com.notmeower.client.impl.dungeon.waypoints.WaypointType;
import com.notmeower.client.impl.events.BlockBreakEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PacketSentEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Unload;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.Digs;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.PacketWindow;
import com.notmeower.client.impl.utils.Secrets;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.impl.utils.TickBlink;
import com.notmeower.client.mixin.AccessorMinecraft;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.AirBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.lwjgl.glfw.GLFW;

public class DungeonBreakerAuraModule extends HudElementModule {
   public static DungeonBreakerAuraModule I;
   public static final String DEBUG = "dbaura";
   public static final String ITEM = "Dungeonbreaker";
   private static final String REASON = "Dungeon Breaker Aura";
   private static final double AURA_RANGE = 5.7;
   private static final double DIG_REACH = 5.45;
   private static final double LEGACY_DIG_REACH = 5.95;
   private static final double BURST_REACH = 4.5;
   private final BooleanSetting multiMine = this.register(
      new BooleanSetting("Multi mine", false).describe("Breaks several marked blocks at once instead of one at a time.")
   );
   private final BooleanSetting zeroTickSwap = this.register(
      new BooleanSetting("0t Swap", false).describe("Breaks right after switching to the Dungeonbreaker, with no wait.")
   );
   private final BooleanSetting instaMine = this.register(new BooleanSetting("Insta mine", true).describe("Makes marked blocks break instantly."));
   private final BooleanSetting miningFatigue = this.register(
      new BooleanSetting("Disable mining fatigue", true).describe("Ignores the Mining Fatigue dungeons put on you.")
   );
   private final BooleanSetting preventSecrets = this.register(
      new BooleanSetting("Disable breaking secrets", true).describe("Never breaks chests, heads or levers.")
   );
   private final BooleanSetting fullBlock = this.register(
      new BooleanSetting("Full block waypoints", false).describe("Draws marked blocks as solid boxes instead of outlines.")
   );
   private final BooleanSetting lineOfSight = this.register(
      new BooleanSetting("LOS", false).describe("Only shows the marked blocks you can see, not the ones behind walls.")
   );
   private final KeybindSetting markKey = this.register(
      new KeybindSetting("Mark / unmark", -1).describe("Marks the block you're looking at, or unmarks it if it's already marked.")
   );
   private final StringSetting config = this.register(
      new StringSetting("Config", "default").describe("Which named set of waypoints is in use. Type a new name to start a blank one.")
   );
   private final RgbSetting auraColour = this.register(new RgbSetting("Aura colour", 872403420).describe("The colour of a marked block's box."));
   private final NumberSetting opacity = this.register(
      new NumberSetting("Waypoint opacity", 0.2, 0.0, 1.0, 0.05).describe("How solid the marked boxes look. Zero is invisible.")
   );
   private final BooleanSetting dungeonsOnly = this.register(
      new BooleanSetting("Dungeons only", true).describe("Only works inside a dungeon. Turn it off to place waypoints somewhere else.")
   );
   private final BooleanSetting visualizeUsage = this.register(
      new BooleanSetting("Visualize usage", false)
         .describe("Shows how many charges your Dungeonbreaker has left, like 18/20, at all times. Move it in Edit HUD.")
   );
   private String usage;
   private static final int CENTRED = -10;
   private float usageWidth;
   private static final Pattern CHARGES = Pattern.compile("(\\d+)\\s*/\\s*(\\d+)");
   private Map<String, List<WaypointNode>> clearWaypoints = new LinkedHashMap();
   private List<WaypointNode> bossWaypoints = new ArrayList();
   private String currentRoom;
   private boolean editing;
   private WaypointType nodeType = WaypointType.VISUAL;
   private boolean warnedAboutItem;
   private final Set<BlockPos> sighted = new HashSet();
   private int sightTick = -1;
   private final Map<BlockPos, DungeonBreakerAuraModule.Dig> struck = new HashMap();
   private static final long RETRY_MS = 400L;
   private boolean markHeld;
   private String loadedConfig;
   private boolean loaded;
   private boolean zeroTickAwaitingClose;
   private boolean zeroTickForeignOpen;
   private static boolean lending;
   private static final double FACE_INSET = 0.05;

   private void noteGone(BlockPos world) {
      DungeonBreakerAuraModule.Dig dig = (DungeonBreakerAuraModule.Dig)this.struck.get(world);
      if (dig != null) {
         dig.gone = true;
      }
   }

   private boolean awaitingAnswer(BlockPos world, long now) {
      DungeonBreakerAuraModule.Dig dig = (DungeonBreakerAuraModule.Dig)this.struck.get(world);
      if (dig == null) {
         return false;
      } else {
         if (dig.gone) {
            dig.gone = false;
            dig.retryNow = !dig.quick;
         }

         return !dig.retryNow && now - dig.sent < 400L;
      }
   }

   private void noteDig(BlockPos world, long now) {
      DungeonBreakerAuraModule.Dig dig = (DungeonBreakerAuraModule.Dig)this.struck.computeIfAbsent(world, key -> new DungeonBreakerAuraModule.Dig());
      dig.quick = now - dig.sent < 400L;
      dig.retryNow = false;
      dig.sent = now;
      ClientLevel level = Minecraft.getInstance().level;
      dig.gone = level != null && level.getBlockState(world).isAir();
   }

   public DungeonBreakerAuraModule() {
      super("Dungeon Breaker Aura", "Dungeon Breaker nuker for blocks you mark down", Category.DUNGEONS, -1, -10, -10);
      I = this;
      this.markKey.alias("Add block");
   }

   public String benchUsage() {
      return this.usage;
   }

   public static Integer chargesLeft(LocalPlayer player) {
      String shown = charges(player);
      if (shown == null) {
         return null;
      } else {
         int slash = shown.indexOf(47);

         try {
            return Integer.parseInt(shown.substring(0, slash));
         } catch (NumberFormatException var4) {
            return null;
         }
      }
   }

   private static String charges(LocalPlayer player) {
      Inventory inventory = player.getInventory();
      String found = null;

      for (int slot = 0; slot < 36 && found == null; slot++) {
         ItemStack stack = inventory.getItem(slot);
         if (!stack.isEmpty()) {
            boolean breaker = ItemTags.skyblockId(stack).toUpperCase(Locale.ROOT).contains("DUNGEONBREAKER")
               || stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains("Dungeonbreaker".toLowerCase(Locale.ROOT));
            if (breaker) {
               String line = ItemTags.loreAfter(stack, "Charges:");
               Matcher match = line == null ? null : CHARGES.matcher(line);
               found = match != null && match.find() ? match.group(1) + "/" + match.group(2) : null;
               if (found == null) {
                  return null;
               }
            }
         }
      }

      return found;
   }

   @Override
   protected void drawLocal(float[] outSize) {
      String text = this.usage;
      if (text == null && Minecraft.getInstance().screen instanceof HudEditorScreen) {
         text = "20/20";
      }

      if (this.visualizeUsage.get() && text != null) {
         float size = 10.0F;
         float w = SkijaRenderer.textWidth(text, size) + 12.0F;
         float h = size + 8.0F;
         SkijaRenderer.rect(0.0F, 0.0F, w, h, -1341255402, 4.0F);
         SkijaRenderer.text(text, 6.0F, 4.0F, size, -1);
         outSize[0] = w;
         outSize[1] = h;
         this.usageWidth = w * this.scaleFactor();
      } else {
         outSize[0] = 0.0F;
         outSize[1] = 0.0F;
      }
   }

   private boolean centred() {
      return this.posX.get() == -10.0 && this.posY.get() == -10.0;
   }

   @Override
   public float x() {
      return this.centred() ? Minecraft.getInstance().getWindow().getGuiScaledWidth() / 2.0F - this.usageWidth / 2.0F : super.x();
   }

   @Override
   public float y() {
      return this.centred() ? Minecraft.getInstance().getWindow().getGuiScaledHeight() / 2.0F + 16.0F : super.y();
   }

   @Override
   protected void onEnable() {
      this.load();
      if (this.zeroTickSwap.get()) {
         TickBlink.startFunding(this);
      }
   }

   @Override
   protected void onDisable() {
      this.closeZeroTickForeign();
      TickBlink.stopFunding(this);
      this.editing = false;
      this.warnedAboutItem = false;
      this.struck.clear();
   }

   public void load() {
      WaypointStore.init();
      this.clearWaypoints = WaypointStore.loadClear();
      String wanted = this.config.get().trim();
      this.loadBossProfile(wanted.isEmpty() ? WaypointStore.currentBossProfile() : wanted, false);
      this.loaded = true;
   }

   public boolean editing() {
      return this.editing;
   }

   public WaypointType nodeType() {
      return this.nodeType;
   }

   public void setEditing(WaypointType type) {
      this.editing = type != null;
      if (type != null) {
         this.nodeType = type;
      }
   }

   public void loadBossProfile(String name) {
      this.loadBossProfile(name, true);
   }

   private void loadBossProfile(String name, boolean announce) {
      List<WaypointNode> loaded = WaypointStore.loadBossProfile(name, announce);
      if (loaded == null) {
         this.loadedConfig = WaypointStore.currentBossProfile();
         this.config.set(this.loadedConfig);
      } else {
         this.bossWaypoints = loaded;
         this.loadedConfig = WaypointStore.currentBossProfile();
         if (!this.loadedConfig.equals(this.config.get())) {
            this.config.set(this.loadedConfig);
         }
      }
   }

   public void refresh() {
      if (this.loaded && WaypointStore.bossChangedOnDisk()) {
         String current = WaypointStore.currentBossProfile();
         boolean kept = WaypointStore.profileExists(current);
         this.loadBossProfile(kept ? current : "default", false);
         Logger.info(
            "waypoints: boss profile " + current + (kept ? " changed on disk, read again" : " deleted on disk, now " + WaypointStore.currentBossProfile())
         );
      }
   }

   public List<WaypointNode> bossWaypoints() {
      return this.bossWaypoints;
   }

   private List<WaypointNode> waypointsForRoom(String roomName) {
      return WaypointStore.isBossKey(roomName) ? this.bossWaypoints : (List)this.clearWaypoints.get(roomName);
   }

   private List<WaypointNode> orCreateWaypointsForRoom(String roomName) {
      return WaypointStore.isBossKey(roomName) ? this.bossWaypoints : (List)this.clearWaypoints.computeIfAbsent(roomName, key -> new ArrayList());
   }

   private void saveForRoom(String roomName) {
      if (WaypointStore.isBossKey(roomName)) {
         WaypointStore.saveBossProfile(this.bossWaypoints);
      } else {
         WaypointStore.saveClear(this.clearWaypoints);
      }
   }

   private static BlockPos toWorld(BlockPos relative, Room room) {
      return room == null ? relative : room.toWorld(relative);
   }

   private static BlockPos toRelative(BlockPos world, Room room) {
      return room == null ? world : room.toRelative(world);
   }

   private static Room frameFor(String roomKey) {
      return WaypointStore.isBossKey(roomKey) ? null : DungeonScanner.current();
   }

   public boolean mark(BlockPos world, WaypointType type) {
      if (this.currentRoom == null) {
         return false;
      } else {
         this.refresh();
         BlockPos relative = toRelative(world, frameFor(this.currentRoom));
         List<WaypointNode> existing = this.waypointsForRoom(this.currentRoom);
         if (existing != null) {
            for (WaypointNode waypoint : existing) {
               if (waypoint.position().equals(relative)) {
                  return false;
               }
            }
         }

         this.orCreateWaypointsForRoom(this.currentRoom).add(new WaypointNode(relative, type));
         this.saveForRoom(this.currentRoom);
         return true;
      }
   }

   public boolean unmark(BlockPos world) {
      if (this.currentRoom == null) {
         return false;
      } else {
         this.refresh();
         BlockPos relative = toRelative(world, frameFor(this.currentRoom));
         List<WaypointNode> waypoints = this.waypointsForRoom(this.currentRoom);
         if (waypoints != null && waypoints.removeIf(node -> node.position().equals(relative))) {
            this.saveForRoom(this.currentRoom);
            return true;
         } else {
            return false;
         }
      }
   }

   public String currentRoom() {
      return this.currentRoom;
   }

   public boolean sighted(BlockPos world) {
      return this.sighted.contains(world);
   }

   private void pollConfig(Minecraft minecraft) {
      if (minecraft.screen == null) {
         String wanted = this.config.get().trim();
         if (!wanted.isEmpty() && !wanted.equals(this.loadedConfig)) {
            this.loadBossProfile(wanted);
         }
      }
   }

   private void pollMarkKeys(Minecraft minecraft) {
      boolean down = minecraft.screen == null && this.currentRoom != null && held(minecraft, this.markKey.get());
      if (down && !this.markHeld) {
         this.markHeld = true;
         BlockPos looking = lookingAt(minecraft);
         if (looking == null) {
            BlockPos nearest = this.nearestMarked(minecraft);
            if (nearest == null) {
               Chat.send("Dungeon Breaker Aura: nothing under the crosshair, and nothing marked in range.");
            } else if (this.unmark(nearest)) {
               Chat.send("Dungeon Breaker Aura: unmarked the nearest marked block in " + this.currentRoom + ".");
               Logger.info("dungeon breaker aura unmarked, pos=" + nearest.toShortString() + " room=" + this.currentRoom);
            }
         } else {
            if (this.marked(looking)) {
               if (this.unmark(looking)) {
                  Chat.send("Dungeon Breaker Aura: unmarked a block in " + this.currentRoom + ".");
                  Logger.info("dungeon breaker aura unmarked, pos=" + looking.toShortString() + " room=" + this.currentRoom);
               }
            } else if (this.mark(looking, WaypointType.DUNGEON_BREAKER_AURA)) {
               Chat.send("Dungeon Breaker Aura: marked a block in " + this.currentRoom + ".");
               Logger.info("dungeon breaker aura marked, pos=" + looking.toShortString() + " room=" + this.currentRoom);
            }
         }
      } else {
         this.markHeld = down;
      }
   }

   private boolean marked(BlockPos world) {
      List<WaypointNode> waypoints = this.waypointsForRoom(this.currentRoom);
      if (waypoints == null) {
         return false;
      } else {
         BlockPos relative = toRelative(world, frameFor(this.currentRoom));

         for (WaypointNode waypoint : waypoints) {
            if (waypoint.position().equals(relative)) {
               return true;
            }
         }

         return false;
      }
   }

   private BlockPos nearestMarked(Minecraft minecraft) {
      List<WaypointNode> waypoints = this.waypointsForRoom(this.currentRoom);
      if (waypoints != null && minecraft.player != null) {
         Room room = frameFor(this.currentRoom);
         Vec3 eye = minecraft.player.getEyePosition();
         BlockPos best = null;
         double bestDistance = 5.7;

         for (WaypointNode waypoint : waypoints) {
            BlockPos world = toWorld(waypoint.position(), room);
            double distance = eye.distanceTo(new Vec3(world));
            if (distance < bestDistance) {
               bestDistance = distance;
               best = world;
            }
         }

         return best;
      } else {
         return null;
      }
   }

   private static BlockPos lookingAt(Minecraft minecraft) {
      return minecraft.hitResult instanceof BlockHitResult hit && minecraft.level != null && !minecraft.level.getBlockState(hit.getBlockPos()).isAir()
         ? hit.getBlockPos()
         : null;
   }

   private static boolean held(Minecraft minecraft, int code) {
      if (code == -1) {
         return false;
      } else {
         long window = minecraft.getWindow().handle();
         return code <= -100 ? GLFW.glfwGetMouseButton(window, -code - 100) == 1 : code >= 32 && GLFW.glfwGetKey(window, code) == 1;
      }
   }

   public static boolean shouldInstaMine() {
      DungeonBreakerAuraModule self = I;
      return self != null && lending && holdingBreaker()
         ? true
         : self != null && self.isEnabled() && self.instaMine.get() && holdingBreaker() && self.inDungeon();
   }

   public static boolean digFor(BlockPos pos, String reason) {
      DungeonBreakerAuraModule aura = I;
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (aura == null || player == null || minecraft.level == null || minecraft.gameMode == null) {
         return false;
      } else if (minecraft.level.getBlockState(pos).isAir()) {
         aura.noteGone(pos);
         return false;
      } else {
         long now = System.currentTimeMillis();
         if (inDigReach(player, pos) && !aura.awaitingAnswer(pos, now)) {
            Integer slot = Hotbar.slotOf("Dungeonbreaker");
            if (slot == null) {
               return false;
            } else if (PracticeHooks.practiceOnClient()) {
               if (!PracticeHooks.auraBreak(pos)) {
                  return false;
               } else {
                  minecraft.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                  aura.noteDig(pos, now);
                  return true;
               }
            } else if (!SilentSwap.free()) {
               return false;
            } else {
               SilentSwap.useSlot(slot, reason, () -> aura.lendBreaker(minecraft, slot, pos));
               return true;
            }
         } else {
            return false;
         }
      }
   }

   public static int digHeld(List<BlockPos> blocks) {
      DungeonBreakerAuraModule aura = I;
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (aura != null && player != null && minecraft.level != null && minecraft.gameMode != null) {
         if (holdingBreaker() && serverHolds(minecraft, player.getInventory().getSelectedSlot())) {
            long now = System.currentTimeMillis();
            int sent = 0;

            for (BlockPos pos : blocks) {
               if (minecraft.level.getBlockState(pos).isAir()) {
                  aura.noteGone(pos);
               } else if (PracticeHooks.practiceOnClient()) {
                  if (inDigReach(player, pos) && PracticeHooks.auraBreak(pos)) {
                     minecraft.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                     aura.noteDig(pos, now);
                     sent++;
                  }
               } else {
                  lending = true;

                  try {
                     if (aura.breakBlock(minecraft, pos)) {
                        aura.noteDig(pos, now);
                        player.swing(InteractionHand.MAIN_HAND);
                        sent++;
                     }
                  } finally {
                     lending = false;
                  }
               }
            }

            if (sent > 0) {
               Digs.sent();
            }

            return sent;
         } else {
            return -1;
         }
      } else {
         return -1;
      }
   }

   private void lendBreaker(Minecraft minecraft, int slot, BlockPos pos) {
      boolean inHand = serverHolds(minecraft, slot);
      ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem();
      if (inHand) {
         Runnable dig = () -> {
            lending = true;

            try {
               if (this.breakBlock(minecraft, pos)) {
                  this.noteDig(pos, System.currentTimeMillis());
                  minecraft.player.swing(InteractionHand.MAIN_HAND);
               }
            } finally {
               lending = false;
            }
         };
         if (this.isEnabled() && this.zeroTickSwap.get()) {
            this.runThroughVanillaClose(dig);
         } else {
            dig.run();
         }
      }
   }

   public static boolean disableFatigue() {
      DungeonBreakerAuraModule self = I;
      return self != null && self.isEnabled() && self.miningFatigue.get() && holdingBreaker() && self.inDungeon();
   }

   public static boolean holdingBreaker() {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self == null) {
         return false;
      } else {
         ItemStack held = self.getMainHandItem();
         return !held.isEmpty() && held.getHoverName().getString().toLowerCase(Locale.ROOT).contains("Dungeonbreaker".toLowerCase(Locale.ROOT));
      }
   }

   private boolean inDungeon() {
      return !this.dungeonsOnly.get() || LocationUtils.isCurrentArea(Island.DUNGEON);
   }

   private String roomKey(Room room) {
      if (!LocationUtils.isCurrentArea(Island.DUNGEON)) {
         return LocationUtils.currentArea().name();
      } else if (LocationUtils.inDungeonBoss()) {
         return String.valueOf(LocationUtils.dungeonFloorNumber());
      } else {
         return room == null ? "Unknown" : room.data().name();
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      if (this.zeroTickSwap.get()) {
         TickBlink.startFunding(this);
      } else {
         TickBlink.stopFunding(this);
      }

      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && minecraft.level != null && minecraft.gameMode != null) {
         String counted = this.visualizeUsage.get() ? charges(player) : null;
         if (!Objects.equals(counted, this.usage)) {
            this.usage = counted;
            SkijaRenderer.wake();
         }

         if (!this.loaded) {
            this.load();
         }

         if (!LocationUtils.inSkyblock() && this.dungeonsOnly.get()) {
            this.currentRoom = null;
         } else {
            this.currentRoom = this.roomKey(DungeonScanner.current());
            Room room = frameFor(this.currentRoom);
            this.pollConfig(minecraft);
            this.pollMarkKeys(minecraft);
            if (!this.editing && minecraft.screen == null && Screens.worldOverlaysVisible()) {
               List<WaypointNode> waypoints = this.waypointsForRoom(this.currentRoom);
               if (waypoints != null && !waypoints.isEmpty()) {
                  BlockPos targeted = minecraft.hitResult instanceof BlockHitResult block ? block.getBlockPos() : null;
                  long now = System.currentTimeMillis();
                  List<WaypointNode> aura = new ArrayList();

                  for (WaypointNode waypoint : waypoints) {
                     if (waypoint.type() == WaypointType.DUNGEON_BREAKER_AURA) {
                        BlockPos world = toWorld(waypoint.position(), room);
                        if (minecraft.level.getBlockState(world).isAir()) {
                           this.noteGone(world);
                        } else if (inDigReach(player, world)) {
                           aura.add(waypoint);
                        }
                     }
                  }

                  WaypointNode nearest = null;
                  double best = Double.MAX_VALUE;

                  for (WaypointNode waypointx : aura) {
                     double distance = player.getEyePosition().distanceTo(new Vec3(toWorld(waypointx.position(), room)));
                     if (distance < best) {
                        best = distance;
                        nearest = waypointx;
                     }
                  }

                  if (nearest != null) {
                     Integer slot = this.breakerSlot();
                     if (slot != null) {
                        List<WaypointNode> targets = new ArrayList(this.multiMine.get() ? aura : List.of(nearest));
                        targets.removeIf(waypointxx -> this.awaitingAnswer(toWorld(waypointxx.position(), room), now));
                        if (targets.isEmpty()) {
                           Debug.state("dbaura", "state", "waiting on " + this.struck.size() + " dig(s) the server has not answered");
                        } else {
                           Debug.log(
                              "dbaura",
                              "aura: " + targets.size() + " marked block(s) in range, nearest at " + toWorld(nearest.position(), room).toShortString()
                           );
                           if (PracticeHooks.practiceOnClient()) {
                              this.breakInPractice(minecraft, targets, room);
                           } else {
                              boolean freshAttempt = targets.stream().allMatch(waypointxx -> !this.struck.containsKey(toWorld(waypointxx.position(), room)));
                              this.useBreaker(minecraft, slot, freshAttempt, () -> {
                                 for (WaypointNode waypointxx : targets) {
                                    BlockPos worldx = toWorld(waypointxx.position(), room);
                                    if (this.breakBlock(minecraft, worldx)) {
                                       this.noteDig(worldx, System.currentTimeMillis());
                                       player.swing(InteractionHand.MAIN_HAND);
                                    }
                                 }
                              });
                           }
                        }
                     }
                  } else {
                     for (WaypointNode waypointxx : waypoints) {
                        BlockPos world = toWorld(waypointxx.position(), room);
                        if (minecraft.level.getBlockState(world).getBlock() instanceof AirBlock) {
                           this.noteGone(world);
                        } else if (world.equals(targeted)) {
                           if (waypointxx.type() == WaypointType.DUNGEON_BREAKER) {
                              Integer slot = this.breakerSlot();
                              if (slot != null) {
                                 if (this.awaitingAnswer(world, now)) {
                                    return;
                                 }

                                 this.useBreaker(minecraft, slot, !this.struck.containsKey(world), () -> {
                                    ((AccessorMinecraft)minecraft).ashfall$startAttack();
                                    this.noteDig(world, System.currentTimeMillis());
                                 });
                                 Debug.log("dbaura", "swap-and-attack at " + world.toShortString());
                                 return;
                              }
                           } else if (waypointxx.type() == WaypointType.DUNGEON_BREAKER_LEGIT && !SilentSwap.isSilent() && holdingBreaker()) {
                              ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem();
                              ((AccessorMinecraft)minecraft).ashfall$startAttack();
                              Debug.log("dbaura", "legit attack at " + world.toShortString());
                              return;
                           }
                        }
                     }
                  }
               } else {
                  Debug.state("dbaura", "state", "nothing marked in " + this.currentRoom);
               }
            }
         }
      }
   }

   public static boolean breakWhatIsInReach() {
      DungeonBreakerAuraModule aura = I;
      Minecraft minecraft = Minecraft.getInstance();
      return aura != null && aura.isEnabled() && minecraft.player != null && minecraft.level != null ? aura.breakReachableNow(minecraft, true) : false;
   }

   public static Integer burstSlot() {
      DungeonBreakerAuraModule aura = I;
      return aura != null && aura.isEnabled() ? aura.breakerSlot() : null;
   }

   private static boolean serverHolds(Minecraft minecraft, int slot) {
      return minecraft.gameMode != null && ((MultiPlayerGameModeAccessor)minecraft.gameMode).getCarriedIndex() == slot;
   }

   private void useBreaker(Minecraft minecraft, int slot, boolean allowZeroTick, Runnable action) {
      SilentSwap.useSlot(slot, "Dungeon Breaker Aura", () -> {
         boolean inHand = serverHolds(minecraft, slot);
         if (inHand) {
            ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem();
            if (this.zeroTickSwap.get()) {
               this.runThroughVanillaClose(action);
            } else {
               action.run();
            }
         } else if (this.zeroTickSwap.get() && allowZeroTick) {
            if (TickBlink.funding() && TickBlink.withdraw(1) == 1) {
               PacketWindow.queue(() -> {
                  if (minecraft.gameMode != null && minecraft.getConnection() != null) {
                     TickBlink.beginForeign();
                     this.zeroTickForeignOpen = true;
                     boolean waitingForClose = false;

                     try {
                        ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem();
                        minecraft.getConnection().send(ServerboundClientTickEndPacket.INSTANCE);
                        action.run();
                        this.zeroTickAwaitingClose = true;
                        waitingForClose = true;
                     } finally {
                        if (!waitingForClose) {
                           this.zeroTickForeignOpen = false;
                           TickBlink.endForeign();
                        }
                     }
                  }
               });
            } else {
               ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem();
               Debug.log("dbaura", "0T swap has no banked tick, acting on the next");
            }
         } else {
            ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem();
            Debug.log("dbaura", "Dungeonbreaker in hand this tick, acting on the next");
         }
      });
   }

   private void runThroughVanillaClose(Runnable action) {
      TickBlink.beginForeign();
      this.zeroTickForeignOpen = true;
      boolean waitingForClose = false;

      try {
         action.run();
         this.zeroTickAwaitingClose = true;
         waitingForClose = true;
      } finally {
         if (!waitingForClose) {
            this.zeroTickForeignOpen = false;
            TickBlink.endForeign();
         }
      }
   }

   @EventHandler
   private void onPacketSent(PacketSentEvent event) {
      if (this.zeroTickAwaitingClose && event.getPacket() instanceof ServerboundClientTickEndPacket) {
         this.closeZeroTickForeign();
      } else {
         if (this.isEnabled() && this.zeroTickSwap.get() && !this.zeroTickForeignOpen && event.getPacket() instanceof ServerboundSetCarriedItemPacket) {
            TickBlink.beginForeign();
            this.zeroTickForeignOpen = true;
            this.zeroTickAwaitingClose = true;
         }
      }
   }

   private void closeZeroTickForeign() {
      this.zeroTickAwaitingClose = false;
      if (this.zeroTickForeignOpen) {
         this.zeroTickForeignOpen = false;
         TickBlink.endForeign();
      }
   }

   public static boolean markedNear(double radius) {
      DungeonBreakerAuraModule aura = I;
      Minecraft minecraft = Minecraft.getInstance();
      if (aura != null && aura.isEnabled() && minecraft.player != null && minecraft.level != null && aura.currentRoom != null) {
         List<WaypointNode> waypoints = aura.waypointsForRoom(aura.currentRoom);
         if (waypoints == null) {
            return false;
         } else {
            Room room = frameFor(aura.currentRoom);
            Vec3 eye = minecraft.player.getEyePosition();

            for (WaypointNode waypoint : waypoints) {
               if (waypoint.type() == WaypointType.DUNGEON_BREAKER_AURA) {
                  BlockPos world = toWorld(waypoint.position(), room);
                  if (!minecraft.level.getBlockState(world).isAir() && eye.distanceTo(new Vec3(world)) < radius) {
                     return true;
                  }
               }
            }

            return false;
         }
      } else {
         return false;
      }
   }

   private boolean breakReachableNow(Minecraft minecraft, boolean predictLocally) {
      LocalPlayer player = minecraft.player;
      if (this.currentRoom == null) {
         return false;
      } else {
         List<WaypointNode> waypoints = this.waypointsForRoom(this.currentRoom);
         if (waypoints != null && !waypoints.isEmpty()) {
            Room room = frameFor(this.currentRoom);
            Integer slot = this.breakerSlot();
            if (slot == null) {
               return false;
            } else {
               List<WaypointNode> targets = new ArrayList();
               long now = System.currentTimeMillis();

               for (WaypointNode waypoint : waypoints) {
                  if (waypoint.type() == WaypointType.DUNGEON_BREAKER_AURA) {
                     BlockPos world = toWorld(waypoint.position(), room);
                     if (minecraft.level.getBlockState(world).isAir()) {
                        this.noteGone(world);
                     } else if (inDigReach(player, world)
                        && (!predictLocally || !(new AABB(world).distanceToSqr(player.getEyePosition()) > 20.25))
                        && !this.awaitingAnswer(world, now)) {
                        targets.add(waypoint);
                     }
                  }
               }

               if (targets.isEmpty()) {
                  return false;
               } else if (PracticeHooks.practiceOnClient()) {
                  return this.breakInPractice(minecraft, targets, room) > 0;
               } else {
                  Runnable dig = () -> {
                     ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem();

                     for (WaypointNode waypointx : targets) {
                        BlockPos worldx = toWorld(waypointx.position(), room);
                        if (this.breakBlock(minecraft, worldx)) {
                           this.noteDig(worldx, System.currentTimeMillis());
                           player.swing(InteractionHand.MAIN_HAND);
                           if (predictLocally) {
                              minecraft.level.setBlock(worldx, Blocks.AIR.defaultBlockState(), 3);
                           }
                        }
                     }
                  };
                  if (predictLocally) {
                     dig.run();
                  } else {
                     SilentSwap.useSlot(slot, "Dungeon Breaker Aura", dig);
                  }

                  Debug.log(
                     "dbaura",
                     (predictLocally ? "burst: " : "")
                        + "broke "
                        + targets.size()
                        + " marked block(s)"
                        + (predictLocally ? " mid-replay, predicted locally" : "")
                  );
                  return true;
               }
            }
         } else {
            return false;
         }
      }
   }

   private int breakInPractice(Minecraft minecraft, List<WaypointNode> targets, Room room) {
      int broke = 0;

      for (WaypointNode waypoint : targets) {
         BlockPos world = toWorld(waypoint.position(), room);
         if (!PracticeHooks.auraBreak(world)) {
            Debug.state("dbaura", "state", "no charge left");
            break;
         }

         minecraft.level.setBlock(world, Blocks.AIR.defaultBlockState(), 3);
         this.noteDig(world, System.currentTimeMillis());
         broke++;
      }

      return broke;
   }

   private boolean breakBlock(Minecraft minecraft, BlockPos pos) {
      LocalPlayer player = minecraft.player;
      if (player != null && minecraft.gameMode != null && inDigReach(player, pos)) {
         BlockHitResult hit = HitVectors.hitVector(pos, player.getEyePosition());
         if (hit == null) {
            return false;
         } else {
            minecraft.gameMode.startDestroyBlock(pos, hit.getDirection());
            return true;
         }
      } else {
         return false;
      }
   }

   private static boolean inDigReach(LocalPlayer player, BlockPos pos) {
      return inDigReach(SilentAim.sentEye(player), player.getEyeHeight(), pos);
   }

   public static boolean inDigReach(Vec3 eye, double eyeHeight, BlockPos pos) {
      if (new AABB(pos).distanceToSqr(eye) >= 29.7025) {
         return false;
      } else {
         double dx = eye.x - (pos.getX() + 0.5);
         double dy = eye.y - eyeHeight + 1.5 - (pos.getY() + 0.5);
         double dz = eye.z - (pos.getZ() + 0.5);
         return dx * dx + dy * dy + dz * dz <= 35.4025;
      }
   }

   private Integer breakerSlot() {
      Integer slot = Hotbar.slotOf("Dungeonbreaker");
      if (slot == null) {
         if (!this.warnedAboutItem) {
            this.warnedAboutItem = true;
            Chat.warn("Dungeon Breaker Aura: no \"Dungeonbreaker\" on your hotbar.");
         }

         return null;
      } else {
         this.warnedAboutItem = false;
         return slot;
      }
   }

   @EventHandler
   private void onPacketSend(PacketSendEvent event) {
      if (this.editing && this.currentRoom != null && event.getPacket() instanceof ServerboundUseItemOnPacket use) {
         LocalPlayer player = Minecraft.getInstance().player;
         if (player != null && player.isCrouching()) {
            event.cancel();
            BlockPos world = use.getHitResult().getBlockPos();
            if (this.mark(world, this.nodeType)) {
               Chat.send("Waypoints: placed " + this.nodeType.name() + " in " + this.currentRoom + ".");
               Logger.info(
                  "waypoints placed, type="
                     + this.nodeType.name()
                     + " pos="
                     + toRelative(world, frameFor(this.currentRoom)).toShortString()
                     + " room="
                     + this.currentRoom
               );
            }
         }
      }
   }

   @EventHandler
   private void onBlockBreak(BlockBreakEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && minecraft.level != null) {
         Room room = frameFor(this.currentRoom);
         if (this.editing && this.currentRoom != null && player.isCrouching()) {
            event.cancel();
            if (this.unmark(event.blockPos())) {
               Chat.send("Waypoints: removed a waypoint in " + this.currentRoom + ".");
               Logger.info("waypoints removed, pos=" + toRelative(event.blockPos(), room).toShortString() + " room=" + this.currentRoom);
            }
         } else {
            if (this.currentRoom != null) {
               List<WaypointNode> waypoints = this.waypointsForRoom(this.currentRoom);
               if (waypoints != null) {
                  for (WaypointNode waypoint : waypoints) {
                     if (waypoint.type() == WaypointType.PREVENT_BREAK && toWorld(waypoint.position(), room).equals(event.blockPos())) {
                        event.cancel();
                        return;
                     }
                  }
               }
            }

            if (this.preventSecrets.get() && this.inDungeon() && !LocationUtils.inDungeonBoss() && holdingBreaker()) {
               if (Secrets.isAuraTarget(minecraft.level.getBlockState(event.blockPos()))) {
                  event.cancel();
               }
            }
         }
      }
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (this.currentRoom != null && Screens.worldOverlaysVisible()) {
         List<WaypointNode> waypoints = this.waypointsForRoom(this.currentRoom);
         if (waypoints != null && !waypoints.isEmpty()) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level != null) {
               WorldRender$View view = WorldRender.camera();
               if (view != null) {
                  Room room = frameFor(this.currentRoom);
                  boolean sightOnly = this.lineOfSight.get();
                  if (sightOnly && minecraft.player != null && minecraft.player.tickCount != this.sightTick) {
                     this.sightTick = minecraft.player.tickCount;
                     this.findSighted(minecraft, minecraft.player, waypoints, room);
                  }

                  int fixedAlpha = Math.round((float)this.opacity.get() * 255.0F);

                  for (WaypointNode waypoint : waypoints) {
                     BlockPos pos = toWorld(waypoint.position(), room);
                     if (!(minecraft.level.getBlockState(pos).getBlock() instanceof AirBlock) && (!sightOnly || this.sighted.contains(pos))) {
                        AABB box = this.boxOf(minecraft, pos).inflate(0.01);
                        if (WorldRender.inView(view, box, 1.0)) {
                           int argb = waypoint.type() == WaypointType.DUNGEON_BREAKER_AURA ? this.auraColour.argb() : waypoint.type().argb(fixedAlpha);
                           WorldRender.box(view, box, argb, 2.0F, 1.0F);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void findSighted(Minecraft minecraft, LocalPlayer self, List<WaypointNode> waypoints, Room room) {
      this.sighted.clear();
      ClientLevel level = minecraft.level;
      Vec3 eye = self.getEyePosition();

      for (WaypointNode waypoint : waypoints) {
         BlockPos pos = toWorld(waypoint.position(), room);
         if (!(level.getBlockState(pos).getBlock() instanceof AirBlock)) {
            AABB box = this.boxOf(minecraft, pos);
            Vec3 middle = box.getCenter();
            if (reaches(level, self, eye, pos, middle)
               || eye.x < box.minX && reaches(level, self, eye, pos, new Vec3(box.minX + 0.05, middle.y, middle.z))
               || eye.x > box.maxX && reaches(level, self, eye, pos, new Vec3(box.maxX - 0.05, middle.y, middle.z))
               || eye.y < box.minY && reaches(level, self, eye, pos, new Vec3(middle.x, box.minY + 0.05, middle.z))
               || eye.y > box.maxY && reaches(level, self, eye, pos, new Vec3(middle.x, box.maxY - 0.05, middle.z))
               || eye.z < box.minZ && reaches(level, self, eye, pos, new Vec3(middle.x, middle.y, box.minZ + 0.05))
               || eye.z > box.maxZ && reaches(level, self, eye, pos, new Vec3(middle.x, middle.y, box.maxZ - 0.05))) {
               this.sighted.add(pos);
            }
         }
      }
   }

   private static boolean reaches(ClientLevel level, LocalPlayer self, Vec3 eye, BlockPos pos, Vec3 point) {
      BlockHitResult hit = level.clip(new ClipContext(eye, point, Block.COLLIDER, Fluid.NONE, self));
      return hit.getType() == Type.MISS || hit.getBlockPos().equals(pos);
   }

   private AABB boxOf(Minecraft minecraft, BlockPos pos) {
      if (this.fullBlock.get()) {
         return new AABB(pos);
      } else {
         VoxelShape shape = minecraft.level.getBlockState(pos).getShape(minecraft.level, pos);
         return shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos);
      }
   }

   @EventHandler
   private void onWorldUnload(WorldEvent$Unload event) {
      this.closeZeroTickForeign();
      this.currentRoom = null;
      this.warnedAboutItem = false;
      this.struck.clear();
      this.refresh();
   }

   private static final class Dig {
      long sent;
      boolean quick;
      boolean gone;
      boolean retryNow;
   }
}
