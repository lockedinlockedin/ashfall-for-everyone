package com.notmeower.client.autoroute.route;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.autoroute.route.RouteWatch.Hop;
import com.notmeower.client.autoroute.route.RouteWatch.Pending;
import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.autoroute.warp.EyeCalibration;
import com.notmeower.client.autoroute.warp.WarpTrace;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Unload;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.phys.Vec3;

public final class RouteWatch {
   private static final int HISTORY = 40;
   private static final int GHOST_TICKS = 15;
   private static final RouteWatch LISTENER = new RouteWatch();
   private static final Deque<String> log = new ArrayDeque();
   private static final Map<BlockPos, Pending> awaiting = new ConcurrentHashMap();
   private static volatile String doing = "nothing";
   private static int sinceAction = Integer.MAX_VALUE;
   private static final Deque<Hop> hops = new ArrayDeque();
   private static final Deque<RouteWatch.Rate> rates = new ArrayDeque();
   private static final int RATE_WINDOW_TICKS = 40;
   private static int sentSinceFlush;
   private static long lastUseTick = Long.MIN_VALUE;
   private static int seenLandings;
   private static final int SLOT_MS = 50;
   private static final int[] window = new int[20];
   private static int windowAt;
   private static long windowSlot;
   private static int packetsThisTick;
   private static int peakPackets;
   private static final Map<String, Integer> thisSecond = new ConcurrentHashMap();
   private static Map<String, Integer> busiestSecond = Map.of();
   private static int busiestTotal;
   private static int secondTicks;
   private static String hopRing;
   private static long hopStart = -1L;
   private static int hopSent = -1;
   private static int hopLanded = -1;
   private static int sinceRing = -1;
   private static int expectedFor;
   private static final Deque<String> stepTimes = new ArrayDeque();
   private static String stepName;
   private static long stepStarted = -1L;
   private static final double[] EYE_HEIGHTS = new double[]{1.0, 1.1, 1.2, 1.26, 1.31, 1.4, 1.5, 1.54, 1.62};
   private static int firedHops;
   private static int firedBursts;
   private static int widestBurst;
   private static int mintedTicks;
   private static int landedHops;
   private static int exactHops;
   private static int mislandedHops;
   private static int worstMisland;
   private static final Map<String, Integer> faults = new LinkedHashMap();
   private static int originWithOffset;
   private static int originWithoutOffset;
   private static int originNeither;
   private static final Queue<ClientboundPlayerPositionPacket> positions = new ConcurrentLinkedQueue();
   private static Vec3 endOfTick;
   private static int endSinceAction = Integer.MAX_VALUE;
   private static int endExpectedFor;
   private static final ClassValue<String> SHORT_NAMES = new ClassValue<String>() {
      protected String computeValue(Class<?> type) {
         String name = type.getSimpleName();
         if (name.startsWith("Serverbound")) {
            name = name.substring("Serverbound".length());
         }

         return name.endsWith("Packet") ? name.substring(0, name.length() - "Packet".length()) : name;
      }
   };

   private RouteWatch() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static void doing(String description) {
      if (!description.equals(doing)) {
         closeStep();
         stepName = description;
         stepStarted = tick();
      }

      doing = description;
   }

   private static void closeStep() {
      if (stepName != null && stepStarted >= 0L) {
         long spent = tick() - stepStarted;
         if (spent > 0L) {
            if (stepTimes.size() >= 40) {
               stepTimes.removeFirst();
            }

            stepTimes.addLast(String.format("%5d ticks (%5dms)  %s", spent, spent * 50L, stepName));
         }

         stepName = null;
         stepStarted = -1L;
      }
   }

   public static void scoredOrigin(boolean withOffset, boolean withoutOffset) {
      if (withOffset && !withoutOffset) {
         originWithOffset++;
      } else if (withoutOffset && !withOffset) {
         originWithoutOffset++;
      } else if (!withOffset) {
         originNeither++;
      }
   }

   public static void fired(int width, int minted) {
      firedHops += width;
      firedBursts++;
      widestBurst = Math.max(widestBurst, width);
      mintedTicks += minted;
   }

   public static void landedHop(double fromPredicted, int fromRecorded) {
      landedHops++;
      if (fromPredicted == 0.0 && fromRecorded == 0) {
         exactHops++;
      } else {
         mislandedHops++;
         worstMisland = Math.max(worstMisland, fromRecorded);
      }
   }

   public static String tally() {
      StringBuilder summary = new StringBuilder(
         String.format(
            Locale.ROOT,
            "%d hop(s) in %d burst(s), widest %d, %d fabricated tick(s); %d landed, %d exactly",
            firedHops,
            firedBursts,
            widestBurst,
            mintedTicks,
            landedHops,
            exactHops
         )
      );
      if (mislandedHops > 0) {
         summary.append(String.format(Locale.ROOT, ", %d off the recorded landing (worst %d block(s))", mislandedHops, worstMisland));
      }

      int scored = originWithOffset + originWithoutOffset + originNeither;
      if (scored > 0) {
         summary.append(
            String.format(
               Locale.ROOT,
               ". Cast origin, on the %d landing(s) where the two disagreed: %d for the stored feet (+0.05), %d for the live position, %d for neither",
               scored,
               originWithOffset,
               originWithoutOffset,
               originNeither
            )
         );
      }

      if (faults.isEmpty()) {
         summary.append(". No faults.");
         return summary.toString();
      } else {
         summary.append(". Faults: ");
         boolean first = true;

         for (Map$Entry<String, Integer> fault : faults.entrySet()) {
            if (!first) {
               summary.append(", ");
            }

            first = false;
            summary.append(fault.getKey()).append(" x").append(fault.getValue());
         }

         return summary.toString();
      }
   }

   public static void note(String what) {
      add(what);
   }

   public static void trace(String what) {
      Logger.info("route trace: [" + tick() + "] " + doing + " — " + what);
   }

   public static List<String> history() {
      return new ArrayList(log);
   }

   public static void clear() {
      log.clear();
      awaiting.clear();
      hops.clear();
      rates.clear();
      peakPackets = 0;
      windowSlot = 0L;
      thisSecond.clear();
      busiestSecond = Map.of();
      busiestTotal = 0;
      secondTicks = 0;
      sentSinceFlush = 0;
      lastUseTick = Long.MIN_VALUE;
      seenLandings = EtherwarpHandler.landings();
      stepTimes.clear();
      stepName = null;
      stepStarted = -1L;
      hopRing = null;
      hopStart = -1L;
      hopSent = -1;
      hopLanded = -1;
      sinceRing = -1;
      expectedFor = 0;
      firedHops = 0;
      firedBursts = 0;
      widestBurst = 0;
      mintedTicks = 0;
      landedHops = 0;
      exactHops = 0;
      mislandedHops = 0;
      worstMisland = 0;
      originWithOffset = 0;
      originWithoutOffset = 0;
      originNeither = 0;
      faults.clear();
   }

   private static void add(String what) {
      Minecraft minecraft = Minecraft.getInstance();
      long tick = minecraft != null && minecraft.level != null ? minecraft.level.getGameTime() : -1L;
      String line = "[" + tick + "] " + what + "  (route: " + doing + ")";
      if (log.size() >= 40) {
         log.removeFirst();
      }

      log.addLast(line);
      int headline = what.indexOf(" — ");
      if (headline < 0) {
         headline = what.indexOf(" - ");
      }

      String kind = headline > 0 ? what.substring(0, headline) : what;
      if (kind.length() > 24) {
         kind = kind.substring(0, 24);
      }

      faults.merge(kind, 1, Integer::sum);
      Logger.warn("route watch: " + line);
   }

   @EventHandler
   private void onWarpSent(PacketSendEvent event) {
      if (event.getPacket() instanceof ServerboundUseItemPacket) {
         if (hopSent < 0 && hopStart >= 0L) {
            hopSent = sinceHopStart();
         }

         sentSinceFlush++;
         lastUseTick = tick();
      }
   }

   @EventHandler
   private void onSend(PacketSendEvent event) {
      packetsThisTick++;
      thisSecond.merge(shortName(event.getPacket()), 1, Integer::sum);
      if (event.getPacket() instanceof ServerboundUseItemOnPacket used && sinceAction <= 2) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null) {
            awaiting.put(used.getHitResult().getBlockPos(), new Pending(doing, (int)(minecraft.level.getGameTime() & 2147483647L)));
         }
      }
   }

   @EventHandler
   private void onReceive(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundPlayerPositionPacket position) {
         positions.add(position);
      } else {
         if (event.getPacket() instanceof ClientboundBlockUpdatePacket update) {
            awaiting.remove(update.getPos());
         } else if (event.getPacket() instanceof ClientboundOpenScreenPacket) {
            awaiting.clear();
         }
      }
   }

   public static void landed(BlockPos wanted, BlockPos from, Aim aim, Vec3 feet, BlockPos landed) {
      WarpTrace.record(from, aim, landed);
      EyeCalibration.record(feet, aim, landed);
      if (wanted != null && !landed.equals(wanted)) {
         add(
            "WRONG LANDING — aimed at "
               + wanted.toShortString()
               + ", landed on "
               + landed.toShortString()
               + " ("
               + String.format("%.1f", Math.sqrt(landed.distSqr(wanted)))
               + " blocks out). Rings authored from here will be in the wrong place."
               + sweep(feet, aim, landed)
         );
      }
   }

   private static String sweep(Vec3 feet, Aim aim, BlockPos landed) {
      Minecraft minecraft = Minecraft.getInstance();
      if (feet != null && minecraft != null && minecraft.level != null) {
         StringBuilder matches = new StringBuilder();
         StringBuilder all = new StringBuilder();

         for (double height : EYE_HEIGHTS) {
            BlockPos stops = Etherwarps.hit(minecraft.level, feet.add(0.0, height, 0.0), aim.yaw(), aim.pitch());
            BlockPos landing = stops == null ? null : stops.above();
            all.append(all.isEmpty() ? "" : ", ").append(String.format("%.2f", height)).append("→").append(landing == null ? "none" : landing.toShortString());
            if (landed.equals(landing)) {
               matches.append(matches.isEmpty() ? "" : " ").append(String.format("%.2f", height));
            }
         }

         return " Eye heights that would have predicted it: " + (matches.isEmpty() ? "none of " + Arrays.toString(EYE_HEIGHTS) : matches) + " [" + all + "]";
      } else {
         return "";
      }
   }

   private static void setback(ClientboundPlayerPositionPacket position) {
      if (endOfTick != null && endSinceAction <= 20 && endExpectedFor <= 0) {
         double dx = position.change().position().x - endOfTick.x;
         double dy = position.change().position().y - endOfTick.y;
         double dz = position.change().position().z - endOfTick.z;
         double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
         if (!(distance < 0.2)) {
            add(String.format("SETBACK — the server moved you %.2f blocks, %d tick(s) after a route acted", distance, endSinceAction));
         }
      }
   }

   @EventHandler
   private void onTickEnd(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      endOfTick = minecraft.player == null ? null : minecraft.player.position();
      endSinceAction = sinceAction;
      endExpectedFor = expectedFor;
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      ClientboundPlayerPositionPacket position;
      while ((position = (ClientboundPlayerPositionPacket)positions.poll()) != null) {
         if (hopLanded < 0 && hopSent >= 0) {
            hopLanded = sinceHopStart();
         }

         setback(position);
      }

      if (sinceAction < Integer.MAX_VALUE) {
         sinceAction++;
      }

      if (sinceRing >= 0) {
         sinceRing++;
      }

      if (expectedFor > 0 && --expectedFor == 0) {
      }

      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null) {
         advanceWindow();
         peakPackets = Math.max(peakPackets, packetsLastSecond());
         if (++secondTicks >= window.length) {
            int total = 0;

            for (int count : thisSecond.values()) {
               total += count;
            }

            if (total > busiestTotal) {
               busiestTotal = total;
               busiestSecond = new LinkedHashMap(thisSecond);
            }

            thisSecond.clear();
            secondTicks = 0;
         }

         recordRate();
         int now = (int)(minecraft.level.getGameTime() & 2147483647L);
         awaiting.entrySet()
            .removeIf(
               entry -> {
                  if (now - ((Pending)entry.getValue()).tick() < 15) {
                     return false;
                  } else {
                     add(
                        "GHOST — clicked "
                           + ((BlockPos)entry.getKey()).toShortString()
                           + " and nothing happened for 15 ticks (sent while: "
                           + ((Pending)entry.getValue()).context()
                           + ")"
                     );
                     return true;
                  }
               }
            );
      }
   }

   public static void expectingLanding() {
      expectedFor = 20;
   }

   public static void acted() {
      sinceAction = 0;
   }

   public static void ringEnded() {
      closeStep();
      RouteLog.section("ring ended — " + tally());
      doing = "nothing";
      sinceRing = 0;
   }

   public static void ringStarted(String ring) {
      long now = tick();
      if (hopRing != null && hopStart >= 0L && now > hopStart) {
         if (hops.size() >= 40) {
            hops.removeFirst();
         }

         hops.addLast(new Hop(hopRing, hopSent, hopLanded, (int)(now - hopStart)));
      }

      hopRing = ring;
      hopStart = now;
      hopSent = -1;
      hopLanded = -1;
      sinceRing = -1;
   }

   private static void recordRate() {
      int total = EtherwarpHandler.landings();
      int landed = total - seenLandings;
      seenLandings = total;
      if (sentSinceFlush != 0 || landed != 0) {
         long now = tick();
         if (now - lastUseTick > 40L) {
            sentSinceFlush = 0;
         } else {
            if (rates.size() >= 40) {
               rates.removeFirst();
            }

            rates.addLast(new RouteWatch.Rate(now, sentSinceFlush, landed));
            sentSinceFlush = 0;
         }
      }
   }

   private static String shortName(Object packet) {
      return (String)SHORT_NAMES.get(packet.getClass());
   }

   private static void advanceWindow() {
      long slot = System.currentTimeMillis() / 50L;
      if (windowSlot == 0L) {
         windowSlot = slot;
      } else {
         long ended = slot - windowSlot;
         if (ended > 0L) {
            windowSlot = slot;

            for (long i = 0L; i < Math.min(ended, window.length); i++) {
               window[windowAt] = i == 0L ? packetsThisTick : 0;
               windowAt = (windowAt + 1) % window.length;
            }

            packetsThisTick = 0;
         }
      }
   }

   public static int packetsLastSecond() {
      int total = packetsThisTick;

      for (int count : window) {
         total += count;
      }

      return total;
   }

   private static long tick() {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft != null && minecraft.level != null ? minecraft.level.getGameTime() : -1L;
   }

   private static int sinceHopStart() {
      long now = tick();
      return hopStart >= 0L && now >= hopStart ? (int)(now - hopStart) : -1;
   }

   @EventHandler
   private void onWorldUnload(WorldEvent$Unload event) {
      awaiting.clear();
      positions.clear();
      endOfTick = null;
      sinceAction = Integer.MAX_VALUE;
      doing = "nothing";
   }

   public static void speed() {
      if (hops.isEmpty()) {
         Chat.send("route speed: nothing measured yet, run a route and ask again.");
      } else {
         Chat.send("route speed, in ticks from the ring starting (1 tick = 50ms):");
         Chat.send("  ring            fire  land  total");
         int total = 0;
         int worst = 0;

         for (Hop hop : hops) {
            total += hop.total();
            worst = Math.max(worst, hop.total());
            Chat.send(
               String.format(
                  "  %-14s %4s %5s %6d  (%dms)",
                  cut(hop.ring()),
                  hop.toSend() < 0 ? "-" : "+" + hop.toSend(),
                  hop.toLand() < 0 ? "-" : "+" + hop.toLand(),
                  hop.total(),
                  hop.total() * 50
               )
            );
         }

         double average = (double)total / hops.size();
         Chat.send(String.format("  %d hop(s), %.1f ticks each on average (%.0fms), worst %d (%dms).", hops.size(), average, average * 50.0, worst, worst * 50));
         Chat.send("  fire = warp sent, land = you got moved. After that is how long it took to");
         Chat.send("  start the next ring.");
         if (!stepTimes.isEmpty()) {
            Chat.send("slowest steps:");
            List<String> slowest = new ArrayList(stepTimes);
            slowest.sort((a, b) -> Integer.compare(Integer.parseInt(b.trim().split(" ")[0]), Integer.parseInt(a.trim().split(" ")[0])));

            for (int i = 0; i < Math.min(8, slowest.size()); i++) {
               Chat.send("  " + (String)slowest.get(i));
            }
         }

         Logger.info("route speed: " + hops.size() + " hops, avg " + average + " ticks, worst " + worst);
      }
   }

   private static String cut(String name) {
      return name.length() <= 14 ? name : name.substring(0, 13) + "…";
   }

   public static void rate() {
      if (rates.isEmpty()) {
         Chat.send("teleport rate: nothing measured yet, run some warps and ask again.");
      } else {
         long first = ((RouteWatch.Rate)rates.peekFirst()).tick();
         int sent = 0;
         int landed = 0;
         int busiest = 0;
         Chat.send("teleport rate, warps sent against warps landed (1 tick = 50ms):");
         Chat.send("  tick    sent  landed");

         for (RouteWatch.Rate row : rates) {
            sent += row.sent();
            landed += row.landed();
            busiest = Math.max(busiest, row.sent());
            Chat.send(String.format("  %+5d %6d %7d", row.tick() - first, row.sent(), row.landed()));
         }

         long span = ((RouteWatch.Rate)rates.peekLast()).tick() - first + 1L;
         Chat.send(
            String.format(
               "  %d sent, %d landed over %d tick(s), %s per teleport.",
               sent,
               landed,
               span,
               landed == 0 ? "nothing landed" : String.format("%.2f ticks", (double)span / landed)
            )
         );
         Chat.send("  most in one tick: " + busiest + ". Sent above landed means some did not land.");
         Chat.send("  rate: firing " + EtherwarpHandler.rate() + " a tick, asked for " + EtherwarpHandler.perTick + ".");
         Chat.send("  packets: " + packetsLastSecond() + "/s now, " + peakPackets + "/s at the peak.");
         if (!busiestSecond.isEmpty()) {
            List<Map$Entry<String, Integer>> spend = new ArrayList(busiestSecond.entrySet());
            spend.sort((a, b) -> Integer.compare((Integer)b.getValue(), (Integer)a.getValue()));
            StringBuilder line = new StringBuilder();

            for (int i = 0; i < Math.min(6, spend.size()); i++) {
               line.append(line.isEmpty() ? "" : ", ")
                  .append((String)((Map$Entry)spend.get(i)).getKey())
                  .append(" ")
                  .append(((Map$Entry)spend.get(i)).getValue());
            }

            Chat.send("  busiest second was " + busiestTotal + ": " + line);
            Chat.send("  anything other than UseItem or ClientTickEnd isn't a teleport.");
            Logger.info("teleport rate: " + sent + " sent, " + landed + " landed over " + span + " ticks");
         }
      }
   }

   public static void report() {
      if (log.isEmpty()) {
         Chat.send("route watch: nothing recorded, so nothing went wrong.");
      } else {
         Chat.send("route watch: " + log.size() + " event(s), oldest first:");

         for (String line : log) {
            Chat.send("  " + line);
         }
      }
   }

   private record Rate(long tick, int sent, int landed) {
   }
}
