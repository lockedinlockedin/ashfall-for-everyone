package com.notmeower.client.impl.hollows;

import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.WorldWarps;
import com.notmeower.client.impl.hollows.Hollows.CrystalState;
import com.notmeower.client.impl.hollows.RunProfit.Offer;
import com.notmeower.client.impl.hollows.SapphireQuest.Step;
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
public final class SapphireQuest {
   public static final String DEBUG = "sapphire";
   private static final String NPC = "professor robot";
   private static final String ITEM = "precursor apparatus";
   private static final String DOOR_LINE = "not one of the compon";
   private static final String DONE_LINE = "already completed the task";
   private static final String FOUND_LINE = "crystal found";
   private static final int SEARCH = 8;
   private static final int SEARCH_Y = 5;
   private static final int DOOR_X = 5;
   private static final int DOOR_Y = 1;
   private static final int DOOR_Z = 0;
   private static final double NPC_REACH = 4.0;
   private static final int AT_DOOR = 3;
   private static final int DOOR_TRIES = 4;
   private static final long DOOR_TIMEOUT_MS = 30000L;
   private static final long DOOR_RETRY_MS = 600L;
   private static final long PRESS_INTERVAL_MS = 500L;
   private static final long GIVE_INTERVAL_MS = 1000L;
   private static final int GIVE_ATTEMPTS = 10;
   private static final long PRESS_TIMEOUT_MS = 120000L;
   private static Step step;
   private static BlockPos barrierPos;
   private static BlockPos column;
   private static BlockPos doorSpot;
   private static long nextAction;
   private static long pressingSince;
   private static int gives;
   private static boolean warpAsked;
   private static int doorTries;
   private static long doorSince;
   private static Offer offered;

   private SapphireQuest() {
   }

   public static boolean running() {
      return step != null;
   }

   public static void start(BlockPos cityColumn) {
      offered = null;
      column = cityColumn;
      doorSpot = cityColumn.offset(5, 1, 0);
      step = Step.GIVE;
      nextAction = 0L;
      gives = 0;
      warpAsked = false;
      doorTries = 0;
      doorSince = System.currentTimeMillis();
      barrierPos = null;
      Logger.info("sapphire errand started, giving the apparatus to professor robot, column=" + cityColumn.toShortString());
      Debug.chat("sapphire", "start, column=" + cityColumn.toShortString() + ", door spot=" + doorSpot.toShortString());
   }

   public static void stop() {
      if (step != null) {
         Debug.chat("sapphire", "stopped at " + step);
      }

      NpcAim.release(SapphireQuest.class);
      step = null;
      column = null;
      doorSpot = null;
      warpAsked = false;
      doorTries = 0;
      barrierPos = null;
   }

   public static void onChat(String raw) {
      if (step != null) {
         String line = strip(raw);
         if (line.contains("professor robot") || line.contains("crystal")) {
            Debug.chat("sapphire", "line: " + raw);
         }

         if (step != Step.GIVE || !line.contains("not one of the compon") && !line.contains("already completed the task")) {
            if (step == Step.PRESS && line.contains("crystal found")) {
               collected();
            }
         } else {
            RunProfit.settle(offered);
            offered = null;
            Logger.info(
               "sapphire door open, warping past it, reason=" + (line.contains("already completed the task") ? "task already done" : "apparatus handed over")
            );
            step = Step.WARP;
            warpAsked = false;
            doorTries = 0;
            doorSince = System.currentTimeMillis();
            nextAction = 0L;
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
                        warp(self, nowx);
                        break;
                     case 2:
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
         NpcAim.keep(SapphireQuest.class, self);
      } else {
         Integer slot = Hotbar.slotOf("precursor apparatus");
         if (slot == null) {
            Chat.warn("Sapphire: no Precursor Apparatus on your hotbar. Put one there and run .sapphire again.");
            stop();
         } else {
            Entity npc = nearestNpc(self, level);
            if (npc == null) {
               if (++gives > 10) {
                  Chat.warn("Sapphire: Professor Robot is not within 4 blocks. Stand closer and run .sapphire again.");
                  stop();
               } else {
                  Debug.chat("sapphire", "no NPC in reach yet, attempt " + gives);
                  nextAction = now + 1000L;
               }
            } else if (NpcAim.ready(SapphireQuest.class, self, npc.getBoundingBox().getCenter(), "sapphire")) {
               if (++gives > 10) {
                  Chat.error("Sapphire: Professor Robot never took the apparatus, stopped.");
                  Logger.warn("sapphire hand-over gave up, attempts=10");
                  stop();
               } else {
                  nextAction = now + 1000L;
                  SilentSwap.useSlot(slot, "sapphire apparatus", () -> {
                     if (step == Step.GIVE && minecraft.gameMode != null && npc.isAlive()) {
                        if (offered == null) {
                           offered = RunProfit.offer(self, slot);
                        }

                        minecraft.gameMode.attack(self, npc);
                        self.swing(InteractionHand.MAIN_HAND);
                        Debug.chat("sapphire", "offered the apparatus, attempt " + gives);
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

      for (Entity entity : level.getEntities(self, around)) {
         String name = strip(entity.getName().getString());
         if (name.contains("professor robot")) {
            double dist = self.distanceToSqr(entity);
            if (dist < bestDist) {
               bestDist = dist;
               best = entity;
            }
         }
      }

      return best;
   }

   private static void warp(LocalPlayer self, long now) {
      if (self.blockPosition().distManhattan(doorSpot) <= 3) {
         Logger.info("sapphire past the door, clicking the barrier");
         step = Step.PRESS;
         pressingSince = now;
         nextAction = 0L;
      } else if (!WorldWarps.running()) {
         if (doorTries >= 4 || now - doorSince > 30000L) {
            Chat.warn("Sapphire: couldn't get past the door. Walk through it and run .sapphire again.");
            Logger.warn(
               "sapphire could not reach the spot past the door, spot="
                  + doorSpot.toShortString()
                  + " tries="
                  + doorTries
                  + " waited="
                  + (now - doorSince)
                  + "ms standing="
                  + self.blockPosition().toShortString()
            );
            stop();
         } else if (!warpAsked || now >= nextAction) {
            if (warpAsked) {
               Logger.info(
                  "sapphire door hop "
                     + doorTries
                     + " did not arrive, asking again from "
                     + self.blockPosition().toShortString()
                     + ", gap="
                     + self.blockPosition().distManhattan(doorSpot)
               );
            }

            warpAsked = true;
            doorTries++;
            nextAction = now + 600L;
            String refused = WorldWarps.start(doorSpot);
            if (refused != null) {
               Logger.info("sapphire door hop refused, reason=" + refused + " try=" + doorTries);
            }
         }
      }
   }

   private static void press(Minecraft minecraft, LocalPlayer self, ClientLevel level, long now) {
      if (now - pressingSince > 120000L) {
         Chat.error("Sapphire: the crystal did not drop after two minutes of clicking, stopped.");
         stop();
      } else {
         CrystalState state = Hollows.crystal(Hollows$Crystal.SAPPHIRE);
         if (state == CrystalState.NOT_PLACED || state == CrystalState.PLACED) {
            collected();
         } else if (now >= nextAction) {
            nextAction = now + 500L;
            BlockPos barrier = barrierPos != null && level.getBlockState(barrierPos).is(Blocks.BARRIER) && CrystalBarrier.inReach(self, barrierPos)
               ? barrierPos
               : CrystalBarrier.find(level, self.blockPosition(), 8, 5, "sapphire");
            if (barrier != null && CrystalBarrier.inReach(self, barrier)) {
               barrierPos = barrier;
               CrystalBarrier.punchNextTick(barrier, "sapphire", () -> step == Step.PRESS);
            } else {
               Debug.chat("sapphire", "no barrier in reach of " + self.blockPosition().toShortString());
            }
         }
      }
   }

   private static void collected() {
      Chat.send("Sapphire: crystal collected. Warping to the nucleus.");
      stop();
      Hollows.warpToNucleus();
   }

   private static String strip(String text) {
      String plain = ChatFormatting.stripFormatting(text);
      return (plain == null ? text : plain).toLowerCase(Locale.ROOT);
   }
}
