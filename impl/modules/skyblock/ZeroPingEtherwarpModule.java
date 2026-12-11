package com.notmeower.client.impl.modules.skyblock;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.PathfinderWarps;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.HandleKeybindsEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PacketSentEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.movement.EtherwarpModule;
import com.notmeower.client.impl.modules.skyblock.ZeroPingEtherwarpModule.Body;
import com.notmeower.client.impl.modules.skyblock.ZeroPingEtherwarpModule.SoundOwed;
import com.notmeower.client.impl.utils.Blink;
import com.notmeower.client.impl.utils.PacketBlink;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SmoothWarp;
import com.notmeower.client.impl.utils.TeleportAck;
import com.notmeower.client.impl.utils.TickBlink;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.mixin.AccessorMinecraft;
import com.notmeower.client.mixin.InvokerClientPacketListener;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ServerboundClientInformationPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundChatAckPacket;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Rot;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public class ZeroPingEtherwarpModule extends Module {
   public static final String DEBUG = "zeroping";
   static final int MAX_OVERLAP = 5;
   static final long BACKSTOP_MS = 3000L;
   private static final double MATCH = 1.0E-4;
   private static final long DEFER_MS = 400L;
   private static final int MAX_DEFERRED = 2;
   private static final long SETTLE_MS = 1500L;
   private static final Set<Relative> REPLY_RELATIVES = Set.of(Relative.Y_ROT, Relative.X_ROT);
   public static ZeroPingEtherwarpModule I;
   private final BooleanSetting prediction = this.register(
      new BooleanSetting("Prediction", true)
         .describe(
            "Moves you to where the etherwarp will land the moment you click. Off, warps wait for the server as normal and only No Sneak Delay is left working."
         )
   );
   private final BooleanSetting noSneakDelay = this.register(
      new BooleanSetting("No Sneak Delay", false)
         .describe("When you press sneak and click on the same tick, sends the sneak first so the click etherwarps instead of teleporting you forward.")
   );
   private final NumberSetting timeout = this.register(
      new NumberSetting("Timeout", 20.0, 2.0, 20.0, 1.0, "ticks")
         .describe(
            "How long a warp may go unanswered before you are put back where the server has you. Counted in the server's ticks, so it stretches when the server lags."
         )
   );
   private final BooleanSetting freeze = this.register(
      new BooleanSetting("Freeze While Waiting", false)
         .describe("Holds you still on the landing until the server catches up, so far fewer packets are sent after each warp. You can still look around.")
   );
   private final BooleanSetting chain = this.register(
      new BooleanSetting("Chain warps", true)
         .describe("Lets you etherwarp again straight away from where the last one put you, up to five in a row, before the first has caught up.")
   );
   private static final Deque<ZeroPingEtherwarpModule.Warp> warps = new ArrayDeque();
   private static final List<Packet<?>> held = new ArrayList();
   private static ZeroPingEtherwarpModule.Warp armed;
   private static boolean ahead;
   private static boolean answering;
   private static Body body;
   private static ZeroPingEtherwarpModule.Warp lastConfirmed;
   private static final List<ZeroPingEtherwarpModule.Warp> orphans = new ArrayList();
   private static final long ORPHAN_MS = 3000L;
   private static boolean lateOwn;
   private static boolean frozen;
   private static int deferred;
   private static long deferredAt;
   private static final Deque<Boolean> deferredShift = new ArrayDeque();
   private static boolean forceSneak;
   private static int ownClick;
   private static final ConcurrentLinkedDeque<SoundOwed> soundsOwed = new ConcurrentLinkedDeque();
   private static final long SOUND_OWED_MS = 2000L;
   private static volatile float warpPitch = 0.52F;
   private static volatile float warpVolume = 1.0F;
   private static final Identifier DRAGON_HURT = SoundEvents.ENDER_DRAGON_HURT.location();
   private static long settleUntil;
   private static boolean playerUse;
   private static boolean serverShift;
   private static float serverYaw = Float.NaN;
   private static float serverPitch = Float.NaN;
   private static Packet<?> passing;
   private static volatile long pings;
   private static String lastBusy;

   public ZeroPingEtherwarpModule() {
      super("Zero Ping Etherwarp", "Zero ping teleports when using etherwarp", Category.SKYBLOCK_MISC, -1);
      I = this;
   }

   @Override
   protected void onDisable() {
      abandon("turned off", false);
      super.onDisable();
   }

   public static void ownClick(boolean inside) {
      ownClick += inside ? 1 : -1;
   }

   public static void legitClick(Minecraft minecraft) {
      ownClick++;

      try {
         ((AccessorMinecraft)minecraft).ashfall$startUseItem();
      } finally {
         ownClick--;
      }
   }

   public static void playerUse(boolean inside) {
      playerUse = inside;
   }

   public static boolean swallowsUse(Minecraft minecraft) {
      if (ownClick != 0 && mustWait(minecraft)) {
         if (deferred < 2) {
            deferred++;
            deferredShift.addLast(minecraft.options.keyShift.isDown());
         }

         deferredAt = System.currentTimeMillis();
         return true;
      } else {
         return false;
      }
   }

   private static boolean mustWait(Minecraft minecraft) {
      return I != null
            && I.isEnabled()
            && I.prediction.get()
            && !warps.isEmpty()
            && minecraft.player != null
            && EtherwarpHandler.isWand(minecraft.player.getMainHandItem())
         ? !I.chain.get() || warps.size() >= 5 || armed != null
         : false;
   }

   @EventHandler
   private void onKeybinds(HandleKeybindsEvent event) {
      if (deferred != 0) {
         Minecraft minecraft = Minecraft.getInstance();
         if (System.currentTimeMillis() - deferredAt > 400L
            || minecraft.player == null
            || minecraft.screen != null
            || !EtherwarpHandler.isWand(minecraft.player.getMainHandItem())) {
            deferred = 0;
            deferredShift.clear();
         } else if (!mustWait(minecraft)) {
            deferred--;
            Boolean shift = (Boolean)deferredShift.pollFirst();
            forceSneak = shift != null && shift;
            ownClick++;

            try {
               ((AccessorMinecraft)minecraft).ashfall$startUseItem();
            } finally {
               ownClick--;
               forceSneak = false;
            }
         }
      }
   }

   public static boolean holdsTravel(LocalPlayer self) {
      if (frozen && ahead) {
         self.setDeltaMovement(Vec3.ZERO);
         return true;
      } else {
         return false;
      }
   }

   public static int inFlight() {
      return warps.size();
   }

   public static boolean quietLanding() {
      return answering || lateOwn;
   }

   public static boolean answering() {
      return answering;
   }

   public static void beforeTeleport(ClientboundPlayerPositionPacket packet) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self == null || !warps.isEmpty() || !lateOwn(packet)) {
         if (self != null && !warps.isEmpty()) {
            if (!ahead) {
               abandon("answered before the local teleport", false);
            } else {
               Vec3 at = packet.change().position();
               boolean shape = REPLY_RELATIVES.containsAll(packet.relatives()) && packet.change().deltaMovement().lengthSqr() == 0.0;
               ZeroPingEtherwarpModule.Warp head = (ZeroPingEtherwarpModule.Warp)warps.peekFirst();
               boolean confirms = shape && head.landsAt(at);
               boolean resend = shape && !confirms && lastConfirmed != null && lastConfirmed.landsAt(at);
               if (confirms || resend || shape && blockCentred(at)) {
                  if (!lateOwn(packet)) {
                     if (!confirms && !resend) {
                        Logger.info(
                           "zero ping etherwarp: landing differed, from="
                              + fmt(head.from())
                              + " predicted="
                              + fmt(head.to())
                              + " server="
                              + fmt(at)
                              + " rel="
                              + packet.relatives()
                              + " delta="
                              + fmt(packet.change().deltaMovement())
                        );
                        abandon("landing differed", false);
                     } else {
                        hold(self, !packet.relatives().contains(Relative.Y_ROT) || !packet.relatives().contains(Relative.X_ROT));
                        if (confirms) {
                           warps.removeFirst();
                           lastConfirmed = head;
                           Debug.chat(
                              "zeroping",
                              "confirmed "
                                 + fmt(head.to())
                                 + " after "
                                 + (System.currentTimeMillis() - head.sentAt())
                                 + "ms, "
                                 + warps.size()
                                 + " still out, "
                                 + held.size()
                                 + " held"
                           );
                        } else {
                           Debug.chat("zeroping", "server re-sent the last landing; answered, nothing confirmed");
                        }
                     }
                  }
               } else {
                  Logger.info(
                     "zero ping etherwarp: correction while a warp was out, answered in place, id="
                        + packet.id()
                        + " at="
                        + fmt(at)
                        + " rel="
                        + packet.relatives()
                        + " delta="
                        + fmt(packet.change().deltaMovement())
                  );
                  hold(self, !packet.relatives().contains(Relative.Y_ROT) || !packet.relatives().contains(Relative.X_ROT));
               }
            }
         }
      }
   }

   private static void hold(LocalPlayer self, boolean camera) {
      AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
      body = new Body(
         self.position(),
         new Vec3(self.xo, self.yo, self.zo),
         self.getDeltaMovement(),
         self.onGround(),
         sent.ashfall$lastSentX(),
         sent.ashfall$lastSentY(),
         sent.ashfall$lastSentZ(),
         sent.ashfall$lastSentYRot(),
         sent.ashfall$lastSentXRot(),
         camera,
         self.getYRot(),
         self.getXRot()
      );
      answering = true;
   }

   private static boolean blockCentred(Vec3 at) {
      return Math.abs(at.x - Math.floor(at.x) - 0.5) < 1.0E-4 && Math.abs(at.z - Math.floor(at.z) - 0.5) < 1.0E-4;
   }

   private static boolean lateOwn(ClientboundPlayerPositionPacket packet) {
      long now = System.currentTimeMillis();
      orphans.removeIf(warpx -> now - warpx.sentAt() > 3000L);
      Iterator<ZeroPingEtherwarpModule.Warp> each = orphans.iterator();

      while (each.hasNext()) {
         ZeroPingEtherwarpModule.Warp warp = (ZeroPingEtherwarpModule.Warp)each.next();
         if (warp.landsAt(packet.change().position())) {
            each.remove();
            lateOwn = true;
            Logger.info("zero ping etherwarp: late answer to a warp given up on, applied quietly, id=" + packet.id() + " at=" + fmt(warp.to()));
            return true;
         }
      }

      return false;
   }

   public static void afterTeleport() {
      lateOwn = false;
      if (answering) {
         answering = false;
         LocalPlayer self = Minecraft.getInstance().player;
         AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
         if (self != null && body != null) {
            self.setPos(body.pos());
            self.xo = body.old().x;
            self.yo = body.old().y;
            self.zo = body.old().z;
            self.setDeltaMovement(body.velocity());
            self.setOnGround(body.onGround());
            sent.ashfall$setLastSentX(body.sentX());
            sent.ashfall$setLastSentY(body.sentY());
            sent.ashfall$setLastSentZ(body.sentZ());
            sent.ashfall$setLastSentXRot(body.sentPitch());
         }

         float[] wire = new float[]{Float.isNaN(serverYaw) ? (body == null ? 0.0F : body.sentYaw()) : serverYaw};
         if (warps.isEmpty()) {
            List<Packet<?>> window = new ArrayList(held);
            held.clear();
            ahead = false;
            List<Packet<?>> out = frozen ? withoutTicks(window) : withoutIdleTicks(window);
            boolean wasFrozen = frozen;
            frozen = false;
            if (wasFrozen && self != null) {
               self.setDeltaMovement(Vec3.ZERO);
               sent.ashfall$setPositionReminder(20);
            }

            for (Packet<?> packet : out) {
               send(continuousYaw(packet, wire));
            }

            Debug.chat("zeroping", "caught up, replayed " + out.size() + " of " + window.size() + " held");
         }

         if (self != null && body != null) {
            sent.ashfall$setLastSentYRot(wire[0]);
            float yaw = body.camera() ? body.yaw() : self.getYRot();
            self.setYRot(RotationUtils.continuous(self, yaw));
            self.yRotO = self.getYRot();
            if (body.camera()) {
               self.setXRot(body.pitch());
               self.xRotO = self.getXRot();
            }
         }

         body = null;
      }
   }

   private static List<Packet<?>> withoutIdleTicks(List<Packet<?>> window) {
      List<Packet<?>> out = new ArrayList(window.size());
      boolean somethingThisTick = false;

      for (Packet<?> packet : window) {
         if (packet instanceof ServerboundClientTickEndPacket) {
            if (somethingThisTick) {
               out.add(packet);
            }

            somethingThisTick = false;
         } else {
            out.add(packet);
            somethingThisTick = true;
         }
      }

      return out;
   }

   private static List<Packet<?>> withoutTicks(List<Packet<?>> window) {
      List<Packet<?>> out = new ArrayList(window.size());

      for (Packet<?> packet : window) {
         if (!(packet instanceof ServerboundMovePlayerPacket) && !(packet instanceof ServerboundClientTickEndPacket)) {
            out.add(packet);
         }
      }

      return out;
   }

   private static Packet<?> continuousYaw(Packet<?> packet, float[] wire) {
      if (packet instanceof ServerboundMovePlayerPacket move && move.hasRotation()) {
         float yaw = move.getYRot(0.0F);
         float near = RotationUtils.unwrap(yaw, wire[0]);
         wire[0] = near;
         if (near == yaw) {
            return packet;
         } else {
            return (Packet<?>)(move.hasPosition()
               ? new PosRot(move.getX(0.0), move.getY(0.0), move.getZ(0.0), near, move.getXRot(0.0F), move.isOnGround(), move.horizontalCollision())
               : new Rot(near, move.getXRot(0.0F), move.isOnGround(), move.horizontalCollision()));
         }
      } else {
         return packet;
      }
   }

   @EventHandler
   private void onSend(PacketSendEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      Packet<?> packet = event.getPacket();
      if (packet != passing && !answering && minecraft.isSameThread() && minecraft.player != null) {
         if (!(packet instanceof ServerboundUseItemPacket use && playerUse && ownClick > 0 && this.onWandUse(event, use, minecraft.player))) {
            if (armed != null && packet instanceof ServerboundClientTickEndPacket) {
               if (ahead) {
                  discardWindow();
               } else {
                  frozen = this.freeze.get();
               }

               teleportLocally(minecraft.player, armed);
               armed = null;
               ahead = true;
            } else if (ahead && !passes(packet)) {
               event.cancel();
               held.add(packet);
            }
         }
      }
   }

   @EventHandler
   private void onSent(PacketSentEvent event) {
      Packet<?> packet = event.getPacket();
      if (packet instanceof ServerboundPlayerInputPacket input) {
         serverShift = input.input().shift();
      } else if (packet instanceof ServerboundMovePlayerPacket move && move.hasRotation()) {
         serverYaw = move.getYRot(0.0F);
         serverPitch = move.getXRot(0.0F);
      }
   }

   @EventHandler
   private void onReceive(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundPingPacket ping && ping.getId() != 0) {
         pings++;
      } else if (event.getPacket() instanceof ClientboundSoundPacket played) {
         serverSound(event, played);
      }
   }

   private static void serverSound(PacketReceivedEvent event, ClientboundSoundPacket played) {
      Identifier id = ((SoundEvent)played.getSound().value()).location();
      boolean warp = id.equals(DRAGON_HURT) && played.getPitch() < 0.75F;
      LocalPlayer self = Minecraft.getInstance().player;
      if (warp && self != null && !(self.distanceToSqr(played.getX(), played.getY(), played.getZ()) > 1024.0)) {
         long now = System.currentTimeMillis();
         soundsOwed.removeIf(owed -> owed.until() < now);
         if (soundsOwed.pollFirst() != null) {
            event.cancel();
            Debug.log("zeroping", "server's etherwarp sound dropped, played on the landing already");
         } else {
            warpPitch = played.getPitch();
            warpVolume = played.getVolume();
         }
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      ZeroPingEtherwarpModule.Warp head = (ZeroPingEtherwarpModule.Warp)warps.peekFirst();
      if (ahead && head != null) {
         long waited = pings - head.pingsAtSend();
         long ms = System.currentTimeMillis() - head.sentAt();
         if (waited >= (long)this.timeout.get() || ms >= 3000L) {
            Logger.info("zero ping etherwarp: no answer in " + waited + " server ticks (" + ms + "ms), back to " + fmt(head.from()));
            abandon("no answer", true);
         }
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      warps.clear();
      held.clear();
      armed = null;
      ahead = false;
      answering = false;
      body = null;
      lastConfirmed = null;
      orphans.clear();
      soundsOwed.clear();
      deferredShift.clear();
      frozen = false;
      lateOwn = false;
      deferred = 0;
      serverShift = false;
      serverPitch = Float.NaN;
      serverYaw = Float.NaN;
   }

   private boolean onWandUse(PacketSendEvent event, ServerboundUseItemPacket use, LocalPlayer self) {
      ItemStack wand = self.getItemInHand(use.getHand());
      if (!EtherwarpHandler.isWand(wand)) {
         return false;
      } else if (self.isPassenger()) {
         return false;
      } else {
         boolean chained = !warps.isEmpty();
         serverShift = self.getLastSentInput().shift();
         boolean sneakOwed = !serverShift && (forceSneak || this.noSneakDelay.get() && Minecraft.getInstance().options.keyShift.isDown());
         boolean ether = serverShift || sneakOwed;
         if (chained) {
            if (!this.prediction.get() || !this.chain.get() || warps.size() >= 5 || armed != null || !ether) {
               return false;
            }
         } else if (sneakOwed) {
            sendSneak(self);
         }

         String busy = chained ? null : busyWith();
         if (busy != null && !busy.equals(lastBusy)) {
            Logger.info("zero ping etherwarp: standing aside, busy=" + busy);
         }

         lastBusy = busy;
         if (this.prediction.get() && ether && (chained || System.currentTimeMillis() >= settleUntil && busy == null)) {
            AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
            Vec3 from = chained
               ? ((ZeroPingEtherwarpModule.Warp)warps.peekLast()).to()
               : new Vec3(sent.ashfall$lastSentX(), sent.ashfall$lastSentY(), sent.ashfall$lastSentZ());
            BlockPos feet = Etherwarps.landingFrom(from, use.getYRot(), use.getXRot());
            if (feet == null) {
               return false;
            } else {
               Vec3 to = new Vec3(feet.getX() + 0.5, feet.getY() + 0.05, feet.getZ() + 0.5);
               ZeroPingEtherwarpModule.Warp warp = new ZeroPingEtherwarpModule.Warp(from, to, System.currentTimeMillis(), pings);
               if (chained) {
                  event.cancel();
                  discardWindow();
                  if (sneakOwed && !serverShift) {
                     sendSneak(self);
                  }

                  if (use.getYRot() != serverYaw || use.getXRot() != serverPitch) {
                     send(new Rot(use.getYRot(), use.getXRot(), self.onGround(), self.horizontalCollision));
                  }

                  send(use);
               }

               warps.addLast(warp);
               armed = warp;
               Debug.chat("zeroping", (chained ? "chained " : "") + "warp " + warps.size() + " to " + fmt(warp.to()));
               return true;
            }
         } else {
            return false;
         }
      }
   }

   private static void sendSneak(LocalPlayer self) {
      Input last = self.getLastSentInput();
      Input sneaking = new Input(last.forward(), last.backward(), last.left(), last.right(), last.jump(), true, last.sprint());
      send(new ServerboundPlayerInputPacket(sneaking));
      ((AccessorLocalPlayer)self).ashfall$setLastSentInput(sneaking);
      serverShift = true;
      Debug.chat("zeroping", "sneak sent ahead of the use");
   }

   private static void teleportLocally(LocalPlayer self, ZeroPingEtherwarpModule.Warp warp) {
      Vec3 from = self.position();
      InvokerClientPacketListener.ashfall$setValuesFromPositionPacket(new PositionMoveRotation(warp.to(), Vec3.ZERO, 0.0F, 0.0F), REPLY_RELATIVES, self, false);
      SmoothWarp.landed(self, from.x, from.y, from.z, EtherwarpModule.smoothThis(self));
      CustomSoundsModule.landed(self);
      if (!CustomSoundsModule.replacesLanding(false) && self.level() != null) {
         self.level().playLocalSound(warp.to().x, warp.to().y, warp.to().z, SoundEvents.ENDER_DRAGON_HURT, SoundSource.PLAYERS, warpVolume, warpPitch, false);
         soundsOwed.addLast(new SoundOwed(System.currentTimeMillis() + 2000L));
      }
   }

   private static void abandon(String why, boolean back) {
      if (!warps.isEmpty() || !held.isEmpty() || armed != null) {
         LocalPlayer self = Minecraft.getInstance().player;
         ZeroPingEtherwarpModule.Warp head = (ZeroPingEtherwarpModule.Warp)warps.peekFirst();
         discardWindow();
         if (back && self != null && head != null && ahead) {
            InvokerClientPacketListener.ashfall$setValuesFromPositionPacket(
               new PositionMoveRotation(head.from(), Vec3.ZERO, 0.0F, 0.0F), REPLY_RELATIVES, self, false
            );
            AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
            sent.ashfall$setLastSentX(head.from().x);
            sent.ashfall$setLastSentY(head.from().y);
            sent.ashfall$setLastSentZ(head.from().z);
         }

         orphans.addAll(warps);
         warps.clear();
         armed = null;
         ahead = false;
         frozen = false;
         deferred = 0;
         settleUntil = System.currentTimeMillis() + 1500L;
         Debug.chat("zeroping", "gave up: " + why);
      }
   }

   private static void discardWindow() {
      List<Packet<?>> window = new ArrayList(held);
      held.clear();
      int dropped = 0;

      for (Packet<?> packet : window) {
         if (aimed(packet)) {
            dropped++;
         } else {
            send(packet);
         }
      }

      if (dropped > 0) {
         Debug.chat("zeroping", "dropped " + dropped + " packet(s) aimed from the predicted spot");
      }
   }

   private static boolean passes(Packet<?> packet) {
      return packet instanceof ServerboundPongPacket
         || packet instanceof ServerboundKeepAlivePacket
         || packet instanceof ServerboundAcceptTeleportationPacket
         || packet instanceof ServerboundCustomPayloadPacket
         || packet instanceof ServerboundClientInformationPacket
         || packet instanceof ServerboundChatAckPacket;
   }

   private static boolean aimed(Packet<?> packet) {
      return packet instanceof ServerboundMovePlayerPacket
         || packet instanceof ServerboundClientTickEndPacket
         || packet instanceof ServerboundAttackPacket
         || packet instanceof ServerboundInteractPacket
         || packet instanceof ServerboundUseItemOnPacket
         || packet instanceof ServerboundUseItemPacket
         || packet instanceof ServerboundPlayerActionPacket
         || packet instanceof ServerboundSwingPacket
         || packet instanceof ServerboundMoveVehiclePacket;
   }

   private static String busyWith() {
      if (Blink.active()) {
         return "Blink";
      } else if (PacketBlink.holding()) {
         return "a blink";
      } else if (TickBlink.enabled() && !TickBlink.funding()) {
         return TickBlink.borrowed() ? TickBlink.borrower() : "Blink";
      } else if (TeleportAck.armed()) {
         return "Auto Routes' early teleport confirm";
      } else if (EtherwarpHandler.isBusy()) {
         return "Auto Routes or Etherwarp's left click warp";
      } else {
         return PathfinderWarps.busy() ? "the Pathfinder" : null;
      }
   }

   private static void send(Packet<?> packet) {
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      if (connection != null) {
         Packet<?> outer = passing;
         passing = packet;

         try {
            connection.send(packet);
         } finally {
            passing = outer;
         }
      }
   }

   private static String fmt(Vec3 v) {
      return String.format(Locale.ROOT, "%.3f,%.3f,%.3f", v.x, v.y, v.z);
   }

   private record Warp(Vec3 from, Vec3 to, long sentAt, long pingsAtSend) {
      boolean landsAt(Vec3 at) {
         return at.distanceToSqr(this.to) < 1.0E-8;
      }
   }
}
