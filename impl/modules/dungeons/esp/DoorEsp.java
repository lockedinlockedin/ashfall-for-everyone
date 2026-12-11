package com.notmeower.client.impl.modules.dungeons.esp;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.etherpath.dungeon.DungeonMap;
import com.notmeower.client.impl.dungeon.api.DungeonLayout;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$DoorKind;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$Kind;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$Tile;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.dungeons.esp.DoorEsp.1;
import com.notmeower.client.impl.modules.dungeons.esp.DoorEsp.ShutDoor;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.ScoreboardUtils;
import com.notmeower.client.impl.utils.SeeThroughBlocks;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

public class DoorEsp extends SubModule {
   private static final int DOOR_Y = 69;
   private static final double HALF_WIDTH = 1.5;
   private static final double HEIGHT = 4.0;
   private static final int GREEN = StarredMobEsp.argb(0, 255, 0, 255);
   private static final int RED = StarredMobEsp.argb(255, 0, 0, 255);
   private static final int COAL = StarredMobEsp.argb(24, 24, 24, 255);
   private static final int BLOOD = StarredMobEsp.argb(142, 60, 46, 255);
   private final ModeSetting mode = this.register(
      new ModeSetting("Door Esp", "Off", "Off", "Single", "All")
         .describe("Off draws nothing. Single boxes the next door on your way. All boxes every door on the floor.")
   );
   private final NumberSetting opacity = this.register(
      new NumberSetting("Door Opacity", 100.0, 0.0, 100.0, 5.0, "%")
         .describe("How solid the wither and blood doors look. Lower it to see through the door into the room behind; at 0 the door is not drawn at all.")
   );
   private final List<ShutDoor> shut = new ArrayList();

   public DoorEsp() {
      super("Dungeon Doors", false);
      this.opacity.visibleWhen(() -> !this.mode.get().equals("Off"));
   }

   @Override
   protected void onDisable() {
      this.shut.clear();
      SeeThroughBlocks.clear(this);
   }

   @EventHandler
   private void onWorld(WorldEvent$Load event) {
      this.shut.clear();
      SeeThroughBlocks.clear(this);
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      this.collect();
      LongOpenHashSet hidden = new LongOpenHashSet();
      if (this.opacity.get() < 100.0) {
         for (ShutDoor door : this.shut) {
            for (BlockPos pos : door.blocks()) {
               hidden.add(pos.asLong());
            }
         }
      }

      SeeThroughBlocks.set(this, hidden);
   }

   private void collect() {
      this.shut.clear();
      if (!this.mode.get().equals("Off") && inClear()) {
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null && DungeonLayout.ready()) {
            boolean single = this.mode.get().equals("Single");
            Room here = DungeonScanner.current();
            Set<BlockPos> found = new HashSet();

            for (DungeonLayout$Tile tile : DungeonLayout.tiles()) {
               if (tile.kind() == DungeonLayout$Kind.DOOR) {
                  BlockPos at = new BlockPos(tile.worldX(), 69, tile.worldZ());
                  found.add(at);
                  if (level.hasChunk(at.getX() >> 4, at.getZ() >> 4)) {
                     Block block = level.getBlockState(at).getBlock();
                     if (block != Blocks.AIR && (!single || adjoins(level, here, at))) {
                        double x = at.getX() + 0.5;
                        double z = at.getZ() + 0.5;
                        AABB box = new AABB(x - 1.5, 69.0, z - 1.5, x + 1.5, 73.0, z + 1.5);
                        if (DungeonEspModule.visible(box)) {
                           DungeonLayout$DoorKind kind = block == Blocks.COAL_BLOCK
                              ? DungeonLayout$DoorKind.WITHER
                              : (block == Blocks.RED_TERRACOTTA ? DungeonLayout$DoorKind.BLOOD : tile.door());
                           this.shut.add(new ShutDoor(box, kind, this.doorBlocks(level, box)));
                        }
                     }
                  }
               }
            }

            if (here != null) {
               for (BlockPos doorway : DungeonMap.doorwaysOf(level, here)) {
                  BlockPos at = doorway.atY(69);
                  if (found.add(at) && level.hasChunk(at.getX() >> 4, at.getZ() >> 4)) {
                     Block block = level.getBlockState(at).getBlock();
                     if (block == Blocks.COAL_BLOCK || block == Blocks.RED_TERRACOTTA) {
                        double x = at.getX() + 0.5;
                        double z = at.getZ() + 0.5;
                        AABB box = new AABB(x - 1.5, 69.0, z - 1.5, x + 1.5, 73.0, z + 1.5);
                        if (DungeonEspModule.visible(box)) {
                           this.shut
                              .add(
                                 new ShutDoor(
                                    box, block == Blocks.COAL_BLOCK ? DungeonLayout$DoorKind.WITHER : DungeonLayout$DoorKind.BLOOD, this.doorBlocks(level, box)
                                 )
                              );
                        }
                     }
                  }
               }
            }
         }
      }
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (!this.shut.isEmpty() && !this.mode.get().equals("Off") && inClear()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            float stroke = DungeonEspModule.stroke();
            float solid = (float)(this.opacity.get() / 100.0);
            float fill = DungeonEspModule.fill() * solid;

            for (ShutDoor door : this.shut) {
               if (solid < 1.0F && !door.blocks().isEmpty()) {
                  WorldRender.blocks(view, door.blocks(), door.kind() == DungeonLayout$DoorKind.BLOOD ? BLOOD : COAL, 0.0F, solid, false, 0.06F);
               }

               WorldRender.boxKeepFill(view, door.box(), hasKey(door.kind()) ? GREEN : RED, stroke, fill, 0.06F);
            }
         }
      }
   }

   private static boolean inClear() {
      return LocationUtils.isCurrentArea(Island.DUNGEON) && !LocationUtils.inDungeonBoss();
   }

   private List<BlockPos> doorBlocks(ClientLevel level, AABB box) {
      if (this.opacity.get() >= 100.0) {
         return List.of();
      } else {
         List<BlockPos> blocks = new ArrayList();

         for (BlockPos pos : BlockPos.betweenClosed(
            BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX - 0.001, box.maxY - 0.001, box.maxZ - 0.001)
         )) {
            Block block = level.getBlockState(pos).getBlock();
            if (block == Blocks.COAL_BLOCK || block == Blocks.RED_TERRACOTTA) {
               blocks.add(pos.immutable());
            }
         }

         return blocks;
      }
   }

   private static boolean adjoins(ClientLevel level, Room here, BlockPos door) {
      if (here == null) {
         return false;
      } else {
         boolean whole = DungeonScanner.whole(here);

         for (BlockPos side : new BlockPos[]{door.offset(2, 0, 0), door.offset(-2, 0, 0), door.offset(0, 0, 2), door.offset(0, 0, -2)}) {
            if (here.cells().contains(DungeonScanner.cellCentre(side.getX(), side.getZ()))) {
               return true;
            }

            if (!whole) {
               Room room = DungeonScanner.roomAt(level, side);
               if (room != null && room.sameAs(here)) {
                  return true;
               }
            }
         }

         return false;
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public static boolean hasKey(DungeonLayout$DoorKind kind) {
      return switch (1.$SwitchMap$com$notmeower$client$impl$dungeon$api$DungeonLayout$DoorKind[kind.ordinal()]) {
         case 1 -> ScoreboardUtils.hasBloodKey();
         case 2 -> ScoreboardUtils.hasWitherKey();
         default -> false;
      };
   }
}
