package com.notmeower.client.impl.modules.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.PathSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.render.CustomSkyModule.Decoded;
import com.notmeower.client.impl.modules.render.CustomSkyModule.Read;
import com.notmeower.client.impl.modules.render.CustomSkyModule.Sky;
import com.notmeower.client.render.SecondaryCameraPass;
import com.notmeower.client.render.sky.SkyPass;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.level.dimension.DimensionType.Skybox;
import org.joml.Matrix4f;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(
   types = {
         ObfuscationTypes.DEBUG_STRIPPING,
         ObfuscationTypes.METHOD_INLINER,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING
   }
)
public class CustomSkyModule extends Module {
   private static CustomSkyModule instance;
   private final ModeSetting mode = this.register(
      new ModeSetting("Mode", "Shader", "Assets", "Shader")
         .describe("Shader draws an animated sky you can tweak below. Assets uses images from the skies folder.")
   );
   private final PathSetting image = this.register(
      new PathSetting("Image", "", "Image", "png", "jpg", "jpeg")
         .describe("A picture to use as the sky. Panoramas wrap all the way round. Leave it empty to use the pictures in the skies folder.")
   );
   private final BooleanSetting randomOnWorld = this.register(
      new BooleanSetting("Random On World", true).describe("Picks a different picture each time you join a world.")
   );
   private final BooleanSetting avoidRepeat = this.register(new BooleanSetting("Avoid Repeat", true).describe("Does not pick the same one twice in a row."));
   private final RgbSetting tint = this.register(new RgbSetting("Tint", -1).describe("Colours the whole sky."));
   private final NumberSetting brightness = this.register(new NumberSetting("Brightness", 1.0, 0.2, 2.0, 0.05).describe("How bright the sky is drawn."));
   private final NumberSetting opacity = this.register(new NumberSetting("Opacity", 1.0, 0.1, 1.0, 0.05).describe("How much of the real sky shows through."));
   private final NumberSetting spin = this.register(
      new NumberSetting("Rotation Speed", 0.0, -2.0, 2.0, 0.05).describe("How fast the sky turns. Negative turns the other way.")
   );
   private final ModeSetting preset = this.register(
      new ModeSetting(
            "Preset",
            "Deep Space",
            "Aurora",
            "Nebula",
            "Galaxy",
            "Deep Space",
            "Black Hole",
            "Sunset",
            "Synthwave",
            "Volcanic",
            "Northern Lights",
            "Pink",
            "Black Purple Stars"
         )
         .describe("Which shader sky to draw.")
   );
   private final ModeSetting complexity = this.register(
      new ModeSetting("Complexity", "Extreme", "Simple", "Extreme").describe("How much detail the shader sky has.")
   );
   private final ModeSetting resolution = this.register(
      new ModeSetting("Resolution", "Full", "Full", "Half", "Quarter").describe("The sky's resolution. Half and Quarter help FPS but look a bit softer.")
   );
   private final BooleanSetting occlude = this.register(
      new BooleanSetting("Skip hidden sky", true).describe("Only draws the sky where you can actually see it. Helps FPS.")
   );
   private final RgbSetting primary = this.register(new RgbSetting("Primary", -15660496).describe("The sky's main colour."));
   private final RgbSetting secondary = this.register(new RgbSetting("Secondary", -10804310).describe("The colour it fades into."));
   private final RgbSetting accent = this.register(new RgbSetting("Accent", -11219457).describe("The highlight colour."));
   private final NumberSetting intensity = this.register(new NumberSetting("Intensity", 1.0, 0.1, 3.0, 0.05).describe("How strong the pattern is."));
   private final NumberSetting scale = this.register(new NumberSetting("Scale", 1.0, 0.2, 4.0, 0.05).describe("How large the pattern is."));
   private final BooleanSetting animate = this.register(new BooleanSetting("Animation", true).describe("Whether the sky moves at all."));
   private final NumberSetting speed = this.register(new NumberSetting("Speed", 0.18, 0.0, 2.0, 0.02).describe("How fast it moves."));
   private final NumberSetting stars = this.register(new NumberSetting("Stars", 0.9, 0.0, 2.0, 0.05).describe("How many stars there are."));
   private final NumberSetting detail = this.register(new NumberSetting("Detail", 0.8, 0.0, 1.0, 0.05).describe("How fine the pattern is."));
   private final NumberSetting twinkle = this.register(new NumberSetting("Twinkle", 0.45, 0.0, 1.0, 0.05).describe("How much the stars flicker."));
   private final NumberSetting vignette = this.register(new NumberSetting("Vignette", 0.25, 0.0, 1.0, 0.05).describe("How much the edges of the sky darken."));
   private final BooleanSetting hideCelestials = this.register(
      new BooleanSetting("Hide Sun And Stars", true).describe("Hides the normal sun, moon and stars, leaving only this sky.")
   );
   private final List<Sky> loaded = new ArrayList();
   private Sky active;
   private String previous;
   private String reported;
   private boolean drew;
   private String announcedRoute;
   private boolean announcedDraw;
   private static CameraRenderState frame;
   private static final Matrix4f lens = new Matrix4f();
   private static boolean lensKnown;
   private static long frameIndex;
   private static long lastDiscFrame;
   private static boolean noCameraReported;
   private long started = System.currentTimeMillis();
   private static final long DISC_SLOT_GRACE = 3L;
   private static boolean deferred;
   private Matrix4f deferredAim;
   private static final int OCCLUSION_FAILURES_ALLOWED = 10;
   private static int occlusionFailures;
   private static boolean occlusionGivenUp;
   private long readStamp = Long.MIN_VALUE;
   private long lastLooked;
   private CompletableFuture<Read> pending;
   private String readFrom = "";
   private static final double SEAM = 0.08;

   private static File skies() {
      return new File(Minecraft.getInstance().gameDirectory, "skies");
   }

   public static void skyPass(CameraRenderState camera) {
      frame = camera;
      frameIndex++;
   }

   public static void skyLens(Matrix4f projection) {
      lens.set(projection);
      lensKnown = true;
   }

   public CustomSkyModule() {
      super("Custom Sky", "Allows you to customize the minecraft sky with either a custom image or sky shaders built in", Category.RENDER, -1, false, true);
      instance = this;
      this.image.visibleWhen(this::assetMode);
      this.randomOnWorld.visibleWhen(() -> this.assetMode() && !this.image.isSet());
      this.avoidRepeat.visibleWhen(() -> this.assetMode() && !this.image.isSet() && this.randomOnWorld.get());
      this.tint.visibleWhen(this::assetMode);
      this.brightness.visibleWhen(this::assetMode);
      this.opacity.visibleWhen(this::assetMode);
      this.spin.visibleWhen(this::assetMode);
      this.preset.visibleWhen(this::shaderMode);
      this.complexity.visibleWhen(this::shaderMode);
      this.primary.visibleWhen(this::shaderMode);
      this.secondary.visibleWhen(this::shaderMode);
      this.accent.visibleWhen(this::shaderMode);
      this.intensity.visibleWhen(this::shaderMode);
      this.scale.visibleWhen(this::shaderMode);
      this.animate.visibleWhen(this::shaderMode);
      this.speed.visibleWhen(() -> this.shaderMode() && this.animate.get());
      this.stars.visibleWhen(this::shaderMode);
      this.detail.visibleWhen(this::shaderMode);
      this.twinkle.visibleWhen(this::shaderMode);
      this.vignette.visibleWhen(this::shaderMode);
   }

   private boolean assetMode() {
      return "Assets".equals(this.mode.get());
   }

   private boolean shaderMode() {
      return "Shader".equals(this.mode.get());
   }

   @Override
   protected void onEnable() {
      this.announcedRoute = null;
      this.announcedDraw = false;
      lastDiscFrame = frameIndex;
      this.started = System.currentTimeMillis();
      this.reported = null;
      if (this.assetMode()) {
         this.reload();
      }
   }

   @Override
   protected void onDisable() {
      this.pending = null;
      this.release();
   }

   public static boolean needsOwnPass() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null) {
         return false;
      } else {
         return minecraft.level.dimensionType().skybox() != Skybox.OVERWORLD ? true : frameIndex - lastDiscFrame > 3L;
      }
   }

   public static boolean drawing() {
      return instance != null && instance.isEnabled();
   }

   public static boolean hidesCelestials() {
      return drawing() && instance.drew && instance.hideCelestials.get();
   }

   public static boolean replaced() {
      return drawing() && instance.drew;
   }

   public static boolean render() {
      lastDiscFrame = frameIndex;
      return paint("vanilla's sky-disc slot");
   }

   public static boolean defers() {
      return drawing() && instance.occlude.get() && !occlusionGivenUp;
   }

   public static void drawDeferred() {
      if (deferred) {
         deferred = false;
         if (drawing() && !SecondaryCameraPass.renderingSecondary()) {
            boolean drawn;
            try {
               drawn = SkyPass.<Boolean>occluded(() -> instance.draw());
            } finally {
               instance.deferredAim = null;
            }

            instance.drew = drawn;
            if (drawn) {
               occlusionFailures = 0;
            } else {
               if (++occlusionFailures >= 10) {
                  occlusionGivenUp = true;
                  Logger.error(
                     "custom sky: the depth-tested sky failed "
                        + occlusionFailures
                        + " frames running, falling back to drawing it before the world for this session"
                  );
               }
            }
         }
      }
   }

   public static void renderOwnPass() {
      paint("a pass of our own");
   }

   public static Runnable ownPass() {
      return CustomSkyModule::renderOwnPass;
   }

   private static boolean paint(String route) {
      if (!drawing()) {
         return false;
      } else {
         if (!route.equals(instance.announcedRoute)) {
            instance.announcedRoute = route;
            Logger.info("custom sky: drawing through " + route + ", mode=" + instance.mode.get());
         }

         if (instance.assetMode() && !instance.assetReady()) {
            instance.drew = false;
            return false;
         } else if (defers()) {
            deferred = true;
            instance.deferredAim = instance.aim(RenderSystem.getModelViewMatrix());
            if (instance.deferredAim == null && frame != null) {
               instance.deferredAim = instance.aim(frame.viewRotationMatrix);
            }

            instance.drew = true;
            return true;
         } else {
            instance.drew = instance.draw();
            if (instance.drew && !instance.announcedDraw) {
               instance.announcedDraw = true;
               Logger.info("custom sky: first frame drawn, mode=" + instance.mode.get() + (instance.shaderMode() ? ", preset=" + instance.preset.get() : ""));
            }

            return instance.drew;
         }
      }
   }

   private boolean draw() {
      if (frame == null) {
         if (!noCameraReported) {
            noCameraReported = true;
            Logger.error(
               "custom sky: the sky pass ran but no camera was captured — MixinLevelRenderer's addSkyPass hook did not fire, so something else owns the sky pass in this instance"
            );
         }

         return false;
      } else if (!frame.initialized) {
         this.report("the captured camera is not initialised yet");
         return false;
      } else {
         Matrix4f inverse = this.deferredAim != null ? this.deferredAim : this.aim(RenderSystem.getModelViewMatrix());
         if (inverse == null) {
            inverse = this.aim(frame.viewRotationMatrix);
         }

         if (inverse == null) {
            this.report("the frame carried no camera to aim the sky with");
            return false;
         } else if (this.shaderMode()) {
            float elapsed = this.animate.get() ? (float)this.age() : 0.0F;
            boolean drawn = SkyPass.drawProcedural(
               inverse,
               this.presetIndex(),
               elapsed,
               rgb(this.primary.argb()),
               rgb(this.secondary.argb()),
               rgb(this.accent.argb()),
               (float)this.intensity.get(),
               (float)this.scale.get(),
               (float)this.stars.get(),
               (float)this.detail.get(),
               (float)this.twinkle.get(),
               (float)this.vignette.get(),
               "Extreme".equals(this.complexity.get()) ? 1.0F : 0.0F,
               this.resolutionDivisor()
            );
            this.report(drawn ? null : "the procedural shader did not start; see the error above");
            return drawn;
         } else if (this.active == null) {
            return false;
         } else {
            this.report(null);
            float[] colour = rgb(this.tint.argb());
            float turn = (float)Math.IEEEremainder((System.currentTimeMillis() - this.started) * 0.001 * this.spin.get(), Math.PI * 2);
            return SkyPass.drawAsset(
               inverse, this.active.cubeMap(), colour[0], colour[1], colour[2], (float)this.brightness.get(), (float)this.opacity.get(), turn
            );
         }
      }
   }

   private double age() {
      return (System.currentTimeMillis() - this.started) / 1000.0 * this.speed.get();
   }

   private Matrix4f aim(Matrix4f view) {
      if (view == null) {
         return null;
      } else {
         Matrix4f rotation = new Matrix4f(view).setTranslation(0.0F, 0.0F, 0.0F);
         Matrix4f through = lensKnown ? lens : frame.projectionMatrix;
         Matrix4f combined = new Matrix4f(through).mul(rotation);

         for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
               if (!Float.isFinite(combined.get(i, j))) {
                  return null;
               }
            }
         }

         return combined;
      }
   }

   private void report(String trouble) {
      if (!Objects.equals(trouble, this.reported)) {
         this.reported = trouble;
         if (trouble != null) {
            Logger.warn("custom sky: " + trouble);
         }
      }
   }

   public static void worldChanged() {
      if (drawing()) {
         instance.started = System.currentTimeMillis();
         if (instance.assetMode() && !instance.image.isSet()) {
            instance.reload();
         }
      }
   }

   private int resolutionDivisor() {
      String var1 = this.resolution.get();

      return switch (var1) {
         case "Half" -> 2;
         case "Quarter" -> 4;
         default -> 1;
      };
   }

   private int presetIndex() {
      return presetIndex(this.preset.get());
   }

   private static int presetIndex(String name) {
      List<String> presets = List.of(
         "Aurora", "Nebula", "Galaxy", "Deep Space", "Black Hole", "Sunset", "Synthwave", "Volcanic", "Northern Lights", "Pink", "Black Purple Stars"
      );
      int index = presets.indexOf(name);
      return index < 0 ? 0 : index;
   }

   public static boolean drawPreview(Matrix4f viewProjection) {
      CustomSkyModule sky = instance;
      if (sky == null) {
         return false;
      } else {
         boolean own = sky.isEnabled();
         if (own && sky.assetMode()) {
            if (sky.active == null) {
               return false;
            } else {
               float[] colour = rgb(sky.tint.argb());
               float turn = (float)Math.IEEEremainder((System.currentTimeMillis() - sky.started) * 0.001 * sky.spin.get(), Math.PI * 2);
               return SkyPass.drawAsset(
                  viewProjection, sky.active.cubeMap(), colour[0], colour[1], colour[2], (float)sky.brightness.get(), (float)sky.opacity.get(), turn
               );
            }
         } else {
            boolean moving = own ? sky.animate.get() : sky.animate.initial();
            return SkyPass.drawProcedural(
               viewProjection,
               presetIndex(own ? sky.preset.get() : sky.preset.initial()),
               moving ? (float)sky.age() : 0.0F,
               rgb(own ? sky.primary.argb() : sky.primary.initial()),
               rgb(own ? sky.secondary.argb() : sky.secondary.initial()),
               rgb(own ? sky.accent.argb() : sky.accent.initial()),
               (float)(own ? sky.intensity.get() : sky.intensity.initial()),
               (float)(own ? sky.scale.get() : sky.scale.initial()),
               (float)(own ? sky.stars.get() : sky.stars.initial()),
               (float)(own ? sky.detail.get() : sky.detail.initial()),
               (float)(own ? sky.twinkle.get() : sky.twinkle.initial()),
               (float)(own ? sky.vignette.get() : sky.vignette.initial()),
               "Extreme".equals(own ? sky.complexity.get() : sky.complexity.initial()) ? 1.0F : 0.0F,
               1
            );
         }
      }
   }

   public static boolean previewMoves() {
      CustomSkyModule sky = instance;
      if (sky == null) {
         return false;
      } else if (sky.isEnabled()) {
         return sky.assetMode() ? sky.spin.get() != 0.0 : sky.animate.get();
      } else {
         return sky.animate.initial();
      }
   }

   private static float[] rgb(int argb) {
      return new float[]{(argb >> 16 & 0xFF) / 255.0F, (argb >> 8 & 0xFF) / 255.0F, (argb & 0xFF) / 255.0F};
   }

   private void release() {
      for (Sky sky : this.loaded) {
         SkyPass.release(sky.cubeMap());
      }

      this.loaded.clear();
      this.active = null;
   }

   private boolean folderChanged() {
      long now = System.currentTimeMillis();
      if (now - this.lastLooked < 1000L) {
         return false;
      } else {
         this.lastLooked = now;
         return skies().lastModified() != this.readStamp;
      }
   }

   private void reload() {
      this.readFrom = this.image.get();
      if (this.image.isSet()) {
         Path file = this.image.path();
         String label = this.image.fileName();
         this.pending = CompletableFuture.supplyAsync(() -> readChosen(file, label));
      } else {
         File directory = skies();
         this.readStamp = directory.lastModified();
         this.pending = CompletableFuture.supplyAsync(() -> readFolder(directory));
      }
   }

   private static Read readChosen(Path file, String label) {
      if (file != null && Files.isRegularFile(file, new LinkOption[0])) {
         try {
            BufferedImage[] faces = facesOf(ImageIO.read(file.toFile()));
            return faces == null
               ? new Read(List.of(), "Custom sky: " + label + " isn't a picture it can open. Use a PNG or JPG.")
               : new Read(List.of(new Decoded(stripped(label), faces)), null);
         } catch (Exception var3) {
            Logger.error("custom sky could not load " + label + ": " + var3.getMessage());
            return new Read(List.of(), "Custom sky: couldn't open " + label + ".");
         }
      } else {
         return new Read(List.of(), "Custom sky: can't find " + label + ".");
      }
   }

   private static Read readFolder(File directory) {
      List<Decoded> skies = new ArrayList();
      if (!directory.exists() && !directory.mkdirs()) {
         return new Read(skies, null);
      } else {
         File[] entries = directory.listFiles();
         if (entries == null) {
            return new Read(skies, null);
         } else {
            Arrays.sort(entries, (first, second) -> first.getName().compareToIgnoreCase(second.getName()));

            for (File entry : entries) {
               try {
                  BufferedImage[] faces = entry.isDirectory() ? facesOf(entry) : facesOf(ImageIO.read(entry));
                  if (faces != null) {
                     skies.add(new Decoded(stripped(entry.getName()), faces));
                  }
               } catch (Exception var8) {
                  Logger.error("custom sky could not load " + entry.getName() + ": " + var8.getMessage());
               }
            }

            return new Read(skies, null);
         }
      }
   }

   private boolean assetReady() {
      if (!this.image.get().equals(this.readFrom) || this.loaded.isEmpty() && this.pending == null && !this.image.isSet() && this.folderChanged()) {
         this.reload();
      }

      if (this.pending != null) {
         if (!this.pending.isDone()) {
            return this.active != null;
         }

         Read read = (Read)this.pending.join();
         this.pending = null;
         this.take(read);
      }

      if (this.active == null) {
         this.report(this.image.isSet() ? "the chosen image is not loaded" : "no images in " + skies().getPath() + " — drop a sky in, or switch Mode to Shader");
         return false;
      } else {
         return true;
      }
   }

   private void take(Read read) {
      this.release();

      for (Decoded sky : read.skies()) {
         try {
            this.loaded.add(new Sky(sky.name(), SkyPass.uploadCubeMap(sky.faces())));
         } catch (RuntimeException var5) {
            Logger.error("custom sky could not upload " + sky.name() + ": " + var5.getMessage());
         }
      }

      if (read.failure() != null) {
         Chat.warn(read.failure());
      }

      if (!this.randomOnWorld.get() && this.previous != null) {
         for (Sky sky : this.loaded) {
            if (sky.name().equals(this.previous)) {
               this.active = sky;
            }
         }
      }

      if (this.active == null) {
         this.choose();
      }
   }

   private static BufferedImage[] facesOf(File directory) throws Exception {
      String[][] names = new String[][]{
         {"right", "posx", "px", "east"},
         {"left", "negx", "nx", "west"},
         {"top", "posy", "py", "up"},
         {"bottom", "negy", "ny", "down"},
         {"front", "posz", "pz", "south"},
         {"back", "negz", "nz", "north"}
      };
      File[] images = directory.listFiles(file -> isImage(file));
      if (images != null && images.length != 0) {
         BufferedImage[] faces = new BufferedImage[6];

         for (int i = 0; i < names.length; i++) {
            for (String name : names[i]) {
               for (File image : images) {
                  if (stripped(image.getName()).equalsIgnoreCase(name)) {
                     faces[i] = ImageIO.read(image);
                     break;
                  }
               }

               if (faces[i] != null) {
                  break;
               }
            }

            if (faces[i] == null) {
               return images.length == 1 ? facesOf(ImageIO.read(images[0])) : null;
            }
         }

         return faces;
      } else {
         return null;
      }
   }

   private static BufferedImage[] facesOf(BufferedImage image) {
      if (image == null) {
         return null;
      } else {
         BufferedImage[] faces = new BufferedImage[6];
         if (image.getWidth() == image.getHeight() * 6) {
            int size = image.getHeight();

            for (int i = 0; i < 6; i++) {
               faces[i] = image.getSubimage(i * size, 0, size, size);
            }

            return faces;
         } else if (image.getHeight() != image.getWidth() * 6) {
            return panorama(image);
         } else {
            int size = image.getWidth();

            for (int i = 0; i < 6; i++) {
               faces[i] = image.getSubimage(0, i * size, size, size);
            }

            return faces;
         }
      }
   }

   static BufferedImage[] panorama(BufferedImage image) {
      int width = image.getWidth();
      int height = image.getHeight();
      int[] source = image.getRGB(0, 0, width, height, null, 0, width);
      boolean wraps = width >= 1.9 * height;
      int size = Math.clamp(Math.round(Math.max(width / 4.0, height / 2.0)), 256, 2048);
      BufferedImage[] faces = new BufferedImage[6];
      IntStream.range(0, 6).parallel().forEach(face -> {
         int[] out = new int[size * size];

         for (int y = 0; y < size; y++) {
            double tc = 1.0 - 2.0 * (y + 0.5) / size;

            for (int x = 0; x < size; x++) {
               double sc = 2.0 * (x + 0.5) / size - 1.0;
               double dx;
               double dy;
               double dz;
               switch (face) {
                  case 0:
                     dx = 1.0;
                     dy = -tc;
                     dz = -sc;
                     break;
                  case 1:
                     dx = -1.0;
                     dy = -tc;
                     dz = sc;
                     break;
                  case 2:
                     dx = sc;
                     dy = 1.0;
                     dz = tc;
                     break;
                  case 3:
                     dx = sc;
                     dy = -1.0;
                     dz = -tc;
                     break;
                  case 4:
                     dx = sc;
                     dy = -tc;
                     dz = 1.0;
                     break;
                  default:
                     dx = -sc;
                     dy = -tc;
                     dz = -1.0;
               }

               double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
               double elevation = Math.toDegrees(Math.asin(dy / length));
               double azimuth = Math.toDegrees(Math.atan2(dx, -dz));
               double u = (azimuth + 180.0) / 360.0;
               double py = (90.0 - elevation) / 180.0 * height - 0.5;
               int colour = bilinear(source, width, height, u * width - 0.5, py);
               double fromJoin = Math.min(u, 1.0 - u);
               if (!wraps && fromJoin < 0.08) {
                  int across = bilinear(source, width, height, (1.0 - u) * width - 0.5, py);
                  colour = mix(colour, across, 0.5 + 0.5 * fromJoin / 0.08);
               }

               out[y * size + x] = colour;
            }
         }

         BufferedImage result = new BufferedImage(size, size, 2);
         result.setRGB(0, 0, size, size, out, 0, size);
         faces[face] = result;
      });
      return faces;
   }

   private static int mix(int first, int second, double weight) {
      int argb = 0;

      for (int shift = 0; shift < 32; shift += 8) {
         argb |= (int)Math.round((first >>> shift & 0xFF) * weight + (second >>> shift & 0xFF) * (1.0 - weight)) << shift;
      }

      return argb;
   }

   private static int bilinear(int[] pixels, int width, int height, double x, double y) {
      int x0 = (int)Math.floor(x);
      int y0 = (int)Math.floor(y);
      double fx = x - x0;
      double fy = y - y0;
      int left = Math.floorMod(x0, width);
      int right = Math.floorMod(x0 + 1, width);
      int top = Math.clamp(y0, 0, height - 1) * width;
      int bottom = Math.clamp(y0 + 1, 0, height - 1) * width;
      int a = pixels[top + left];
      int b = pixels[top + right];
      int c = pixels[bottom + left];
      int d = pixels[bottom + right];
      int argb = 0;

      for (int shift = 0; shift < 32; shift += 8) {
         double upper = (a >>> shift & 0xFF) * (1.0 - fx) + (b >>> shift & 0xFF) * fx;
         double lower = (c >>> shift & 0xFF) * (1.0 - fx) + (d >>> shift & 0xFF) * fx;
         argb |= (int)Math.round(upper * (1.0 - fy) + lower * fy) << shift;
      }

      return argb;
   }

   private static boolean isImage(File file) {
      if (!file.isFile()) {
         return false;
      } else {
         String name = file.getName().toLowerCase();
         return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg");
      }
   }

   private static String stripped(String name) {
      int dot = name.lastIndexOf(46);
      return dot < 0 ? name : name.substring(0, dot);
   }

   private void choose() {
      if (this.loaded.isEmpty()) {
         this.active = null;
      } else {
         List<Sky> choices = new ArrayList(this.loaded);
         if (this.avoidRepeat.get() && choices.size() > 1 && this.previous != null) {
            choices.removeIf(sky -> sky.name().equals(this.previous));
         }

         Collections.shuffle(choices, ThreadLocalRandom.current());
         this.active = (Sky)choices.get(0);
         this.previous = this.active.name();
      }
   }
}
