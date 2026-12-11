package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

public class ChestEspModule extends Module {
   public static ChestEspModule I;
   private final BooleanSetting chams = this.register(new BooleanSetting("Chams", true).describe("Shows chests through walls."));
   private final ModeSetting box = this.register(
      new ModeSetting("Box", "Outline", "Outline", "Outline + Fill", "None").describe("Draws a box around each chest, seen through walls.")
   );
   private final RgbSetting colour = this.register(new RgbSetting("Color", -22016).describe("The colour of the box."));
   private final NumberSetting width = this.register(new NumberSetting("Outline Width", 2.0, 0.5, 6.0, 0.25, "px").describe("How thick the box's outline is."));
   private static final int SCAN_TICKS = 10;
   private static final float FILL = 0.25F;
   private static final double INSET = 0.0625;
   private static final double HEIGHT = 0.875;
   private List<AABB> chests = List.of();
   private int ticks;

   public ChestEspModule() {
      super("Chest ESP", "Shows chests through walls", Category.RENDER, -1);
      I = this;
      this.width.visibleWhen(() -> !this.box.is("None"));
   }

   public static boolean chams(BlockEntityType<?> type) {
      ChestEspModule module = I;
      return module != null && module.isEnabled() && module.chams.get() && (type == BlockEntityType.CHEST || type == BlockEntityType.TRAPPED_CHEST);
   }

   @Override
   protected void onEnable() {
      this.ticks = 10;
   }

   @Override
   protected void onDisable() {
      this.chests = List.of();
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      if (!this.box.is("None") && ++this.ticks >= 10) {
         this.ticks = 0;
         Minecraft minecraft = Minecraft.getInstance();
         ClientLevel level = minecraft.level;
         if (level != null && minecraft.player != null) {
            List<AABB> found = new ArrayList();
            int radius = minecraft.options.getEffectiveRenderDistance();
            int centreX = minecraft.player.blockPosition().getX() >> 4;
            int centreZ = minecraft.player.blockPosition().getZ() >> 4;

            for (int x = centreX - radius; x <= centreX + radius; x++) {
               for (int z = centreZ - radius; z <= centreZ + radius; z++) {
                  if (level.hasChunk(x, z)) {
                     LevelChunk chunk = level.getChunk(x, z);

                     for (BlockEntity entity : chunk.getBlockEntities().values()) {
                        if (entity instanceof ChestBlockEntity) {
                           AABB shape = shape(level, entity.getBlockPos());
                           if (shape != null) {
                              found.add(shape);
                           }
                        }
                     }
                  }
               }
            }

            this.chests = found;
         } else {
            this.chests = List.of();
         }
      }
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (!this.box.is("None") && !this.chests.isEmpty() && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            int argb = this.colour.argb() | 0xFF000000;
            float fill = this.box.is("Outline + Fill") ? 0.25F : 0.0F;
            float stroke = (float)this.width.get();

            for (AABB shape : this.chests) {
               WorldRender.box(view, shape, argb, stroke, fill);
            }
         }
      }
   }

   private static AABB shape(ClientLevel level, BlockPos pos) {
      AABB single = new AABB(pos.getX() + 0.0625, pos.getY(), pos.getZ() + 0.0625, pos.getX() + 1 - 0.0625, pos.getY() + 0.875, pos.getZ() + 1 - 0.0625);
      BlockState state = level.getBlockState(pos);
      if (state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
         BlockPos partner = pos.relative(ChestBlock.getConnectedDirection(state));
         BlockState other = level.getBlockState(partner);
         if (!other.is(state.getBlock()) || !other.hasProperty(ChestBlock.TYPE) || other.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
            return single;
         } else {
            return partner.asLong() < pos.asLong()
               ? null
               : single.minmax(
                  new AABB(
                     partner.getX() + 0.0625,
                     partner.getY(),
                     partner.getZ() + 0.0625,
                     partner.getX() + 1 - 0.0625,
                     partner.getY() + 0.875,
                     partner.getZ() + 1 - 0.0625
                  )
               );
         }
      } else {
         return single;
      }
   }
}
