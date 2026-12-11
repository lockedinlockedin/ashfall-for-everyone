package com.notmeower.client.impl.hollows;

import com.notmeower.client.autop3.P3Ring;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.hollows.AmethystQuest.Leg;
import com.notmeower.client.impl.hollows.AmethystQuest.Step;
import com.notmeower.client.impl.hollows.Hollows.CrystalState;
import com.notmeower.client.impl.hollows.RunProfit.Offer;
import com.notmeower.client.impl.modules.dungeons.AutoP3Module;
import com.notmeower.client.impl.modules.mining.AutoNucleusModule;
import com.notmeower.client.impl.modules.movement.AlignModule;
import com.notmeower.client.impl.modules.movement.PathfinderModule;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.impl.utils.TickTasks;
import com.notmeower.client.pathfind.Autopilot;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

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
public final class AmethystQuest {
   public static final String DEBUG = "amethyst";
   private static final int INSIDE_X = 25;
   private static final int INSIDE_Y = 50;
   private static final int INSIDE_Z = 1;
   private static final long WALK_TIMEOUT_MS = 90000L;
   private static final int ARRIVED = 1;
   private static final int WALK_RETRIES = 3;
   private static final float HOOK_YAW = 130.0F;
   private static final float HOOK_PITCH = 0.0F;
   private static final String ROD = "grappling hook";
   private static final int TURN_TICKS = 2;
   private static final int THROW_TO_SPRINT_TICKS = 1;
   private static final long HOOKED_MS = 550L;
   private static final int GROUNDED_TICKS = 3;
   private static final int SPRINT_AFTER_TICKS = 2;
   private static final int LAUNCH_TIMEOUT_TICKS = 100;
   private static final String GUARDIAN = "kalhuiki door guardian";
   private static final String KEY = "jungle key";
   private static final String OPEN_LINE = "the door is open";
   private static final double NPC_REACH = 4.0;
   private static final double GUARDIAN_SEARCH = 24.0;
   private static final long GIVE_INTERVAL_MS = 1000L;
   private static final int GIVE_ATTEMPTS = 10;
   private static final int AT_GUARDIAN = 2;
   private static final int OPEN_X = -28;
   private static final int OPEN_Y = 9;
   private static final int OPEN_Z = -57;
   private static final String LAVA_LINE = "you fell in lava and were teleported out";
   private static final String FOUND_LINE = "crystal found";
   private static final long ROUTE_STALL_MS = 30000L;
   private static final int ROUTE_RETRIES = 3;
   private static final long PRESS_INTERVAL_MS = 500L;
   private static final int SEARCH = 8;
   private static final int SEARCH_Y = 5;
   private static final long PRESS_TIMEOUT_MS = 120000L;
   private static final long ALIGN_TIMEOUT_MS = 5000L;
   private static long aligningSince;
   private static Step step;
   private static BlockPos column;
   private static BlockPos marker;
   private static BlockPos inside;
   private static BlockPos opened;
   private static BlockPos guardianAt;
   private static boolean doorOpen;
   private static boolean hadKey;
   private static int gives;
   private static long nextAction;
   private static long retractedAt;
   private static boolean airborne;
   private static int grounded;
   private static int afterLanding;
   private static long walkingSince;
   private static boolean walkAsked;
   private static int walks;
   private static int ticks;
   private static boolean thrown;
   private static boolean sprinting;
   private static boolean retracted;
   private static List<P3Ring> routeRings;
   private static int routeReached;
   private static long routeSince;
   private static int routeRuns;
   private static long pressingSince;
   private static BlockPos barrierPos;
   private static Offer offered;

   private AmethystQuest() {
   }

   public static boolean running() {
      return step != null;
   }

   public static BlockPos openedSpot(BlockPos templeColumn) {
      return templeColumn.offset(-28, 9, -57);
   }

   public static void start(BlockPos templeColumn, BlockPos templeMarker) {
      offered = null;
      column = templeColumn;
      marker = templeMarker;
      inside = templeColumn.offset(25, 50, 1);
      opened = openedSpot(templeColumn);
      guardianAt = null;
      doorOpen = false;
      hadKey = false;
      gives = 0;
      nextAction = 0L;
      routeRings = null;
      routeRuns = 0;
      barrierPos = null;
      step = Step.WALK;
      newLeg();
      sprinting = false;
      Logger.info("amethyst errand started, walking into the temple, inside=" + inside.toShortString());
      Debug.chat("amethyst", "start, column=" + templeColumn.toShortString() + ", inside=" + inside.toShortString());
   }

   public static void stop() {
      TempleSkip.stop();
      if (step != null) {
         Debug.chat("amethyst", "stopped at " + step);
         if (walkAsked && Autopilot.active()) {
            Autopilot.stop();
         }

         PathfinderModule.quiet = false;
         if (step == Step.ALIGN && AlignModule.I != null && AlignModule.I.isEnabled()) {
            AlignModule.I.setEnabled(false);
         }

         SilentAim.release(AmethystQuest.class);
         NpcAim.release(AmethystQuest.class);
      }

      if (AutoP3Module.I != null) {
         AutoP3Module.I.clearOverlay();
      }

      routeRings = null;
      barrierPos = null;
      step = null;
      column = null;
      marker = null;
      inside = null;
      opened = null;
      guardianAt = null;
      doorOpen = false;
      hadKey = false;
      walkAsked = false;
      sprinting = false;
   }

   public static Input inputOverride(Input current) {
      return !sprinting ? null : new Input(true, false, false, false, false, false, true);
   }

   public static void onChat(String raw) {
      if (step != null) {
         if (step == Step.SKIP) {
            TempleSkip.onChat(raw);
         } else {
            String line = strip(raw);
            if (line.contains("crystal") || line.contains("kalhuiki") || line.contains("lava")) {
               Debug.chat("amethyst", "line: " + raw);
            }

            if (!line.contains("you fell in lava and were teleported out") || step != Step.ROUTE && step != Step.PRESS) {
               if (step == Step.PRESS && line.contains("crystal found")) {
                  collected();
               } else if (line.contains("the door is open")) {
                  doorOpen = true;
                  if (step == Step.TO_MARKER || step == Step.TO_GUARDIAN || step == Step.GIVE) {
                     walkIn("the door is open");
                  }
               }
            } else {
               fellInLava();
            }
         }
      }
   }

   private static String strip(String text) {
      String plain = ChatFormatting.stripFormatting(text);
      return (plain == null ? text : plain).toLowerCase(Locale.ROOT);
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public static void tick() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (step != null) {
         if (self != null) {
            ClientLevel clicking = minecraft.level;
            if (clicking instanceof ClientLevel) {
               boolean clickingx = step == Step.TO_GUARDIAN || step == Step.GIVE || step == Step.PRESS;
               if (!clickingx || !self.hasContainerOpen() && (minecraft.screen == null || minecraft.screen instanceof ChatScreen)) {
                  long now = System.currentTimeMillis();
                  switch (step.ordinal()) {
                     case 0:
                        walk(self, now);
                        break;
                     case 1:
                        align(self, now);
                        break;
                     case 2:
                        turn(minecraft, self);
                        break;
                     case 3:
                        grapple(minecraft, self, now);
                        break;
                     case 4:
                        toMarker(self, clicking, now);
                        break;
                     case 5:
                        toGuardian(self, now);
                        break;
                     case 6:
                        give(minecraft, self, clicking, now);
                        break;
                     case 7:
                        goInside(self, now);
                        break;
                     case 8:
                        route(now);
                        break;
                     case 9:
                        TempleSkip.tick();
                        if (!TempleSkip.running()) {
                           stop();
                        }
                        break;
                     case 10:
                        press(minecraft, self, clicking, now);
                  }

                  return;
               }

               return;
            }
         }

         stop();
      }
   }

   private static void turn(Minecraft minecraft, LocalPlayer self) {
      Integer slot = Hotbar.slotOf("grappling hook");
      if (slot == null) {
         Chat.warn("Amethyst: no Grappling Hook on your hotbar. Put one there and run .amethyst again.");
         stop();
      } else {
         if (self.getInventory().getSelectedSlot() != slot) {
            self.getInventory().setSelectedSlot(slot);
         }

         if (!SilentAim.set(RotationUtils.continuous(self, 130.0F), 0.0F, AmethystQuest.class, false)) {
            Debug.chat("amethyst", "aim held by " + SilentAim.holder() + " — waiting");
         } else if (++ticks >= 2) {
            if (minecraft.gameMode == null) {
               stop();
            } else {
               useRod(minecraft, self);
               thrown = true;
               retracted = false;
               ticks = 0;
               step = Step.GRAPPLE;
               Debug.chat("amethyst", "hook thrown at 130.0/0.0");
            }
         }
      }
   }

   private static void useRod(Minecraft minecraft, LocalPlayer self) {
      int rod = self.getInventory().getSelectedSlot();
      TickTasks.schedule(0, () -> {
         Minecraft client = Minecraft.getInstance();
         LocalPlayer player = client.player;
         if (step == Step.GRAPPLE && player != null && client.gameMode != null && player.getInventory().getSelectedSlot() == rod) {
            throwRod(client, player);
         } else {
            Debug.chat("amethyst", "the rod use was overtaken before it went out — skipped");
         }
      });
   }

   private static void throwRod(Minecraft minecraft, LocalPlayer self) {
      float realYaw = self.getYRot();
      float realPitch = self.getXRot();
      RotationUtils.face(self, 130.0F, 0.0F);
      float wireYaw = self.getYRot();
      float wirePitch = self.getXRot();
      minecraft.gameMode.useItem(self, InteractionHand.MAIN_HAND);
      self.swing(InteractionHand.MAIN_HAND);
      self.setYRot(realYaw);
      self.setXRot(realPitch);
      SilentAim.told(self, wireYaw, wirePitch);
   }

   private static void grapple(Minecraft minecraft, LocalPlayer self, long now) {
      ticks++;
      if (!SilentAim.set(RotationUtils.continuous(self, 130.0F), 0.0F, AmethystQuest.class, false)) {
         stop();
      } else if (!sprinting) {
         if (ticks >= 1) {
            sprinting = true;
            retractedAt = now;
            ticks = 0;
            Debug.chat("amethyst", "sprinting");
         }
      } else if (!retracted) {
         if (now - retractedAt >= 550L && minecraft.gameMode != null) {
            useRod(minecraft, self);
            retracted = true;
            airborne = false;
            grounded = 0;
            afterLanding = 0;
            ticks = 0;
            Debug.chat("amethyst", "hook pulled in — riding it");
         }
      } else {
         if (!self.onGround()) {
            airborne = true;
            grounded = 0;
         } else if (airborne) {
            grounded++;
         }

         boolean landed = grounded >= 3;
         if (landed || ticks >= 100) {
            if (!landed || ++afterLanding > 2) {
               sprinting = false;
               SilentAim.release(AmethystQuest.class);
               Logger.info(
                  String.format(
                     Locale.ROOT,
                     "amethyst grapple over, walking to the temple's marker, landed=%s at=%.1f, %.1f, %.1f",
                     landed,
                     self.getX(),
                     self.getY(),
                     self.getZ()
                  )
               );
               newLeg();
               step = Step.TO_MARKER;
            }
         }
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static void toMarker(LocalPlayer self, ClientLevel level, long now) {
      switch (leg(self, marker, 2, true, "the temple's marker", now).ordinal()) {
         case 0:
            findGuardian(self, level, now);
         case 1:
         default:
            break;
         case 2:
            stop();
      }
   }

   private static void findGuardian(LocalPlayer self, ClientLevel level, long now) {
      Entity npc = nearestGuardian(self, level);
      if (npc == null) {
         Chat.error("Amethyst: couldn't find the Kalhuiki Door Guardian at the temple entrance, stopped.");
         Logger.warn("amethyst found no door guardian, search=24 marker=" + marker.toShortString());
         stop();
      } else {
         guardianAt = npc.blockPosition();
         gives = 0;
         nextAction = 0L;
         if (self.distanceToSqr(npc) <= 16.0) {
            Logger.info("amethyst at the door guardian, offering the jungle key");
            step = Step.GIVE;
         } else {
            Logger.info("amethyst walking to the door guardian, at=" + guardianAt.toShortString());
            newLeg();
            step = Step.TO_GUARDIAN;
         }
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static void toGuardian(LocalPlayer self, long now) {
      switch (leg(self, guardianAt, 2, true, "the door guardian", now).ordinal()) {
         case 0:
            Logger.info("amethyst at the door guardian, offering the jungle key");
            gives = 0;
            nextAction = 0L;
            step = Step.GIVE;
         case 1:
         default:
            break;
         case 2:
            stop();
      }
   }

   private static void give(Minecraft minecraft, LocalPlayer self, ClientLevel level, long now) {
      if (doorOpen) {
         walkIn("the door is open");
      } else if (now < nextAction) {
         NpcAim.keep(AmethystQuest.class, self);
      } else {
         Integer slot = Hotbar.slotOf("jungle key");
         if (slot == null) {
            if (hadKey) {
               walkIn("he took the key");
            } else {
               Chat.warn("Amethyst: no Jungle Key on your hotbar. Put one there and run .amethyst again, or walk in yourself if the door is already open.");
               stop();
            }
         } else {
            hadKey = true;
            Entity npc = nearestGuardian(self, level);
            if (npc != null && !(self.distanceToSqr(npc) > 16.0)) {
               if (NpcAim.ready(AmethystQuest.class, self, npc.getBoundingBox().getCenter(), "amethyst")) {
                  if (++gives > 10) {
                     Chat.error("Amethyst: the door guardian never took the Jungle Key, stopped.");
                     Logger.warn("amethyst hand-over gave up, attempts=10");
                     stop();
                  } else {
                     nextAction = now + 1000L;
                     SilentSwap.useSlot(slot, "jungle key", () -> {
                        if (step == Step.GIVE && minecraft.gameMode != null && npc.isAlive()) {
                           if (offered == null) {
                              offered = RunProfit.offer(self, slot);
                           }

                           minecraft.gameMode.attack(self, npc);
                           self.swing(InteractionHand.MAIN_HAND);
                           Debug.chat("amethyst", "offered the key, attempt " + gives);
                        }
                     });
                  }
               }
            } else if (++gives > 10) {
               Chat.warn("Amethyst: the door guardian is not within 4 blocks any more. Stand next to him and run .amethyst again.");
               stop();
            } else {
               Debug.chat("amethyst", "no guardian in reach yet, attempt " + gives);
               nextAction = now + 1000L;
            }
         }
      }
   }

   private static void walkIn(String why) {
      if (step != Step.INSIDE) {
         RunProfit.settle(offered);
         offered = null;
         if (AutoNucleusModule.templeArmadilloSkip()) {
            Logger.info("amethyst door open, handing over to the armadillo skip, reason=" + why);
            step = Step.SKIP;
            TempleSkip.start(column);
         } else {
            Logger.info("amethyst door open, walking in, reason=" + why + " to=" + opened.toShortString());
            if (walkAsked && Autopilot.active()) {
               Autopilot.stop();
            }

            newLeg();
            step = Step.INSIDE;
         }
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static void goInside(LocalPlayer self, long now) {
      switch (leg(self, opened, 1, true, "the spot past the door", now).ordinal()) {
         case 0:
            if (self.onGround()) {
               startRoute(now);
            }
         case 1:
         default:
            break;
         case 2:
            stop();
      }
   }

   private static void startRoute(long now) {
      AutoP3Module p3 = AutoP3Module.I;
      if (p3 == null) {
         Chat.error("Amethyst: Auto P3 is not available to run the temple parkour, stopped.");
         Logger.warn("amethyst has no auto p3 module for the parkour, at=" + opened.toShortString());
         stop();
      } else {
         List<P3Ring> rings = TempleRoute.rings(opened);
         if (rings.isEmpty()) {
            Chat.error("Amethyst: the temple parkour could not be loaded, stopped.");
            Logger.warn("amethyst temple parkour is missing from the jar");
            stop();
         } else {
            routeRings = rings;
            routeReached = -1;
            routeSince = now;
            routeRuns++;
            step = Step.ROUTE;
            p3.runOverlay(rings);
            Logger.info("amethyst running the temple parkour, at=" + opened.toShortString() + " rings=" + rings.size() + " attempt=" + routeRuns);
            Debug.chat("amethyst", "route anchored at " + opened.toShortString() + ", last ring at " + ((P3Ring)rings.getLast()).centre());
         }
      }
   }

   private static void route(long now) {
      AutoP3Module p3 = AutoP3Module.I;
      if (p3 == null || p3.book().overlay() == null || routeRings == null) {
         Chat.error("Amethyst: Auto P3 stopped running the temple parkour, so the errand stopped.");
         stop();
      } else if (((P3Ring)routeRings.getLast()).activated()) {
         Logger.info("amethyst parkour done, clicking the crystal's barrier");
         p3.clearOverlay();
         routeRings = null;
         barrierPos = null;
         pressingSince = now;
         nextAction = 0L;
         step = Step.PRESS;
      } else {
         for (int i = routeRings.size() - 1; i > routeReached; i--) {
            if (((P3Ring)routeRings.get(i)).activated()) {
               routeReached = i;
               routeSince = now;
               Debug.chat("amethyst", "route at ring " + (i + 1) + "/" + routeRings.size());
               break;
            }
         }

         if (now - routeSince > 30000L) {
            Chat.error("Amethyst: the temple parkour got stuck, stopped.");
            Logger.warn("amethyst parkour stalled, waited=30s ring=" + (routeReached + 1) + " of=" + routeRings.size());
            stop();
         }
      }
   }

   private static void fellInLava() {
      if (AutoP3Module.I != null) {
         AutoP3Module.I.clearOverlay();
      }

      routeRings = null;
      barrierPos = null;
      if (routeRuns >= 3) {
         Chat.error("Amethyst: kept falling in the lava on the way up, stopped.");
         stop();
      } else {
         Logger.info("amethyst fell in the lava, walking back to run the parkour again, to=" + opened.toShortString() + " runs=" + routeRuns);
         newLeg();
         step = Step.INSIDE;
      }
   }

   private static void press(Minecraft minecraft, LocalPlayer self, ClientLevel level, long now) {
      if (now - pressingSince > 120000L) {
         Chat.error("Amethyst: the crystal did not drop after two minutes of clicking, stopped.");
         stop();
      } else {
         CrystalState state = Hollows.crystal(Hollows$Crystal.AMETHYST);
         if (state == CrystalState.NOT_PLACED || state == CrystalState.PLACED) {
            collected();
         } else if (now >= nextAction) {
            nextAction = now + 500L;
            BlockPos barrier = barrierPos != null && level.getBlockState(barrierPos).is(Blocks.BARRIER) && CrystalBarrier.inReach(self, barrierPos)
               ? barrierPos
               : CrystalBarrier.find(level, self.blockPosition(), 8, 5, "amethyst");
            if (barrier != null && CrystalBarrier.inReach(self, barrier)) {
               barrierPos = barrier;
               CrystalBarrier.punchNextTick(barrier, "amethyst", () -> step == Step.PRESS);
            } else {
               Debug.chat("amethyst", "no barrier in reach of " + self.blockPosition().toShortString());
            }
         }
      }
   }

   private static void collected() {
      Chat.send("Amethyst: crystal collected. Warping to the nucleus.");
      stop();
      Hollows.warpToNucleus();
   }

   private static Entity nearestGuardian(LocalPlayer self, ClientLevel level) {
      AABB around = self.getBoundingBox().inflate(24.0);
      Entity best = null;
      double bestDist = Double.MAX_VALUE;
      StringBuilder seen = Debug.on("amethyst") ? new StringBuilder() : null;

      for (Entity entity : level.getEntities(self, around)) {
         String name = strip(entity.getName().getString());
         String shown = entity.getDisplayName() == null ? name : strip(entity.getDisplayName().getString());
         if (seen != null) {
            seen.append(seen.isEmpty() ? "" : ", ").append(name).append(shown.equals(name) ? "" : " (" + shown + ")");
         }

         if (name.contains("kalhuiki door guardian") || shown.contains("kalhuiki door guardian")) {
            double dist = self.distanceToSqr(entity);
            if (dist < bestDist) {
               bestDist = dist;
               best = entity;
            }
         }
      }

      if (best == null && seen != null) {
         Debug.chat("amethyst", "no \"kalhuiki door guardian\" within 24. Entities in the box: " + (seen.isEmpty() ? "none" : seen.toString()));
      }

      return best;
   }

   private static void align(LocalPlayer self, long now) {
      AlignModule align = AlignModule.I;
      if (align == null || !align.isEnabled() || now - aligningSince >= 5000L) {
         if (align != null && align.isEnabled()) {
            align.setEnabled(false);
         }

         Logger.info(String.format(Locale.ROOT, "amethyst aligned, grappling, on=%s x=%.2f z=%.2f", inside.toShortString(), self.getX(), self.getZ()));
         ticks = 0;
         step = Step.TURN;
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static void walk(LocalPlayer self, long now) {
      switch (leg(self, inside, 1, false, "the spot inside", now).ordinal()) {
         case 0:
            AlignModule align = AlignModule.I;
            if (align == null) {
               Chat.error("Amethyst: the Align module is not available, stopped.");
               Logger.warn("amethyst has no align module to centre with, at=" + inside.toShortString());
               stop();
               return;
            }

            if (!self.onGround()) {
               return;
            }

            align.engageAt(inside.getX() + 0.5, inside.getZ() + 0.5);
            aligningSince = now;
            step = Step.ALIGN;
            Debug.chat("amethyst", "on " + inside.toShortString() + " — aligning onto its middle");
         case 1:
         default:
            break;
         case 2:
            stop();
      }
   }

   private static Leg leg(LocalPlayer self, BlockPos target, int within, boolean fromGroundOnly, String what, long now) {
      int off = self.blockPosition().distManhattan(target);
      if (off > within || walkAsked && Autopilot.active()) {
         if (!walkAsked) {
            if (fromGroundOnly && !self.onGround()) {
               return Leg.GOING;
            } else {
               PathfinderModule pathfinder = PathfinderModule.I;
               if (pathfinder != null && !Autopilot.active()) {
                  pathfinder.applyConfig();
                  PathfinderModule.quiet = true;
                  walkAsked = true;
                  walkingSince = now;
                  if (!Autopilot.goTo(target)) {
                     Chat.error("Amethyst: couldn't find a way to walk to " + what + ", stopped.");
                     Logger.warn("amethyst no walking route, to=" + what + " at=" + target.toShortString() + " reason=" + Autopilot.failure());
                     return Leg.GAVE_UP;
                  } else {
                     return Leg.GOING;
                  }
               } else {
                  Chat.error(
                     "Amethyst: "
                        + (pathfinder == null ? "the Pathfinder module is not available" : "the pathfinder is already walking somewhere")
                        + ", stopped."
                  );
                  return Leg.GAVE_UP;
               }
            }
         } else if (!Autopilot.active()) {
            if (++walks < 3) {
               Debug.chat("amethyst", "the walk to " + what + " ended " + off + " off " + target.toShortString() + " — asking again (" + walks + ")");
               walkAsked = false;
               return Leg.GOING;
            } else {
               Chat.error("Amethyst: couldn't walk to " + what + ", stopped.");
               Logger.warn("amethyst walk ended short, to=" + what + " at=" + target.toShortString() + " off=" + off + " reason=" + Autopilot.failure());
               return Leg.GAVE_UP;
            }
         } else if (now - walkingSince > 90000L) {
            Chat.error("Amethyst: walking to " + what + " took too long, stopped.");
            Logger.warn("amethyst walk timed out, to=" + what + " after=90s");
            return Leg.GAVE_UP;
         } else {
            return Leg.GOING;
         }
      } else {
         PathfinderModule.quiet = false;
         return Leg.ARRIVED;
      }
   }

   private static void newLeg() {
      walkAsked = false;
      walks = 0;
   }
}
