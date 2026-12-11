package com.notmeower.client.impl.dungeon.bloodblink;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.PathfinderWarps;
import com.notmeower.client.etherpath.WorldWarps;
import com.notmeower.client.impl.utils.DeathTick;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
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
final class StartTiming {
   private static final int WINDOW_LOW = 14;
   private static final int WINDOW_HIGH = 24;
   private static final int BAD_FROM = 20;
   private static final int UNREADY_FROM = 7;
   private static final int UNREADY_TO = 31;
   private static final int LINE_GAP = 24;
   private static final int GIVE_UP_TICKS = 600;
   private static final int ANSWER_TICKS = 20;
   private static final int MAX_CLICKS = 3;
   private static final int AIM_TICKS = 2;
   private static final int MAX_TRIPS = 2;
   private static final int SETTLE_TICKS = 20;
   private static final Pattern COUNTDOWN_FIRST = Pattern.compile("^Starting in 4 seconds\\.$");
   private static final Pattern COUNTDOWN_LINE = Pattern.compile("^Starting in \\d+ seconds?\\.$");
   private static StartTiming.Phase phase;
   private static int phaseSince;
   private static int startedAt;
   private static BlockPos mortFloor;
   private static int mortId = -1;
   private static int aimSince;
   private static int trips;
   private static int readyClicks;
   private static int unreadyClicks;
   private static Boolean asked;
   private static int askedAt;
   private static int windowReadyAt = -1;
   private static boolean menuOurs;
   private static int countdownReading = -1;
   private static int countdownLineAt = -1;
   private static Boolean ready;
   private static final Pattern LEGACY = Pattern.compile("§.");

   private StartTiming() {
   }

   static void reset() {
      stop();
      countdownReading = -1;
      countdownLineAt = -1;
      ready = null;
   }

   static boolean alreadyGood() {
      LocalPlayer self = Minecraft.getInstance().player;
      return self != null && live(self) && countdownReading >= 0 && countdownReading < 20;
   }

   static String phaseName() {
      return phase == null ? "-" : phase.name();
   }

   static void onChat(String line, LocalPlayer self) {
      if (self != null) {
         if (COUNTDOWN_LINE.matcher(line).matches()) {
            countdownLineAt = self.tickCount;
            if (COUNTDOWN_FIRST.matcher(line).matches()) {
               countdownReading = DeathTick.ticksLeft();
               Logger.info(
                  "blood blink: the countdown began at a reading of "
                     + countdownReading
                     + ", tick "
                     + self.tickCount
                     + (countdownReading >= 20 ? ", so Mort would speak before a pulse" : ", so Mort speaks just after one")
               );
            }
         } else {
            String me = self.getGameProfile().name() + " ";
            if (line.endsWith(" is no longer ready!") && line.startsWith(me)) {
               ready = false;
               Logger.info("blood blink: not ready at a reading of " + DeathTick.ticksLeft() + ", tick " + self.tickCount);
            } else if (line.endsWith(" is now ready!") && line.startsWith(me)) {
               ready = true;
               Logger.info("blood blink: ready at a reading of " + DeathTick.ticksLeft() + ", tick " + self.tickCount);
            }
         }
      }
   }

   static boolean begin(ClientLevel level, LocalPlayer self) {
      stop();
      Entity mort = mort(level, self);
      if (mort == null) {
         Logger.info("blood blink: no Mort in sight to time the start with");
         return false;
      } else {
         mortId = mort.getId();
         mortFloor = mort.blockPosition().below();
         startedAt = self.tickCount;
         trips = 0;
         readyClicks = 0;
         unreadyClicks = 0;
         asked = null;
         windowReadyAt = -1;
         phase(inside(self, mort) ? StartTiming.Phase.THERE : StartTiming.Phase.PENDING, self);
         return true;
      }
   }

   static String tick(ClientLevel level, LocalPlayer self, boolean runStarted) {
      if (phase == null) {
         return "not timing";
      } else if (runStarted) {
         return done("the run started first");
      } else if (self.tickCount - startedAt > 600) {
         return done("gave up after 600 ticks");
      } else if (alreadyGood() && asked == null) {
         return done("the countdown is on the good half, reading " + countdownReading);
      } else if (live(self) && phase != StartTiming.Phase.MENU && phase != StartTiming.Phase.OPENING) {
         return done("the countdown began before Mort's menu was up");
      } else {
         Entity mort = level.getEntity(mortId);
         if (mort == null && phase != StartTiming.Phase.MENU) {
            return done("Mort is gone");
         } else {
            switch (phase) {
               case PENDING:
                  if (resting(self)) {
                     String refused = trip(self);
                     if (refused != null) {
                        return done("no way to Mort at " + mortFloor.toShortString() + ": " + refused);
                     }
                  }
                  break;
               case GOING:
                  if (self.blockPosition().below().equals(mortFloor) && !PathfinderWarps.busy()) {
                     WorldWarps.stop();
                     phase(StartTiming.Phase.THERE, self);
                  } else if (!WorldWarps.running() && !PathfinderWarps.busy() && self.tickCount - phaseSince > 10) {
                     if (reach(self, mort) <= 3.0) {
                        phase(StartTiming.Phase.THERE, self);
                     } else {
                        if (trips >= 2) {
                           return done("the trip to Mort ended short of him twice");
                        }

                        Logger.info(
                           "blood blink: the trip to Mort ended short of him, at "
                              + self.blockPosition().toShortString()
                              + "; trying again once the body is at rest"
                        );
                        phase(StartTiming.Phase.PENDING, self);
                     }
                  }
                  break;
               case THERE:
                  if (still(self)) {
                     if (inside(self, mort)) {
                        openMenu(self, mort);
                     } else {
                        phase(StartTiming.Phase.AIMING, self);
                        aimSince = self.tickCount;
                     }
                  } else if (self.tickCount - phaseSince > 20) {
                     return done("never came to rest beside Mort (" + restless(self) + ")");
                  }
                  break;
               case AIMING:
                  float[] look = RotationUtils.look(self.getEyePosition(), mort.getBoundingBox().getCenter());
                  if (!SilentAim.set(RotationUtils.continuous(self, look[0]), look[1], StartTiming.class, true)) {
                     aimSince = self.tickCount;
                  } else if (self.tickCount - aimSince >= 2) {
                     openMenu(self, mort);
                  }
                  break;
               case OPENING:
                  SilentAim.release(StartTiming.class);
                  if (readyMenuOpen() && paneShown()) {
                     menuOurs = true;
                     if (ready == null) {
                        ready = "Ready".equals(paneName());
                     }

                     phase(StartTiming.Phase.MENU, self);
                  } else if (self.tickCount - phaseSince > 40) {
                     return done("Mort's menu never opened");
                  }
                  break;
               case MENU:
                  return menu(self);
            }

            return null;
         }
      }
   }

   private static String menu(LocalPlayer self) {
      if (!readyMenuOpen()) {
         menuOurs = false;
         phase(StartTiming.Phase.THERE, self);
         return null;
      } else {
         if (asked != null) {
            if (asked.equals(ready)) {
               asked = null;
            } else {
               if (self.tickCount - askedAt <= 20) {
                  return null;
               }

               Logger.info("blood blink: the " + (asked ? "ready" : "un-ready") + " was never answered, deciding again");
               asked = null;
            }
         }

         if (!paneShown()) {
            return null;
         } else {
            int reading = DeathTick.ticksLeft();
            boolean live = live(self);
            if (live && countdownReading >= 20) {
               if (Boolean.TRUE.equals(ready)) {
                  return unreadyClicks >= 3
                     ? done("un-readied " + unreadyClicks + " times and it still runs")
                     : click(self, false, "the countdown began at " + countdownReading);
               } else {
                  return null;
               }
            } else if (live) {
               return null;
            } else if (windowReadyAt >= 0 && Boolean.TRUE.equals(ready) && self.tickCount - windowReadyAt > 24) {
               return done("ready, and the party is waiting on somebody else");
            } else if (!Boolean.TRUE.equals(ready) && reading >= 14 && reading <= 24) {
               if (readyClicks >= 3) {
                  return done("readied " + readyClicks + " times without a countdown on the good half");
               } else {
                  windowReadyAt = self.tickCount;
                  return click(self, true, "the window");
               }
            } else if (Boolean.TRUE.equals(ready) && windowReadyAt < 0 && (reading <= 7 || reading >= 31)) {
               return unreadyClicks >= 3 ? done("un-readied " + unreadyClicks + " times") : click(self, false, "the step at 28 is next");
            } else {
               return null;
            }
         }
      }
   }

   static void stop() {
      Minecraft minecraft = Minecraft.getInstance();
      if (menuOurs && minecraft.player != null && readyMenuOpen()) {
         minecraft.player.closeContainer();
      }

      menuOurs = false;
      SilentAim.release(StartTiming.class);
      if (phase == StartTiming.Phase.GOING && WorldWarps.running()) {
         WorldWarps.stop();
      }

      phase = null;
      mortId = -1;
      mortFloor = null;
      asked = null;
   }

   private static String done(String why) {
      Minecraft minecraft = Minecraft.getInstance();
      Logger.info(
         "blood blink: start timing over ("
            + why
            + "), countdown reading "
            + countdownReading
            + ", "
            + readyClicks
            + " ready and "
            + unreadyClicks
            + " un-ready click(s)"
            + (minecraft.player == null ? "" : ", " + (minecraft.player.tickCount - startedAt) + " ticks")
      );
      stop();
      return why;
   }

   private static void phase(StartTiming.Phase next, LocalPlayer self) {
      phase = next;
      phaseSince = self.tickCount;
   }

   private static boolean live(LocalPlayer self) {
      return countdownLineAt >= 0 && self.tickCount - countdownLineAt <= 24;
   }

   private static String trip(LocalPlayer self) {
      trips++;
      String refused = WorldWarps.start(mortFloor, WorldWarps::show, false, () -> {
         LocalPlayer now = Minecraft.getInstance().player;
         if (phase == StartTiming.Phase.GOING && now != null) {
            phase(StartTiming.Phase.THERE, now);
         }
      });
      if (refused != null) {
         return refused;
      } else {
         WorldWarps.quiet();
         phase(StartTiming.Phase.GOING, self);
         Logger.info("blood blink: going to Mort at " + mortFloor.toShortString() + " to time the start, trip " + trips);
         return null;
      }
   }

   private static void openMenu(LocalPlayer self, Entity mort) {
      Minecraft minecraft = Minecraft.getInstance();
      Vec3 at = mort.getBoundingBox().getCenter();
      minecraft.gameMode.interact(self, mort, new EntityHitResult(mort, at), InteractionHand.MAIN_HAND);
      self.swing(InteractionHand.MAIN_HAND);
      phase(StartTiming.Phase.OPENING, self);
      Logger.info("blood blink: opening Mort's menu, reading " + DeathTick.ticksLeft() + (inside(self, mort) ? ", from inside him" : ", turned to him"));
   }

   private static String click(LocalPlayer self, boolean toReady, String why) {
      if (!still(self)) {
         return null;
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         minecraft.gameMode.handleContainerInput(self.containerMenu.containerId, 13, 0, ContainerInput.PICKUP, self);
         asked = toReady;
         askedAt = self.tickCount;
         if (toReady) {
            readyClicks++;
         } else {
            unreadyClicks++;
         }

         Logger.info(
            "blood blink: "
               + (toReady ? "ready" : "un-ready")
               + " in Mort's menu at a reading of "
               + DeathTick.ticksLeft()
               + ", tick "
               + self.tickCount
               + " ("
               + why
               + ")"
         );
         return null;
      }
   }

   private static boolean readyMenuOpen() {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft.screen instanceof AbstractContainerScreen<?> screen
         && "Ready Up".equals(plain(screen.getTitle().getString()))
         && minecraft.player != null
         && minecraft.player.containerMenu.slots.size() > 13;
   }

   private static boolean paneShown() {
      String pane = paneName();
      return "Ready".equals(pane) || "Not Ready".equals(pane);
   }

   private static String paneName() {
      LocalPlayer self = Minecraft.getInstance().player;
      ItemStack pane = ((Slot)self.containerMenu.slots.get(13)).getItem();
      return plain(pane.getHoverName().getString());
   }

   private static boolean still(LocalPlayer self) {
      Vec3 motion = self.getDeltaMovement();
      Input sent = self.getLastSentInput();
      boolean keys = sent.forward() || sent.backward() || sent.left() || sent.right() || sent.jump() || sent.shift() || sent.sprint();
      return self.onGround()
         && !keys
         && !self.isSprinting()
         && !self.isShiftKeyDown()
         && !PathfinderWarps.crouchHeld()
         && !WorldWarps.running()
         && !PathfinderWarps.busy()
         && !PathfinderWarps.holdsHands()
         && motion.x * motion.x + motion.z * motion.z < 1.0E-4;
   }

   private static String restless(LocalPlayer self) {
      Vec3 motion = self.getDeltaMovement();
      Input sent = self.getLastSentInput();
      if (!self.onGround()) {
         return "in the air";
      } else if (sent.forward() || sent.backward() || sent.left() || sent.right() || sent.jump()) {
         return "a movement key sent";
      } else if (sent.shift() || self.isShiftKeyDown() || PathfinderWarps.crouchHeld()) {
         return "sneaking";
      } else if (sent.sprint() || self.isSprinting()) {
         return "sprinting";
      } else if (!WorldWarps.running() && !PathfinderWarps.busy() && !PathfinderWarps.holdsHands()) {
         return motion.x * motion.x + motion.z * motion.z >= 1.0E-4 ? "still moving" : "still now";
      } else {
         return "a warp chain still going";
      }
   }

   private static boolean resting(LocalPlayer self) {
      Vec3 motion = self.getDeltaMovement();
      return self.onGround()
         && !WorldWarps.running()
         && !PathfinderWarps.busy()
         && motion.x * motion.x + motion.z * motion.z < 1.0E-4
         && Math.abs(motion.y) < 0.1;
   }

   private static boolean inside(LocalPlayer self, Entity mort) {
      return mort.getBoundingBox().inflate(mort.getPickRadius()).contains(self.getEyePosition());
   }

   private static double reach(LocalPlayer self, Entity mort) {
      return mort == null ? Double.MAX_VALUE : Math.sqrt(mort.getBoundingBox().distanceToSqr(self.getEyePosition()));
   }

   private static Entity mort(ClientLevel level, LocalPlayer self) {
      Entity tag = null;

      for (Entity entity : level.entitiesForRendering()) {
         if (entity instanceof ArmorStand
            && entity.getCustomName() != null
            && "Mort".equals(plain(entity.getCustomName().getString()))
            && entity.distanceTo(self) < 48.0F
            && (tag == null || entity.distanceTo(self) < tag.distanceTo(self))) {
            tag = entity;
         }
      }

      if (tag == null) {
         return null;
      } else {
         Entity body = null;

         for (Entity entityx : level.entitiesForRendering()) {
            if (entityx != self
               && !(entityx instanceof ArmorStand)
               && entityx.distanceTo(tag) < 2.0F
               && (body == null || entityx.distanceTo(tag) < body.distanceTo(tag))) {
               body = entityx;
            }
         }

         return body != null ? body : tag;
      }
   }

   private static String plain(String text) {
      return LEGACY.matcher(text).replaceAll("").trim();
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
   static enum Phase {
      PENDING,
      GOING,
      THERE,
      AIMING,
      OPENING,
      MENU;
   }
}
