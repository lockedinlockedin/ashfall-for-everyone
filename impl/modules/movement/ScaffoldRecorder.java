package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.PacketLog;
import com.notmeower.client.impl.utils.ViaBridge;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ClickEvent.OpenFile;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;
import net.minecraft.network.protocol.game.ClientboundBlockChangedAckPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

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
final class ScaffoldRecorder {
   private static final int KEEP = 30;
   private static final double NEAR = 8.0;
   private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss", Locale.ROOT);
   private final Queue<String> pending = new ConcurrentLinkedQueue();
   private final Map<BlockPos, Integer> placedCells = new ConcurrentHashMap();
   private final Set<BlockPos> confirmedCells = ConcurrentHashMap.newKeySet();
   private volatile boolean active;
   private BufferedWriter out;
   private Path file;
   private long startNanos;
   private volatile int tick;
   private volatile double lastX;
   private volatile double lastY;
   private volatile double lastZ;
   private int selfId = -1;
   private int placed;
   private int refused;
   private int reverted;
   private int cleared;
   private int corrections;
   private int motions;
   private int falls;
   private int errors;
   private float maxTurn;
   private float lastSentYaw = Float.NaN;

   boolean active() {
      return this.active;
   }

   void start(ScaffoldModule module) {
      if (!this.active) {
         Minecraft minecraft = Minecraft.getInstance();

         try {
            Path dir = minecraft.gameDirectory.toPath().resolve("ashfall").resolve("scaffold");
            Files.createDirectories(dir);
            prune(dir);
            this.file = dir.resolve("scaffold-" + LocalDateTime.now().format(STAMP) + ".txt");
            this.out = Files.newBufferedWriter(this.file, StandardCharsets.UTF_8);
         } catch (IOException var4) {
            Logger.warn("scaffold log could not open error=" + var4.getMessage());
            return;
         }

         this.startNanos = System.nanoTime();
         this.tick = 0;
         this.placed = this.refused = this.reverted = this.cleared = this.corrections = this.motions = this.falls = this.errors = 0;
         this.maxTurn = 0.0F;
         this.lastSentYaw = Float.NaN;
         this.placedCells.clear();
         this.confirmedCells.clear();
         this.pending.clear();
         this.active = true;
         this.header(minecraft, module);
      }
   }

   void stop(String why) {
      if (this.active) {
         this.active = false;
         this.drain();
         long ms = (System.nanoTime() - this.startNanos) / 1000000L;
         this.write("");
         this.write("== summary (" + why + ")");
         this.write(
            String.format(
               Locale.ROOT,
               "   %.1f s, %d ticks, placed=%d refused=%d taken-back-by-server=%d cleared-later=%d server-corrections=%d knockbacks=%d falls=%d errors=%d largest-turn-in-one-tick=%.1f",
               ms / 1000.0,
               this.tick,
               this.placed,
               this.refused,
               this.reverted,
               this.cleared,
               this.corrections,
               this.motions,
               this.falls,
               this.errors,
               this.maxTurn
            )
         );

         try {
            this.out.close();
         } catch (IOException var5) {
         }

         this.out = null;
         Path saved = this.file;
         Chat.send(
            Component.literal("Scaffold log saved: " + saved.getFileName() + " (click to open)").withStyle(style -> style.withClickEvent(new OpenFile(saved)))
         );
         Logger.info("scaffold log saved path=" + saved);
      }
   }

   void tickLine(LocalPlayer self, String line) {
      if (this.active) {
         this.tick++;
         this.lastX = self.getX();
         this.lastY = self.getY();
         this.lastZ = self.getZ();
         this.selfId = self.getId();
         float sent = ((AccessorLocalPlayer)self).ashfall$lastSentYRot();
         if (!Float.isNaN(this.lastSentYaw)) {
            this.maxTurn = Math.max(this.maxTurn, Math.abs(sent - this.lastSentYaw));
         }

         this.lastSentYaw = sent;
         if (this.tick % 20 == 1) {
            this.event(context(Minecraft.getInstance(), self));
         }

         this.drain();
         this.write(this.prefix() + line);
         if (this.tick % 20 == 0) {
            this.flush();
         }
      }
   }

   void placed(BlockPos cell, String detail) {
      this.placed++;
      this.placedCells.put(cell.immutable(), this.tick);
      this.event("PLACED " + cell.toShortString() + " " + detail);
   }

   void refused(BlockPos cell, String why) {
      this.refused++;
      this.event("REFUSED " + cell.toShortString() + " " + why);
   }

   void fell(String detail) {
      this.falls++;
      this.event("FELL " + detail);
   }

   void error(String detail) {
      this.errors++;
      this.event("ERROR " + detail);
   }

   void event(String text) {
      if (this.active) {
         this.pending.add(this.prefix() + "  > " + text);
      }
   }

   void sent(Packet<?> packet) {
      if (this.active) {
         String described = PacketLog.describe(packet, true);
         if (!described.startsWith("client_tick_end")
            && !described.startsWith("keep_alive")
            && !described.startsWith("pong")
            && !described.startsWith("chunk_batch_received")) {
            this.event("send " + described);
         }
      }
   }

   void received(Packet<?> packet) {
      if (this.active) {
         if (packet instanceof BundlePacket<?> bundle) {
            for (Packet<?> sub : bundle.subPackets()) {
               this.received(sub);
            }
         } else {
            if (packet instanceof ClientboundBlockUpdatePacket update) {
               this.block(update.getPos(), update.getBlockState());
            } else if (packet instanceof ClientboundSectionBlocksUpdatePacket section) {
               section.runUpdates(this::block);
            } else if (packet instanceof ClientboundPlayerPositionPacket position) {
               this.corrections++;
               double dx = position.change().position().x - this.lastX;
               double dy = position.change().position().y - this.lastY;
               double dz = position.change().position().z - this.lastZ;
               this.event(
                  String.format(
                     Locale.ROOT,
                     "SERVER MOVED YOU (%.3f from where the client was) %s",
                     Math.sqrt(dx * dx + dy * dy + dz * dz),
                     PacketLog.describe(packet, false)
                  )
               );
            } else if (packet instanceof ClientboundSetEntityMotionPacket motion && motion.id() == this.selfId) {
               this.motions++;
               this.event("server velocity (knockback?) " + PacketLog.describe(packet, false));
            } else if (packet instanceof ClientboundBlockChangedAckPacket ack) {
               this.event("server acknowledged up to seq=" + ack.sequence());
            } else if (packet instanceof ClientboundDisconnectPacket disconnect) {
               this.event("DISCONNECTED: " + disconnect.reason().getString());
            } else if (packet instanceof ClientboundSystemChatPacket chat) {
               this.event((chat.overlay() ? "server action bar: " : "server chat: ") + chat.content().getString());
            } else if (packet instanceof ClientboundSetHealthPacket || packet instanceof ClientboundRespawnPacket) {
               this.event("server " + PacketLog.describe(packet, false));
            }
         }
      }
   }

   private void block(BlockPos pos, BlockState state) {
      double dx = pos.getX() + 0.5 - this.lastX;
      double dy = pos.getY() + 0.5 - this.lastY;
      double dz = pos.getZ() + 0.5 - this.lastZ;
      Integer when = (Integer)this.placedCells.get(pos);
      if (when != null || !(dx * dx + dy * dy + dz * dz > 64.0)) {
         if (when != null && state.canBeReplaced() && this.confirmedCells.contains(pos)) {
            this.cleared++;
            this.event(
               "server cleared a block we placed at "
                  + pos.toShortString()
                  + " (placed tick "
                  + when
                  + ", confirmed, now "
                  + state.getBlock().getName().getString()
                  + ")"
            );
         } else if (when != null && state.canBeReplaced()) {
            this.reverted++;
            this.event(
               "SERVER TOOK BACK a block we placed at "
                  + pos.toShortString()
                  + " (placed tick "
                  + when
                  + ", now "
                  + state.getBlock().getName().getString()
                  + ")"
            );
         } else {
            if (when != null) {
               this.confirmedCells.add(pos.immutable());
            }

            this.event("server block " + pos.toShortString() + " = " + state.getBlock().getName().getString() + (when != null ? " (ours, confirmed)" : ""));
         }
      }
   }

   private void header(Minecraft minecraft, ScaffoldModule module) {
      this.write("== AshFall Scaffold debug log, " + LocalDateTime.now().withNano(0));
      this.write(
         "   Minecraft 26.1.2, " + System.getProperty("os.name") + " " + System.getProperty("os.version") + ", java " + System.getProperty("java.version")
      );
      ServerData server = minecraft.getCurrentServer();
      this.write("   server " + (server == null ? "singleplayer/none" : server.ip) + ", version bridge " + (ViaBridge.running() ? "running" : "off"));
      this.write("   settings " + module.settingsLine());
      this.write(
         "   lines: t=tick ms=since start | pos, dpos=last tick's move, mot=velocity at tick start, gnd/air, spr=sprint flag, spd=speed attribute (they should agree: 0.13 is a sprint, 0.1 a walk, more with Speed), keys (W A S D J=jump Sp=sprint Sh=sneak), cam=camera yaw/pitch, aim=module's aim, sent=what the server was last told, layer/build, need=where the path first lands on nothing (+ticks), fall=when the whole body would fall, cell<-support:face, gates (hop=1: Telly jumped for you), then the module's status"
      );
      this.write("   '  >' lines are events: packets sent, the server's replies, placements, refusals, falls");
      LocalPlayer self = minecraft.player;
      if (self != null) {
         this.write("   " + context(minecraft, self));
      }

      this.write("");
      this.flush();
   }

   private static String context(Minecraft minecraft, LocalPlayer self) {
      StringBuilder line = new StringBuilder("context fps=").append(minecraft.getFps());
      ClientPacketListener connection = minecraft.getConnection();
      if (connection != null) {
         PlayerInfo info = connection.getPlayerInfo(self.getUUID());
         if (info != null) {
            line.append(" ping=").append(info.getLatency()).append("ms");
         }
      }

      line.append(
         String.format(
            Locale.ROOT,
            " reach=%.2f speed=%.4f health=%.1f food=%d gamemode=%s",
            self.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE),
            self.getAttributeValue(Attributes.MOVEMENT_SPEED),
            self.getHealth(),
            self.getFoodData().getFoodLevel(),
            minecraft.gameMode == null ? "?" : minecraft.gameMode.getPlayerMode().getName()
         )
      );
      line.append(" effects=");
      if (self.getActiveEffects().isEmpty()) {
         line.append("none");
      }

      for (MobEffectInstance effect : self.getActiveEffects()) {
         line.append(effect.getEffect().getRegisteredName()).append('x').append(effect.getAmplifier() + 1).append(' ');
      }

      line.append(" hotbar=");

      for (int i = 0; i < 9; i++) {
         ItemStack stack = self.getInventory().getItem(i);
         if (!stack.isEmpty()) {
            line.append(i)
               .append(':')
               .append(stack.getItem().getDescriptionId().replace("block.minecraft.", "").replace("item.minecraft.", ""))
               .append('x')
               .append(stack.getCount())
               .append(' ');
         }
      }

      line.append(" held=").append(self.getInventory().getSelectedSlot());
      return line.toString();
   }

   private String prefix() {
      return String.format(Locale.ROOT, "t=%d ms=%d ", this.tick, (System.nanoTime() - this.startNanos) / 1000000L);
   }

   private void drain() {
      String line;
      while ((line = (String)this.pending.poll()) != null) {
         this.write(line);
      }
   }

   private void write(String line) {
      if (this.out != null) {
         try {
            this.out.write(line);
            this.out.newLine();
         } catch (IOException var3) {
            Logger.warn("scaffold log write failed error=" + var3.getMessage());
            this.active = false;
         }
      }
   }

   private void flush() {
      try {
         if (this.out != null) {
            this.out.flush();
         }
      } catch (IOException var2) {
      }
   }

   private static void prune(Path dir) {
      try {
         Stream<Path> files = Files.list(dir);

         try {
            List<Path> logs = files.filter(p -> p.getFileName().toString().startsWith("scaffold-"))
               .sorted(Comparator.comparing(Path::getFileName).reversed())
               .toList();

            for (int i = 29; i < logs.size(); i++) {
               Files.deleteIfExists((Path)logs.get(i));
            }
         } catch (Throwable var5) {
            if (files != null) {
               try {
                  files.close();
               } catch (Throwable var4) {
                  var5.addSuppressed(var4);
               }
            }

            throw var5;
         }

         if (files != null) {
            files.close();
         }
      } catch (IOException var6) {
      }
   }
}
