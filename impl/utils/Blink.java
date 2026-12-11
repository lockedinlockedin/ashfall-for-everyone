package com.notmeower.client.impl.utils;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.mixin.AccessorClientInput;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundClientInformationPacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundChatAckPacket;
import net.minecraft.network.protocol.game.ServerboundChatSessionUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundChunkBatchReceivedPacket;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundConfigurationAcknowledgedPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Rot;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.StatusOnly;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;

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
public final class Blink {
   private static final Set<Class<?>> HOLD = Set.of(
      Pos.class,
      PosRot.class,
      Rot.class,
      StatusOnly.class,
      ServerboundClientTickEndPacket.class,
      ServerboundPlayerInputPacket.class,
      ServerboundSwingPacket.class,
      ServerboundAttackPacket.class,
      ServerboundInteractPacket.class,
      ServerboundPlayerActionPacket.class,
      ServerboundPlayerCommandPacket.class,
      ServerboundUseItemPacket.class,
      ServerboundUseItemOnPacket.class,
      ServerboundSetCarriedItemPacket.class
   );
   private static final Set<Class<?>> NEVER_HOLD = Set.of(
      ServerboundKeepAlivePacket.class,
      ServerboundPongPacket.class,
      ServerboundAcceptTeleportationPacket.class,
      ServerboundChunkBatchReceivedPacket.class,
      ServerboundPlayerLoadedPacket.class,
      ServerboundConfigurationAcknowledgedPacket.class,
      ServerboundResourcePackPacket.class,
      ServerboundChatAckPacket.class,
      ServerboundChatSessionUpdatePacket.class,
      ServerboundClientCommandPacket.class,
      ServerboundClientInformationPacket.class
   );
   private static final Object LOCK = new Object();
   private static final Deque<List<Packet<?>>> GROUPS = new ArrayDeque();
   private static List<Packet<?>> current = new ArrayList();
   private static volatile boolean charging;
   private static volatile boolean active;
   private static volatile boolean flushing;
   private static volatile boolean holdTickEnds = true;
   public static final int ALL = Integer.MAX_VALUE;
   private static final Packet<?> TICK_END = ServerboundClientTickEndPacket.INSTANCE;
   private static final Input DASH_INPUT = new Input(true, false, false, false, false, false, true);
   private static volatile Input dashInput;

   private Blink() {
   }

   public static boolean active() {
      return active;
   }

   public static boolean flushing() {
      return flushing;
   }

   public static void startCharge() {
      synchronized (LOCK) {
         charging = true;
         active = true;
      }
   }

   public static void endCharge() {
      charging = false;
   }

   public static void discard() {
      synchronized (LOCK) {
         charging = false;
         active = false;
         GROUPS.clear();
         current = new ArrayList();
      }
   }

   public static boolean hold(Packet<?> packet) {
      if (!flushing && active && shouldHold(packet)) {
         synchronized (LOCK) {
            if (!active) {
               return false;
            } else {
               current.add(packet);
               if (packet instanceof ServerboundClientTickEndPacket) {
                  GROUPS.add(current);
                  current = new ArrayList();
               }

               return true;
            }
         }
      } else {
         return false;
      }
   }

   public static void setHoldTickEnds(boolean hold) {
      holdTickEnds = hold;
   }

   public static boolean shouldHold(Packet<?> packet) {
      Class<?> type = packet.getClass();
      if (NEVER_HOLD.contains(type)) {
         return false;
      } else {
         return !holdTickEnds && type == ServerboundClientTickEndPacket.class ? false : HOLD.contains(type);
      }
   }

   private static float impulse(boolean positive, boolean negative) {
      return positive == negative ? 0.0F : (positive ? 1.0F : -1.0F);
   }

   public static Input inputOverride() {
      return dashInput;
   }

   public static int dash(int ticks) {
      return dash(ticks, DASH_INPUT);
   }

   public static int dash(int ticks, Input input) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && minecraft.getConnection() != null && ticks > 0) {
         discard();
         dashInput = input;
         Vec2 move = new Vec2(impulse(input.left(), input.right()), impulse(input.forward(), input.backward())).normalized();
         int done = 0;

         try {
            for (int i = 0; i < ticks; i++) {
               player.input.keyPresses = input;
               ((AccessorClientInput)player.input).ashfall$setMoveVector(move);
               player.tick();
               minecraft.getConnection().send(TICK_END);
               done++;
            }
         } catch (Throwable var10) {
            Logger.error("blink dash aborted after " + done + " of " + ticks + " ticks: " + var10);
         } finally {
            dashInput = null;
         }

         return done;
      } else {
         return 0;
      }
   }

   public static int dash(Input[] sequence) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && minecraft.getConnection() != null && sequence != null && sequence.length != 0) {
         discard();
         int done = 0;

         try {
            for (Input input : sequence) {
               dashInput = input;
               Vec2 move = new Vec2(impulse(input.left(), input.right()), impulse(input.forward(), input.backward())).normalized();
               player.input.keyPresses = input;
               ((AccessorClientInput)player.input).ashfall$setMoveVector(move);
               player.tick();
               minecraft.getConnection().send(TICK_END);
               done++;
            }
         } catch (Throwable var12) {
            Logger.error("blink dash aborted after " + done + " of " + sequence.length + " ticks: " + var12);
         } finally {
            dashInput = null;
         }

         return done;
      } else {
         return 0;
      }
   }

   public static int pump(int maxGroups) {
      if (maxGroups <= 0) {
         return 0;
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.getConnection() == null) {
            discard();
            return 0;
         } else {
            List<List<Packet<?>>> batch = new ArrayList();
            synchronized (LOCK) {
               for (int i = 0; i < maxGroups && !GROUPS.isEmpty(); i++) {
                  batch.add((List)GROUPS.poll());
               }

               if (!charging && GROUPS.isEmpty() && batch.isEmpty() && !current.isEmpty()) {
                  batch.add(current);
                  current = new ArrayList();
               }

               if (!charging && GROUPS.isEmpty() && current.isEmpty()) {
                  active = false;
               }
            }

            if (batch.isEmpty()) {
               return 0;
            } else {
               flushing = true;

               try {
                  for (List<Packet<?>> group : batch) {
                     for (Packet<?> packet : group) {
                        minecraft.getConnection().send(packet);
                     }
                  }
               } catch (Throwable var11) {
               } finally {
                  flushing = false;
               }

               return batch.size();
            }
         }
      }
   }
}
