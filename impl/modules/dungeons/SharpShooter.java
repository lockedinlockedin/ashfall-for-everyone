package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.events.BlockUpdateEvent;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.modules.dungeons.leaps.LeapsModule;
import com.notmeower.client.impl.utils.HandTurn;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.impl.utils.SmoothView;
import com.notmeower.client.impl.utils.TickTasks;
import com.notmeower.client.impl.utils.HandTurn.Style;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class SharpShooter extends SubModule {
   public static SharpShooter I;
   public static final String DEBUG = "sharpshooter";
   private final StringSetting bow = this.register(
      new StringSetting("Sharp Shooter Bow", "Terminator")
         .movedFrom("Sharp Shooter", "Bow")
         .label("Bow")
         .describe("The bow it waits for you to hold. Part of the name is enough.")
   );
   private final BooleanSetting dungeonsOnly = this.register(
      new BooleanSetting("Sharp Shooter Dungeons only", true)
         .movedFrom("Sharp Shooter", "Dungeons only")
         .label("Dungeons only")
         .describe("Only works in floor seven's boss arena.")
   );
   private static final String BLATANT = "Blatant";
   private static final String LEGIT = "Legit";
   private final ModeSetting mode = this.register(
      new ModeSetting("Sharp Shooter Mode", "Blatant", "Blatant", "Legit")
         .label("Mode")
         .describe(
            "Blatant shoots each target the moment it lights. Legit turns onto it like a player would, and waits looking where the next one is likely to be."
         )
   );
   private final BooleanSetting silent = this.register(
      new BooleanSetting("Sharp Shooter Silent", true)
         .label("Silent")
         .visibleWhen(() -> this.mode.is("Legit"))
         .describe("Aims without moving your screen. Off, your own view turns, so you can watch the aim.")
   );
   private static final int[] ROWS = new int[]{126, 128, 130};
   private static final int[] COLS = new int[]{68, 66, 64};
   private static final double WALL_Z = 50.0;
   private static final List<SharpShooter.AimPoint> AIM_POINTS = new ArrayList();
   private static final Set<SharpShooter.Cell> EMERALD_CELLS = new HashSet();
   private static final Pattern DEVICE_COMPLETE;
   private static final Pattern LEGACY;
   private static final Pattern ATTACK_SPEED;
   private final Map<SharpShooter.Cell, Integer> scores = new HashMap();
   private final Set<SharpShooter.Cell> emeraldSpawned = new HashSet();
   private SharpShooter.AimPoint pendingAim;
   private Long pendingShotAt;
   private long lastShot;
   private boolean deviceDone;
   private volatile boolean rotated;
   private int releaseInHeads;
   private static final int REACTION_MIN = 1;
   private static final int REACTION_SPREAD = 2;
   private static final int HOLD_TICKS = 4;
   private static final float DRIFT_SHARE = 0.6F;
   private static final float REST_WITHIN = 0.25F;
   private static final double WALL_MARGIN = 0.5;
   private static final double JITTER_X = 0.05;
   private static final double JITTER_Y = 0.06;
   private static final float ARC_MIN = 0.25F;
   private static final float ARC_MAX = 1.2F;
   private static final float ARC_FULL_AT = 20.0F;
   private static final float HAND_BACK_SHARE = 0.5F;
   private static final float RELEASE_WITHIN = 2.5F;
   private final Random rng = new Random();
   private final HandTurn hand = new HandTurn();
   private boolean legitHeld;
   private float legitYaw;
   private float legitPitch;
   private boolean smoothViewOurs;
   private SharpShooter.AimPoint aimedFor;
   private Vec3 shotPoint;
   private int reactIn;
   private int heldTicks = 4;
   private SharpShooter.Cell lit;
   private SharpShooter.AimPoint predictedAim;
   private Vec3 predicted;
   private int predictedFor = -1;
   private Object turnGoal;
   private float turnFrom;
   private float arc;
   private static final Object HAND_BACK;

   public SharpShooter() {
      super("Sharp Shooter", true);
      this.toggle().movedFrom("Sharp Shooter", "enabled");
      I = this;
   }

   @Override
   protected void onDisable() {
      this.reset();
   }

   private boolean holdingBow(LocalPlayer player) {
      if (SilentSwap.isSilent()) {
         return false;
      } else {
         ItemStack held = player.getMainHandItem();
         if (held.isEmpty()) {
            return false;
         } else {
            String name = held.getHoverName().getString().toLowerCase(Locale.ROOT);
            return name.contains(this.bow.get().toLowerCase(Locale.ROOT));
         }
      }
   }

   public boolean onDevice(LocalPlayer player) {
      if (player.getY() != 127.0) {
         return false;
      } else {
         double dx = 63.5 - player.getX();
         double dz = 35.5 - player.getZ();
         return Math.sqrt(dx * dx + dz * dz) >= 0.5 ? false : !this.dungeonsOnly.get() || LocationUtils.inDungeonBoss() && LocationUtils.isFloor(7);
      }
   }

   private int score(int x, int y) {
      return (Integer)this.scores.getOrDefault(new SharpShooter.Cell(x, y), 2);
   }

   private static List<SharpShooter.AimPoint> adjacentAimPoints(int x, int y) {
      List<SharpShooter.AimPoint> adjacent = new ArrayList(2);

      for (SharpShooter.AimPoint aim : AIM_POINTS) {
         if (aim.y() == y && (aim.left() == x || aim.right() == x)) {
            adjacent.add(aim);
         }
      }

      return adjacent;
   }

   @EventHandler
   @Exclude(
      types = {
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.CALL_GRAPH_FLATTENING
      }
   )
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (this.rotated && --this.releaseInHeads <= 0) {
         this.rotated = false;
         SilentAim.release(this);
      }

      if (this.mode.is("Legit")) {
         this.legitTick(minecraft, player);
      } else {
         this.dropLegit();
         if (player != null && this.holdingBow(player) && this.onDevice(player) && !this.deviceDone) {
            long now = System.currentTimeMillis();
            if (!(now - this.lastShot < bowCooldownMs(minecraft))) {
               SharpShooter.AimPoint aim = this.pendingAim;
               if (aim != null) {
                  if (this.pendingShotAt == null || now - this.pendingShotAt >= 1000L) {
                     this.pendingShotAt = now;
                     this.shoot(minecraft, player, aim, 1);
                  }
               }
            }
         }
      }
   }

   @EventHandler
   @Exclude(
      types = {
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.CALL_GRAPH_FLATTENING
      }
   )
   private void onBlockUpdate(BlockUpdateEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && this.onDevice(player) && !this.deviceDone) {
         BlockPos pos = event.pos();
         if (pos.getZ() == 50) {
            SharpShooter.Cell key = new SharpShooter.Cell(pos.getX(), pos.getY());
            if (EMERALD_CELLS.contains(key)) {
               Block block = event.newState().getBlock();
               if (block == Blocks.EMERALD_BLOCK) {
                  this.emeraldSpawned.add(key);
                  this.aimedFor = null;
                  this.lit = key;
                  SharpShooter.AimPoint adjacent = null;
                  int best = Integer.MIN_VALUE;

                  for (SharpShooter.AimPoint aim : adjacentAimPoints(pos.getX(), pos.getY())) {
                     int neighbourX = aim.left() == pos.getX() ? aim.right() : aim.left();
                     int value = this.score(neighbourX, pos.getY());
                     if (adjacent == null || value > best) {
                        adjacent = aim;
                        best = value;
                     }
                  }

                  if (adjacent == null) {
                     return;
                  }

                  long now = System.currentTimeMillis();
                  if (!this.mode.is("Legit") && now - this.lastShot >= 250L) {
                     this.shoot(minecraft, player, adjacent, 2);
                     this.pendingAim = adjacent;
                     this.pendingShotAt = this.lastShot;
                  } else {
                     this.pendingAim = adjacent;
                     this.pendingShotAt = null;
                  }
               } else if (block == Blocks.BLUE_TERRACOTTA && this.emeraldSpawned.contains(key)) {
                  this.emeraldSpawned.remove(key);
                  this.scores.put(key, 0);

                  for (SharpShooter.AimPoint aimx : adjacentAimPoints(pos.getX(), pos.getY())) {
                     int neighbourX = aimx.left() == pos.getX() ? aimx.right() : aimx.left();
                     SharpShooter.Cell neighbour = new SharpShooter.Cell(neighbourX, pos.getY());
                     if (this.score(neighbourX, pos.getY()) == 2) {
                        this.scores.put(neighbour, 1);
                     }

                     if (aimx.equals(this.pendingAim)) {
                        this.pendingAim = null;
                        this.pendingShotAt = null;
                     }
                  }
               }
            }
         }
      }
   }

   @EventHandler
   @Exclude(
      types = {
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.CALL_GRAPH_FLATTENING
      }
   )
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer player = minecraft.player;
         if (player != null && this.onDevice(player) && !this.deviceDone && this.holdingBow(player)) {
            Matcher matcher = DEVICE_COMPLETE.matcher(LEGACY.matcher(event.getMessage()).replaceAll(""));
            if (matcher.find() && matcher.group(1).equals(player.getName().getString())) {
               this.deviceDone = true;
               Debug.log("sharpshooter", "device complete");
               leapOff();
            }
         }
      }
   }

   private static void leapOff() {
      LeapsModule leaps = LeapsModule.I;
      if (leaps != null && leaps.isEnabled() && leaps.auto.leapsAfterI4()) {
         TickTasks.schedule(1, leaps.auto::leapAfterI4);
      }
   }

   @EventHandler
   @Exclude(
      types = {
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.CALL_GRAPH_FLATTENING
      }
   )
   private void onPacket(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundPlayerPositionPacket) {
         Minecraft.getInstance().execute(() -> {
            if (this.rotated) {
               this.rotated = false;
               SilentAim.release(this);
            }

            if (this.legitHeld) {
               this.legitHeld = false;
               SilentAim.release(this);
            }
         });
      }
   }

   @EventHandler
   @Exclude(
      types = {
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.CALL_GRAPH_FLATTENING
      }
   )
   private void onWorldLoad(WorldEvent$Load event) {
      this.reset();
   }

   private void shoot(Minecraft minecraft, LocalPlayer player, SharpShooter.AimPoint aim, int holdHeads) {
      Vec3 target = new Vec3(aim.aimX() + 0.5 + random(-0.02, 0.02, 15), aim.y() + 0.9 + random(-0.001, 0.001, 15), 50.0);
      float[] heading = yawAndPitch(player, target);
      if (!SilentAim.set(RotationUtils.continuous(player, heading[0]), heading[1], this)) {
         Debug.log("sharpshooter", "silent aim held by something else, shot skipped");
      } else {
         this.rotated = true;
         this.releaseInHeads = holdHeads;
         this.lastShot = System.currentTimeMillis();
         use(minecraft, player, SilentAim.sentYaw(player), heading[1]);
         Debug.log("sharpshooter", String.format(Locale.ROOT, "shot at x=%d y=%d facing %.2f %.2f", aim.aimX(), aim.y(), heading[0], heading[1]));
      }
   }

   private void legitTick(Minecraft minecraft, LocalPlayer player) {
      if (player == null) {
         this.dropLegit();
      } else if (this.holdingBow(player) && this.onDevice(player) && !this.deviceDone) {
         boolean camera = !this.silent.get();
         if (camera) {
            if (this.legitHeld) {
               this.legitHeld = false;
               SilentAim.release(this);
            }

            if (SilentAim.active()) {
               return;
            }

            if (!SmoothView.on()) {
               SmoothView.set(true);
               this.smoothViewOurs = true;
            }
         } else {
            this.viewOff();
            if (!this.legitHeld) {
               this.legitYaw = player.getYRot();
               this.legitPitch = player.getXRot();
               this.hand.reset();
               this.turnGoal = null;
            }
         }

         SharpShooter.AimPoint aim = this.pendingAim;
         if (aim != null && this.aimedFor == null) {
            if (this.predictedAim == null
               || this.lit == null
               || this.lit.y() != this.predictedAim.y()
               || this.predictedAim.left() != this.lit.x() && this.predictedAim.right() != this.lit.x()) {
               this.shotPoint = this.pointFor(aim);
               this.reactIn = 1 + this.rng.nextInt(2);
            } else {
               aim = this.predictedAim;
               this.pendingAim = aim;
               this.shotPoint = this.predicted;
               this.reactIn = 0;
            }

            this.aimedFor = aim;
         } else if (aim == null) {
            this.aimedFor = null;
         }

         float share = 1.0F;
         Vec3 goal;
         if (aim != null) {
            goal = this.reactIn-- <= 0 ? this.shotPoint : null;
         } else {
            goal = this.prediction(camera ? player.getYRot() : this.legitYaw, camera ? player.getXRot() : this.legitPitch, player);
            share = 0.6F;
         }

         float fromYaw = camera ? player.getYRot() : this.legitYaw;
         float fromPitch = camera ? player.getXRot() : this.legitPitch;
         float[] to = new float[]{fromYaw, fromPitch};
         if (goal != null) {
            float[] look = yawAndPitch(player, goal);
            if (RotationUtils.angleBetween(fromYaw, fromPitch, look[0], look[1]) >= 0.25F) {
               to = this.turn(goal, fromYaw, fromPitch, look[0], look[1], share);
            }
         }

         if (camera) {
            player.setYRot(RotationUtils.continuous(player, to[0]));
            player.setXRot(to[1]);
         } else {
            if (!SilentAim.set(RotationUtils.continuous(player, to[0]), to[1], this)) {
               Debug.log("sharpshooter", "legit: silent aim held by " + SilentAim.holder() + ", waiting");
               this.legitHeld = false;
               return;
            }

            this.legitHeld = true;
            this.legitYaw = to[0];
            this.legitPitch = to[1];
         }

         this.heldTicks++;
         long now = System.currentTimeMillis();
         if (this.heldTicks >= 4 && now - this.lastShot >= bowCooldownMs(minecraft) && onWall(player, to[0], to[1])) {
            this.heldTicks = 0;
            this.lastShot = now;
            this.pendingShotAt = now;
            use(minecraft, player, SilentAim.sentYaw(player), SilentAim.sentPitch(player));
            Debug.log(
               "sharpshooter",
               String.format(
                  Locale.ROOT,
                  "legit shot facing %.2f %.2f, %s",
                  SilentAim.sentYaw(player),
                  SilentAim.sentPitch(player),
                  aim == null ? "waiting" : "on x=" + aim.aimX() + " y=" + aim.y()
               )
            );
         }
      } else {
         this.handBack(player);
      }
   }

   private float[] turn(Object key, float fromYaw, float fromPitch, float yaw, float pitch, float share) {
      float left = RotationUtils.angleBetween(fromYaw, fromPitch, yaw, pitch);
      if (key != this.turnGoal) {
         this.turnGoal = key;
         this.turnFrom = left;
         float size = 0.25F + this.rng.nextFloat() * 0.95000005F;
         this.arc = (this.rng.nextBoolean() ? size : -size) * Math.min(1.0F, left / 20.0F);
      }

      float progress = this.turnFrom <= 0.0F ? 1.0F : Mth.clamp(1.0F - left / this.turnFrom, 0.0F, 1.0F);
      float bowed = pitch + this.arc * Mth.sin((float) Math.PI * progress);
      float wantYaw = fromYaw + RotationUtils.wrapDegrees(yaw - fromYaw) * share;
      float wantPitch = Mth.clamp(fromPitch + (bowed - fromPitch) * share, -90.0F, 90.0F);
      return this.hand.next(fromYaw, fromPitch, wantYaw, wantPitch, Style.FLICK);
   }

   private void handBack(LocalPlayer player) {
      this.viewOff();
      if (!this.legitHeld) {
         this.dropLegit();
      } else {
         float camYaw = player.getYRot();
         float camPitch = player.getXRot();
         if (RotationUtils.angleBetween(this.legitYaw, this.legitPitch, camYaw, camPitch) > 2.5F) {
            float[] to = this.turn(HAND_BACK, this.legitYaw, this.legitPitch, camYaw, camPitch, 0.5F);
            if (SilentAim.set(RotationUtils.continuous(player, to[0]), to[1], this)) {
               this.legitYaw = to[0];
               this.legitPitch = to[1];
               return;
            }
         }

         this.dropLegit();
      }
   }

   private void dropLegit() {
      this.viewOff();
      if (this.legitHeld) {
         this.legitHeld = false;
         SilentAim.release(this);
      }

      this.hand.reset();
      this.turnGoal = null;
      this.aimedFor = null;
      this.predictedFor = -1;
      this.predictedAim = null;
      this.heldTicks = 4;
   }

   private void viewOff() {
      if (this.smoothViewOurs) {
         this.smoothViewOurs = false;
         SmoothView.set(false);
      }
   }

   private Vec3 prediction(float yaw, float pitch, LocalPlayer player) {
      int mask = 0;

      for (int row = 0; row < ROWS.length; row++) {
         for (int col = 0; col < COLS.length; col++) {
            if (this.candidate(COLS[col], ROWS[row])) {
               mask |= 1 << row * COLS.length + col;
            }
         }
      }

      if (mask == 0) {
         this.predictedAim = null;
         return null;
      } else {
         if (mask != this.predictedFor || this.predicted == null) {
            this.predictedFor = mask;
            SharpShooter.AimPoint best = null;
            int bestCover = 0;
            float bestTurn = Float.MAX_VALUE;

            for (SharpShooter.AimPoint aim : AIM_POINTS) {
               int cover = (this.candidate(aim.left(), aim.y()) ? 1 : 0) + (this.candidate(aim.right(), aim.y()) ? 1 : 0);
               if (cover != 0) {
                  float[] look = yawAndPitch(player, new Vec3(aim.aimX() + 0.5, aim.y() + 0.9, 50.0));
                  float turn = RotationUtils.angleBetween(yaw, pitch, look[0], look[1]);
                  if (cover > bestCover || cover == bestCover && turn < bestTurn) {
                     best = aim;
                     bestCover = cover;
                     bestTurn = turn;
                  }
               }
            }

            this.predictedAim = best;
            this.predicted = best == null ? null : this.pointFor(best);
         }

         return this.predicted;
      }
   }

   private boolean candidate(int x, int y) {
      return this.score(x, y) != 0 && !this.emeraldSpawned.contains(new SharpShooter.Cell(x, y));
   }

   private Vec3 pointFor(SharpShooter.AimPoint aim) {
      return new Vec3(aim.aimX() + 0.5 + this.spread(0.05), aim.y() + 0.9 + this.spread(0.06), 50.0);
   }

   private static boolean onWall(LocalPlayer player, float yaw, float pitch) {
      Vec3 eye = player.getEyePosition();
      Vec3 dir = RotationUtils.dir(yaw, pitch);
      if (dir.z <= 0.001) {
         return false;
      } else {
         double t = (50.0 - eye.z) / dir.z;
         double x = eye.x + dir.x * t;
         double y = eye.y + dir.y * t;
         return x >= COLS[2] - 0.5 && x <= COLS[0] + 1 + 0.5 && y >= ROWS[0] - 0.5 && y <= ROWS[2] + 1 + 0.5;
      }
   }

   private double spread(double half) {
      return (this.rng.nextDouble() * 2.0 - 1.0) * half;
   }

   private static float[] yawAndPitch(LocalPlayer player, Vec3 target) {
      Vec3 feet = player.position();
      double yaw = Math.atan2(target.z - feet.z, target.x - feet.x) * 180.0 / Math.PI - 90.0;
      if (yaw < -180.0) {
         yaw += 360.0;
      }

      if (yaw > 180.0) {
         yaw -= 360.0;
      }

      Vec3 eye = player.getEyePosition();
      double vx = target.x - eye.x;
      double vy = target.y - eye.y;
      double vz = target.z - eye.z;
      float pitch = (float)(-Math.atan2(vy, Math.sqrt(vx * vx + vz * vz)) * 180.0 / Math.PI);
      return new float[]{(float)yaw, pitch};
   }

   static void use(Minecraft minecraft, LocalPlayer player, float yaw, float pitch) {
      if (minecraft.gameMode != null && minecraft.level != null && minecraft.gameMode.getPlayerMode() != GameType.SPECTATOR) {
         MultiPlayerGameModeAccessor gameMode = (MultiPlayerGameModeAccessor)minecraft.gameMode;
         gameMode.ashfall$syncCarriedItem();
         gameMode.ashfall$startPrediction(minecraft.level, sequence -> {
            ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
            if (!player.getCooldowns().isOnCooldown(held)) {
               held.use(minecraft.level, player, InteractionHand.MAIN_HAND);
            }

            return new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, sequence, yaw, pitch);
         });
      }
   }

   static double bowCooldownMs(Minecraft minecraft) {
      Integer attackSpeed = attackSpeed(minecraft);
      return attackSpeed == null ? 10.0 : bowCooldownFor(attackSpeed);
   }

   static double bowCooldownFor(int attackSpeed) {
      return 10.0 / (1.0 + attackSpeed / 100.0) * 50.0;
   }

   static Integer attackSpeed(Minecraft minecraft) {
      ClientPacketListener connection = minecraft.getConnection();
      if (connection == null) {
         return null;
      } else {
         for (PlayerInfo info : connection.getListedOnlinePlayers()) {
            Component name = info.getTabListDisplayName();
            if (name != null) {
               Matcher matcher = ATTACK_SPEED.matcher(LEGACY.matcher(name.getString()).replaceAll(""));
               if (matcher.find()) {
                  try {
                     return Integer.parseInt(matcher.group(1));
                  } catch (NumberFormatException var7) {
                     return null;
                  }
               }
            }
         }

         return null;
      }
   }

   private static double random(double min, double max, int decimals) {
      double mult = Math.pow(10.0, decimals);
      return Math.floor((Math.random() * (max - min) + min) * mult) / mult;
   }

   public static boolean suppressingInput() {
      SharpShooter shooter = I;
      return shooter != null && shooter.active() && (shooter.rotated || shooter.legitHeld);
   }

   public String pending() {
      SharpShooter.AimPoint aim = this.pendingAim;
      return aim == null ? null : aim.aimX() + "," + aim.y();
   }

   public String predictedAim() {
      SharpShooter.AimPoint aim = this.predictedAim;
      return aim == null ? null : aim.aimX() + "," + aim.y();
   }

   public long lastShot() {
      return this.lastShot;
   }

   private void reset() {
      this.scores.clear();
      this.emeraldSpawned.clear();
      this.pendingAim = null;
      this.pendingShotAt = null;
      this.lastShot = 0L;
      this.deviceDone = false;
      this.rotated = false;
      this.releaseInHeads = 0;
      SilentAim.release(this);
      this.dropLegit();
   }

   static {
      for (int y : ROWS) {
         for (int i = 0; i + 1 < COLS.length; i++) {
            int a = COLS[i];
            int b = COLS[i + 1];
            AIM_POINTS.add(new SharpShooter.AimPoint((a + b) / 2, y, a, b));
         }

         for (int x : COLS) {
            EMERALD_CELLS.add(new SharpShooter.Cell(x, y));
         }
      }

      DEVICE_COMPLETE = Pattern.compile("^(.{1,16}) completed a device! \\((\\d)/(\\d)\\)$");
      LEGACY = Pattern.compile("(?i)§[0-9A-FK-OR]");
      ATTACK_SPEED = Pattern.compile("Attack Speed: \\+?(\\d+)");
      HAND_BACK = new Object();
   }

   private record AimPoint(int aimX, int y, int left, int right) {
   }

   private record Cell(int x, int y) {
   }
}
