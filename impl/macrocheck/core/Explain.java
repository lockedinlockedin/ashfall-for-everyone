package com.notmeower.client.impl.macrocheck.core;

import com.notmeower.client.impl.macrocheck.core.Explain.1;
import com.notmeower.client.impl.macrocheck.core.Records.Click;
import com.notmeower.client.impl.macrocheck.core.Records.Command;
import com.notmeower.client.impl.macrocheck.core.Records.Dig;
import com.notmeower.client.impl.macrocheck.core.Records.Dm;
import com.notmeower.client.impl.macrocheck.core.Records.Item;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Exclude(types = {ObfuscationTypes.FLOW_OBFUSCATION, ObfuscationTypes.NUMBER_OBFUSCATION})
public final class Explain {
   static final long DEATH_MS = 10000L;
   static final long RESPAWN_MS = 10000L;
   static final long WORLD_MS = 10000L;
   static final long WARP_MS = 10000L;
   static final long PHASE_MS = 5000L;
   static final long PORTAL_MS = 3000L;
   static final long VOID_MS = 3000L;
   static final long ETHERWARP_MS = 2000L;
   static final int ETHERWARP_USES = 3;
   static final long TRANSMISSION_MS = 2000L;
   static final long TRANSMISSION_LAGGING_MS = 4000L;
   static final long WITHER_MS = 2000L;
   static final long PEARL_MS = 10000L;
   static final long TRAVEL_MS = 3000L;
   static final long RIFTWART_MS = 1500L;
   static final long MOUSEMAT_MS = 2000L;
   static final long KICK_MS = 1000L;
   static final long MESSAGED_MS = 900000L;
   static final long SAME_TICK_MS = 60L;
   static final double SNEAK_EYE = 1.27;
   static final double ETHERWARP_FEET = 0.05;
   static final double ETHERWARP_DEGREES = 25.0;
   static final double ETHERWARP_SLACK = 1.0;
   static final double TRANSMISSION_SLACK = 1.5;
   static final double TRANSMISSION_OFF_RAY = 1.5;
   static final double TRANSMISSION_BEHIND = 0.5;
   static final double WITHER_REACH = 12.0;
   static final double PEARL_REACH = 3.0;
   static final double RIFTWART_DEGREES = 30.0;
   static final Set<String> WARP_WORDS = Set.of(
      "warp", "warpforge", "hub", "is", "island", "home", "visit", "garden", "spawn", "lobby", "l", "play", "rejoin", "joininstance", "dungeon_hub"
   );
   static final Pattern DM = Pattern.compile("^From (?:\\[([^\\]]+)] )?(\\w{1,16}): (.*)$");
   private long death = Long.MIN_VALUE;
   private long respawn = Long.MIN_VALUE;
   private long worldLoad = Long.MIN_VALUE;
   private long warped = Long.MIN_VALUE;
   private long phase = Long.MIN_VALUE;
   private long portal = Long.MIN_VALUE;
   private long voidRisk = Long.MIN_VALUE;
   private long containerClosed = Long.MIN_VALUE;
   private long kickAt = Long.MIN_VALUE;
   private double kick;
   private static final int PEARLS = 4;
   private final double[] pearlX = new double[4];
   private final double[] pearlY = new double[4];
   private final double[] pearlZ = new double[4];
   private final long[] pearlAt = new long[4];
   private int pearlHead;
   private final Map<String, Long> messaged = new HashMap();

   public Explain() {
      Arrays.fill(this.pearlAt, Long.MIN_VALUE);
   }

   public void death(long at) {
      this.death = at;
   }

   public void respawn(long at) {
      this.respawn = at;
   }

   public void worldLoad(long at) {
      this.worldLoad = at;
   }

   public void phase(long at) {
      this.phase = at;
   }

   public void portal(long at) {
      this.portal = at;
   }

   public void voidRisk(long at) {
      this.voidRisk = at;
   }

   public void containerClosed(long at) {
      this.containerClosed = at;
   }

   public void kick(double size, long at) {
      this.kick = at - this.kickAt < 1000L ? Math.max(this.kick, size) : size;
      this.kickAt = at;
   }

   public void pearl(double x, double y, double z, long at) {
      this.pearlX[this.pearlHead] = x;
      this.pearlY[this.pearlHead] = y;
      this.pearlZ[this.pearlHead] = z;
      this.pearlAt[this.pearlHead] = at;
      this.pearlHead = (this.pearlHead + 1) % 4;
   }

   public void command(Command command) {
      if (isWarp(command.line())) {
         this.warped = command.at();
      }
   }

   public void messaged(String name, long at) {
      if (!name.isEmpty()) {
         this.messaged.put(name, at);
         if (this.messaged.size() > 64) {
            this.messaged.values().removeIf(when -> at - when > 900000L);
         }
      }
   }

   public double kick(long at) {
      return at - this.kickAt <= 1000L ? this.kick : 0.0;
   }

   public boolean closedWith(long at) {
      return Math.abs(at - this.containerClosed) <= 60L;
   }

   public boolean messagedRecently(String name, long at) {
      Long when = (Long)this.messaged.get(name);
      return when != null && at - when <= 900000L;
   }

   public String moved(long at, long allowance) {
      if (within(this.death, at, 10000L + allowance)) {
         return "death";
      } else if (within(this.respawn, at, 10000L + allowance)) {
         return "respawn";
      } else if (within(this.worldLoad, at, 10000L + allowance)) {
         return "world load";
      } else if (within(this.warped, at, 10000L + allowance)) {
         return "warp command";
      } else if (within(this.phase, at, 5000L + allowance)) {
         return "dungeon phase";
      } else if (within(this.portal, at, 3000L + allowance)) {
         return "portal";
      } else {
         return within(this.voidRisk, at, 3000L + allowance) ? "void rescue" : null;
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public String teleport(Records$Teleport t, OwnHistory history, Records$LagState state, long allowance) {
      long at = t.arrival();
      String mechanic = this.moved(at, allowance);
      if (mechanic != null) {
         return mechanic;
      } else {
         long transmissionMs = (state == Records$LagState.HEALTHY ? 2000L : 4000L) + allowance;
         int etherwarps = 0;

         for (int k = 0; k < history.acts(); k++) {
            Records$Act act = history.act(k);
            long age = at - act.at();
            if (age >= 0L) {
               if (age > 10000L + allowance) {
                  break;
               }

               if (act instanceof Records$Use use) {
                  switch (1.$SwitchMap$com$notmeower$client$impl$macrocheck$core$Records$Item[use.item().ordinal()]) {
                     case 1:
                        if (age <= 2000L + allowance && etherwarps++ < 3 && etherwarpLanding(t, use, history)) {
                           return "etherwarp";
                        }

                        if (age <= transmissionMs && transmission(t, use, history)) {
                           return "instant transmission";
                        }
                        break;
                     case 2:
                        if (age <= transmissionMs && transmission(t, use, history)) {
                           return "instant transmission";
                        }
                        break;
                     case 3:
                        if (age <= 2000L + allowance && OwnHistory.distance(t.x(), t.y(), t.z(), t.bodyX(), t.bodyY(), t.bodyZ()) <= 12.0) {
                           return "wither impact";
                        }
                        break;
                     case 4:
                        if (this.nearPearl(t.x(), t.y(), t.z(), at, 10000L + allowance)) {
                           return "ender pearl";
                        }
                  }
               } else if (act instanceof Click click && click.travel() && age <= 3000L + allowance) {
                  return "menu travel";
               }
            }
         }

         return null;
      }
   }

   public String rotation(long at, double turn, boolean insideTeleport, Records$Place place, OwnHistory history, long allowance) {
      if (insideTeleport) {
         String mechanic = this.moved(at, allowance);
         if (mechanic != null) {
            return mechanic;
         }
      }

      for (int k = 0; k < history.acts(); k++) {
         Records$Act act = history.act(k);
         long age = at - act.at();
         if (age >= 0L) {
            if (age > Math.max(1500L, 2000L) + allowance) {
               break;
            }

            if (act instanceof Dig dig && dig.netherWart() && place == Records$Place.RIFT && turn <= 30.0 && age <= 1500L + allowance) {
               return "riftwart";
            }

            if (act instanceof Records$Use use && use.item() == Item.MOUSEMAT && age <= 2000L + allowance) {
               return "mousemat";
            }
         }
      }

      return null;
   }

   public String slot(long at, long allowance) {
      return this.moved(at, allowance);
   }

   public static Dm dm(long at, String line) {
      if (line != null && line.startsWith("From ")) {
         Matcher match = DM.matcher(line);
         if (!match.matches()) {
            return null;
         } else {
            String rank = match.group(1) == null ? "" : match.group(1).replace("+", "").strip();
            return new Dm(at, match.group(2).toLowerCase(Locale.ROOT), rank, match.group(3).length());
         }
      } else {
         return null;
      }
   }

   public static boolean isWarp(String line) {
      String trimmed = line.strip();
      int space = trimmed.indexOf(32);
      String word = space < 0 ? trimmed : trimmed.substring(0, space);
      return WARP_WORDS.contains(word) ? true : (word.equals("p") || word.equals("party")) && trimmed.endsWith(" warp");
   }

   private static boolean etherwarpLanding(Records$Teleport t, Records$Use use, OwnHistory history) {
      if (!(Math.abs(frac(t.x()) - 0.5) > 0.01) && !(Math.abs(frac(t.z()) - 0.5) > 0.01)) {
         if (!Double.isNaN(t.groundTop()) && Math.abs(t.y() - (t.groundTop() + 0.05)) > 0.01) {
            return false;
         } else {
            double gap = history.headingGap(t.x(), t.y(), t.z(), 1.27, use.yaw(), use.pitch(), use.at() - 2000L, use.at(), use.reach() + 1.0);
            return gap <= 25.0;
         }
      } else {
         return false;
      }
   }

   private static boolean transmission(Records$Teleport t, Records$Use use, OwnHistory history) {
      double reach = use.item() == Item.ETHERWARP ? 12.0 : use.reach();
      return history.onRay(t.x(), t.y(), t.z(), use.yaw(), use.pitch(), use.at() - 500L, use.at(), reach + 1.5, 1.5, 0.5);
   }

   private boolean nearPearl(double x, double y, double z, long at, long window) {
      for (int i = 0; i < 4; i++) {
         if (within(this.pearlAt[i], at, window) && OwnHistory.distance(x, y, z, this.pearlX[i], this.pearlY[i], this.pearlZ[i]) <= 3.0) {
            return true;
         }
      }

      return false;
   }

   private static boolean within(long stamp, long at, long window) {
      return stamp != Long.MIN_VALUE && at - stamp <= window && at - stamp >= -window;
   }

   private static double frac(double value) {
      return value - Math.floor(value);
   }
}
