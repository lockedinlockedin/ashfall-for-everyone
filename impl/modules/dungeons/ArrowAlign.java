package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.mixin.AccessorMinecraft;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class ArrowAlign extends SubModule {
   public static ArrowAlign I;
   public static final String DEBUG = "arrowalign";
   private static final String AURA = "Aura";
   private static final String SINGLE = "Single Click";
   private final ModeSetting mode = this.register(
      new ModeSetting("Arrow Align Mode", "Aura", "Aura", "Single Click")
         .movedFrom("Arrow Align", "Mode")
         .label("Mode")
         .describe("Aura keeps working the whole device. Single does one arrow per press.")
   );
   private final NumberSetting clickDelay = this.register(
      new NumberSetting("Arrow Align Click delay", 0.0, 0.0, 3.0, 1.0)
         .movedFrom("Arrow Align", "Click delay")
         .label("Click delay")
         .describe("Ticks to wait between clicks. Zero clicks every tick.")
   );
   private final BooleanSetting inBlinks = this.register(
      new BooleanSetting("Arrow Align In blinks", false)
         .label("Click in blinks")
         .describe("Keeps turning the arrows while a blink is running, so you don't have to stop at the device.")
   );
   private final BooleanSetting dungeonsOnly = this.register(
      new BooleanSetting("Arrow Align Dungeons only", true)
         .movedFrom("Arrow Align", "Dungeons only")
         .label("Dungeons only")
         .describe("Only works in floor seven phase three.")
   );
   private static final BlockPos FRAME_GRID_CORNER = new BlockPos(-2, 120, 75);
   private static final Vec3 DEVICE_CENTER = new Vec3(0.0, 120.0, 77.0);
   public static final int[][] SOLUTIONS = new int[][]{
      {7, 7, -1, -1, -1, 1, -1, -1, -1, -1, 1, 3, 3, 3, 3, -1, -1, -1, -1, 1, -1, -1, -1, 7, 1},
      {-1, -1, 7, 7, 5, -1, 7, 1, -1, 5, -1, -1, -1, -1, -1, -1, 7, 5, -1, 1, -1, -1, 7, 7, 1},
      {7, 7, -1, -1, -1, 1, -1, -1, -1, -1, 1, 3, -1, 7, 5, -1, -1, -1, -1, 5, -1, -1, -1, 3, 3},
      {5, 3, 3, 3, -1, 5, -1, -1, -1, -1, 7, 7, -1, -1, -1, 1, -1, -1, -1, -1, 1, 3, 3, 3, -1},
      {5, 3, 3, 3, 3, 5, -1, -1, -1, 1, 7, 7, -1, -1, 1, -1, -1, -1, -1, 1, -1, 7, 7, 7, 1},
      {7, 7, 7, 7, -1, 1, -1, -1, -1, -1, 1, 3, 3, 3, 3, -1, -1, -1, -1, 1, -1, 7, 7, 7, 1},
      {-1, -1, -1, -1, -1, 1, -1, 1, -1, 1, 1, -1, 1, -1, 1, 1, -1, 1, -1, 1, -1, -1, -1, -1, -1},
      {-1, -1, -1, -1, -1, 1, 3, 3, 3, 3, -1, -1, -1, -1, 1, 7, 7, 7, 7, 1, -1, -1, -1, -1, -1},
      {-1, -1, -1, -1, -1, -1, 1, -1, 1, -1, 7, 1, 7, 1, 3, 1, -1, 1, -1, 1, -1, -1, -1, -1, -1}
   };
   private static final long PREDICTION_MS = 1000L;
   private final List<Integer> clickedFrames = new ArrayList();
   private int ticksSinceLastClick;
   private boolean atDeviceCached;
   private final Map<Integer, Integer> clicksRemaining = new HashMap();
   private List<Integer> frameRotations;
   private int[] targetSolution;
   private final Map<Integer, Long> recentClicks = new HashMap();

   public ArrowAlign() {
      super("Arrow Align", true);
      this.toggle().movedFrom("Arrow Align", "enabled");
      I = this;
      this.show(this.clickDelay, () -> this.mode.is("Aura"));
      this.clickDelay.revealedBy(this.mode);
      UseEntityCallback.EVENT.register((UseEntityCallback)(player, level, hand, entity, hit) -> {
         if (this.active()) {
            this.onEntityInteract(entity);
         }

         return InteractionResult.PASS;
      });
   }

   @Override
   protected void onDisable() {
      this.reset();
   }

   private boolean phaseThree(LocalPlayer player) {
      double y = player.getY();
      return !this.dungeonsOnly.get() ? y > 100.0 && y <= 155.0 : LocationUtils.isFloor(7) && LocationUtils.inDungeonBoss() && y > 100.0 && y <= 155.0;
   }

   private static boolean atDevice(LocalPlayer player) {
      Vec3 pos = player.position();
      return pos.distanceToSqr(DEVICE_CENTER) < 25.0
         ? true
         : pos.y >= 116.0 && pos.y <= 119.0 && pos.x >= -2.0 && pos.x <= 2.0 && pos.z >= 78.0 && pos.z <= 81.0;
   }

   private static BlockPos framePosition(int index) {
      return FRAME_GRID_CORNER.offset(0, index % 5, index / 5);
   }

   private static int frameIndex(ItemFrame frame) {
      BlockPos pos = frame.blockPosition();
      if (pos.getX() != FRAME_GRID_CORNER.getX()) {
         return -1;
      } else {
         int index = pos.getY() - FRAME_GRID_CORNER.getY() + (pos.getZ() - FRAME_GRID_CORNER.getZ()) * 5;
         return index >= 0 && index < 25 ? index : -1;
      }
   }

   private static int clicksNeeded(int current, int target) {
      return (8 - current + target) % 8;
   }

   private static boolean holdsArrow(ItemFrame frame) {
      return frame.getItem().getItem() == Items.ARROW;
   }

   private static List<ItemFrame> arrowFrames(ClientLevel level) {
      List<ItemFrame> frames = new ArrayList();

      for (Entity entity : level.entitiesForRendering()) {
         if (entity instanceof ItemFrame frame && holdsArrow(frame)) {
            frames.add(frame);
         }
      }

      return frames;
   }

   private List<Integer> readFrames(ClientLevel level) {
      List<Integer> rotations = new ArrayList(25);
      List<ItemFrame> frames = level == null ? List.of() : arrowFrames(level);
      if (frames.isEmpty()) {
         for (int i = 0; i < 25; i++) {
            rotations.add(-1);
         }

         return rotations;
      } else {
         long now = System.currentTimeMillis();

         for (int index = 0; index < 25; index++) {
            Long clickedAt = (Long)this.recentClicks.get(index);
            boolean predicted = clickedAt != null && now - clickedAt < 1000L;
            if (predicted && this.frameRotations != null) {
               rotations.add((Integer)this.frameRotations.get(index));
            } else {
               BlockPos cell = framePosition(index);
               ItemFrame found = null;

               for (ItemFrame frame : frames) {
                  if (frame.blockPosition().equals(cell)) {
                     found = frame;
                     break;
                  }
               }

               rotations.add(found != null ? found.getRotation() : -1);
            }
         }

         return rotations;
      }
   }

   private void updateSolver(ClientLevel level) {
      this.clicksRemaining.clear();
      this.frameRotations = this.readFrames(level);
      List<Integer> rotations = this.frameRotations;

      for (int[] solution : SOLUTIONS) {
         boolean matches = true;

         for (int i = 0; i < solution.length; i++) {
            boolean bothPresent = solution[i] != -1 && (Integer)rotations.get(i) != -1;
            if (!bothPresent && solution[i] != (Integer)rotations.get(i)) {
               matches = false;
               break;
            }
         }

         if (matches) {
            this.targetSolution = solution;

            for (int ix = 0; ix < solution.length; ix++) {
               int clicks = clicksNeeded((Integer)rotations.get(ix), solution[ix]);
               if (clicks != 0) {
                  this.clicksRemaining.put(ix, clicks);
               }
            }

            return;
         }
      }
   }

   @EventHandler
   private void onWorldLoad(WorldEvent$Load event) {
      this.reset();
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      ClientLevel level = minecraft.level;
      if (player != null && level != null) {
         if (!this.phaseThree(player)) {
            this.atDeviceCached = false;
         } else {
            this.atDeviceCached = atDevice(player);
            if (!this.atDeviceCached) {
               if (!this.clickedFrames.isEmpty()) {
                  this.clickedFrames.clear();
               }
            } else if (this.mode.is("Aura")) {
               this.updateSolver(level);
               double delay = this.clickDelay.get();
               if (!(delay > 0.0) || !(++this.ticksSinceLastClick < delay)) {
                  Vec3 eye = player.getEyePosition(1.0F);

                  for (ItemFrame frame : arrowFrames(level)) {
                     if (!this.clickedFrames.contains(frame.getId()) && !(eye.distanceTo(frame.position()) > 4.5)) {
                        int index = frameIndex(frame);
                        if (index != -1) {
                           Integer left = (Integer)this.clicksRemaining.get(index);
                           if (left != null && left > 0) {
                              if (minecraft.getConnection() == null) {
                                 return;
                              }

                              if (interact(minecraft, player, frame)) {
                                 for (int i = 1; i < left; i++) {
                                    interact(minecraft, player, frame);
                                 }

                                 this.clickedFrames.add(frame.getId());
                                 this.recentClicks.put(index, System.currentTimeMillis());
                                 if (this.frameRotations != null) {
                                    List<Integer> predicted = new ArrayList(this.frameRotations);
                                    predicted.set(index, ((Integer)predicted.get(index) + left) % 8);
                                    this.frameRotations = predicted;
                                 }

                                 this.clicksRemaining.remove(index);
                                 this.ticksSinceLastClick = 0;
                                 Debug.log("arrowalign", "aura: frame " + index + " x" + left);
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

   public static boolean clickWhatIsInReach() {
      ArrowAlign solver = I;
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      ClientLevel level = minecraft.level;
      if (solver != null && solver.active() && solver.inBlinks.get() && player != null && level != null && minecraft.getConnection() != null) {
         if (solver.phaseThree(player) && atDevice(player)) {
            solver.updateSolver(level);
            Vec3 eye = player.getEyePosition(1.0F);

            for (ItemFrame frame : arrowFrames(level)) {
               if (!(eye.distanceTo(frame.position()) > 4.5)) {
                  int index = frameIndex(frame);
                  if (index != -1) {
                     Integer left = (Integer)solver.clicksRemaining.get(index);
                     if (left != null && left > 0 && interact(minecraft, player, frame)) {
                        solver.recentClicks.put(index, System.currentTimeMillis());
                        if (solver.frameRotations != null) {
                           List<Integer> predicted = new ArrayList(solver.frameRotations);
                           predicted.set(index, ((Integer)predicted.get(index) + 1) % 8);
                           solver.frameRotations = predicted;
                        }

                        if (left == 1) {
                           solver.clickedFrames.add(frame.getId());
                        }

                        Debug.log("arrowalign", "blink: frame " + index + " +1, " + (left - 1) + " left");
                        return true;
                     }
                  }
               }
            }

            return false;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private void onEntityInteract(Entity entity) {
      if (this.mode.is("Single Click") && this.atDeviceCached) {
         if (entity instanceof ItemFrame frame && holdsArrow(frame)) {
            int index = frameIndex(frame);
            if (index != -1) {
               long now = System.currentTimeMillis();
               Long stamp = (Long)this.recentClicks.get(index);
               if (stamp == null || now - stamp >= 1000L) {
                  this.recentClicks.put(index, now);
                  Minecraft minecraft = Minecraft.getInstance();
                  this.updateSolver(minecraft.level);
                  Integer total = (Integer)this.clicksRemaining.get(index);
                  if (total != null) {
                     int left = total - 1;

                     for (int i = 0; i < left; i++) {
                        ((AccessorMinecraft)minecraft).ashfall$startUseItem();
                     }

                     this.recentClicks.put(index, System.currentTimeMillis());
                     if (this.frameRotations != null) {
                        List<Integer> predicted = new ArrayList(this.frameRotations);
                        predicted.set(index, ((Integer)predicted.get(index) + total) % 8);
                        this.frameRotations = predicted;
                     }

                     this.clicksRemaining.remove(index);
                     this.clickedFrames.add(frame.getId());
                     Debug.log("arrowalign", "single: frame " + index + " +" + left);
                  }
               }
            }
         }
      }
   }

   private static boolean interact(Minecraft minecraft, LocalPlayer player, ItemFrame frame) {
      Vec3 sentEye = SilentAim.sentEye(player);
      AABB reach = frame.getBoundingBox().inflate(frame.getBbWidth());
      double distance = reach.contains(sentEye) ? 0.0 : RotationUtils.closestPoint(reach, sentEye).distanceTo(sentEye);
      if (distance >= 4.0) {
         return false;
      } else {
         AABB box = frame.getBoundingBox();
         Vec3 hit = (Vec3)box.clip(player.getEyePosition(), box.getCenter()).orElse(null);
         if (hit != null && minecraft.gameMode != null) {
            minecraft.gameMode.interact(player, frame, new EntityHitResult(frame, hit), InteractionHand.MAIN_HAND);
            return true;
         } else {
            return false;
         }
      }
   }

   public int[] targetSolution() {
      return this.targetSolution;
   }

   private void reset() {
      this.clickedFrames.clear();
      this.ticksSinceLastClick = 0;
      this.atDeviceCached = false;
      this.clicksRemaining.clear();
      this.frameRotations = null;
      this.targetSolution = null;
      this.recentClicks.clear();
   }
}
