package com.notmeower.client.impl.hollows;

import com.notmeower.client.autop3.P3Align;
import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.hollows.Hollows.CrystalState;
import com.notmeower.client.impl.hollows.TempleSkip.Leg;
import com.notmeower.client.impl.modules.mining.AutoNucleusModule;
import com.notmeower.client.impl.modules.movement.AlignModule;
import com.notmeower.client.impl.modules.movement.PathfinderModule;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.pathfind.Autopilot;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResult.Success;
import net.minecraft.world.InteractionResult.SwingSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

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
public final class TempleSkip {
   public static final String DEBUG = "amethyst";
   private static final BlockPos EXIT_SPOT = new BlockPos(-10, 46, -32);
   private static final int LEDGE_X_FROM = -11;
   private static final int LEDGE_X_TO = -7;
   private static final int LEDGE_Y = 62;
   private static final int LEDGE_Z = 25;
   private static final int WARP_X_FROM = 28;
   private static final int WARP_X_TO = 30;
   private static final int WARP_Y = 13;
   private static final int WARP_Z_FROM = 25;
   private static final int WARP_Z_TO = 27;
   private static final int WARP_ARRIVED = 12;
   private static final long WARP_RETRY_MS = 1000L;
   private static final BlockPos WALK_SPOT = new BlockPos(23, 13, 11);
   private static final BlockPos RIDE_IN_SPOT = new BlockPos(23, 13, 10);
   private static final BlockPos THROUGH_SPOT = new BlockPos(20, 13, 11);
   private static final BlockPos CRYSTAL_SPOT = new BlockPos(17, 8, 9);
   private static final String ROD = "fishing rod";
   private static final String ARMADILLO = "armadillo";
   private static final String AUTOPET_LINE = "autopet equipped your";
   private static final String FOUND_LINE = "crystal found";
   private static final String WAND_REFUSED = "cannot use this item here";
   private static final double PET_REACH = 3.0;
   private static final long CLICK_INTERVAL_MS = 500L;
   private static final long MOUNT_RETRY_MS = 200L;
   private static final long ROD_ANSWER_MS = 2000L;
   private static final int ROD_ATTEMPTS = 5;
   private static final long WARP_TIMEOUT_MS = 30000L;
   private static final long HOP_TIMEOUT_MS = 20000L;
   private static final long WAND_REFUSED_RECENT_MS = 5000L;
   private static final long WALK_TIMEOUT_MS = 60000L;
   private static final long ALIGN_TIMEOUT_MS = 5000L;
   private static final double SETTLED_SPEED = 0.003;
   private static final long MOUNT_TIMEOUT_MS = 10000L;
   private static final long RIDE_TIMEOUT_MS = 120000L;
   private static final long PRESS_TIMEOUT_MS = 120000L;
   private static final int NEAR = 6;
   private static final int NEAR_Y = 4;
   private static final double RIDE_ARRIVED = 1.2;
   private static final int JUMP_PERIOD = 2;
   private static final int STUCK_TICKS = 18;
   private static final double ALONG_EPSILON = 0.01;
   private static final int STEP_IN_TICKS = 30;
   private static final double STEP_IN_BLOCKS = 1.5;
   private static final int MAX_WEDGES = 12;
   private static TempleSkip.Step step;
   private static BlockPos column;
   private static long stepSince;
   private static long nextAction;
   private static BlockPos rideTarget;
   private static long ridingSince;
   private static boolean wasInsideBlocks;
   private static int wedges;
   private static int rideTicks;
   private static double alongX;
   private static double alongZ;
   private static double rightX;
   private static double rightZ;
   private static double bestAlong;
   private static double bestRight;
   private static int sinceAlong;
   private static Vec3 stepFrom;
   private static int stepTicks;
   private static int mountAttempt;
   private static int rodCasts;
   private static long rodCastAt;
   private static boolean armadilloOut;
   private static String lastPet;
   private static BlockPos learnedLedge;
   private static WeakReference<ClientLevel> learnedIn = new WeakReference(null);
   private static long wandRefusedAt;
   private static boolean hopExplained;
   private static BlockPos barrierPos;
   private static long pressingSince;
   private static boolean jumpThisTick;
   private static final Set<BlockPos> deadLedges = new HashSet();
   private static BlockPos sentLedge;
   private static WeakReference<ClientLevel> deadIn = new WeakReference(null);
   private static BlockPos learnedWarp;
   private static WeakReference<ClientLevel> learnedWarpIn = new WeakReference(null);
   private static int warpTry;

   private TempleSkip() {
   }

   public static boolean running() {
      return step != null;
   }

   public static void start(BlockPos templeColumn) {
      column = templeColumn;
      step = TempleSkip.Step.EXIT_WALK;
      stepSince = System.currentTimeMillis();
      nextAction = 0L;
      rideTarget = null;
      wasInsideBlocks = false;
      wedges = 0;
      rideTicks = 0;
      rodCasts = 0;
      rodCastAt = 0L;
      mountAttempt = 0;
      armadilloOut = false;
      lastPet = null;
      wandRefusedAt = 0L;
      hopExplained = false;
      sentLedge = null;
      warpTry = 0;
      ClientLevel var3 = Minecraft.getInstance().level;
      ClientLevel here = var3 instanceof ClientLevel ? var3 : null;
      if (here != deadIn.get()) {
         deadLedges.clear();
         deadIn = new WeakReference(here);
      }

      barrierPos = null;
      jumpThisTick = false;
      Logger.info(
         "temple skip start, column="
            + templeColumn.toShortString()
            + " exit="
            + at(EXIT_SPOT).toShortString()
            + " ledges="
            + ((BlockPos)ledgeSpots(templeColumn).getFirst()).toShortString()
            + ".."
            + ((BlockPos)ledgeSpots(templeColumn).getLast()).toShortString()
            + " etherwarp="
            + ((BlockPos)etherwarpSpots(templeColumn).getFirst()).toShortString()
            + ".."
            + ((BlockPos)etherwarpSpots(templeColumn).getLast()).toShortString()
            + " walk="
            + at(WALK_SPOT).toShortString()
      );
   }

   public static void stop() {
      if (step != null) {
         Logger.info("temple skip stopped at " + step);
      }

      sentLedge = null;
      if (Autopilot.active()) {
         Autopilot.stop();
      }

      PathfinderModule.quiet = false;
      AlignModule align = AlignModule.I;
      if (align != null && align.isEnabled()) {
         align.setEnabled(false);
      }

      step = null;
      column = null;
      rideTarget = null;
      barrierPos = null;
   }

   private static BlockPos at(BlockPos offset) {
      return column.offset(offset.getX(), offset.getY(), offset.getZ());
   }

   public static List<BlockPos> etherwarpSpots(BlockPos templeColumn) {
      List<BlockPos> spots = new ArrayList();

      for (int x = 28; x <= 30; x++) {
         for (int z = 25; z <= 27; z++) {
            spots.add(templeColumn.offset(x, 13, z));
         }
      }

      return spots;
   }

   public static BlockPos learnedWarp() {
      return Minecraft.getInstance().level == learnedWarpIn.get() ? learnedWarp : null;
   }

   private static List<BlockPos> flyOrder() {
      List<BlockPos> spots = etherwarpSpots(column);
      BlockPos known = learnedWarp();
      if (known != null && spots.remove(known)) {
         spots.addFirst(known);
      }

      return spots;
   }

   public static List<BlockPos> ledgeSpots(BlockPos templeColumn) {
      List<BlockPos> spots = new ArrayList();

      for (int x = -11; x <= -7; x++) {
         spots.add(templeColumn.offset(x, 62, 25));
      }

      return spots;
   }

   public static BlockPos learnedLedge() {
      return Minecraft.getInstance().level == learnedIn.get() ? learnedLedge : null;
   }

   public static BlockPos walkSpot(BlockPos templeColumn) {
      return templeColumn.offset(WALK_SPOT.getX(), WALK_SPOT.getY(), WALK_SPOT.getZ());
   }

   public static void onChat(String raw) {
      if (step != null) {
         String line = strip(raw);
         if (line.contains("cannot use this item here")) {
            wandRefusedAt = System.currentTimeMillis();
            if (sentLedge != null) {
               deadLedges.add(sentLedge);
               if (sentLedge.equals(learnedLedge)) {
                  learnedLedge = null;
               }

               Logger.info(
                  "temple skip ledge "
                     + sentLedge.toShortString()
                     + " is inside the jungle (the server refused the wand) — trying another, dead="
                     + deadLedges.size()
               );
               sentLedge = null;
               hopExplained = false;
            } else {
               Debug.chat("amethyst", "the server refused the wand with no hop out: " + raw);
            }
         } else if (line.contains("autopet equipped your")) {
            boolean armadillo = line.contains("armadillo");
            armadilloOut = armadillo;
            lastPet = line;
            Debug.chat("amethyst", "autopet: " + raw + (armadillo ? "  (the armadillo is out)" : "  (something else — the armadillo is away)"));
         } else {
            if (step == TempleSkip.Step.PRESS && line.contains("crystal found")) {
               collected();
            }
         }
      }
   }

   public static void tick() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (step != null) {
         if (self != null) {
            ClientLevel now = minecraft.level;
            if (now instanceof ClientLevel && minecraft.gameMode != null) {
               jumpThisTick = false;
               long nowx = System.currentTimeMillis();
               switch (step) {
                  case EXIT_WALK:
                     exitWalk(self, nowx);
                     break;
                  case HOP:
                     hop(self, now, nowx);
                     break;
                  case FLY:
                     fly(self, nowx);
                     break;
                  case WALK:
                     walk(self, nowx);
                     break;
                  case ALIGN:
                     align(self, nowx);
                     break;
                  case SUMMON:
                     summon(minecraft, self, nowx);
                     break;
                  case MOUNT:
                     mount(minecraft, self, now, nowx);
                     break;
                  case RIDE:
                     ride(self, nowx);
                     break;
                  case DROP:
                     drop(minecraft, self, nowx);
                     break;
                  case STEP:
                     stepIn(self, nowx);
                     break;
                  case DISMOUNT:
                     dismount(minecraft, self, nowx);
                     break;
                  case CRYSTAL_WALK:
                     crystalWalk(self, nowx);
                     break;
                  case PRESS:
                     press(minecraft, self, now, nowx);
                     break;
                  case PACK_UP:
                     packUp(minecraft, self, now, nowx);
               }

               return;
            }
         }

         stop();
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static void exitWalk(LocalPlayer self, long now) {
      switch (walkLeg(self, at(EXIT_SPOT), "the way out of the Temple", now).ordinal()) {
         case 0:
            Logger.info("temple skip out at " + self.blockPosition().toShortString() + ", hopping to the ledge row");
            to(TempleSkip.Step.HOP, now);
         case 1:
         default:
            break;
         case 2:
            stop();
      }
   }

   private static void hop(LocalPlayer self, ClientLevel level, long now) {
      List<BlockPos> spots = ledgeSpots(column);
      BlockPos known = learnedLedge();

      for (BlockPos spot : spots) {
         if (self.blockPosition().distManhattan(spot) <= 3) {
            Logger.info("temple skip on the ledge at " + self.blockPosition().toShortString() + ", flying to the etherwarp area");
            warpTry = 0;
            to(TempleSkip.Step.FLY, now);
            return;
         }
      }

      if (now >= nextAction) {
         if (now - stepSince > 20000L) {
            Chat.error("Amethyst: couldn't etherwarp out of the Temple, stopped.");
            Logger.warn("temple skip hop gave up at " + self.blockPosition().toShortString() + " over " + spots.size() + " ledge candidate(s)");
            stop();
         } else {
            Aim aim = null;
            BlockPos ledge = null;
            if (known != null && !deadLedges.contains(known)) {
               aim = Etherwarps.aimAtVisible(level, self.position(), known.below());
               ledge = known;
               if (aim == null) {
                  Debug.chat("amethyst", "the remembered ledge " + known.toShortString() + " no longer solves — looking along the row again");
                  learnedLedge = null;
               }
            }

            if (aim == null) {
               for (BlockPos spotx : spots) {
                  if (!deadLedges.contains(spotx)) {
                     Aim solved = Etherwarps.aimAtVisible(level, self.position(), spotx.below());
                     if (solved != null) {
                        aim = solved;
                        ledge = spotx;
                        break;
                     }
                  }
               }
            }

            if (aim == null) {
               nextAction = now + 1000L;
               BlockPos nearest = (BlockPos)spots.getFirst();
               double distance = Math.sqrt(self.position().distanceToSqr(Vec3.atCenterOf(nearest)));
               boolean refused = now - wandRefusedAt < 5000L;
               if (!hopExplained) {
                  hopExplained = true;
                  if (deadLedges.size() >= spots.size()) {
                     Chat.error("Amethyst: the server won't allow a warp out of the Temple from here.");
                  } else {
                     Chat.error("Amethyst: can't find a spot to warp out of the Temple to. Move closer to the ledge and it will carry on.");
                  }
               }

               Logger.warn(
                  String.format(
                     Locale.ROOT,
                     "temple skip no hop heading, from=%s candidates=%d dead=%d nearest=%s distance=%.2f range=%d wandRefused=%b",
                     self.blockPosition().toShortString(),
                     spots.size(),
                     deadLedges.size(),
                     nearest.toShortString(),
                     distance,
                     61,
                     refused
                  )
               );
            } else {
               nextAction = now + 1000L;
               if (!EtherwarpHandler.send(List.of(aim), List.of(ledge.below()), sent -> {})) {
                  Debug.chat("amethyst", "a warp was already in flight; the hop waits a tick");
               } else {
                  sentLedge = ledge;
                  if (!ledge.equals(learnedLedge)) {
                     learnedLedge = ledge;
                     learnedIn = new WeakReference(level);
                     Logger.info("temple skip learned the ledge " + ledge.toShortString() + " for this lobby");
                  }

                  Debug.chat("amethyst", "hopping to the ledge " + ledge.toShortString() + (ledge.equals(known) ? " (remembered)" : " (found along the row)"));
               }
            }
         }
      }
   }

   private static void fly(LocalPlayer self, long now) {
      List<BlockPos> spots = flyOrder();

      for (BlockPos spot : spots) {
         if (self.blockPosition().distManhattan(spot) <= 12) {
            if (!spot.equals(learnedWarp())) {
               learnedWarp = spot;
               learnedWarpIn = new WeakReference(Minecraft.getInstance().level);
               Logger.info("temple skip learned the etherwarp spot " + spot.toShortString() + " for this lobby");
            }

            Logger.info("temple skip flew to " + self.blockPosition().toShortString() + ", walking to " + at(WALK_SPOT).toShortString());
            to(TempleSkip.Step.WALK, now);
            return;
         }
      }

      if (!AutoNucleusModule.travelling()) {
         if (now - stepSince > 30000L) {
            Chat.error("Amethyst: couldn't fly to the Armadillo skip's spot, stopped.");
            Logger.warn("temple skip fly ended at " + self.blockPosition().toShortString() + " after " + warpTry + " of " + spots.size() + " candidate(s)");
            stop();
         } else if (now >= nextAction) {
            if (warpTry >= spots.size()) {
               Chat.error("Amethyst: couldn't reach a spot to warp out of the Temple from, stopped.");
               Logger.warn("temple skip exhausted the etherwarp area from " + self.blockPosition().toShortString());
               stop();
            } else {
               BlockPos target = (BlockPos)spots.get(warpTry++);
               nextAction = now + 1000L;
               String refused = AutoNucleusModule.travelToBlock(target, "the Armadillo skip's spot", null);
               if (refused == null) {
                  Logger.info("temple skip flying to " + target.toShortString() + " (" + warpTry + " of " + spots.size() + ")");
               } else {
                  Logger.info("temple skip etherwarp spot " + target.toShortString() + " refused, reason=" + refused + " — trying the next of " + spots.size());
                  if (target.equals(learnedWarp)) {
                     learnedWarp = null;
                  }

                  nextAction = 0L;
               }
            }
         }
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static void walk(LocalPlayer self, long now) {
      switch (walkLeg(self, at(WALK_SPOT), "the Armadillo skip's spot", now).ordinal()) {
         case 0:
            Logger.info("temple skip walked to " + self.blockPosition().toShortString() + ", aligning");
            to(TempleSkip.Step.ALIGN, now);
         case 1:
         default:
            break;
         case 2:
            stop();
      }
   }

   private static Leg walkLeg(LocalPlayer self, BlockPos target, String what, long now) {
      if (self.blockPosition().distManhattan(target) <= 1 && !Autopilot.active()) {
         PathfinderModule.quiet = false;
         return Leg.ARRIVED;
      } else if (nextAction == 0L) {
         PathfinderModule pathfinder = PathfinderModule.I;
         if (pathfinder != null && !Autopilot.active()) {
            pathfinder.applyConfig();
            PathfinderModule.quiet = true;
            nextAction = 1L;
            if (!Autopilot.goTo(target)) {
               Chat.error("Amethyst: couldn't find a way to walk to " + what + ", stopped.");
               Logger.warn("temple skip no walking route to " + target.toShortString() + " reason=" + Autopilot.failure());
               return Leg.GAVE_UP;
            } else {
               return Leg.GOING;
            }
         } else {
            Chat.error(
               "Amethyst: " + (pathfinder == null ? "the Pathfinder module is not available" : "the pathfinder is already walking somewhere") + ", stopped."
            );
            return Leg.GAVE_UP;
         }
      } else if (!Autopilot.active()) {
         Chat.error("Amethyst: the walk to " + what + " ended short, stopped.");
         Logger.warn(
            "temple skip walk ended at " + self.blockPosition().toShortString() + " wanted " + target.toShortString() + " reason=" + Autopilot.failure()
         );
         return Leg.GAVE_UP;
      } else if (now - stepSince > 60000L) {
         Chat.error("Amethyst: walking to " + what + " took too long, stopped.");
         return Leg.GAVE_UP;
      } else {
         return Leg.GOING;
      }
   }

   private static void align(LocalPlayer self, long now) {
      AlignModule module = AlignModule.I;
      if (module == null) {
         Chat.error("Amethyst: the Align module is not available, stopped.");
         stop();
      } else if (nextAction == 0L) {
         nextAction = 1L;
         if (!module.isEnabled()) {
            module.setEnabled(true);
         }
      } else if (module.isEnabled()) {
         if (now - stepSince > 5000L) {
            module.setEnabled(false);
            Chat.error("Amethyst: couldn't align before summoning the pet, stopped.");
            stop();
         }
      } else {
         boolean stopped = !P3Align.settling() && self.onGround() && Math.hypot(self.getDeltaMovement().x, self.getDeltaMovement().z) < 0.003;
         if (stopped) {
            Logger.info(
               String.format(
                  Locale.ROOT, "temple skip aligned at x=%.3f z=%.3f, %.4f from centre, casting the rod", self.getX(), self.getZ(), P3Align.error(self)
               )
            );
            to(TempleSkip.Step.SUMMON, now);
         }
      }
   }

   private static void summon(Minecraft minecraft, LocalPlayer self, long now) {
      if (armadilloOut) {
         Logger.info("temple skip armadillo out, mounting");
         to(TempleSkip.Step.MOUNT, now);
         mount(minecraft, self, (ClientLevel)self.level(), now);
      } else if (now >= nextAction) {
         if (++rodCasts > 5) {
            Chat.error("Amethyst: no Armadillo came out of the Fishing Rod. Check your autopet rule, stopped.");
            stop();
         } else if (cast(minecraft, self)) {
            nextAction = now + 2000L;
         }
      }
   }

   private static void mount(Minecraft minecraft, LocalPlayer self, ClientLevel level, long now) {
      if (self.isPassenger()) {
         boolean first = rideTarget == null;
         if (first) {
            rideTarget = at(RIDE_IN_SPOT);
            wasInsideBlocks = false;
         }

         Logger.info(
            "temple skip "
               + (first ? "mounted" : "re-mounted")
               + ", vehicle="
               + (self.getVehicle() == null ? "?" : self.getVehicle().getClass().getSimpleName())
               + ", target="
               + rideTarget.toShortString()
         );
         ridingSince = now;
         rideTicks = 0;
         to(TempleSkip.Step.RIDE, now);
      } else if (now - stepSince > 10000L) {
         Chat.error("Amethyst: the Armadillo came out but couldn't be ridden, stopped.");
         stop();
      } else if (now >= nextAction) {
         List<Entity> candidates = petCandidates(self, level);
         if (candidates.isEmpty()) {
            Debug.chat("amethyst", "no armadillo within 3 blocks yet");
         } else {
            Entity pet = (Entity)candidates.get(mountAttempt++ % candidates.size());
            nextAction = now + 200L;
            Vec3 centre = pet.getBoundingBox().getCenter();
            boolean inside = pet.getBoundingBox().inflate(pet.getPickRadius()).contains(self.getEyePosition());
            if (!inside) {
               float[] look = RotationUtils.look(self.getEyePosition(), centre);
               RotationUtils.face(self, look[0], look[1]);
            }

            InteractionResult result = minecraft.gameMode.interact(self, pet, new EntityHitResult(pet, centre), InteractionHand.MAIN_HAND);
            if (result instanceof Success success && success.swingSource() == SwingSource.CLIENT) {
               self.swing(InteractionHand.MAIN_HAND);
            }

            Debug.chat(
               "amethyst",
               "right clicked the armadillo's "
                  + pet.getClass().getSimpleName()
                  + " ("
                  + strip(pet.getName().getString())
                  + ") "
                  + (inside ? "from inside it" : "after turning at it")
                  + ", candidates="
                  + candidates.size()
                  + ", result="
                  + result
            );
         }
      }
   }

   private static void ride(LocalPlayer self, long now) {
      if (!self.isPassenger()) {
         Logger.info("temple skip fell off the armadillo at " + self.blockPosition().toShortString() + ", summoning again");
         beginStep(self, now);
      } else if (now - ridingSince > 120000L) {
         Chat.error("Amethyst: the Armadillo ride took too long, stopped.");
         stop();
      } else {
         ClientLevel level = (ClientLevel)self.level();
         boolean buried = insideBlocks(self, level);
         if (buried) {
            wasInsideBlocks = true;
         }

         Vec3 target = Vec3.atCenterOf(rideTarget);
         double distance = self.position().distanceTo(target);
         boolean first = rideTarget.equals(at(RIDE_IN_SPOT));
         if (!first && wasInsideBlocks && !buried) {
            Logger.info(
               "temple skip out of the wall at "
                  + self.blockPosition().toShortString()
                  + " ("
                  + String.format(Locale.ROOT, "%.1f", distance)
                  + " from "
                  + rideTarget.toShortString()
                  + ")"
            );
            arrived(self, now);
         } else {
            boolean there = first ? self.blockPosition().equals(rideTarget) : distance <= 1.2;
            if (there) {
               if (first) {
                  rideTarget = at(THROUGH_SPOT);
                  Vec3 push = Vec3.atCenterOf(rideTarget).subtract(self.position());
                  boolean alongZAxis = Math.abs(push.z) >= Math.abs(push.x);
                  alongX = alongZAxis ? 0.0 : Math.signum(push.x);
                  alongZ = alongZAxis ? Math.signum(push.z) : 0.0;
                  rightX = -alongZ;
                  rightZ = alongX;
                  bestAlong = self.getX() * alongX + self.getZ() * alongZ;
                  bestRight = self.getX() * rightX + self.getZ() * rightZ;
                  sinceAlong = 0;
                  rideTicks = 0;
                  Logger.info("temple skip fully in the hole at " + self.blockPosition().toShortString() + ", heading for " + rideTarget.toShortString());
               } else {
                  arrived(self, now);
               }
            } else {
               float[] look = RotationUtils.look(self.getEyePosition(), target);
               RotationUtils.face(self, first ? look[0] : square(look[0]), 0.0F);
               jumpThisTick = rideTicks % 2 == 0;
               rideTicks++;
               if (!first) {
                  double along = self.getX() * alongX + self.getZ() * alongZ;
                  double right = self.getX() * rightX + self.getZ() * rightZ;
                  boolean gained = false;
                  if (along > bestAlong + 0.01) {
                     bestAlong = along;
                     gained = true;
                  }

                  if (right > bestRight + 0.01) {
                     bestRight = right;
                     gained = true;
                  }

                  if (gained) {
                     sinceAlong = 0;
                  } else if (++sinceAlong >= 18) {
                     if (++wedges > 12) {
                        Chat.error("Amethyst: the Armadillo ride kept getting stuck, stopped.");
                        stop();
                     } else {
                        Logger.info(
                           String.format(
                              Locale.ROOT,
                              "temple skip wedged (%d) at %s, no gain along the push for %d ticks, %.2f from %s — dropping the pet",
                              wedges,
                              self.blockPosition().toShortString(),
                              18,
                              distance,
                              rideTarget.toShortString()
                           )
                        );
                        beginDrop(self, now);
                     }
                  }
               }
            }
         }
      }
   }

   private static void drop(Minecraft minecraft, LocalPlayer self, long now) {
      if (!self.isPassenger()) {
         beginStep(self, now);
      } else if (now >= nextAction) {
         if (cast(minecraft, self)) {
            nextAction = now + 2000L;
            if (now - stepSince > 10000L) {
               Chat.error("Amethyst: couldn't get off the Armadillo, stopped.");
               stop();
            }
         }
      }
   }

   private static void stepIn(LocalPlayer self, long now) {
      stepTicks++;
      double moved = stepFrom == null ? 0.0 : self.position().distanceTo(stepFrom);
      if (!(moved < 1.5) || stepTicks >= 30) {
         boolean throughOnFoot = wasInsideBlocks
            && rideTarget != null
            && !rideTarget.equals(at(RIDE_IN_SPOT))
            && !insideBlocks(self, (ClientLevel)self.level());
         if (throughOnFoot) {
            Logger.info(
               String.format(
                  Locale.ROOT,
                  "temple skip stepped %.2f blocks in and is out of the wall at %s, walking to the crystal",
                  moved,
                  self.blockPosition().toShortString()
               )
            );
            to(TempleSkip.Step.CRYSTAL_WALK, now);
         } else {
            Logger.info(String.format(Locale.ROOT, "temple skip stepped %.2f blocks in, summoning again", moved));
            armadilloOut = false;
            rodCasts = 0;
            nextAction = 0L;
            to(TempleSkip.Step.SUMMON, now);
         }
      }
   }

   private static void arrived(LocalPlayer self, long now) {
      Logger.info("temple skip through at " + self.blockPosition().toShortString() + ", putting the pet away before the barrier");
      rodCasts = 0;
      to(TempleSkip.Step.DISMOUNT, now);
   }

   private static void dismount(Minecraft minecraft, LocalPlayer self, long now) {
      if (!self.isPassenger()) {
         to(TempleSkip.Step.CRYSTAL_WALK, now);
      } else if (now >= nextAction) {
         if (++rodCasts > 5) {
            Logger.warn("temple skip could not get off the pet after 5 casts; walking to the crystal anyway");
            to(TempleSkip.Step.CRYSTAL_WALK, now);
         } else if (cast(minecraft, self)) {
            nextAction = now + 2000L;
         }
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static void crystalWalk(LocalPlayer self, long now) {
      switch (walkLeg(self, at(CRYSTAL_SPOT), "the Amethyst crystal", now).ordinal()) {
         case 0:
            Logger.info("temple skip at the crystal " + self.blockPosition().toShortString() + ", clicking the barrier");
            pressingSince = now;
            barrierPos = null;
            to(TempleSkip.Step.PRESS, now);
         case 1:
         default:
            break;
         case 2:
            Logger.warn(
               "temple skip could not walk to "
                  + at(CRYSTAL_SPOT).toShortString()
                  + " from "
                  + self.blockPosition().toShortString()
                  + "; looking for the barrier from here"
            );
            if (Autopilot.active()) {
               Autopilot.stop();
            }

            PathfinderModule.quiet = false;
            pressingSince = now;
            barrierPos = null;
            to(TempleSkip.Step.PRESS, now);
      }
   }

   private static void press(Minecraft minecraft, LocalPlayer self, ClientLevel level, long now) {
      if (now - pressingSince > 120000L) {
         Chat.error("Amethyst: clicked the crystal's barrier for two minutes with nothing to show for it, stopped.");
         stop();
      } else {
         CrystalState state = Hollows.crystal(Hollows$Crystal.AMETHYST);
         if (state == CrystalState.NOT_PLACED || state == CrystalState.PLACED) {
            collected();
         } else if (now >= nextAction) {
            nextAction = now + 500L;
            BlockPos under = self.blockPosition().below();
            BlockPos barrier = barrierPos != null && level.getBlockState(barrierPos).is(Blocks.BARRIER) && CrystalBarrier.inReach(self, barrierPos)
               ? barrierPos
               : (level.getBlockState(under).is(Blocks.BARRIER) ? under : CrystalBarrier.find(level, self.blockPosition(), 6, 4, "amethyst"));
            if (barrier != null && CrystalBarrier.inReach(self, barrier)) {
               barrierPos = barrier;
               CrystalBarrier.punch(minecraft, self, level, barrier, "amethyst");
            } else {
               Debug.chat("amethyst", "no barrier in reach of " + self.blockPosition().toShortString());
            }
         }
      }
   }

   private static void packUp(Minecraft minecraft, LocalPlayer self, ClientLevel level, long now) {
      boolean stillOut = armadilloOut || pet(self, level) != null;
      if (!stillOut) {
         Logger.info("temple skip armadillo put away, last pet line=" + lastPet);
         Chat.send("Amethyst: crystal collected. Warping to the nucleus.");
         stop();
         Hollows.warpToNucleus();
      } else if (now >= nextAction) {
         if (++rodCasts > 5) {
            Chat.warn("Amethyst: got the crystal, but couldn't put the Armadillo away. Swap your pet before you carry on.");
            stop();
            Hollows.warpToNucleus();
         } else if (cast(minecraft, self)) {
            nextAction = now + 2000L;
         }
      }
   }

   private static void collected() {
      rodCasts = 0;
      nextAction = 0L;
      to(TempleSkip.Step.PACK_UP, System.currentTimeMillis());
   }

   private static boolean cast(Minecraft minecraft, LocalPlayer self) {
      Integer slot = Hotbar.slotOf("fishing rod");
      if (slot == null) {
         Chat.warn("Amethyst: no Fishing Rod on your hotbar. Put one there and run .amethyst again.");
         stop();
         return false;
      } else {
         rodCastAt = System.currentTimeMillis();
         SilentSwap.useSlot(slot, "temple skip rod", () -> {
            if (minecraft.gameMode != null) {
               minecraft.gameMode.useItem(self, InteractionHand.MAIN_HAND);
               self.swing(InteractionHand.MAIN_HAND);
            }
         });
         Debug.chat("amethyst", "cast the rod from slot " + slot);
         return true;
      }
   }

   private static List<Entity> petCandidates(LocalPlayer self, ClientLevel level) {
      AABB around = self.getBoundingBox().inflate(3.0);
      Entity named = null;
      double bestDist = Double.MAX_VALUE;

      for (Entity entity : level.getEntities(self, around)) {
         String name = strip(entity.getName().getString());
         String shown = entity.getDisplayName() == null ? name : strip(entity.getDisplayName().getString());
         if (name.contains("armadillo") || shown.contains("armadillo")) {
            double dist = self.distanceToSqr(entity);
            if (dist < bestDist) {
               bestDist = dist;
               named = entity;
            }
         }
      }

      if (named == null) {
         return List.of();
      } else {
         Entity body = bodyUnder(self, level, named);
         return body == null ? List.of(named) : List.of(body, named);
      }
   }

   private static Entity bodyUnder(LocalPlayer self, ClientLevel level, Entity named) {
      Entity best = null;
      double bestDist = Double.MAX_VALUE;

      for (Entity entity : level.getEntities(named, named.getBoundingBox().inflate(1.5, 3.0, 1.5))) {
         if (entity != self && !(entity instanceof ArmorStand)) {
            double dist = named.distanceToSqr(entity);
            if (dist < bestDist) {
               bestDist = dist;
               best = entity;
            }
         }
      }

      return best;
   }

   private static float square(float yaw) {
      return Math.round(RotationUtils.wrapDegrees(yaw) / 90.0F) * 90.0F;
   }

   private static boolean insideBlocks(LocalPlayer self, ClientLevel level) {
      BlockPos feet = self.blockPosition();
      return !level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
         || !level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
   }

   private static Entity pet(LocalPlayer self, ClientLevel level) {
      List<Entity> candidates = petCandidates(self, level);
      return candidates.isEmpty() ? null : (Entity)candidates.getFirst();
   }

   private static void beginDrop(LocalPlayer self, long now) {
      nextAction = 0L;
      to(TempleSkip.Step.DROP, now);
   }

   private static void beginStep(LocalPlayer self, long now) {
      stepFrom = self.position();
      stepTicks = 0;
      to(TempleSkip.Step.STEP, now);
   }

   private static void to(TempleSkip.Step next, long now) {
      step = next;
      stepSince = now;
      nextAction = 0L;
   }

   public static Input inputOverride(Input current) {
      if (step != TempleSkip.Step.RIDE) {
         if (step == TempleSkip.Step.STEP) {
            boolean holdRight = wedges <= 1;
            return new Input(true, false, false, holdRight, false, false, false);
         } else {
            return null;
         }
      } else {
         boolean holdRight = rideTarget != null && !rideTarget.equals(at(RIDE_IN_SPOT));
         return new Input(true, false, false, holdRight, jumpThisTick, false, false);
      }
   }

   private static String strip(String text) {
      String plain = ChatFormatting.stripFormatting(text);
      return (plain == null ? text : plain).toLowerCase(Locale.ROOT);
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
   private static enum Step {
      EXIT_WALK,
      HOP,
      FLY,
      WALK,
      ALIGN,
      SUMMON,
      MOUNT,
      RIDE,
      DROP,
      STEP,
      DISMOUNT,
      CRYSTAL_WALK,
      PRESS,
      PACK_UP;
   }
}
