package com.notmeower.client.pathfind.search;

import com.notmeower.client.pathfind.search.Terrain.BlockCache;
import com.notmeower.client.pathfind.search.Terrain.LevelSource;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;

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
public final class Terrain {
   public static final float HAZARD = -1.0F;
   static final int F_CLIMBABLE = 1;
   static final int F_WATER = 2;
   public static final int F_STEPPED = 4;
   static final int F_DOOR = 8;
   private static final int F_HAZARD_NEAR = 16;
   private static final int F_HAZARD_KNOWN = 32;
   public static final int F_UP_E = 64;
   public static final int F_UP_W = 128;
   static final int F_UP_S = 256;
   public static final int F_UP_N = 512;
   static final int F_UP_ANY = 960;
   private final Terrain.Source source;
   private final BlockCache cache = new BlockCache(32768);
   private final double height;
   private final double stepHeight;
   private static final LongOpenHashSet SEEN_CHUNKS = new LongOpenHashSet();
   private long lastSeenChunk = Long.MIN_VALUE;
   private static final int[][] NEIGHBOURS = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
   public static final float STAIR_TREAD = 0.5F;

   public static long pack(float top, int flags) {
      return (long)Float.floatToRawIntBits(top) << 32 | flags & 4294967295L;
   }

   public Terrain(Terrain.Source source, double height, double stepHeight) {
      this.source = source;
      this.height = height;
      this.stepHeight = stepHeight;
   }

   public static Terrain forLevel(BlockGetter level, double height, double stepHeight) {
      return new Terrain(new LevelSource(level, null), height, stepHeight);
   }

   public static Terrain throughDoors(BlockGetter level, double height, double stepHeight, Set<Long> doorCells) {
      return new Terrain(new LevelSource(level, doorCells), height, stepHeight);
   }

   public double stepHeight() {
      return this.stepHeight;
   }

   public int cached() {
      return this.cache.size;
   }

   public float top(int x, int y, int z) {
      return this.cache.top(this.load(x, y, z));
   }

   private int load(int x, int y, int z) {
      long key = BlockPos.asLong(x, y, z);
      int slot = this.cache.find(key);
      if (this.cache.filled(slot)) {
         return slot;
      } else {
         long chunk = chunkKey(x >> 4, z >> 4);
         if (chunk != this.lastSeenChunk) {
            SEEN_CHUNKS.add(chunk);
            this.lastSeenChunk = chunk;
         }

         return this.cache.fill(slot, key, this.source.pack(x, y, z));
      }
   }

   public static boolean seen(int chunkX, int chunkZ) {
      return SEEN_CHUNKS.contains(chunkKey(chunkX, chunkZ));
   }

   private static long chunkKey(int chunkX, int chunkZ) {
      return (long)chunkX << 32 | chunkZ & 4294967295L;
   }

   public static void forgetSeen() {
      SEEN_CHUNKS.clear();
   }

   public boolean steppedShape(int x, int y, int z) {
      return this.cache.has(this.load(x, y, z), 4);
   }

   public boolean steppedFrom(int x, int y, int z, int dx, int dz) {
      int slot = this.load(x, y, z);
      if (!this.cache.has(slot, 4)) {
         return false;
      } else {
         return dx == 0 && dz == 0
            ? true
            : dx > 0 && this.cache.has(slot, 64)
               || dx < 0 && this.cache.has(slot, 128)
               || dz > 0 && this.cache.has(slot, 256)
               || dz < 0 && this.cache.has(slot, 512);
      }
   }

   public boolean stairUnder(int x, double foot, int z, int dx, int dz) {
      int support = (int)Math.floor(foot - 0.001);
      return Math.abs(support + this.top(x, support, z) - foot) < 0.001 && this.steppedFrom(x, support, z, dx, dz);
   }

   public boolean climbable(int x, int y, int z) {
      return this.cache.has(this.load(x, y, z), 1);
   }

   boolean door(int x, int y, int z) {
      return this.cache.has(this.load(x, y, z), 8);
   }

   public boolean water(int x, int y, int z) {
      return this.cache.has(this.load(x, y, z), 2);
   }

   boolean hazardNear(int x, int y, int z) {
      int slot = this.load(x, y, z);
      if (this.cache.has(slot, 32)) {
         return this.cache.has(slot, 16);
      } else {
         boolean near = false;

         for (int[] d : NEIGHBOURS) {
            if (this.top(x + d[0], y, z + d[1]) == -1.0F || this.top(x + d[0], y + 1, z + d[1]) == -1.0F) {
               near = true;
               break;
            }
         }

         this.cache.mark(this.load(x, y, z), 32 | (near ? 16 : 0));
         return near;
      }
   }

   public boolean clear(int x, int y, int z) {
      return this.top(x, y, z) == 0.0F;
   }

   public double footY(int x, int y, int z) {
      float here = this.top(x, y, z);
      if (here == -1.0F) {
         return Double.NaN;
      } else if (here != 0.0F || !this.climbable(x, y, z) && !this.water(x, y, z)) {
         double foot;
         int supportY;
         if (here > 0.0F) {
            if (here > this.stepHeight) {
               return Double.NaN;
            }

            foot = y + here;
            supportY = y;
         } else {
            float below = this.top(x, y - 1, z);
            if (below <= 0.0F || below > 1.0F) {
               return Double.NaN;
            }

            foot = y - 1 + below;
            supportY = y - 1;
         }

         int from = (int)Math.floor(foot + 1.0E-4);
         int to = (int)Math.floor(foot + this.height - 1.0E-4);

         for (int by = from; by <= to; by++) {
            if (by != supportY && this.top(x, by, z) != 0.0F) {
               return Double.NaN;
            }
         }

         return foot;
      } else {
         int hTo = (int)Math.floor(y + this.height - 1.0E-4);

         for (int byx = y; byx <= hTo; byx++) {
            if (this.top(x, byx, z) != 0.0F) {
               return Double.NaN;
            }
         }

         return y;
      }
   }

   float topAt(int x, int y, int z, double px, double pz) {
      float t = this.top(x, y, z);
      if (t <= 0.0F) {
         return t;
      } else {
         int slot = this.load(x, y, z);
         if (!this.cache.has(slot, 4)) {
            return t;
         } else {
            boolean e = this.cache.has(slot, 64);
            boolean w = this.cache.has(slot, 128);
            boolean s = this.cache.has(slot, 256);
            boolean n = this.cache.has(slot, 512);
            if ((!e || !w) && (!s || !n)) {
               double fx = px - x;
               double fz = pz - z;
               boolean alongX = e || w;
               boolean alongZ = s || n;
               boolean riserX = e ? fx >= 0.5 : !w || fx < 0.5;
               boolean riserZ = s ? fz >= 0.5 : !n || fz < 0.5;
               boolean riser = alongX && alongZ ? riserX && riserZ : (alongX ? riserX : !alongZ || riserZ);
               return riser ? t : Math.min(t, 0.5F);
            } else {
               return t;
            }
         }
      }
   }

   public double treadUnder(double x, double near, double z) {
      int bx = (int)Math.floor(x);
      int bz = (int)Math.floor(z);
      int start = (int)Math.floor(near + 1.0E-4);

      for (int by = start; by >= start - 2; by--) {
         float raw = this.top(bx, by, bz);
         if (raw == -1.0F) {
            return Double.NaN;
         }

         float t = this.topAt(bx, by, bz, x, z);
         if (t > 0.0F && by + t <= near + 0.001) {
            return by + t;
         }
      }

      return Double.NaN;
   }

   public boolean treadFits(double x, double foot, double z, double halfWidth) {
      int from = (int)Math.floor(foot + 1.0E-4);
      int to = (int)Math.floor(foot + this.height - 1.0E-4);

      for (int cx = -1; cx <= 1; cx += 2) {
         for (int cz = -1; cz <= 1; cz += 2) {
            double px = x + cx * halfWidth;
            double pz = z + cz * halfWidth;
            int bx = (int)Math.floor(px);
            int bz = (int)Math.floor(pz);

            for (int by = from; by <= to; by++) {
               float t = this.topAt(bx, by, bz, px, pz);
               if (t != 0.0F && (!(t > 0.0F) || !(by + t <= foot + 0.001))) {
                  return false;
               }
            }
         }
      }

      return true;
   }

   public boolean treadFitsFrom(double x, double foot, double z, double halfWidth, double sx, double sfoot, double sz) {
      int from = (int)Math.floor(foot + 1.0E-4);
      int to = (int)Math.floor(foot + this.height - 1.0E-4);

      for (int cx = -1; cx <= 1; cx += 2) {
         for (int cz = -1; cz <= 1; cz += 2) {
            double px = x + cx * halfWidth;
            double pz = z + cz * halfWidth;
            int bx = (int)Math.floor(px);
            int bz = (int)Math.floor(pz);

            for (int by = from; by <= to; by++) {
               float t = this.topAt(bx, by, bz, px, pz);
               if (t != 0.0F && (!(t > 0.0F) || !(by + t <= foot + 0.001))) {
                  float started = this.topAt(bx, by, bz, sx + cx * halfWidth, sz + cz * halfWidth);
                  if (!this.alreadyIn(bx, by, bz, started, halfWidth, sx, sfoot, sz)) {
                     return false;
                  }
               }
            }
         }
      }

      return true;
   }

   public boolean bodyFits(double x, double foot, double z) {
      return this.bodyFits(x, foot, z, 0.31);
   }

   public boolean bodyFits(double x, double foot, double z, double halfWidth) {
      int from = (int)Math.floor(foot + 1.0E-4);
      int to = (int)Math.floor(foot + this.height - 1.0E-4);

      for (int cx = -1; cx <= 1; cx += 2) {
         for (int cz = -1; cz <= 1; cz += 2) {
            int bx = (int)Math.floor(x + cx * halfWidth);
            int bz = (int)Math.floor(z + cz * halfWidth);

            for (int by = from; by <= to; by++) {
               float t = this.top(bx, by, bz);
               if (t != 0.0F && (!(t > 0.0F) || !(by + t <= foot + 0.001))) {
                  return false;
               }
            }
         }
      }

      return true;
   }

   boolean bodyFitsFrom(double x, double foot, double z, double halfWidth, double sx, double sfoot, double sz) {
      int from = (int)Math.floor(foot + 1.0E-4);
      int to = (int)Math.floor(foot + this.height - 1.0E-4);

      for (int cx = -1; cx <= 1; cx += 2) {
         for (int cz = -1; cz <= 1; cz += 2) {
            int bx = (int)Math.floor(x + cx * halfWidth);
            int bz = (int)Math.floor(z + cz * halfWidth);

            for (int by = from; by <= to; by++) {
               float t = this.top(bx, by, bz);
               if (t != 0.0F && (!(t > 0.0F) || !(by + t <= foot + 0.001)) && !this.alreadyIn(bx, by, bz, t, halfWidth, sx, sfoot, sz)) {
                  return false;
               }
            }
         }
      }

      return true;
   }

   private boolean alreadyIn(int bx, int by, int bz, float t, double halfWidth, double sx, double sfoot, double sz) {
      if (!(bx < Math.floor(sx - halfWidth)) && !(bx > Math.floor(sx + halfWidth)) && !(bz < Math.floor(sz - halfWidth)) && !(bz > Math.floor(sz + halfWidth))) {
         return !(by < Math.floor(sfoot + 1.0E-4)) && !(by > Math.floor(sfoot + this.height - 1.0E-4)) ? !(t > 0.0F) || !(by + t <= sfoot + 0.001) : false;
      } else {
         return false;
      }
   }

   public double surfaceUnder(double x, double near, double z) {
      int bx = (int)Math.floor(x);
      int bz = (int)Math.floor(z);
      int start = (int)Math.floor(near + 1.0E-4);

      for (int by = start; by >= start - 2; by--) {
         float t = this.top(bx, by, bz);
         if (t == -1.0F) {
            return Double.NaN;
         }

         if (t > 0.0F && by + t <= near + 0.001) {
            return by + t;
         }
      }

      return Double.NaN;
   }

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
   public interface Source {
      float top(int var1, int var2, int var3);

      default boolean climbable(int x, int y, int z) {
         return false;
      }

      default boolean stepped(int x, int y, int z) {
         return false;
      }

      default boolean door(int x, int y, int z) {
         return false;
      }

      default boolean water(int x, int y, int z) {
         return false;
      }

      default long pack(int x, int y, int z) {
         return Terrain.pack(
            this.top(x, y, z),
            (this.climbable(x, y, z) ? 1 : 0) | (this.water(x, y, z) ? 2 : 0) | (this.stepped(x, y, z) ? 964 : 0) | (this.door(x, y, z) ? 8 : 0)
         );
      }
   }
}
