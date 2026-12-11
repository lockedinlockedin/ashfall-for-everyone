package com.notmeower.client.impl.modules.dungeons.leaps;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.api.DungeonLayout;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$Kind;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$Tile;
import com.notmeower.client.impl.dungeon.api.DungeonTeam;
import com.notmeower.client.impl.dungeon.api.P3Sections;
import com.notmeower.client.impl.dungeon.api.P3Sections$Section;
import com.notmeower.client.impl.dungeon.api.PhaseTracker;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.modules.dungeons.leaps.AutoLeap.Spot;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.TickTasks;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class AutoLeap extends SubModule {
   static final String[] CLASSES = new String[]{"Archer", "Healer", "Mage", "Tank", "Bers"};
   static final Pattern CRYSTAL_LINE = Pattern.compile("^(?:\\[[^\\]]+] )?(\\w+) picked up an Energy Crystal!");
   private static final String DOOR_OPENED = "opened a WITHER door!";
   static final Pattern DOOR_LINE = Pattern.compile("^(?:\\[[^\\]]+] )?(\\w+) opened a (?:WITHER|Blood) door!");
   static final Pattern DEVICE_LINE = Pattern.compile("^(?:\\[[^\\]]+] )?(\\w{1,16}) completed a device! \\(\\d+/\\d+\\)");
   private static final int DOOR_Y = 69;
   private static final double DOOR_RANGE = 5.0;
   private final BooleanSetting crystal = this.register(new BooleanSetting("Crystal Pickup", false).describe("Leaps as soon as you pick up an Energy Crystal."));
   private final ModeSetting crystalClass = this.register(new ModeSetting("Crystal Class", "Archer", CLASSES).describe("Who the crystal leap goes to."));
   private final BooleanSetting autoDecide = this.register(
      new BooleanSetting("Auto Decide", false)
         .describe(
            "Test setting. Leaps to the nearest teammate to your north-west or north-east instead of the class above. If nobody is north of you, the class is used."
         )
   );
   private final BooleanSetting doorLeap = this.register(
      new BooleanSetting("Leap to Door Opener", false).describe("Leaps to whoever opens a wither door, unless it was you or you are already at an open one.")
   );
   private final BooleanSetting afterSs = this.register(new BooleanSetting("Leap After SS", false).describe("Leaps once Simon Says is finished."));
   private final BooleanSetting ssMine = this.register(
      new BooleanSetting("Autoss Finish", true).describe("Leaps when you finish Simon Says, whether Auto SS did it or you did.")
   );
   private final BooleanSetting ssAnyone = this.register(
      new BooleanSetting("SS Finish In General", false).describe("Leaps when anybody finishes Simon Says, not only you.")
   );
   private final ModeSetting ssClass = this.register(new ModeSetting("SS Class", "Archer", CLASSES).describe("Who the leap after Simon Says goes to."));
   private final BooleanSetting afterI4 = this.register(
      new BooleanSetting("Leap After I4", false).describe("Leaps once you finish the fourth device. Needs Sharp Shooter on.")
   );
   private final ModeSetting i4Class = this.register(new ModeSetting("I4 Class", "Archer", CLASSES).describe("Who the leap after the fourth device goes to."));

   public AutoLeap() {
      super("Auto Leap", true);
      this.show(this.crystalClass, this.crystal::get);
      this.show(this.autoDecide, this.crystal::get);
      this.show(this.ssMine, this.afterSs::get);
      this.show(this.ssAnyone, this.afterSs::get);
      this.show(this.ssClass, this.afterSs::get);
      this.show(this.i4Class, this.afterI4::get);
   }

   public boolean leapsAfterI4() {
      return this.active() && this.afterI4.get();
   }

   public void leapAfterI4() {
      if (this.leapsAfterI4() && LeapsModule.I != null) {
         LeapsModule.I.request(LeapTarget.named(this.i4Class.get()), "fourth device done");
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer() && LeapsModule.I != null) {
         String raw = ChatFormatting.stripFormatting(event.getMessage());
         LocalPlayer self = Minecraft.getInstance().player;
         if (raw != null && self != null) {
            String message = raw.trim();
            this.onDoorOpened(message, self);
            if (this.afterSs.get()) {
               this.onDevice(message, self);
            }

            if (this.crystal.get()) {
               this.onCrystal(message, self);
            }
         }
      }
   }

   private void onCrystal(String message, LocalPlayer self) {
      Matcher line = CRYSTAL_LINE.matcher(message);
      if (line.find() && line.group(1).equalsIgnoreCase(self.getName().getString())) {
         if (LocationUtils.isCurrentArea(Island.DUNGEON) && LocationUtils.isFloor(7)) {
            LeapsModule.I.request(this.crystalTarget(self), "energy crystal picked up");
         } else {
            Logger.info("crystal leap skipped, cause=location area=" + LocationUtils.isCurrentArea(Island.DUNGEON) + " floor7=" + LocationUtils.isFloor(7));
         }
      }
   }

   private LeapTarget crystalTarget(LocalPlayer self) {
      if (this.autoDecide.get()) {
         List<Spot> spots = teammates(self);
         String north = nearestNorth(self.getX(), self.getZ(), spots);
         Logger.info("crystal leap auto decide, picked=" + north + " candidates=" + spots.size() + " fallback=" + this.crystalClass.get());
         if (north != null) {
            return LeapTarget.player(north);
         }
      }

      return LeapTarget.named(this.crystalClass.get());
   }

   private void onDevice(String message, LocalPlayer self) {
      Matcher line = DEVICE_LINE.matcher(message);
      if (line.find() && LocationUtils.isCurrentArea(Island.DUNGEON) && LocationUtils.isFloor(7) && simonSaysSection()) {
         String finisher = line.group(1);
         boolean mine = finisher.equalsIgnoreCase(self.getName().getString());
         if (this.ssAnyone.get() || mine && this.ssMine.get()) {
            Logger.info("ss leap, finisher=" + finisher + " mine=" + mine + " target=" + this.ssClass.get());
            TickTasks.schedule(1, this::leapAfterSs);
         } else {
            Logger.info("ss leap skipped, cause=not-yours finisher=" + finisher);
         }
      }
   }

   private void leapAfterSs() {
      if (this.active() && this.afterSs.get() && LeapsModule.I != null) {
         LeapsModule.I.request(LeapTarget.named(this.ssClass.get()), "simon says finished");
      }
   }

   static boolean simonSaysSection() {
      P3Sections$Section section = P3Sections.current();
      return section == P3Sections$Section.S1 || section == P3Sections$Section.S2 && P3Sections.startTicks() == PhaseTracker.ticks();
   }

   private void onDoorOpened(String message, LocalPlayer self) {
      if (this.doorLeap.get() && message.contains("opened a WITHER door!") && LocationUtils.isCurrentArea(Island.DUNGEON)) {
         Matcher line = DOOR_LINE.matcher(message);
         if (!line.find()) {
            Logger.info("door leap skipped, cause=unread-line line=\"" + message + "\"");
         } else {
            String opener = line.group(1);
            if (!opener.equalsIgnoreCase(self.getName().getString())) {
               BlockPos door = openWitherDoorNear(self);
               if (door != null) {
                  Logger.info("door leap skipped, cause=at-open-door door=" + door.getX() + "," + door.getZ() + " opener=" + opener);
               } else {
                  LeapsModule.I.request(LeapTarget.player(opener), "a wither door opened");
               }
            }
         }
      }
   }

   private static BlockPos openWitherDoorNear(LocalPlayer self) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && DungeonLayout.ready()) {
         for (DungeonLayout$Tile tile : DungeonLayout.tiles()) {
            if (tile.kind() == DungeonLayout$Kind.DOOR) {
               BlockPos door = openDoorAt(level, self, tile.worldX(), tile.worldZ());
               if (door != null) {
                  return door;
               }
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static BlockPos openDoorAt(ClientLevel level, LocalPlayer self, int x, int z) {
      BlockPos door = new BlockPos(x, 69, z);
      Vec3 centre = new Vec3(x + 0.5, 69.5, z + 0.5);
      if (self.position().distanceTo(centre) > 5.0) {
         return null;
      } else if (level.getBlockState(door).is(Blocks.COAL_BLOCK)) {
         return null;
      } else {
         ClipContext context = new ClipContext(self.getEyePosition(), centre, Block.COLLIDER, Fluid.NONE, self);
         return level.clip(context).getType() == Type.MISS ? door : null;
      }
   }

   private static List<Spot> teammates(LocalPlayer self) {
      List<Spot> out = new ArrayList();
      ClientLevel level = Minecraft.getInstance().level;
      if (level == null) {
         return out;
      } else {
         boolean roster = !DungeonTeam.members().isEmpty();

         for (AbstractClientPlayer other : level.players()) {
            if (other != self) {
               String name = other.getName().getString();
               if (!roster || DungeonTeam.byName(name) != null) {
                  out.add(new Spot(name, other.getX(), other.getZ()));
               }
            }
         }

         return out;
      }
   }

   static String nearestNorth(double x, double z, List<Spot> spots) {
      String best = null;
      double bestDistance = Double.MAX_VALUE;

      for (Spot spot : spots) {
         double dx = spot.x() - x;
         double dz = spot.z() - z;
         if (!(dz >= 0.0)) {
            double distance = dx * dx + dz * dz;
            if (distance < bestDistance) {
               bestDistance = distance;
               best = spot.name();
            }
         }
      }

      return best;
   }
}
