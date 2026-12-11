package com.notmeower.client.autop3;

import com.notmeower.client.autop3.P3Use.1;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.dungeons.AutoP3Module;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.impl.utils.VanillaClick;
import com.notmeower.client.impl.utils.VanillaClick.Result;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(
   types = {
         ObfuscationTypes.DEBUG_STRIPPING,
         ObfuscationTypes.METHOD_INLINER,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING
   }
)
public final class P3Use {
   private static final int LAUNCH_TIMEOUT_TICKS = 30;
   private static final int MIN_LAUNCH_WAIT_TICKS = 8;
   private static final int[] LAUNCHES = new int[5];
   private static int launches;
   private static boolean useDropped;
   private static final int USE_TICK = 2;
   private static final int BONZO_USE_TICK = 1;
   private static final int CLICK_WAIT_TICKS = 4;
   private static final double FACE_INSET = 0.0625;
   private static final int AIM_TRIES = 8;
   private static P3Use.Phase phase = P3Use.Phase.OFF;
   private static float yaw;
   private static float pitch;
   private static Integer slot;
   private static String item;
   private static int ticks;
   private static boolean fired;
   private static int firedAt;
   private static boolean walkYielded;
   private static boolean launched;
   private static int velocitySeen;
   private static P3Action$Bonzo primed;
   private static int primedTicks;
   private static P3Action$Block placing;
   private static Vec3 aimPoint;
   private static boolean turning;
   private static int clickSettledAt = -1;

   private P3Use() {
   }

   public static boolean busy() {
      return phase != P3Use.Phase.OFF;
   }

   public static void prime(P3Action$Bonzo bonzo, LocalPlayer player) {
      if (phase == P3Use.Phase.OFF) {
         if (primed == bonzo) {
            primedTicks = 0;
         } else if (primed == null) {
            boolean walking = P3Walk.yieldAim();
            float toward = walking ? P3Walk.heading() : Float.NaN;
            if (!SilentAim.setToward(RotationUtils.continuous(player, bonzo.yaw()), bonzo.pitch(), P3Use.class, toward)) {
               Logger.info("p3 bonzo ring could not aim ahead of its crossing, holder=" + SilentAim.holder());
               if (walking) {
                  P3Walk.resumeAim(player);
               }
            } else {
               walkYielded = walking;
               primed = bonzo;
               primedTicks = 0;
               Debug.chat("autop3", String.format(Locale.ROOT, "bonzo: heading %.1f / %.1f a tick ahead of the ring", bonzo.yaw(), bonzo.pitch()));
            }
         }
      }
   }

   public static int launchWait() {
      if (launches == 0) {
         return 30;
      } else {
         int slowest = 0;

         for (int i = 0; i < Math.min(launches, LAUNCHES.length); i++) {
            slowest = Math.max(slowest, LAUNCHES[i]);
         }

         return Math.min(30, Math.max(8, slowest * 2 + 4));
      }
   }

   static void recordLaunch(int ticksAfterUse) {
      LAUNCHES[launches % LAUNCHES.length] = ticksAfterUse;
      launches++;
   }

   public static void forgetLaunches() {
      launches = 0;
   }

   public static void agePrime(LocalPlayer player) {
      if (primed != null && phase == P3Use.Phase.OFF) {
         if (++primedTicks > 1) {
            Logger.info("p3 bonzo ring's heading let go, reason=the ring was not crossed");
            primed = null;
            SilentAim.release(P3Use.class);
            resumeWalk(player);
         }
      }
   }

   public static boolean begin(P3Action action, LocalPlayer player) {
      reset();
      switch (action) {
         case P3Action$Boom boom:
            item = "Superboom TNT";
            slot = firstOf(player, "SUPERBOOM_TNT", "boom tnt");
            if (slot == null) {
               Chat.warn("A boom ring needs a Superboom or InfiniBoom TNT on your hotbar.");
               return false;
            }

            yaw = boom.yaw();
            pitch = boom.pitch();
            walkYielded = P3Walk.yieldAim();
            if (!SilentAim.set(RotationUtils.continuous(player, yaw), pitch, P3Use.class, !walkYielded)) {
               Logger.info("p3 boom ring could not aim, holder=" + SilentAim.holder());
               resumeWalk(player);
               return false;
            }

            phase = P3Use.Phase.BOOM;
            break;
         case P3Action$Bonzo bonzo:
            item = "Bonzo's Staff";
            slot = firstOf(player, "BONZO_STAFF", "bonzo's staff");
            if (slot == null) {
               Chat.warn("A bonzo ring needs a Bonzo's Staff on your hotbar.");
               return false;
            }

            yaw = bonzo.yaw();
            pitch = bonzo.pitch();
            if (!AutoP3Module.fixesBonzo(bonzo)) {
               walkYielded = P3Walk.yieldAim();
               if (!SilentAim.set(RotationUtils.continuous(player, yaw), pitch, P3Use.class, !walkYielded)) {
                  Logger.info("p3 bonzo ring could not aim, holder=" + SilentAim.holder());
                  resumeWalk(player);
                  return false;
               }

               phase = P3Use.Phase.SHOT;
            } else {
               P3Walk.release();
               if (!SilentAim.set(RotationUtils.continuous(player, yaw), pitch, P3Use.class, false)) {
                  Logger.info("p3 bonzo ring could not aim, holder=" + SilentAim.holder());
                  return false;
               }

               velocitySeen = P3Freeze.velocities();
               P3Freeze.hold();
               phase = P3Use.Phase.BONZO;
            }
            break;
         case P3Action$Block block:
            if (!beginPlace(block, player)) {
               return false;
            }
            break;
         default:
            return false;
      }

      if (phase == P3Use.Phase.PLACE && !turning) {
         Debug.chat("autop3", String.format(Locale.ROOT, "block: placing without turning, %s in slot %d", item, slot + 1));
      } else {
         Debug.chat("autop3", String.format(Locale.ROOT, "%s: aiming %.1f / %.1f, %s in slot %d", name(), yaw, pitch, item, slot + 1));
      }

      return true;
   }

   private static boolean beginPlace(P3Action$Block block, LocalPlayer player) {
      item = block.item();
      if (item.isEmpty()) {
         Chat.warn("A block ring has no block recorded. Add it again while holding the block.");
         return false;
      } else {
         slot = blockSlot(player, item);
         if (slot == null) {
            Chat.warn("A block ring needs " + item + " on your hotbar.");
            return false;
         } else {
            Level level = player.level();
            BlockPos target = block.target();
            BlockState there = level.getBlockState(target);
            if (!there.canBeReplaced()) {
               Logger.info("p3 block ring skipped, reason=cell taken target=" + target.toShortString() + " state=" + there.getBlock().getDescriptionId());
               return false;
            } else {
               BlockState against = level.getBlockState(block.against());
               if (!against.isAir() && !against.canBeReplaced() && against.getFluidState().isEmpty()) {
                  float[] look = aimAtFace(level, block, SilentAim.sentEye(player), HitVectors.interactionRange(player));
                  if (look == null) {
                     Logger.info(
                        "p3 block ring skipped, reason=face out of sight or reach against="
                           + block.against().toShortString()
                           + " face="
                           + block.face().getName()
                     );
                     return false;
                  } else {
                     yaw = look[0];
                     pitch = look[1];
                     placing = block;
                     clickSettledAt = -1;
                     turning = AutoP3Module.I == null || AutoP3Module.I.rotatesToPlace();
                     if (!turning) {
                        phase = P3Use.Phase.PLACE;
                        return true;
                     } else {
                        walkYielded = P3Walk.yieldAim();
                        if (!SilentAim.set(RotationUtils.continuous(player, yaw), pitch, P3Use.class, !walkYielded)) {
                           Logger.info("p3 block ring could not aim, holder=" + SilentAim.holder());
                           resumeWalk(player);
                           return false;
                        } else {
                           phase = P3Use.Phase.PLACE;
                           return true;
                        }
                     }
                  }
               } else {
                  Logger.info("p3 block ring skipped, reason=nothing to place against against=" + block.against().toShortString());
                  return false;
               }
            }
         }
      }
   }

   private static float[] aimAtFace(Level level, P3Action$Block block, Vec3 eye, double reach) {
      BlockPos against = block.against();
      VoxelShape shape = level.getBlockState(against).getShape(level, against);
      if (shape.isEmpty()) {
         return null;
      } else {
         AABB box = shape.bounds().move(against);
         Direction face = block.face();
         ThreadLocalRandom random = ThreadLocalRandom.current();

         for (int attempt = 0; attempt < 8; attempt++) {
            Vec3 point = attempt == 0 && aimPoint != null ? aimPoint : pointOn(box, face, random);
            float[] look = RotationUtils.look(eye, point);
            Vec3 end = eye.add(RotationUtils.dir(look[0], look[1]).scale(reach));
            BlockHitResult hit = shape.clip(eye, end, against);
            if (hit != null && hit.getDirection() == face && HitVectors.rayReaches(eye, look[0], look[1], against, reach)) {
               aimPoint = point;
               return look;
            }
         }

         return null;
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static Vec3 pointOn(AABB box, Direction face, ThreadLocalRandom random) {
      double x = spread(box.minX, box.maxX, random);
      double y = spread(box.minY, box.maxY, random);
      double z = spread(box.minZ, box.maxZ, random);
      boolean positive = face.getAxisDirection() == AxisDirection.POSITIVE;

      return switch (1.$SwitchMap$net$minecraft$core$Direction$Axis[face.getAxis().ordinal()]) {
         case 1 -> new Vec3(positive ? box.maxX : box.minX, y, z);
         case 2 -> new Vec3(x, positive ? box.maxY : box.minY, z);
         case 3 -> new Vec3(x, y, positive ? box.maxZ : box.minZ);
         default -> throw new MatchException(null, null);
      };
   }

   private static double spread(double min, double max, ThreadLocalRandom random) {
      double low = min + 0.0625;
      double high = max - 0.0625;
      return high > low ? random.nextDouble(low, high) : (min + max) / 2.0;
   }

   public static boolean onTick(LocalPlayer player) {
      if (phase == P3Use.Phase.OFF) {
         return true;
      } else {
         ticks++;

         return switch (phase) {
            case BOOM, SHOT -> boomTick(player);
            case BONZO -> bonzoTick(player);
            case PLACE -> placeTick(player);
            default -> true;
         };
      }
   }

   private static boolean placeTick(LocalPlayer player) {
      if (!fired) {
         if (ticks < 2) {
            return false;
         } else {
            Minecraft minecraft = Minecraft.getInstance();
            if (!VanillaClick.ready(minecraft)) {
               if (ticks - 2 >= 4) {
                  Logger.info("p3 block ring gave up, reason=right click delay never ran out");
                  finish(player);
                  return true;
               } else {
                  return false;
               }
            } else {
               if (ticks > 2) {
                  Logger.info("p3 block ring waited for the right click delay, ticks=" + (ticks - 2));
               }

               if (player.getBoundingBox().intersects(new AABB(placing.target()))) {
                  Logger.info("p3 block ring skipped, reason=you are in the cell target=" + placing.target().toShortString());
                  finish(player);
                  return true;
               } else {
                  float[] look = aimAtFace(player.level(), placing, SilentAim.sentEye(player), HitVectors.interactionRange(player));
                  if (look == null) {
                     Logger.info(
                        "p3 block ring skipped, reason=face out of sight or reach at the click against="
                           + placing.against().toShortString()
                           + " face="
                           + placing.face().getName()
                     );
                     finish(player);
                     return true;
                  } else if (turning && !SilentAim.set(RotationUtils.continuous(player, look[0]), look[1], P3Use.class, !walkYielded)) {
                     Logger.info("p3 block ring lost its aim before the click, holder=" + SilentAim.holder());
                     finish(player);
                     return true;
                  } else {
                     fired = true;
                     firedAt = ticks;
                     Integer now = blockSlot(player, item);
                     SilentSwap.useSlot(now != null ? now : slot, "block", turning ? P3Use::place : P3Use::placeUnturned, () -> {
                        Logger.info("p3 block ring's swap was dropped, holder=" + SilentSwap.holder());
                        clickSettledAt = ticks;
                     });
                     return false;
                  }
               }
            }
         }
      } else if (clickSettledAt >= 0 && ticks > clickSettledAt) {
         finish(player);
         return true;
      } else {
         return false;
      }
   }

   private static void place() {
      clickSettledAt = ticks;
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      P3Action$Block block = placing;
      if (player != null && minecraft.gameMode != null && minecraft.level != null && block != null) {
         if (!(player.getMainHandItem().getItem() instanceof BlockItem)) {
            Logger.info("p3 block ring did not click, reason=not holding a block held=" + player.getMainHandItem().getHoverName().getString());
         } else {
            Result click = VanillaClick.rightClick(
               minecraft,
               player,
               pick -> pick instanceof BlockHitResult hit
                  && hit.getType() == Type.BLOCK
                  && hit.getBlockPos().equals(block.against())
                  && hit.getDirection() == block.face()
            );
            if (!click.clicked()) {
               Logger.info("p3 block ring did not click, reason=pick missed the face pick=" + describe(click.pick()));
            } else {
               boolean shown = !minecraft.level.getBlockState(block.target()).canBeReplaced();
               Debug.chat(
                  "autop3",
                  String.format(
                     Locale.ROOT,
                     "block: clicked %s %s at %.1f / %.1f, %s",
                     block.against().toShortString(),
                     block.face().getName(),
                     SilentAim.sentYaw(player),
                     SilentAim.sentPitch(player),
                     shown ? "the block is up" : "vanilla placed nothing"
                  )
               );
            }
         }
      }
   }

   private static void placeUnturned() {
      clickSettledAt = ticks;
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      P3Action$Block block = placing;
      Vec3 point = aimPoint;
      if (player != null && minecraft.gameMode != null && minecraft.level != null && block != null && point != null) {
         if (!(player.getMainHandItem().getItem() instanceof BlockItem)) {
            Logger.info("p3 block ring did not click, reason=not holding a block held=" + player.getMainHandItem().getHoverName().getString());
         } else {
            boolean clicked = VanillaClick.useOn(minecraft, player, new BlockHitResult(point, block.face(), block.against(), false));
            boolean shown = !minecraft.level.getBlockState(block.target()).canBeReplaced();
            Debug.chat(
               "autop3",
               String.format(
                  Locale.ROOT,
                  "block: clicked %s %s without turning, %s%s",
                  block.against().toShortString(),
                  block.face().getName(),
                  shown ? "the block is up" : "vanilla placed nothing",
                  clicked ? "" : " (vanilla refused the click)"
               )
            );
         }
      }
   }

   private static String describe(HitResult pick) {
      if (pick instanceof BlockHitResult hit && hit.getType() == Type.BLOCK) {
         return hit.getBlockPos().toShortString() + " " + hit.getDirection().getName();
      } else {
         return pick == null ? "nothing" : pick.getType().name().toLowerCase(Locale.ROOT);
      }
   }

   private static boolean boomTick(LocalPlayer player) {
      if (!fired) {
         if (ticks >= 2) {
            fire(player);
         }

         return false;
      } else if (ticks <= firedAt) {
         return false;
      } else {
         finish(player);
         return true;
      }
   }

   private static boolean bonzoTick(LocalPlayer player) {
      if (launched) {
         finish(player);
         return true;
      } else if (!fired) {
         if (ticks >= 1) {
            P3Freeze.hold();
            fire(player);
         }

         return false;
      } else if (useDropped) {
         Logger.info("p3 bonzo ring let go, reason=the staff swap was dropped holder=" + SilentSwap.holder());
         finish(player);
         return true;
      } else if (P3Freeze.velocities() != velocitySeen) {
         P3Freeze.release();
         launched = true;
         recordLaunch(ticks - firedAt);
         Debug.chat("autop3", "bonzo: launched " + (ticks - firedAt) + " tick(s) after the staff, by " + P3Freeze.lastLaunch());
         return false;
      } else if (!P3Freeze.holding()) {
         Logger.info("p3 bonzo ring's freeze released before a launch, ticks=" + (ticks - firedAt));
         finish(player);
         return true;
      } else if (ticks - firedAt > launchWait()) {
         Logger.info("p3 bonzo ring gave up, reason=no launch waitedMs=" + launchWait() * 50 + " causes=no mana, cooldown, or a shot that burst out of reach");
         finish(player);
         return true;
      } else {
         return false;
      }
   }

   private static void fire(LocalPlayer player) {
      fired = true;
      firedAt = ticks;
      Integer now = phase == P3Use.Phase.BOOM ? firstOf(player, "SUPERBOOM_TNT", "boom tnt") : firstOf(player, "BONZO_STAFF", "bonzo's staff");
      if (now == null) {
         now = slot;
      }

      SilentSwap.useSlot(now, phase == P3Use.Phase.BOOM ? "boom" : "bonzo", P3Use::use, () -> useDropped = true);
   }

   private static void use() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && minecraft.gameMode != null && minecraft.level != null) {
         float useYaw = SilentAim.heldBy(P3Use.class) ? SilentAim.yaw() : RotationUtils.continuous(player, yaw);
         float usePitch = SilentAim.heldBy(P3Use.class) ? SilentAim.pitch() : pitch;
         MultiPlayerGameModeAccessor gameMode = (MultiPlayerGameModeAccessor)minecraft.gameMode;
         gameMode.ashfall$syncCarriedItem();
         gameMode.ashfall$startPrediction(minecraft.level, sequence -> new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, sequence, useYaw, usePitch));
         if (phase != P3Use.Phase.BONZO) {
            SilentAim.told(player, useYaw, usePitch);
         }

         Debug.chat("autop3", String.format(Locale.ROOT, "%s: used %s at %.1f / %.1f", phase == P3Use.Phase.BOOM ? "boom" : "bonzo", item, useYaw, usePitch));
      }
   }

   private static void finish(LocalPlayer player) {
      P3Freeze.release();
      SilentAim.release(P3Use.class);
      resumeWalk(player);
      phase = P3Use.Phase.OFF;
      fired = false;
      launched = false;
      placing = null;
      aimPoint = null;
      clickSettledAt = -1;
   }

   private static void resumeWalk(LocalPlayer player) {
      if (walkYielded) {
         walkYielded = false;
         if (player != null) {
            P3Walk.resumeAim(player);
         }
      }
   }

   public static void reset() {
      P3Freeze.release();
      SilentAim.release(P3Use.class);
      resumeWalk(Minecraft.getInstance().player);
      phase = P3Use.Phase.OFF;
      ticks = 0;
      fired = false;
      firedAt = 0;
      launched = false;
      slot = null;
      item = null;
      placing = null;
      aimPoint = null;
      clickSettledAt = -1;
      primed = null;
      useDropped = false;
   }

   private static Integer firstOf(LocalPlayer player, String id, String name) {
      Integer found = Hotbar.slotOfId(player, id);
      return found != null ? found : Hotbar.slotOf(player, name);
   }

   private static Integer blockSlot(LocalPlayer player, String item) {
      Integer found = firstOf(player, item, item);
      return found != null && player.getInventory().getItem(found).getItem() instanceof BlockItem ? found : null;
   }

   private static String name() {
      return switch (phase) {
         case OFF -> "off";
         case BOOM -> "boom";
         case BONZO, SHOT -> "bonzo";
         case PLACE -> "block";
      };
   }

   @Exclude(
      types = {
            ObfuscationTypes.ACCESS_OBFUSCATION,
            ObfuscationTypes.ARITHMETIC_OBFUSCATION,
            ObfuscationTypes.NUMBER_POOLER,
            ObfuscationTypes.REFERENCE_OBFUSCATION,
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.VIRTUALIZER
      }
   )
   @Include(
      types = {
            ObfuscationTypes.DEBUG_STRIPPING,
            ObfuscationTypes.METHOD_INLINER,
            ObfuscationTypes.FLOW_OBFUSCATION,
            ObfuscationTypes.NUMBER_OBFUSCATION,
            ObfuscationTypes.CALL_GRAPH_FLATTENING,
            ObfuscationTypes.METHOD_SALTING
      }
   )
   private static enum Phase {
      OFF,
      BOOM,
      BONZO,
      SHOT,
      PLACE;
   }
}
