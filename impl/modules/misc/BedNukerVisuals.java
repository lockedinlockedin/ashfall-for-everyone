package com.notmeower.client.impl.modules.misc;

import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.impl.modules.misc.BedBook.Bed;
import com.notmeower.client.impl.modules.misc.BedNukerVisuals.1;
import com.notmeower.client.impl.modules.misc.BedNukerVisuals.Flash;
import com.notmeower.client.impl.modules.misc.BedNukerVisuals.Mark;
import com.notmeower.client.impl.utils.EspStyle;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.Scratch;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$Bounds;
import com.notmeower.client.render.threed.WorldRender$View;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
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
final class BedNukerVisuals {
   private static final int COVER = -20416;
   private static final int OURS = Theme.GREEN;
   private static final int UNKNOWN = -986896;
   private static final float PULSE_MS = 1100.0F;
   private static final float FLASH_MS = 420.0F;
   private static final double FLASH_GROWTH = 0.4;
   private static final int MAX_FLASHES = 4;
   private static final int DASHES = 9;
   private static final int SEA = -15041344;
   private static final int SHALLOW = -11548184;
   private static final int FOAM = -721665;
   private static final int STEPS = 14;
   private static final float BODY = 0.4F;
   private static final float PEAK = 0.58F;
   private static final float FRONT = 0.12F;
   private static final float RAMP = 0.26F;
   private static final float CREST_BACK = 0.15F;
   private static final float CREST_FRONT = 0.085F;
   private static final float LEAN = 0.12F;
   private static final float LIP = 0.1F;
   private static final float RIPPLE = 0.07F;
   private static final float RIPPLE_HZ = 2.6F;
   private static final float CRASH = 0.86F;
   private static final ThreadLocal<float[]> SWELL = Scratch.floats(15);
   private static final ThreadLocal<float[]> LEANS = Scratch.floats(15);
   private static final int MAX_BEDS = 32;
   private static final float REMEMBERED = 0.55F;
   private static final int DARK_FLOOR = 110;
   private static final int LIGHT_CEILING = 225;
   private final BooleanSetting bedEsp = new BooleanSetting("Bed ESP", true)
      .describe(
         "Marks every bed around you through walls, in its team's colour, with the block protecting it. A bed you have already found stays marked after you walk away from it."
      );
   private final NumberSetting range = new NumberSetting("Bed ESP range", 80.0, 16.0, 192.0, 16.0, "m")
      .describe("How far away a bed can be and still be found. Once one has been found it stays marked at any distance.");
   private final NumberSetting opacity = new NumberSetting("Bed ESP opacity", 45.0, 5.0, 100.0, 1.0, "%").describe("How strongly the marks are coloured in.");
   private final List<Setting<?>> settings = List.of(this.bedEsp, this.range, this.opacity);
   private BlockPos bed;
   private BlockPos target;
   private Direction face;
   private String targetName;
   private final Deque<Flash> flashes = new ArrayDeque();
   private List<Mark> beds = List.of();

   List<Setting<?>> settings(BooleanSetting visuals) {
      this.bedEsp.visibleWhen(visuals::get).revealedBy(visuals);
      this.range.visibleWhen(() -> visuals.get() && this.bedEsp.get()).revealedBy(this.bedEsp);
      this.opacity.visibleWhen(() -> visuals.get() && this.bedEsp.get()).revealedBy(this.bedEsp);
      return this.settings;
   }

   double range() {
      return this.range.get();
   }

   void aim(BlockPos bed, BlockPos target, Direction face) {
      if (!Objects.equals(this.target, target)) {
         this.targetName = null;
      }

      this.bed = bed;
      this.target = target;
      this.face = face;
   }

   private static float digProgress() {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft.gameMode != null && minecraft.gameMode.isDestroying()
         ? Math.clamp(((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$destroyProgress(), 0.0F, 1.0F)
         : 0.0F;
   }

   void broke(BlockPos pos, boolean wasBed) {
      if (this.flashes.size() >= 4) {
         this.flashes.removeFirst();
      }

      this.flashes.addLast(new Flash(pos.immutable(), -721665, System.currentTimeMillis()));
   }

   void clear() {
      this.bed = null;
      this.target = null;
      this.face = null;
      this.targetName = null;
      this.flashes.clear();
   }

   void refresh(BedBook book) {
      if (!this.bedEsp.get()) {
         this.beds = List.of();
      } else {
         List<Mark> marks = new ArrayList();

         for (Bed found : book.beds()) {
            if (marks.size() >= 32) {
               break;
            }

            marks.add(mark(found));
         }

         this.beds = List.copyOf(marks);
      }
   }

   private static boolean isBed(BlockState state) {
      return state.getBlock() instanceof BedBlock;
   }

   private static Mark mark(Bed found) {
      String name = found.mine ? "Your bed" : (found.team == null ? "Bed" : teamName(found.team) + " bed");
      AABB coverBox = found.coverBox;
      return new Mark(
         found.head,
         found.foot,
         found.box,
         lid(found.box),
         found.mine ? OURS : (found.team == null ? -986896 : clamp(found.team.getTextureDiffuseColor())),
         found.mine ? OURS : (found.team == null ? -986896 : clamp(found.team.getTextColor())),
         name,
         found.mine ? name : name + " · " + found.coverName,
         found.coverName,
         found.cover,
         coverBox,
         coverBox == null ? null : lid(coverBox),
         found.mine,
         !found.loaded
      );
   }

   private static String teamName(DyeColor team) {
      String listed = BedBook.teamName(team);
      return listed != null ? listed : pretty(team);
   }

   void draw(WorldRender$View view, EspStyle style, ClientLevel level, Vec3 eye, Collection<BlockPos> ours) {
      long now = System.currentTimeMillis();
      float pulse = 0.81F + 0.19F * (float)Math.sin((float)(now % 1100L) / 1100.0F * Math.PI * 2.0);
      float alpha = (float)(this.opacity.get() / 100.0);
      float progress = digProgress();
      float seconds = (float)(now % 100000L) / 1000.0F;
      Direction flow = progress > 0.0F && this.bed != null ? travel(level, this.bed) : Direction.NORTH;
      this.nameTarget(level);
      if (this.bedEsp.get()) {
         boolean drawnWorking = false;

         for (Mark found : this.beds) {
            drawnWorking |= this.drawBed(view, style, level, eye, found, pulse, alpha, progress, seconds, flow);
         }

         if (!drawnWorking) {
            this.drawWorkingBed(view, style, level, eye, pulse, alpha, progress, seconds);
         }
      } else {
         drawOurs(view, style, level, eye, ours, alpha);
         this.drawWorkingBed(view, style, level, eye, pulse, alpha, progress, seconds);
      }

      this.drawFlashes(view, now);
      if (this.target != null && this.bed != null && !this.target.equals(this.bed)) {
         AABB box = HitVectors.blockAABB(level, this.target);
         AABB bedBox = HitVectors.blockAABB(level, this.bed);
         if (WorldRender.inView(view, box, 1.0)) {
            dashed(view, box.getCenter(), bedBox.getCenter(), WorldRender.fade(-20416, 0.55F * pulse));
            int colour = WorldRender.fade(-20416, pulse);
            body(view, eye, box, null, colour, Math.max(alpha, 0.4F) * (progress > 0.0F ? 0.45F : 1.0F));
            if (this.face != null) {
               faceQuad(view, box, this.face, WorldRender.fade(colour, 0.3F));
            }

            if (progress > 0.0F) {
               wave(view, box, flow, progress, seconds);
            }

            style.tracer(view, box.getCenter(), colour, 0.0);
         }
      }
   }

   private void drawWorkingBed(WorldRender$View view, EspStyle style, ClientLevel level, Vec3 eye, float pulse, float alpha, float progress, float seconds) {
      if (this.bed != null && isBed(level.getBlockState(this.bed))) {
         AABB box = HitVectors.blockAABB(level, this.bed);
         if (WorldRender.inView(view, box, 1.0)) {
            int colour = WorldRender.fade(-986896, pulse);
            boolean dug = this.target != null && this.target.equals(this.bed) && progress > 0.0F;
            WorldRender$Bounds bounds = body(view, eye, box, null, colour, Math.max(alpha, 0.4F) * (dug ? 0.45F : 1.0F));
            if (dug) {
               wave(view, box, travel(level, this.bed), progress, seconds);
            }

            style.label(bounds, progress > 0.0F ? "Bed " + (int)(progress * 100.0F) + "%" : "Bed", -986896, eye.distanceTo(box.getCenter()), true);
         }
      }
   }

   private boolean drawBed(
      WorldRender$View view, EspStyle style, ClientLevel level, Vec3 eye, Mark found, float pulse, float alpha, float progress, float seconds, Direction flow
   ) {
      if (!found.remembered() && !isBed(level.getBlockState(found.head()))) {
         return false;
      } else {
         boolean working = this.bed != null && (this.bed.equals(found.head()) || this.bed.equals(found.foot()));
         if (!WorldRender.inView(view, found.box(), 1.0)) {
            return working;
         } else {
            int colour = working ? WorldRender.fade(found.colour(), pulse) : found.colour();
            boolean dug = working && this.target != null && this.target.equals(this.bed) && progress > 0.0F;
            float strength = found.remembered() ? alpha * 0.55F : alpha;
            WorldRender$Bounds bounds = body(view, eye, found.box(), found.lid(), colour, working ? Math.max(strength, 0.4F) * (dug ? 0.45F : 1.0F) : strength);
            if (dug) {
               wave(view, found.box(), flow, progress, seconds);
            }

            if (bounds == null) {
               return working;
            } else {
               if (found.cover() != null && !working) {
                  body(view, eye, found.coverBox(), found.coverLid(), found.colour(), strength * 0.55F);
               }

               style.label(bounds, this.text(found, working, progress), found.ink(), eye.distanceTo(found.box().getCenter()), true);
               if (working) {
                  style.tracer(view, found.box().getCenter(), colour, 0.0);
               }

               return working;
            }
         }
      }
   }

   private String text(Mark found, boolean working, float progress) {
      if (!working) {
         return found.text();
      } else {
         String what = this.targetName != null ? this.targetName : found.what();
         String text = found.mine() ? found.name() : found.name() + " · " + what;
         return progress > 0.0F ? text + " " + (int)(progress * 100.0F) + "%" : text;
      }
   }

   private void nameTarget(ClientLevel level) {
      if (this.targetName == null && this.target != null && this.bed != null && !this.target.equals(this.bed)) {
         BlockState state = level.getBlockState(this.target);
         this.targetName = state.isAir() ? null : state.getBlock().getName().getString();
      }
   }

   private static String pretty(DyeColor colour) {
      String name = colour.getName().replace('_', ' ');
      return name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
   }

   private static int clamp(int rgb) {
      int r = rgb >> 16 & 0xFF;
      int g = rgb >> 8 & 0xFF;
      int b = rgb & 0xFF;
      int brightest = Math.max(r, Math.max(g, b));
      if (brightest == 0) {
         return -9539986;
      } else if (brightest >= 110 && brightest <= 225) {
         return 0xFF000000 | rgb & 16777215;
      } else {
         float scale = (float)(brightest < 110 ? 110 : 225) / brightest;
         return 0xFF000000 | Math.round(r * scale) << 16 | Math.round(g * scale) << 8 | Math.round(b * scale);
      }
   }

   private static WorldRender$Bounds body(WorldRender$View view, Vec3 eye, AABB box, Vec3[] lid, int colour, float alpha) {
      WorldRender$Bounds bounds = WorldRender.boxKeepFill(view, box, colour, 0.0F, onePass(alpha));
      if (eye.y > box.maxY) {
         WorldRender.polygon(view, lid != null ? lid : lid(box), WorldRender.fade(colour, onePass(alpha) * 0.5F));
      }

      return bounds;
   }

   private static float onePass(float alpha) {
      return 1.0F - (float)Math.sqrt(1.0F - Math.clamp(alpha, 0.0F, 1.0F));
   }

   private static Vec3[] lid(AABB box) {
      double y = box.maxY + 0.02;
      return new Vec3[]{new Vec3(box.minX, y, box.minZ), new Vec3(box.maxX, y, box.minZ), new Vec3(box.maxX, y, box.maxZ), new Vec3(box.minX, y, box.maxZ)};
   }

   private static void drawOurs(WorldRender$View view, EspStyle style, ClientLevel level, Vec3 eye, Collection<BlockPos> ours, float alpha) {
      for (BlockPos pos : ours) {
         BlockState state = level.getBlockState(pos);
         if (isBed(state)) {
            boolean labelled = state.getValue(BedBlock.PART) == BedPart.FOOT || !ours.contains(pos.relative(BedBlock.getConnectedDirection(state)));
            AABB box = HitVectors.blockAABB(level, pos);
            if (WorldRender.inView(view, box, 1.0)) {
               WorldRender$Bounds bounds = body(view, eye, box, null, OURS, alpha);
               if (labelled) {
                  style.label(bounds, "Your bed", OURS, eye.distanceTo(box.getCenter()), true);
               }
            }
         }
      }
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
   private static void wave(WorldRender$View view, AABB box, Direction travel, float progress, float seconds) {
      float crest = progress * 1.12F;
      float[] swell = (float[])SWELL.get();
      float[] lean = (float[])LEANS.get();

      for (int i = 0; i <= 14; i++) {
         float u = i / 14.0F;
         swell[i] = swell(u, crest, seconds);
         float near = Math.max(0.0F, 1.0F - Math.abs(crest - u) / 0.52F);
         lean[i] = 0.12F * swell[i] * near * near;
      }

      double behind = Math.min(crest, 1.0F);
      if (behind > 0.02) {
         WorldRender.boxKeepFill(view, slab(box, travel, 0.0, behind, 0.4F), WorldRender.fade(-15041344, 0.45F), 0.0F, 0.3F);
      }

      double near = side(view, box, travel);

      for (int i = 0; i < 14; i++) {
         if (!(swell[i] <= 0.001F) || !(swell[i + 1] <= 0.001F)) {
            double u0 = i / 14.0;
            double u1 = (i + 1) / 14.0;
            WorldRender.polygon(
               view,
               new Vec3[]{
                  at(box, travel, u0, 0.0, near),
                  at(box, travel, u1, 0.0, near),
                  at(box, travel, u1 + lean[i + 1], swell[i + 1], near),
                  at(box, travel, u0 + lean[i], swell[i], near)
               },
               WorldRender.fade(water(Math.max(swell[i], swell[i + 1])), 0.78F)
            );
         }
      }

      for (int ix = 0; ix < 14; ix++) {
         if (!(swell[ix] <= 0.001F) || !(swell[ix + 1] <= 0.001F)) {
            double u0 = ix / 14.0 + lean[ix];
            double u1 = (ix + 1) / 14.0 + lean[ix + 1];
            WorldRender.polygon(
               view,
               new Vec3[]{
                  at(box, travel, u0, swell[ix], 0.0),
                  at(box, travel, u0, swell[ix], 1.0),
                  at(box, travel, u1, swell[ix + 1], 1.0),
                  at(box, travel, u1, swell[ix + 1], 0.0)
               },
               water(Math.max(swell[ix], swell[ix + 1]))
            );
            float mid = (ix + 0.5F) / 14.0F;
            if (Math.abs(crest - mid) < 0.1F) {
               double lift = 0.035;
               WorldRender.polygon(
                  view,
                  new Vec3[]{
                     at(box, travel, u0, swell[ix] + lift, 0.0),
                     at(box, travel, u0, swell[ix] + lift, 1.0),
                     at(box, travel, u1, swell[ix + 1] + lift, 1.0),
                     at(box, travel, u1, swell[ix + 1] + lift, 0.0)
                  },
                  WorldRender.fade(-721665, 0.72F * (1.0F - Math.abs(crest - mid) / 0.1F))
               );
            }
         }
      }

      if (progress > 0.86F) {
         float burst = (progress - 0.86F) / 0.13999999F;
         double climb = 0.4F + 0.9299999833106994 * burst;
         WorldRender.polygon(
            view,
            new Vec3[]{at(box, travel, 1.0, 0.0, 0.0), at(box, travel, 1.0, 0.0, 1.0), at(box, travel, 1.0, climb, 1.0), at(box, travel, 1.0, climb, 0.0)},
            WorldRender.fade(-721665, 0.16F + 0.5F * (1.0F - burst))
         );
      }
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
   private static float swell(float u, float crest, float seconds) {
      float behind = crest - u;
      if (behind < -0.12F) {
         return 0.0F;
      } else {
         float body = 0.4F * Math.clamp(behind / 0.26F + 1.0F, 0.0F, 1.0F);
         float width = behind >= 0.0F ? 0.15F : 0.085F;
         float peak = 0.58F * (float)Math.exp(-(behind * behind) / (width * width));
         float ripple = behind <= 0.0F ? 0.0F : 0.07F * (float)Math.sin(behind * 14.0F - seconds * 2.6F * 6.2832F) * (float)Math.exp(-behind * 3.2F);
         return Math.max(0.0F, body + peak + ripple);
      }
   }

   private static int water(float height) {
      float thin = Math.clamp((height - 0.4F) / 0.58F, 0.0F, 1.0F);
      return WorldRender.fade(blend(-15041344, -11548184, thin), 0.32F + 0.32F * thin);
   }

   private static double side(WorldRender$View view, AABB box, Direction travel) {
      double[] basis = view.basis();
      if (travel.getAxis() == Axis.X) {
         return basis[2] < (box.minZ + box.maxZ) / 2.0 ? 0.0 : 1.0;
      } else {
         return basis[0] < (box.minX + box.maxX) / 2.0 ? 0.0 : 1.0;
      }
   }

   private static int blend(int from, int to, float amount) {
      int out = 0;

      for (int shift = 0; shift < 32; shift += 8) {
         int a = from >>> shift & 0xFF;
         int b = to >>> shift & 0xFF;
         out |= Math.round(a + (b - a) * amount) << shift;
      }

      return out;
   }

   private static Vec3 at(AABB box, Direction travel, double u, double h, double s) {
      double along = Math.clamp(u, -0.2, 1.2);
      double y = box.minY + box.getYsize() * h;
      if (travel.getAxis() == Axis.X) {
         double x = travel == Direction.EAST ? box.minX + box.getXsize() * along : box.maxX - box.getXsize() * along;
         return new Vec3(x, y, box.minZ + box.getZsize() * s);
      } else {
         double z = travel == Direction.SOUTH ? box.minZ + box.getZsize() * along : box.maxZ - box.getZsize() * along;
         return new Vec3(box.minX + box.getXsize() * s, y, z);
      }
   }

   private static AABB slab(AABB box, Direction travel, double from, double to, double h) {
      Vec3 a = at(box, travel, from, 0.0, 0.0);
      Vec3 b = at(box, travel, to, h, 1.0);
      return new AABB(Math.min(a.x, b.x), a.y, Math.min(a.z, b.z), Math.max(a.x, b.x), b.y, Math.max(a.z, b.z));
   }

   private static Direction travel(ClientLevel level, BlockPos bed) {
      BlockState state = level.getBlockState(bed);
      if (!isBed(state)) {
         return Direction.NORTH;
      } else {
         Direction connected = BedBlock.getConnectedDirection(state);
         return state.getValue(BedBlock.PART) == BedPart.HEAD ? connected : connected.getOpposite();
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static void faceQuad(WorldRender$View view, AABB box, Direction direction, int colour) {
      double out = 0.02;

      Vec3[] corners = switch (1.$SwitchMap$net$minecraft$core$Direction$Axis[direction.getAxis().ordinal()]) {
         case 1 -> {
            double x = direction == Direction.EAST ? box.maxX + out : box.minX - out;
            yield new Vec3[]{
               new Vec3(x, box.minY, box.minZ), new Vec3(x, box.minY, box.maxZ), new Vec3(x, box.maxY, box.maxZ), new Vec3(x, box.maxY, box.minZ)
            };
         }
         case 2 -> {
            double y = direction == Direction.UP ? box.maxY + out : box.minY - out;
            yield new Vec3[]{
               new Vec3(box.minX, y, box.minZ), new Vec3(box.maxX, y, box.minZ), new Vec3(box.maxX, y, box.maxZ), new Vec3(box.minX, y, box.maxZ)
            };
         }
         case 3 -> {
            double z = direction == Direction.SOUTH ? box.maxZ + out : box.minZ - out;
            yield new Vec3[]{
               new Vec3(box.minX, box.minY, z), new Vec3(box.maxX, box.minY, z), new Vec3(box.maxX, box.maxY, z), new Vec3(box.minX, box.maxY, z)
            };
         }
         default -> throw new MatchException(null, null);
      };
      WorldRender.polygon(view, corners, colour);
   }

   private static void dashed(WorldRender$View view, Vec3 from, Vec3 to, int colour) {
      if (WorldRender.inView(view, from, to, 1.0)) {
         for (int i = 0; i < 9; i += 2) {
            Vec3 a = from.lerp(to, i / 9.0);
            Vec3 b = from.lerp(to, (i + 1) / 9.0);
            WorldRender.line(view, a, b, colour, 1.5F);
         }
      }
   }

   private void drawFlashes(WorldRender$View view, long now) {
      Iterator<Flash> playing = this.flashes.iterator();

      while (playing.hasNext()) {
         Flash flash = (Flash)playing.next();
         float age = (float)(now - flash.started()) / 420.0F;
         if (age >= 1.0F) {
            playing.remove();
         } else {
            double grow = 0.4 * (1.0 - Math.pow(1.0 - age, 3.0));
            float alpha = (1.0F - age) * (1.0F - age);
            AABB box = new AABB(flash.pos()).inflate(grow);
            if (WorldRender.inView(view, box, 1.0)) {
               WorldRender.box(view, box, WorldRender.fade(flash.colour(), alpha), 0.0F, 0.3F * alpha);
            }
         }
      }
   }
}
