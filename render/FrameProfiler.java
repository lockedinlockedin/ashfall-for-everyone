package com.notmeower.client.render;

import com.mojang.blaze3d.framegraph.FrameGraphBuilder.Inspector;
import com.notmeower.client.render.FrameProfiler.1;
import com.notmeower.client.render.FrameProfiler.Pass;
import com.notmeower.client.render.FrameProfiler.Reading;
import com.notmeower.client.render.FrameProfiler.Section;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.sun.management.ThreadMXBean;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.concurrent.ConcurrentHashMap;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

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
public final class FrameProfiler {
   private static final int DEPTH = 6;
   private static final int WINDOW = 64;
   private static final Map<String, Section> SECTIONS = new LinkedHashMap();
   private static volatile boolean enabled;
   private static volatile boolean detail;
   private static Section open;
   private static long openCpuNanos;
   private static long openAllocatedBytes;
   private static boolean queriesBroken;
   private static int framesInWindow;
   private static final int[] FRAME_START = new int[6];
   private static final int[] FRAME_END = new int[6];
   private static final boolean[] FRAME_PENDING = new boolean[6];
   private static int frameSlot;
   private static long frameCpuStart;
   private static long frameGpuNanosInWindow;
   private static long frameCpuNanosInWindow;
   private static float frameGpuMillis;
   private static float frameCpuMillis;
   private static long frameIntervalStart;
   private static long frameIntervalNanosInWindow;
   private static int frameIntervalsInWindow;
   private static float frameIntervalMillis;
   private static final FrameProfiler.Span[] SPANS = FrameProfiler.Span.values();
   private static final long[] spanStartNanos = new long[SPANS.length];
   private static final long[] spanNanosInWindow = new long[SPANS.length];
   private static final float[] spanMillis = new float[SPANS.length];
   private static final Map<String, Pass> PASSES = new LinkedHashMap();
   private static final ThreadMXBean ALLOCATION;
   private static long allocatedAtWindowStart = -1L;
   private static long gcCountAtWindowStart = -1L;
   private static long gcPauseMillisAtWindowStart;
   private static long gcConcurrentMillisAtWindowStart;
   private static long windowStartNanos;
   private static long ashfallBytesInWindow;
   private static float bytesPerFrame;
   private static float ashfallBytesPerFrame;
   private static float gcPerSecond;
   private static float gcPauseMillisPerSecond;
   private static float gcConcurrentMillisPerSecond;
   private static long heapUsedBytes;
   private static long heapCommittedBytes;
   private static long heapMaxBytes;
   private static final Map<String, Long> DETAIL = new ConcurrentHashMap();
   private static final Map<String, Float> DETAIL_MILLIS = new HashMap();
   private static final int DETAIL_ROWS = 8;

   private FrameProfiler() {
   }

   public static boolean enabled() {
      return enabled;
   }

   public static boolean toggle() {
      enabled = !enabled;
      if (!enabled) {
         release();
      }

      return enabled;
   }

   public static void reset() {
      SkijaRenderer.resetHudRefreshStats();
      SECTIONS.values().forEach(section -> {
         section.gpuNanosInWindow = 0L;
         section.cpuNanosInWindow = 0L;
         section.worstCallNanos = 0L;
         section.gpuMillis = 0.0F;
         section.cpuMillis = 0.0F;
         section.peakMillis = 0.0F;
      });
      frameGpuNanosInWindow = 0L;
      frameCpuNanosInWindow = 0L;
      frameGpuMillis = 0.0F;
      frameCpuMillis = 0.0F;
      frameIntervalStart = 0L;
      frameIntervalNanosInWindow = 0L;
      frameIntervalsInWindow = 0;
      frameIntervalMillis = 0.0F;
      Arrays.fill(spanStartNanos, 0L);
      Arrays.fill(spanNanosInWindow, 0L);
      Arrays.fill(spanMillis, 0.0F);

      for (Pass pass : PASSES.values()) {
         pass.gpuNanosInWindow = 0L;
         pass.cpuNanosInWindow = 0L;
         pass.gpuMillis = 0.0F;
         pass.cpuMillis = 0.0F;
      }

      DETAIL.clear();
      DETAIL_MILLIS.clear();
      allocatedAtWindowStart = -1L;
      gcCountAtWindowStart = -1L;
      windowStartNanos = 0L;
      ashfallBytesInWindow = 0L;
      bytesPerFrame = 0.0F;
      ashfallBytesPerFrame = 0.0F;
      gcPerSecond = 0.0F;
      gcPauseMillisPerSecond = 0.0F;
      gcConcurrentMillisPerSecond = 0.0F;
      heapUsedBytes = 0L;
      heapCommittedBytes = 0L;
      heapMaxBytes = 0L;
      framesInWindow = 0;
   }

   public static void begin(String name) {
      if (enabled && open == null) {
         beginSection(name);
      }
   }

   public static boolean tryBegin(String name) {
      if (enabled && open == null) {
         beginSection(name);
         return true;
      } else {
         return false;
      }
   }

   private static void beginSection(String name) {
      Section section = (Section)SECTIONS.computeIfAbsent(name, Section::new);
      open = section;
      openCpuNanos = System.nanoTime();
      openAllocatedBytes = threadAllocated();
      if (!queriesBroken) {
         if (section.start[section.slot] == 0) {
            section.start[section.slot] = GL15C.glGenQueries();
            section.end[section.slot] = GL15C.glGenQueries();
            if (section.start[section.slot] == 0 || section.end[section.slot] == 0) {
               queriesBroken = true;
               return;
            }
         } else if (section.pending[section.slot]) {
            collect(section, section.slot, true);
         }

         GL33C.glQueryCounter(section.start[section.slot], 36392);
      }
   }

   public static void end() {
      Section section = open;
      if (section != null) {
         open = null;
         section.cpuNanosInWindow = section.cpuNanosInWindow + (System.nanoTime() - openCpuNanos);
         if (openAllocatedBytes >= 0L) {
            long allocated = threadAllocated();
            if (allocated > openAllocatedBytes) {
               ashfallBytesInWindow = ashfallBytesInWindow + (allocated - openAllocatedBytes);
            }
         }

         if (!queriesBroken && section.end[section.slot] != 0) {
            GL33C.glQueryCounter(section.end[section.slot], 36392);
            section.pending[section.slot] = true;
            section.slot = (section.slot + 1) % 6;
            collect(section, section.slot, false);
         }
      }
   }

   public static void extractStart() {
      spanStart(FrameProfiler.Span.EXTRACT);
   }

   public static void extractEnd() {
      spanEnd(FrameProfiler.Span.EXTRACT);
   }

   public static void spanStart(FrameProfiler.Span span) {
      if (enabled) {
         spanStartNanos[span.ordinal()] = System.nanoTime();
      }
   }

   public static void spanEnd(FrameProfiler.Span span) {
      int at = span.ordinal();
      if (enabled && spanStartNanos[at] != 0L) {
         spanNanosInWindow[at] = spanNanosInWindow[at] + (System.nanoTime() - spanStartNanos[at]);
         spanStartNanos[at] = 0L;
      }
   }

   public static void frameStart() {
      if (enabled) {
         frameCpuStart = System.nanoTime();
         if (frameIntervalStart != 0L) {
            frameIntervalNanosInWindow = frameIntervalNanosInWindow + (frameCpuStart - frameIntervalStart);
            frameIntervalsInWindow++;
         }

         frameIntervalStart = frameCpuStart;
         if (!queriesBroken) {
            if (FRAME_START[frameSlot] == 0) {
               FRAME_START[frameSlot] = GL15C.glGenQueries();
               FRAME_END[frameSlot] = GL15C.glGenQueries();
               if (FRAME_START[frameSlot] == 0 || FRAME_END[frameSlot] == 0) {
                  queriesBroken = true;
                  return;
               }
            } else if (FRAME_PENDING[frameSlot]) {
               collectFrame(frameSlot, true);
            }

            GL33C.glQueryCounter(FRAME_START[frameSlot], 36392);
         }
      }
   }

   public static void frame() {
      if (enabled) {
         frameCpuNanosInWindow = frameCpuNanosInWindow + (System.nanoTime() - frameCpuStart);
         if (!queriesBroken && FRAME_END[frameSlot] != 0) {
            GL33C.glQueryCounter(FRAME_END[frameSlot], 36392);
            FRAME_PENDING[frameSlot] = true;
            frameSlot = (frameSlot + 1) % 6;
            collectFrame(frameSlot, false);
         }

         if (++framesInWindow >= 64) {
            for (Section section : SECTIONS.values()) {
               section.gpuMillis = (float)section.gpuNanosInWindow / 1000000.0F / framesInWindow;
               section.cpuMillis = (float)section.cpuNanosInWindow / 1000000.0F / framesInWindow;
               section.peakMillis = (float)section.worstCallNanos / 1000000.0F;
               section.gpuNanosInWindow = 0L;
               section.cpuNanosInWindow = 0L;
               section.worstCallNanos = 0L;
            }

            for (Pass pass : PASSES.values()) {
               pass.gpuMillis = (float)pass.gpuNanosInWindow / 1000000.0F / framesInWindow;
               pass.cpuMillis = (float)pass.cpuNanosInWindow / 1000000.0F / framesInWindow;
               pass.gpuNanosInWindow = 0L;
               pass.cpuNanosInWindow = 0L;
               pass.callsInWindow = 0;
            }

            frameGpuMillis = (float)frameGpuNanosInWindow / 1000000.0F / framesInWindow;
            frameCpuMillis = (float)frameCpuNanosInWindow / 1000000.0F / framesInWindow;
            frameGpuNanosInWindow = 0L;
            frameCpuNanosInWindow = 0L;

            for (int at = 0; at < SPANS.length; at++) {
               spanMillis[at] = (float)spanNanosInWindow[at] / 1000000.0F / framesInWindow;
               spanNanosInWindow[at] = 0L;
            }

            frameIntervalMillis = frameIntervalsInWindow == 0 ? 0.0F : (float)frameIntervalNanosInWindow / 1000000.0F / frameIntervalsInWindow;
            frameIntervalNanosInWindow = 0L;
            frameIntervalsInWindow = 0;
            closeMemoryWindow();
            if (detail) {
               DETAIL_MILLIS.clear();
               int frames = framesInWindow;
               DETAIL.forEach((name, nanos) -> DETAIL_MILLIS.put(name, (float)nanos.longValue() / 1000000.0F / frames));
            }

            DETAIL.clear();
            framesInWindow = 0;
         }
      }
   }

   public static Inspector timing(Inspector inspector) {
      return new 1(inspector);
   }

   public static void passStart(String name) {
      if (enabled && !queriesBroken) {
         Pass pass = (Pass)PASSES.computeIfAbsent(name, Pass::new);
         pass.cpuStart = System.nanoTime();
         if (pass.start[pass.slot] == 0) {
            pass.start[pass.slot] = GL15C.glGenQueries();
            pass.end[pass.slot] = GL15C.glGenQueries();
            if (pass.start[pass.slot] == 0 || pass.end[pass.slot] == 0) {
               queriesBroken = true;
               return;
            }
         } else if (pass.pending[pass.slot]) {
            collectPass(pass, pass.slot, true);
         }

         GL33C.glQueryCounter(pass.start[pass.slot], 36392);
      }
   }

   public static void passEnd(String name) {
      if (enabled && !queriesBroken) {
         Pass pass = (Pass)PASSES.get(name);
         if (pass != null && pass.cpuStart != 0L && pass.end[pass.slot] != 0) {
            pass.cpuNanosInWindow = pass.cpuNanosInWindow + (System.nanoTime() - pass.cpuStart);
            pass.cpuStart = 0L;
            pass.callsInWindow++;
            GL33C.glQueryCounter(pass.end[pass.slot], 36392);
            pass.pending[pass.slot] = true;
            pass.slot = (pass.slot + 1) % 6;
            collectPass(pass, pass.slot, false);
         }
      }
   }

   private static void collectPass(Pass pass, int slot, boolean force) {
      if (pass.pending[slot] && pass.end[slot] != 0) {
         if (force || GL15C.glGetQueryObjecti(pass.end[slot], 34919) != 0) {
            long start = GL33C.glGetQueryObjectui64(pass.start[slot], 34918);
            long end = GL33C.glGetQueryObjectui64(pass.end[slot], 34918);
            pass.pending[slot] = false;
            if (end > start) {
               pass.gpuNanosInWindow += end - start;
            }
         }
      }
   }

   private static List<String> passLines() {
      List<String> out = new ArrayList();
      PASSES.values()
         .stream()
         .filter(pass -> pass.gpuMillis > 0.0F || pass.cpuMillis > 0.0F)
         .sorted((a, b) -> Float.compare(b.gpuMillis, a.gpuMillis))
         .limit(14L)
         .forEach(pass -> out.add(String.format("pass/%-26s %6.3f gpu  %6.3f cpu", pass.name, pass.gpuMillis, pass.cpuMillis)));
      return out;
   }

   private static void collectFrame(int slot, boolean force) {
      if (FRAME_PENDING[slot] && FRAME_END[slot] != 0) {
         if (force || GL15C.glGetQueryObjecti(FRAME_END[slot], 34919) != 0) {
            long start = GL33C.glGetQueryObjectui64(FRAME_START[slot], 34918);
            long end = GL33C.glGetQueryObjectui64(FRAME_END[slot], 34918);
            FRAME_PENDING[slot] = false;
            if (end > start) {
               frameGpuNanosInWindow += end - start;
            }
         }
      }
   }

   private static void collect(Section section, int slot, boolean force) {
      if (section.end[slot] != 0 && section.pending[slot]) {
         if (force || GL15C.glGetQueryObjecti(section.end[slot], 34919) != 0) {
            long start = GL33C.glGetQueryObjectui64(section.start[slot], 34918);
            long end = GL33C.glGetQueryObjectui64(section.end[slot], 34918);
            section.pending[slot] = false;
            long nanos = Math.max(0L, end - start);
            section.gpuNanosInWindow += nanos;
            section.worstCallNanos = Math.max(section.worstCallNanos, nanos);
         }
      }
   }

   public static long cpuBegin() {
      return enabled && detail ? System.nanoTime() : 0L;
   }

   public static void cpuEnd(String name, long started) {
      if (started != 0L) {
         DETAIL.merge(name, System.nanoTime() - started, Long::sum);
      }
   }

   private static long threadAllocated() {
      return ALLOCATION == null ? -1L : ALLOCATION.getThreadAllocatedBytes(Thread.currentThread().threadId());
   }

   private static boolean stopsTheWorld(GarbageCollectorMXBean bean) {
      String name = bean.getName();
      return name.contains("Pause") ? true : !name.contains("Concurrent") && !name.contains("Cycles");
   }

   public static long[] gcCounters() {
      long count = 0L;
      long pauseMillis = 0L;
      long concurrentMillis = 0L;

      for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
         long collections = bean.getCollectionCount();
         long millis = bean.getCollectionTime();
         if (collections > 0L) {
            count += collections;
         }

         if (millis > 0L) {
            if (stopsTheWorld(bean)) {
               pauseMillis += millis;
            } else {
               concurrentMillis += millis;
            }
         }
      }

      return new long[]{count, pauseMillis, concurrentMillis};
   }

   private static void closeMemoryWindow() {
      long[] gc = gcCounters();
      long nowGcCount = gc[0];
      long nowGcPauseMillis = gc[1];
      long nowGcConcurrentMillis = gc[2];
      long allocated = threadAllocated();
      long now = System.nanoTime();
      if (allocatedAtWindowStart >= 0L && allocated >= allocatedAtWindowStart) {
         bytesPerFrame = (float)(allocated - allocatedAtWindowStart) / framesInWindow;
      }

      ashfallBytesPerFrame = (float)ashfallBytesInWindow / framesInWindow;
      if (gcCountAtWindowStart >= 0L && windowStartNanos != 0L) {
         float windowSeconds = Math.max(1.0E-4F, (float)(now - windowStartNanos) / 1.0E9F);
         gcPerSecond = (float)(nowGcCount - gcCountAtWindowStart) / windowSeconds;
         gcPauseMillisPerSecond = (float)(nowGcPauseMillis - gcPauseMillisAtWindowStart) / windowSeconds;
         gcConcurrentMillisPerSecond = (float)(nowGcConcurrentMillis - gcConcurrentMillisAtWindowStart) / windowSeconds;
      }

      Runtime runtime = Runtime.getRuntime();
      heapCommittedBytes = runtime.totalMemory();
      heapUsedBytes = heapCommittedBytes - runtime.freeMemory();
      heapMaxBytes = runtime.maxMemory();
      allocatedAtWindowStart = allocated;
      ashfallBytesInWindow = 0L;
      gcCountAtWindowStart = nowGcCount;
      gcPauseMillisAtWindowStart = nowGcPauseMillis;
      gcConcurrentMillisAtWindowStart = nowGcConcurrentMillis;
      windowStartNanos = now;
   }

   private static void release() {
      for (int i = 0; i < 6; i++) {
         if (FRAME_START[i] != 0) {
            GL15C.glDeleteQueries(FRAME_START[i]);
         }

         if (FRAME_END[i] != 0) {
            GL15C.glDeleteQueries(FRAME_END[i]);
         }

         FRAME_START[i] = 0;
         FRAME_END[i] = 0;
         FRAME_PENDING[i] = false;
      }

      frameSlot = 0;
      DETAIL.clear();
      DETAIL_MILLIS.clear();

      for (Pass pass : PASSES.values()) {
         for (int i = 0; i < 6; i++) {
            if (pass.start[i] != 0) {
               GL15C.glDeleteQueries(pass.start[i]);
            }

            if (pass.end[i] != 0) {
               GL15C.glDeleteQueries(pass.end[i]);
            }

            pass.start[i] = 0;
            pass.end[i] = 0;
            pass.pending[i] = false;
         }

         pass.slot = 0;
         pass.cpuStart = 0L;
      }

      for (Section section : SECTIONS.values()) {
         for (int i = 0; i < 6; i++) {
            if (section.start[i] != 0) {
               GL15C.glDeleteQueries(section.start[i]);
            }

            if (section.end[i] != 0) {
               GL15C.glDeleteQueries(section.end[i]);
            }

            section.start[i] = 0;
            section.end[i] = 0;
            section.pending[i] = false;
         }

         section.slot = 0;
      }

      open = null;
      framesInWindow = 0;
   }

   public static boolean detail() {
      return detail;
   }

   public static List<String> allDetailLines() {
      List<String> out = new ArrayList();
      DETAIL_MILLIS.entrySet()
         .stream()
         .sorted(Map$Entry.comparingByValue().reversed())
         .forEach(entry -> out.add(String.format("  %-28s %6.3f cpu", entry.getKey(), entry.getValue())));
      return out;
   }

   public static boolean toggleDetail() {
      detail = !detail;
      if (!detail) {
         DETAIL.clear();
         DETAIL_MILLIS.clear();
      }

      return detail;
   }

   public static Reading reading() {
      Map<String, float[]> sections = new LinkedHashMap();
      float gpuTotal = 0.0F;
      float cpuTotal = 0.0F;

      for (Section section : SECTIONS.values()) {
         gpuTotal += section.gpuMillis;
         cpuTotal += section.cpuMillis;
         sections.put(section.name, new float[]{section.gpuMillis, section.cpuMillis, section.peakMillis});
      }

      return new Reading(
         cpuTotal,
         gpuTotal,
         frameCpuMillis,
         frameGpuMillis,
         frameIntervalMillis,
         bytesPerFrame,
         ashfallBytesPerFrame,
         SkijaRenderer.hudRecordedShare(),
         sections,
         new HashMap(DETAIL_MILLIS),
         spanMillis[FrameProfiler.Span.EXTRACT.ordinal()],
         spanMillis[FrameProfiler.Span.TASKS.ordinal()],
         spanMillis[FrameProfiler.Span.TICK.ordinal()],
         spanMillis[FrameProfiler.Span.UPDATE.ordinal()],
         spanMillis[FrameProfiler.Span.PRESENT.ordinal()]
      );
   }

   public static List<String> lines() {
      List<String> out = new ArrayList();
      float gpuTotal = 0.0F;
      float cpuTotal = 0.0F;

      for (Section section : SECTIONS.values()) {
         gpuTotal += section.gpuMillis;
         cpuTotal += section.cpuMillis;
         out.add(String.format("%-10s %6.3f gpu  %6.3f cpu  %6.3f worst", section.name, section.gpuMillis, section.cpuMillis, section.peakMillis));
      }

      out.add(String.format("%-10s %6.3f gpu  %6.3f cpu", "ashfall", gpuTotal, cpuTotal));
      out.add(String.format("%-10s %6.3f gpu  %6.3f cpu   <- the render() span", "FRAME", frameGpuMillis, frameCpuMillis));
      float spansTotal = 0.0F;

      for (FrameProfiler.Span span : SPANS) {
         float millis = spanMillis[span.ordinal()];
         spansTotal += millis;
         out.add(String.format("%-10s %6s      %6.3f cpu   <- %s", span.row, "", millis, span.note));
      }

      if (frameIntervalMillis > 0.0F) {
         out.add(
            String.format(
               "%-10s %6.3f ms  (%.0f fps)   outside render and the spans: %6.3f ms",
               "interval",
               frameIntervalMillis,
               1000.0F / frameIntervalMillis,
               Math.max(0.0F, frameIntervalMillis - frameCpuMillis - spansTotal)
            )
         );
      }

      if (frameGpuMillis > 0.0F || frameCpuMillis > 0.0F) {
         boolean gpuBound = frameGpuMillis >= frameCpuMillis;
         float share = 100.0F * (gpuBound ? gpuTotal / Math.max(frameGpuMillis, 1.0E-4F) : cpuTotal / Math.max(frameCpuMillis, 1.0E-4F));
         out.add(String.format("%-10s %s-bound; ashfall is %.0f%% of it", "", gpuBound ? "gpu" : "cpu", share));
      }

      out.add(SkijaRenderer.hudRefreshStats());
      out.add(SkijaRenderer.hudLiveStats());
      if (detail) {
         List<String> passes = passLines();
         if (passes.isEmpty()) {
            out.add("passes     none timed (presence off, no window closed yet, or the frame graph inspector hook did not apply)");
         } else {
            out.addAll(passes);
         }
      }

      if (ALLOCATION == null) {
         out.add("no allocation counter on this jvm");
      } else {
         out.add(String.format("%-10s %6.1f kb/frame thread  %6.1f kb/frame ashfall", "memory", bytesPerFrame / 1024.0F, ashfallBytesPerFrame / 1024.0F));
      }

      if (heapMaxBytes > 0L) {
         out.add(String.format("%-10s %5d mb used  %5d mb committed  %5d mb max", "heap", heapUsedBytes >> 20, heapCommittedBytes >> 20, heapMaxBytes >> 20));
      }

      out.add(String.format("%-10s %5.1f /s  %6.2f ms/s paused  %6.2f ms/s concurrent", "gc", gcPerSecond, gcPauseMillisPerSecond, gcConcurrentMillisPerSecond));
      if (!DETAIL_MILLIS.isEmpty()) {
         DETAIL_MILLIS.entrySet()
            .stream()
            .sorted(Map$Entry.comparingByValue().reversed())
            .limit(8L)
            .forEach(entry -> out.add(String.format("  %-24s %6.3f cpu", entry.getKey(), entry.getValue())));
      } else if (detail) {
         out.add("  (per-module breakdown settling)");
      }

      if (queriesBroken) {
         out.add("no gpu timer on this driver; cpu figures only");
      }

      return out;
   }

   public static void render(float screenWidth) {
      if (enabled) {
         List<String> lines = lines();
         float size = 8.0F;
         float padding = 6.0F;
         float lineHeight = size + 3.0F;
         float width = 0.0F;

         for (String line : lines) {
            width = Math.max(width, SkijaRenderer.textWidth(line, size));
         }

         width += padding * 2.0F;
         float height = lines.size() * lineHeight + padding * 2.0F;
         float x = screenWidth - width - 4.0F;
         SkijaRenderer.rect(x, 4.0F, width, height, -1072689132, 4.0F);
         float textY = 4.0F + padding;

         for (String line : lines) {
            SkijaRenderer.text(line, x + padding, textY, size, -2564375);
            textY += lineHeight;
         }
      }
   }

   static {
      ALLOCATION = ManagementFactory.getThreadMXBean() instanceof ThreadMXBean bean ? bean : null;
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
   public static enum Span {
      EXTRACT("extract", "extract(): entities, gui, level (chunk builds)"),
      TASKS("tasks", "packets applied + scheduled tasks"),
      TICK("tick", "client tick(s), amortised"),
      UPDATE("update", "light + camera + terrain (sodium) + pick"),
      PRESENT("present", "blit + swap (a wait here is the driver/gpu)");

      final String row;
      final String note;

      private Span(String row, String note) {
         this.row = row;
         this.note = note;
      }
   }
}
