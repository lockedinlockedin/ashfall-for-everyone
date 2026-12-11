package com.notmeower.client.impl.modules.rift;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.rift.AutoGlyph.Particle;
import com.notmeower.client.impl.utils.BlockInteraction;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.PriorityQueue;
import java.util.Set;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public class AutoGlyph extends SubModule {
   static final String WAND_ID = "WAND_OF_WARDING";
   private static final String SUCCESS = "A Warding Spell layer has been casted upon the house!";
   private static final String FAILURE = "Warding Spells must be cast precisely!";
   private static final long KEEP_NANOS = 2000000000L;
   private static final int KEEP_MAX = 6000;
   private static final double GATHER_RANGE = 24.0;
   private static final float LOOKED_AT = 8.0F;
   private static final double NEAR = 4.0;
   private static final int COOLDOWN_TICKS = 60;
   private static final int IDLE_REPORT_TICKS = 40;
   static final double LINK = 1.0;
   private static final int MIN_POINTS = 30;
   private static final float ON_START = 1.5F;
   private static final float MAX_TURN = 30.0F;
   private static final int HOLD_END = 5;
   private static final int SETTLE_TICKS = 40;
   private static final double SPEED = 0.05;
   private final BooleanSetting debug = this.register(
      new BooleanSetting("Glyph Debug", false).devOnly().describe("Says in chat how each glyph trace went, and saves what it saw to a file.")
   );
   private final ArrayDeque<Particle> recent = new ArrayDeque();
   private List<Vec3> path;
   private double along;
   private int holdEnd;
   private boolean aiming;
   private final float[] carry = new float[2];
   private int heldTicks;
   private List<Vec3> tracedBand;
   private float worstOff;
   private double worstAlong;
   private final List<String> traceLog = new ArrayList();
   private Path traceFile;
   private int cooldown;
   private int idleReport;

   public AutoGlyph() {
      super("Auto Glyph", false);
      this.toggle().describe("While you hold the Warding Diamathame, traces the glyph you are looking at for you, end to end. Your camera does not move.");
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundLevelParticlesPacket particles) {
         Minecraft.getInstance().execute(() -> this.onParticles(particles));
      }
   }

   private void onParticles(ClientboundLevelParticlesPacket particles) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null && holding(self)) {
         Vec3 at = new Vec3(particles.getX(), particles.getY(), particles.getZ());
         if (!(at.distanceToSqr(self.getEyePosition()) > 576.0)) {
            this.recent.addLast(new Particle(at, kind(particles.getParticle()), System.nanoTime()));

            while (this.recent.size() > 6000) {
               this.recent.removeFirst();
            }
         }
      }
   }

   private static String kind(ParticleOptions options) {
      String type = String.valueOf(BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType()));
      return options instanceof DustParticleOptions dust ? type + dust.getColor() : type;
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      long now = System.nanoTime();

      while (!this.recent.isEmpty() && now - ((Particle)this.recent.peekFirst()).nanos() > 2000000000L) {
         this.recent.removeFirst();
      }

      if (self == null || minecraft.screen != null || BlockInteraction.active() || !holding(self)) {
         this.stop();
         this.heldTicks = 0;
      } else if (this.heldTicks < 40) {
         this.heldTicks++;
      } else if (this.cooldown > 0) {
         this.cooldown--;
      } else if (this.path == null) {
         this.start(self);
      } else {
         this.trace(self);
      }
   }

   private void start(LocalPlayer self) {
      Vec3 eye = self.getEyePosition();
      Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
      Vec3 from = camera.position();
      float yaw = camera.yRot();
      float pitch = camera.xRot();
      Particle looked = null;
      float nearestAngle = Float.MAX_VALUE;
      Particle close = null;
      double nearestDistance = Double.MAX_VALUE;

      for (Particle particle : this.recent) {
         float[] look = RotationUtils.look(from, particle.at());
         float off = RotationUtils.angleBetween(yaw, pitch, look[0], look[1]);
         if (off < nearestAngle) {
            nearestAngle = off;
            looked = particle;
         }

         double distance = particle.at().distanceTo(eye);
         if (distance < nearestDistance) {
            nearestDistance = distance;
            close = particle;
         }
      }

      Particle seed = nearestAngle <= 8.0F ? looked : (nearestDistance <= 4.0 ? close : null);
      if (seed == null) {
         this.idle(
            String.format(
               Locale.ROOT, "%d particles seen, nearest %.1f blocks away and %.1f° from the crosshair", this.recent.size(), nearestDistance, nearestAngle
            )
         );
      } else {
         List<Vec3> band = this.band(seed);
         if (band.size() < 30) {
            this.idle("the glyph there is only " + band.size() + " particles of " + seed.kind() + ", fewer than 30");
         } else {
            double yawRad = Math.toRadians(yaw);
            Vec3 left = new Vec3(Math.cos(yawRad), 0.0, Math.sin(yawRad));
            List<Vec3> line = path(band, left);
            if (line.size() < 2) {
               this.idle("no line found through " + band.size() + " particles");
            } else {
               this.path = line;
               this.tracedBand = band;
               this.worstOff = 0.0F;
               this.worstAlong = 0.0;
               this.traceLog.clear();
               if (this.debug.get()) {
                  Chat.send(
                     String.format(
                        Locale.ROOT,
                        "Auto Glyph: tracing %d points, %.1f blocks of glyph, from %.1f %.1f %.1f.",
                        band.size(),
                        length(line),
                        ((Vec3)line.getFirst()).x,
                        ((Vec3)line.getFirst()).y,
                        ((Vec3)line.getFirst()).z
                     )
                  );
                  this.traceFile = this.dump(self, seed, band, line, line);
               }

               this.along = -1.0;
               this.holdEnd = 0;
               this.carry[0] = 0.0F;
               this.carry[1] = 0.0F;
               Logger.info(
                  "auto glyph: tracing kind="
                     + seed.kind()
                     + " particles="
                     + band.size()
                     + " waypoints="
                     + line.size()
                     + " length="
                     + String.format(Locale.ROOT, "%.1f", length(line))
               );
            }
         }
      }
   }

   private void idle(String why) {
      if (this.debug.get() && ++this.idleReport >= 40) {
         this.idleReport = 0;
         Chat.send("Auto Glyph: not tracing, " + why + ".");
      }
   }

   private List<Vec3> band(Particle seed) {
      List<Vec3> kind = new ArrayList();
      Set<Vec3> distinct = new HashSet();

      for (Particle particle : this.recent) {
         if (particle.kind().equals(seed.kind()) && distinct.add(particle.at())) {
            kind.add(particle.at());
         }
      }

      boolean[] taken = new boolean[kind.size()];
      List<Vec3> band = new ArrayList();
      ArrayDeque<Vec3> open = new ArrayDeque();
      open.add(seed.at());

      while (!open.isEmpty()) {
         Vec3 at = (Vec3)open.poll();

         for (int i = 0; i < kind.size(); i++) {
            if (!taken[i] && ((Vec3)kind.get(i)).distanceToSqr(at) <= 1.0) {
               taken[i] = true;
               band.add((Vec3)kind.get(i));
               open.add((Vec3)kind.get(i));
            }
         }
      }

      return band;
   }

   private void trace(LocalPlayer self) {
      Vec3 eye = SilentAim.sentEye(self);
      float fromYaw = RotationUtils.wireYaw(self);
      float fromPitch = ((AccessorLocalPlayer)self).ashfall$lastSentXRot();
      Vec3 aim;
      if (this.along < 0.0) {
         aim = (Vec3)this.path.getFirst();
         float[] want = RotationUtils.look(eye, aim);
         if (RotationUtils.angleBetween(fromYaw, fromPitch, want[0], want[1]) < 1.5F) {
            this.along = 0.0;
         }
      } else {
         this.along += 0.05;
         double total = length(this.path);
         if (this.along >= total) {
            this.along = total;
            if (++this.holdEnd > 5) {
               this.finish();
               return;
            }
         }

         aim = pointReached(this.path, this.along);
         float off = this.offBand(eye, aim);
         if (off > this.worstOff) {
            this.worstOff = off;
            this.worstAlong = this.along;
         }
      }

      if (this.debug.get()) {
         this.traceLog
            .add(
               String.format(
                  Locale.ROOT,
                  "tick along=%.2f aim=%.2f,%.2f,%.2f wire=%.2f,%.2f off_wire=%.2f",
                  this.along,
                  aim.x,
                  aim.y,
                  aim.z,
                  fromYaw,
                  fromPitch,
                  this.offBandRay(eye, fromYaw, fromPitch)
               )
            );
      }

      float[] want = RotationUtils.look(eye, aim);
      float[] step = RotationUtils.snapStep(fromYaw, fromPitch, RotationUtils.unwrap(want[0], fromYaw), want[1], 30.0F, 30.0F, this.carry);
      this.aiming = SilentAim.set(step[0], step[1], this, true);
      if (!this.aiming) {
         this.finish();
      }
   }

   private void finish() {
      if (this.debug.get() && this.path != null) {
         this.appendTrace("finished along=" + String.format(Locale.ROOT, "%.2f", this.along));
      }

      this.stop();
      this.cooldown = 60;
   }

   private void stop() {
      if (this.aiming) {
         SilentAim.release(this);
         this.aiming = false;
      }

      this.path = null;
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         String line = event.getMessage().replaceAll("§.", "").strip();
         if (line.equals("A Warding Spell layer has been casted upon the house!") || line.equals("Warding Spells must be cast precisely!")) {
            boolean failed = line.equals("Warding Spells must be cast precisely!");
            String how = this.path == null
               ? "after the trace had ended"
               : (this.along < 0.0 ? "while turning onto the glyph" : String.format(Locale.ROOT, "%.2f of %.2f blocks in", this.along, length(this.path)));
            Logger.info("auto glyph: " + (failed ? "failed" : "cast") + " " + how);
            if (this.debug.get()) {
               if (failed) {
                  Chat.send(
                     String.format(
                        Locale.ROOT, "Auto Glyph: failed %s; the aim was at most %.1f° off the glyph (%.2f blocks in).", how, this.worstOff, this.worstAlong
                     )
                  );
               }

               this.appendTrace((failed ? "FAILED " : "CAST ") + how);
            }

            if (this.path != null) {
               this.finish();
            }
         }
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.stop();
      this.recent.clear();
   }

   @Override
   protected void onDisable() {
      this.heldTicks = 0;
      this.stop();
      this.recent.clear();
      this.cooldown = 0;
   }

   private float offBand(Vec3 eye, Vec3 aim) {
      float[] look = RotationUtils.look(eye, aim);
      return this.offBandRay(eye, look[0], look[1]);
   }

   private float offBandRay(Vec3 eye, float yaw, float pitch) {
      float best = Float.MAX_VALUE;
      if (this.tracedBand == null) {
         return best;
      } else {
         for (Vec3 particle : this.tracedBand) {
            float[] look = RotationUtils.look(eye, particle);
            best = Math.min(best, RotationUtils.angleBetween(yaw, pitch, look[0], look[1]));
         }

         return best;
      }
   }

   private Path dump(LocalPlayer self, Particle seed, List<Vec3> band, List<Vec3> line, List<Vec3> traced) {
      StringBuilder out = new StringBuilder();
      Vec3 eye = self.getEyePosition();
      out.append(
         String.format(
            Locale.ROOT,
            "eye %.3f %.3f %.3f camera %.2f %.2f seed %s %.3f %.3f %.3f%n",
            eye.x,
            eye.y,
            eye.z,
            self.getYRot(),
            self.getXRot(),
            seed.kind(),
            seed.at().x,
            seed.at().y,
            seed.at().z
         )
      );

      for (Particle particle : this.recent) {
         out.append(String.format(Locale.ROOT, "particle %s %.3f %.3f %.3f%n", particle.kind(), particle.at().x, particle.at().y, particle.at().z));
      }

      for (Vec3 p : band) {
         out.append(String.format(Locale.ROOT, "band %.3f %.3f %.3f%n", p.x, p.y, p.z));
      }

      for (Vec3 p : line) {
         out.append(String.format(Locale.ROOT, "line %.3f %.3f %.3f%n", p.x, p.y, p.z));
      }

      for (Vec3 p : traced) {
         out.append(String.format(Locale.ROOT, "path %.3f %.3f %.3f%n", p.x, p.y, p.z));
      }

      try {
         Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("ashfall").resolve("glyph-traces");
         Files.createDirectories(dir);
         Path file = dir.resolve("glyph-" + System.currentTimeMillis() + ".txt");
         Files.writeString(file, out);
         return file;
      } catch (IOException var10) {
         Logger.error("auto glyph: could not write the trace file: " + var10.getMessage());
         return null;
      }
   }

   private void appendTrace(String last) {
      if (this.traceFile != null) {
         StringBuilder out = new StringBuilder();

         for (String entry : this.traceLog) {
            out.append(entry).append(System.lineSeparator());
         }

         out.append(last).append(System.lineSeparator());
         this.traceLog.clear();

         try {
            Files.writeString(this.traceFile, out, StandardOpenOption.APPEND);
         } catch (IOException var5) {
            Logger.error("auto glyph: could not write the trace file: " + var5.getMessage());
         }
      }
   }

   private static boolean holding(LocalPlayer self) {
      if (!LocationUtils.isCurrentArea(Island.RIFT)) {
         return false;
      } else {
         ItemStack stack = self.getMainHandItem();
         return "WAND_OF_WARDING".equals(ItemTags.skyblockId(stack)) || stack.getHoverName().getString().contains("Warding Diamathame");
      }
   }

   static List<Vec3> path(List<Vec3> points, Vec3 left) {
      List<Vec3> nodes = new ArrayList(new LinkedHashSet(points));
      int n = nodes.size();
      if (n < 2) {
         return nodes;
      } else {
         double spacing = spacing(nodes);
         List<List<Integer>> links = links(nodes, spacing * 1.5);
         int tipA = farthest(distances(nodes, links, 0));
         double[] fromA = distances(nodes, links, tipA);
         int tipB = farthest(fromA);
         int end = ((Vec3)nodes.get(tipA)).dot(left) >= ((Vec3)nodes.get(tipB)).dot(left) ? tipA : tipB;
         double[] fromEnd = end == tipA ? fromA : distances(nodes, links, end);
         int[] piece = new int[n];
         Arrays.fill(piece, -1);
         List<List<Integer>> pieces = new ArrayList();

         for (int i = 0; i < n; i++) {
            if (piece[i] < 0 && !Double.isInfinite(fromEnd[i])) {
               int slice = (int)Math.round(fromEnd[i] / spacing);
               List<Integer> members = new ArrayList();
               ArrayDeque<Integer> open = new ArrayDeque();
               open.add(i);
               piece[i] = pieces.size();

               while (!open.isEmpty()) {
                  int at = (Integer)open.poll();
                  members.add(at);

                  for (int next : (List)links.get(at)) {
                     if (piece[next] < 0 && !Double.isInfinite(fromEnd[next]) && (int)Math.round(fromEnd[next] / spacing) == slice) {
                        piece[next] = pieces.size();
                        open.add(next);
                     }
                  }
               }

               pieces.add(members);
            }
         }

         int count = pieces.size();
         Vec3[] middle = new Vec3[count];

         for (int p = 0; p < count; p++) {
            Vec3 sum = Vec3.ZERO;

            for (int member : (List)pieces.get(p)) {
               sum = sum.add((Vec3)nodes.get(member));
            }

            middle[p] = sum.scale(1.0 / ((List)pieces.get(p)).size());
         }

         List<List<Integer>> joined = new ArrayList();

         for (int p = 0; p < count; p++) {
            joined.add(new ArrayList());
         }

         for (int ix = 0; ix < n; ix++) {
            for (int nextx : (List)links.get(ix)) {
               int a = piece[ix];
               int b = piece[nextx];
               if (a >= 0 && b >= 0 && a != b && !((List)joined.get(a)).contains(b)) {
                  ((List)joined.get(a)).add(b);
                  ((List)joined.get(b)).add(a);
               }
            }
         }

         List<Integer> order = new ArrayList();
         boolean[] seen = new boolean[count];
         walk(piece[end], joined, middle, seen, order);
         trimReturn(order);
         List<Vec3> line = new ArrayList();

         for (int p : order) {
            List<Vec3> remaining = new ArrayList();

            for (int member : (List)pieces.get(p)) {
               remaining.add((Vec3)nodes.get(member));
            }

            while (!remaining.isEmpty()) {
               Vec3 from = line.isEmpty() ? (Vec3)nodes.get(end) : (Vec3)line.getLast();
               Vec3 nextxx = (Vec3)remaining.getFirst();

               for (Vec3 candidate : remaining) {
                  if (candidate.distanceToSqr(from) < nextxx.distanceToSqr(from)) {
                     nextxx = candidate;
                  }
               }

               remaining.remove(nextxx);
               line.add(nextxx);
            }
         }

         return line;
      }
   }

   static double spacing(List<Vec3> nodes) {
      double[] nearest = new double[nodes.size()];

      for (int i = 0; i < nodes.size(); i++) {
         double best = Double.MAX_VALUE;

         for (int j = 0; j < nodes.size(); j++) {
            if (i != j) {
               best = Math.min(best, ((Vec3)nodes.get(i)).distanceToSqr((Vec3)nodes.get(j)));
            }
         }

         nearest[i] = Math.sqrt(best);
      }

      Arrays.sort(nearest);
      return Math.max(0.001, nearest[nearest.length / 2]);
   }

   private static void walk(int at, List<List<Integer>> joined, Vec3[] middle, boolean[] seen, List<Integer> line) {
      ArrayDeque<Integer> stack = new ArrayDeque();
      seen[at] = true;
      line.add(at);
      stack.push(at);

      while (!stack.isEmpty()) {
         int top = (Integer)stack.peek();
         int chosen = -1;
         double best = Double.MAX_VALUE;

         for (int candidate : (List)joined.get(top)) {
            if (!seen[candidate]) {
               double d = middle[candidate].distanceToSqr(middle[top]);
               if (d < best) {
                  best = d;
                  chosen = candidate;
               }
            }
         }

         if (chosen < 0) {
            stack.pop();
            if (!stack.isEmpty()) {
               line.add((Integer)stack.peek());
            }
         } else {
            seen[chosen] = true;
            line.add(chosen);
            stack.push(chosen);
         }
      }
   }

   private static void trimReturn(List<Integer> line) {
      Set<Integer> reached = new HashSet();
      int lastNew = 0;

      for (int i = 0; i < line.size(); i++) {
         if (reached.add((Integer)line.get(i))) {
            lastNew = i;
         }
      }

      line.subList(lastNew + 1, line.size()).clear();
   }

   private static List<List<Integer>> links(List<Vec3> nodes, double reach) {
      List<List<Integer>> links = new ArrayList(nodes.size());

      for (int i = 0; i < nodes.size(); i++) {
         links.add(new ArrayList());
      }

      for (int i = 0; i < nodes.size(); i++) {
         for (int j = i + 1; j < nodes.size(); j++) {
            if (((Vec3)nodes.get(i)).distanceToSqr((Vec3)nodes.get(j)) <= reach * reach) {
               ((List)links.get(i)).add(j);
               ((List)links.get(j)).add(i);
            }
         }
      }

      return links;
   }

   private static double[] distances(List<Vec3> nodes, List<List<Integer>> links, int from) {
      double[] distance = new double[nodes.size()];
      Arrays.fill(distance, Double.POSITIVE_INFINITY);
      distance[from] = 0.0;
      PriorityQueue<double[]> open = new PriorityQueue(Comparator.comparingDouble(entry -> entry[0]));
      open.add(new double[]{0.0, from});

      while (!open.isEmpty()) {
         double[] top = (double[])open.poll();
         int at = (int)top[1];
         if (!(top[0] > distance[at])) {
            for (int next : (List)links.get(at)) {
               double through = distance[at] + ((Vec3)nodes.get(at)).distanceTo((Vec3)nodes.get(next));
               if (through < distance[next]) {
                  distance[next] = through;
                  open.add(new double[]{through, next});
               }
            }
         }
      }

      return distance;
   }

   private static int farthest(double[] distance) {
      int best = 0;

      for (int i = 1; i < distance.length; i++) {
         if (!Double.isInfinite(distance[i]) && distance[i] > distance[best]) {
            best = i;
         }
      }

      return best;
   }

   static double length(List<Vec3> line) {
      double total = 0.0;

      for (int i = 1; i < line.size(); i++) {
         total += ((Vec3)line.get(i - 1)).distanceTo((Vec3)line.get(i));
      }

      return total;
   }

   static Vec3 pointReached(List<Vec3> line, double along) {
      for (int i = 1; i < line.size(); i++) {
         double segment = ((Vec3)line.get(i - 1)).distanceTo((Vec3)line.get(i));
         if (along < segment - 1.0E-9) {
            return (Vec3)line.get(i - 1);
         }

         along -= segment;
      }

      return (Vec3)line.getLast();
   }

   static Vec3 pointAt(List<Vec3> line, double along) {
      for (int i = 1; i < line.size(); i++) {
         double segment = ((Vec3)line.get(i - 1)).distanceTo((Vec3)line.get(i));
         if (along <= segment) {
            return segment == 0.0 ? (Vec3)line.get(i) : ((Vec3)line.get(i - 1)).lerp((Vec3)line.get(i), along / segment);
         }

         along -= segment;
      }

      return (Vec3)line.getLast();
   }
}
