package com.notmeower.client.autoroute.legit;

import com.notmeower.client.autoroute.legit.LegitRing.Frame;
import com.notmeower.client.autoroute.legit.LegitSyncLog.Sample;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.ConfigPaths;
import com.notmeower.client.impl.utils.PingTracker;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.ServerClock;
import com.notmeower.client.impl.utils.Setbacks;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
public final class LegitSyncLog {
   private static final double DRIFT_NOTE = 0.3;
   private static final double MIN_STEP = 0.05;
   private static final double WARP_STEP = 2.0;
   private static final int IDLE_CLOSE_TICKS = 100;
   private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT);
   private BufferedWriter play;
   private Path playFile;
   private BufferedWriter record;
   private Path recordFile;
   private long recordStartedAt;
   private Vec3 recordLastFeet;
   private int recordPointNo;
   private int idle;
   private int unflushed;
   private long startedAt;
   private int lastPositionPackets = -1;
   private Vec3 lastFeet;
   private boolean lastHeld;
   private LegitRing segment;
   private int segmentNo;
   private double worstDrift;
   private double startDrift = Double.NaN;
   private boolean playedAny;
   private int worstFrame = -1;
   private boolean driftNoted;
   private final List<Double> ratios = new ArrayList();
   private int heldTicks;
   private int positionPackets;
   private int sprintMismatch;
   private double runWorst;
   private String runWorstWhere = "";

   public void recordTick(Minecraft minecraft, LocalPlayer self, int kept, int keys) {
      if (this.record == null) {
         this.recordFile = open("record");
         this.record = writer(
            this.recordFile, "t_ms,point,frame,x,y,z,step_h,keys,sprinting,on_ground,crouching,h_collision,attr_base,attr_value,walk_speed,tick_rate"
         );
         this.recordStartedAt = System.currentTimeMillis();
         this.recordLastFeet = null;
         this.recordPointNo = 1;
         if (this.record == null) {
            return;
         }
      }

      Vec3 feet = self.position();
      double step = this.recordLastFeet == null ? 0.0 : Math.hypot(feet.x - this.recordLastFeet.x, feet.z - this.recordLastFeet.z);
      this.recordLastFeet = feet;
      this.write(
         this.record,
         String.join(
            ",",
            Long.toString(System.currentTimeMillis() - this.recordStartedAt),
            Integer.toString(this.recordPointNo),
            kept < 0 ? "skip" : Integer.toString(kept),
            f(feet.x),
            f(feet.y),
            f(feet.z),
            f(step),
            keys(keys),
            b(self.isSprinting()),
            b(self.onGround()),
            b(self.isCrouching()),
            b(self.horizontalCollision),
            attribute(self),
            f(minecraft.level == null ? 20.0 : minecraft.level.tickRateManager().tickrate())
         )
      );
   }

   public void recordPointEnd() {
      this.recordPointNo++;
   }

   public void recordEnd() {
      if (this.record != null) {
         close(this.record);
         this.record = null;
         Logger.info("legit sync: recording log file=" + this.recordFile);
         this.recordFile = null;
      }
   }

   public void playTick(Minecraft minecraft, LocalPlayer self, LegitRing source, LegitRing world, int played, String hold) {
      int packets = Setbacks.total;
      int newPackets = this.lastPositionPackets < 0 ? 0 : packets - this.lastPositionPackets;
      this.lastPositionPackets = packets;
      if (source != null && world != null) {
         this.idle = 0;
         if (this.play != null || this.openPlay()) {
            if (source != this.segment) {
               this.endSegment();
               this.segment = source;
               this.segmentNo++;
               this.lastFeet = null;
            }

            Sample sample = this.measure(self, world, played);
            boolean held = played < 0;
            this.countTick(self, sample, held, newPackets);
            if (!Double.isNaN(sample.drift())) {
               this.trackDrift(self, world, played, sample);
            }

            this.lastFeet = sample.feet();
            this.lastHeld = held;
            this.writePlayRow(self, world, played, hold, newPackets, sample);
         }
      } else {
         if (this.play != null && ++this.idle > 100) {
            this.closePlay();
         }

         this.lastFeet = null;
      }
   }

   private Sample measure(LocalPlayer self, LegitRing world, int played) {
      Vec3 feet = self.position();
      double step = this.lastFeet == null ? Double.NaN : Math.hypot(feet.x - this.lastFeet.x, feet.z - this.lastFeet.z);
      List<Vec3> path = world.path();
      List<Frame> frames = world.frames();
      boolean hasPath = played >= 0 && path.size() == frames.size() && played < path.size();
      Vec3 rec = hasPath ? (Vec3)path.get(played) : null;
      double recStep = hasPath && played > 0 ? Math.hypot(rec.x - ((Vec3)path.get(played - 1)).x, rec.z - ((Vec3)path.get(played - 1)).z) : Double.NaN;
      double drift = rec == null ? Double.NaN : Math.hypot(feet.x - rec.x, feet.z - rec.z);
      double ratio = recStep >= 0.05 && recStep < 2.0 && step >= 0.0 ? step / recStep : Double.NaN;
      Frame frame = played >= 0 && played < frames.size() ? (Frame)frames.get(played) : null;
      float yawOff = frame == null ? Float.NaN : RotationUtils.wrapDegrees(self.getYRot() - frame.yaw());
      return new Sample(feet, rec, drift, recStep, step, ratio, frame, yawOff);
   }

   private void countTick(LocalPlayer self, Sample sample, boolean held, int newPackets) {
      if (held && this.playedAny) {
         this.heldTicks++;
      }

      this.playedAny |= !held;
      this.positionPackets += newPackets;
      if (!Double.isNaN(sample.ratio()) && !held && !this.lastHeld && newPackets == 0 && self.onGround()) {
         this.ratios.add(sample.ratio());
      }

      Frame frame = sample.frame();
      if (frame != null && frame.has(64) != self.isSprinting()) {
         this.sprintMismatch++;
      }
   }

   private boolean openPlay() {
      this.playFile = open("play");
      this.play = writer(
         this.playFile,
         "t_ms,segment,frame,hold,rec_x,rec_y,rec_z,x,y,z,drift_h,drift_y,rec_step_h,step_h,step_ratio,keys,sprinting,on_ground,crouching,using,h_collision,yaw_off,vx,vz,attr_base,attr_value,walk_speed,rec_speed_stat,ping,tps,position_packets"
      );
      this.startedAt = System.currentTimeMillis();
      this.segmentNo = 0;
      this.segment = null;
      this.runWorst = 0.0;
      this.runWorstWhere = "";
      return this.play != null;
   }

   private void trackDrift(LocalPlayer self, LegitRing world, int played, Sample sample) {
      double drift = sample.drift();
      if (Double.isNaN(this.startDrift)) {
         this.startDrift = drift;
      }

      if (drift > this.worstDrift) {
         this.worstDrift = drift;
         this.worstFrame = played;
      }

      if (drift > this.runWorst) {
         this.runWorst = drift;
         this.runWorstWhere = "point " + this.segmentNo + " frame " + played;
      }

      if (!this.driftNoted && drift > 0.3) {
         this.driftNoted = true;
         Logger.info(
            "legit sync: off the recording seg="
               + this.segmentNo
               + " frame="
               + played
               + " drift="
               + f(drift)
               + " step="
               + f(sample.step())
               + " rec_step="
               + f(sample.recStep())
               + " keys="
               + keys(sample.frame().keys())
               + " sprinting="
               + self.isSprinting()
               + " ground="
               + self.onGround()
               + " wall="
               + self.horizontalCollision
               + " attr="
               + f(attrValue(self))
               + " stat="
               + Math.round(world.speedStat())
               + " ping="
               + PingTracker.currentMs()
         );
      }
   }

   private void writePlayRow(LocalPlayer self, LegitRing world, int played, String hold, int newPackets, Sample sample) {
      this.write(this.play, String.join(",", this.whereCells(played, hold, sample), this.bodyCells(self, world, newPackets, sample)));
   }

   private String whereCells(int played, String hold, Sample sample) {
      Vec3 feet = sample.feet();
      Vec3 rec = sample.rec();
      return String.join(
         ",",
         Long.toString(System.currentTimeMillis() - this.startedAt),
         Integer.toString(this.segmentNo),
         played < 0 ? "" : Integer.toString(played),
         hold == null ? "" : hold,
         rec == null ? "" : f(rec.x),
         rec == null ? "" : f(rec.y),
         rec == null ? "" : f(rec.z),
         f(feet.x),
         f(feet.y),
         f(feet.z),
         f(sample.drift()),
         rec == null ? "" : f(feet.y - rec.y),
         f(sample.recStep()),
         f(sample.step()),
         f(sample.ratio())
      );
   }

   private String bodyCells(LocalPlayer self, LegitRing world, int newPackets, Sample sample) {
      Frame frame = sample.frame();
      Vec3 motion = self.getDeltaMovement();
      return String.join(
         ",",
         frame == null ? "" : keys(frame.keys()),
         b(self.isSprinting()),
         b(self.onGround()),
         b(self.isCrouching()),
         b(self.isUsingItem()),
         b(self.horizontalCollision),
         f(sample.yawOff()),
         f(motion.x),
         f(motion.z),
         attribute(self),
         Integer.toString(Math.round(world.speedStat())),
         Integer.toString(PingTracker.currentMs()),
         f(ServerClock.tps(2000L)),
         Integer.toString(newPackets)
      );
   }

   public void close() {
      this.closePlay();
      this.recordEnd();
   }

   private void closePlay() {
      if (this.play != null) {
         this.endSegment();
         close(this.play);
         this.play = null;
         Logger.info("legit sync: play log file=" + this.playFile + " worst=" + f(this.runWorst) + " at " + this.runWorstWhere);
         Chat.send(
            "Route sync log saved to "
               + this.playFile.getFileName()
               + ": furthest off was "
               + f(this.runWorst)
               + " blocks"
               + (this.runWorstWhere.isEmpty() ? "." : ", at " + this.runWorstWhere + ".")
         );
         this.playFile = null;
         this.idle = 0;
      }
   }

   private void endSegment() {
      if (this.segment != null) {
         double median = Double.NaN;
         if (!this.ratios.isEmpty()) {
            this.ratios.sort(Double::compare);
            median = (Double)this.ratios.get(this.ratios.size() / 2);
         }

         Logger.info(
            "legit sync: segment="
               + this.segmentNo
               + " frames="
               + this.segment.frames().size()
               + " start_drift="
               + f(this.startDrift)
               + " worst_drift="
               + f(this.worstDrift)
               + " at_frame="
               + this.worstFrame
               + " step_ratio_median="
               + f(median)
               + " samples="
               + this.ratios.size()
               + " held_ticks="
               + this.heldTicks
               + " sprint_mismatch="
               + this.sprintMismatch
               + " position_packets="
               + this.positionPackets
               + " point_at="
               + this.segment.pos().toShortString()
               + " room="
               + this.segment.room()
               + " rec_speed_stat="
               + Math.round(this.segment.speedStat())
         );
      }

      this.segment = null;
      this.worstDrift = 0.0;
      this.worstFrame = -1;
      this.startDrift = Double.NaN;
      this.playedAny = false;
      this.driftNoted = false;
      this.ratios.clear();
      this.heldTicks = 0;
      this.positionPackets = 0;
      this.sprintMismatch = 0;
      this.lastHeld = false;
   }

   private static Path open(String kind) {
      return ConfigPaths.diagnostics("legit-sync").resolve(kind + "-" + LocalDateTime.now().format(STAMP) + ".csv");
   }

   private static BufferedWriter writer(Path file, String header) {
      try {
         Files.createDirectories(file.getParent());
         BufferedWriter out = Files.newBufferedWriter(file, StandardCharsets.UTF_8);
         out.write(header);
         out.newLine();
         return out;
      } catch (IOException var3) {
         Logger.warn("legit sync: could not open file=" + file + " error=" + var3.getMessage());
         return null;
      }
   }

   private void write(BufferedWriter out, String row) {
      try {
         out.write(row);
         out.newLine();
         if (++this.unflushed >= 20) {
            this.unflushed = 0;
            out.flush();
         }
      } catch (IOException var4) {
         Logger.warn("legit sync: write failed error=" + var4.getMessage());
      }
   }

   private static void close(BufferedWriter out) {
      try {
         out.close();
      } catch (IOException var2) {
         Logger.warn("legit sync: close failed error=" + var2.getMessage());
      }
   }

   private static String attribute(LocalPlayer self) {
      AttributeInstance movement = self.getAttribute(Attributes.MOVEMENT_SPEED);
      return (movement == null ? "," : f(movement.getBaseValue()) + "," + f(movement.getValue())) + "," + f(self.getAbilities().getWalkingSpeed());
   }

   private static double attrValue(LocalPlayer self) {
      AttributeInstance movement = self.getAttribute(Attributes.MOVEMENT_SPEED);
      return movement == null ? Double.NaN : movement.getValue();
   }

   private static String keys(int keys) {
      StringBuilder out = new StringBuilder();
      if ((keys & 1) != 0) {
         out.append('W');
      }

      if ((keys & 4) != 0) {
         out.append('A');
      }

      if ((keys & 2) != 0) {
         out.append('S');
      }

      if ((keys & 8) != 0) {
         out.append('D');
      }

      if ((keys & 16) != 0) {
         out.append('J');
      }

      if ((keys & 32) != 0) {
         out.append('C');
      }

      if ((keys & 64) != 0) {
         out.append('R');
      }

      if ((keys & 128) != 0) {
         out.append('L');
      }

      if ((keys & 256) != 0) {
         out.append('U');
      }

      return out.toString();
   }

   private static String b(boolean value) {
      return value ? "1" : "0";
   }

   private static String f(double value) {
      return Double.isNaN(value) ? "" : String.format(Locale.ROOT, "%.4f", value);
   }
}
