package com.notmeower.client.impl.modules.macros;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.macros.NukerModule.Spec;
import com.notmeower.client.impl.modules.mining.PinglessHardstoneModule;
import com.notmeower.client.impl.utils.Digs;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class NukerModule extends Module {
   public static final String DEBUG = "nuker";
   private static final String DEFAULT_BLOCKS = "minecraft:wheat[age=7]";
   private final NumberSetting range = this.register(
      new NumberSetting("Range", 4.5, 1.0, 6.0, 0.1).describe("How far away a block can be and still be broken.")
   );
   private final NumberSetting retryDelay = this.register(
      new NumberSetting("Retry delay", 250.0, 50.0, 1000.0, 50.0, "ms").describe("How long to wait before trying a block that did not break again.")
   );
   private final BooleanSetting keepFloor = this.register(
      new BooleanSetting("Keep floor", true).describe("Never breaks anything level with your feet or below, so it cannot dig you down.")
   );
   private final BooleanSetting filtered = this.register(
      new BooleanSetting("Only listed blocks", true).describe("Only breaks the blocks named below. Off, it breaks everything in range.")
   );
   private final StringSetting blocks = this.register(new StringSetting("Blocks", "minecraft:wheat[age=7]").describe("Which blocks to break, comma separated."));
   private final BooleanSetting swing = this.register(
      new BooleanSetting("Swing", false).describe("Plays the arm swing with each break. Blocks still break without it.")
   );
   private final BooleanSetting showSwing = this.register(new BooleanSetting("Show swing", false).describe("Shows that swing on your own screen too."));
   private final BooleanSetting outline = this.register(
      new BooleanSetting("Mining outline", true).describe("Draws a box on the block being broken that slides to the next one.")
   );
   private final RgbSetting outlineColour = this.register(new RgbSetting("Outline colour", -11141121));
   private final NumberSetting outlineWidth = this.register(
      new NumberSetting("Outline width", 2.0, 0.5, 6.0, 0.5).describe("How thick the outline's lines are.")
   );
   private final Map<BlockPos, Long> struck = new LinkedHashMap();
   private BlockPos lastStruck;
   private long lastStruckAt;
   private int sent;
   private int confirmed;
   private int expired;
   private int packets;
   private long windowStarted;
   private List<Spec> specs = List.of();
   private String parsedFrom;
   private static final long OUTLINE_LINGER_MS = 300L;
   private double boxX;
   private double boxY;
   private double boxZ;
   private float boxAlpha;
   private long lastFrame;

   public NukerModule() {
      super("Nuker", "Block nuker that breaks the block ids you want", Category.SKYBLOCK_MISC, -1);
      this.blocks.visibleWhen(this.filtered::get);
      this.showSwing.visibleWhen(this.swing::get);
      this.outlineColour.visibleWhen(this.outline::get).revealedBy(this.outline);
      this.outlineWidth.visibleWhen(this.outline::get).revealedBy(this.outline);
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      ClientLevel level = minecraft.level;
      if (self != null && level != null && minecraft.gameMode != null) {
         if (Screens.worldOverlaysVisible()) {
            long now = System.currentTimeMillis();
            Iterator<Map$Entry<BlockPos, Long>> entries = this.struck.entrySet().iterator();

            while (entries.hasNext()) {
               Map$Entry<BlockPos, Long> entry = (Map$Entry<BlockPos, Long>)entries.next();
               if (!this.matches(level, entry.getKey(), level.getBlockState(entry.getKey()))) {
                  this.confirmed++;
                  entries.remove();
               } else if (now - entry.getValue() > this.retryDelay.get()) {
                  this.expired++;
                  entries.remove();
               }
            }

            this.report(now);
            AccessorLocalPlayer position = (AccessorLocalPlayer)self;
            Vec3 eye = new Vec3(position.ashfall$lastSentX(), position.ashfall$lastSentY() + self.getEyeHeight(), position.ashfall$lastSentZ());
            Vec3 feet = new Vec3(position.ashfall$lastSentX(), position.ashfall$lastSentY(), position.ashfall$lastSentZ());
            BlockPos target = this.nearest(level, eye, feet);
            if (target == null) {
               Debug.state("nuker", "state", "nothing in range");
            } else {
               BlockHitResult hit = HitVectors.hitVector(target, eye);
               if (hit == null) {
                  Debug.state("nuker", "state", "nearest match at " + target.toShortString() + " has no line to it");
               } else {
                  this.strike(minecraft, self, level, target, hit);
               }
            }
         }
      }
   }

   private BlockPos nearest(ClientLevel level, Vec3 eye, Vec3 feet) {
      double reach = this.range.get();
      double best = reach * reach;
      BlockPos found = null;
      MutableBlockPos cursor = new MutableBlockPos();
      int minX = Mth.floor(eye.x - reach);
      int maxX = Mth.floor(eye.x + reach);
      int minY = Mth.floor(eye.y - reach);
      int maxY = Mth.floor(eye.y + reach);
      int minZ = Mth.floor(eye.z - reach);
      int maxZ = Mth.floor(eye.z + reach);

      for (int x = minX; x <= maxX; x++) {
         for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
               cursor.set(x, y, z);
               double dx = x + 0.5 - eye.x;
               double dy = y + 0.5 - eye.y;
               double dz = z + 0.5 - eye.z;
               double distance = dx * dx + dy * dy + dz * dz;
               if (!(distance >= best)
                  && !this.struck.containsKey(cursor)
                  && this.matches(level, cursor, level.getBlockState(cursor))
                  && (!this.keepFloor.get() || !underFoot(feet, y))) {
                  best = distance;
                  found = cursor.immutable();
               }
            }
         }
      }

      return found;
   }

   private static boolean underFoot(Vec3 feet, int y) {
      return y + 1.0 <= feet.y + 1.0E-4;
   }

   private boolean matches(ClientLevel level, BlockPos pos, BlockState state) {
      if (!state.isAir() && !(state.getBlock() instanceof LiquidBlock) && !(state.getDestroySpeed(level, pos) < 0.0F)) {
         if (!this.filtered.get()) {
            return true;
         } else {
            for (Spec spec : this.specs()) {
               if (spec.matches(state)) {
                  return true;
               }
            }

            return false;
         }
      } else {
         return false;
      }
   }

   private void strike(Minecraft minecraft, LocalPlayer self, ClientLevel level, BlockPos target, BlockHitResult hit) {
      ((MultiPlayerGameModeAccessor)minecraft.gameMode)
         .ashfall$startPrediction(level, sequence -> new ServerboundPlayerActionPacket(Action.START_DESTROY_BLOCK, target, hit.getDirection(), sequence));
      this.packets++;
      if (this.swing.get()) {
         if (this.showSwing.get()) {
            self.swing(InteractionHand.MAIN_HAND);
         } else if (self.connection != null) {
            self.connection.send(new ServerboundSwingPacket(InteractionHand.MAIN_HAND));
         }

         this.packets++;
      }

      this.struck.put(target, System.currentTimeMillis());
      this.lastStruck = target;
      this.lastStruckAt = System.currentTimeMillis();
      this.sent++;
      Debug.log("nuker", "broke " + BuiltInRegistries.BLOCK.getKey(level.getBlockState(target).getBlock()) + " at " + target.toShortString());
      Digs.sent(target);
      PinglessHardstoneModule.digSent(target);
   }

   private void report(long now) {
      if (now - this.windowStarted >= 1000L) {
         this.windowStarted = now;
         Debug.chat("nuker", this.sent + "/s sent, " + this.confirmed + "/s confirmed, " + this.expired + "/s expired, " + this.packets + " pkt/s");
         this.sent = 0;
         this.confirmed = 0;
         this.expired = 0;
         this.packets = 0;
      }
   }

   private List<Spec> specs() {
      String text = this.blocks.get();
      if (!text.equals(this.parsedFrom)) {
         this.parsedFrom = text;
         this.specs = this.parse(text);
      }

      return this.specs;
   }

   private List<Spec> parse(String text) {
      List<Spec> out = new ArrayList();
      List<String> unknown = new ArrayList();

      for (String entry : entries(text)) {
         String trimmed = entry.trim().toLowerCase(Locale.ROOT);
         if (!trimmed.isEmpty()) {
            String idPart = trimmed;
            Map<String, String> states = new LinkedHashMap();
            int bracket = trimmed.indexOf(91);
            if (bracket >= 0 && trimmed.endsWith("]")) {
               idPart = trimmed.substring(0, bracket).trim();

               for (String pair : trimmed.substring(bracket + 1, trimmed.length() - 1).split(",")) {
                  int equals = pair.indexOf(61);
                  if (equals > 0) {
                     states.put(pair.substring(0, equals).trim(), pair.substring(equals + 1).trim());
                  }
               }
            }

            Identifier id = Identifier.tryParse(idPart);
            if (id != null && BuiltInRegistries.BLOCK.containsKey(id)) {
               out.add(new Spec(id, states));
            } else {
               unknown.add(idPart);
            }
         }
      }

      if (!unknown.isEmpty()) {
         Chat.warn("Nuker: no such block " + String.join(", ", unknown) + ", the rest of the list still works.");
      }

      return out;
   }

   private static List<String> entries(String text) {
      List<String> out = new ArrayList();
      StringBuilder current = new StringBuilder();
      int depth = 0;

      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         if (c == '[') {
            depth++;
         } else if (c == ']') {
            depth = Math.max(0, depth - 1);
         } else if (c == ',' && depth == 0) {
            out.add(current.toString());
            current.setLength(0);
            continue;
         }

         current.append(c);
      }

      out.add(current.toString());
      return out;
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      long now = System.nanoTime();
      float dt = this.lastFrame == 0L ? 0.0F : Math.min(0.1F, (float)(now - this.lastFrame) / 1.0E9F);
      this.lastFrame = now;
      ClientLevel level = Minecraft.getInstance().level;
      if (this.outline.get() && level != null) {
         BlockPos target = null;

         for (BlockPos pos : this.struck.keySet()) {
            if (this.matches(level, pos, level.getBlockState(pos))) {
               target = pos;
               break;
            }
         }

         if (target == null && this.lastStruck != null && System.currentTimeMillis() - this.lastStruckAt < 300L) {
            target = this.lastStruck;
         }

         if (target != null) {
            double dx = target.getX() - this.boxX;
            double dy = target.getY() - this.boxY;
            double dz = target.getZ() - this.boxZ;
            if (!(this.boxAlpha < 0.02F) && !(dx * dx + dy * dy + dz * dz > 9.0)) {
               double k = 1.0 - Math.exp(-dt * 22.0);
               this.boxX += dx * k;
               this.boxY += dy * k;
               this.boxZ += dz * k;
            } else {
               this.boxX = target.getX();
               this.boxY = target.getY();
               this.boxZ = target.getZ();
            }
         }

         this.boxAlpha = this.boxAlpha + ((target != null ? 1.0F : 0.0F) - this.boxAlpha) * (1.0F - (float)Math.exp(-dt * 12.0F));
         if (!(this.boxAlpha < 0.02F) && Screens.worldOverlaysVisible()) {
            WorldRender$View view = WorldRender.camera();
            if (view != null) {
               WorldRender.box(
                  view,
                  new AABB(this.boxX, this.boxY, this.boxZ, this.boxX + 1.0, this.boxY + 1.0, this.boxZ + 1.0),
                  WorldRender.fade(this.outlineColour.argb(), this.boxAlpha),
                  (float)this.outlineWidth.get(),
                  0.12F * this.boxAlpha
               );
            }
         }
      } else {
         this.boxAlpha = 0.0F;
      }
   }

   @EventHandler
   private void onWorldChange(WorldEvent event) {
      this.reset();
   }

   @Override
   protected void onEnable() {
      this.reset();
   }

   @Override
   protected void onDisable() {
      this.reset();
   }

   private void reset() {
      this.struck.clear();
      this.lastStruck = null;
      this.boxAlpha = 0.0F;
      this.sent = 0;
      this.confirmed = 0;
      this.expired = 0;
      this.packets = 0;
      this.windowStarted = System.currentTimeMillis();
   }
}
