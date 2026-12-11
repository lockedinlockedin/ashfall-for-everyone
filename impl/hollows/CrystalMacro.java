package com.notmeower.client.impl.hollows;

import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.WorldWarps;
import com.notmeower.client.etherpath.nav.NavPlanner;
import com.notmeower.client.impl.hollows.CrystalMacro.1;
import com.notmeower.client.impl.hollows.CrystalMacro.Step;
import com.notmeower.client.impl.hollows.Hollows.CrystalState;
import com.notmeower.client.impl.modules.mining.AutoNucleusModule;
import com.notmeower.client.impl.modules.render.worldscanner.Quarter;
import com.notmeower.client.impl.modules.render.worldscanner.Structure;
import com.notmeower.client.pathfind.Autopilot;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;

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
public final class CrystalMacro {
   private static final List<Hollows$Crystal> ORDER = List.of(
      Hollows$Crystal.AMBER, Hollows$Crystal.SAPPHIRE, Hollows$Crystal.JADE, Hollows$Crystal.AMETHYST, Hollows$Crystal.TOPAZ
   );
   private static final int TRIES = 3;
   private static final long STEP_MS = 600000L;
   private static final long STUCK_MS = 1200000L;
   private static final long BUSY_LOG_MS = 120000L;
   private static final int HOME_POLL_TICKS = 2;
   private static final long WARP_HOME_MS = 8000L;
   private static long warpedHomeAt;
   private static boolean homeOwed;
   private static boolean firstPass;
   private static long homeOwedSince;
   private static final long HOME_GRACE_MS = 2500L;
   private static final int SETTLE_TICKS = 20;
   private static final int RETRY_TICKS = 60;
   private static final int POLL_TICKS = 4;
   private static final int CONFIRM_TICKS = 100;
   private static final int LOOK_TICKS = 40;
   private static final int LOOK_TRIES = 3;
   private static final long LOOK_MS = 240000L;
   private static final int LOOK_COOLDOWN_TICKS = 60;
   private static final int LOOK_ARRIVED = 48;
   private static Step step;
   private static final long GRACE_MS = 60000L;
   private static final long RESET_MS = 60000L;
   private static long sessionStart;
   private static long sessionStopped;
   private static final List<Hollows$Crystal> remaining = new ArrayList();
   private static Hollows$Crystal asked;
   private static int tries;
   private static int wait;
   private static int idle;
   private static String busyWith;
   private static long busySince;
   private static long busySaid;
   private static long stepSince;
   private static Hollows$Crystal saidLooking;
   private static Hollows$Crystal saidLook;
   private static Hollows$Crystal looking;
   private static int looks;
   private static long lookSince;
   private static boolean lookAsked;
   private static BlockPos lookPoint;

   private CrystalMacro() {
   }

   public static boolean running() {
      return step != null;
   }

   public static void toggle() {
      if (running()) {
         Chat.send("Macro: stopped.");
         Logger.info("crystal macro: stopped by the key, on " + on());
         stop();
         AutoNucleusModule.halt();
      } else {
         start();
      }
   }

   public static void start() {
      if (!Hollows.inHollows()) {
         Chat.warn("Macro: you are not in the Crystal Hollows.");
      } else if (!Hollows.crystalsKnown()) {
         Chat.warn(
            "Macro: turn on the crystal list first (SkyBlock Menu, Settings, Personal, User Interface, Player List Info). Otherwise it can't tell when you pick one up."
         );
      } else if (placed()) {
         Chat.send("Macro: all five are already in. Nothing to do.");
      } else {
         long now = System.currentTimeMillis();
         boolean resumed = sessionStart != 0L && sessionStopped != 0L && now - sessionStopped <= 60000L;
         if (resumed) {
            sessionStart = sessionStart + (now - sessionStopped);
         } else {
            sessionStart = now;
            RunProfit.reset();
         }

         sessionStopped = 0L;
         step = Step.FETCH;
         warpedHomeAt = 0L;
         homeOwed = false;
         homeOwedSince = 0L;
         firstPass = true;
         remaining.clear();
         remaining.addAll(ORDER);
         looking = null;
         looks = 0;
         lookAsked = false;
         asked = null;
         tries = 0;
         wait = 0;
         idle = 0;
         saidLooking = null;
         saidLook = null;
         busyWith = null;
         mark();
         Chat.send(resumed ? "Macro: carrying on the same session." : "Macro: running all five (Amber, Sapphire, Jade, Amethyst, Topaz).");
         Logger.info("crystal macro: started, resumed=" + resumed);
      }
   }

   public static void stop() {
      if (step != null) {
         sessionStopped = System.currentTimeMillis();
      }

      CrystalPlacer.stop();
      step = null;
      asked = null;
      saidLooking = null;
      looking = null;
      lookAsked = false;
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public static void tick() {
      if (step != null) {
         if (!Hollows.inHollows()) {
            fail("you left the Crystal Hollows");
         } else if (System.currentTimeMillis() - stepSince > 600000L) {
            fail("nothing has run for ten minutes");
         } else if (step == Step.LOOK && looking != null && AutoNucleusModule.marker(looking) != null) {
            Logger.info(
               "crystal macro: the "
                  + name(looking)
                  + " build turned up while looking, at "
                  + AutoNucleusModule.marker(looking).toShortString()
                  + " — calling the trip off"
            );
            AutoNucleusModule.stopTrip();
            backToFetch();
         } else {
            String running = busyWith();
            if (running != null) {
               idle = 0;
               mark();
               watch(running, System.currentTimeMillis());
            } else {
               busyWith = null;
               idle++;
               if (wait > 0) {
                  wait--;
               } else {
                  switch (step.ordinal()) {
                     case 0:
                        fetch();
                        break;
                     case 1:
                        look();
                        break;
                     case 2:
                        place();
                        break;
                     case 3:
                        awaitReset();
                  }
               }
            }
         }
      }
   }

   private static void fetch() {
      if (remaining.isEmpty()) {
         step = Step.PLACE;
         mark();
      } else {
         for (Hollows$Crystal done : List.copyOf(remaining)) {
            if (AutoNucleusModule.collected(done)) {
               if (asked == done && !AutoNucleusModule.atNucleus()) {
                  wait = 2;
                  return;
               }

               remaining.remove(done);
               if (!firstPass) {
                  homeOwed = true;
               }

               Logger.info("crystal macro: " + name(done) + " done" + (asked == done ? "" : " (already in hand, skipped)") + ", " + remaining.size() + " left");
               if (asked == done) {
                  asked = null;
                  tries = 0;
               }

               saidLooking = null;
               mark();
            }
         }

         if (remaining.isEmpty()) {
            step = Step.PLACE;
            mark();
         } else {
            firstPass = false;
            if (!homeOwed || goHome(true)) {
               Hollows$Crystal want = null;

               for (Hollows$Crystal candidate : remaining) {
                  if (AutoNucleusModule.marker(candidate) != null) {
                     want = candidate;
                     break;
                  }
               }

               if (want == null) {
                  waitForABuild();
               } else {
                  if (asked != null && asked != want) {
                     asked = null;
                     tries = 0;
                  }

                  if (asked == want) {
                     if (idle >= 100) {
                        asked = null;
                        if (++tries >= 3) {
                           fail("the " + name(want) + " run kept ending without the crystal");
                        } else {
                           Logger.info("crystal macro: " + name(want) + " run ended without the crystal, asking again, try=" + (tries + 1) + "/3");
                           wait = 60;
                        }
                     }
                  } else {
                     String refused = AutoNucleusModule.travelTo(want);
                     if (refused != null) {
                        if (refused.endsWith("could not be found in inventory!")) {
                           stop();
                           AutoNucleusModule.halt();
                           Chat.warn("Macro: stopped. " + AutoNucleusModule.nameOf(want) + ": " + refused);
                           Logger.warn("crystal macro: stopped, at=" + name(want) + " reason=" + refused);
                        } else if (++tries >= 3) {
                           fail(refused);
                        } else {
                           Logger.info("crystal macro: " + name(want) + " refused, try=" + (tries + 1) + "/3 reason=" + refused);
                           wait = 60;
                        }
                     } else {
                        asked = want;
                        saidLooking = null;
                        wait = 20;
                        idle = 0;
                        mark();
                     }
                  }
               }
            }
         }
      }
   }

   private static boolean goHome(boolean grace) {
      if (AutoNucleusModule.atNucleus()) {
         homeOwed = false;
         homeOwedSince = 0L;
         warpedHomeAt = 0L;
         return true;
      } else {
         long now = System.currentTimeMillis();
         if (homeOwedSince == 0L) {
            homeOwedSince = now;
         }

         if ((!grace || now - homeOwedSince > 2500L) && (warpedHomeAt == 0L || now - warpedHomeAt > 8000L)) {
            if (warpedHomeAt != 0L && ++tries >= 3) {
               fail("/warp nucleus didn't get you to the nucleus");
               return false;
            }

            warpedHomeAt = now;
            Hollows.warpToNucleus();
            Logger.info("crystal macro: a crystal came in away from the nucleus and nothing warped home, warping");
         }

         wait = 2;
         return false;
      }
   }

   private static void place() {
      if (CrystalPlacer.consumeFinished() || placed()) {
         Logger.info("crystal macro: run handed in, waiting for the crystals to reset");
         step = Step.RESET;
         mark();
      } else if (goHome(homeOwed)) {
         wait = 4;
      }
   }

   private static void awaitReset() {
      boolean anyPlaced = false;

      for (Hollows$Crystal crystal : Hollows$Crystal.values()) {
         anyPlaced |= Hollows.crystal(crystal) == CrystalState.PLACED;
      }

      if (!anyPlaced) {
         remaining.clear();
         remaining.addAll(ORDER);
         asked = null;
         tries = 0;
         looks = 0;
         saidLooking = null;
         saidLook = null;
         step = Step.FETCH;
         mark();
         Chat.send("Macro: starting the next run.");
         Logger.info("crystal macro: crystals reset, next run");
      } else if (System.currentTimeMillis() - stepSince > 60000L) {
         fail("the crystals still read Placed a minute after the hand-in");
      } else {
         wait = 4;
      }
   }

   private static void waitForABuild() {
      Hollows$Crystal want = (Hollows$Crystal)remaining.getFirst();
      if (looks < 3 && regionPoint(want) != null) {
         looking = want;
         lookAsked = false;
         lookSince = System.currentTimeMillis();
         step = Step.LOOK;
         mark();
      } else {
         if (saidLooking != want) {
            saidLooking = want;
            Chat.send(
               "Macro: still can't find the "
                  + name(want)
                  + " build. Fly through "
                  + where(want)
                  + " yourself and it will carry on."
                  + (remaining.size() > 1 ? " Same for: " + others(want) + "." : "")
            );
            Logger.info("crystal macro: nothing reachable after " + looks + " look(s), waiting=" + remaining);
         }

         wait = 40;
      }
   }

   private static void look() {
      Hollows$Crystal want = looking;
      if (want != null && remaining.contains(want)) {
         long now = System.currentTimeMillis();
         if (!lookAsked) {
            BlockPos point = regionPoint(want);
            if (point == null) {
               backToFetch();
            } else {
               lookAsked = true;
               looks++;
               lookPoint = point;
               if (saidLook != want) {
                  saidLook = want;
                  Chat.send("Macro: can't find the " + name(want) + " build yet, so it's flying through " + where(want) + " to look.");
               }

               Logger.info("crystal macro: looking for " + name(want) + ", look=" + looks + " of=3");
               String refused = AutoNucleusModule.travelToBlock(point, where(want), null);
               if (refused != null) {
                  Logger.info("crystal macro: the look towards " + point.toShortString() + " was refused: " + refused);
                  wait = 60;
                  backToFetch();
               }
            }
         } else if (!AutoNucleusModule.travelling() && !WorldWarps.running()) {
            if (now - lookSince > 240000L) {
               Logger.info("crystal macro: the look for " + name(want) + " ran out of time");
            }

            LocalPlayer self = Minecraft.getInstance().player;
            boolean arrived = self != null && lookPoint != null && self.blockPosition().distManhattan(lookPoint) <= 48;
            if (arrived) {
               looks = 3;
            }

            Logger.info(
               "crystal macro: look "
                  + looks
                  + " of 3 for "
                  + name(want)
                  + " ended without it, "
                  + (arrived ? "having got there — no more looking" : "short of " + lookPoint.toShortString())
            );
            wait = 60;
            backToFetch();
         }
      } else {
         backToFetch();
      }
   }

   private static void backToFetch() {
      looking = null;
      lookAsked = false;
      lookPoint = null;
      step = Step.FETCH;
      mark();
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static BlockPos regionPoint(Hollows$Crystal crystal) {
      return switch (1.$SwitchMap$com$notmeower$client$impl$modules$render$worldscanner$Quarter[AutoNucleusModule.errandStart(crystal).quarter().ordinal()]) {
         case 1 -> Hollows.MAGMA_CENTRE;
         case 2 -> Hollows$Quadrant.JUNGLE.centre();
         case 3 -> Hollows$Quadrant.PRECURSOR_REMNANTS.centre();
         case 4 -> Hollows$Quadrant.GOBLIN_HOLDOUT.centre();
         case 5 -> Hollows$Quadrant.MITHRIL_DEPOSITS.centre();
         case 6 -> Hollows.NUCLEUS_CENTRE;
         case 7 -> null;
         default -> throw new MatchException(null, null);
      };
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static String where(Hollows$Crystal crystal) {
      Structure begins = AutoNucleusModule.errandStart(crystal);
      Quarter quarter = begins.quarter();

      return switch (1.$SwitchMap$com$notmeower$client$impl$modules$render$worldscanner$Quarter[quarter.ordinal()]) {
         case 1 -> "the Magma Fields (below y 65)";
         case 2 -> "the Jungle";
         case 3 -> "Precursor Remnants";
         case 4 -> "Goblin Holdout";
         case 5 -> "Mithril Deposits";
         case 6 -> "the Crystal Nucleus";
         case 7 -> "the Hollows";
         default -> throw new MatchException(null, null);
      };
   }

   private static String others(Hollows$Crystal except) {
      StringBuilder out = new StringBuilder();

      for (Hollows$Crystal crystal : remaining) {
         if (crystal != except) {
            out.append(out.isEmpty() ? "" : ", ").append(name(crystal)).append(" in ").append(where(crystal));
         }
      }

      return out.toString();
   }

   private static boolean busy() {
      return busyWith() != null;
   }

   private static String busyWith() {
      if (AutoNucleusModule.travelling()) {
         return "a trip";
      } else if (WorldWarps.running()) {
         return "a warp chain";
      } else if (Autopilot.active()) {
         return "the walker";
      } else if (SapphireQuest.running()) {
         return "the sapphire errand";
      } else if (AmberQuest.running()) {
         return "the amber errand";
      } else if (JadeQuest.running()) {
         return "the jade errand";
      } else if (AmethystQuest.running()) {
         return "the amethyst errand";
      } else if (TopazQuest.running()) {
         return "the topaz errand";
      } else if (CrystalPlacer.running()) {
         return "the hand-in";
      } else if (DivanStash.running()) {
         return "the jade tools";
      } else if (PetEquip.running()) {
         return "the pet swap";
      } else {
         return JaxCall.running() ? "the call to jax" : null;
      }
   }

   private static void watch(String running, long now) {
      if (!running.equals(busyWith)) {
         busyWith = running;
         busySince = now;
         busySaid = now;
      } else if (now - busySince > 1200000L) {
         fail(running + " has been running for " + (now - busySince) / 60000L + " minutes and never finished");
      } else {
         if (now - busySaid > 120000L) {
            busySaid = now;
            Logger.info("crystal macro: still waiting on " + running + ", for " + (now - busySince) / 1000L + "s, on " + on());
         }
      }
   }

   private static boolean placed() {
      if (!Hollows.crystalsKnown()) {
         return false;
      } else {
         for (Hollows$Crystal crystal : Hollows$Crystal.values()) {
            if (Hollows.crystal(crystal) != CrystalState.PLACED) {
               return false;
            }
         }

         return true;
      }
   }

   private static void fail(String why) {
      String where = on();
      stop();
      AutoNucleusModule.halt();
      Chat.warn("Macro: stopped on " + where + ", " + why + ".");
      Logger.warn("crystal macro: stopped, at=" + where + " reason=" + why);
   }

   private static String on() {
      if (step == Step.RESET) {
         return "waiting for the next run";
      } else if (step == Step.PLACE) {
         return "putting them in";
      } else if (step == Step.LOOK && looking != null) {
         return "looking for the " + name(looking) + " build";
      } else if (asked != null) {
         return name(asked);
      } else {
         return remaining.isEmpty() ? "nothing" : name((Hollows$Crystal)remaining.getFirst());
      }
   }

   public static List<Hollows$Crystal> order() {
      return ORDER;
   }

   public static boolean sessionActive() {
      if (sessionStart == 0L) {
         return false;
      } else if (step == null && System.currentTimeMillis() - sessionStopped > 60000L) {
         sessionStart = 0L;
         return false;
      } else {
         return true;
      }
   }

   public static long sessionMillis() {
      return sessionStart == 0L ? 0L : (step == null ? sessionStopped : System.currentTimeMillis()) - sessionStart;
   }

   public static boolean paused() {
      return step == null && sessionStart != 0L;
   }

   public static String status() {
      if (step == null) {
         return "Paused";
      } else if (CrystalPlacer.collecting()) {
         return "Collecting Loot";
      } else if (CrystalPlacer.running()) {
         return "Placing Crystals";
      } else if (DivanStash.depositing()) {
         return "Storing Loot";
      } else if (DivanStash.running()) {
         return "Getting Divan Tools";
      } else {
         boolean home = AutoNucleusModule.atNucleus();
         if (step == Step.RESET) {
            return home ? "Waiting For Reset" : "Warping To Nucleus";
         } else if (step == Step.PLACE || homeOwed) {
            return home ? "Placing Crystals" : "Warping To Nucleus";
         } else if (asked != null && AutoNucleusModule.collected(asked) && !home) {
            return "Warping To Nucleus";
         } else {
            Hollows$Crystal crystal = current();
            if (crystal == null) {
               return "Starting";
            } else {
               String name = AutoNucleusModule.nameOf(crystal);
               if (step != Step.LOOK && AutoNucleusModule.marker(crystal) != null) {
                  return NavPlanner.busy() ? "Finding Path To " + name : "Going To " + name;
               } else {
                  return "Searching For " + name;
               }
            }
         }
      }
   }

   public static Hollows$Crystal current() {
      if (step == Step.LOOK && looking != null) {
         return looking;
      } else if (asked != null) {
         return asked;
      } else {
         if (step == Step.FETCH) {
            for (Hollows$Crystal candidate : remaining) {
               if (!AutoNucleusModule.collected(candidate)) {
                  return candidate;
               }
            }
         }

         return null;
      }
   }

   private static void mark() {
      stepSince = System.currentTimeMillis();
   }

   private static String name(Hollows$Crystal crystal) {
      return AutoNucleusModule.nameOf(crystal).toLowerCase(Locale.ROOT);
   }
}
