package com.notmeower.client.impl.modules.rift;

import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.mixin.AccessorMinecraft;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Direction.Axis;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display.BlockDisplay;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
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
final class TinyDancer {
   private static final AABB ROOM = new AABB(-267.0, 32.0, -110.0, -260.0, 40.0, -102.0);
   private static final String[] STEPS = new String[]{
      "move",
      "move",
      "move",
      "move",
      "move",
      "sneak",
      "stand",
      "sneak",
      "stand",
      "sneak",
      "stand",
      "sneak",
      "stand",
      "sneak jump",
      "jump",
      "sneak",
      "stand",
      "sneak jump",
      "jump",
      "sneak",
      "stand",
      "sneak jump",
      "jump",
      "sneak",
      "stand",
      "sneak jump",
      "jump",
      "sneak",
      "stand",
      "sneak jump",
      "jump",
      "sneak",
      "stand",
      "sneak jump punch",
      "jump punch",
      "sneak punch",
      "punch",
      "sneak jump punch",
      "jump punch",
      "sneak punch",
      "punch",
      "sneak jump punch",
      "jump punch",
      "sneak punch",
      "punch",
      "sneak jump punch",
      "jump punch",
      "sneak punch",
      "punch"
   };
   private static final TinyDancer.Pad[] CYCLE = new TinyDancer.Pad[]{TinyDancer.Pad.BLUE, TinyDancer.Pad.RED, TinyDancer.Pad.PINK, TinyDancer.Pad.GREEN};
   private static final long BEAT_NANOS = 1000000000L;
   private static final long JUMP_LEAD = 150000000L;
   private static final long PUNCH_LEAD = 50000000L;
   private static volatile long punchCueAt;
   private static long seenPunchCue;
   private static final long PUNCH_HANDOVER = 40000000L;
   private static final long PUNCH_BEAT = 1000000000L;
   private static long punchOffset;
   private static long ping;
   private static Vec3 target;
   private static int blind;
   private static final int BLIND_TICKS = 60;
   private static volatile long successAt;
   private static volatile long failureAt;
   private static long seenSuccess;
   private static long seenFailure;
   private static volatile boolean inRoom;
   private static int step;
   private static long checkAt;
   private static boolean acted;
   private static boolean finished;
   private static boolean driving;
   private static boolean forward;
   private static boolean backward;
   private static boolean left;
   private static boolean right;
   private static boolean jump;
   private static boolean sneak;
   private static boolean sprint;
   private static float frame;
   private static final double STILL = 0.03;
   private static final double GROUND_KEEP = 0.546;
   private static final double BRAKE = 0.08;
   private static long beatAt;
   private static long arrivedAt;
   private static long actedAt;
   private static double actedSpeed;
   private static long punchedAt;
   private static long punchBeat;
   private static long punchCue;
   private static long punchAt;
   private static volatile String serverSaid;
   private static final Object AIM = new Object();
   private static boolean aiming;
   private static float yawRemainder;
   private static final float MAX_TURN = 60.0F;
   private static final float EASE = 0.6F;

   private TinyDancer() {
   }

   static void onChat(String line) {
      if (inRoom && (line.startsWith("You didn't") || line.startsWith("You weren't"))) {
         serverSaid = line;
         failureAt = System.nanoTime();
      }
   }

   static void onPacket(Packet<?> packet) {
      if (inRoom) {
         Component text = packet instanceof ClientboundSetTitleTextPacket title
            ? title.text()
            : (
               packet instanceof ClientboundSetSubtitleTextPacket subtitle
                  ? subtitle.text()
                  : (packet instanceof ClientboundSetActionBarTextPacket bar ? bar.text() : null)
            );
         if (text != null) {
            if (text.getString().replaceAll("§.", "").trim().equals("Punch!")) {
               punchCueAt = System.nanoTime();
            }
         } else {
            Holder<SoundEvent> sound;
            float pitch;
            float volume;
            if (packet instanceof ClientboundSoundPacket played) {
               sound = played.getSound();
               pitch = played.getPitch();
               volume = played.getVolume();
            } else {
               if (!(packet instanceof ClientboundSoundEntityPacket played)) {
                  return;
               }

               sound = played.getSound();
               pitch = played.getPitch();
               volume = played.getVolume();
            }

            String name = ((SoundEvent)sound.value()).location().getPath();
            if (!name.equals("block.note_block.bass") || volume != 1.0F || pitch != 0.6984127F && pitch != 0.52380955F) {
               if (name.equals("entity.player.burp") && volume == 0.8F || name.equals("entity.player.levelup") && pitch == 1.8412699F && volume == 1.0F) {
                  failureAt = System.nanoTime();
               }
            } else {
               successAt = System.nanoTime();
            }
         }
      }
   }

   static void tick(LocalPlayer player, boolean on, long pingNanos, boolean debug, long punchOffsetNanos) {
      punchOffset = punchOffsetNanos;
      ping = pingNanos;
      boolean room = on && player != null && LocationUtils.isCurrentArea(Island.RIFT) && ROOM.contains(player.position());
      if (!room) {
         if (inRoom) {
            stop();
         }
      } else {
         if (!inRoom) {
            inRoom = true;
            step = 0;
            checkAt = 0L;
            finished = false;
            blind = 0;
            seenSuccess = successAt;
            seenFailure = failureAt;
            seenPunchCue = punchCueAt;
         }

         long failed = failureAt;
         if (failed != seenFailure) {
            seenFailure = failed;
            if (debug && step > 0) {
               Chat.warn(report(player, pingNanos));
            }

            step = 0;
            checkAt = 0L;
            finished = false;
            target = null;
            punchAt = 0L;
         }

         long passed = successAt;
         if (passed != seenSuccess) {
            seenSuccess = passed;
            if (finished) {
               finished = false;
               step = 0;
            }

            if (step == 0) {
               Logger.info("tiny dancer: first beat heard, dancing");
            }

            step++;
            checkAt = passed + 1000000000L - pingNanos;
            beatAt = passed;
            arrivedAt = 0L;
            actedAt = 0L;
            actedSpeed = 0.0;
            acted = false;
            target = null;
            if (step >= STEPS.length) {
               finished = true;
               Logger.info("tiny dancer: full dance done");
            }
         }

         long cue = punchCueAt;
         if (cue != seenPunchCue) {
            seenPunchCue = cue;
            if (punchAt != 0L || punchedAt != 0L) {
               punchCue = cue;
            }
         }

         if (punchAt != 0L && System.nanoTime() >= punchAt) {
            punchAt = 0L;
            punch(player, System.nanoTime());
         }

         if (!finished && step != 0) {
            drive(player, System.nanoTime());
         } else {
            driving = false;
            letGo();
         }
      }
   }

   private static void drive(LocalPlayer player, long now) {
      String order = STEPS[step];
      TinyDancer.Pad wanted = CYCLE[(step - 1) % CYCLE.length];
      if (target == null) {
         target = findPad(player, wanted);
      }

      Vec3 pad = target;
      if (pad == null) {
         driving = false;
         letGo();
         if (++blind == 60) {
            Chat.warn("Tiny Dancer can't see the " + wanted.name().toLowerCase(Locale.ROOT) + " pad yet.");
         }
      } else {
         Vec3 feet = player.position();
         double dx = pad.x - feet.x;
         double dz = pad.z - feet.z;
         double away = Math.sqrt(dx * dx + dz * dz);
         Vec3 motion = player.getDeltaMovement();
         double speed = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
         boolean onPad = Math.abs(dx) < 0.5 && Math.abs(dz) < 0.5;
         if (onPad && arrivedAt == 0L) {
            arrivedAt = now;
         }

         sprint = false;
         right = false;
         left = false;
         backward = false;
         forward = false;
         boolean clicking = punchAt != 0L && now >= punchAt - 40000000L;
         if (clicking) {
            letGo();
         }

         if (!onPad && clicking) {
            keys(dx, dz, away * 0.38);
         } else if (!onPad) {
            frame = turn(player, (float)Math.toDegrees(Math.atan2(-dx, dz)));
            if (away > speed / 0.45399999999999996) {
               keys(dx, dz, away * 0.38);
            }
         } else if (speed > 0.08) {
            keys(-motion.x, -motion.z, speed * 0.38);
         } else {
            letGo();
         }

         boolean crouch = order.contains("sneak");
         boolean hop = order.contains("jump");
         boolean hit = order.contains("punch");
         jump = false;
         if (!hop && !hit) {
            sneak = crouch && (onPad || checkAt != 0L && now >= checkAt - 150000000L);
            if (sneak && actedAt == 0L) {
               actedAt = now;
               actedSpeed = speed;
            }
         } else {
            long lead = hop ? 150000000L : 50000000L;
            boolean ready = onPad && (!hop || speed <= 0.03);
            boolean due = (ready || checkAt != 0L && now >= checkAt - lead) && (!hop || player.onGround());
            if (due && !acted) {
               acted = true;
               actedAt = now;
               actedSpeed = speed;
               jump = hop;
               if (hit) {
                  punchAt = beatAt + 1000000000L + punchOffset - ping;
                  punchBeat = beatAt;
                  punchedAt = 0L;
                  punchCue = 0L;
               }
            }

            sneak = crouch && acted;
         }

         sprint = !onPad && forward && !left && !right && !sneak;
         driving = true;
      }
   }

   private static Vec3 findPad(LocalPlayer player, TinyDancer.Pad wanted) {
      Level level = player.level();
      int under = Mth.floor(player.getY() - 0.2);
      Vec3 eye = player.getEyePosition();
      List<Vec3> tops = new ArrayList();

      for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(ROOM.minX, under, ROOM.minZ), BlockPos.containing(ROOM.maxX, under + 1, ROOM.maxZ))) {
         BlockState state = level.getBlockState(pos);
         if (!state.isAir()
            && state.getFluidState().isEmpty()
            && padOf(state.getMapColor(level, pos)) == wanted
            && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) {
            VoxelShape shape = state.getShape(level, pos);
            if (!shape.isEmpty()) {
               tops.add(new Vec3(pos.getX() + 0.5, pos.getY() + shape.max(Axis.Y), pos.getZ() + 0.5));
            }
         }
      }

      for (BlockDisplay display : level.getEntitiesOfClass(BlockDisplay.class, ROOM)) {
         if (padOf(display.getBlockState().getMapColor(level, display.blockPosition())) == wanted) {
            tops.add(new Vec3(display.getX() + 0.5, display.getY() + 1.0, display.getZ() + 0.5));
         }
      }

      tops.sort(Comparator.comparingDouble(topx -> topx.distanceToSqr(eye)));

      for (Vec3 top : tops) {
         BlockHitResult ray = level.clip(new ClipContext(eye, top.add(0.0, 0.1, 0.0), Block.COLLIDER, Fluid.NONE, player));
         if (ray.getType() == Type.MISS) {
            return top;
         }
      }

      return null;
   }

   private static TinyDancer.Pad padOf(MapColor colour) {
      if (colour == MapColor.COLOR_GREEN
         || colour == MapColor.COLOR_LIGHT_GREEN
         || colour == MapColor.TERRACOTTA_GREEN
         || colour == MapColor.TERRACOTTA_LIGHT_GREEN
         || colour == MapColor.GRASS
         || colour == MapColor.PLANT
         || colour == MapColor.EMERALD) {
         return TinyDancer.Pad.GREEN;
      } else if (colour == MapColor.COLOR_BLUE
         || colour == MapColor.COLOR_LIGHT_BLUE
         || colour == MapColor.TERRACOTTA_BLUE
         || colour == MapColor.TERRACOTTA_LIGHT_BLUE
         || colour == MapColor.LAPIS
         || colour == MapColor.WATER) {
         return TinyDancer.Pad.BLUE;
      } else if (colour == MapColor.COLOR_RED || colour == MapColor.TERRACOTTA_RED || colour == MapColor.NETHER || colour == MapColor.FIRE) {
         return TinyDancer.Pad.RED;
      } else {
         return colour != MapColor.COLOR_PINK
               && colour != MapColor.COLOR_MAGENTA
               && colour != MapColor.TERRACOTTA_PINK
               && colour != MapColor.TERRACOTTA_MAGENTA
            ? null
            : TinyDancer.Pad.PINK;
      }
   }

   private static String report(LocalPlayer player, long pingNanos) {
      String order = STEPS[step];
      String pad = CYCLE[(step - 1) % CYCLE.length].name().toLowerCase(Locale.ROOT);
      long check = 1000000000L - pingNanos;
      StringBuilder line = new StringBuilder("Tiny Dancer failed step ")
         .append(step)
         .append('/')
         .append(STEPS.length - 1)
         .append(" (")
         .append(order)
         .append(" on ")
         .append(pad)
         .append("): ");
      String likely;
      if (target == null) {
         line.append("pad never seen");
         likely = "it never found the pad";
      } else {
         Vec3 feet = player.position();
         double dx = feet.x - target.x;
         double dz = feet.z - target.z;
         boolean on = Math.abs(dx) < 0.5 && Math.abs(dz) < 0.5;
         line.append(on ? "on the pad" : String.format(Locale.ROOT, "off the pad by %.2f, %.2f", dx, dz));
         line.append(", arrived ").append(ms(arrivedAt)).append(", acted ").append(ms(actedAt));
         if (actedAt != 0L) {
            line.append(String.format(Locale.ROOT, " at %.2f b/t", actedSpeed));
         }

         if (punchedAt != 0L || punchAt != 0L) {
            long due = punchAt != 0L ? punchAt : 0L;
            line.append(", \"Punch!\" at ")
               .append(punchCue == 0L ? "?" : (punchCue - punchBeat) / 1000000L + "ms")
               .append(", punched ")
               .append(punchedAt == 0L ? "never" : (punchedAt - punchBeat) / 1000000L + "ms")
               .append(" after its step's beat");
            if (punchCue != 0L) {
               if (punchedAt != 0L) {
                  line.append(", landed ~").append((punchedAt + ping - punchCue) / 1000000L).append("ms after \"Punch!\"");
               }

               line.append(", window shut ~").append((failureAt - punchCue) / 1000000L).append("ms after \"Punch!\"");
            }
         }

         line.append(", check at ").append(check / 1000000L).append("ms, ping ").append(pingNanos / 1000000L).append("ms");
         boolean needsAction = !order.equals("move") && !order.equals("stand");
         if (arrivedAt == 0L) {
            likely = "it never reached the pad";
         } else if (arrivedAt - beatAt > check) {
            likely = "it reached the pad after the check";
         } else if (needsAction && actedAt == 0L) {
            likely = "it never did the action";
         } else if (needsAction && actedAt - beatAt > check) {
            likely = "the action went after the check (raise Ping)";
         } else if (serverSaid != null && serverSaid.contains("punch")) {
            likely = punchedAt == 0L && punchAt != 0L
               ? "it failed before the punch went out (lower Punch Offset)"
               : (
                  punchedAt == 0L
                     ? "the punch never went out"
                     : "the punch missed its window (landed after the window shut: lower Punch Offset or raise Ping; landed well before \"Punch!\": raise Punch Offset)"
               );
         } else if (!on) {
            likely = order.contains("jump") ? "the jump carried it off the pad" : "it slid off the pad";
         } else {
            likely = "all on time here; the server may want it earlier (raise Ping)";
         }
      }

      line.append(". Likely: ").append(likely).append('.');
      if (serverSaid != null) {
         line.append(" Server: \"").append(serverSaid).append('"');
         serverSaid = null;
      }

      return line.toString();
   }

   private static String ms(long at) {
      return at == 0L ? "never" : (at - beatAt) / 1000000L + "ms";
   }

   private static void punch(LocalPlayer player, long now) {
      Minecraft minecraft = Minecraft.getInstance();
      AccessorMinecraft access = (AccessorMinecraft)minecraft;
      if (minecraft.screen != null) {
         access.ashfall$setMissTime(0);
      }

      access.ashfall$startAttack();
      punchedAt = now;
   }

   private static void keys(double x, double z, double deadZone) {
      float radians = frame * (float) (Math.PI / 180.0);
      double along = -x * Mth.sin(radians) + z * Mth.cos(radians);
      double across = x * Mth.cos(radians) + z * Mth.sin(radians);
      forward = along > deadZone;
      backward = along < -deadZone;
      left = across > deadZone;
      right = across < -deadZone;
   }

   private static float turn(LocalPlayer player, float want) {
      float from = SilentAim.sentYaw(player);
      float delta = Math.clamp(RotationUtils.wrapDegrees(want - from) * 0.6F, -60.0F, 60.0F);
      float gcd = RotationUtils.gcd();
      if (gcd > 0.0F) {
         float sum = delta + yawRemainder;
         delta = Math.round(sum / gcd) * gcd;
         yawRemainder = sum - delta;
      }

      float yaw = from + delta;
      aiming = SilentAim.set(yaw, SilentAim.sentPitch(player), AIM, false);
      return aiming ? yaw : player.getYRot();
   }

   private static void letGo() {
      frame = Minecraft.getInstance().player == null ? frame : Minecraft.getInstance().player.getYRot();
      if (aiming) {
         SilentAim.release(AIM);
         aiming = false;
      }

      yawRemainder = 0.0F;
   }

   static void stop() {
      letGo();
      inRoom = false;
      driving = false;
      blind = 0;
      target = null;
      step = 0;
      checkAt = 0L;
   }

   static Input inputOverride(Input current) {
      return !driving ? null : new Input(forward, backward, left, right, jump, sneak, sprint);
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
   private static enum Pad {
      GREEN,
      BLUE,
      RED,
      PINK;
   }
}
