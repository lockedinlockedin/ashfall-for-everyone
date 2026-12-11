package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.devices.SimonSaysSolver;
import com.notmeower.client.impl.events.BlockUpdateEvent;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PostMotionEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.ServerClock;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.TickTasks;
import com.notmeower.client.mixin.AccessorMinecraft;
import com.notmeower.client.render.bindings.SkijaRenderer;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.AirBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;

public class SimonSays extends SubModule {
   public static SimonSays I;
   public static final String DEBUG = "simonsays";
   private static final String TERMINALS_LINE = "[BOSS] Goldor: Who dares trespass into my domain?";
   private static final double DEVICE_X = 108.0;
   private static final double DEVICE_Y = 120.0;
   private static final double DEVICE_Z = 94.0;
   private static final double DEVICE_RADIUS = 2.0;
   private static final double FACE_X = 0.875;
   private static final double FACE_Y_MIN = 0.4375;
   private static final double FACE_Y_MAX = 0.5625;
   private static final double FACE_Z_MIN = 0.375;
   private static final double FACE_Z_MAX = 0.625;
   private static final Pattern LEGACY = Pattern.compile("(?i)§[0-9A-FK-OR]");
   private final BooleanSetting autoStart = this.register(
      new BooleanSetting("Simon Says Auto start", true)
         .movedFrom("Simon Says", "Auto start")
         .label("Auto start")
         .describe("Presses the start button for you. Off, the first press is yours.")
   );
   private final NumberSetting startDelay = this.register(
      new NumberSetting("Simon Says Start delay", 80.0, 0.0, 500.0, 5.0, "ms")
         .label("Start delay")
         .describe("How long after the boss's line the start button is first pressed. Raise it to start later.")
   );
   private final NumberSetting maxYaw = this.register(
      new NumberSetting("Simon Says Max yaw", 15.0, 10.0, 25.0, 1.0)
         .label("Max yaw per rotation")
         .describe("How far the aim may turn left or right in one tick. Higher solves faster.")
   );
   private final NumberSetting maxPitch = this.register(
      new NumberSetting("Simon Says Max pitch", 10.0, 10.0, 25.0, 1.0)
         .label("Max pitch per rotation")
         .describe("How far the aim may turn up or down in one tick. Higher solves faster.")
   );
   private final BooleanSetting dungeonsOnly = this.register(
      new BooleanSetting("Simon Says Dungeons only", true)
         .movedFrom("Simon Says", "Dungeons only")
         .label("Dungeons only")
         .describe("Only works in floor seven's boss arena.")
   );
   private final BooleanSetting progressChat = this.register(
      new BooleanSetting("Simon Says Progress chat", true)
         .label("Progress in party chat")
         .describe("Says in party chat how far through the device you are, like SS 2/5.")
   );
   private final BooleanSetting progressPopup = this.register(
      new BooleanSetting("Simon Says Progress popup", true)
         .label("Progress on screen")
         .describe("Shows how far through the device you are in the middle of your screen.")
   );
   private static final int ROUNDS = 5;
   private static final long POPUP_MS = 2000L;
   private int seenCompletions = SimonSaysSolver.completions();
   private String popup;
   private long popupUntil;
   private int rotationTicks;
   private boolean aiming;
   private long lastProgressAt;
   private int lastOrderSize;
   private int lastNeeded;
   private static final long STALL_MS = 8000L;
   private boolean headingOnWire;
   private String lastRay = "none";
   private BlockPos aimFor;
   private Vec3 aimPoint;

   public SimonSays() {
      super("Simon Says", true);
      this.toggle().movedFrom("Simon Says", "enabled");
      this.startDelay.visibleWhen(this.autoStart::get);
      I = this;
   }

   @Override
   protected void onEnable() {
      SimonSaysSolver.onWorldLoad();
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null) {
         SimonSaysSolver.notTheFirstSequence(level);
      }

      this.rotationTicks = 0;
      this.progressed();
   }

   @Override
   protected void onDisable() {
      this.releaseAim();
   }

   private boolean inDungeon() {
      return !this.dungeonsOnly.get() || LocationUtils.isCurrentArea(Island.DUNGEON);
   }

   private String gate(LocalPlayer player, ClientLevel level) {
      int filled = 0;
      int buttons = 0;

      for (BlockPos cell : SimonSaysSolver.GRID) {
         Block block = level.getBlockState(cell).getBlock();
         if (!(block instanceof AirBlock)) {
            filled++;
         }

         if (block instanceof ButtonBlock) {
            buttons++;
         }
      }

      return "area="
         + LocationUtils.currentArea()
         + " floor="
         + LocationUtils.dungeonFloorNumber()
         + " boss="
         + LocationUtils.inDungeonBoss()
         + " device="
         + onDevice(player)
         + String.format(Locale.ROOT, " pos=%.2f,%.2f,%.2f", player.getX(), player.getY(), player.getZ())
         + " filled="
         + filled
         + "/16 buttons="
         + buttons
         + "/16 first="
         + SimonSaysSolver.firstPhase()
         + " order="
         + SimonSaysSolver.clickOrder().size()
         + " needed="
         + SimonSaysSolver.clickNeeded()
         + " aiming="
         + this.aiming
         + " sent="
         + this.headingOnWire
         + " aim="
         + SilentAim.holder()
         + " want="
         + wanted()
         + " ray="
         + this.lastRay;
   }

   private static String wanted() {
      List<BlockPos> order = SimonSaysSolver.clickOrder();
      int needed = SimonSaysSolver.clickNeeded();
      if (needed >= 0 && needed < order.size()) {
         BlockPos target = (BlockPos)order.get(needed);
         return new BlockPos(target.getX() - 1, target.getY(), target.getZ()).toShortString();
      } else {
         return "none";
      }
   }

   public static boolean onDevice(LocalPlayer player) {
      return onDevice(player.getX(), player.getY(), player.getZ());
   }

   static boolean onDevice(double x, double y, double z) {
      double dy = y - 120.0;
      if (!(dy < -0.5) && !(dy > 1.5)) {
         double dx = 108.0 - x;
         double dz = 94.0 - z;
         return Math.sqrt(dx * dx + dz * dz) < 2.0;
      } else {
         return false;
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      ClientLevel level = minecraft.level;
      if (player != null && level != null) {
         if (this.inDungeon()) {
            SimonSaysSolver.onTick(level);
         }

         int done = SimonSaysSolver.completions();
         if (done != this.seenCompletions) {
            this.seenCompletions = done;
            if (onDevice(player)) {
               this.progress(minecraft, SimonSaysSolver.lastRound());
            }
         }

         if (Debug.on("simonsays")) {
            Debug.state("simonsays", "gate", this.gate(player, level));
         }

         if (!onDevice(player)) {
            this.releaseAim();
         } else {
            List<BlockPos> order = SimonSaysSolver.clickOrder();
            if (order.isEmpty()) {
               this.releaseAim();
               this.progressed();
            } else if (!this.stalled(order.size(), SimonSaysSolver.clickNeeded())) {
               if (SimonSaysSolver.firstPhase()) {
                  this.rotationTicks = 0;
                  if (SimonSaysSolver.skipPending() && order.size() >= 2) {
                     this.turnTo(player, this.aimAt(((BlockPos)order.get(1)).west()), (float)random(0.0, 2.0));
                  } else {
                     this.releaseAim();
                  }
               } else if (!SimonSaysSolver.roundUp(level)) {
                  this.rotationTicks = 0;
                  if (SimonSaysSolver.firstPhase()) {
                     this.releaseAim();
                  } else {
                     this.turnTo(player, blockShape(level, (BlockPos)order.get(0)), (float)random(0.0, 2.0));
                  }
               } else {
                  this.rotationTicks++;
                  int needed = SimonSaysSolver.clickNeeded();
                  if (needed >= order.size()) {
                     this.releaseAim();
                  } else {
                     BlockPos behind = (BlockPos)order.get(needed);
                     BlockPos button = behind.west();
                     if (!(level.getBlockState(button).getBlock() instanceof ButtonBlock)) {
                        Debug.state(
                           "simonsays",
                           "button",
                           "waiting for "
                              + button.toShortString()
                              + " to return, order="
                              + order.size()
                              + ", needed="
                              + needed
                              + ", serverTick="
                              + ServerClock.ticks()
                        );
                        this.releaseAim();
                     } else {
                        Debug.state("simonsays", "button", "ready " + button.toShortString() + ", order=" + order.size() + ", needed=" + needed);
                        if (SimonSaysSolver.powered(level.getBlockState(button))) {
                           SimonSaysSolver.pressed(needed);
                           this.rotationTicks = 0;
                           this.progressed();
                           this.lastRay = "already pressed";
                           Debug.log("simonsays", "button " + button.toShortString() + " already shows pressed - moving past it");
                        } else {
                           float slack = Math.max((float)(random(0.0, 5.0) - clamp(3 - this.rotationTicks, 0, 3) * 2), 0.0F);
                           this.turnTo(player, this.aimAt(button), slack);
                           if (this.headingOnWire && minecraft.gameMode != null) {
                              if (((AccessorMinecraft)minecraft).ashfall$rightClickDelay() <= 0) {
                                 if (this.rightClick(minecraft, player, button)) {
                                    if (SimonSaysSolver.powered(level.getBlockState(button))) {
                                       SimonSaysSolver.pressed(needed);
                                       this.rotationTicks = 0;
                                       this.progressed();
                                       Debug.log("simonsays", "pressed " + button.toShortString() + " (" + (needed + 1) + "/" + order.size() + ")");
                                    } else {
                                       Debug.log("simonsays", "clicked " + this.lastRay + " for " + button.toShortString() + " - nothing pressed");
                                    }
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private boolean rightClick(Minecraft minecraft, LocalPlayer player, BlockPos button) {
      float cameraYaw = player.getYRot();
      float cameraPitch = player.getXRot();
      HitResult crosshair = minecraft.hitResult;
      Entity crosshairEntity = minecraft.crosshairPickEntity;
      RotationUtils.face(player, SilentAim.sentYaw(player), SilentAim.sentPitch(player));

      boolean var14;
      try {
         HitResult pick = player.raycastHitResult(1.0F, player);
         BlockPos at = pick instanceof BlockHitResult hit && hit.getType() == Type.BLOCK ? hit.getBlockPos() : null;
         if (!button.equals(at)) {
            this.lastRay = "miss(" + (at != null ? at.toShortString() : (pick.getType() == Type.ENTITY ? "entity" : "nothing")) + ")";
            return false;
         }

         this.lastRay = "button";
         minecraft.hitResult = pick;
         minecraft.crosshairPickEntity = null;
         ((AccessorMinecraft)minecraft).ashfall$startUseItem();
         var14 = true;
      } finally {
         player.setYRot(cameraYaw);
         player.setXRot(cameraPitch);
         minecraft.hitResult = crosshair;
         minecraft.crosshairPickEntity = crosshairEntity;
      }

      return var14;
   }

   private AABB aimAt(BlockPos button) {
      if (!button.equals(this.aimFor)) {
         this.aimFor = button;
         this.aimPoint = new Vec3(button.getX() + 0.875, button.getY() + random(0.4375, 0.5625), button.getZ() + random(0.375, 0.625));
      }

      return new AABB(this.aimPoint, this.aimPoint);
   }

   private void turnTo(LocalPlayer player, AABB box, float slack) {
      Vec3 eye = SilentAim.sentEye(player);
      float[] step = RotationUtils.stepToBox(
         eye, box, SilentAim.sentYaw(player), SilentAim.sentPitch(player), (float)this.maxYaw.get() + slack, (float)this.maxPitch.get() + slack, 0.0F
      );
      float[] exact = RotationUtils.look(eye, box.getCenter());
      float yawGap = RotationUtils.wrapDegrees(exact[0] - step[0]);
      float pitchGap = exact[1] - step[1];
      if (Math.abs(yawGap) <= 1.0F && Math.abs(pitchGap) <= 1.0F) {
         step = new float[]{step[0] + yawGap, exact[1]};
      }

      float yaw = step[0];
      float pitch = Mth.clamp(step[1], -90.0F, 90.0F);
      if (this.aiming && !SilentAim.active()) {
         Debug.state("simonsays", "aim", "the aim was cleared under us — something else is fighting for it");
      }

      boolean unchanged = this.aiming && SilentAim.active() && Math.abs(SilentAim.yaw() - yaw) < 0.001F && Math.abs(SilentAim.pitch() - pitch) < 0.001F;
      if (!unchanged) {
         if (SilentAim.set(yaw, pitch, this)) {
            this.aiming = true;
            this.headingOnWire = false;
         } else {
            Debug.state("simonsays", "aim", "refused, held by " + SilentAim.holder());
         }
      }
   }

   @EventHandler
   private void onPostMotion(PostMotionEvent event) {
      if (this.aiming) {
         this.headingOnWire = true;
      }
   }

   private void progressed() {
      this.lastProgressAt = System.currentTimeMillis();
      this.lastOrderSize = SimonSaysSolver.clickOrder().size();
      this.lastNeeded = SimonSaysSolver.clickNeeded();
   }

   private boolean stalled(int size, int needed) {
      if (size == this.lastOrderSize && needed == this.lastNeeded) {
         if (System.currentTimeMillis() - this.lastProgressAt <= 8000L) {
            return false;
         } else {
            Chat.warn("Simon Says stopped: the device stopped responding. Press the rest by hand.");
            Logger.info("simon says stood down, button=" + (needed + 1) + " of=" + size + " stalledMs=8000");
            Debug.log("simonsays", "stalled on " + needed + "/" + size + ", last ray " + this.lastRay);
            this.releaseAim();
            SimonSaysSolver.reset();
            this.progressed();
            return true;
         }
      } else {
         this.progressed();
         return false;
      }
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundPlayerPositionPacket) {
         Minecraft.getInstance().execute(() -> {
            if (this.aiming) {
               this.releaseAim();
               this.rotationTicks = 0;
            }
         });
      }
   }

   private void releaseAim() {
      this.headingOnWire = false;
      this.lastRay = "none";
      this.aimFor = null;
      if (this.aiming) {
         this.aiming = false;
         SilentAim.release(this);
      }
   }

   private static double random(double min, double max) {
      double mult = Math.pow(10.0, 10.0);
      return Math.floor((Math.random() * (max - min) + min) * mult) / mult;
   }

   private static int clamp(int value, int min, int max) {
      return value < min ? min : Math.min(value, max);
   }

   @EventHandler
   private void onBlockUpdate(BlockUpdateEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null && this.inDungeon()) {
         if (event.pos().toShortString().equals(wanted())) {
            Debug.log(
               "simonsays",
               "target update pos="
                  + event.pos().toShortString()
                  + ", old="
                  + event.oldState().getBlock()
                  + ", next="
                  + event.newState().getBlock()
                  + ", needed="
                  + SimonSaysSolver.clickNeeded()
                  + ", order="
                  + SimonSaysSolver.clickOrder().size()
                  + ", serverTick="
                  + ServerClock.ticks()
            );
         }

         SimonSaysSolver.onBlockUpdate(minecraft.level, event.pos(), event.oldState(), event.newState());
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer() && this.autoStart.get()) {
         String plain = LEGACY.matcher(event.getMessage()).replaceAll("");
         if (plain.equals("[BOSS] Goldor: Who dares trespass into my domain?")) {
            Minecraft minecraft = Minecraft.getInstance();
            LocalPlayer player = minecraft.player;
            if (player != null && onDevice(player)) {
               if (minecraft.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(SimonSaysSolver.START_BUTTON)) {
                  long delay = Math.round(this.startDelay.get());
                  CompletableFuture.delayedExecutor(delay, TimeUnit.MILLISECONDS).execute(() -> minecraft.execute(() -> {
                     clickStart(minecraft);
                     TickTasks.scheduleServer(3, () -> clickStart(minecraft));
                     TickTasks.scheduleServer(5, () -> clickStart(minecraft));
                  }));
                  SimonSaysSolver.expectSkip();
                  Debug.log("simonsays", "auto start");
               }
            }
         }
      }
   }

   public String progressShown() {
      return this.popup != null && System.currentTimeMillis() <= this.popupUntil ? this.popup : null;
   }

   private void progress(Minecraft minecraft, int round) {
      String line = "SS " + round + "/5";
      if (this.progressChat.get() && !minecraft.hasSingleplayerServer() && minecraft.getConnection() != null) {
         minecraft.getConnection().sendCommand("pc " + line);
      }

      if (this.progressPopup.get()) {
         this.popup = line;
         this.popupUntil = System.currentTimeMillis() + 2000L;
         SkijaRenderer.wake();
      }

      Logger.info("simon says progress, round=" + round + "/5");
   }

   void drawPopup(float[] outSize, boolean preview) {
      Minecraft minecraft = Minecraft.getInstance();
      String text = this.popup != null && System.currentTimeMillis() <= this.popupUntil ? this.popup : null;
      if (text == null && this.popup != null) {
         this.popup = null;
      }

      if (text == null && preview) {
         text = "SS 3/5";
      }

      if (text != null && minecraft.player != null) {
         float size = 10.0F;
         float w = SkijaRenderer.textWidth(text, size) + 12.0F;
         float h = size + 8.0F;
         SkijaRenderer.rect(0.0F, 0.0F, w, h, -1341255402, 4.0F);
         SkijaRenderer.text(text, 6.0F, 4.0F, size, -1);
         outSize[0] = w;
         outSize[1] = h;
      } else {
         outSize[0] = 0.0F;
         outSize[1] = 0.0F;
      }
   }

   @EventHandler
   private void onWorldLoad(WorldEvent$Load event) {
      this.popup = null;
      SimonSaysSolver.onWorldLoad();
      this.rotationTicks = 0;
      this.releaseAim();
   }

   private static void clickStart(Minecraft minecraft) {
      LocalPlayer player = minecraft.player;
      if (player != null && I != null && I.active() && onDevice(player)) {
         if (minecraft.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(SimonSaysSolver.START_BUTTON)) {
            ((AccessorMinecraft)minecraft).ashfall$startUseItem();
         } else {
            Debug.log("simonsays", "auto start press skipped - the crosshair left the start button");
         }
      }
   }

   private static AABB blockShape(ClientLevel level, BlockPos pos) {
      BlockState state = level.getBlockState(pos);
      VoxelShape shape = state.getShape(level, pos);
      return shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos.getX(), pos.getY(), pos.getZ());
   }
}
