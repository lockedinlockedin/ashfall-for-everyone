package com.notmeower.client.impl.modules.misc;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.utils.BlockInteraction;
import com.notmeower.client.impl.utils.Digs;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.KeyState;
import com.notmeower.client.impl.utils.Placements;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.impl.utils.Placements.Target;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Plane;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class AutoBoxInModule extends Module {
   public static AutoBoxInModule I;
   private static final int GIVE_UP_TICKS = 100;
   private static final int MAX_REFUSALS = 3;
   private static final double FACE_MARGIN = 0.2;
   private static final int FACE_GRID = 3;
   private final KeybindSetting key = this.register(
      new KeybindSetting("Box In Key", -1).describe("The key that walls you in where you stand. Press it again while it is building to stop.")
   );
   public final NumberSetting height = this.register(
      new NumberSetting("Wall Height", 2.0, 1.0, 2.0, 1.0).describe("How many blocks high the wall round you is. At 2 it reaches over your head.")
   );
   public final BooleanSetting roof = this.register(
      new BooleanSetting("Roof", true)
         .describe(
            "Puts a block over your head as well. It hops once to get a block up on the wall first, since that is the only thing there is to build the roof against."
         )
   );
   public final BooleanSetting floor = this.register(
      new BooleanSetting("Floor", true).describe("Fills the cell under your feet when you are standing over a gap.")
   );
   public final BooleanSetting debugLog = this.register(
      new BooleanSetting("Debug Log", false).devOnly().describe("Writes a line to the log for every block it puts down.")
   );
   private boolean keyHeld;
   private boolean building;
   private long startedAt;
   private final List<BlockPos> footprint = new ArrayList();
   private final List<BlockPos> ring = new ArrayList();
   private int baseY;
   private int placed;
   private final Map<BlockPos, Integer> refusals = new HashMap();
   private boolean hopping;
   private BlockPos asked;
   private Target armed;
   private Target sent;
   private Vec3 sentFrom;

   public AutoBoxInModule() {
      super("Auto Box In", "Walls you in where you stand when you press its key", Category.MISC, -1);
      I = this;
      this.tag("bed wars", "sky wars");
   }

   @Override
   protected void onEnable() {
      this.stop();
      this.keyHeld = false;
      if (!this.key.isBound() && !AshFallClient.config.isLoading()) {
         Chat.warn("Auto Box In: bind a key to Box In Key in its settings, and it will wall you in when you press it.");
      }
   }

   @Override
   protected void onDisable() {
      this.stop();
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.stop();
   }

   public boolean building() {
      return this.building;
   }

   public int placed() {
      return this.placed;
   }

   public void boxIn() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null) {
         this.stop();
         AABB body = self.getBoundingBox();
         this.baseY = Mth.floor(body.minY + 1.0E-4);

         for (int x = Mth.floor(body.minX + 1.0E-4); x <= Mth.floor(body.maxX - 1.0E-4); x++) {
            for (int z = Mth.floor(body.minZ + 1.0E-4); z <= Mth.floor(body.maxZ - 1.0E-4); z++) {
               this.footprint.add(new BlockPos(x, this.baseY, z));
            }
         }

         for (BlockPos cell : this.footprint) {
            for (Direction towards : Plane.HORIZONTAL) {
               BlockPos beside = cell.relative(towards);
               if (!this.footprint.contains(beside) && !this.ring.contains(beside)) {
                  this.ring.add(beside);
               }
            }
         }

         Vec3 facing = self.getLookAngle();
         this.ring.sort((a, b) -> Double.compare(this.towards(b, facing), this.towards(a, facing)));
         this.building = true;
         this.startedAt = minecraft.level.getGameTime();
         Logger.info("auto box in: started, footprint=" + this.footprint.size() + " ring=" + this.ring.size() + " y=" + this.baseY);
      }
   }

   private double towards(BlockPos cell, Vec3 facing) {
      double x = 0.0;
      double z = 0.0;

      for (BlockPos in : this.footprint) {
         x += in.getX() + 0.5;
         z += in.getZ() + 0.5;
      }

      x /= this.footprint.size();
      z /= this.footprint.size();
      double dx = cell.getX() + 0.5 - x;
      double dz = cell.getZ() + 0.5 - z;
      double length = Math.sqrt(dx * dx + dz * dz);
      return length < 1.0E-6 ? 0.0 : (dx * facing.x + dz * facing.z) / length;
   }

   private void stop() {
      this.building = false;
      this.footprint.clear();
      this.ring.clear();
      this.refusals.clear();
      this.placed = 0;
      this.asked = null;
      this.armed = null;
      this.sent = null;
      SilentAim.release(this);
      Minecraft minecraft = Minecraft.getInstance();
      if (this.hopping) {
         this.hopping = false;
         if (minecraft.options != null) {
            KeyState.restore(minecraft, minecraft.options.keyJump, false);
         }
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      Level level = minecraft.level;
      if (self != null && level != null && minecraft.gameMode != null) {
         boolean down = minecraft.screen == null && this.key.isDown(minecraft);
         if (down && !this.keyHeld) {
            if (this.building) {
               Logger.info("auto box in: stopped on a second press after " + this.placed + " block(s)");
               this.stop();
            } else {
               this.boxIn();
            }
         }

         this.keyHeld = down;
         if (this.sent != null) {
            if (this.debugLog.get()) {
               float yaw = ((AccessorLocalPlayer)self).ashfall$lastSentYRot();
               float pitch = ((AccessorLocalPlayer)self).ashfall$lastSentXRot();
               Logger.info(
                  "auto box in: sent cell="
                     + this.sent.cell().toShortString()
                     + " support="
                     + this.sent.support().toShortString()
                     + " "
                     + this.sent.face()
                     + String.format(Locale.ROOT, " planned=%.2f/%.2f sent=%.2f/%.2f", this.sent.yaw(), this.sent.pitch(), yaw, pitch)
                     + " rayHitsSupport="
                     + HitVectors.rayReaches(this.sentFrom, yaw, pitch, this.sent.support(), HitVectors.interactionRange(self))
                     + " filled="
                     + !Placements.open(level, this.sent.cell())
               );
            }

            this.sent = null;
         }

         if (this.building) {
            if (minecraft.screen == null || minecraft.screen instanceof ChatScreen) {
               if (!this.inBox(self)) {
                  Logger.info("auto box in: stopped, the player left the box after " + this.placed + " block(s)");
                  this.stop();
               } else {
                  long now = level.getGameTime();
                  Vec3 eye = SilentAim.sentEye(self);
                  double reach = HitVectors.interactionRange(self);
                  List<BlockPos> wanted = this.plan(level);
                  if (wanted.isEmpty()) {
                     Logger.info("auto box in: done, " + this.placed + " block(s) in " + (now - this.startedAt) + " t");
                     this.stop();
                  } else if (now - this.startedAt >= 100L) {
                     Chat.send(
                        this.placed == 0
                           ? "Auto Box In: there was nothing here to build against."
                           : "Auto Box In: could not close the box, " + wanted.size() + (wanted.size() == 1 ? " side left open." : " sides left open.")
                     );
                     this.stop();
                  } else {
                     int slot = Placements.blockSlot(self);
                     if (slot < 0) {
                        Chat.warn("Auto Box In: you have no blocks in your hotbar.");
                        this.stop();
                     } else if (this.asked == null && !BlockInteraction.active() && !self.isUsingItem() && !Digs.sameTick() && SilentSwap.free()) {
                        if (this.armed != null) {
                           Target hold = this.armed;
                           this.armed = null;
                           if (this.wanted(level, hold.cell()) && Placements.ready(level, self, eye, hold, reach)) {
                              if (!this.claim(self, hold)) {
                                 return;
                              }

                              this.asked = hold.cell();
                              if (!SilentSwap.useSlot(slot, "auto box in", () -> this.click(hold), () -> this.asked = null)) {
                                 this.asked = null;
                                 SilentAim.release(this);
                              }

                              return;
                           }

                           Logger.debug("auto box in: " + hold.cell().toShortString() + " was not still clickable, choosing again");
                        }

                        for (BlockPos cell : wanted) {
                           Target target = Placements.support(level, self, eye, cell, reach, false);
                           if (target != null) {
                              if (!this.claim(self, target)) {
                                 return;
                              }

                              this.armed = target;
                              return;
                           }
                        }

                        if (this.roof.get() && self.onGround() && !this.hopping && this.overHead(wanted)) {
                           this.hopping = true;
                           minecraft.options.keyJump.setDown(true);
                           Logger.info("auto box in: hopping for the roof");
                        }
                     }
                  }
               }
            }
         }
      }
   }

   @EventHandler
   private void onTickEnd(ClientTickEvent event) {
      SilentAim.release(this);
      Minecraft minecraft = Minecraft.getInstance();
      if (this.hopping && minecraft.options != null) {
         this.hopping = false;
         KeyState.restore(minecraft, minecraft.options.keyJump, false);
      }
   }

   private boolean inBox(LocalPlayer self) {
      AABB body = self.getBoundingBox();
      if (Mth.floor(body.minY + 1.0E-4) >= this.baseY && Mth.floor(body.minY + 1.0E-4) <= this.baseY + 1) {
         for (int x = Mth.floor(body.minX + 1.0E-4); x <= Mth.floor(body.maxX - 1.0E-4); x++) {
            for (int z = Mth.floor(body.minZ + 1.0E-4); z <= Mth.floor(body.maxZ - 1.0E-4); z++) {
               if (!this.footprint.contains(new BlockPos(x, this.baseY, z))) {
                  return false;
               }
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private List<BlockPos> plan(Level level) {
      List<BlockPos> wanted = new ArrayList();
      if (this.floor.get()) {
         for (BlockPos cell : this.footprint) {
            this.add(wanted, level, cell.below());
         }
      }

      int layers = (int)Math.round(this.height.get());

      for (int layer = 0; layer < layers; layer++) {
         for (BlockPos cell : this.ring) {
            this.add(wanted, level, cell.above(layer));
         }
      }

      if (this.roof.get()) {
         for (BlockPos cell : this.footprint) {
            BlockPos over = cell.above(2);
            if (this.wanted(level, over)) {
               if (!Placements.clickable(level, over)) {
                  this.parapetCells(level, over, wanted);
               }

               wanted.add(over);
            }
         }
      }

      return wanted;
   }

   private void add(List<BlockPos> wanted, Level level, BlockPos cell) {
      if (this.wanted(level, cell)) {
         wanted.add(cell);
      }
   }

   private boolean wanted(Level level, BlockPos cell) {
      return Placements.open(level, cell) && (Integer)this.refusals.getOrDefault(cell, 0) < 3;
   }

   private void parapetCells(Level level, BlockPos roofCell, List<BlockPos> wanted) {
      BlockPos best = null;
      int fewest = Integer.MAX_VALUE;

      for (Direction towards : Plane.HORIZONTAL) {
         BlockPos top = roofCell.relative(towards);
         if (!this.footprint.contains(new BlockPos(top.getX(), this.baseY, top.getZ()))
            && Placements.holds(level, new BlockPos(top.getX(), this.baseY - 1, top.getZ()))) {
            int holes = 0;
            boolean usable = true;

            for (int y = this.baseY; y <= this.baseY + 2; y++) {
               BlockPos at = new BlockPos(top.getX(), y, top.getZ());
               if (!Placements.holds(level, at)) {
                  if (!this.wanted(level, at)) {
                     usable = false;
                     break;
                  }

                  holes++;
               }
            }

            if (usable && holes < fewest) {
               fewest = holes;
               best = top;
            }
         }
      }

      if (best != null) {
         for (int yx = this.baseY; yx <= this.baseY + 2; yx++) {
            BlockPos at = new BlockPos(best.getX(), yx, best.getZ());
            if (!Placements.holds(level, at)) {
               wanted.add(at);
            }
         }
      }
   }

   private boolean claim(LocalPlayer self, Target target) {
      return SilentAim.set(RotationUtils.continuous(self, target.yaw()), target.pitch(), this);
   }

   private void click(Target target) {
      this.asked = null;
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      Level level = minecraft.level;
      if (this.isEnabled() && this.building && self != null && level != null && minecraft.gameMode != null) {
         Vec3 eye = SilentAim.sentEye(self);
         if (Placements.open(level, target.cell())
            && Placements.holds(level, target.support())
            && Placements.outside(eye, target.support(), target.face())
            && !(HitVectors.cubeReach(eye, target.support()) > HitVectors.interactionRange(self))) {
            if (!Placements.click(minecraft, self, target)) {
               this.refuse(target.cell(), "vanilla's own pick saw something else than " + target.support().toShortString() + " " + target.face());
            } else if (Placements.open(level, target.cell())) {
               this.refuse(target.cell(), "the click left the cell empty, held=" + self.getMainHandItem().getItem().getDescriptionId());
            } else {
               this.placed++;
               this.sent = target;
               this.sentFrom = eye;
               Logger.debug("auto box in: placed " + target.cell().toShortString() + " against " + target.support().toShortString() + " " + target.face());
            }
         }
      }
   }

   private void refuse(BlockPos cell, String why) {
      int count = (Integer)this.refusals.merge(cell, 1, Integer::sum);
      Logger.info("auto box in: " + cell.toShortString() + " refused (" + count + "/3), " + why);
   }

   private boolean overHead(List<BlockPos> wanted) {
      for (BlockPos cell : wanted) {
         if (cell.getY() < this.baseY + 2) {
            return false;
         }
      }

      return !wanted.isEmpty();
   }
}
