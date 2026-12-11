package com.notmeower.client.impl.dungeon.api;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.api.SecretSignals.Attempt;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.utils.Secrets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class SecretSignals {
   private static final SecretSignals LISTENER = new SecretSignals();
   private static final Map<BlockPos, Long> counted = new ConcurrentHashMap();
   private static final Map<BlockPos, Attempt> pending = new ConcurrentHashMap();
   private static final Set<BlockPos> confirmed = ConcurrentHashMap.newKeySet();
   private static final Map<BlockPos, Long> answered = new ConcurrentHashMap();
   private static final Map<BlockPos, Boolean> flippedTo = new ConcurrentHashMap();
   private static final Set<BlockPos> gone = ConcurrentHashMap.newKeySet();
   private static final long ATTEMPT_WINDOW_MS = 3000L;
   private static final Queue<SecretSignals.Pickup> pickups = new ConcurrentLinkedQueue();
   private static final long PICKUP_DEDUPE_MS = 2000L;
   private static final double PICKUP_DEDUPE_RANGE = 1.0;
   private static final long PICKUP_MEMORY_MS = 15000L;
   private static final Set<String> REJECTED = ConcurrentHashMap.newKeySet();
   private static volatile long claimedThrough;
   private static final Set<String> SECRET_ITEMS = Set.of(
      "architect's first draft",
      "candycomb",
      "decoy",
      "defuse kit",
      "dungeon chest key",
      "healing 8 splash potion",
      "healing potion 8 splash potion",
      "healing potion viii splash potion",
      "healing viii splash potion",
      "health potion viii splash potion",
      "inflatable jerry",
      "revive stone",
      "secret dye",
      "spirit leap",
      "superboom tnt",
      "training weights",
      "trap",
      "treasure talisman"
   );
   private static final Map<BlockPos, Long> spent = new ConcurrentHashMap();
   private static final long LEVER_RECLICK_MS = 2000L;

   private SecretSignals() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static void clicked(BlockPos pos) {
      if (counted.putIfAbsent(pos.immutable(), System.currentTimeMillis()) != null) {
         Debug.chat("secrets", "clicked " + pos.toShortString() + " again — same block, so still " + counted.size() + " secrets");
      } else {
         Debug.chat("secrets", "secret clicked at " + pos.toShortString() + " (" + counted.size() + " this session)");
      }
   }

   public static void attempted(BlockPos pos, BlockState before) {
      if (pos != null && before != null) {
         long now = System.currentTimeMillis();
         sweep(now);
         pending.put(pos.immutable(), new Attempt(now, before));
         if (!isSpent(pos)) {
            clicked(pos);
         }
      }
   }

   static void sweep(long now) {
      for (Map$Entry<BlockPos, Attempt> entry : pending.entrySet()) {
         if (now - entry.getValue().at() > 3000L) {
            retract(entry.getKey());
         }
      }
   }

   public static void blockEvent(BlockPos pos, Block block, int event, int value) {
      if (pos != null && block instanceof ChestBlock && event == 1 && value > 0) {
         confirm(pos);
      }
   }

   public static void sectionUpdated(ClientboundSectionBlocksUpdatePacket packet) {
      packet.runUpdates(SecretSignals::blockUpdated);
   }

   public static void blockUpdated(BlockPos pos, BlockState after) {
      Attempt attempt = (Attempt)pending.get(pos);
      if (attempt != null && after != null) {
         BlockState before = attempt.before();
         boolean leverChanged = before.getBlock() instanceof LeverBlock
            && after.getBlock() instanceof LeverBlock
            && before.getValue(LeverBlock.POWERED) != after.getValue(LeverBlock.POWERED);
         boolean secretChanged = !(before.getBlock() instanceof ChestBlock) && !before.equals(after);
         if (leverChanged) {
            flippedTo.put(pos.immutable(), (Boolean)after.getValue(LeverBlock.POWERED));
         }

         if (leverChanged || secretChanged) {
            confirm(pos);
         }
      }
   }

   private static void confirm(BlockPos pos) {
      Attempt attempt = (Attempt)pending.remove(pos);
      long now = System.currentTimeMillis();
      if (attempt != null && now - attempt.at() <= 3000L) {
         clicked(pos);
         counted.put(pos.immutable(), now);
         confirmed.add(pos.immutable());
         answered.put(pos.immutable(), now);
         if (Secrets.persists(attempt.before())) {
            if (attempt.before().getBlock() instanceof LeverBlock) {
               spendFor(pos, 2000L);
            } else {
               spend(pos);
            }
         }
      }
   }

   public static void retract(BlockPos pos) {
      if (pos != null) {
         pending.remove(pos);
      }

      if (pos != null && !confirmed.contains(pos) && counted.remove(pos) != null) {
         Debug.chat("secrets", "took back " + pos.toShortString() + " — it was already spent, so " + counted.size() + " secrets");
      }
   }

   public static boolean flipStands(BlockPos pos, BlockState now) {
      Boolean to = pos == null ? null : (Boolean)flippedTo.get(pos);
      return to != null && now != null && now.getBlock() instanceof LeverBlock && now.getValue(LeverBlock.POWERED) == to;
   }

   public static long answeredAt(BlockPos pos) {
      Long at = pos == null ? null : (Long)answered.get(pos);
      return at == null ? 0L : at;
   }

   public static void gone(BlockPos pos) {
      if (pos != null && !confirmed.contains(pos) && gone.add(pos.immutable())) {
         counted.put(pos.immutable(), System.currentTimeMillis());
         confirmed.add(pos.immutable());
         Debug.chat("secrets", "somebody else took " + pos.toShortString() + " — counted as taken, so " + counted.size() + " secrets");
      }
   }

   public static int clicks() {
      return counted.size();
   }

   public static int clicksSince(long millis) {
      sweep(System.currentTimeMillis());
      int found = 0;

      for (long at : counted.values()) {
         if (at >= millis) {
            found++;
         }
      }

      return found;
   }

   public static boolean pickedUp(ItemStack stack, Vec3 where) {
      return stack != null && !stack.isEmpty() && where != null ? pickedUp(stack.getHoverName().getString(), where) : false;
   }

   static boolean pickedUp(String itemName, Vec3 where) {
      if (itemName != null && where != null) {
         String name = itemName.strip().toLowerCase(Locale.ROOT);
         if (!SECRET_ITEMS.contains(name) && !name.startsWith("blessing of ")) {
            if (REJECTED.add(name)) {
               Logger.info("secret pickup candidate \"" + name + "\"  (not on the secret item list)");
               Debug.chat("secrets", "picked up \"" + name + "\" — not on the secret item list, so it counted as nothing");
            }

            return false;
         } else {
            long now = System.currentTimeMillis();

            for (Map$Entry<BlockPos, Long> entry : counted.entrySet()) {
               if (now - entry.getValue() <= 2000L && entry.getKey().getCenter().distanceToSqr(where) <= 1.0) {
                  return false;
               }
            }

            pickups.add(new SecretSignals.Pickup(now, where));
            pickups.removeIf(pickup -> now - pickup.at() > 15000L);
            Debug.chat("secrets", "secret item picked up near " + BlockPos.containing(where).toShortString());
            return true;
         }
      } else {
         return false;
      }
   }

   public static Set<BlockPos> clickedSince(long millis) {
      sweep(System.currentTimeMillis());
      Set<BlockPos> found = new HashSet();

      for (Map$Entry<BlockPos, Long> entry : counted.entrySet()) {
         if (entry.getValue() >= millis) {
            found.add(entry.getKey());
         }
      }

      return found;
   }

   public static int pickupsSince(long millis) {
      int found = 0;

      for (SecretSignals.Pickup pickup : pickups) {
         if (pickup.at() >= millis) {
            found++;
         }
      }

      return found;
   }

   public static int signalsSince(long millis) {
      return clicksSince(millis) + pickupsSince(millis);
   }

   public static void claimThrough(long millis) {
      if (millis > claimedThrough) {
         claimedThrough = millis;
      }
   }

   public static long claimedThrough() {
      return claimedThrough;
   }

   public static void spend(BlockPos pos) {
      if (pos != null && spent.put(pos.immutable(), Long.MAX_VALUE) == null) {
         Debug.chat("secrets", "done with " + pos.toShortString() + " (" + spentCount() + " finished this world)");
      }
   }

   public static void spendFor(BlockPos pos, long millis) {
      if (pos != null) {
         BlockPos key = pos.immutable();
         Long existing = (Long)spent.get(key);
         if (existing == null || existing != Long.MAX_VALUE) {
            spent.put(key, System.currentTimeMillis() + millis);
            Debug.chat("secrets", "leaving " + pos.toShortString() + " alone for " + millis + "ms");
         }
      }
   }

   public static boolean isSpent(BlockPos pos) {
      Long until = (Long)spent.get(pos);
      if (until == null) {
         return false;
      } else if (until != Long.MAX_VALUE && System.currentTimeMillis() >= until) {
         spent.remove(pos, until);
         return false;
      } else {
         return true;
      }
   }

   public static boolean writtenOff(BlockPos pos) {
      Long until = pos == null ? null : (Long)spent.get(pos);
      return until != null && until == Long.MAX_VALUE;
   }

   public static int spentCount() {
      long now = System.currentTimeMillis();
      int found = 0;

      for (long until : spent.values()) {
         if (until == Long.MAX_VALUE || now < until) {
            found++;
         }
      }

      return found;
   }

   public static void reset() {
      counted.clear();
      pending.clear();
      confirmed.clear();
      answered.clear();
      flippedTo.clear();
      gone.clear();
      pickups.clear();
      spent.clear();
      REJECTED.clear();
      claimedThrough = 0L;
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      reset();
   }

   private record Pickup(long at, Vec3 where) {
   }
}
