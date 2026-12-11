package com.notmeower.client.render;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.ConfigPaths;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.ScoreboardUtils;
import com.notmeower.client.render.FrameBench.Jfr;
import com.notmeower.client.render.post.Blaze3dComposite;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.stream.Collectors;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(types = {ObfuscationTypes.DEBUG_STRIPPING, ObfuscationTypes.METHOD_INLINER})
public final class FrameBench {
   private static final List<FrameBench.Phase> PHASES = List.of(
      new FrameBench.Phase("normal, profiler off", FrameBench.Set.NORMAL, false, false, 12),
      new FrameBench.Phase("normal, profiler on", FrameBench.Set.NORMAL, true, true, 20),
      new FrameBench.Phase("everything off", FrameBench.Set.ALL_OFF, true, true, 20),
      new FrameBench.Phase("render modules only", FrameBench.Set.RENDER_ONLY, true, true, 20)
   );
   private static final List<FrameBench.Phase> PRESENCE = List.of(
      new FrameBench.Phase("everything off, profiler off", FrameBench.Set.ALL_OFF, false, false, 20)
   );
   private static List<FrameBench.Phase> phases = PHASES;
   private static final long SETTLE_NANOS = 2000000000L;
   private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss");
   private static volatile boolean running;
   private static int phaseIndex;
   private static long phaseStart;
   private static boolean measuring;
   private static long measureStart;
   private static long lastFrame;
   private static long[] intervals = new long[32768];
   private static int frames;
   private static int entitiesAtStart;
   private static long[] gcAtStart;
   private static Map<Module, Boolean> original;
   private static boolean profilerWas;
   private static boolean detailWas;
   private static Path folder;
   private static StringBuilder report;
   private static Object recording;
   private static final List<String> summary = new ArrayList();

   private FrameBench() {
   }

   public static boolean running() {
      return running;
   }

   public static synchronized boolean start() {
      return start(PHASES);
   }

   public static synchronized boolean startPresence() {
      return start(PRESENCE);
   }

   private static synchronized boolean start(List<FrameBench.Phase> run) {
      if (running) {
         Chat.send("bench: already running — ,bench stop to abandon it.");
         return false;
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null && minecraft.player != null) {
            try {
               folder = minecraft.gameDirectory.toPath().resolve("ashfall").resolve("bench").resolve(LocalDateTime.now().format(STAMP));
               Files.createDirectories(folder);
            } catch (Exception var4) {
               Chat.send("bench: could not create the output folder: " + var4);
               return false;
            }

            original = new LinkedHashMap();

            for (Module module : AshFallClient.modules.getModules()) {
               original.put(module, module.isEnabled());
            }

            profilerWas = FrameProfiler.enabled();
            detailWas = FrameProfiler.detail();
            report = new StringBuilder();
            summary.clear();
            header(minecraft);
            copyConfig();
            running = true;
            phases = run;
            phaseIndex = 0;
            enter((FrameBench.Phase)phases.get(0));
            int seconds = phases.stream().mapToInt(FrameBench.Phase::seconds).sum() + phases.size() * 2;
            Chat.send(
               "bench: about "
                  + seconds
                  + " s. modules will be switched off and back on by themselves — stay in the world, do not open menus. ,bench stop abandons it."
            );
            Chat.send("bench 1/" + phases.size() + ": " + ((FrameBench.Phase)phases.get(0)).name());
            return true;
         } else {
            Chat.send("bench: join a world first.");
            return false;
         }
      }
   }

   public static void stop() {
      if (!running) {
         Chat.send("bench: nothing running.");
      } else {
         finish("stopped by ,bench stop");
      }
   }

   public static void frame() {
      if (running) {
         try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level == null) {
               finish("the world unloaded");
               return;
            }

            long now = System.nanoTime();
            FrameBench.Phase phase = (FrameBench.Phase)phases.get(phaseIndex);
            if (!measuring) {
               if (now - phaseStart >= 2000000000L) {
                  beginMeasuring(phase, now);
               }

               return;
            }

            if (lastFrame != 0L) {
               if (frames == intervals.length) {
                  intervals = Arrays.copyOf(intervals, intervals.length * 2);
               }

               intervals[frames++] = now - lastFrame;
            }

            lastFrame = now;
            if (now - measureStart >= phase.seconds() * 1000000000L) {
               endPhase(phase);
               if (++phaseIndex >= phases.size()) {
                  finish("done");
               } else {
                  enter((FrameBench.Phase)phases.get(phaseIndex));
                  Chat.send("bench " + (phaseIndex + 1) + "/" + phases.size() + ": " + ((FrameBench.Phase)phases.get(phaseIndex)).name());
               }
            }
         } catch (Throwable var4) {
            Logger.error("bench faulted: " + var4);
            finish("faulted: " + var4);
         }
      }
   }

   private static void enter(FrameBench.Phase phase) {
      apply(phase.set());
      setProfiler(phase.profiler(), phase.profiler());
      phaseStart = System.nanoTime();
      measuring = false;
      lastFrame = 0L;
      frames = 0;
   }

   private static void beginMeasuring(FrameBench.Phase phase, long now) {
      measuring = true;
      measureStart = now;
      lastFrame = 0L;
      frames = 0;
      entitiesAtStart = Minecraft.getInstance().level.getEntityCount();
      gcAtStart = FrameProfiler.gcCounters();
      if (phase.profiler()) {
         FrameProfiler.reset();
      }

      if (phase.jfr()) {
         recording = Jfr.start(folder.resolve(slug(phase.name()) + ".jfr"));
      }
   }

   private static void endPhase(FrameBench.Phase phase) {
      Minecraft minecraft = Minecraft.getInstance();
      long[] sorted = Arrays.copyOf(intervals, frames);
      Arrays.sort(sorted);
      double seconds = (System.nanoTime() - measureStart) / 1.0E9;
      double meanFps = frames / seconds;
      int entitiesNow = minecraft.level.getEntityCount();
      boolean sceneChanged = Math.abs(entitiesNow - entitiesAtStart) > Math.max(10, entitiesAtStart / 4);
      String line = String.format(
         "fps mean %.0f  p50 %.0f  p98 %.0f  p99.5 %.0f   (vanilla counter %d)   frame ms mean %.3f  p50 %.3f  worst %.2f   entities %d->%d%s",
         meanFps,
         fps(sorted, 0.5),
         fps(sorted, 0.98),
         fps(sorted, 0.995),
         minecraft.getFps(),
         1000.0 / meanFps,
         millis(sorted, 0.5),
         sorted.length == 0 ? 0.0 : sorted[sorted.length - 1] / 1000000.0,
         entitiesAtStart,
         entitiesNow,
         sceneChanged ? "  SCENE CHANGED - not comparable" : ""
      );
      report.append("\n--- phase: ").append(phase.name()).append(String.format("  (%.1f s, %d frames)%n", seconds, frames));
      report.append("   ").append(line).append('\n');
      long[] gcNow = FrameProfiler.gcCounters();
      if (gcAtStart != null) {
         long collections = gcNow[0] - gcAtStart[0];
         long paused = gcNow[1] - gcAtStart[1];
         long concurrent = gcNow[2] - gcAtStart[2];
         report.append(
            String.format(
               "   gc over the phase: %d collection(s), %d ms paused (%.2f ms/s, %.3f ms/frame), %d ms concurrent%n",
               collections,
               paused,
               paused / seconds,
               frames == 0 ? 0.0F : (float)paused / frames,
               concurrent
            )
         );
      }

      report.append(String.format("   screen open: %s%n", minecraft.screen == null ? "no" : minecraft.screen.getClass().getSimpleName()));
      report.append("   modules on: ").append(enabledNames()).append('\n');
      if (phase.profiler()) {
         report.append("   ,gpu:\n");

         for (String row : FrameProfiler.lines()) {
            report.append("     ").append(row).append('\n');
         }

         report.append("   ,gpu detail, every row:\n");

         for (String row : FrameProfiler.allDetailLines()) {
            report.append("   ").append(row).append('\n');
         }
      }

      if (phase.jfr()) {
         report.append("   jfr: ").append(Jfr.stop(recording)).append('\n');
         recording = null;
      }

      summary.add(String.format("%-22s %s", phase.name() + ":", line));
      Chat.send("  " + line);
   }

   private static synchronized void finish(String reason) {
      if (running) {
         running = false;
         measuring = false;

         try {
            if (recording != null) {
               report.append("   jfr (cut short): ").append(Jfr.stop(recording)).append('\n');
               recording = null;
            }

            apply(FrameBench.Set.NORMAL);
            setProfiler(profilerWas, detailWas);
         } finally {
            report.append("\n--- end: ").append(reason).append('\n');
            Path written = write();
            Chat.send("bench " + reason + ".");
            summary.forEach(row -> Chat.send("  " + row));
            if (written != null) {
               Chat.send("written to " + written.getParent());

               try {
                  Minecraft.getInstance().keyboardHandler.setClipboard(written.getParent().toString());
                  Chat.send("(that path is on your clipboard)");
               } catch (Throwable var9) {
               }
            }

            original = null;
         }
      }
   }

   private static void apply(FrameBench.Set set) {
      if (original != null) {
         AshFallClient.config.bulk(() -> {
            for (Map$Entry<Module, Boolean> entry : original.entrySet()) {
               Module module = entry.getKey();
               boolean was = entry.getValue();

               boolean want = switch (set) {
                  case NORMAL -> was;
                  case ALL_OFF -> was && module.category() == Category.SETTINGS;
                  case RENDER_ONLY -> was && (module.category() == Category.RENDER || module.category() == Category.SETTINGS);
               };
               if (module.isEnabled() != want) {
                  module.setEnabled(want);
               }
            }
         });
      }
   }

   private static void setProfiler(boolean on, boolean detail) {
      if (FrameProfiler.enabled() != on) {
         FrameProfiler.toggle();
      }

      if (FrameProfiler.detail() != detail) {
         FrameProfiler.toggleDetail();
      }
   }

   private static String enabledNames() {
      return (String)AshFallClient.modules
         .getModules()
         .stream()
         .filter(Module::isEnabled)
         .map(Module::getName)
         .sorted(String.CASE_INSENSITIVE_ORDER)
         .collect(Collectors.joining(", "));
   }

   private static void header(Minecraft minecraft) {
      report.append("AshFall bench ").append(LocalDateTime.now()).append('\n');
      String version = (String)FabricLoader.getInstance().getModContainer("ashfall").map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("?");
      report.append(
         String.format(
            "ashfall %s (dev environment: %s) · java %s %s · %s %s %s%n",
            version,
            Dev.on(),
            System.getProperty("java.version"),
            System.getProperty("java.vendor"),
            System.getProperty("os.name"),
            System.getProperty("os.version"),
            System.getProperty("os.arch")
         )
      );
      report.append("jvm args: ").append(String.join(" ", ManagementFactory.getRuntimeMXBean().getInputArguments())).append('\n');

      try {
         GpuDevice device = RenderSystem.getDevice();
         report.append(
            String.format("gpu: %s · %s · %s · backend %s%n", device.getRenderer(), device.getVendor(), device.getVersion(), device.getBackendName())
         );
      } catch (Throwable var5) {
         report.append("gpu: unavailable (").append(var5).append(")\n");
      }

      Window window = minecraft.getWindow();
      Options options = minecraft.options;
      report.append(
         String.format(
            "window %dx%d fullscreen=%s guiScale=%d · fps limit %d · vsync %s · render distance %d · entity distance %.2f · particles %s%n",
            window.getWidth(),
            window.getHeight(),
            window.isFullscreen(),
            window.getGuiScale(),
            options.framerateLimit().get(),
            options.enableVsync().get(),
            options.renderDistance().get(),
            options.entityDistanceScaling().get(),
            options.particles().get()
         )
      );
      report.append(
         String.format(
            "location: %s · entities %d · debug overlay: %s%n",
            LocationUtils.areaName(),
            minecraft.level.getEntityCount(),
            minecraft.getDebugOverlay().showDebugScreen()
         )
      );
      report.append("sidebar: ").append(ScoreboardUtils.sidebarText().replace('\n', '|')).append('\n');
      List<ModContainer> mods = new ArrayList(FabricLoader.getInstance().getAllMods());
      mods.sort(Comparator.comparing(mod -> mod.getMetadata().getId()));
      report.append("mods (")
         .append(mods.size())
         .append("): ")
         .append(
            (String)mods.stream()
               .filter(mod -> !mod.getMetadata().getId().startsWith("fabric-") && !mod.getMetadata().getId().equals("java"))
               .map(mod -> mod.getMetadata().getId() + " " + mod.getMetadata().getVersion().getFriendlyString())
               .collect(Collectors.joining(", "))
         )
         .append('\n');
      report.append("enabled modules at start: ").append(enabledNames()).append('\n');
      report.append("profiler at start: ").append(profilerWas ? "on" : "off").append('\n');
      report.append("backdrop blur: ").append(Blaze3dComposite.enabled() ? "on" : "off").append('\n');
   }

   private static void copyConfig() {
      try {
         Path config = ConfigPaths.client().resolve("config.json");
         if (Files.exists(config, new LinkOption[0])) {
            Files.copy(config, folder.resolve("config.json"));
         }
      } catch (Exception var1) {
         report.append("config.json not copied: ").append(var1).append('\n');
      }
   }

   private static Path write() {
      try {
         Path file = folder.resolve("report.txt");
         Files.writeString(file, report.toString(), StandardCharsets.UTF_8);
         return file;
      } catch (Exception var1) {
         Logger.error("bench: could not write the report: " + var1);
         Chat.send("bench: could not write the report: " + var1);
         return null;
      }
   }

   private static double fps(long[] sorted, double percentileOfFrames) {
      double ms = millis(sorted, percentileOfFrames);
      return ms <= 0.0 ? 0.0 : 1000.0 / ms;
   }

   private static double millis(long[] sorted, double percentile) {
      if (sorted.length == 0) {
         return 0.0;
      } else {
         int index = (int)Math.min(sorted.length - 1, Math.round(percentile * (sorted.length - 1)));
         return sorted[index] / 1000000.0;
      }
   }

   private static String slug(String name) {
      return name.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
   }

   @Exclude(
      types = {
            ObfuscationTypes.ACCESS_OBFUSCATION,
            ObfuscationTypes.ARITHMETIC_OBFUSCATION,
            ObfuscationTypes.FLOW_OBFUSCATION,
            ObfuscationTypes.NUMBER_OBFUSCATION,
            ObfuscationTypes.NUMBER_POOLER,
            ObfuscationTypes.REFERENCE_OBFUSCATION,
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.CALL_GRAPH_FLATTENING,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.VIRTUALIZER
      }
   )
   @Include(types = {ObfuscationTypes.DEBUG_STRIPPING, ObfuscationTypes.METHOD_INLINER})
   private record Phase(String name, FrameBench.Set set, boolean profiler, boolean jfr, int seconds) {
   }

   @Exclude(
      types = {
            ObfuscationTypes.ACCESS_OBFUSCATION,
            ObfuscationTypes.ARITHMETIC_OBFUSCATION,
            ObfuscationTypes.FLOW_OBFUSCATION,
            ObfuscationTypes.NUMBER_OBFUSCATION,
            ObfuscationTypes.NUMBER_POOLER,
            ObfuscationTypes.REFERENCE_OBFUSCATION,
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.CALL_GRAPH_FLATTENING,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.VIRTUALIZER
      }
   )
   @Include(types = {ObfuscationTypes.DEBUG_STRIPPING, ObfuscationTypes.METHOD_INLINER})
   private static enum Set {
      NORMAL,
      ALL_OFF,
      RENDER_ONLY;
   }
}
