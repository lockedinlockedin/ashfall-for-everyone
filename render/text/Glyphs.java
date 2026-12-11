package com.notmeower.client.render.text;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.render.bindings.SkijaFont;
import com.notmeower.client.render.bindings.SpriteAtlas;
import com.notmeower.client.render.bindings.SpriteAtlas$Slot;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.providers.FreeTypeUtil;
import org.lwjgl.CLongBuffer;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Bitmap;
import org.lwjgl.util.freetype.FT_BitmapGlyph;
import org.lwjgl.util.freetype.FT_Bitmap_Size;
import org.lwjgl.util.freetype.FT_Color;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FT_GlyphSlot;
import org.lwjgl.util.freetype.FT_LayerIterator;
import org.lwjgl.util.freetype.FT_Palette_Data;
import org.lwjgl.util.freetype.FT_Vector;
import org.lwjgl.util.freetype.FreeType;
import org.lwjgl.util.freetype.FT_Bitmap_Size.Buffer;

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
public final class Glyphs {
   private static int faces;
   private static final Map<SkijaFont, Glyphs.Face> bundled = new HashMap();
   public static final int PHASES = 4;
   private static final Long2ObjectOpenHashMap<Glyphs.Glyph> glyphs = new Long2ObjectOpenHashMap();
   private static final Long2IntOpenHashMap refusedAt = new Long2IntOpenHashMap();
   private static final int RETRY_REFUSED = 20;
   private static boolean refused;
   private static final float HINT_UP_TO = 24.0F;
   public static final float VANILLA_BASELINE = 7.0F;
   private static int closedFaces;
   private static int sweptAt;
   private static final int LAYOUT_CACHE = 4096;
   private static final Map<Glyphs.LayoutKey, Glyphs.Layout> layouts = new LinkedHashMap<Glyphs.LayoutKey, Glyphs.Layout>(4096, 0.75F, true) {
      protected boolean removeEldestEntry(Entry<Glyphs.LayoutKey, Glyphs.Layout> eldest) {
         return this.size() > 4096;
      }
   };

   private Glyphs() {
   }

   static Glyphs.Face faceFor(SkijaFont font) {
      Glyphs.Face known = (Glyphs.Face)bundled.get(font);
      if (known != null) {
         return known;
      } else if (bundled.containsKey(font)) {
         return null;
      } else {
         Glyphs.Face made = null;

         try {
            ByteBuffer bytes = font.buffer();
            made = open(font.name(), bytes);
         } catch (RuntimeException | IOException var4) {
            Logger.error("font " + font.name() + " could not be opened: " + var4);
         }

         bundled.put(font, made);
         return made;
      }
   }

   static Glyphs.Face open(String name, ByteBuffer bytes) {
      synchronized (FreeTypeUtil.LIBRARY_LOCK) {
         MemoryStack stack = MemoryStack.stackPush();

         Glyphs.Face var11;
         label53: {
            try {
               PointerBuffer pointer = stack.mallocPointer(1);
               int error = FreeType.FT_New_Memory_Face(FreeTypeUtil.getLibrary(), bytes, 0L, pointer);
               if (error != 0) {
                  Logger.error("font " + name + " refused by FreeType: " + FreeType.FT_Error_String(error));
                  var11 = null;
                  break label53;
               }

               var11 = new Glyphs.Face(name, FT_Face.create(pointer.get(0)), bytes);
            } catch (Throwable var9) {
               if (stack != null) {
                  try {
                     stack.close();
                  } catch (Throwable var8) {
                     var9.addSuppressed(var8);
                  }
               }

               throw var9;
            }

            if (stack != null) {
               stack.close();
            }

            return var11;
         }

         if (stack != null) {
            stack.close();
         }

         return var11;
      }
   }

   static Glyphs.Face openFile(String name, String path) {
      synchronized (FreeTypeUtil.LIBRARY_LOCK) {
         Glyphs.Face var12;
         try {
            MemoryStack stack = MemoryStack.stackPush();

            label71: {
               try {
                  PointerBuffer pointer = stack.mallocPointer(1);
                  int error = FreeType.FT_New_Face(FreeTypeUtil.getLibrary(), path, 0L, pointer);
                  if (error == 0) {
                     var12 = new Glyphs.Face(name, FT_Face.create(pointer.get(0)), null);
                     break label71;
                  }

                  var12 = null;
               } catch (Throwable var9) {
                  if (stack != null) {
                     try {
                        stack.close();
                     } catch (Throwable var8) {
                        var9.addSuppressed(var8);
                     }
                  }

                  throw var9;
               }

               if (stack != null) {
                  stack.close();
               }

               return var12;
            }

            if (stack != null) {
               stack.close();
            }
         } catch (RuntimeException var10) {
            return null;
         }

         return var12;
      }
   }

   static void close(Glyphs.Face face) {
      if (face != null) {
         synchronized (layouts) {
            face.closed = true;
            closedFaces++;
         }

         synchronized (FreeTypeUtil.LIBRARY_LOCK) {
            FreeType.FT_Done_Face(face.face);
            if (face.palette != null) {
               face.palette.free();
               face.palette = null;
               face.paletteColours = 0L;
            }
         }
      }
   }

   static void setSize(Glyphs.Face face, float pixels) {
      long size = Math.max(1L, Math.round(pixels * 64.0F));
      if (face.currentSize != size) {
         if (face.scalable) {
            FreeType.FT_Set_Char_Size(face.face, 0L, size, 72, 72);
         } else {
            int count = face.face.num_fixed_sizes();
            Buffer strikes = face.face.available_sizes();
            int chosen = -1;
            int best = Integer.MAX_VALUE;
            int largest = -1;
            int largestPpem = -1;
            if (strikes != null) {
               for (int i = 0; i < count; i++) {
                  int ppem = (int)(((FT_Bitmap_Size)strikes.get(i)).y_ppem() >> 6);
                  if (ppem >= pixels && ppem < best) {
                     best = ppem;
                     chosen = i;
                  }

                  if (ppem > largestPpem) {
                     largestPpem = ppem;
                     largest = i;
                  }
               }
            }

            if (chosen < 0) {
               chosen = largest;
            }

            if (chosen >= 0) {
               FreeType.FT_Select_Size(face.face, chosen);
            }
         }

         face.currentSize = size;
      }
   }

   public static float ascent(SkijaFont font, float size) {
      Glyphs.Face face = faceFor(font);
      return face != null && face.unitsPerEm > 0 ? -face.ascender * size / face.unitsPerEm : -size * 0.93F;
   }

   public static float descent(SkijaFont font, float size) {
      Glyphs.Face face = faceFor(font);
      return face != null && face.unitsPerEm > 0 ? -face.descender * size / face.unitsPerEm : size * 0.24F;
   }

   public static float capHeight(SkijaFont font, float size) {
      Glyphs.Face face = faceFor(font);
      if (face != null && face.unitsPerEm > 0) {
         if (face.capHeightUnits < 0) {
            face.capHeightUnits = 0;
            synchronized (FreeTypeUtil.LIBRARY_LOCK) {
               int index = face.glyphIndex(72);
               if (index != 0 && FreeType.FT_Load_Glyph(face.face, index, 1) == 0) {
                  FT_GlyphSlot slot = face.face.glyph();
                  if (slot != null) {
                     face.capHeightUnits = (int)slot.metrics().horiBearingY();
                  }
               }
            }
         }

         return face.capHeightUnits * size / face.unitsPerEm;
      } else {
         return size * 0.7F;
      }
   }

   private static long key(Glyphs.Face face, long size, int index, int phase, boolean colour, int outline) {
      return (face.id & 1048575L) << 44
         | (Math.min(size, 65535L) & 65535L) << 28
         | (index & 65535L) << 12
         | (long)(phase & 3) << 10
         | (colour ? 512L : 0L)
         | Math.min(outline, 511) & 511L;
   }

   public static Glyphs.Glyph glyph(Glyphs.Face face, float pixels, int index, int phase, boolean colour, int outline) {
      long size = Math.max(1L, Math.round(pixels * 64.0F));
      long key = key(face, size, index, phase, colour, outline);
      Glyphs.Glyph known = (Glyphs.Glyph)glyphs.get(key);
      if (known != null) {
         if (known.slot == null) {
            int refusedOn = refusedAt.getOrDefault(key, Integer.MIN_VALUE);
            if (refusedOn == Integer.MIN_VALUE || SpriteAtlas.currentFrame() - refusedOn < 20) {
               return known;
            }

            refusedAt.remove(key);
         } else if (known.slot.touch()) {
            return known;
         }

         glyphs.remove(key);
      }

      if (face.closed) {
         return new Glyphs.Glyph(null, 0, 0, 0.0F, false);
      } else {
         Glyphs.Glyph made;
         synchronized (FreeTypeUtil.LIBRARY_LOCK) {
            refused = false;

            try {
               made = bake(face, pixels, key, index, phase, colour, outline);
            } catch (RuntimeException var15) {
               Logger.error("glyph " + index + " of " + face.name + " failed to bake: " + var15);
               made = new Glyphs.Glyph(null, 0, 0, 0.0F, false);
            }

            if (refused) {
               refusedAt.put(key, SpriteAtlas.currentFrame());
            }
         }

         glyphs.put(key, made);
         return made;
      }
   }

   private static Glyphs.Glyph bake(Glyphs.Face face, float pixels, Object key, int index, int phase, boolean colour, int outline) {
      setSize(face, pixels);

      try {
         MemoryStack stack = MemoryStack.stackPush();

         Glyphs.Glyph var31;
         label305: {
            Glyphs.Glyph coloured;
            label306: {
               label307: {
                  Glyphs.Glyph var32;
                  label308: {
                     Glyphs.Glyph var34;
                     label309: {
                        Glyphs.Glyph var35;
                        label310: {
                           Glyphs.Glyph var20;
                           label311: {
                              try {
                                 FT_Vector delta = FT_Vector.malloc(stack).set(phase * 16L, 0L);
                                 FreeType.FT_Set_Transform(face.face, null, delta);
                                 if (face.colour && (colour || !face.scalable)) {
                                    coloured = bakeColour(face, pixels, key, index, phase);
                                    if (coloured != null) {
                                       var31 = coloured;
                                       break label305;
                                    }
                                 }

                                 if (outline > 0) {
                                    coloured = bakeOutline(face, key, index, outline);
                                    break label306;
                                 }

                                 int flags = 4 | hinting(face);
                                 if (FreeType.FT_Load_Glyph(face.face, index, flags) != 0) {
                                    var31 = new Glyphs.Glyph(null, 0, 0, 0.0F, false);
                                    break label307;
                                 }

                                 FT_GlyphSlot slot = face.face.glyph();
                                 if (slot == null) {
                                    var32 = new Glyphs.Glyph(null, 0, 0, 0.0F, false);
                                    break label308;
                                 }

                                 float advance = (float)slot.linearHoriAdvance() / 65536.0F;
                                 FT_Bitmap bitmap = slot.bitmap();
                                 int width = bitmap.width();
                                 int rows = bitmap.rows();
                                 if (width > 0 && rows > 0) {
                                    if (bitmap.pixel_mode() != 2) {
                                       var34 = new Glyphs.Glyph(null, 0, 0, advance, false);
                                       break label309;
                                    }

                                    int pitch = bitmap.pitch();
                                    ByteBuffer source = bitmap.buffer(Math.abs(pitch) * rows);
                                    if (source == null) {
                                       var35 = new Glyphs.Glyph(null, 0, 0, advance, false);
                                       break label310;
                                    }

                                    long from = MemoryUtil.memAddress(source);
                                    SpriteAtlas$Slot placed = SpriteAtlas.get(key, width, rows, (pixels_, w, h) -> copyGray(from, pitch, w, h, pixels_));
                                    if (placed == null) {
                                       refused = true;
                                    }

                                    var20 = new Glyphs.Glyph(placed, slot.bitmap_left(), slot.bitmap_top(), advance, false);
                                    break label311;
                                 }

                                 var34 = new Glyphs.Glyph(null, 0, 0, advance, false);
                              } catch (Throwable var26) {
                                 if (stack != null) {
                                    try {
                                       stack.close();
                                    } catch (Throwable var25) {
                                       var26.addSuppressed(var25);
                                    }
                                 }

                                 throw var26;
                              }

                              if (stack != null) {
                                 stack.close();
                              }

                              return var34;
                           }

                           if (stack != null) {
                              stack.close();
                           }

                           return var20;
                        }

                        if (stack != null) {
                           stack.close();
                        }

                        return var35;
                     }

                     if (stack != null) {
                        stack.close();
                     }

                     return var34;
                  }

                  if (stack != null) {
                     stack.close();
                  }

                  return var32;
               }

               if (stack != null) {
                  stack.close();
               }

               return var31;
            }

            if (stack != null) {
               stack.close();
            }

            return coloured;
         }

         if (stack != null) {
            stack.close();
         }

         return var31;
      } finally {
         FreeType.FT_Set_Transform(face.face, null, null);
      }
   }

   private static void copyGray(long from, int pitch, int width, int height, ByteBuffer out) {
      long to = MemoryUtil.memAddress(out);

      for (int y = 0; y < height; y++) {
         long row = from + (pitch >= 0 ? y * pitch : (height - 1 - y) * -pitch);
         long dest = to + (long)y * width * 4L;

         for (int x = 0; x < width; x++) {
            byte c = MemoryUtil.memGetByte(row + x);
            MemoryUtil.memPutByte(dest + x * 4L, c);
            MemoryUtil.memPutByte(dest + x * 4L + 1L, c);
            MemoryUtil.memPutByte(dest + x * 4L + 2L, c);
            MemoryUtil.memPutByte(dest + x * 4L + 3L, c);
         }
      }
   }

   private static int hinting(Glyphs.Face face) {
      return (float)face.currentSize > 1536.0F ? 2 : FreeType.FT_FT_LOAD_TARGET_LIGHT;
   }

   private static Glyphs.Glyph bakeOutline(Glyphs.Face face, Object key, int index, int radius) {
      if (FreeType.FT_Load_Glyph(face.face, index, 8 | hinting(face)) != 0) {
         return new Glyphs.Glyph(null, 0, 0, 0.0F, false);
      } else {
         FT_GlyphSlot slot = face.face.glyph();
         if (slot == null) {
            return new Glyphs.Glyph(null, 0, 0, 0.0F, false);
         } else {
            float advance = (float)slot.linearHoriAdvance() / 65536.0F;
            MemoryStack stack = MemoryStack.stackPush();

            Glyphs.Glyph var35;
            label330: {
               Glyphs.Glyph var36;
               label331: {
                  Glyphs.Glyph var38;
                  label332: {
                     label333: {
                        Glyphs.Glyph var40;
                        label334: {
                           Glyphs.Glyph var20;
                           label335: {
                              Glyphs.Glyph pitch;
                              try {
                                 PointerBuffer glyph = stack.mallocPointer(1);
                                 if (FreeType.FT_Get_Glyph(slot, glyph) != 0) {
                                    var35 = new Glyphs.Glyph(null, 0, 0, advance, false);
                                    break label330;
                                 }

                                 PointerBuffer strokerPointer = stack.mallocPointer(1);
                                 if (FreeType.FT_Stroker_New(FreeTypeUtil.getLibrary(), strokerPointer) != 0) {
                                    FreeType.nFT_Done_Glyph(glyph.get(0));
                                    var36 = new Glyphs.Glyph(null, 0, 0, advance, false);
                                    break label331;
                                 }

                                 long stroker = strokerPointer.get(0);

                                 try {
                                    FreeType.FT_Stroker_Set(stroker, radius, 1, 0, 0L);
                                    if (FreeType.FT_Glyph_Stroke(glyph, stroker, true) != 0) {
                                       FreeType.nFT_Done_Glyph(glyph.get(0));
                                       var38 = new Glyphs.Glyph(null, 0, 0, advance, false);
                                       break label332;
                                    }

                                    if (FreeType.FT_Glyph_To_Bitmap(glyph, 0, null, true) != 0) {
                                       FreeType.nFT_Done_Glyph(glyph.get(0));
                                       var38 = new Glyphs.Glyph(null, 0, 0, advance, false);
                                       break label333;
                                    }

                                    FT_BitmapGlyph bitmapGlyph = FT_BitmapGlyph.create(glyph.get(0));

                                    try {
                                       FT_Bitmap bitmap = bitmapGlyph.bitmap();
                                       int width = bitmap.width();
                                       int rows = bitmap.rows();
                                       if (width > 0 && rows > 0 && bitmap.pixel_mode() == 2) {
                                          int pitchx = bitmap.pitch();
                                          ByteBuffer source = bitmap.buffer(Math.abs(pitchx) * rows);
                                          if (source == null) {
                                             var40 = new Glyphs.Glyph(null, 0, 0, advance, false);
                                             break label334;
                                          }

                                          long from = MemoryUtil.memAddress(source);
                                          SpriteAtlas$Slot placed = SpriteAtlas.get(key, width, rows, (pixels_, w, h) -> copyGray(from, pitch, w, h, pixels_));
                                          if (placed == null) {
                                             refused = true;
                                          }

                                          var20 = new Glyphs.Glyph(placed, bitmapGlyph.left(), bitmapGlyph.top(), advance, false);
                                          break label335;
                                       }

                                       pitch = new Glyphs.Glyph(null, 0, 0, advance, false);
                                    } finally {
                                       FreeType.nFT_Done_Glyph(glyph.get(0));
                                    }
                                 } finally {
                                    FreeType.FT_Stroker_Done(stroker);
                                 }
                              } catch (Throwable var34) {
                                 if (stack != null) {
                                    try {
                                       stack.close();
                                    } catch (Throwable var31) {
                                       var34.addSuppressed(var31);
                                    }
                                 }

                                 throw var34;
                              }

                              if (stack != null) {
                                 stack.close();
                              }

                              return pitch;
                           }

                           if (stack != null) {
                              stack.close();
                           }

                           return var20;
                        }

                        if (stack != null) {
                           stack.close();
                        }

                        return var40;
                     }

                     if (stack != null) {
                        stack.close();
                     }

                     return var38;
                  }

                  if (stack != null) {
                     stack.close();
                  }

                  return var38;
               }

               if (stack != null) {
                  stack.close();
               }

               return var36;
            }

            if (stack != null) {
               stack.close();
            }

            return var35;
         }
      }
   }

   private static Glyphs.Glyph bakeColour(Glyphs.Face face, float pixels, Object key, int index, int phase) {
      MemoryStack stack = MemoryStack.stackPush();

      Glyphs.Glyph var28;
      label84: {
         try {
            FT_LayerIterator iterator = FT_LayerIterator.calloc(stack);
            IntBuffer layerGlyph = stack.mallocInt(1);
            IntBuffer layerColour = stack.mallocInt(1);
            List<int[]> layers = new ArrayList();

            while (FreeType.FT_Get_Color_Glyph_Layer(face.face, index, layerGlyph, layerColour, iterator)) {
               layers.add(new int[]{layerGlyph.get(0), layerColour.get(0)});
            }

            if (!layers.isEmpty()) {
               var28 = bakeLayers(face, key, layers);
               break label84;
            }
         } catch (Throwable var22) {
            if (stack != null) {
               try {
                  stack.close();
               } catch (Throwable var21) {
                  var22.addSuppressed(var21);
               }
            }

            throw var22;
         }

         if (stack != null) {
            stack.close();
         }

         if (face.scalable) {
            return null;
         }

         if (FreeType.FT_Load_Glyph(face.face, index, 1048580) != 0) {
            return null;
         }

         FT_GlyphSlot slot = face.face.glyph();
         if (slot == null) {
            return null;
         }

         FT_Bitmap bitmap = slot.bitmap();
         if (bitmap.pixel_mode() != 7) {
            return null;
         }

         int width = bitmap.width();
         int rows = bitmap.rows();
         if (width > 0 && rows > 0) {
            int pitch = bitmap.pitch();
            ByteBuffer source = bitmap.buffer(Math.abs(pitch) * rows);
            if (source == null) {
               return null;
            }

            float strike = face.face.size().metrics().y_ppem();
            float scale = strike > 0.0F ? pixels / strike : 1.0F;
            int outWidth = Math.max(1, Math.round(width * scale));
            int outHeight = Math.max(1, Math.round(rows * scale));
            long from = MemoryUtil.memAddress(source);
            float sx = (float)width / outWidth;
            float sy = (float)rows / outHeight;
            SpriteAtlas$Slot placed = SpriteAtlas.get(key, outWidth, outHeight, (pixels_, w, h) -> {
               long to = MemoryUtil.memAddress(pixels_);

               for (int y = 0; y < h; y++) {
                  for (int x = 0; x < w; x++) {
                     int x0 = (int)(x * sx);
                     int x1 = Math.max(x0 + 1, (int)((x + 1) * sx));
                     int y0 = (int)(y * sy);
                     int y1 = Math.max(y0 + 1, (int)((y + 1) * sy));
                     int r = 0;
                     int g = 0;
                     int b = 0;
                     int a = 0;
                     int n = 0;

                     for (int yy = y0; yy < y1 && yy < rows; yy++) {
                        long row = from + (pitch >= 0 ? yy * pitch : (rows - 1 - yy) * -pitch);

                        for (int xx = x0; xx < x1 && xx < width; xx++) {
                           long p = row + xx * 4L;
                           b += MemoryUtil.memGetByte(p) & 255;
                           g += MemoryUtil.memGetByte(p + 1L) & 255;
                           r += MemoryUtil.memGetByte(p + 2L) & 255;
                           a += MemoryUtil.memGetByte(p + 3L) & 255;
                           n++;
                        }
                     }

                     if (n != 0) {
                        long d = to + ((long)y * w + x) * 4L;
                        MemoryUtil.memPutByte(d, (byte)(r / n));
                        MemoryUtil.memPutByte(d + 1L, (byte)(g / n));
                        MemoryUtil.memPutByte(d + 2L, (byte)(b / n));
                        MemoryUtil.memPutByte(d + 3L, (byte)(a / n));
                     }
                  }
               }
            });
            if (placed == null) {
               refused = true;
            }

            float advance = (float)slot.advance().x() / 64.0F * scale;
            return new Glyphs.Glyph(placed, Math.round(slot.bitmap_left() * scale), Math.round(slot.bitmap_top() * scale), advance, true);
         }

         return null;
      }

      if (stack != null) {
         stack.close();
      }

      return var28;
   }

   private static Glyphs.Glyph bakeLayers(Glyphs.Face face, Object key, List<int[]> layers) {
      if (face.palette == null) {
         face.palette = FT_Palette_Data.calloc();
         if (FreeType.FT_Palette_Data_Get(face.face, face.palette) == 0 && (face.palette.num_palettes() & '\uffff') > 0) {
            MemoryStack stack = MemoryStack.stackPush();

            try {
               PointerBuffer colours = stack.mallocPointer(1);
               if (FreeType.FT_Palette_Select(face.face, (short)0, colours) == 0) {
                  face.paletteColours = colours.get(0);
               }
            } catch (Throwable var35) {
               if (stack != null) {
                  try {
                     stack.close();
                  } catch (Throwable var33) {
                     var35.addSuppressed(var33);
                  }
               }

               throw var35;
            }

            if (stack != null) {
               stack.close();
            }
         }
      }

      int flags = 4 | hinting(face);
      List<long[]> masks = new ArrayList();
      List<ByteBuffer> pixels = new ArrayList();
      int minX = Integer.MAX_VALUE;
      int minY = Integer.MAX_VALUE;
      int maxX = Integer.MIN_VALUE;
      int maxY = Integer.MIN_VALUE;
      float advance = 0.0F;

      Object var38;
      try {
         for (int[] layer : layers) {
            if (FreeType.FT_Load_Glyph(face.face, layer[0], flags) == 0) {
               FT_GlyphSlot slot = face.face.glyph();
               if (slot != null) {
                  if (advance == 0.0F) {
                     advance = (float)slot.linearHoriAdvance() / 65536.0F;
                  }

                  FT_Bitmap bitmap = slot.bitmap();
                  int width = bitmap.width();
                  int rows = bitmap.rows();
                  if (width > 0 && rows > 0 && bitmap.pixel_mode() == 2) {
                     int pitch = bitmap.pitch();
                     ByteBuffer source = bitmap.buffer(Math.abs(pitch) * rows);
                     if (source != null) {
                        ByteBuffer copy = MemoryUtil.memAlloc(width * rows);
                        long from = MemoryUtil.memAddress(source);
                        long to = MemoryUtil.memAddress(copy);

                        for (int y = 0; y < rows; y++) {
                           MemoryUtil.memCopy(from + (pitch >= 0 ? y * pitch : (rows - 1 - y) * -pitch), to + (long)y * width, width);
                        }

                        int left = slot.bitmap_left();
                        int top = slot.bitmap_top();
                        int colour = layerColour(face, layer[1]);
                        masks.add(new long[]{left, top, width, rows, colour});
                        pixels.add(copy);
                        minX = Math.min(minX, left);
                        maxX = Math.max(maxX, left + width);
                        minY = Math.min(minY, top - rows);
                        maxY = Math.max(maxY, top);
                     }
                  }
               }
            }
         }

         if (!masks.isEmpty()) {
            int outWidth = maxX - minX;
            int outHeight = maxY - minY;
            int originX = minX;
            int originTop = maxY;
            SpriteAtlas$Slot placed = SpriteAtlas.get(key, outWidth, outHeight, (out, w, h) -> {
               long tox = MemoryUtil.memAddress(out);

               for (int i = 0; i < masks.size(); i++) {
                  long[] m = (long[])masks.get(i);
                  long fromx = MemoryUtil.memAddress((ByteBuffer)pixels.get(i));
                  int leftx = (int)m[0];
                  int topx = (int)m[1];
                  int width = (int)m[2];
                  int rowsx = (int)m[3];
                  int colourx = (int)m[4];
                  int cr = colourx >> 16 & 0xFF;
                  int cg = colourx >> 8 & 0xFF;
                  int cb = colourx & 0xFF;
                  int ca = colourx >>> 24;

                  for (int y = 0; y < rowsx; y++) {
                     int oy = originTop - topx + y;

                     for (int x = 0; x < width; x++) {
                        int ox = leftx - originX + x;
                        int mask = MemoryUtil.memGetByte(fromx + (long)y * width + x) & 255;
                        if (mask != 0) {
                           int sa = mask * ca / 255;
                           if (sa != 0) {
                              long d = tox + ((long)oy * w + ox) * 4L;
                              int sr = cr * sa / 255;
                              int sg = cg * sa / 255;
                              int sb = cb * sa / 255;
                              int dr = MemoryUtil.memGetByte(d) & 255;
                              int dg = MemoryUtil.memGetByte(d + 1L) & 255;
                              int db = MemoryUtil.memGetByte(d + 2L) & 255;
                              int da = MemoryUtil.memGetByte(d + 3L) & 255;
                              int inv = 255 - sa;
                              MemoryUtil.memPutByte(d, (byte)Math.min(255, sr + dr * inv / 255));
                              MemoryUtil.memPutByte(d + 1L, (byte)Math.min(255, sg + dg * inv / 255));
                              MemoryUtil.memPutByte(d + 2L, (byte)Math.min(255, sb + db * inv / 255));
                              MemoryUtil.memPutByte(d + 3L, (byte)Math.min(255, sa + da * inv / 255));
                           }
                        }
                     }
                  }
               }
            });
            if (placed == null) {
               refused = true;
            }

            return new Glyphs.Glyph(placed, originX, originTop, advance, true);
         }

         var38 = null;
      } finally {
         for (ByteBuffer copy : pixels) {
            MemoryUtil.memFree(copy);
         }
      }

      return (Glyphs.Glyph)var38;
   }

   private static int layerColour(Glyphs.Face face, int paletteIndex) {
      if (paletteIndex != 65535 && face.paletteColours != 0L && face.palette != null && paletteIndex < (face.palette.num_palette_entries() & '\uffff')) {
         FT_Color colour = FT_Color.create(face.paletteColours + paletteIndex * 4L);
         return (colour.alpha() & 0xFF) << 24 | (colour.red() & 0xFF) << 16 | (colour.green() & 0xFF) << 8 | colour.blue() & 0xFF;
      } else {
         return -16777216;
      }
   }

   public static float vanillaScale(SkijaFont font, float size) {
      return capHeight(font, size) / 7.0F;
   }

   public static Glyphs.Layout layout(String text, SkijaFont font, float size) {
      Glyphs.LayoutKey key = new Glyphs.LayoutKey(text, font, size);
      synchronized (layouts) {
         if (sweptAt != closedFaces) {
            Iterator<Glyphs.Layout> cached = layouts.values().iterator();

            while (cached.hasNext()) {
               if (((Glyphs.Layout)cached.next()).stale()) {
                  cached.remove();
               }
            }

            sweptAt = closedFaces;
         }

         Glyphs.Layout known = (Glyphs.Layout)layouts.get(key);
         if (known != null) {
            return known;
         }
      }

      Glyphs.Layout made;
      synchronized (FreeTypeUtil.LIBRARY_LOCK) {
         made = computeLayout(text, font, size);
      }

      synchronized (layouts) {
         if (!made.stale()) {
            layouts.put(key, made);
         }

         return made;
      }
   }

   private static Glyphs.Layout computeLayout(String text, SkijaFont font, float size) {
      Glyphs.Face primary = faceFor(font);
      List<Glyphs.Placed> out = new ArrayList(text.length());
      if (primary == null) {
         return new Glyphs.Layout(out, 0.0F);
      } else {
         float pen = 0.0F;
         int length = text.length();
         int index = 0;

         while (index < length) {
            int codePoint = text.codePointAt(index);
            int start = index;
            index += Character.charCount(codePoint);
            if (!joinsRun(codePoint)) {
               int end = index;
               boolean afterJoiner = false;
               boolean flag = false;
               boolean regional = codePoint >= 127462 && codePoint <= 127487;

               while (end < length) {
                  int next = text.codePointAt(end);
                  int after = end + Character.charCount(next);
                  if (joinsRun(next)) {
                     afterJoiner = next == 8205;
                     end = after;
                  } else if (afterJoiner) {
                     afterJoiner = false;
                     end = after;
                  } else {
                     if (!regional || flag || end != index || next < 127462 || next > 127487) {
                        break;
                     }

                     flag = true;
                     end = after;
                  }
               }

               boolean colour = false;
               int i = index;

               while (i < end) {
                  int c = text.codePointAt(i);
                  i += Character.charCount(c);
                  if (c == 65039) {
                     colour = true;
                     break;
                  }
               }

               index = end;
               Glyphs.Face face = SystemFonts.faceFor(codePoint, colour, primary);
               if (face.closed) {
                  face = primary;
               }

               boolean shaped = false;
               if (end - start > Character.charCount(codePoint) && needsShaping(text, start, end) && Shaper.available()) {
                  List<int[]> cluster = Shaper.shape(face, text.substring(start, end), size);
                  if (cluster != null && !cluster.isEmpty()) {
                     for (int[] g : cluster) {
                        out.add(new Glyphs.Placed(face, g[0], pen + Float.intBitsToFloat(g[1]), colour || !face.scalable));
                     }

                     pen += Float.intBitsToFloat(((int[])cluster.get(cluster.size() - 1))[2]);
                     shaped = true;
                  }
               }

               if (!shaped && face == primary && SystemFonts.privateUse(codePoint) && !primary.has(codePoint)) {
                  Font vanilla = Minecraft.getInstance().font;
                  if (vanilla != null) {
                     out.add(new Glyphs.Placed(primary, 0, pen, false, codePoint));
                     pen += vanilla.width(Character.toString(codePoint)) * vanillaScale(font, size);
                     continue;
                  }
               }

               if (!shaped) {
                  int glyph = face.glyphIndex(codePoint);
                  out.add(new Glyphs.Placed(face, glyph, pen, face.colour && (colour || !face.scalable)));
                  pen += advanceOf(face, glyph, size);
               }
            }
         }

         return new Glyphs.Layout(out, pen);
      }
   }

   static float advanceOf(Glyphs.Face face, int glyph, float size) {
      if (face.closed) {
         return 0.0F;
      } else if (face.scalable) {
         int units = face.advanceUnits.getOrDefault(glyph, Integer.MIN_VALUE);
         if (units == Integer.MIN_VALUE) {
            synchronized (FreeTypeUtil.LIBRARY_LOCK) {
               MemoryStack stack = MemoryStack.stackPush();

               try {
                  CLongBuffer advance = CLongBuffer.create(stack.ncalloc(8, 1, 8), 1);
                  int error = FreeType.FT_Get_Advance(face.face, glyph, 1, advance);
                  units = error != 0 ? 0 : (int)advance.get(0);
               } catch (Throwable var12) {
                  if (stack != null) {
                     try {
                        stack.close();
                     } catch (Throwable var11) {
                        var12.addSuppressed(var11);
                     }
                  }

                  throw var12;
               }

               if (stack != null) {
                  stack.close();
               }
            }

            face.advanceUnits.put(glyph, units);
         }

         return face.unitsPerEm > 0 ? units * size / face.unitsPerEm : 0.0F;
      } else {
         synchronized (FreeTypeUtil.LIBRARY_LOCK) {
            setSize(face, size);
            if (!face.scalable) {
               if (FreeType.FT_Load_Glyph(face.face, glyph, 5242880) != 0) {
                  return 0.0F;
               } else {
                  FT_GlyphSlot slot = face.face.glyph();
                  float strike = face.face.size().metrics().y_ppem();
                  return slot == null ? 0.0F : (float)slot.advance().x() / 64.0F * (strike > 0.0F ? size / strike : 1.0F);
               }
            } else {
               MemoryStack stack = MemoryStack.stackPush();

               float var22;
               label134: {
                  try {
                     CLongBuffer advance = CLongBuffer.create(stack.ncalloc(8, 1, 8), 1);
                     int error = FreeType.FT_Get_Advance(face.face, glyph, 2, advance);
                     if (error != 0) {
                        var22 = 0.0F;
                        break label134;
                     }

                     var22 = (float)advance.get(0) / 65536.0F;
                  } catch (Throwable var14) {
                     if (stack != null) {
                        try {
                           stack.close();
                        } catch (Throwable var10) {
                           var14.addSuppressed(var10);
                        }
                     }

                     throw var14;
                  }

                  if (stack != null) {
                     stack.close();
                  }

                  return var22;
               }

               if (stack != null) {
                  stack.close();
               }

               return var22;
            }
         }
      }
   }

   public static boolean joinsRun(int codePoint) {
      return codePoint == 8205 || codePoint == 65038 || codePoint == 65039 || codePoint == 8419 || codePoint >= 127995 && codePoint <= 127999;
   }

   public static boolean wantsColour(String text, int index) {
      return index < text.length() && text.codePointAt(index) == 65039;
   }

   private static boolean needsShaping(String text, int start, int end) {
      int first = text.codePointAt(start);
      if (first >= 127462 && first <= 127487) {
         return true;
      } else {
         int i = start;

         while (i < end) {
            int codePoint = text.codePointAt(i);
            i += Character.charCount(codePoint);
            if (codePoint == 8205 || codePoint == 8419 || codePoint >= 127995 && codePoint <= 127999) {
               return true;
            }
         }

         return false;
      }
   }

   public static float width(String text, SkijaFont font, float size) {
      return text != null && !text.isEmpty() ? layout(text, font, size).advance() : 0.0F;
   }

   public static void reset() {
      glyphs.clear();
      refusedAt.clear();
   }

   public static String stats() {
      return "glyphs: " + glyphs.size() + " baked, " + bundled.size() + " bundled faces, " + SystemFonts.stats();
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
   public static final class Face {
      final String name;
      final FT_Face face;
      final ByteBuffer memory;
      final boolean colour;
      final boolean scalable;
      long currentSize = -1L;
      final Map<Integer, Integer> charIndex = new HashMap();
      final int id = ++Glyphs.faces;
      boolean closed;
      final Int2IntOpenHashMap advanceUnits = new Int2IntOpenHashMap();
      final int unitsPerEm;
      final int ascender;
      final int descender;
      int capHeightUnits = -1;
      FT_Palette_Data palette;
      long paletteColours;

      Face(String name, FT_Face face, ByteBuffer memory) {
         this.name = name;
         this.face = face;
         this.memory = memory;
         this.colour = (face.face_flags() & 16384L) != 0L;
         this.scalable = (face.face_flags() & 1L) != 0L;
         this.unitsPerEm = face.units_per_EM();
         this.ascender = face.ascender();
         this.descender = face.descender();
      }

      public String name() {
         return this.name;
      }

      public boolean colour() {
         return this.colour;
      }

      int glyphIndex(int codePoint) {
         Integer known = (Integer)this.charIndex.get(codePoint);
         if (known != null) {
            return known;
         } else if (this.closed) {
            return 0;
         } else {
            int index = FreeType.FT_Get_Char_Index(this.face, codePoint);
            this.charIndex.put(codePoint, index);
            return index;
         }
      }

      boolean has(int codePoint) {
         return this.glyphIndex(codePoint) != 0;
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
   public record Glyph(SpriteAtlas$Slot slot, int left, int top, float advance, boolean colour) {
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
   public record Layout(List<Glyphs.Placed> glyphs, float advance) {
      boolean stale() {
         for (Glyphs.Placed placed : this.glyphs) {
            if (placed.face().closed) {
               return true;
            }
         }

         return false;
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
   private record LayoutKey(String text, SkijaFont font, float size) {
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
   public record Placed(Glyphs.Face face, int index, float penX, boolean colour, int vanilla) {
      Placed(Glyphs.Face face, int index, float penX, boolean colour) {
         this(face, index, penX, colour, 0);
      }
   }
}
