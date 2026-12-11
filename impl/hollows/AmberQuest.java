package com.notmeower.client.impl.hollows;

import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.WorldWarps;
import com.notmeower.client.impl.hollows.AmberQuest.Step;
import com.notmeower.client.impl.hollows.Hollows.CrystalState;
import com.notmeower.client.impl.hollows.RunProfit.Offer;
import com.notmeower.client.impl.modules.mining.AutoNucleusModule;
import com.notmeower.client.impl.modules.render.worldscanner.Structure;
import com.notmeower.client.impl.modules.render.worldscanner.StructureScanner.Anchor;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.SilentSwap;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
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
public final class AmberQuest {
   public static final String DEBUG = "amber";
   private static final String NPC = "king yolkar";
   private static final String ITEM = "goblin egg";
   private static final String STENCH_LINE = "covering you in my foul stench";
   private static final String HURRY_LINE = "get to the goblin queen";
   private static final String FOUND_LINE = "crystal found";
   private static final double NPC_REACH = 4.0;
   private static final int SEARCH = 32;
   private static final int SEARCH_Y = 16;
   private static final int NEAR = 6;
   private static final int NEAR_Y = 4;
   private static final long GIVE_INTERVAL_MS = 500L;
   private static final long PRESS_INTERVAL_MS = 500L;
   private static final int GIVE_ATTEMPTS = 40;
   private static final long QUEEN_WAIT_MS = 60000L;
   private static final long PRESS_TIMEOUT_MS = 120000L;
   private static Step step;
   private static BlockPos queenSpot;
   private static BlockPos barrierPos;
   private static long nextAction;
   private static long pressingSince;
   private static long waitingSince;
   private static int gives;
   private static boolean travelAsked;
   private static boolean settleAsked;
   private static Offer offered;

   private AmberQuest() {
   }

   public static boolean running() {
      return step != null;
   }

   public static void start() {
      offered = null;
      step = Step.GIVE;
      queenSpot = null;
      barrierPos = null;
      nextAction = 0L;
      gives = 0;
      travelAsked = false;
      settleAsked = false;
      Logger.info("amber errand started, giving a goblin egg to king yolkar");
      Debug.chat("amber", "start");
   }

   public static void stop() {
      if (step != null) {
         Debug.chat("amber", "stopped at " + step);
      }

      NpcAim.release(AmberQuest.class);
      step = null;
      queenSpot = null;
      barrierPos = null;
      travelAsked = false;
      settleAsked = false;
   }

   public static void onChat(String raw) {
      if (step != null) {
         String line = strip(raw);
         if (line.contains("yolkar") || line.contains("crystal") || line.contains("stench")) {
            Debug.chat("amber", "line: " + raw);
         }

         if (step != Step.GIVE || !line.contains("covering you in my foul stench") && !line.contains("get to the goblin queen")) {
            if (step == Step.PRESS && line.contains("crystal found")) {
               collected();
            }
         } else {
            RunProfit.settle(offered);
            offered = null;
            Logger.info("amber stench on, heading for the queen, reason=" + (line.contains("get to the goblin queen") ? "already had it" : "egg handed over"));
            step = Step.TRAVEL;
            waitingSince = System.currentTimeMillis();
            travelAsked = false;
         }
      }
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
                        give(minecraft, self, now, nowx);
                        break;
                     case 1:
                        travel(nowx);
                        break;
                     case 2:
                        settle(self);
                        break;
                     case 3:
                        press(minecraft, self, now, nowx);
                  }

                  return;
               }

               return;
            }
         }

         stop();
      }
   }

   private static void give(Minecraft minecraft, LocalPlayer self, ClientLevel level, long now) {
      if (now < nextAction) {
         NpcAim.keep(AmberQuest.class, self);
      } else {
         Integer slot = Hotbar.slotOf("goblin egg");
         if (slot == null) {
            Chat.warn("Amber: no Goblin Egg on your hotbar. Put one there and run .amber again.");
            stop();
         } else {
            Entity npc = nearestNpc(self, level);
            if (npc == null) {
               if (++gives > 40) {
                  Chat.warn("Amber: King Yolkar is not within 4 blocks. Stand closer and run .amber again.");
                  stop();
               } else {
                  Debug.chat("amber", "no NPC in reach yet, attempt " + gives);
                  nextAction = now + 500L;
               }
            } else if (NpcAim.ready(AmberQuest.class, self, npc.getBoundingBox().getCenter(), "amber")) {
               if (++gives > 40) {
                  Chat.error("Amber: King Yolkar never took the Goblin Egg, stopped.");
                  Logger.warn("amber hand-over gave up, attempts=40");
                  stop();
               } else {
                  nextAction = now + 500L;
                  SilentSwap.useSlot(slot, "amber goblin egg", () -> {
                     if (step == Step.GIVE && minecraft.gameMode != null && npc.isAlive()) {
                        if (offered == null) {
                           offered = RunProfit.offer(self, slot);
                        }

                        minecraft.gameMode.attack(self, npc);
                        self.swing(InteractionHand.MAIN_HAND);
                        Debug.chat("amber", "offered the egg, attempt " + gives);
                     }
                  });
               }
            }
         }
      }
   }

   private static Entity nearestNpc(LocalPlayer self, ClientLevel level) {
      AABB around = self.getBoundingBox().inflate(4.0);
      Entity best = null;
      double bestDist = Double.MAX_VALUE;
      StringBuilder seen = Debug.on("amber") ? new StringBuilder() : null;

      for (Entity entity : level.getEntities(self, around)) {
         String name = strip(entity.getName().getString());
         String shown = entity.getDisplayName() == null ? name : strip(entity.getDisplayName().getString());
         if (seen != null) {
            seen.append(seen.isEmpty() ? "" : ", ").append(name).append(shown.equals(name) ? "" : " (" + shown + ")");
         }

         if (name.contains("king yolkar") || shown.contains("king yolkar")) {
            double dist = self.distanceToSqr(entity);
            if (dist < bestDist) {
               bestDist = dist;
               best = entity;
            }
         }
      }

      if (best == null && seen != null) {
         Debug.chat("amber", "no \"king yolkar\" in reach. Entities within 4: " + (seen.isEmpty() ? "none" : seen.toString()));
      }

      return best;
   }

   private static void travel(long now) {
      Anchor queen = AutoNucleusModule.anchorOf(Structure.QUEEN);
      if (queen == null) {
         if (now - waitingSince > 60000L) {
            Chat.warn("Amber: the Goblin Queen was not found within a minute, stopped. Fly around the Goblin Holdout with Structure Finder on and try again.");
            stop();
         } else {
            Debug.chat("amber", "waiting for the Queen to be found");
         }
      } else if (travelAsked) {
         if (!AutoNucleusModule.travelling() && !WorldWarps.running()) {
            Chat.warn("Amber: couldn't reach the Goblin Queen. Get closer and run .amber again while the stench lasts.");
            stop();
         }
      } else {
         travelAsked = true;
         BlockPos marker = queen.marker();
         Debug.chat("amber", "Queen column=" + queen.column().toShortString() + ", marker=" + marker.toShortString());
         String refused = AutoNucleusModule.travelToBlock(marker, "the Queen", AmberQuest::atQueen);
         if (refused != null) {
            Chat.error("Amber: " + refused);
            stop();
         }
      }
   }

   private static void atQueen() {
      step = Step.SETTLE;
      settleAsked = false;
      queenSpot = null;
      barrierPos = null;
   }

   private static void settle(LocalPlayer self) {
      if (queenSpot == null) {
         Minecraft minecraft = Minecraft.getInstance();
         ClientLevel var4 = minecraft.level;
         BlockPos barrier = var4 instanceof ClientLevel ? findBarrier(self, var4) : null;
         if (barrier == null) {
            Chat.warn("Amber: couldn't find the crystal. Stand at it and run .amber again.");
            Logger.warn("amber found no barrier near the queen's marker, search=32 (too far out this lobby, or the chamber has not loaded)");
            stop();
            return;
         }

         queenSpot = barrier.below(2);
         barrierPos = barrier;
         Logger.info("amber barrier found, going to it, barrier=" + barrier.toShortString());
      }

      if (CrystalBarrier.inReach(self, barrierPos)) {
         Logger.info("amber at the crystal, clicking the barrier");
         step = Step.PRESS;
         pressingSince = System.currentTimeMillis();
         nextAction = 0L;
      } else if (!WorldWarps.running()) {
         if (settleAsked) {
            Chat.warn("Amber: couldn't get to the crystal. Stand at it and run .amber again.");
            Logger.warn("amber could not reach the crystal, spot=" + queenSpot.toShortString());
            stop();
         } else {
            settleAsked = true;
            String refused = WorldWarps.start(queenSpot);
            if (refused != null) {
               Chat.error("Amber: " + refused);
               stop();
            }
         }
      }
   }

   private static void press(Minecraft minecraft, LocalPlayer self, ClientLevel level, long now) {
      if (now - pressingSince > 120000L) {
         Chat.error("Amber: the crystal did not drop after two minutes of clicking, stopped. The stench may have worn off on the way over.");
         stop();
      } else {
         CrystalState state = Hollows.crystal(Hollows$Crystal.AMBER);
         if (state == CrystalState.NOT_PLACED || state == CrystalState.PLACED) {
            collected();
         } else if (now >= nextAction) {
            nextAction = now + 500L;
            BlockPos barrier = barrierPos != null && level.getBlockState(barrierPos).is(Blocks.BARRIER) && CrystalBarrier.inReach(self, barrierPos)
               ? barrierPos
               : CrystalBarrier.find(level, self.blockPosition(), 6, 4, "amber");
            if (barrier != null && CrystalBarrier.inReach(self, barrier)) {
               barrierPos = barrier;
               CrystalBarrier.punchNextTick(barrier, "amber", () -> step == Step.PRESS);
            } else {
               Debug.chat("amber", "no barrier in reach of " + self.blockPosition().toShortString());
            }
         }
      }
   }

   private static void collected() {
      Chat.send("Amber: crystal collected. Warping to the nucleus.");
      stop();
      Hollows.warpToNucleus();
   }

   private static BlockPos findBarrier(LocalPlayer self, ClientLevel level) {
      Anchor queen = AutoNucleusModule.anchorOf(Structure.QUEEN);
      BlockPos centre = queen == null ? self.blockPosition() : queen.marker();
      return CrystalBarrier.find(level, centre, 32, 16, "amber");
   }

   private static String strip(String text) {
      String plain = ChatFormatting.stripFormatting(text);
      return (plain == null ? text : plain).toLowerCase(Locale.ROOT);
   }
}
