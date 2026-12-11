package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.HeaderSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.command.RouteDispatch;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.dungeon.api.DungeonLayout;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$State;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.api.DungeonLayout.Blob;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.rooms.RoomRotation;
import com.notmeower.client.impl.dungeon.secretwaypoints.SecretWaypoint;
import com.notmeower.client.impl.dungeon.secretwaypoints.SecretWaypointPack;
import com.notmeower.client.impl.dungeon.secretwaypoints.SecretWaypoint.Type;
import com.notmeower.client.impl.dungeon.secretwaypoints.SecretWaypointPack.Parsed;
import com.notmeower.client.impl.dungeon.secretwaypoints.SecretWaypointPack.Removed;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.events.WorldEvent$Unload;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.dungeons.DungeonWaypointsModule.1;
import com.notmeower.client.impl.modules.dungeons.DungeonWaypointsModule.Placed;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public class DungeonWaypointsModule extends Module {
   private static final Pattern LEGACY_CODE = Pattern.compile("(?i)§[0-9A-FK-OR]");
   private static final String LOCKED = "That chest is locked!";
   private static final float LINE = 2.0F;
   private static final int ITEM_RANGE_SQ = 3;
   private static final int BAT_RANGE_SQ = 5;
   private static final double PICKUP_NEAR_SQ = 36.0;
   private static final long LOCKED_WINDOW_MS = 2000L;
   private final BooleanSetting throughWalls = this.register(
      new BooleanSetting("Through walls", false).describe("Shows every waypoint through walls, including the ones set to hide behind them.")
   );
   private final ActionSetting importClipboard = this.register(
      new ActionSetting("Import from clipboard", "Import", this::importClipboard)
         .describe("Loads a waypoint list you copied (an Odin export). Rooms it covers use it, the rest keep the built-in waypoints.")
   );
   private final ActionSetting clearImport = this.register(
      new ActionSetting("Clear import", "Clear", this::clearFromButton)
         .armedWhen(SecretWaypointPack::hasImport)
         .describe("Goes back to the built-in waypoints in every room.")
   );
   private final HeaderSetting colours = this.register(new HeaderSetting("Colours", true));
   private final RgbSetting general = this.register(new RgbSetting("General", -1).describe("Colour of General waypoints."));
   private final RgbSetting secret = this.register(new RgbSetting("Secret", -16711936).describe("Colour of Secret waypoints: chests, essence and keys."));
   private final RgbSetting lever = this.register(new RgbSetting("Lever", -22016).describe("Colour of Lever waypoints."));
   private final RgbSetting bat = this.register(new RgbSetting("Bat", -16713729).describe("Colour of Bat waypoints."));
   private final RgbSetting item = this.register(new RgbSetting("Item", -11572225).describe("Colour of Item waypoints."));
   private final RgbSetting dig = this.register(new RgbSetting("Dig", -49088).describe("Colour of Dig waypoints, the blocks to break through."));
   private Room room;
   private int revision;
   private final List<Placed> placed;
   private final Set<BlockPos> found;
   private boolean roomDone;
   private BlockPos lastClicked;
   private long lastClickedAt;
   public static DungeonWaypointsModule I;
   private static final double REMOVE_REACH_SQ = 9.0;

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private int colourOf(SecretWaypoint waypoint) {
      if (waypoint.type() == null) {
         return waypoint.argb();
      } else {
         return switch (1.$SwitchMap$com$notmeower$client$impl$dungeon$secretwaypoints$SecretWaypoint$Type[waypoint.type().ordinal()]) {
            case 1 -> this.general.argb();
            case 2 -> this.secret.argb();
            case 3 -> this.lever.argb();
            case 4 -> this.bat.argb();
            case 5 -> this.item.argb();
            case 6 -> this.dig.argb();
            default -> throw new MatchException(null, null);
         };
      }
   }

   public DungeonWaypointsModule() {
      super("Dungeon Waypoints", "Secret waypoints in dungeon rooms", Category.DUNGEONS, -1);

      for (RgbSetting row : new RgbSetting[]{this.general, this.secret, this.lever, this.bat, this.item, this.dig}) {
         row.revealedBy(this.colours);
      }

      this.revision = -1;
      this.placed = new ArrayList();
      this.found = new HashSet();
      I = this;
   }

   public String placedRoom() {
      return this.room == null ? null : this.room.data().name();
   }

   public void forEachPlaced(BiConsumer<SecretWaypoint, BlockPos> sink) {
      for (Placed p : this.placed) {
         sink.accept(p.waypoint, p.at);
      }
   }

   public boolean taken(BlockPos at) {
      return this.found.contains(at);
   }

   @Override
   protected void onDisable() {
      this.room = null;
      this.placed.clear();
   }

   @EventHandler
   private void onWorldLoad(WorldEvent$Load event) {
      this.forget();
   }

   @EventHandler
   private void onWorldUnload(WorldEvent$Unload event) {
      this.forget();
   }

   private void forget() {
      this.room = null;
      this.placed.clear();
      this.found.clear();
      this.lastClicked = null;
      this.roomDone = false;
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Room now = DungeonScanner.current();
      if (now != null && now.located()) {
         if (!now.sameAs(this.room) || this.revision != SecretWaypointPack.revision()) {
            this.place(now);
         }

         if (!this.placed.isEmpty()) {
            Blob here = DungeonLayout.here();
            this.roomDone = here != null && here.state() == DungeonLayout$State.COMPLETED;
            Minecraft minecraft = Minecraft.getInstance();
            LocalPlayer self = minecraft.player;
            if (self != null && minecraft.level != null) {
               boolean walls = !this.throughWalls.get();
               Vec3 eye = self.getEyePosition();

               for (Placed p : this.placed) {
                  if (p.waypoint.type() == Type.DIG && !this.found.contains(p.at) && minecraft.level.getBlockState(p.at).isAir()) {
                     this.found.add(p.at);
                  }

                  if (walls && p.waypoint.depth() && (!p.waypoint.secret() || !this.found.contains(p.at))) {
                     p.seen = seen(p.box, eye);
                  }
               }
            }
         }
      } else {
         this.room = null;
         this.placed.clear();
      }
   }

   private void place(Room now) {
      this.room = now;
      this.revision = SecretWaypointPack.revision();
      this.placed.clear();
      ClientLevel level = Minecraft.getInstance().level;

      for (SecretWaypoint waypoint : SecretWaypointPack.forRoom(now.data().name())) {
         BlockPos at = now.toWorld(waypoint.pos());
         AABB box = waypoint.box() != null ? turn(waypoint.box(), now.rotation()) : fitted(level, at);
         this.placed.add(new Placed(waypoint, at, box.move(at)));
      }

      Logger.debug("dungeon waypoints placed room=" + now.data().name() + " count=" + this.placed.size());
   }

   private static AABB fitted(ClientLevel level, BlockPos at) {
      if (level != null) {
         VoxelShape shape = level.getBlockState(at).getShape(level, at);
         if (!shape.isEmpty()) {
            return shape.bounds();
         }
      }

      return new AABB(0.0, 0.0, 0.0, 1.0, 1.0, 1.0);
   }

   private static boolean doneWithRoom(SecretWaypoint waypoint) {
      return waypoint.secret() && waypoint.type() != Type.DIG;
   }

   static AABB turn(AABB box, RoomRotation rotation) {
      BlockPos xAxis = rotation.fromNorth(new BlockPos(1, 0, 0));
      BlockPos zAxis = rotation.fromNorth(new BlockPos(0, 0, 1));
      double ax = box.minX - 0.5;
      double az = box.minZ - 0.5;
      double bx = box.maxX - 0.5;
      double bz = box.maxZ - 0.5;
      return new AABB(
         ax * xAxis.getX() + az * zAxis.getX() + 0.5,
         box.minY,
         ax * xAxis.getZ() + az * zAxis.getZ() + 0.5,
         bx * xAxis.getX() + bz * zAxis.getX() + 0.5,
         box.maxY,
         bx * xAxis.getZ() + bz * zAxis.getZ() + 0.5
      );
   }

   private static boolean seen(AABB box, Vec3 eye) {
      double cx = (box.minX + box.maxX) / 2.0;
      double cy = (box.minY + box.maxY) / 2.0;
      double cz = (box.minZ + box.maxZ) / 2.0;
      double out = 0.05;
      boolean outside = false;
      if (eye.x < box.minX || eye.x > box.maxX) {
         outside = true;
         if (WorldRender.lineOfSight(eye.x < box.minX ? box.minX - out : box.maxX + out, cy, cz)) {
            return true;
         }
      }

      if (eye.y < box.minY || eye.y > box.maxY) {
         outside = true;
         if (WorldRender.lineOfSight(cx, eye.y < box.minY ? box.minY - out : box.maxY + out, cz)) {
            return true;
         }
      }

      if (eye.z < box.minZ || eye.z > box.maxZ) {
         outside = true;
         if (WorldRender.lineOfSight(cx, cy, eye.z < box.minZ ? box.minZ - out : box.maxZ + out)) {
            return true;
         }
      }

      return !outside;
   }

   @EventHandler
   private void onPacketSend(PacketSendEvent event) {
      if (event.getPacket() instanceof ServerboundUseItemOnPacket used) {
         BlockPos pos = used.getHitResult().getBlockPos().immutable();
         onMain(() -> this.clicked(pos));
      }
   }

   @EventHandler
   private void onPacketReceived(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundTakeItemEntityPacket take) {
         int item = take.getItemId();
         onMain(() -> this.pickedUp(item));
      } else if (event.getPacket() instanceof ClientboundSoundPacket sound && sound.getVolume() == 0.1F) {
         SoundEvent played = (SoundEvent)sound.getSound().value();
         if (played == SoundEvents.BAT_HURT || played == SoundEvents.BAT_DEATH) {
            BlockPos at = BlockPos.containing(sound.getX(), sound.getY(), sound.getZ());
            onMain(() -> this.nearest(at, 5, Type.BAT));
         }
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer() && this.lastClicked != null) {
         if (isLockedLine(event.getMessage()) && System.currentTimeMillis() - this.lastClickedAt <= 2000L) {
            this.found.remove(this.lastClicked);
            this.lastClicked = null;
         }
      }
   }

   private static boolean isLockedLine(String message) {
      return message != null && LEGACY_CODE.matcher(message).replaceAll("").strip().equals("That chest is locked!");
   }

   private void clicked(BlockPos pos) {
      for (Placed p : this.placed) {
         if (takenBy(p.waypoint, Type.SECRET) && p.at.equals(pos)) {
            this.found.add(pos);
            this.lastClicked = pos;
            this.lastClickedAt = System.currentTimeMillis();
            return;
         }
      }
   }

   private void pickedUp(int itemId) {
      Minecraft minecraft = Minecraft.getInstance();
      if (!this.placed.isEmpty() && minecraft.level != null && minecraft.player != null) {
         if (minecraft.level.getEntity(itemId) instanceof ItemEntity item && item.distanceToSqr(minecraft.player) <= 36.0) {
            this.nearest(item.blockPosition(), 3, Type.ITEM);
         }
      }
   }

   private static boolean takenBy(SecretWaypoint waypoint, Type event) {
      return waypoint.type() == null ? waypoint.secret() : waypoint.type() == event || event == Type.SECRET && waypoint.type() == Type.LEVER;
   }

   private void nearest(BlockPos at, int rangeSq, Type event) {
      Placed best = null;
      double bestSq = rangeSq;

      for (Placed p : this.placed) {
         if (takenBy(p.waypoint, event) && !this.found.contains(p.at)) {
            double distanceSq = p.at.distSqr(at);
            if (distanceSq <= bestSq) {
               bestSq = distanceSq;
               best = p;
            }
         }
      }

      if (best != null) {
         this.found.add(best.at);
      }
   }

   private static void onMain(Runnable task) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.isSameThread()) {
         task.run();
      } else {
         minecraft.execute(task);
      }
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (!this.placed.isEmpty() && !minecraft.options.hideGui && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            boolean walls = !this.throughWalls.get();

            for (Placed p : this.placed) {
               SecretWaypoint waypoint = p.waypoint;
               if ((!waypoint.secret() || !this.found.contains(p.at)) && (!walls || !waypoint.depth() || p.seen) && (!this.roomDone || !doneWithRoom(waypoint))
                  )
                {
                  int argb = this.colourOf(waypoint);
                  if (waypoint.filled()) {
                     WorldRender.box(view, p.box, argb, 0.0F, 1.0F);
                  } else {
                     WorldRender.box(view, p.box, argb, 2.0F, 0.0F);
                  }

                  if (waypoint.title() != null && event.recording()) {
                     Vec3 centre = p.box.getCenter();
                     WorldRender.label(view, waypoint.title(), new Vec3(centre.x, p.box.maxY + 0.1, centre.z), 10.0F, argb);
                  }
               }
            }
         }
      }
   }

   private static BlockPos target(Minecraft minecraft, boolean inFront) {
      if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
         return inFront ? hit.getBlockPos().relative(hit.getDirection()) : hit.getBlockPos();
      } else {
         return minecraft.player.blockPosition();
      }
   }

   private static Room editedRoom() {
      Room room = DungeonScanner.current();
      if (room != null && room.located()) {
         return room;
      } else {
         Chat.error("Stand in a dungeon room first, and give it a moment to be recognised.");
         return null;
      }
   }

   public static void add(Type type) {
      Minecraft minecraft = Minecraft.getInstance();
      Room room = minecraft.player == null ? null : editedRoom();
      if (room != null) {
         BlockPos at = target(minecraft, type == Type.BAT || type == Type.ITEM);

         try {
            SecretWaypointPack.add(room.data().name(), room.toRelative(at), type);
         } catch (IOException var5) {
            Logger.error("dungeon waypoints: save failed, " + var5);
            Chat.error("Couldn't save the waypoint. The log has why.");
            return;
         }

         String article = "AEIOU".indexOf(type.label().charAt(0)) >= 0 ? "an " : "a ";
         Chat.success("Added " + article + type.label() + " waypoint in " + room.data().name() + ".");
         if (I != null && !I.isEnabled()) {
            Chat.send("Turn on Dungeon Waypoints to see it.");
         }
      }
   }

   public static void remove() {
      Minecraft minecraft = Minecraft.getInstance();
      Room room = minecraft.player == null ? null : editedRoom();
      if (room != null) {
         BlockPos at = target(minecraft, false);
         BlockPos best = null;
         double bestSq = 9.0;

         for (SecretWaypoint waypoint : SecretWaypointPack.forRoom(room.data().name())) {
            double distanceSq = room.toWorld(waypoint.pos()).distSqr(at);
            if (distanceSq <= bestSq) {
               bestSq = distanceSq;
               best = waypoint.pos();
            }
         }

         if (best == null) {
            Chat.error("There's no waypoint near where you're looking.");
         } else {
            Removed removed;
            try {
               removed = SecretWaypointPack.remove(room.data().name(), best);
            } catch (IOException var10) {
               Logger.error("dungeon waypoints: save failed, " + var10);
               Chat.error("Couldn't save the change. The log has why.");
               return;
            }

            if (removed == Removed.HIDDEN) {
               Chat.success("Removed that waypoint from this room. " + RouteDispatch.prefix() + "dwp restore brings it back.");
            } else if (removed != null) {
               Chat.success("Removed your waypoint.");
            }
         }
      }
   }

   public static void restore() {
      Room room = Minecraft.getInstance().player == null ? null : editedRoom();
      if (room != null) {
         int count;
         try {
            count = SecretWaypointPack.restore(room.data().name());
         } catch (IOException var3) {
            Logger.error("dungeon waypoints: save failed, " + var3);
            Chat.error("Couldn't save the change. The log has why.");
            return;
         }

         if (count == 0) {
            Chat.send("Nothing was removed in this room.");
         } else {
            Chat.success("Brought back " + count + (count == 1 ? " waypoint" : " waypoints") + " in this room.");
         }
      }
   }

   private void importClipboard() {
      importText(Minecraft.getInstance().keyboardHandler.getClipboard());
   }

   public static void importText(String text) {
      Parsed parsed;
      try {
         parsed = SecretWaypointPack.importText(text);
      } catch (IOException var3) {
         Logger.error("secret waypoints import not saved error=" + var3.getMessage());
         Logger.error("dungeon waypoints: save failed, " + var3);
         Chat.error("Couldn't save the waypoints. The log has why.");
         return;
      }

      if (parsed == null) {
         Chat.error("That isn't a waypoint export. Copy the whole export text, then import again.");
      } else if (parsed.waypoints() == 0) {
         Chat.error("That export has no waypoints in it.");
      } else {
         String skipped = parsed.skipped() == 0 ? "" : " (" + parsed.skipped() + " couldn't be read)";
         Chat.success("Imported " + parsed.waypoints() + " waypoints in " + parsed.roomsWithWaypoints() + " rooms" + skipped + ".");
      }
   }

   private void clearFromButton() {
      clearImported();
   }

   public static void clearImported() {
      try {
         SecretWaypointPack.clearImport();
         Chat.success("Back to the built-in waypoints.");
      } catch (IOException var1) {
         Logger.error("dungeon waypoints: remove failed, " + var1);
         Chat.error("Couldn't remove the imported waypoints. The log has why.");
      }
   }
}
