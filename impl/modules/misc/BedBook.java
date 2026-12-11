package com.notmeower.client.impl.modules.misc;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.modules.misc.BedBook.Bed;
import com.notmeower.client.impl.modules.misc.BedBook.Claim;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.Teams;
import com.notmeower.client.impl.utils.Teams.SidebarTeam;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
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
public final class BedBook {
   private static final int SWEEP_TICKS = 10;
   private static final int VOTE_RADIUS = 10;
   private static final int VOTE_BELOW = 2;
   private static final int VOTE_ABOVE = 5;
   private static final float WEIGHT_FLOOR = 1.5F;
   private static final float IN_PLAY_BONUS = 1.5F;
   private static final float SPREAD_BASE = 1.5F;
   private static final int REVOTE_TICKS = 100;
   private static final int MAX_BEDS = 64;
   private static final Direction[] AROUND = new Direction[]{Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
   private final Map<BlockPos, Bed> beds = new LinkedHashMap();
   private List<Bed> ordered = List.of();
   private ClientLevel seenLevel;
   private long nextSweep = Long.MIN_VALUE;

   public List<Bed> beds() {
      return this.ordered;
   }

   public Bed at(BlockPos pos) {
      Bed exact = (Bed)this.beds.get(pos);
      if (exact != null) {
         return exact;
      } else {
         for (Bed bed : this.ordered) {
            if (bed.is(pos)) {
               return bed;
            }
         }

         return null;
      }
   }

   public DyeColor team(BlockPos pos) {
      Bed bed = this.at(pos);
      return bed == null ? null : bed.team;
   }

   public void forget() {
      this.beds.clear();
      this.ordered = List.of();
      this.seenLevel = null;
      this.nextSweep = Long.MIN_VALUE;
   }

   public boolean tick(BedNukerModule module, ClientLevel level, LocalPlayer self, double range) {
      if (level != this.seenLevel) {
         this.forget();
         this.seenLevel = level;
      }

      long now = level.getGameTime();
      if (now < this.nextSweep) {
         return false;
      } else {
         this.nextSweep = now + 10L;
         Vec3 at = self.position();
         this.discover(level, at, range, now);
         this.verify(level, now);

         for (Bed bed : this.beds.values()) {
            if (bed.loaded && now - bed.votedAt >= 100L) {
               bed.votedAt = now;
               vote(level, bed);
            }
         }

         this.resolve();

         for (Bed bedx : this.beds.values()) {
            bedx.mine = module.isMine(level, bedx);
            if (bedx.loaded) {
               shape(level, bedx);
            }

            bedx.away = bedx.box.getCenter().distanceTo(at);
         }

         this.evict();
         List<Bed> out = new ArrayList(this.beds.values());
         out.sort(Comparator.comparingDouble(bedx -> bedx.away));
         this.ordered = List.copyOf(out);
         return true;
      }
   }

   public static String teamName(DyeColor wool) {
      SidebarTeam listed = Teams.teamBuildingIn(wool);
      return listed == null ? null : listed.name();
   }

   private void discover(ClientLevel level, Vec3 at, double range, long now) {
      int lowest = (int)Math.floor(at.y - range);
      int highest = (int)Math.ceil(at.y + range);
      double reachSqr = range * range;
      int chunks = (int)Math.ceil(range / 16.0);
      int centreX = (int)Math.floor(at.x) >> 4;
      int centreZ = (int)Math.floor(at.z) >> 4;

      for (int x = centreX - chunks; x <= centreX + chunks; x++) {
         for (int z = centreZ - chunks; z <= centreZ + chunks; z++) {
            LevelChunk chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
            if (chunk != null) {
               this.collect(chunk, at, reachSqr, lowest, highest, now);
            }
         }
      }
   }

   private void collect(LevelChunk chunk, Vec3 at, double reachSqr, int lowest, int highest, long now) {
      LevelChunkSection[] sections = chunk.getSections();
      int baseX = chunk.getPos().getMinBlockX();
      int baseZ = chunk.getPos().getMinBlockZ();

      for (int index = 0; index < sections.length; index++) {
         LevelChunkSection section = sections[index];
         if (!section.hasOnlyAir() && section.maybeHas(BedBook::isBed)) {
            int baseY = chunk.getMinY() + index * 16;
            if (baseY + 15 >= lowest && baseY <= highest) {
               for (int y = 0; y < 16; y++) {
                  for (int z = 0; z < 16; z++) {
                     for (int x = 0; x < 16; x++) {
                        BlockState state = section.getBlockState(x, y, z);
                        if (isBed(state)) {
                           BlockPos pos = new BlockPos(baseX + x, baseY + y, baseZ + z);
                           if (!(Vec3.atCenterOf(pos).distanceToSqr(at) > reachSqr)) {
                              boolean isHead = state.getValue(BedBlock.PART) == BedPart.HEAD;
                              Direction other = BedBlock.getConnectedDirection(state);
                              BlockPos head = isHead ? pos : pos.relative(other);
                              Bed bed = (Bed)this.beds.get(head);
                              if (bed == null) {
                                 bed = new Bed(head.immutable());
                                 this.beds.put(bed.head, bed);
                              }

                              bed.foot = (isHead ? pos.relative(other) : pos).immutable();
                              bed.lastSeen = now;
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void verify(ClientLevel level, long now) {
      Iterator<Map$Entry<BlockPos, Bed>> entries = this.beds.entrySet().iterator();

      while (entries.hasNext()) {
         Bed bed = (Bed)((Map$Entry)entries.next()).getValue();
         bed.loaded = WorldSlab.chunkLoaded(level, bed.head.getX(), bed.head.getZ());
         if (bed.loaded) {
            BlockState state = level.getBlockState(bed.head);
            if (isBed(state)) {
               bed.foot = bed.head.relative(BedBlock.getConnectedDirection(state)).immutable();
               bed.lastSeen = now;
            } else if (!bed.foot.equals(bed.head) && isBed(level.getBlockState(bed.foot))) {
               bed.lastSeen = now;
            } else {
               entries.remove();
            }
         } else if (bed.team != null && brokenBySidebar(bed.team)) {
            Logger.info("bed nuker: " + bed.head.toShortString() + " (" + bed.team.getName() + ") broke while it was out of sight");
            entries.remove();
         }
      }
   }

   private static boolean brokenBySidebar(DyeColor team) {
      SidebarTeam listed = Teams.teamBuildingIn(team);
      return listed != null && !listed.bedAlive();
   }

   private static boolean isBed(BlockState state) {
      return state.getBlock() instanceof BedBlock;
   }

   private static void vote(ClientLevel level, Bed bed) {
      bed.vote.clear();
      BlockPos centre = bed.head;

      for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-10, -2, -10), centre.offset(10, 5, 10))) {
         DyeColor colour = Teams.blockDye(level.getBlockState(pos));
         if (colour != null) {
            double dx = pos.getX() - centre.getX();
            double dy = pos.getY() - centre.getY();
            double dz = pos.getZ() - centre.getZ();
            bed.vote.merge(colour, (float)(1.0 / (1.0 + dx * dx + dy * dy + dz * dz)), Float::sum);
         }
      }
   }

   private void resolve() {
      Map<DyeColor, Float> everywhere = new EnumMap(DyeColor.class);

      for (Bed bed : this.beds.values()) {
         for (Map$Entry<DyeColor, Float> entry : bed.vote.entrySet()) {
            everywhere.merge(entry.getKey(), entry.getValue(), Float::sum);
         }
      }

      Set<DyeColor> inPlay = Teams.teamsInPlay();
      List<Claim> claims = new ArrayList();

      for (Bed bed : this.beds.values()) {
         for (Map$Entry<DyeColor, Float> entry : bed.vote.entrySet()) {
            float here = entry.getValue();
            if (!(here < 1.5F)) {
               float elsewhere = (Float)everywhere.getOrDefault(entry.getKey(), 0.0F) - here;
               float score = here / (1.5F + elsewhere);
               if (inPlay.contains(entry.getKey())) {
                  score *= 1.5F;
               }

               claims.add(new Claim(bed, entry.getKey(), score));
            }
         }
      }

      claims.sort(Comparator.comparingDouble(claim -> -claim.score()));
      Map<DyeColor, Bed> taken = new HashMap();

      for (Bed bed : this.beds.values()) {
         bed.team = null;
      }

      for (Claim claim : claims) {
         if (claim.bed().team == null && !taken.containsKey(claim.dye())) {
            claim.bed().team = claim.dye();
            taken.put(claim.dye(), claim.bed());
         }
      }

      for (Bed bed : this.beds.values()) {
         if (!bed.everTold || bed.told != bed.team) {
            bed.everTold = true;
            bed.told = bed.team;
            Logger.info("bed nuker: the bed at " + bed.head.toShortString() + " reads as " + (bed.team == null ? "no team" : bed.team.getName()));
         }
      }
   }

   private static void shape(ClientLevel level, Bed bed) {
      AABB box = HitVectors.blockAABB(level, bed.head);
      if (!bed.foot.equals(bed.head) && isBed(level.getBlockState(bed.foot))) {
         box = box.minmax(HitVectors.blockAABB(level, bed.foot));
      }

      bed.box = box;
      BlockPos cover = null;
      String what = "open";
      float softest = Float.MAX_VALUE;
      boolean exposed = false;

      for (BlockPos half : new BlockPos[]{bed.head, bed.foot}) {
         for (Direction side : AROUND) {
            BlockPos next = half.relative(side);
            if (!bed.is(next) && WorldSlab.chunkLoaded(level, next.getX(), next.getZ())) {
               BlockState around = level.getBlockState(next);
               if (around.isAir()) {
                  exposed = true;
               } else if (!isBed(around)) {
                  float hardness = around.getDestroySpeed(level, next);
                  if (hardness >= 0.0F && hardness < softest) {
                     softest = hardness;
                     cover = next.immutable();
                     what = around.getBlock().getName().getString();
                  }
               }
            }
         }
      }

      bed.cover = exposed ? null : cover;
      bed.coverName = exposed ? "open" : what;
      bed.coverBox = bed.cover == null ? null : HitVectors.blockAABB(level, bed.cover);
   }

   private void evict() {
      while (this.beds.size() > 64) {
         BlockPos oldest = null;
         long when = Long.MAX_VALUE;

         for (Bed bed : this.beds.values()) {
            if (bed.lastSeen < when) {
               when = bed.lastSeen;
               oldest = bed.head;
            }
         }

         this.beds.remove(oldest);
      }
   }
}
