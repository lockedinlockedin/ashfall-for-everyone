package com.notmeower.client.render.bindings;

import com.mojang.blaze3d.platform.NativeImage.Format;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.notmeower.client.commons.Logger;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import org.lwjgl.system.MemoryUtil;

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
public final class SpriteAtlas {
   public static final int SIZE = 2048;
   private static final int MAX_SPRITE = 1024;
   private static final int HEIGHT_STEP = 8;
   private static final int STALE = 120;
   private static final Map<Object, SpriteAtlas.Entry> entries = new HashMap();
   private static final List<SpriteAtlas.Shelf> shelves = new ArrayList();
   private static int nextShelfY;
   private static int frame;
   private static GpuTexture texture;
   private static GpuTextureView view;
   private static boolean failed;
   private static final List<SpriteAtlas.Pending> pending = new ArrayList();
   private static int painted;
   private static int evicted;

   private SpriteAtlas() {
   }

   public static void frame() {
      frame++;
   }

   public static int currentFrame() {
      return frame;
   }

   public static GpuTextureView view() {
      return view;
   }

   public static boolean has(Object key) {
      SpriteAtlas.Entry have = (SpriteAtlas.Entry)entries.get(key);
      if (have == null) {
         return false;
      } else {
         have.slot.lastUsed = frame;
         return true;
      }
   }

   public static int entries() {
      return entries.size();
   }

   public static String stats() {
      return String.format(
         "sprite atlas: %d entries, %d shelves of %d px, %d painted, %d evicted", entries.size(), shelves.size(), nextShelfY, painted, evicted
      );
   }

   public static SpriteAtlas.Slot get(Object key, int width, int height, SpriteAtlas.Painter painter) {
      SpriteAtlas.Entry have = (SpriteAtlas.Entry)entries.get(key);
      if (have != null) {
         have.slot.lastUsed = frame;
         return have.slot;
      } else if (width > 0 && height > 0 && width <= 1024 && height <= 1024 && !failed) {
         SpriteAtlas.Entry fresh = allocate(key, width, height);
         if (fresh == null) {
            return null;
         } else {
            ByteBuffer pixels;
            try {
               pixels = paint(width, height, painter);
            } catch (LinkageError | RuntimeException var8) {
               Logger.error("sprite paint failed, key=" + key + ", error=" + var8);
               free(fresh);
               entries.remove(key);
               return null;
            }

            pending.add(new SpriteAtlas.Pending(fresh, pixels));
            painted++;
            return fresh.slot;
         }
      } else {
         return null;
      }
   }

   public static boolean flush() {
      if (pending.isEmpty()) {
         return texture != null && !texture.isClosed();
      } else {
         boolean encoder;
         try {
            if (ensureTexture()) {
               CommandEncoder encoderx = RenderSystem.getDevice().createCommandEncoder();

               for (SpriteAtlas.Pending paint : pending) {
                  SpriteAtlas.Entry entry = paint.entry();
                  if (entry.span.entry == entry) {
                     SpriteAtlas.Slot slot = entry.slot;
                     encoderx.writeToTexture(texture, paint.pixels(), Format.RGBA, 0, 0, slot.x(), slot.y(), slot.width(), slot.height());
                  }
               }

               return true;
            }

            encoder = false;
         } finally {
            for (SpriteAtlas.Pending paintx : pending) {
               MemoryUtil.memFree(paintx.pixels());
            }

            pending.clear();
         }

         return encoder;
      }
   }

   private static boolean ensureTexture() {
      if (texture != null && !texture.isClosed()) {
         return true;
      } else {
         try {
            GpuDevice device = RenderSystem.getDevice();
            texture = device.createTexture(() -> "AshFall sprite atlas", 5, TextureFormat.RGBA8, 2048, 2048, 1, 1);
            view = device.createTextureView(texture);
            ByteBuffer clear = MemoryUtil.memCalloc(524288);

            try {
               CommandEncoder encoder = device.createCommandEncoder();

               for (int y = 0; y < 2048; y += 64) {
                  clear.clear();
                  encoder.writeToTexture(texture, clear, Format.RGBA, 0, 0, 0, y, 2048, 64);
               }
            } finally {
               MemoryUtil.memFree(clear);
            }

            return true;
         } catch (LinkageError | RuntimeException var8) {
            failed = true;
            Logger.error("sprite atlas unavailable, error=" + var8);
            return false;
         }
      }
   }

   private static SpriteAtlas.Entry allocate(Object key, int width, int height) {
      int padded = width + 1;
      int bucket = (height + 1 + 8 - 1) / 8 * 8;
      SpriteAtlas.Entry entry = place(key, padded, width, height, bucket);
      if (entry == null) {
         evictOlderThan(frame - 120);
         entry = place(key, padded, width, height, bucket);
      }

      if (entry == null) {
         evictOlderThan(frame);
         entry = place(key, padded, width, height, bucket);
      }

      return entry;
   }

   private static SpriteAtlas.Entry place(Object key, int padded, int width, int height, int bucket) {
      for (SpriteAtlas.Shelf shelf : shelves) {
         if (shelf.height == bucket) {
            List<SpriteAtlas.Span> spans = shelf.spans;

            for (int i = 0; i < spans.size(); i++) {
               SpriteAtlas.Span span = (SpriteAtlas.Span)spans.get(i);
               if (span.entry == null && span.width >= padded) {
                  if (span.width > padded) {
                     spans.add(i + 1, new SpriteAtlas.Span(span.x + padded, span.width - padded));
                     span.width = padded;
                  }

                  SpriteAtlas.Entry entry = new SpriteAtlas.Entry(new SpriteAtlas.Slot(span.x, shelf.y, width, height), shelf, span);
                  span.entry = entry;
                  entry.slot.lastUsed = frame;
                  entries.put(key, entry);
                  return entry;
               }
            }
         }
      }

      if (nextShelfY + bucket > 2048) {
         return reclaim(bucket) ? place(key, padded, width, height, bucket) : null;
      } else {
         SpriteAtlas.Shelf shelfx = new SpriteAtlas.Shelf(nextShelfY, bucket);
         nextShelfY += bucket;
         shelves.add(shelfx);
         return place(key, padded, width, height, bucket);
      }
   }

   private static boolean reclaim(int bucket) {
      shelves.sort((a, b) -> Integer.compare(a.y, b.y));
      List<SpriteAtlas.Shelf> merged = new ArrayList(shelves.size());

      for (SpriteAtlas.Shelf shelf : shelves) {
         SpriteAtlas.Shelf last = merged.isEmpty() ? null : (SpriteAtlas.Shelf)merged.get(merged.size() - 1);
         if (last != null && empty(last) && empty(shelf) && last.y + last.height == shelf.y) {
            merged.set(merged.size() - 1, new SpriteAtlas.Shelf(last.y, last.height + shelf.height));
         } else {
            merged.add(shelf);
         }
      }

      while (!merged.isEmpty() && empty((SpriteAtlas.Shelf)merged.get(merged.size() - 1))) {
         nextShelfY = ((SpriteAtlas.Shelf)merged.remove(merged.size() - 1)).y;
      }

      shelves.clear();
      shelves.addAll(merged);
      if (nextShelfY + bucket <= 2048) {
         SpriteAtlas.Shelf shelfx = new SpriteAtlas.Shelf(nextShelfY, bucket);
         nextShelfY += bucket;
         shelves.add(shelfx);
         return true;
      } else {
         int best = -1;

         for (int i = 0; i < shelves.size(); i++) {
            SpriteAtlas.Shelf shelfx = (SpriteAtlas.Shelf)shelves.get(i);
            if (empty(shelfx) && shelfx.height >= bucket && (best < 0 || shelfx.height < ((SpriteAtlas.Shelf)shelves.get(best)).height)) {
               best = i;
            }
         }

         if (best < 0) {
            return false;
         } else {
            SpriteAtlas.Shelf old = (SpriteAtlas.Shelf)shelves.get(best);
            shelves.set(best, new SpriteAtlas.Shelf(old.y, bucket));
            if (old.height > bucket) {
               shelves.add(best + 1, new SpriteAtlas.Shelf(old.y + bucket, old.height - bucket));
            }

            return true;
         }
      }
   }

   private static boolean empty(SpriteAtlas.Shelf shelf) {
      return shelf.spans.size() == 1 && ((SpriteAtlas.Span)shelf.spans.get(0)).entry == null;
   }

   private static void evictOlderThan(int before) {
      Iterator<Map$Entry<Object, SpriteAtlas.Entry>> iterator = entries.entrySet().iterator();

      while (iterator.hasNext()) {
         SpriteAtlas.Entry entry = (SpriteAtlas.Entry)((Map$Entry)iterator.next()).getValue();
         if (entry.slot.lastUsed < before) {
            free(entry);
            iterator.remove();
            evicted++;
         }
      }
   }

   private static void free(SpriteAtlas.Entry entry) {
      entry.slot.alive = false;
      List<SpriteAtlas.Span> spans = entry.shelf.spans;
      int index = spans.indexOf(entry.span);
      if (index >= 0) {
         SpriteAtlas.Span span = entry.span;
         span.entry = null;
         if (index + 1 < spans.size() && ((SpriteAtlas.Span)spans.get(index + 1)).entry == null) {
            span.width = span.width + ((SpriteAtlas.Span)spans.get(index + 1)).width;
            spans.remove(index + 1);
         }

         if (index > 0 && ((SpriteAtlas.Span)spans.get(index - 1)).entry == null) {
            SpriteAtlas.Span before = (SpriteAtlas.Span)spans.get(index - 1);
            before.width = before.width + span.width;
            spans.remove(index);
         }
      }
   }

   private static ByteBuffer paint(int width, int height, SpriteAtlas.Painter painter) {
      int bytes = width * height * 4;
      ByteBuffer pixels = MemoryUtil.memCalloc(bytes);

      ByteBuffer var6;
      try {
         painter.paint(pixels, width, height);
         pixels.clear().limit(bytes);
         ByteBuffer done = pixels;
         pixels = null;
         var6 = done;
      } finally {
         if (pixels != null) {
            MemoryUtil.memFree(pixels);
         }
      }

      return var6;
   }

   public static void reset() {
      for (SpriteAtlas.Entry entry : entries.values()) {
         entry.slot.alive = false;
      }

      entries.clear();
      shelves.clear();
      nextShelfY = 0;

      for (SpriteAtlas.Pending paint : pending) {
         MemoryUtil.memFree(paint.pixels());
      }

      pending.clear();
      if (view != null) {
         view.close();
      }

      if (texture != null && !texture.isClosed()) {
         texture.close();
      }

      view = null;
      texture = null;
      failed = false;
   }

   public static boolean available() {
      return texture != null && !texture.isClosed();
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
   private static final class Entry {
      final SpriteAtlas.Slot slot;
      final SpriteAtlas.Shelf shelf;
      final SpriteAtlas.Span span;

      Entry(SpriteAtlas.Slot slot, SpriteAtlas.Shelf shelf, SpriteAtlas.Span span) {
         this.slot = slot;
         this.shelf = shelf;
         this.span = span;
      }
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
   public interface Painter {
      void paint(ByteBuffer var1, int var2, int var3);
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
   private record Pending(SpriteAtlas.Entry entry, ByteBuffer pixels) {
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
   private static final class Shelf {
      final int y;
      final int height;
      final List<SpriteAtlas.Span> spans = new ArrayList();

      Shelf(int y, int height) {
         this.y = y;
         this.height = height;
         this.spans.add(new SpriteAtlas.Span(0, 2048));
      }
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
   public static final class Slot {
      private final int x;
      private final int y;
      private final int width;
      private final int height;
      int lastUsed;
      boolean alive = true;

      Slot(int x, int y, int width, int height) {
         this.x = x;
         this.y = y;
         this.width = width;
         this.height = height;
      }

      public int x() {
         return this.x;
      }

      public int y() {
         return this.y;
      }

      public int width() {
         return this.width;
      }

      public int height() {
         return this.height;
      }

      public boolean touch() {
         if (!this.alive) {
            return false;
         } else {
            this.lastUsed = SpriteAtlas.frame;
            return true;
         }
      }

      public String toString() {
         return "Slot[" + this.x + "," + this.y + " " + this.width + "x" + this.height + "]";
      }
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
   private static final class Span {
      int x;
      int width;
      SpriteAtlas.Entry entry;

      Span(int x, int width) {
         this.x = x;
         this.width = width;
      }
   }
}
