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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class AutoBedDefendModule extends Module {
   public static AutoBedDefendModule I;
   private static final int STALL_TICKS = 60;
   private static final int MAX_REFUSALS = 3;
   private static final int SEARCH = 5;
   private final KeybindSetting key = this.register(
      new KeybindSetting("Defend Key", -1).describe("The key that covers the nearest bed in blocks. Press it again while it is building to stop.")
   );
   public final NumberSetting layers = this.register(
      new NumberSetting("Layers", 1.0, 1.0, 3.0, 1.0)
         .describe("How many layers of blocks go round the bed. One is eight blocks; each layer after it is a bigger shell over the last.")
   );
   public final BooleanSetting debugLog = this.register(
      new BooleanSetting("Debug Log", false).devOnly().describe("Writes a line to the log for every block it puts down.")
   );
   private boolean keyHeld;
   private boolean building;
   private long lastProgress;
   private final List<BlockPos> bed = new ArrayList();
   private final List<BlockPos> cells = new ArrayList();
   private int placed;
   private final Map<BlockPos, Integer> refusals = new HashMap();
   private boolean ownsCrouch;
   private BlockPos asked;
   private Target armed;

   public AutoBedDefendModule() {
      super("Auto Bed Defend", "Covers the nearest bed in blocks when you press its key", Category.MISC, -1);
      I = this;
      this.tag("bed wars");
   }

   @Override
   protected void onEnable() {
      this.stop();
      this.keyHeld = false;
      if (!this.key.isBound() && !AshFallClient.config.isLoading()) {
         Chat.warn("Auto Bed Defend: bind a key to Defend Key in its settings, and it will cover the nearest bed when you press it.");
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

   public void defend() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      Level level = minecraft.level;
      if (self != null && level != null) {
         this.stop();
         BlockPos found = nearestBed(level, self);
         if (found == null) {
            Chat.warn("Auto Bed Defend: there is no bed near you.");
         } else {
            this.bed.add(found);
            this.bed.add(found.relative(BedBlock.getConnectedDirection(level.getBlockState(found))));
            int depth = (int)Math.round(this.layers.get());
            int bedY = found.getY();
            int minX = Math.min(((BlockPos)this.bed.get(0)).getX(), ((BlockPos)this.bed.get(1)).getX()) - depth;
            int maxX = Math.max(((BlockPos)this.bed.get(0)).getX(), ((BlockPos)this.bed.get(1)).getX()) + depth;
            int minZ = Math.min(((BlockPos)this.bed.get(0)).getZ(), ((BlockPos)this.bed.get(1)).getZ()) - depth;
            int maxZ = Math.max(((BlockPos)this.bed.get(0)).getZ(), ((BlockPos)this.bed.get(1)).getZ()) + depth;

            for (int layer = 1; layer <= depth; layer++) {
               for (int y = bedY; y <= bedY + layer; y++) {
                  for (int x = minX; x <= maxX; x++) {
                     for (int z = minZ; z <= maxZ; z++) {
                        BlockPos cell = new BlockPos(x, y, z);
                        if (this.stepsFromBed(cell) == layer) {
                           this.cells.add(cell);
                        }
                     }
                  }
               }
            }

            this.building = true;
            this.lastProgress = level.getGameTime();
            Logger.info("auto bed defend: started, bed=" + found.toShortString() + " cells=" + this.cells.size() + " layers=" + depth);
         }
      }
   }

   private static BlockPos nearestBed(Level level, LocalPlayer self) {
      Vec3 eye = self.getEyePosition();
      BlockPos feet = self.blockPosition();
      BlockPos best = null;
      double bestDistance = Double.MAX_VALUE;

      for (BlockPos at : BlockPos.betweenClosed(feet.offset(-5, -5, -5), feet.offset(5, 5, 5))) {
         if (level.getBlockState(at).getBlock() instanceof BedBlock) {
            double distance = eye.distanceToSqr(Vec3.atCenterOf(at));
            if (distance < bestDistance) {
               bestDistance = distance;
               best = at.immutable();
            }
         }
      }

      return best;
   }

   private int stepsFromBed(BlockPos cell) {
      int fewest = Integer.MAX_VALUE;

      for (BlockPos half : this.bed) {
         fewest = Math.min(fewest, cell.distManhattan(half));
      }

      return fewest;
   }

   private void stop() {
      this.building = false;
      this.bed.clear();
      this.cells.clear();
      this.refusals.clear();
      this.placed = 0;
      this.asked = null;
      this.armed = null;
      SilentAim.release(this);
      this.releaseCrouch(Minecraft.getInstance());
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
               Logger.info("auto bed defend: stopped on a second press after " + this.placed + " block(s)");
               this.stop();
            } else {
               this.defend();
            }
         }

         this.keyHeld = down;
         if (this.building) {
            if (minecraft.screen == null || minecraft.screen instanceof ChatScreen) {
               if (!(level.getBlockState((BlockPos)this.bed.get(0)).getBlock() instanceof BedBlock)) {
                  Logger.info("auto bed defend: stopped, the bed is gone after " + this.placed + " block(s)");
                  this.stop();
               } else {
                  Vec3 eye = SilentAim.sentEye(self);
                  List<BlockPos> wanted = new ArrayList();
                  int underFoot = 0;
                  AABB body = self.getBoundingBox().deflate(1.0E-7);

                  for (BlockPos cell : this.cells) {
                     if (this.wanted(level, cell)) {
                        wanted.add(cell);
                        if (body.intersects(new AABB(cell))) {
                           underFoot++;
                        }
                     }
                  }

                  wanted.sort((a, b) -> {
                     int byLayer = Integer.compare(this.stepsFromBed(a), this.stepsFromBed(b));
                     return byLayer != 0 ? byLayer : Double.compare(eye.distanceToSqr(Vec3.atCenterOf(b)), eye.distanceToSqr(Vec3.atCenterOf(a)));
                  });
                  if (wanted.isEmpty()) {
                     Logger.info("auto bed defend: done, " + this.placed + " block(s)");
                     this.stop();
                  } else if (underFoot == wanted.size()) {
                     Chat.send("Auto Bed Defend: done, except where you are standing.");
                     this.stop();
                  } else {
                     long now = level.getGameTime();
                     if (now - this.lastProgress >= 60L) {
                        Chat.send(
                           this.placed == 0
                              ? "Auto Bed Defend: could not reach the bed from here."
                              : "Auto Bed Defend: "
                                 + wanted.size()
                                 + (wanted.size() == 1 ? " block" : " blocks")
                                 + " out of reach from here. Press it again from the other side of the bed."
                        );
                        this.stop();
                     } else {
                        int slot = Placements.blockSlot(self);
                        if (slot < 0) {
                           Chat.warn("Auto Bed Defend: you have no blocks in your hotbar.");
                           this.stop();
                        } else if (this.asked == null && !BlockInteraction.active() && !self.isUsingItem() && !Digs.sameTick() && SilentSwap.free()) {
                           double reach = HitVectors.interactionRange(self);
                           if (this.armed != null) {
                              Target hold = this.armed;
                              this.armed = null;
                              if (this.wanted(level, hold.cell()) && Placements.ready(level, self, eye, hold, reach)) {
                                 if (!this.claim(self, hold)) {
                                    return;
                                 }

                                 this.asked = hold.cell();
                                 if (!SilentSwap.useSlot(slot, "auto bed defend", () -> this.click(hold), () -> this.asked = null)) {
                                    this.asked = null;
                                    SilentAim.release(this);
                                 }

                                 return;
                              }

                              Logger.debug("auto bed defend: " + hold.cell().toShortString() + " was not still clickable, choosing again");
                           }

                           for (BlockPos cellx : wanted) {
                              Target target = Placements.support(level, self, eye, cellx, reach, true);
                              if (target != null) {
                                 if (target.sneak() && !crouched(self)) {
                                    this.crouch(minecraft);
                                    return;
                                 }

                                 if (!this.claim(self, target)) {
                                    return;
                                 }

                                 this.armed = target;
                                 return;
                              }
                           }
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
   }

   private boolean wanted(Level level, BlockPos cell) {
      return Placements.open(level, cell) && (Integer)this.refusals.getOrDefault(cell, 0) < 3;
   }

   private boolean claim(LocalPlayer self, Target target) {
      return SilentAim.set(RotationUtils.continuous(self, target.yaw()), target.pitch(), this);
   }

   private static boolean crouched(LocalPlayer self) {
      return self.isShiftKeyDown() && self.isCrouching();
   }

   private void crouch(Minecraft minecraft) {
      if (!minecraft.options.keyShift.isDown()) {
         minecraft.options.keyShift.setDown(true);
         this.ownsCrouch = true;
         Logger.debug("auto bed defend: crouching for the top of the bed");
      }
   }

   private void releaseCrouch(Minecraft minecraft) {
      if (this.ownsCrouch) {
         this.ownsCrouch = false;
         if (minecraft.options != null) {
            if ((Boolean)minecraft.options.toggleCrouch().get()) {
               if (minecraft.options.keyShift.isDown()) {
                  minecraft.options.keyShift.setDown(true);
               }
            } else {
               KeyState.restore(minecraft, minecraft.options.keyShift, false);
            }
         }
      }
   }

   private void click(Target target) {
      this.asked = null;
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      Level level = minecraft.level;
      if (this.isEnabled() && this.building && self != null && level != null && minecraft.gameMode != null) {
         Vec3 eye = SilentAim.sentEye(self);
         if (Placements.open(level, target.cell())
            && (target.sneak() ? crouched(self) : Placements.holds(level, target.support()))
            && Placements.outside(eye, target.support(), target.face())
            && !(HitVectors.cubeReach(eye, target.support()) > HitVectors.interactionRange(self))) {
            if (!Placements.click(minecraft, self, target)) {
               this.refuse(target.cell(), "vanilla's own pick saw something else than " + target.support().toShortString() + " " + target.face());
            } else if (Placements.open(level, target.cell())) {
               this.refuse(target.cell(), "the click left the cell empty, held=" + self.getMainHandItem().getItem().getDescriptionId());
            } else {
               this.placed++;
               this.lastProgress = level.getGameTime();
               if (this.debugLog.get()) {
                  Logger.info(
                     "auto bed defend: placed "
                        + target.cell().toShortString()
                        + " against "
                        + target.support().toShortString()
                        + " "
                        + target.face()
                        + (target.sneak() ? " crouched" : "")
                  );
               }
            }
         }
      }
   }

   private void refuse(BlockPos cell, String why) {
      int count = (Integer)this.refusals.merge(cell, 1, Integer::sum);
      Logger.info("auto bed defend: " + cell.toShortString() + " refused (" + count + "/3), " + why);
   }
}
