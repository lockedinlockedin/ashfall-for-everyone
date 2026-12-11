package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.GradientSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.impl.events.Render3DEvent;
import com.notmeower.client.impl.modules.render.ChinaHatModule.EarFrame;
import com.notmeower.client.impl.modules.render.ChinaHatModule.Face;
import com.notmeower.client.impl.modules.render.ChinaHatModule.Tri;
import com.notmeower.client.render.threed.RetainedPass;
import com.notmeower.client.render.threed.RetainedPass$Batch;
import com.notmeower.client.render.threed.RetainedPass$Builder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class ChinaHatModule extends Module {
   private static final String STATIC = "Static";
   private static final String GRADIENT = "Gradient";
   private static final String RGB = "RGB";
   private static final int SEGMENTS = 64;
   private static final String HAT = "China Hat";
   private static final String EARS = "Animal Ears";
   private static final String CAT = "Cat";
   private static final String DOG = "Dog";
   private static final String BUNNY = "Bunny";
   private static final double EYE_ABOVE_NECK = 0.21;
   private static final double HEAD_TOP = 0.46875;
   private static final double EAR_OUT = 0.15;
   private static final double EAR_DEPTH = 0.04;
   private static final double[][] CAT_OUTLINE = new double[][]{{-0.1, 0.0}, {0.1, 0.0}, {0.0, 0.22}};
   private static final double[][] BUNNY_OUTLINE = new double[][]{
      {-0.05, 0.0}, {0.05, 0.0}, {0.065, 0.15}, {0.06, 0.32}, {0.035, 0.42}, {0.0, 0.45}, {-0.035, 0.42}, {-0.06, 0.32}, {-0.065, 0.15}
   };
   private static final double[][] DOG_OUTLINE = new double[][]{
      {-0.11, 0.0}, {0.11, 0.0}, {0.1, 0.08}, {0.07, 0.16}, {0.03, 0.21}, {0.0, 0.22}, {-0.03, 0.21}, {-0.07, 0.16}, {-0.1, 0.08}
   };
   private static final int DOG_INSIDE = -1526624;
   private static final int EAR_INSIDE = -743752;
   private final ModeSetting style = this.register(
      new ModeSetting("Style", "China Hat", "China Hat", "Animal Ears").describe("What you wear: a cone hat, or animated animal ears.")
   );
   private final ModeSetting animal = this.register(
      new ModeSetting("Animal", "Cat", "Cat", "Dog", "Bunny").describe("Whose ears: a cat's pointed ones, a puppy's rounded ones, or a bunny's tall ones.")
   );
   private final ModeSetting earColor = this.register(
      new ModeSetting("Ear Color", "Orange", "Orange", "Black", "Gray", "White").describe("The colour of the ears.")
   );
   private final BooleanSetting firstPerson = this.register(
      new BooleanSetting("First Person", false)
         .describe("Also shows the hat in first person. It leans with your head, so you only catch the brim at the top of the view.")
   );
   private final ModeSetting mode = this.register(
      new ModeSetting("Color Mode", "RGB", "Static", "Gradient", "RGB")
         .describe("Static is one colour, Gradient sweeps between two, RGB runs through the rainbow.")
   );
   private final RgbSetting color = this.register(new RgbSetting("Color", -2078648).describe("The hat's colour."));
   private final GradientSetting gradient = this.register(
      new GradientSetting("Gradient", -45149, -11549697).describe("The two colours the hat sweeps between.")
   );
   private final NumberSetting speed = this.register(
      new NumberSetting("Speed", 0.4, 0.0, 3.0, 0.05).describe("How fast the colours turn round the hat. 0 holds them still.")
   );
   private final NumberSetting spread = this.register(
      new NumberSetting("Color Spread", 1.0, 0.25, 6.0, 0.25)
         .describe("How the colours mix round the hat: 1 goes round once, higher repeats them in tighter bands.")
   );
   private final NumberSetting opacity = this.register(new NumberSetting("Opacity", 55.0, 5.0, 100.0, 1.0, "%").describe("How see-through the hat is."));
   private final NumberSetting size = this.register(
      new NumberSetting("Size", 0.65, 0.3, 1.5, 0.05, "b").describe("How far the brim reaches from the middle of your head.")
   );
   private final NumberSetting tip = this.register(
      new NumberSetting("Tip Height", 0.35, -0.5, 1.0, 0.05, "b").describe("How high the middle of the hat rises above the brim. Below 0 it dips into a bowl.")
   );
   private final NumberSetting height = this.register(
      new NumberSetting("Height", 0.0, -0.3, 1.0, 0.02, "b").describe("How high the whole hat floats above your head. 0 rests it on top.")
   );
   private final NumberSetting roundness = this.register(
      new NumberSetting("Roundness", 100.0, 0.0, 100.0, 1.0, "%").describe("The shape of the brim: 100 is a circle, 0 is a square.")
   );
   private RetainedPass$Batch batch;
   private double[] builtKey = new double[0];
   private final long start = System.nanoTime();

   public ChinaHatModule() {
      super("China Hat", "A see-through cone hat or animated cat ears on your head", Category.RENDER, -1);
      BooleanSupplier hat = () -> this.style.is("China Hat");
      this.earColor.visibleWhen(() -> this.style.is("Animal Ears"));
      this.firstPerson.visibleWhen(hat);
      this.animal.visibleWhen(() -> this.style.is("Animal Ears"));
      this.mode.visibleWhen(hat);
      this.color.visibleWhen(() -> hat.getAsBoolean() && this.mode.is("Static"));
      this.gradient.visibleWhen(() -> hat.getAsBoolean() && this.mode.is("Gradient"));
      this.speed.visibleWhen(() -> hat.getAsBoolean() && !this.mode.is("Static"));
      this.spread.visibleWhen(() -> hat.getAsBoolean() && !this.mode.is("Static"));
      this.opacity.visibleWhen(hat);
      this.size.visibleWhen(hat);
      this.tip.visibleWhen(hat);
      this.height.visibleWhen(hat);
      this.roundness.visibleWhen(hat);
   }

   @Override
   protected void onDisable() {
      if (this.batch != null) {
         this.batch.release();
      }

      this.builtKey = new double[0];
   }

   @EventHandler
   private void onRender3D(Render3DEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      boolean detached = minecraft.gameRenderer.getMainCamera().isDetached();
      boolean shown = player != null && (detached || this.firstPerson.get() && !this.style.is("Animal Ears")) && !player.isInvisible() && RetainedPass.ready();
      if (this.batch == null) {
         this.batch = RetainedPass.batch("china hat", false);
      }

      this.batch.show(shown);
      if (shown) {
         float partial = event.getTickDelta();
         float yaw = Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot);
         float pitch = player.getViewXRot(partial);
         double seconds = (System.nanoTime() - this.start) / 1.0E9;
         Vec3 feet = player.getPosition(partial);
         Vec3 neck = new Vec3(feet.x, feet.y + player.getEyeHeight() - 0.21, feet.z);
         if (this.style.is("Animal Ears")) {
            this.buildEars(yaw, pitch, player.isCrouching(), seconds, minecraft.gameRenderer.getMainCamera().position().subtract(neck));
            this.builtKey = new double[0];
            this.batch.moveTo(neck.x, neck.y, neck.z);
         } else {
            boolean animated = !this.mode.is("Static") && this.speed.get() > 0.0;
            double[] key = new double[]{
               this.mode.index(),
               this.color.argb(),
               this.gradient.first(),
               this.gradient.second(),
               this.spread.get(),
               this.opacity.get(),
               this.size.get(),
               this.tip.get(),
               this.height.get(),
               this.roundness.get(),
               yaw,
               pitch,
               animated ? seconds : 0.0
            };
            if (!Arrays.equals(key, this.builtKey)) {
               this.build(yaw, pitch, animated ? seconds * this.speed.get() : 0.0);
               this.builtKey = key;
            }

            this.batch.moveTo(neck.x, neck.y, neck.z);
         }
      }
   }

   private void build(float yawDegrees, float pitchDegrees, double phase) {
      double radius = this.size.get();
      double round = this.roundness.get() / 100.0;
      double yaw = Math.toRadians(yawDegrees);
      double pitch = Math.toRadians(pitchDegrees);
      double cy = Math.cos(yaw);
      double sy = Math.sin(yaw);
      double cp = Math.cos(pitch);
      double sp = Math.sin(pitch);
      double brimY = 0.46875 + this.height.get();
      int alpha = (int)Math.round(this.opacity.get() * 2.55) << 24;
      Vec3[] brim = new Vec3[65];

      for (int i = 0; i <= 64; i++) {
         double angle = (Math.PI * 2) * i / 64.0;
         double c = Math.cos(angle);
         double s = Math.sin(angle);
         double reach = radius * brimScale(c, s, round);
         brim[i] = onHead(c * reach, brimY, s * reach, cp, sp, cy, sy);
      }

      Vec3 apex = onHead(0.0, brimY + this.tip.get(), 0.0, cp, sp, cy, sy);
      RetainedPass$Builder builder = this.batch.begin(0.0, 0.0, 0.0);

      for (int i = 0; i < 64; i++) {
         double around = (i + 0.5) / 64.0;
         builder.triangle(apex, brim[i], brim[i + 1], alpha | this.colourAt(around * this.spread.get() + phase) & 16777215);
      }

      builder.commit();
   }

   private void buildEars(float yawDegrees, float pitchDegrees, boolean crouching, double seconds, Vec3 camera) {
      String side = this.earColor.get();

      int fur = switch (side) {
         case "Black" -> -14013906;
         case "Gray" -> -7566192;
         case "White" -> -855310;
         default -> -1537749;
      };
      int side = shade(fur, 0.78);
      double pitch = Math.toRadians(pitchDegrees);
      double yaw = Math.toRadians(yawDegrees);
      List<Tri> tris = new ArrayList(64);

      for (int ear = 0; ear < 2; ear++) {
         double sign = ear == 0 ? 1.0 : -1.0;
         double period = ear == 0 ? 3.7 : 4.3;
         double into = (seconds + ear * 1.9) % period;
         double flick = into < 0.28 ? Math.sin(Math.PI * into / 0.28) : 0.0;
         double sway = Math.sin(seconds * 1.6 + ear * 2.1);
         String h = this.animal.get();
         switch (h) {
            case "Dog": {
               double back = Math.toRadians((crouching ? 35.0 : 4.0) + 3.0 * sway);
               double roll = -Math.toRadians(20.0 + 12.0 * flick) * sign;
               double fold = Math.toRadians(38.0 - 30.0 * flick);
               prism(tris, uprightFrame(sign, 0.14, back, roll, 0.13, fold), DOG_OUTLINE, 0.04, fur, side, -1526624, 0.55, 0.03);
               break;
            }
            case "Bunny": {
               double back = Math.toRadians((crouching ? 55.0 : 12.0) + 5.0 * sway);
               double roll = -Math.toRadians(6.0 + 15.0 * flick) * sign;
               prism(tris, uprightFrame(sign, 0.1, back, roll, 1.0, 0.0), BUNNY_OUTLINE, 0.035, fur, side, -743752, 0.55, 0.04);
               break;
            }
            default: {
               double back = Math.toRadians((crouching ? 35.0 : 8.0) + 3.0 * sway);
               double roll = -Math.toRadians(10.0 + 28.0 * flick) * sign;
               prism(tris, uprightFrame(sign, 0.15, back, roll, 1.0, 0.0), CAT_OUTLINE, 0.04, fur, side, -743752, 0.5, 0.03);
            }
         }
      }

      double cp = Math.cos(pitch);
      double sp = Math.sin(pitch);
      double cy = Math.cos(yaw);
      double sy = Math.sin(yaw);

      for (Tri tri : tris) {
         for (int i = 0; i < 3; i++) {
            double[] h = tri.head[i];
            tri.world[i] = onHead(h[0], h[1], h[2], cp, sp, cy, sy);
         }

         double mx = (tri.world[0].x + tri.world[1].x + tri.world[2].x) / 3.0 - camera.x;
         double my = (tri.world[0].y + tri.world[1].y + tri.world[2].y) / 3.0 - camera.y;
         double mz = (tri.world[0].z + tri.world[1].z + tri.world[2].z) / 3.0 - camera.z;
         tri.face.sum = tri.face.sum + Math.sqrt(mx * mx + my * my + mz * mz);
         tri.face.count++;
      }

      for (Tri tri : tris) {
         tri.face.distance = tri.face.sum / tri.face.count;
      }

      tris.sort((a, b) -> Double.compare(b.face.distance, a.face.distance));
      RetainedPass$Builder builder = this.batch.begin(0.0, 0.0, 0.0);

      for (Tri tri : tris) {
         builder.triangle(tri.world[0], tri.world[1], tri.world[2], tri.argb);
      }

      builder.commit();
   }

   private static Vec3 onHead(double x, double y, double z, double cp, double sp, double cy, double sy) {
      double py = y * cp - z * sp;
      double pz = y * sp + z * cp;
      return new Vec3(x * cy - pz * sy, py, x * sy + pz * cy);
   }

   private static EarFrame uprightFrame(double sign, double out, double back, double roll, double foldAt, double fold) {
      double cf = Math.cos(fold);
      double sf = Math.sin(fold);
      double cr = Math.cos(roll);
      double sr = Math.sin(roll);
      double cb = Math.cos(back);
      double sb = Math.sin(back);
      return (u, v, w) -> {
         if (v > foldAt) {
            double above = v - foldAt;
            v = foldAt + above * cf;
            w += above * sf;
         }

         double rx = u * cr - v * sr;
         double ry = u * sr + v * cr;
         double by = ry * cb + w * sb;
         double bz = -ry * sb + w * cb;
         return new double[]{rx + sign * out, by + 0.46875 - 0.015, bz - 0.02};
      };
   }

   private static void prism(
      List<Tri> tris, EarFrame frame, double[][] outline, double thickness, int fur, int side, int inside, double insideScale, double insideLift
   ) {
      int n = outline.length;
      double[][] front = new double[n][];
      double[][] rear = new double[n][];
      double[][] lining = new double[n][];

      for (int i = 0; i < n; i++) {
         double u = outline[i][0];
         double v = outline[i][1];
         front[i] = frame.at(u, v, thickness / 2.0);
         rear[i] = frame.at(u, v, -thickness / 2.0);
         lining[i] = frame.at(u * insideScale, insideLift + v * (insideScale + 0.12), thickness / 2.0 + 0.003);
      }

      Face face = new Face();
      Face back = new Face();

      for (int i = 1; i + 1 < n; i++) {
         tris.add(new Tri(face, front[0], front[i], front[i + 1], fur));
         tris.add(new Tri(back, rear[0], rear[i + 1], rear[i], side));
      }

      if (inside != 0) {
         for (int i = 1; i + 1 < n; i++) {
            tris.add(new Tri(face, lining[0], lining[i], lining[i + 1], inside));
         }
      }

      for (int i = 0; i < n; i++) {
         int j = (i + 1) % n;
         Face strip = new Face();
         tris.add(new Tri(strip, front[i], rear[i], rear[j], side));
         tris.add(new Tri(strip, front[i], rear[j], front[j], side));
      }
   }

   private static int shade(int argb, double by) {
      int r = (int)((argb >> 16 & 0xFF) * by);
      int g = (int)((argb >> 8 & 0xFF) * by);
      int b = (int)((argb & 0xFF) * by);
      return argb & 0xFF000000 | r << 16 | g << 8 | b;
   }

   private static double brimScale(double c, double s, double round) {
      double ac = Math.abs(c);
      double as = Math.abs(s);
      if (round <= 0.01) {
         return 1.0 / Math.max(ac, as);
      } else {
         double n = 2.0 / round;
         return Math.pow(Math.pow(ac, n) + Math.pow(as, n), -1.0 / n);
      }
   }

   private int colourAt(double t) {
      double cycle = t - Math.floor(t);
      if (this.mode.is("RGB")) {
         return RgbSetting.hsvToRgb((float)cycle, 0.85F, 1.0F);
      } else if (this.mode.is("Gradient")) {
         double mix = 1.0 - Math.abs(cycle * 2.0 - 1.0);
         return lerp(this.gradient.first(), this.gradient.second(), mix);
      } else {
         return this.color.argb();
      }
   }

   private static int lerp(int a, int b, double t) {
      int r = (int)Math.round((a >> 16 & 0xFF) + ((b >> 16 & 0xFF) - (a >> 16 & 0xFF)) * t);
      int g = (int)Math.round((a >> 8 & 0xFF) + ((b >> 8 & 0xFF) - (a >> 8 & 0xFF)) * t);
      int bl = (int)Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
      return r << 16 | g << 8 | bl;
   }
}
