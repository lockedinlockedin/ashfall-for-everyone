package com.notmeower.client.impl.hollows;

import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.WorldWarps;
import com.notmeower.client.impl.hollows.CrystalPlacer.Step;
import com.notmeower.client.impl.hollows.Hollows.CrystalState;
import com.notmeower.client.impl.modules.mining.AutoNucleusModule;
import com.notmeower.client.impl.modules.movement.PathfinderModule;
import com.notmeower.client.pathfind.Autopilot;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Display.ItemDisplay;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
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
public final class CrystalPlacer {
   public static final String DEBUG = "nucleus";
   private static final List<CrystalPlacer.Spot> SPOTS = List.of(
      new CrystalPlacer.Spot(Hollows$Crystal.SAPPHIRE, new BlockPos(542, 124, 529)),
      new CrystalPlacer.Spot(Hollows$Crystal.JADE, new BlockPos(542, 124, 502)),
      new CrystalPlacer.Spot(Hollows$Crystal.TOPAZ, new BlockPos(508, 124, 483)),
      new CrystalPlacer.Spot(Hollows$Crystal.AMETHYST, new BlockPos(484, 124, 502)),
      new CrystalPlacer.Spot(Hollows$Crystal.AMBER, new BlockPos(480, 124, 524))
   );
   private static final BlockPos FINISH = new BlockPos(513, 106, 546);
   private static final double COLLECT_RADIUS = 12.0;
   private static final double COLLECT_HEIGHT = 2.5;
   private static final long COLLECT_SETTLE_MS = 4000L;
   private static final long COLLECT_TIMEOUT_MS = 45000L;
   private static final long COLLECT_DONE_MS = 600L;
   private static final double MOVED_SQ = 1.0;
   private static final Map<Integer, Vec3> firstSeen = new HashMap();
   private static int walkingTo = -1;
   private static final int COLLECT_TRIES = 2;
   private static final long PRESS_INTERVAL_MS = 500L;
   private static final int SEARCH = 5;
   private static final int SEARCH_Y = 4;
   private static final int ARRIVED = 3;
   private static final long WARP_TIMEOUT_MS = 30000L;
   private static final long PRESS_TIMEOUT_MS = 60000L;
   private static Step step;
   private static int index;
   private static long stepSince;
   private static long placedAt;
   private static long nextAction;
   private static boolean warpAsked;
   private static BlockPos barrierPos;
   private static final Set<Integer> scenery = new HashSet();
   private static final Map<Integer, Integer> walkedTo = new HashMap();
   private static long lastSeenLoot;
   private static boolean surveyed;
   private static int collected;
   private static Map<String, Integer> beforeLoot = Map.of();
   private static boolean wasQuiet;
   private static boolean quietened;
   private static boolean finished;

   private CrystalPlacer() {
   }

   public static boolean running() {
      return step != null;
   }

   public static boolean collecting() {
      return step == Step.LEAVE || step == Step.COLLECT;
   }

   public static boolean ready() {
      if (!Hollows.crystalsKnown()) {
         return false;
      } else {
         boolean toPlace = false;

         for (Hollows$Crystal crystal : Hollows$Crystal.values()) {
            CrystalState state = Hollows.crystal(crystal);
            if (state == CrystalState.NOT_PLACED) {
               toPlace = true;
            } else if (state != CrystalState.PLACED) {
               return false;
            }
         }

         return toPlace;
      }
   }

   private static void skipPlaced() {
      while (index < SPOTS.size() && Hollows.crystal(((CrystalPlacer.Spot)SPOTS.get(index)).crystal()) == CrystalState.PLACED) {
         Logger.info("nucleus placer skipping " + name(((CrystalPlacer.Spot)SPOTS.get(index)).crystal()) + ", already placed");
         index++;
      }
   }

   public static void start() {
      finished = false;
      scenery.clear();
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null) {
         for (Entity entity : minecraft.level.getEntities((Entity)null, collectBox(), CrystalPlacer::loot)) {
            scenery.add(entity.getId());
         }
      }

      Logger.info("nucleus placer scenery round the finish=" + scenery.size());
      walkedTo.clear();
      firstSeen.clear();
      walkingTo = -1;
      surveyed = false;
      lastSeenLoot = 0L;
      collected = 0;
      index = 0;
      barrierPos = null;
      nextAction = 0L;
      warpAsked = false;
      step = Step.WARP;
      stepSince = System.currentTimeMillis();
      placedAt = stepSince;
      skipPlaced();
      Chat.send("Nucleus: placing your crystals.");
      if (index >= SPOTS.size()) {
         enter(Step.LEAVE);
      } else {
         if (AutoNucleusModule.autoMolePetOn()) {
            enter(Step.PET);
            PetEquip.start("mole", null);
         }

         Debug.chat("nucleus", "start, first spot " + ((CrystalPlacer.Spot)SPOTS.get(index)).at().toShortString());
      }
   }

   public static void stop() {
      if (step != null) {
         Debug.chat("nucleus", "stopped at " + step + ", spot " + index);
         if (WorldWarps.running()) {
            WorldWarps.stop();
         }

         if ((step == Step.COLLECT || step == Step.LEAVE) && Autopilot.active()) {
            Autopilot.stop();
         }

         if (step == Step.PET) {
            PetEquip.stop();
         }
      }

      if (quietened) {
         PathfinderModule.quiet = wasQuiet;
         quietened = false;
      }

      step = null;
      barrierPos = null;
      warpAsked = false;
   }

   public static void onChat(String raw) {
      if (step == Step.PRESS) {
         String line = strip(raw);
         if (line.contains("crystal")) {
            Debug.chat("nucleus", "line: " + raw);
         }

         if (placedLine(line, ((CrystalPlacer.Spot)SPOTS.get(index)).crystal())) {
            placed("the server said so");
         }
      }
   }

   private static boolean placedLine(String line, Hollows$Crystal crystal) {
      return line.contains("placed") && line.contains(crystal.name().toLowerCase(Locale.ROOT));
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public static void tick() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (step != null) {
         if (self != null) {
            ClientLevel now = minecraft.level;
            if (now instanceof ClientLevel && minecraft.gameMode != null) {
               if (!self.hasContainerOpen() && (minecraft.screen == null || minecraft.screen instanceof ChatScreen)) {
                  long nowx = System.currentTimeMillis();
                  switch (step.ordinal()) {
                     case 0:
                        if (!PetEquip.running()) {
                           enter(Step.WARP);
                        }
                        break;
                     case 1:
                        warp(self, nowx);
                        break;
                     case 2:
                        press(minecraft, self, now, nowx);
                        break;
                     case 3:
                        leave(self, nowx);
                        break;
                     case 4:
                        collect(self, now, nowx);
                  }

                  return;
               }

               return;
            }
         }

         stop();
      }
   }

   private static void warp(LocalPlayer self, long now) {
      BlockPos spot = ((CrystalPlacer.Spot)SPOTS.get(index)).at();
      if (self.blockPosition().distManhattan(spot) <= 3) {
         Logger.info(
            "nucleus placer at the spot, crystal="
               + name(((CrystalPlacer.Spot)SPOTS.get(index)).crystal())
               + " spot="
               + spot.toShortString()
               + " travel="
               + (now - stepSince)
               + "ms sincelast="
               + (now - placedAt)
               + "ms"
         );
         enter(Step.PRESS);
         barrierPos = null;
         nextAction = 0L;
      } else if (!WorldWarps.running()) {
         if (!warpAsked && now - stepSince <= 30000L) {
            warpAsked = true;
            String refused = WorldWarps.start(spot);
            if (refused != null) {
               Chat.error("Nucleus: " + refused);
               stop();
            }
         } else {
            Chat.error("Nucleus: couldn't get to the " + name(((CrystalPlacer.Spot)SPOTS.get(index)).crystal()) + " crystal's spot, stopped.");
            Logger.warn(
               "nucleus placer could not reach the spot, crystal="
                  + name(((CrystalPlacer.Spot)SPOTS.get(index)).crystal())
                  + " spot="
                  + spot.toShortString()
                  + " waited="
                  + (now - stepSince)
                  + "ms"
            );
            stop();
         }
      }
   }

   private static void press(Minecraft minecraft, LocalPlayer self, ClientLevel level, long now) {
      if (Hollows.crystal(((CrystalPlacer.Spot)SPOTS.get(index)).crystal()) == CrystalState.PLACED) {
         placed("the player list says so");
      } else if (now - stepSince > 60000L) {
         Chat.error("Nucleus: the " + name(((CrystalPlacer.Spot)SPOTS.get(index)).crystal()) + " crystal did not go in, stopped.");
         Logger.warn("nucleus placer press timed out, crystal=" + name(((CrystalPlacer.Spot)SPOTS.get(index)).crystal()) + " clicked=60s");
         stop();
      } else if (now >= nextAction) {
         BlockPos barrier = barrierPos != null && level.getBlockState(barrierPos).is(Blocks.BARRIER) && CrystalBarrier.inReach(self, barrierPos)
            ? barrierPos
            : CrystalBarrier.find(level, self.blockPosition(), 5, 4, "nucleus");
         if (barrier != null && CrystalBarrier.inReach(self, barrier)) {
            nextAction = now + 500L;
            barrierPos = barrier;
            int pressing = index;
            CrystalBarrier.punchNextTick(barrier, "nucleus", () -> step == Step.PRESS && index == pressing);
         } else {
            Debug.chat("nucleus", "no barrier in reach of " + self.blockPosition().toShortString());
         }
      }
   }

   private static void placed(String why) {
      long now = System.currentTimeMillis();
      Logger.info(
         "nucleus placer placed, crystal=" + name(((CrystalPlacer.Spot)SPOTS.get(index)).crystal()) + " by=" + why + " punching=" + (now - stepSince) + "ms"
      );
      placedAt = now;
      barrierPos = null;
      warpAsked = false;
      index++;
      skipPlaced();
      if (index < SPOTS.size()) {
         enter(Step.WARP);
         Debug.chat("nucleus", "next spot " + ((CrystalPlacer.Spot)SPOTS.get(index)).at().toShortString());
      } else {
         Logger.info("nucleus placer placed all five, warping to the finish");
         enter(Step.LEAVE);
      }
   }

   private static void leave(LocalPlayer self, long now) {
      if (self.blockPosition().distManhattan(FINISH) <= 3) {
         if (WorldWarps.running()) {
            WorldWarps.stop();
         }

         Chat.send("Nucleus: all five crystals placed, picking up the loot.");
         enterCollect(self);
      } else if (!WorldWarps.running()) {
         if (!warpAsked && now - stepSince <= 30000L) {
            warpAsked = true;
            String refused = WorldWarps.start(FINISH);
            if (refused != null) {
               Chat.send("Nucleus: all five crystals placed, picking up the loot.");
               Logger.info("nucleus placer finish warp refused, reason=" + refused);
               enterCollect(self);
            }
         } else {
            Chat.send("Nucleus: all five crystals placed, picking up the loot.");
            Logger.info("nucleus placer could not warp to the finish, finish=" + FINISH.toShortString());
            enterCollect(self);
         }
      }
   }

   private static void collect(LocalPlayer self, ClientLevel level, long now) {
      if (now - stepSince > 45000L) {
         Autopilot.stop();
         finish("timed out with items still out of reach");
      } else {
         AABB around = collectBox();

         for (Entity entity : level.getEntities((Entity)null, around, CrystalPlacer::loot)) {
            Vec3 first = (Vec3)firstSeen.computeIfAbsent(entity.getId(), id -> entity.position());
            double dx = entity.getX() - first.x;
            double dz = entity.getZ() - first.z;
            if (!(entity instanceof ItemEntity) && dx * dx + dz * dz > 1.0 && scenery.add(entity.getId())) {
               Logger.info(
                  "nucleus placer left "
                     + EntityType.getKey(entity.getType()).getPath()
                     + " "
                     + entity.getId()
                     + " alone, it moved from "
                     + BlockPos.containing(first).toShortString()
                     + " (a pet, not loot)"
               );
               if (walkingTo == entity.getId() && Autopilot.active()) {
                  Autopilot.stop();
               }
            }
         }

         if (!Autopilot.active()) {
            if (!surveyed) {
               surveyed = true;
               logAround(level, around);
            }

            Entity nearest = null;
            double best = Double.MAX_VALUE;

            for (Entity entityx : level.getEntities((Entity)null, around, CrystalPlacer::loot)) {
               if (!scenery.contains(entityx.getId()) && (Integer)walkedTo.getOrDefault(entityx.getId(), 0) < 2) {
                  double distance = entityx.distanceToSqr(self);
                  if (distance < best) {
                     best = distance;
                     nearest = entityx;
                  }
               }
            }

            if (nearest == null) {
               if (now - Math.max(lastSeenLoot, stepSince) > (collected > 0 ? 600L : 4000L)) {
                  finish("nothing left on the floor");
               }
            } else {
               lastSeenLoot = now;
               walkingTo = nearest.getId();
               walkedTo.merge(nearest.getId(), 1, Integer::sum);
               if ((Integer)walkedTo.get(nearest.getId()) == 1) {
                  collected++;
               }

               BlockPos at = BlockPos.containing(nearest.getX(), Math.floor(self.getY() + 0.01), nearest.getZ());
               Logger.info("nucleus placer walking to loot at " + at.toShortString() + (walkedTo.get(nearest.getId()) > 1 ? " (again)" : ""));
               if (!Autopilot.goTo(at)) {
                  Logger.info("nucleus placer could not walk to " + EntityType.getKey(nearest.getType()).getPath() + " at " + at.toShortString());
               }
            }
         }
      }
   }

   private static boolean loot(Entity entity) {
      if (!entity.isAlive()) {
         return false;
      } else if (entity instanceof ItemEntity) {
         return true;
      } else if (entity instanceof ItemDisplay display) {
         return !display.getItemStack().isEmpty();
      } else {
         return !(entity instanceof ArmorStand stand)
            ? false
            : !stand.getItemBySlot(EquipmentSlot.HEAD).isEmpty() || !stand.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty();
      }
   }

   private static AABB collectBox() {
      return new AABB(FINISH).inflate(12.0, 2.5, 12.0);
   }

   private static void logAround(ClientLevel level, AABB around) {
      Map<String, Integer> seen = new TreeMap();
      int loot = 0;

      for (Entity entity : level.getEntities((Entity)null, around, e -> !(e instanceof Player))) {
         seen.merge(EntityType.getKey(entity.getType()).getPath(), 1, Integer::sum);
         if (loot(entity)) {
            loot++;
         }
      }

      Logger.info("nucleus placer at the finish, loot=" + loot + " entities=" + seen);
   }

   private static void enterCollect(LocalPlayer self) {
      beforeLoot = DivanStash.counts(self);
      quieten();
      enter(Step.COLLECT);
   }

   private static void quieten() {
      if (!quietened) {
         wasQuiet = PathfinderModule.quiet;
         PathfinderModule.quiet = true;
         quietened = true;
      }
   }

   private static void finish(String why) {
      Logger.info("nucleus placer done, items walked to=" + collected + ", " + why);
      stop();
      Runnable warpHome = () -> {
         finished = true;
         Hollows.warpToNucleus();
      };
      Runnable home = AutoNucleusModule.autoMolePetOn() ? () -> PetEquip.start("endermite", warpHome) : warpHome;
      LocalPlayer self = Minecraft.getInstance().player;
      if (self == null) {
         home.run();
      } else {
         Set<String> loot = new HashSet();
         DivanStash.counts(self).forEach((id, count) -> {
            int before = (Integer)beforeLoot.getOrDefault(id, 0);
            if (count > before) {
               loot.add(id);
               RunProfit.earned(id, count - before);
            }
         });
         Logger.info("nucleus placer loot picked up=" + loot);
         if (!AutoNucleusModule.depositLootOn()) {
            home.run();
         } else {
            DivanStash.startDeposit(loot, home);
         }
      }
   }

   public static boolean consumeFinished() {
      boolean was = finished;
      finished = false;
      return was;
   }

   private static void enter(Step next) {
      step = next;
      stepSince = System.currentTimeMillis();
      warpAsked = false;
   }

   private static String name(Hollows$Crystal crystal) {
      String lower = crystal.name().toLowerCase(Locale.ROOT);
      return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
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
   private record Spot(Hollows$Crystal crystal, BlockPos at) {
   }
}
