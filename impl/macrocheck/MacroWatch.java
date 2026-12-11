package com.notmeower.client.impl.macrocheck;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.DungeonPhaseEvent;
import com.notmeower.client.impl.events.MacroCheckEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.macrocheck.core.Engine;
import com.notmeower.client.impl.macrocheck.core.Engine$Listener;
import com.notmeower.client.impl.macrocheck.core.Explain;
import com.notmeower.client.impl.macrocheck.core.Incident;
import com.notmeower.client.impl.macrocheck.core.OwnHistory$Snapshot;
import com.notmeower.client.impl.macrocheck.core.Records$Act;
import com.notmeower.client.impl.macrocheck.core.Records$Context;
import com.notmeower.client.impl.macrocheck.core.Records$HeldSlot;
import com.notmeower.client.impl.macrocheck.core.Records$Kind;
import com.notmeower.client.impl.macrocheck.core.Records$Place;
import com.notmeower.client.impl.macrocheck.core.Records$Teleport;
import com.notmeower.client.impl.macrocheck.core.Records$Use;
import com.notmeower.client.impl.macrocheck.core.Records.Click;
import com.notmeower.client.impl.macrocheck.core.Records.Command;
import com.notmeower.client.impl.macrocheck.core.Records.Dig;
import com.notmeower.client.impl.macrocheck.core.Records.Dm;
import com.notmeower.client.impl.macrocheck.core.Records.Finding;
import com.notmeower.client.impl.macrocheck.core.Records.Item;
import com.notmeower.client.impl.macrocheck.core.Records.Look;
import com.notmeower.client.impl.macrocheck.core.Records.Message;
import com.notmeower.client.impl.macrocheck.core.Records.Phase;
import com.notmeower.client.impl.macrocheck.core.Records.Turn;
import com.notmeower.client.impl.macrocheck.core.Records.Verdict;
import com.notmeower.client.impl.modules.skyblock.ZeroPingEtherwarpModule;
import com.notmeower.client.impl.utils.AckSeam;
import com.notmeower.client.impl.utils.Automation;
import com.notmeower.client.impl.utils.Blink;
import com.notmeower.client.impl.utils.FullStop;
import com.notmeower.client.impl.utils.InboundBlink;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.PacketBlink;
import com.notmeower.client.impl.utils.PingTracker;
import com.notmeower.client.impl.utils.StasisHold;
import com.notmeower.client.impl.utils.TeleportAck;
import com.notmeower.client.impl.utils.TickBlink;
import com.notmeower.client.impl.utils.TimerEngine;
import com.notmeower.client.mixin.AccessorInventory;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerLookAtPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandSignedPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class MacroWatch {
   private static final Object LOCK = new Object();
   private static final List<MacroCheckEvent> PENDING = new ArrayList();
   private static final Engine ENGINE = new Engine(new MacroWatch.Report());
   private static final MacroWatch LISTENER = new MacroWatch();
   private static final int STAMPS = 256;
   private static final Object[] STAMPED = new Object[256];
   private static final long[] STAMP_AT = new long[256];
   private static int stampHead;
   private static final int CHATS = 64;
   private static final Object[] CHAT = new Object[64];
   private static final long[] CHAT_AT = new long[64];
   private static int chatHead;
   private static int chatCount;
   private static final Set<String> MESSAGE_COMMANDS = Set.of("msg", "w", "tell", "whisper", "message", "m");
   private static final Set<String> REPLY_COMMANDS = Set.of("r", "reply");
   private static final List<String> TRAVEL_MENUS = List.of("spirit leap", "teleport to player", "fast travel", "warp", "desk", "portal");
   private static long pearlUntil = Long.MIN_VALUE;
   private static String lastDmFrom = "";
   private static boolean wasShaping;
   private static long wasHoldMs;
   private static int wasRtt = Integer.MIN_VALUE;
   private static String wasContext = "";

   private MacroWatch() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   static long now() {
      return System.nanoTime() / 1000000L;
   }

   public static void arrived(Packet<?> packet, long nanos) {
      long at = nanos / 1000000L;
      synchronized (LOCK) {
         boolean ping = packet instanceof ClientboundPingPacket;
         ENGINE.lag().arrival(at, ping, InboundBlink.holding());
         if (ping && BlackBox.ON) {
            BlackBox.line(at, "{\"k\":\"ping\",\"t\":" + at + "}");
         }

         if (packet instanceof ClientboundBundlePacket bundle) {
            if (bundle.subPackets() instanceof List<?> subs) {
               for (int i = 0; i < subs.size(); i++) {
                  stamp(subs.get(i), at);
               }
            }
         } else {
            stamp(packet, at);
         }
      }
   }

   private static void stamp(Object packet, long at) {
      if (packet instanceof ClientboundPlayerPositionPacket
         || packet instanceof ClientboundPlayerRotationPacket
         || packet instanceof ClientboundPlayerLookAtPacket
         || packet instanceof ClientboundSetHeldSlotPacket
         || packet instanceof ClientboundPlayerCombatKillPacket
         || packet instanceof ClientboundRespawnPacket
         || packet instanceof ClientboundContainerClosePacket) {
         STAMPED[stampHead] = packet;
         STAMP_AT[stampHead] = at;
         stampHead = (stampHead + 1) % 256;
      } else if (packet instanceof ClientboundSystemChatPacket chat && !chat.overlay() && chatCount < 64) {
         CHAT[Math.floorMod(chatHead + chatCount, 64)] = chat;
         CHAT_AT[Math.floorMod(chatHead + chatCount, 64)] = at;
         chatCount++;
      }
   }

   private static long arrivalOf(Object packet) {
      synchronized (LOCK) {
         for (int k = 0; k < 256; k++) {
            int i = Math.floorMod(stampHead - 1 - k, 256);
            if (STAMPED[i] == packet) {
               STAMPED[i] = null;
               return STAMP_AT[i];
            }
         }
      }

      return now();
   }

   public static void sent(Packet<?> packet) {
      if (!Blink.active() || Blink.flushing() || !Blink.shouldHold(packet)) {
         long at = now();
         if (packet instanceof ServerboundMovePlayerPacket move) {
            synchronized (LOCK) {
               if (move.hasPosition()) {
                  ENGINE.sentPosition(move.getX(0.0), move.getY(0.0), move.getZ(0.0), at);
               }

               if (move.hasRotation()) {
                  ENGINE.sentRotation(move.getYRot(0.0F), move.getXRot(0.0F), at);
               }
            }

            if (BlackBox.ON) {
               BlackBox.line(
                  at,
                  "{\"k\":\"self\",\"t\":"
                     + at
                     + (move.hasPosition() ? ",\"x\":" + move.getX(0.0) + ",\"y\":" + move.getY(0.0) + ",\"z\":" + move.getZ(0.0) : "")
                     + (move.hasRotation() ? ",\"yaw\":" + move.getYRot(0.0F) + ",\"pitch\":" + move.getXRot(0.0F) : "")
                     + "}"
               );
            }
         } else if (packet instanceof ServerboundSetCarriedItemPacket carried) {
            synchronized (LOCK) {
               ENGINE.sentSlot(carried.getSlot(), at);
            }

            if (BlackBox.ON) {
               BlackBox.line(at, "{\"k\":\"self\",\"t\":" + at + ",\"slot\":" + carried.getSlot() + "}");
            }
         } else if (packet instanceof ServerboundUseItemPacket use) {
            act(use(at, use.getHand(), use.getYRot(), use.getXRot(), false));
         } else if (packet instanceof ServerboundUseItemOnPacket use) {
            act(use(at, use.getHand(), Float.NaN, Float.NaN, true));
         } else if (packet instanceof ServerboundPlayerActionPacket action && action.getAction() == Action.START_DESTROY_BLOCK) {
            act(new Dig(at, netherWart(action.getPos())));
         } else if (packet instanceof ServerboundContainerClickPacket) {
            act(new Click(at, travelMenu()));
         } else if (packet instanceof ServerboundChatCommandPacket command) {
            command(at, command.command());
         } else if (packet instanceof ServerboundChatCommandSignedPacket command) {
            command(at, command.command());
         }
      }
   }

   private static void act(Records$Act act) {
      synchronized (LOCK) {
         ENGINE.act(act);
      }

      if (BlackBox.ON) {
         BlackBox.line(act.at(), "{\"k\":\"act\",\"t\":" + act.at() + "," + fields(act) + "}");
      }
   }

   private static void command(long at, String line) {
      String text = line.strip().toLowerCase(Locale.ROOT);
      String[] words = text.split(" ", 3);
      if (MESSAGE_COMMANDS.contains(words[0]) && words.length >= 2) {
         act(new Message(at, words[1]));
      } else if (REPLY_COMMANDS.contains(words[0])) {
         act(new Message(at, lastDmFrom));
      }

      act(new Command(at, text));
   }

   private static Records$Use use(long at, InteractionHand hand, float yaw, float pitch, boolean onBlock) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.isSameThread()) {
         OwnHistory$Snapshot held;
         synchronized (LOCK) {
            held = ENGINE.history().snapshot(at);
         }

         if (onBlock) {
            yaw = held.hasRotation() ? held.yaw() : self.getYRot();
            pitch = held.hasRotation() ? held.pitch() : self.getXRot();
         }

         ItemStack stack = hand == InteractionHand.OFF_HAND
            ? self.getOffhandItem()
            : self.getInventory().getItem(Inventory.isHotbarSlot(held.slot()) ? held.slot() : ((AccessorInventory)self.getInventory()).ashfall$selected());
         if (EtherwarpHandler.isWand(stack)) {
            boolean conduit = stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains("etherwarp conduit");
            return new Records$Use(at, Item.ETHERWARP, conduit ? 57.0 : 61.0, yaw, pitch);
         } else if (ItemTags.hasAbility(stack, "Instant Transmission")) {
            return new Records$Use(at, Item.TRANSMISSION, 12.0, yaw, pitch);
         } else if (ItemTags.hasAbility(stack, "Wither Impact")) {
            return new Records$Use(at, Item.WITHER_IMPACT, 12.0, yaw, pitch);
         } else if (stack.is(Items.ENDER_PEARL)) {
            pearlUntil = at + 10000L;
            return new Records$Use(at, Item.PEARL, 0.0, yaw, pitch);
         } else {
            return ItemTags.skyblockId(stack).equals("SQUEAKY_MOUSEMAT")
               ? new Records$Use(at, Item.MOUSEMAT, 0.0, yaw, pitch)
               : new Records$Use(at, Item.OTHER, 0.0, yaw, pitch);
         }
      } else {
         return new Records$Use(at, Item.OTHER, 0.0, yaw, pitch);
      }
   }

   private static boolean netherWart(BlockPos pos) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      return level != null && minecraft.isSameThread() && level.getBlockState(pos).is(Blocks.NETHER_WART);
   }

   private static boolean travelMenu() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.isSameThread() && minecraft.screen instanceof AbstractContainerScreen<?> screen) {
         String var5 = ChatFormatting.stripFormatting(screen.getTitle().getString()).toLowerCase(Locale.ROOT);

         for (String menu : TRAVEL_MENUS) {
            if (var5.contains(menu)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public static void teleport(ClientboundPlayerPositionPacket packet) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null) {
         long arrival = arrivalOf(packet);
         if (self.isPassenger()) {
            synchronized (LOCK) {
               ENGINE.unclassified(arrival, Records$Kind.TELEPORT, "while riding");
            }

            if (BlackBox.ON) {
               BlackBox.line(arrival, "{\"k\":\"in\",\"t\":" + arrival + ",\"p\":\"tp\",\"ride\":true}");
            }

            flush();
         } else {
            PositionMoveRotation before = PositionMoveRotation.of(self);
            PositionMoveRotation after = PositionMoveRotation.calculateAbsolute(before, packet.change(), packet.relatives());
            Vec3 to = after.position();
            Set<Relative> relatives = packet.relatives();
            int bits = (relatives.contains(Relative.X) ? 1 : 0)
               | (relatives.contains(Relative.Y) ? 2 : 0)
               | (relatives.contains(Relative.Z) ? 4 : 0)
               | (relatives.contains(Relative.Y_ROT) ? 8 : 0)
               | (relatives.contains(Relative.X_ROT) ? 16 : 0);
            Records$Teleport t = new Records$Teleport(
               arrival,
               packet.id(),
               to.x,
               to.y,
               to.z,
               after.yRot(),
               after.xRot(),
               self.getX(),
               self.getY(),
               self.getZ(),
               self.getYRot(),
               self.getXRot(),
               bits,
               packet.change().yRot(),
               packet.change().xRot(),
               groundTop(to)
            );
            Records$Context context = context();
            boolean own = ZeroPingEtherwarpModule.answering();
            synchronized (LOCK) {
               if (own) {
                  ENGINE.ownAnswer(t);
               } else {
                  ENGINE.teleport(t, context);
               }
            }

            if (BlackBox.ON) {
               BlackBox.line(
                  arrival,
                  "{\"k\":\"in\",\"t\":"
                     + arrival
                     + ",\"apply\":"
                     + now()
                     + ",\"p\":\"tp\",\"id\":"
                     + t.id()
                     + ",\"x\":"
                     + t.x()
                     + ",\"y\":"
                     + t.y()
                     + ",\"z\":"
                     + t.z()
                     + ",\"yaw\":"
                     + t.yaw()
                     + ",\"pitch\":"
                     + t.pitch()
                     + ",\"bx\":"
                     + t.bodyX()
                     + ",\"by\":"
                     + t.bodyY()
                     + ",\"bz\":"
                     + t.bodyZ()
                     + ",\"byaw\":"
                     + t.bodyYaw()
                     + ",\"bpitch\":"
                     + t.bodyPitch()
                     + ",\"rel\":"
                     + bits
                     + ",\"dyaw\":"
                     + t.changeYaw()
                     + ",\"dpitch\":"
                     + t.changePitch()
                     + ",\"ground\":"
                     + (Double.isNaN(t.groundTop()) ? "null" : String.valueOf(t.groundTop()))
                     + (own ? ",\"own\":true" : "")
                     + "}"
               );
            }

            flush();
         }
      }
   }

   public static void rotation(ClientboundPlayerRotationPacket packet) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null) {
         long arrival = arrivalOf(packet);
         Turn turn = new Turn(arrival, packet.yRot(), packet.relativeY(), packet.xRot(), packet.relativeX(), self.getYRot(), self.getXRot());
         Records$Context context = context();
         synchronized (LOCK) {
            ENGINE.turn(turn, context);
         }

         if (BlackBox.ON) {
            BlackBox.line(
               arrival,
               "{\"k\":\"in\",\"t\":"
                  + arrival
                  + ",\"apply\":"
                  + now()
                  + ",\"p\":\"rot\",\"yaw\":"
                  + packet.yRot()
                  + ",\"relYaw\":"
                  + packet.relativeY()
                  + ",\"pitch\":"
                  + packet.xRot()
                  + ",\"relPitch\":"
                  + packet.relativeX()
                  + ",\"byaw\":"
                  + turn.bodyYaw()
                  + ",\"bpitch\":"
                  + turn.bodyPitch()
                  + "}"
            );
         }

         flush();
      }
   }

   public static void lookAt(ClientboundPlayerLookAtPacket packet) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null) {
         long arrival = arrivalOf(packet);
         Vec3 from = packet.getFromAnchor().apply(self);
         Vec3 target = packet.getPosition(minecraft.level);
         double dx = target.x - from.x;
         double dy = target.y - from.y;
         double dz = target.z - from.z;
         float pitch = Mth.wrapDegrees((float)(-(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180.0F / (float)Math.PI)));
         float yaw = Mth.wrapDegrees((float)(Mth.atan2(dz, dx) * 180.0F / (float)Math.PI) - 90.0F);
         Records$Context context = context();
         float bodyYaw = self.getYRot();
         float bodyPitch = self.getXRot();
         synchronized (LOCK) {
            ENGINE.look(new Look(arrival, yaw, pitch, bodyYaw, bodyPitch), context);
         }

         if (BlackBox.ON) {
            BlackBox.line(
               arrival,
               "{\"k\":\"in\",\"t\":"
                  + arrival
                  + ",\"apply\":"
                  + now()
                  + ",\"p\":\"look\",\"yaw\":"
                  + yaw
                  + ",\"pitch\":"
                  + pitch
                  + ",\"byaw\":"
                  + bodyYaw
                  + ",\"bpitch\":"
                  + bodyPitch
                  + "}"
            );
         }

         flush();
      }
   }

   public static void lookedAt() {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null) {
         long now = now();
         synchronized (LOCK) {
            ENGINE.history().imposeRotation(self.getYRot(), self.getXRot(), now + 20000L);
         }

         if (BlackBox.ON) {
            BlackBox.line(now, "{\"k\":\"mech\",\"t\":" + now + ",\"m\":\"lookedAt\",\"yaw\":" + self.getYRot() + ",\"pitch\":" + self.getXRot() + "}");
         }
      }
   }

   public static void heldSlot(ClientboundSetHeldSlotPacket packet) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null && Inventory.isHotbarSlot(packet.slot())) {
         long arrival = arrivalOf(packet);
         int selected = ((AccessorInventory)self.getInventory()).ashfall$selected();
         Records$Context context = context();
         synchronized (LOCK) {
            ENGINE.heldSlot(new Records$HeldSlot(arrival, packet.slot(), selected), context);
         }

         if (BlackBox.ON) {
            BlackBox.line(arrival, "{\"k\":\"in\",\"t\":" + arrival + ",\"p\":\"slot\",\"slot\":" + packet.slot() + ",\"selected\":" + selected + "}");
         }

         flush();
      }
   }

   public static void killed(ClientboundPlayerCombatKillPacket packet) {
      LocalPlayer self = Minecraft.getInstance().player;
      long arrival = arrivalOf(packet);
      if (self != null && packet.playerId() == self.getId()) {
         synchronized (LOCK) {
            ENGINE.explain().death(arrival);
         }

         if (BlackBox.ON) {
            BlackBox.line(arrival, "{\"k\":\"in\",\"t\":" + arrival + ",\"p\":\"death\"}");
         }
      }
   }

   public static void respawned(ClientboundRespawnPacket packet) {
      long arrival = arrivalOf(packet);
      synchronized (LOCK) {
         ENGINE.explain().respawn(arrival);
      }

      if (BlackBox.ON) {
         BlackBox.line(arrival, "{\"k\":\"in\",\"t\":" + arrival + ",\"p\":\"respawn\"}");
      }
   }

   public static void containerClosed(ClientboundContainerClosePacket packet) {
      long arrival = arrivalOf(packet);
      synchronized (LOCK) {
         ENGINE.explain().containerClosed(arrival);
      }

      if (BlackBox.ON) {
         BlackBox.line(arrival, "{\"k\":\"in\",\"t\":" + arrival + ",\"p\":\"close\"}");
      }
   }

   private static void readChat() {
      while (true) {
         ClientboundSystemChatPacket packet;
         long arrival;
         synchronized (LOCK) {
            if (chatCount == 0) {
               return;
            }

            packet = (ClientboundSystemChatPacket)CHAT[chatHead];
            arrival = CHAT_AT[chatHead];
            CHAT[chatHead] = null;
            chatHead = (chatHead + 1) % 64;
            chatCount--;
         }

         systemChat(packet, arrival);
      }
   }

   private static void systemChat(ClientboundSystemChatPacket packet, long arrival) {
      Dm dm = Explain.dm(arrival, ChatFormatting.stripFormatting(packet.content().getString()));
      if (dm != null) {
         String sender = dm.sender();
         String rank = dm.rank();
         int length = dm.length();
         lastDmFrom = sender;
         Records$Context context = context();
         synchronized (LOCK) {
            ENGINE.dm(dm, context);
         }

         if (BlackBox.ON) {
            BlackBox.line(
               arrival,
               "{\"k\":\"in\",\"t\":"
                  + arrival
                  + ",\"p\":\"dm\",\"from\":"
                  + BlackBox.quote(BlackBox.name(sender))
                  + ",\"rank\":"
                  + BlackBox.quote(rank)
                  + ",\"len\":"
                  + length
                  + "}"
            );
            BlackBox.trigger("dm", arrival);
         }

         flush();
      }
   }

   public static void knockback(Vec3 movement) {
      long at = now();
      synchronized (LOCK) {
         ENGINE.explain().kick(movement.length(), at);
      }

      if (BlackBox.ON) {
         BlackBox.line(at, "{\"k\":\"mech\",\"t\":" + at + ",\"m\":\"kick\",\"size\":" + movement.length() + "}");
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      long now = now();
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      ClientLevel level = minecraft.level;
      readChat();
      boolean shaping = TickBlink.heldPongs() > 0
         || TickBlink.isReplaying()
         || InboundBlink.holding()
         || PacketBlink.holding()
         || Blink.active()
         || AckSeam.holding()
         || TimerEngine.armed()
         || StasisHold.held()
         || FullStop.engaged()
         || ZeroPingEtherwarpModule.inFlight() > 0
         || TeleportAck.armed();
      long holdMs = TickBlink.heldPongs() > 0 ? TickBlink.holdMs() : 0L;
      int rtt = PingTracker.currentMs();
      synchronized (LOCK) {
         ENGINE.lag().clientTick(now);
         ENGINE.lag().rtt(rtt);
         ENGINE.lag().shaping(now, shaping, holdMs);
         if (self != null && level != null) {
            if (self.isDeadOrDying()) {
               ENGINE.explain().death(now);
               mech(now, "dying");
            }

            if (level.getBlockState(self.blockPosition()).is(BlockTags.PORTALS)) {
               ENGINE.explain().portal(now);
               mech(now, "portal");
            }

            if (self.getY() < level.getMinY() + 2 || self.fallDistance >= 30.0) {
               ENGINE.explain().voidRisk(now);
               mech(now, "void");
            }

            if (now < pearlUntil) {
               for (Entity entity : level.entitiesForRendering()) {
                  if (entity instanceof ThrownEnderpearl pearl && (pearl.getOwner() == null || pearl.getOwner() == self)) {
                     ENGINE.explain().pearl(pearl.getX(), pearl.getY(), pearl.getZ(), now);
                     if (BlackBox.ON) {
                        BlackBox.line(
                           now,
                           "{\"k\":\"mech\",\"t\":"
                              + now
                              + ",\"m\":\"pearl\",\"x\":"
                              + pearl.getX()
                              + ",\"y\":"
                              + pearl.getY()
                              + ",\"z\":"
                              + pearl.getZ()
                              + "}"
                        );
                     }
                  }
               }
            }
         }

         if (ENGINE.open() != null) {
            ENGINE.tick(now, context());
         }
      }

      if (BlackBox.ON) {
         if (shaping != wasShaping || holdMs != wasHoldMs) {
            BlackBox.line(now, "{\"k\":\"hold\",\"t\":" + now + ",\"on\":" + shaping + ",\"ms\":" + holdMs + "}");
         }

         if (rtt != wasRtt) {
            BlackBox.line(now, "{\"k\":\"rtt\",\"t\":" + now + ",\"ms\":" + rtt + "}");
         }

         Records$Context here = context();
         String place = here.place() + "/" + here.garden() + "/" + here.automating() + "/" + here.runner();
         if (!place.equals(wasContext)) {
            BlackBox.line(
               now,
               "{\"k\":\"ctx\",\"t\":"
                  + now
                  + ",\"place\":\""
                  + here.place()
                  + "\",\"garden\":"
                  + here.garden()
                  + ",\"auto\":"
                  + here.automating()
                  + ",\"runner\":"
                  + BlackBox.quote(here.runner())
                  + "}"
            );
            wasContext = place;
         }

         BlackBox.line(now, "{\"k\":\"tick\",\"t\":" + now + "}");
         BlackBox.tick(now);
      }

      wasShaping = shaping;
      wasHoldMs = holdMs;
      wasRtt = rtt;
      flush();
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      long now = now();
      if (event instanceof WorldEvent$Load) {
         synchronized (LOCK) {
            ENGINE.worldLoad(now);
         }

         if (BlackBox.ON) {
            BlackBox.line(now, "{\"k\":\"world\",\"t\":" + now + "}");
         }
      } else if (Minecraft.getInstance().getConnection() == null) {
         BlackBox.disconnected(now);
      }
   }

   @EventHandler
   private void onPhase(DungeonPhaseEvent event) {
      long now = now();
      synchronized (LOCK) {
         ENGINE.explain().phase(now);
      }

      mech(now, "phase");
   }

   private static void mech(long at, String what) {
      if (BlackBox.ON) {
         BlackBox.line(at, "{\"k\":\"mech\",\"t\":" + at + ",\"m\":\"" + what + "\"}");
      }
   }

   private static Records$Context context() {
      Island area = LocationUtils.currentArea();
      Records$Place place;
      if (!LocationUtils.inSkyblock()) {
         place = Records$Place.NORMAL;
      } else {
         place = switch (area) {
            case DUNGEON, KUUDRA -> Records$Place.LOG_ONLY;
            case RIFT -> Records$Place.RIFT;
            case UNKNOWN -> Records$Place.UNKNOWN;
            default -> Records$Place.NORMAL;
         };
      }

      return new Records$Context(place, area == Island.GARDEN, Automation.activeWithin(15000L), Automation.runner(), System.currentTimeMillis());
   }

   private static double groundTop(Vec3 feet) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level == null) {
         return Double.NaN;
      } else {
         BlockPos below = BlockPos.containing(feet.x, feet.y - 0.06, feet.z);
         BlockState state = level.getBlockState(below);
         VoxelShape shape = state.getCollisionShape(level, below);
         return shape.isEmpty() ? Double.NaN : below.getY() + shape.max(Axis.Y);
      }
   }

   private static void flush() {
      List<MacroCheckEvent> events;
      synchronized (LOCK) {
         if (PENDING.isEmpty()) {
            return;
         }

         events = new ArrayList(PENDING);
         PENDING.clear();
      }

      for (MacroCheckEvent event : events) {
         AshFallClient.eventBus.post(event);
      }
   }

   private static String fields(Records$Act act) {
      return switch (act) {
         case Records$Use use -> "\"a\":\"use\",\"item\":\""
            + use.item()
            + "\",\"reach\":"
            + use.reach()
            + ",\"yaw\":"
            + use.yaw()
            + ",\"pitch\":"
            + use.pitch();
         case Dig dig -> "\"a\":\"dig\",\"wart\":" + dig.netherWart();
         case Click click -> "\"a\":\"click\",\"travel\":" + click.travel();
         case Command command -> "\"a\":\"command\",\"warp\":" + Explain.isWarp(command.line());
         case Message message -> "\"a\":\"message\",\"to\":" + BlackBox.quote(BlackBox.name(message.to()));
         default -> throw new MatchException(null, null);
      };
   }

   private static final class Report implements Engine$Listener {
      @Override
      public void finding(Finding finding) {
         if (BlackBox.ON) {
            BlackBox.line(
               finding.at(),
               "{\"k\":\"verdict\",\"t\":"
                  + finding.at()
                  + ",\"kind\":\""
                  + finding.kind()
                  + "\",\"v\":\""
                  + finding.verdict()
                  + "\",\"rule\":"
                  + BlackBox.quote(finding.rule())
                  + ",\"d\":"
                  + BlackBox.quote(finding.detail())
                  + "}"
            );
            if (finding.verdict() == Verdict.EVIDENCE || finding.verdict() == Verdict.UNCLASSIFIED) {
               BlackBox.trigger(finding.kind() + " " + finding.verdict(), finding.at());
            }
         }
      }

      @Override
      public void incident(Incident incident, Phase phase) {
         MacroCheckEvent event = new MacroCheckEvent(
            incident.id(),
            phase,
            incident.confidence(),
            incident.kinds(),
            incident.outcome(),
            incident.reacted(),
            incident.automating(),
            incident.runner(),
            incident.lag(),
            incident.summary(),
            incident.openedAtMillis()
         );
         MacroWatch.PENDING.add(event);
         if (phase != Phase.UPDATED) {
            Logger.info(
               "macro check "
                  + phase.name().toLowerCase(Locale.ROOT)
                  + ", id="
                  + incident.id()
                  + ", confidence="
                  + incident.confidence()
                  + ", outcome="
                  + incident.outcome()
                  + ", reacted="
                  + incident.reacted()
                  + ", automating="
                  + incident.automating()
                  + ", lag="
                  + incident.lag()
                  + ", signals="
                  + incident.summary()
            );
         }

         if (BlackBox.ON) {
            long at = MacroWatch.now();
            BlackBox.line(
               at,
               "{\"k\":\"event\",\"t\":"
                  + at
                  + ",\"id\":"
                  + incident.id()
                  + ",\"phase\":\""
                  + phase
                  + "\",\"conf\":\""
                  + incident.confidence()
                  + "\",\"kinds\":\""
                  + incident.kinds()
                  + "\",\"outcome\":\""
                  + incident.outcome()
                  + "\",\"reacted\":"
                  + incident.reacted()
                  + ",\"auto\":"
                  + incident.automating()
                  + ",\"runner\":"
                  + BlackBox.quote(incident.runner())
                  + ",\"lag\":\""
                  + incident.lag()
                  + "\",\"sum\":"
                  + BlackBox.quote(incident.summary())
                  + "}"
            );
         }
      }
   }
}
