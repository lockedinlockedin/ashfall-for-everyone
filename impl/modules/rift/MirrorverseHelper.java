package com.notmeower.client.impl.modules.rift;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.autop3.P3Gate;
import com.notmeower.client.autop3.P3Ring;
import com.notmeower.client.autop3.P3Store;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.BlockUpdateEvent;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.dungeons.AutoP3Module;
import com.notmeower.client.impl.modules.rift.MirrorverseHelper.1;
import com.notmeower.client.impl.modules.rift.MirrorverseHelper.EmmettCopy;
import com.notmeower.client.impl.modules.rift.MirrorverseHelper.Lever;
import com.notmeower.client.impl.modules.rift.MirrorverseHelper.MirrorBlock;
import com.notmeower.client.impl.utils.AssetPack;
import com.notmeower.client.impl.utils.GhostBlocks;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.SlayerBoss;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Display.TextDisplay;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.spider.CaveSpider;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class MirrorverseHelper extends SubModule {
   private static final MirrorverseHelper.Course LAVA_MAZE = MirrorverseHelper.Course.flat(
      51,
      new int[][]{
         {-83, -112},
         {-86, -112},
         {-86, -115},
         {-88, -115},
         {-88, -110},
         {-86, -110},
         {-86, -109},
         {-84, -109},
         {-84, -107},
         {-90, -107},
         {-90, -108},
         {-93, -108},
         {-93, -110},
         {-90, -110},
         {-90, -112},
         {-92, -112},
         {-92, -114},
         {-90, -114},
         {-90, -116},
         {-94, -116},
         {-94, -114},
         {-96, -114},
         {-96, -116},
         {-98, -116},
         {-98, -112},
         {-96, -112},
         {-96, -111},
         {-95, -111},
         {-95, -108},
         {-98, -108},
         {-98, -110},
         {-100, -110},
         {-100, -108},
         {-102, -108},
         {-102, -112},
         {-100, -112},
         {-100, -116},
         {-102, -116},
         {-102, -114},
         {-104, -114},
         {-104, -112},
         {-105, -112}
      },
      new int[][]{{0, 7}, {11, 28}, {29, 32}, {34, 40}},
      new AABB(-108.0, 49.0, -119.0, -80.0, 57.0, -104.0),
      "EEK! THE LAVA OOFED YOU!"
   );
   private static final MirrorverseHelper.Course LAVA_PARKOUR = MirrorverseHelper.Course.twoByTwo(
      new int[][]{
         {-121, 39, -108},
         {-125, 39, -108},
         {-129, 39, -108},
         {-133, 40, -108},
         {-137, 39, -104},
         {-133, 40, -100},
         {-137, 41, -96},
         {-141, 42, -100},
         {-145, 40, -104},
         {-145, 40, -108},
         {-141, 39, -112},
         {-137, 40, -116},
         {-141, 41, -120},
         {-145, 42, -116},
         {-149, 43, -112},
         {-153, 42, -108},
         {-157, 41, -104},
         {-153, 40, -100},
         {-157, 40, -96},
         {-161, 39, -92},
         {-165, 40, -96},
         {-165, 41, -100},
         {-165, 42, -104},
         {-165, 43, -108},
         {-161, 42, -112},
         {-157, 39, -116},
         {-161, 40, -120},
         {-165, 41, -124},
         {-169, 41, -120},
         {-169, 42, -116},
         {-173, 43, -112},
         {-173, 43, -108},
         {-177, 40, -104},
         {-173, 41, -100},
         {-173, 41, -96},
         {-177, 39, -92},
         {-181, 40, -96},
         {-185, 41, -100},
         {-181, 42, -104},
         {-185, 41, -108},
         {-181, 40, -112},
         {-185, 41, -116},
         {-189, 42, -120},
         {-189, 43, -116},
         {-189, 43, -112},
         {-193, 41, -108},
         {-193, 42, -104},
         {-189, 43, -100},
         {-193, 42, -96},
         {-197, 39, -92},
         {-201, 40, -96},
         {-205, 41, -100},
         {-209, 42, -104},
         {-205, 43, -108},
         {-201, 43, -108},
         {-197, 43, -112},
         {-201, 40, -116},
         {-205, 41, -116},
         {-205, 42, -120},
         {-209, 43, -120},
         {-213, 41, -116},
         {-213, 41, -112},
         {-217, 42, -108},
         {-221, 43, -104}
      },
      new int[0][],
      new AABB(-224.0, 35.0, -127.0, -115.0, 48.0, -89.0),
      "OH NO! THE LAVA OOFED YOU BACK TO THE START!"
   );
   private static final int SHORTCUT_COLOUR = -49088;
   private static final int STEPS_SHOWN = 3;
   private static final int PATH_COLOUR = -12808961;
   private static double mazeMirrorZ = Double.NaN;
   private static BlockState mazePath;
   private static final int[][] TUBULATOR = new int[][]{
      {-302, 0, -107},
      {-304, 2, -107},
      {-306, 4, -103},
      {-308, 6, -105},
      {-304, 8, -109},
      {-300, 10, -111},
      {-304, 12, -107},
      {-308, 14, -103},
      {-306, 16, -107},
      {-302, 18, -111},
      {-300, 20, -107},
      {-304, 22, -111},
      {-306, 24, -109},
      {-302, 26, -111},
      {-300, 28, -107},
      {-304, 30, -103},
      {-306, 32, -105},
      {-302, 34, -107},
      {-300, 36, -109},
      {-302, 38, -105},
      {-304, 40, -107},
      {-306, 42, -111},
      {-302, 44, -107},
      {-300, 46, -103},
      {-304, 48, -107},
      {-308, 50, -105},
      {-304, 52, -109},
      {-306, 54, -111},
      {-306, 55, -112},
      {-309, 55, -112},
      {-309, 55, -102},
      {-304, 55, -102},
      {-304, 55, -99}
   };
   private static final AABB TUBULATOR_ROOM = new AABB(-309.0, 0.0, -112.0, -298.0, 63.0, -101.0);
   private static List<MirrorBlock> tubulatorBlocks;
   private static boolean tubulatorFound;
   private static final int MAZE_FLOOR_Y = 51;
   private static final Vec3[] EMMETT = new Vec3[]{
      new Vec3(-81.0, 64.0, -114.0),
      new Vec3(-82.5, 51.0, -115.5),
      new Vec3(-117.0, 39.0, -108.0),
      new Vec3(-225.5, 43.0, -104.5),
      new Vec3(-241.5, 43.0, -108.5),
      new Vec3(-260.0, 43.0, -105.0),
      new Vec3(-299.0, 1.0, -110.5),
      new Vec3(-293.5, 56.0, -87.5)
   };
   private static final double EMMETT_RANGE = 32.0;
   private static final double EMMETT_SEARCH = 40.0;
   private static final double EMMETT_LANDING = 4.0;
   private static final List<EmmettCopy> EMMETT_COPIES = new ArrayList();
   private static int emmettSearchIn;
   private static final AABB CRAFT_ROOM = new AABB(-117.0, 51.0, -128.0, -108.0, 58.0, -106.0);
   private static final double CRAFT_ROOM_MIRROR_Z = -116.5;
   private final BooleanSetting lavaMaze = this.register(
      new BooleanSetting("Lava Maze", true).describe("Shows the safe path across the lava floor, a few steps ahead of where you stand.")
   );
   private final BooleanSetting autoLavaMaze = this.register(
      new BooleanSetting("Auto Complete", true).describe("Walks you across the lava maze by itself as soon as you enter the room.")
   );
   private final BooleanSetting lavaParkour = this.register(
      new BooleanSetting("Lava Parkour", true)
         .describe("Shows which platforms are safe across the upside-down lava parkour, a few jumps ahead of where you stand.")
   );
   private final BooleanSetting autoLavaParkour = this.register(
      new BooleanSetting("Auto Complete Parkour", true).describe("Jumps you across the upside-down lava parkour by itself as soon as you enter the room.")
   );
   private final BooleanSetting tubulator = this.register(
      new BooleanSetting("Vertical Parkour", true).describe("In the last puzzle, shows the invisible blocks you climb, as the blocks they really are.")
   );
   private final BooleanSetting tinyDancer = this.register(
      new BooleanSetting("Tiny Dancer", false).describe("Dances the dance room for you, pad to pad, all the way to the Tiny Dancer accessory.")
   );
   private final NumberSetting punchOffset = this.register(
      new NumberSetting("Punch Offset", 50.0, -300.0, 300.0, 10.0, "ms")
         .describe("When the punch lands, compared with when \"Punch!\" shows. Lower it if punches are late, raise it if they are early.")
   );
   private final BooleanSetting danceDebug = this.register(
      new BooleanSetting("Dance Debug", true).devOnly().describe("When a dance step fails, says in chat which step it was and what went wrong.")
   );
   private final NumberSetting ping = this.register(
      new NumberSetting("Ping", 0.0, 0.0, 350.0, 5.0, "ms").describe("Set this to your ping. Each move is made that much earlier so it lands on the beat.")
   );
   private static final List<MirrorBlock> MIRROR_BLOCKS = new ArrayList();
   private static final int RESCAN_TICKS = 10;
   private static int rescanIn;
   private static final double LIFT = 0.005;
   private static final MirrorverseHelper.Route MAZE_ROUTE = new MirrorverseHelper.Route("/assets/ashfall/autop3/mirrorverse.json", "lava maze", true);
   private static final MirrorverseHelper.Route PARKOUR_ROUTE = new MirrorverseHelper.Route("/assets/ashfall/autop3/lavaparkour.json", "lava parkour", true);
   private static final List<Entity> COPIES = new ArrayList();
   private static final AABB LEVER_ROOM = new AABB(-101.0, 60.0, -134.0, -61.0, 78.0, -94.0);
   private static List<Lever> levers;
   private static int leverSearchIn;
   private static final int LEVER_SEARCH_TICKS = 40;
   public static final double LAVA_SURFACE = 0.8888888888888888;
   private static final Set<BlockPos> HIDDEN_FLOOR = new HashSet();

   public MirrorverseHelper() {
      super("Mirrorverse Helper", true);
      this.show(this.autoLavaMaze, this.lavaMaze::get);
      this.show(this.autoLavaParkour, this.lavaParkour::get);
      this.show(this.ping, this.tinyDancer::get);
      this.show(this.danceDebug, this.tinyDancer::get);
      this.show(this.punchOffset, this.tinyDancer::get);
      this.ping.revealedBy(this.tinyDancer);
      this.danceDebug.revealedBy(this.tinyDancer);
      this.punchOffset.revealedBy(this.tinyDancer);
   }

   @Override
   protected void onDisable() {
      COPIES.clear();
      MIRROR_BLOCKS.clear();
      TinyDancer.stop();
      rescanIn = 0;
      mazeMirrorZ = Double.NaN;
      LocalPlayer self = Minecraft.getInstance().player;
      unhideMazeFloor(self == null ? null : (ClientLevel)self.level());
      EMMETT_COPIES.clear();
      emmettSearchIn = 0;
      levers = null;
      leverSearchIn = 0;
      LAVA_MAZE.current = -1;
      LAVA_PARKOUR.current = -1;
      MAZE_ROUTE.stop();
      PARKOUR_ROUTE.stop();
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      LocalPlayer player = Minecraft.getInstance().player;
      COPIES.clear();
      if (player != null && craftRoom(player.getEyePosition()) != null) {
         Vec3 eye = player.getEyePosition();

         for (Entity entity : player.level().getEntities(player, CRAFT_ROOM, e -> !(e instanceof Player))) {
            boolean mob = entity instanceof Zombie || entity instanceof Slime || entity instanceof CaveSpider;
            boolean name = (entity instanceof ArmorStand || entity instanceof TextDisplay) && SlayerBoss.nametagText(entity) != null;
            if ((mob || name) && (eye.z - -116.5) * (entity.getZ() - -116.5) < 0.0) {
               COPIES.add(entity);
            }
         }
      }

      this.scanMirrorBlocks(player);
      this.scanLevers(player);
      findEmmett(player);
      TinyDancer.tick(player, this.tinyDancer.get(), (long)(this.ping.get() * 1000000.0), this.danceDebug.get(), (long)(this.punchOffset.get() * 1000000.0));
      boolean rift = player != null && LocationUtils.isCurrentArea(Island.RIFT);
      MAZE_ROUTE.follow(rift && this.lavaMaze.get() && LAVA_MAZE.room.contains(player.position()), this.autoLavaMaze.get());
      PARKOUR_ROUTE.follow(rift && this.lavaParkour.get() && LAVA_PARKOUR.room.contains(player.position()), this.autoLavaParkour.get());
      LAVA_MAZE.follow(player, rift && this.lavaMaze.get());
      LAVA_PARKOUR.follow(player, rift && this.lavaParkour.get());
   }

   private void scanMirrorBlocks(LocalPlayer player) {
      boolean tube = player != null && this.tubulator.get() && LocationUtils.isCurrentArea(Island.RIFT) && TUBULATOR_ROOM.contains(player.position());
      if (tube) {
         if (rescanIn-- <= 0) {
            rescanIn = 10;
            if (!tubulatorFound) {
               tubulatorBlocks = calibrateTubulator(player.level());
            }

            MIRROR_BLOCKS.clear();

            for (MirrorBlock block : tubulatorBlocks) {
               if (player.level().getBlockState(block.pos()).getRenderShape() != RenderShape.MODEL) {
                  MIRROR_BLOCKS.add(block);
               }
            }
         }
      } else {
         tubulatorBlocks = null;
         tubulatorFound = false;
         boolean craft = player != null && craftRoom(player.getEyePosition()) != null;
         boolean maze = player != null
            && !craft
            && this.lavaMaze.get()
            && LocationUtils.isCurrentArea(Island.RIFT)
            && LAVA_MAZE.room.contains(player.position());
         if (!maze) {
            mazeMirrorZ = Double.NaN;
            unhideMazeFloor(player == null ? null : (ClientLevel)player.level());
         }

         if (!craft && !maze) {
            MIRROR_BLOCKS.clear();
            rescanIn = 0;
         } else if (rescanIn-- <= 0) {
            rescanIn = 10;
            MIRROR_BLOCKS.clear();
            Level level = player.level();
            if (maze && Double.isNaN(mazeMirrorZ)) {
               mazeMirrorZ = calibrateMaze(level);
               if (Double.isNaN(mazeMirrorZ)) {
                  return;
               }
            }

            double mirror = craft ? -116.5 : mazeMirrorZ;
            Vec3 eye = player.getEyePosition();
            AABB box = craft
               ? CRAFT_ROOM
               : new AABB(
                  LAVA_MAZE.room.minX,
                  LAVA_MAZE.room.minY,
                  2.0 * mirror - LAVA_MAZE.room.maxZ,
                  LAVA_MAZE.room.maxX,
                  LAVA_MAZE.room.maxY,
                  2.0 * mirror - LAVA_MAZE.room.minZ
               );
            int twice = (int)Math.round(2.0 * mirror);

            for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
               BlockState state = level.getBlockState(pos);
               if (state.getRenderShape() == RenderShape.MODEL && !((eye.z - mirror) * (pos.getZ() + 0.5 - mirror) >= 0.0)) {
                  boolean lever = state.is(Blocks.LEVER);
                  if ((!craft || lever || state.is(Blocks.CRAFTING_TABLE)) && (!maze || lever || pos.getY() == 51 && state == mazePath)) {
                     BlockPos mirrored = new BlockPos(pos.getX(), pos.getY(), twice - pos.getZ() - 1);
                     BlockState reflected = state.mirror(Mirror.LEFT_RIGHT);
                     BlockState ours = level.getBlockState(mirrored);
                     if (ours != reflected) {
                        if (maze && !lever && hideMazeFloor(level, mirrored)) {
                           ours = level.getBlockState(mirrored);
                        }

                        double lift = ours.getRenderShape() == RenderShape.MODEL ? 0.005 : 0.0;
                        MIRROR_BLOCKS.add(new MirrorBlock(mirrored, reflected, lift));
                     }
                  }
               }
            }

            if (maze) {
               addMazeLava(level, twice);
            }
         }
      }
   }

   private void scanLevers(LocalPlayer player) {
      if (player != null && LocationUtils.isCurrentArea(Island.RIFT) && LEVER_ROOM.contains(player.position())) {
         Level level = player.level();
         if (levers == null) {
            if (leverSearchIn-- > 0) {
               return;
            }

            leverSearchIn = 40;
            levers = calibrateLevers(level);
            if (levers == null) {
               return;
            }
         }

         for (Lever lever : levers) {
            BlockState state = level.getBlockState(lever.far());
            if (state.is(Blocks.LEVER) && !level.getBlockState(lever.near()).is(Blocks.LEVER)) {
               MIRROR_BLOCKS.add(new MirrorBlock(lever.near(), reflectLever(state, lever.axis()), 0.0));
            }
         }
      } else {
         levers = null;
         leverSearchIn = 0;
      }
   }

   private static List<Lever> calibrateLevers(Level level) {
      List<BlockPos> found = new ArrayList();

      for (BlockPos pos : BlockPos.betweenClosed(
         BlockPos.containing(LEVER_ROOM.minX, LEVER_ROOM.minY, LEVER_ROOM.minZ), BlockPos.containing(LEVER_ROOM.maxX, LEVER_ROOM.maxY, LEVER_ROOM.maxZ)
      )) {
         if (level.getBlockState(pos).is(Blocks.LEVER)) {
            found.add(pos.immutable());
         }
      }

      List<Lever> best = List.of();
      String bestPlane = "";

      for (Axis axis : Axis.values()) {
         int low = (int)Math.floor(LEVER_ROOM.min(axis));
         int high = (int)Math.ceil(LEVER_ROOM.max(axis));

         for (int twice = 2 * low; twice <= 2 * high; twice++) {
            List<Lever> matched = new ArrayList();

            for (BlockPos posx : found) {
               BlockPos near = reflect(posx, axis, twice);
               BlockState state = level.getBlockState(posx);
               BlockPos support = posx.relative(attachedTo(state));
               BlockPos nearSupport = reflect(support, axis, twice);
               BlockState supportState = level.getBlockState(support);
               if (!near.equals(posx)
                  && !nearSupport.equals(support)
                  && !supportState.isAir()
                  && level.getBlockState(nearSupport) == supportState
                  && level.getBlockState(near).getCollisionShape(level, near).isEmpty()) {
                  matched.add(new Lever(posx, near, axis));
               }
            }

            if (matched.size() > best.size()) {
               best = matched;
               bestPlane = axis.getName() + "=" + twice / 2.0;
            }
         }
      }

      if (best.size() < 3) {
         Logger.info("mirrorverse lever room: no glass found, levers=" + found.size() + " best=" + best.size());
         return null;
      } else {
         Logger.info("mirrorverse lever room glass " + bestPlane + " levers=" + best.size() + "/" + found.size());
         return best;
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static Direction attachedTo(BlockState lever) {
      return switch (1.$SwitchMap$net$minecraft$world$level$block$state$properties$AttachFace[((AttachFace)lever.getValue(
            FaceAttachedHorizontalDirectionalBlock.FACE
         ))
         .ordinal()]) {
         case 1 -> Direction.DOWN;
         case 2 -> Direction.UP;
         case 3 -> ((Direction)lever.getValue(HorizontalDirectionalBlock.FACING)).getOpposite();
         default -> throw new MatchException(null, null);
      };
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static BlockPos reflect(BlockPos pos, Axis axis, int twice) {
      return switch (1.$SwitchMap$net$minecraft$core$Direction$Axis[axis.ordinal()]) {
         case 1 -> new BlockPos(twice - pos.getX() - 1, pos.getY(), pos.getZ());
         case 2 -> new BlockPos(pos.getX(), twice - pos.getY() - 1, pos.getZ());
         case 3 -> new BlockPos(pos.getX(), pos.getY(), twice - pos.getZ() - 1);
         default -> throw new MatchException(null, null);
      };
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static BlockState reflectLever(BlockState state, Axis axis) {
      EnumProperty<AttachFace> face = FaceAttachedHorizontalDirectionalBlock.FACE;

      return switch (1.$SwitchMap$net$minecraft$core$Direction$Axis[axis.ordinal()]) {
         case 1 -> state.mirror(Mirror.FRONT_BACK);
         case 2 -> {
            yield (BlockState)state.setValue(
               face, switch (1.$SwitchMap$net$minecraft$world$level$block$state$properties$AttachFace[((AttachFace)state.getValue(face)).ordinal()]) {
                  case 1 -> AttachFace.CEILING;
                  case 2 -> AttachFace.FLOOR;
                  case 3 -> AttachFace.WALL;
                  default -> throw new MatchException(null, null);
               }
            );
         }
         case 3 -> state.mirror(Mirror.LEFT_RIGHT);
         default -> throw new MatchException(null, null);
      };
   }

   private static void addMazeLava(Level level, int twice) {
      AABB room = LAVA_MAZE.room;
      BlockState lava = Blocks.LAVA.defaultBlockState();

      for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(room.minX, 51.0, room.minZ), BlockPos.containing(room.maxX, 51.0, room.maxZ))) {
         if (!((pos.getZ() + 0.5 - mazeMirrorZ) * (LAVA_MAZE.platforms[0][2] + 0.5 - mazeMirrorZ) <= 0.0)) {
            BlockState far = level.getBlockState(new BlockPos(pos.getX(), pos.getY(), twice - pos.getZ() - 1));
            if (far.getFluidState().is(FluidTags.LAVA)) {
               BlockPos cell = pos.immutable();
               hideMazeFloor(level, cell);
               double lift = level.getBlockState(cell).getRenderShape() == RenderShape.MODEL ? 0.11611111111111116 : 0.0;
               MIRROR_BLOCKS.add(new MirrorBlock(cell, lava, lift));
            }
         }
      }
   }

   public static CustomGeometryRenderer lavaFace(TextureAtlasSprite sprite) {
      float u0 = sprite.getU0();
      float u1 = sprite.getU1();
      float v0 = sprite.getV0();
      float v1 = sprite.getV1();
      return (pose, out) -> {
         lavaVertex(out, pose, -0.5F, 0.5F, u0, v1);
         lavaVertex(out, pose, 0.5F, 0.5F, u1, v1);
         lavaVertex(out, pose, 0.5F, -0.5F, u1, v0);
         lavaVertex(out, pose, -0.5F, -0.5F, u0, v0);
      };
   }

   private static void lavaVertex(VertexConsumer out, Pose pose, float x, float z, float u, float v) {
      out.addVertex(pose, x, 0.8888889F, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(15728880).setNormal(pose, 0.0F, 1.0F, 0.0F);
   }

   private static boolean hideMazeFloor(Level level, BlockPos pos) {
      if (level instanceof ClientLevel client) {
         if (GhostBlocks.isGhost(pos)) {
            return HIDDEN_FLOOR.contains(pos);
         } else if (GhostBlocks.hide(client, pos)) {
            HIDDEN_FLOOR.add(pos.immutable());
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static void unhideMazeFloor(ClientLevel level) {
      if (!HIDDEN_FLOOR.isEmpty()) {
         if (level != null) {
            for (BlockPos pos : HIDDEN_FLOOR) {
               GhostBlocks.restore(level, pos);
            }
         }

         HIDDEN_FLOOR.clear();
      }
   }

   @EventHandler
   private void onBlockUpdate(BlockUpdateEvent event) {
      BlockPos pos = event.pos().immutable();
      if (HIDDEN_FLOOR.remove(pos)) {
         GhostBlocks.confirmed(pos);
         Minecraft minecraft = Minecraft.getInstance();
         minecraft.schedule(() -> {
            LocalPlayer player = minecraft.player;
            if (player != null && !Double.isNaN(mazeMirrorZ) && !event.newState().isAir()) {
               hideMazeFloor(player.level(), pos);
            }
         });
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      for (BlockPos pos : HIDDEN_FLOOR) {
         GhostBlocks.confirmed(pos);
      }

      HIDDEN_FLOOR.clear();
   }

   private static List<MirrorBlock> calibrateTubulator(Level level) {
      int best = 0;
      int bestTwice = 0;
      boolean bestX = false;

      for (boolean alongX : new boolean[]{true, false}) {
         int low = alongX ? -309 : -112;
         int high = alongX ? -298 : -101;

         for (int twice = 2 * (low - 40); twice <= 2 * (high + 40); twice++) {
            if (twice <= 2 * low || twice >= 2 * high) {
               int floors = 0;

               for (int[] p : TUBULATOR) {
                  BlockPos far = alongX ? new BlockPos(twice - p[0] - 1, p[1], p[2]) : new BlockPos(p[0], p[1], twice - p[2] - 1);
                  if (level.getBlockState(far).getRenderShape() == RenderShape.MODEL && level.getBlockState(far.above()).isAir()) {
                     floors++;
                  }
               }

               if (floors > best) {
                  best = floors;
                  bestTwice = twice;
                  bestX = alongX;
               }
            }
         }
      }

      List<MirrorBlock> blocks = new ArrayList();
      boolean found = best * 10 >= TUBULATOR.length * 9;
      Mirror mirror = bestX ? Mirror.FRONT_BACK : Mirror.LEFT_RIGHT;

      for (int[] px : TUBULATOR) {
         BlockPos at = new BlockPos(px[0], px[1], px[2]);
         BlockState state = Blocks.OAK_PLANKS.defaultBlockState();
         if (found) {
            BlockPos far = bestX ? new BlockPos(bestTwice - px[0] - 1, px[1], px[2]) : new BlockPos(px[0], px[1], bestTwice - px[2] - 1);
            BlockState seen = level.getBlockState(far);
            if (seen.getRenderShape() == RenderShape.MODEL) {
               state = seen.mirror(mirror);
            }
         }

         blocks.add(new MirrorBlock(at, state, 0.0));
      }

      if (found) {
         tubulatorFound = true;
         Logger.info("mirrorverse tubulator glass " + (bestX ? "x=" : "z=") + bestTwice / 2.0 + " blocks=" + best + "/" + TUBULATOR.length);
      }

      return blocks;
   }

   private static double calibrateMaze(Level level) {
      int[][] platforms = LAVA_MAZE.platforms;
      int best = 0;
      int bestTwice = 0;

      for (int twice = -260; twice <= -180; twice++) {
         if (twice <= -233 || twice >= -213) {
            int floors = 0;

            for (int[] p : platforms) {
               BlockPos floor = new BlockPos(p[0], p[1], twice - p[2] - 1);
               if (level.getBlockState(floor).getRenderShape() == RenderShape.MODEL
                  && level.getBlockState(floor.above()).isAir()
                  && level.getBlockState(floor.above(2)).isAir()) {
                  floors++;
               }
            }

            if (floors > best) {
               best = floors;
               bestTwice = twice;
            }
         }
      }

      if (best * 10 < platforms.length * 9) {
         return Double.NaN;
      } else {
         Map<BlockState, Integer> seen = new HashMap();

         for (int[] px : platforms) {
            seen.merge(level.getBlockState(new BlockPos(px[0], px[1], bestTwice - px[2] - 1)), 1, Integer::sum);
         }

         mazePath = (BlockState)((Map$Entry)Collections.max(seen.entrySet(), Map$Entry.comparingByValue())).getKey();
         double mirror = bestTwice / 2.0;
         Logger.info("mirrorverse maze mirror z=" + mirror + " floors=" + best + "/" + platforms.length + " path=" + mazePath.getBlock().getDescriptionId());
         return mirror;
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static void findEmmett(LocalPlayer player) {
      if (player != null && LocationUtils.isCurrentArea(Island.RIFT)) {
         if (emmettSearchIn-- <= 0) {
            emmettSearchIn = 20;
            EMMETT_COPIES.clear();
            Vec3 feet = player.position();
            Level level = player.level();

            for (Vec3 wiki : EMMETT) {
               if (!(wiki.distanceToSqr(feet) > 1024.0)) {
                  List<Entity> images = new ArrayList();
                  Entity nearTag = null;
                  boolean here = false;

                  for (Entity tag : level.getEntities(player, new AABB(wiki, wiki).inflate(40.0), MirrorverseHelper::emmettTag)) {
                     Entity body = bodyUnder(level, player, tag);
                     if (body == null) {
                        if (onSpot(tag, wiki) && (nearTag == null || tag.distanceToSqr(wiki) < nearTag.distanceToSqr(wiki))) {
                           nearTag = tag;
                        }
                     } else if (!SlayerBoss.nametagText(tag).contains("ttemmE")) {
                        if (onSpot(body, wiki)) {
                           here = true;
                           break;
                        }
                     } else if (!images.contains(body)) {
                        images.add(body);
                     }
                  }

                  if (!here && !images.isEmpty()) {
                     Vec3 spot = nearTag == null ? wiki : new Vec3(nearTag.getX(), wiki.y, nearTag.getZ());
                     boolean inMaze = !Double.isNaN(mazeMirrorZ) && LAVA_MAZE.room.contains(wiki);
                     Entity far = null;
                     Vec3 shift = null;
                     Axis axis = null;
                     double best = 16.0;

                     for (Entity image : images) {
                        Vec3 from = image.position();
                        Vec3 apart = spot.subtract(from);
                        Axis along = inMaze
                           ? Axis.Z
                           : (
                              Math.abs(apart.y) > Math.max(Math.abs(apart.x), Math.abs(apart.z))
                                 ? Axis.Y
                                 : (Math.abs(apart.x) > Math.abs(apart.z) ? Axis.X : Axis.Z)
                           );

                        Vec3 moved = switch (1.$SwitchMap$net$minecraft$core$Direction$Axis[along.ordinal()]) {
                           case 1 -> new Vec3(apart.x, 0.0, 0.0);
                           case 2 -> new Vec3(0.0, apart.y, 0.0);
                           case 3 -> new Vec3(0.0, 0.0, inMaze ? 2.0 * mazeMirrorZ - 2.0 * from.z : apart.z);
                           default -> throw new MatchException(null, null);
                        };
                        Vec3 lands = from.add(moved);
                        double dx = lands.x - spot.x;
                        double dz = lands.z - spot.z;
                        double miss = dx * dx + dz * dz;
                        if (miss < best) {
                           best = miss;
                           far = image;
                           shift = moved;
                           axis = along;
                        }
                     }

                     if (far != null) {
                        Vec3 from = far.position();
                        Entity npc = far;
                        EMMETT_COPIES.add(new EmmettCopy(npc, shift, axis));
                        if (nearTag == null) {
                           for (Entity line : level.getEntities(
                              player,
                              new AABB(from.x - 0.8, from.y, from.z - 0.8, from.x + 0.8, from.y + 3.5, from.z + 0.8),
                              e -> e != npc && SlayerBoss.nametagText(e) != null
                           )) {
                              EMMETT_COPIES.add(new EmmettCopy(line, shift, axis));
                           }
                        }
                     }
                  }
               }
            }
         }
      } else {
         EMMETT_COPIES.clear();
         emmettSearchIn = 0;
      }
   }

   private static Entity bodyUnder(Level level, LocalPlayer player, Entity tag) {
      Entity body = null;

      for (Entity candidate : level.getEntities(
         player,
         new AABB(tag.getX() - 0.8, tag.getY() - 3.5, tag.getZ() - 0.8, tag.getX() + 0.8, tag.getY() + 0.5, tag.getZ() + 0.8),
         e -> e instanceof LivingEntity && !(e instanceof ArmorStand)
      )) {
         if (body == null || candidate.distanceToSqr(tag) < body.distanceToSqr(tag)) {
            body = candidate;
         }
      }

      return body;
   }

   private static boolean onSpot(Entity entity, Vec3 spot) {
      double dx = entity.getX() - spot.x;
      double dz = entity.getZ() - spot.z;
      return dx * dx + dz * dz < 2.25 && Math.abs(entity.getY() - spot.y) < 4.0;
   }

   private static boolean emmettTag(Entity entity) {
      String text = SlayerBoss.nametagText(entity);
      return text != null && (text.contains("Emmett") || text.contains("ttemmE"));
   }

   public static List<EmmettCopy> emmettCopies() {
      return EMMETT_COPIES;
   }

   public static List<MirrorBlock> mirrorBlocks() {
      return MIRROR_BLOCKS;
   }

   @EventHandler
   private void onReceive(PacketReceivedEvent event) {
      TinyDancer.onPacket(event.getPacket());
   }

   public static Input danceInput(Input current) {
      return TinyDancer.inputOverride(current);
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         String line = event.getMessage().replaceAll("§.", "").strip();
         TinyDancer.onChat(line);
         LAVA_MAZE.reset(line);
         LAVA_PARKOUR.reset(line);
      }
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && !minecraft.options.hideGui && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            LAVA_MAZE.draw(view, 3, -12808961);
            LAVA_PARKOUR.draw(view, 3, -12808961);
         }
      }
   }

   private static boolean inFront(Vec3 viewer, AABB image) {
      double z = image.getCenter().z;
      return Math.min(viewer.z, -116.5) < z && z < Math.max(viewer.z, -116.5);
   }

   public static boolean hittable(Vec3 viewer, Entity mob, AABB image) {
      return inFront(viewer, image);
   }

   public static AABB craftRoom(Vec3 viewer) {
      return LocationUtils.isCurrentArea(Island.RIFT) && CRAFT_ROOM.contains(viewer) ? CRAFT_ROOM : null;
   }

   public static AABB mirroredBox(Vec3 viewer, Entity mob) {
      if ((mob instanceof Zombie || mob instanceof Slime || mob instanceof CaveSpider)
         && LocationUtils.isCurrentArea(Island.RIFT)
         && CRAFT_ROOM.contains(viewer)
         && CRAFT_ROOM.contains(mob.position())
         && !((viewer.z - -116.5) * (mob.getZ() - -116.5) >= 0.0)) {
         AABB box = mob.getBoundingBox();
         return new AABB(box.minX, box.minY, -233.0 - box.maxZ, box.maxX, box.maxY, -233.0 - box.minZ);
      } else {
         return null;
      }
   }

   static List<P3Ring> lavaMazeRoute() {
      return MAZE_ROUTE.fresh();
   }

   static List<P3Ring> lavaParkourRoute() {
      return PARKOUR_ROUTE.fresh();
   }

   public static List<Entity> mirrorCopies() {
      return COPIES;
   }

   public static double mirrorZ(double z) {
      return -233.0 - z;
   }

   private static final class Course {
      private final int[][] platforms;
      private final int size;
      private final double range;
      private final int[][] shortcuts;
      private final AABB room;
      private final String resetLine;
      private int current = -1;

      private Course(int[][] platforms, int size, double range, int[][] shortcuts, AABB room, String resetLine) {
         this.platforms = platforms;
         this.size = size;
         this.range = range;
         this.shortcuts = shortcuts;
         this.room = room;
         this.resetLine = resetLine;
      }

      static MirrorverseHelper.Course flat(int y, int[][] xz, int[][] shortcuts, AABB room, String resetLine) {
         int[][] platforms = new int[xz.length][];

         for (int i = 0; i < xz.length; i++) {
            platforms[i] = new int[]{xz[i][0], y, xz[i][1]};
         }

         return new MirrorverseHelper.Course(platforms, 1, 1.0, shortcuts, room, resetLine);
      }

      static MirrorverseHelper.Course twoByTwo(int[][] feet, int[][] shortcuts, AABB room, String resetLine) {
         int[][] platforms = new int[feet.length][];

         for (int i = 0; i < feet.length; i++) {
            platforms[i] = new int[]{feet[i][0] - 1, feet[i][1] - 1, feet[i][2] - 1};
         }

         return new MirrorverseHelper.Course(platforms, 2, 2.0, shortcuts, room, resetLine);
      }

      void follow(LocalPlayer player, boolean on) {
         if (on && this.room.contains(player.position())) {
            Vec3 feet = player.position();
            if (this.current < 0 && this.top(0).distanceTo(feet) < this.range) {
               this.current = 0;
            }

            if (this.current >= 0 && player.onGround()) {
               for (int i = 0; i < this.platforms.length; i++) {
                  if (this.top(i).distanceTo(feet) < this.range) {
                     this.current = i;
                  }
               }

               if (this.current == this.platforms.length - 1) {
                  this.current = -1;
               }
            }
         } else {
            this.current = -1;
         }
      }

      void reset(String line) {
         if (this.current >= 0 && line.equals(this.resetLine)) {
            this.current = -1;
         }
      }

      void draw(WorldRender$View view, int shown, int argb) {
         if (this.current >= 0) {
            int last = Math.min(this.platforms.length - 1, this.current + shown - 1);

            for (int i = this.current; i <= last; i++) {
               int step = WorldRender.fade(argb, 1.0F - (float)(i - this.current) / (shown + 1));
               WorldRender.box(view, this.platform(i), step, 2.0F, 0.35F);
               if (i < last) {
                  WorldRender.line(view, this.top(i), this.top(i + 1), step, 3.0F);
               }
            }

            for (int[] shortcut : this.shortcuts) {
               if (shortcut[0] >= this.current && shortcut[0] <= last) {
                  WorldRender.line(view, this.top(shortcut[0]), this.top(shortcut[1]), -49088, 2.0F);
                  WorldRender.box(view, this.platform(shortcut[1]), -49088, 2.0F, 0.35F);
                  WorldRender.label(view, "Shortcut", this.top(shortcut[1]).add(0.0, 0.6, 0.0), 9.0F, -49088);
               }
            }
         }
      }

      Vec3 top(int i) {
         return new Vec3(this.platforms[i][0] + this.size / 2.0, this.platforms[i][1] + 1.0, this.platforms[i][2] + this.size / 2.0);
      }

      AABB platform(int i) {
         int[] p = this.platforms[i];
         return new AABB(p[0], p[1], p[2], p[0] + this.size, p[1] + 1, p[2] + this.size);
      }
   }

   private static final class Route {
      private final String path;
      private final String name;
      private final boolean fromTheStart;
      private boolean startFired;
      private boolean started;
      private List<P3Ring> template;
      private List<P3Ring> active;
      private boolean wasIn;

      Route(String path, String name, boolean fromTheStart) {
         this.path = path;
         this.name = name;
         this.fromTheStart = fromTheStart;
      }

      void follow(boolean in, boolean auto) {
         AutoP3Module p3 = AutoP3Module.I;
         if (this.active != null && (p3 == null || p3.book().overlay() != this.active)) {
            this.active = null;
         }

         if (in && !this.wasIn && auto && p3 != null) {
            List<P3Ring> rings = this.fresh();
            if (!rings.isEmpty()) {
               this.active = rings;
               this.startFired = false;
               this.started = false;
               p3.runOverlay(rings);
               if (this.fromTheStart) {
                  this.restartOnTheStart(rings);
               }

               Logger.info("mirrorverse " + this.name + " route started, rings=" + rings.size());
            }
         }

         if (!in || !auto) {
            this.stop();
         }

         this.wasIn = in;
         if (this.active != null && this.fromTheStart) {
            this.restartOnTheStart(this.active);
         }
      }

      private void restartOnTheStart(List<P3Ring> rings) {
         boolean fired = false;

         for (P3Ring ring : rings) {
            if (ring.shownInOverlay() && ring.activated()) {
               fired = true;
               break;
            }
         }

         if (fired && !this.startFired) {
            this.started = true;

            for (P3Ring ringx : rings) {
               if (ringx.firesOnce()) {
                  ringx.rearm();
               }
            }
         } else if (!this.started) {
            for (P3Ring ringxx : rings) {
               if (ringxx.firesOnce() && !ringxx.activated()) {
                  ringxx.activate();
               }
            }
         }

         this.startFired = fired;
      }

      void stop() {
         AutoP3Module p3 = AutoP3Module.I;
         if (this.active != null && p3 != null && p3.book().overlay() == this.active) {
            p3.clearOverlay();
         }

         this.active = null;
         this.wasIn = false;
      }

      List<P3Ring> fresh() {
         if (this.template == null) {
            this.template = List.of();

            try {
               InputStream in = AssetPack.open(this.path);

               try {
                  if (in == null) {
                     Logger.error("mirrorverse " + this.name + " route missing from the jar at " + this.path);
                  } else {
                     this.template = List.copyOf(P3Store.read(this.name, new String(in.readAllBytes(), StandardCharsets.UTF_8)));
                  }
               } catch (Throwable var8) {
                  if (in != null) {
                     try {
                        in.close();
                     } catch (Throwable var7) {
                        var8.addSuppressed(var7);
                     }
                  }

                  throw var8;
               }

               if (in != null) {
                  in.close();
               }
            } catch (Exception var9) {
               Logger.error("mirrorverse " + this.name + " route failed to load: " + var9.getMessage());
            }
         }

         List<P3Ring> copies = new ArrayList(this.template.size());

         for (P3Ring ring : this.template) {
            P3Ring copy = new P3Ring(ring.centre(), ring.radius(), ring.height(), ring.action());

            for (P3Gate gate : ring.gates()) {
               copy.gate(gate);
            }

            copy.delay(ring.delay());
            boolean start = ring.centre().equals(((P3Ring)this.template.getFirst()).centre());
            copy.shownInOverlay(start);
            copy.firesOnce(this.fromTheStart && !start);
            copies.add(copy);
         }

         return copies;
      }
   }
}
