package com.notmeower.client.impl.modules.dungeons.esp;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class MimicEsp extends SubModule {
   private static final int SCAN_INTERVAL = 20;
   private final BooleanSetting tracer = this.register(new BooleanSetting("Tracer", false).describe("Draws a line from you to the mimic."));
   private final RgbSetting boxColor = this.register(new RgbSetting("Box Color", StarredMobEsp.argb(255, 0, 0, 255)).describe("The mimic's box colour."));
   private final NumberSetting tracerThickness = this.register(new NumberSetting("Tracer Thickness", 2.0, 1.0, 10.0, 0.1).describe("How thick that line is."));
   private BlockPos mimic;
   private String mimicRoom;
   private int ticks;

   public MimicEsp() {
      super("Mimic ESP", false);
      this.show(this.tracerThickness, this.tracer::get);
   }

   @Override
   protected void onEnable() {
      this.ticks = 0;
   }

   @EventHandler
   private void onWorld(WorldEvent$Load event) {
      this.mimic = null;
      this.mimicRoom = null;
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      if (this.mimic == null && DungeonEspModule.inClear()) {
         if (++this.ticks >= 20) {
            this.ticks = 0;
            this.scan();
         }
      }
   }

   private void scan() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      if (level != null && minecraft.player != null) {
         int radius = minecraft.options.getEffectiveRenderDistance();
         int centreX = minecraft.player.blockPosition().getX() >> 4;
         int centreZ = minecraft.player.blockPosition().getZ() >> 4;

         for (int x = centreX - radius; x <= centreX + radius; x++) {
            for (int z = centreZ - radius; z <= centreZ + radius; z++) {
               if (level.hasChunk(x, z)) {
                  LevelChunk chunk = level.getChunk(x, z);

                  for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                     if (blockEntity instanceof TrappedChestBlockEntity chest && this.unexpected(level, chest.getBlockPos())) {
                        this.mimic = chest.getBlockPos();
                        Debug.chat("dungeonesp", "mimic at " + this.mimic + " in " + this.mimicRoom);
                        return;
                     }
                  }
               }
            }
         }
      }
   }

   private boolean unexpected(ClientLevel level, BlockPos pos) {
      Room room = DungeonScanner.roomAt(level, pos);
      if (room != null && DungeonScanner.whole(room)) {
         List<BlockPos> known = room.data().trapChests();
         Set<BlockPos> world = new HashSet();

         for (BlockPos relative : known) {
            world.add(room.toWorld(relative));
         }

         if (world.contains(pos)) {
            return false;
         } else {
            this.mimicRoom = room.data().name();
            return true;
         }
      } else {
         return false;
      }
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (this.mimic != null && DungeonEspModule.inClear()) {
         Minecraft minecraft = Minecraft.getInstance();
         ClientLevel level = minecraft.level;
         WorldRender$View view = WorldRender.camera();
         if (level != null && view != null) {
            if (level.getBlockState(this.mimic).getBlock() != Blocks.AIR) {
               Room here = DungeonScanner.current();
               if (here != null && this.mimicRoom != null && this.mimicRoom.equals(here.data().name())) {
                  int argb = this.boxColor.argb();
                  WorldRender.box(view, AABB.encapsulatingFullBlocks(this.mimic, this.mimic), argb, DungeonEspModule.stroke(), 0.0F);
                  if (this.tracer.get()) {
                     WorldRender.tracer(
                        view, new Vec3(this.mimic.getX() + 0.5, this.mimic.getY() + 0.5, this.mimic.getZ() + 0.5), argb, (float)this.tracerThickness.get()
                     );
                  }
               }
            }
         }
      }
   }
}
