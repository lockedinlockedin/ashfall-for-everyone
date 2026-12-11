package com.notmeower.client.etherpath.transmit;

import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.utils.InstantTransmission;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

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
final class TransmitField {
   private final int minX;
   private final int minY;
   private final int minZ;
   private final int nx;
   private final int ny;
   private final int nz;
   private final short[] steps;
   static final int PAST_START = 32;

   private TransmitField(int minX, int minY, int minZ, int nx, int ny, int nz, short[] steps) {
      this.minX = minX;
      this.minY = minY;
      this.minZ = minZ;
      this.nx = nx;
      this.ny = ny;
      this.nz = nz;
      this.steps = steps;
   }

   static TransmitField build(WorldSlab slab, BlockGetter world, BlockPos goal, Vec3 start) {
      int nx = slab.sizeX();
      int ny = slab.sizeY();
      int nz = slab.sizeZ();
      short[] steps = new short[nx * ny * nz];
      Arrays.fill(steps, (short)-1);
      TransmitField field = new TransmitField(slab.minX(), slab.minY(), slab.minZ(), nx, ny, nz, steps);
      boolean[] open = open(slab, world);
      int seed = field.cellOf(goal.getX(), goal.getY(), goal.getZ());
      int[][] seeds = seed >= 0 && open[seed] ? new int[][]{{seed}, {0}} : frontier(slab, open, goal);
      if (seeds[0].length == 0) {
         return field;
      } else {
         int layer = nx * ny;
         int[] around = new int[26];
         int[][][] ways = new int[26][][];
         int n = 0;

         for (int dz = -1; dz <= 1; dz++) {
            for (int dy = -1; dy <= 1; dy++) {
               for (int dx = -1; dx <= 1; dx++) {
                  if (dx != 0 || dy != 0 || dz != 0) {
                     ways[n] = ways(dx, dy, dz, nx, layer);
                     around[n++] = dx + dy * nx + dz * layer;
                  }
               }
            }
         }

         int from = field.cellOf((int)Math.floor(start.x), (int)Math.floor(start.y), (int)Math.floor(start.z));
         int limit = 32767;
         int[] queue = new int[steps.length];
         int head = 0;
         int tail = 0;
         int[] seedCells = seeds[0];
         int[] seedSteps = seeds[1];
         int nextSeed = 0;

         while (true) {
            int at;
            label179: {
               while (nextSeed < seedCells.length && (head >= tail || seedSteps[nextSeed] <= steps[queue[head]])) {
                  at = seedCells[nextSeed];
                  short begin = (short)seedSteps[nextSeed++];
                  if (steps[at] < 0) {
                     steps[at] = begin;
                     break label179;
                  }
               }

               if (head >= tail) {
                  break;
               }

               at = queue[head++];
            }

            if (at == from) {
               limit = Math.min(32767, steps[at] + 32);
            }

            if (steps[at] >= limit) {
               break;
            }

            short next = (short)Math.min(32767, steps[at] + 1);
            int cx = at % nx;
            int cy = at / nx % ny;
            int cz = at / layer;
            if (cx > 0 && cy > 0 && cz > 0 && cx < nx - 1 && cy < ny - 1 && cz < nz - 1) {
               for (int i = 0; i < 26; i++) {
                  int cell = at + around[i];
                  if (steps[cell] < 0 && open[cell] && passes(open, at, ways[i])) {
                     steps[cell] = next;
                     queue[tail++] = cell;
                  }
               }
            } else {
               int ix = -1;

               for (int dz = -1; dz <= 1; dz++) {
                  for (int dy = -1; dy <= 1; dy++) {
                     for (int dxx = -1; dxx <= 1; dxx++) {
                        if (dxx != 0 || dy != 0 || dz != 0) {
                           ix++;
                           int x = cx + dxx;
                           int y = cy + dy;
                           int z = cz + dz;
                           if (x >= 0 && y >= 0 && z >= 0 && x < nx && y < ny && z < nz) {
                              int cell = x + y * nx + z * layer;
                              if (steps[cell] < 0 && open[cell] && passes(open, at, ways[ix])) {
                                 steps[cell] = next;
                                 queue[tail++] = cell;
                              }
                           }
                        }
                     }
                  }
               }
            }
         }

         return field;
      }
   }

   private static int[][] ways(int dx, int dy, int dz, int nx, int layer) {
      int[] d = new int[]{dx, dy * nx, dz * layer};
      int[] axes = new int[3];
      int moved = 0;

      for (int a = 0; a < 3; a++) {
         if (d[a] != 0) {
            axes[moved++] = a;
         }
      }

      if (moved < 2) {
         return new int[0][];
      } else if (moved == 2) {
         return new int[][]{{d[axes[0]]}, {d[axes[1]]}};
      } else {
         int[][] out = new int[6][];
         int w = 0;

         for (int first = 0; first < 3; first++) {
            for (int second = 0; second < 3; second++) {
               if (second != first) {
                  out[w++] = new int[]{d[first], d[first] + d[second]};
               }
            }
         }

         return out;
      }
   }

   private static boolean passes(boolean[] open, int at, int[][] ways) {
      if (ways.length == 0) {
         return true;
      } else {
         for (int[] way : ways) {
            boolean clear = true;

            for (int offset : way) {
               if (!open[at + offset]) {
                  clear = false;
                  break;
               }
            }

            if (clear) {
               return true;
            }
         }

         return false;
      }
   }

   private static int[][] frontier(WorldSlab slab, boolean[] open, BlockPos goal) {
      int nx = slab.sizeX();
      int ny = slab.sizeY();
      int nz = slab.sizeZ();
      int layer = nx * ny;
      int[] ids = slab.ids();
      int bedrock = Block.getId(Blocks.BEDROCK.defaultBlockState());
      boolean[] unknown = new boolean[nx * nz];

      for (int cz = 0; cz < nz; cz++) {
         for (int cx = 0; cx < nx; cx++) {
            boolean all = true;

            for (int cy = ny - 1; cy >= 0 && all; cy--) {
               all = ids[cx + cy * nx + cz * layer] == bedrock;
            }

            unknown[cx + cz * nx] = all;
         }
      }

      int count = 0;
      int[] cells = new int[1024];
      int[] costs = new int[1024];
      int most = 0;

      for (int cz = 0; cz < nz; cz++) {
         for (int cx = 0; cx < nx; cx++) {
            if (!unknown[cx + cz * nx] && besideUnknown(unknown, nx, nz, cx, cz)) {
               int across = Math.max(Math.abs(slab.minX() + cx - goal.getX()), Math.abs(slab.minZ() + cz - goal.getZ()));

               for (int cy = 0; cy < ny; cy++) {
                  int cell = cx + cy * nx + cz * layer;
                  if (open[cell]) {
                     int cost = Math.min(32766, Math.max(across, Math.abs(slab.minY() + cy - goal.getY())));
                     if (count == cells.length) {
                        cells = Arrays.copyOf(cells, count * 2);
                        costs = Arrays.copyOf(costs, count * 2);
                     }

                     cells[count] = cell;
                     costs[count++] = cost;
                     most = Math.max(most, cost);
                  }
               }
            }
         }
      }

      int[] first = new int[most + 2];

      for (int i = 0; i < count; i++) {
         first[costs[i] + 1]++;
      }

      for (int c = 1; c < first.length; c++) {
         first[c] += first[c - 1];
      }

      int[] sortedCells = new int[count];
      int[] sortedCosts = new int[count];

      for (int i = 0; i < count; i++) {
         int at = (int)(first[costs[i]]++);
         sortedCells[at] = cells[i];
         sortedCosts[at] = costs[i];
      }

      return new int[][]{sortedCells, sortedCosts};
   }

   private static boolean besideUnknown(boolean[] unknown, int nx, int nz, int cx, int cz) {
      for (int dz = -1; dz <= 1; dz++) {
         for (int dx = -1; dx <= 1; dx++) {
            int x = cx + dx;
            int z = cz + dz;
            if (x < 0 || z < 0 || x >= nx || z >= nz || unknown[x + z * nx]) {
               return true;
            }
         }
      }

      return false;
   }

   private static boolean[] open(WorldSlab slab, BlockGetter world) {
      int[] ids = slab.ids();
      boolean[] open = new boolean[ids.length];
      byte[] byState = new byte[256];
      byte[] tallState = new byte[256];
      MutableBlockPos cursor = new MutableBlockPos();
      int nx = slab.sizeX();
      int layer = nx * slab.sizeY();

      for (int i = 0; i < ids.length; i++) {
         int id = ids[i];
         if (id >= 0) {
            if (id >= byState.length) {
               byState = Arrays.copyOf(byState, Math.max(id + 1, byState.length * 2));
               tallState = Arrays.copyOf(tallState, byState.length);
            }

            int cy = i / nx % slab.sizeY();
            if (byState[id] == 0) {
               cursor.set(slab.minX() + i % nx, slab.minY() + cy, slab.minZ() + i / layer);
               byState[id] = (byte)(InstantTransmission.solid(world, cursor) ? 2 : 1);
            }

            open[i] = byState[id] == 1;
            if (open[i]) {
               if (cy == 0) {
                  cursor.set(slab.minX() + i % nx, slab.minY(), slab.minZ() + i / layer);
                  open[i] = !InstantTransmission.tallUnder(world, cursor);
               } else {
                  int under = ids[i - nx];
                  if (under >= 0) {
                     if (under >= tallState.length) {
                        tallState = Arrays.copyOf(tallState, Math.max(under + 1, tallState.length * 2));
                        byState = Arrays.copyOf(byState, tallState.length);
                     }

                     if (tallState[under] == 0) {
                        cursor.set(slab.minX() + i % nx, slab.minY() + cy - 1, slab.minZ() + i / layer);
                        tallState[under] = (byte)(InstantTransmission.tall(world, cursor) ? 2 : 1);
                     }

                     open[i] = tallState[under] == 1;
                  }
               }
            }
         }
      }

      return open;
   }

   private int cellOf(int x, int y, int z) {
      int cx = x - this.minX;
      int cy = y - this.minY;
      int cz = z - this.minZ;
      return cx >= 0 && cy >= 0 && cz >= 0 && cx < this.nx && cy < this.ny && cz < this.nz ? cx + cy * this.nx + cz * this.nx * this.ny : -1;
   }

   double blocksTo(Vec3 feet) {
      int cell = this.cellOf((int)Math.floor(feet.x), (int)Math.floor(feet.y), (int)Math.floor(feet.z));
      return cell >= 0 && this.steps[cell] >= 0 ? Math.max(0, this.steps[cell] - 1) : -1.0;
   }
}
