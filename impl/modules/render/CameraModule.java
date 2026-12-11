package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.utils.Freecam;
import com.notmeower.client.impl.utils.Freelook;
import com.notmeower.client.impl.utils.Secrets;
import com.notmeower.client.impl.utils.SeeThroughBlocks;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class CameraModule extends Module {
   public static CameraModule I;
   private NumberSetting distance = this.register(
      new NumberSetting("Distance", 4.0, 0.5, 16.0, 0.5, "b").describe("How far back the third-person camera sits. Normal is four blocks.")
   );
   private BooleanSetting scrollDistance = this.register(
      new BooleanSetting("Scroll Distance", false)
         .describe("In third person, the scroll wheel moves the camera nearer or further instead of changing your hotbar slot.")
   );
   private int saveIn;
   private BooleanSetting smooth = this.register(new BooleanSetting("Smooth Camera", false).describe("Smoothly slides the camera out to third person."));
   private NumberSetting amount = this.register(
      new NumberSetting("Smooth Amount", 50.0, 1.0, 95.0, 1.0, "%").describe("How long that slide takes. More is slower.")
   );
   private BooleanSetting clip = this.register(new BooleanSetting("Clip Through Blocks", false).describe("Lets the camera go through walls."));
   private BooleanSetting hideBlocks = this.register(
      new BooleanSetting("Hide Third Person Blocks", false)
         .describe("In third person, hides the blocks between the camera and you, so walls never block your view of yourself.")
   );
   private static final double RADIUS = 3.0;
   private BooleanSetting noFront = this.register(
      new BooleanSetting("No Front View", false).describe("Skips the front view that looks at your own face when you press F5.")
   );
   private float shown;
   private boolean started;
   private long lastNanos;
   private static final double ZOOM_RATE = 14.0;
   private double zoomShown = Double.NaN;
   private long zoomNanos;

   public CameraModule() {
      super("Camera", "Custom third person distance, zoom out animation, no front view and allows clipping through blocks", Category.RENDER, -1, false, true);
      I = this;
      this.amount.visibleWhen(this.smooth::get).revealedBy(this.smooth);
   }

   public static float distance(float wanted) {
      CameraModule module = I;
      if (module != null && module.isEnabled()) {
         double target = module.distance.get();
         long now = System.nanoTime();
         if (Double.isNaN(module.zoomShown)) {
            module.zoomShown = target;
         } else {
            double elapsed = Math.min((now - module.zoomNanos) / 1.0E9, 0.25);
            module.zoomShown = module.zoomShown + (target - module.zoomShown) * (1.0 - Math.exp(-14.0 * elapsed));
            if (Math.abs(target - module.zoomShown) < 0.001) {
               module.zoomShown = target;
            }
         }

         module.zoomNanos = now;
         return (float)module.zoomShown;
      } else {
         return wanted;
      }
   }

   public static boolean clipThroughBlocks() {
      return I != null && I.isEnabled() && (I.clip.get() || I.hideBlocks.get());
   }

   public static boolean scroll(double notches) {
      CameraModule module = I;
      Minecraft minecraft = Minecraft.getInstance();
      if (module != null
         && module.isEnabled()
         && module.scrollDistance.get()
         && notches != 0.0
         && !minecraft.options.getCameraType().isFirstPerson()
         && !Freecam.active()) {
         NumberSetting distance = module.distance;
         double next = distance.get() - notches * distance.getStep();
         distance.setSilently(Math.round(next / distance.getStep()) * distance.getStep());
         module.saveIn = 20;
         return true;
      } else {
         return false;
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      if (this.saveIn > 0 && --this.saveIn == 0) {
         this.distance.set(this.distance.get());
      }

      Minecraft minecraft = Minecraft.getInstance();
      if (this.hideBlocks.get()
         && minecraft.player != null
         && minecraft.level != null
         && (!minecraft.options.getCameraType().isFirstPerson() || Freelook.active())
         && !Freecam.active()) {
         Vec3 eye = minecraft.player.getEyePosition();
         Vec3 camera = minecraft.gameRenderer.getMainCamera().position();
         int standing = Mth.floor(minecraft.player.getY() - 0.001);
         LongOpenHashSet hide = new LongOpenHashSet();
         MutableBlockPos pos = new MutableBlockPos();
         int minX = Mth.floor(Math.min(eye.x, camera.x) - 3.0);
         int maxX = Mth.floor(Math.max(eye.x, camera.x) + 3.0);
         int minZ = Mth.floor(Math.min(eye.z, camera.z) - 3.0);
         int maxZ = Mth.floor(Math.max(eye.z, camera.z) + 3.0);
         int minY = Math.max(standing + 1, Mth.floor(Math.min(eye.y, camera.y) - 3.0));
         int maxY = Mth.floor(Math.max(eye.y, camera.y) + 3.0);
         double sx = camera.x - eye.x;
         double sy = camera.y - eye.y;
         double sz = camera.z - eye.z;
         double length2 = sx * sx + sy * sy + sz * sz;

         for (int bx = minX; bx <= maxX; bx++) {
            for (int by = minY; by <= maxY; by++) {
               for (int bz = minZ; bz <= maxZ; bz++) {
                  double cx = bx + 0.5 - eye.x;
                  double cy = by + 0.5 - eye.y;
                  double cz = bz + 0.5 - eye.z;
                  double along = length2 == 0.0 ? -1.0 : (cx * sx + cy * sy + cz * sz) / length2;
                  if (!(along < 0.0)) {
                     double t = Math.min(1.0, along);
                     double dx = cx - sx * t;
                     double dy = cy - sy * t;
                     double dz = cz - sz * t;
                     if (!(dx * dx + dy * dy + dz * dz > 9.0)) {
                        pos.set(bx, by, bz);
                        BlockState state = minecraft.level.getBlockState(pos);
                        if (!state.isAir() && !Secrets.isAuraTarget(state) && !Secrets.isRouteSecret(state)) {
                           hide.add(pos.asLong());
                        }
                     }
                  }
               }
            }
         }

         SeeThroughBlocks.set(this, hide);
      } else {
         SeeThroughBlocks.clear(this);
      }
   }

   public static boolean smoothing() {
      return I != null && I.isEnabled() && I.smooth.get();
   }

   public static boolean skipFrontView() {
      return I != null && I.isEnabled() && I.noFront.get();
   }

   public static float easeDistance(float target) {
      CameraModule module = I;
      if (module == null) {
         return target;
      } else {
         long now = System.nanoTime();
         float elapsed = module.lastNanos == 0L ? 0.0F : (float)((now - module.lastNanos) / 1.0E9);
         module.lastNanos = now;
         if (!module.started) {
            module.shown = target;
            module.started = true;
            return module.shown;
         } else if (target <= module.shown) {
            module.shown = target;
            return module.shown;
         } else {
            elapsed = Math.min(elapsed, 0.25F);
            double smoothness = module.amount.get() / 100.0;
            double rate = (1.0 - smoothness) * 20.0 + 0.5;
            module.shown = module.shown + (target - module.shown) * (1.0F - (float)Math.exp(-rate * elapsed));
            if (Math.abs(target - module.shown) < 0.001F) {
               module.shown = target;
            }

            return module.shown;
         }
      }
   }

   @Override
   protected void onDisable() {
      if (this.saveIn > 0) {
         this.saveIn = 0;
         this.distance.set(this.distance.get());
      }

      this.started = false;
      this.lastNanos = 0L;
      this.zoomShown = Double.NaN;
      SeeThroughBlocks.clear(this);
   }
}
