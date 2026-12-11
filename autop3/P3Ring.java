package com.notmeower.client.autop3;

import com.notmeower.client.impl.utils.ServerClock;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
public final class P3Ring {
   public static final double DEFAULT_RADIUS = 0.5;
   public static final double DEFAULT_HEIGHT = 1.0;
   private static P3Ring.Shape shape = P3Ring.Shape.CIRCLE;
   private Vec3 centre;
   private double radius;
   private double height;
   private P3Action action;
   private final List<P3Gate> gates = new ArrayList();
   public static final int MAX_DELAY = 200;
   private int delay;
   private boolean activated;
   private boolean pending;
   private long pendingSinceServerTick;
   private boolean inside;
   private boolean firesOnce;
   private boolean shownInOverlay;
   private static final int LABEL_LINE = 28;

   public P3Ring(Vec3 centre, P3Action action) {
      this(centre, 0.5, 1.0, action);
   }

   public P3Ring(Vec3 centre, double radius, double height, P3Action action) {
      this.centre = centre;
      this.radius = radius;
      this.height = height;
      this.action = action;
   }

   public static P3Ring.Shape shape() {
      return shape;
   }

   public static void shape(P3Ring.Shape value) {
      shape = value == null ? P3Ring.Shape.CIRCLE : value;
   }

   public Vec3 centre() {
      return this.centre;
   }

   public void centre(Vec3 where) {
      this.centre = where;
   }

   public double radius() {
      return this.radius;
   }

   public void radius(double radius) {
      this.radius = Math.max(0.05, radius);
   }

   public double height() {
      return this.height;
   }

   public void height(double height) {
      this.height = Math.max(0.05, height);
   }

   public P3Action action() {
      return this.action;
   }

   public void action(P3Action replacement) {
      this.action = replacement;
   }

   public List<P3Gate> gates() {
      return this.gates;
   }

   public void gate(P3Gate gate) {
      this.gates.removeIf(existing -> existing.kind() == gate.kind() || existing.kind().terminal() && gate.kind().terminal());
      this.gates.add(gate);
   }

   public boolean ungate(P3Gate$Kind kind) {
      return this.gates.removeIf(existing -> existing.kind() == kind);
   }

   public P3Gate gate(P3Gate$Kind kind) {
      for (P3Gate gate : this.gates) {
         if (gate.kind() == kind) {
            return gate;
         }
      }

      return null;
   }

   public int delay() {
      return this.delay;
   }

   public void delay(int ticks) {
      this.delay = Math.clamp(ticks, 0, 200);
   }

   public boolean activated() {
      return this.activated;
   }

   public void activate() {
      this.activated = true;
   }

   public boolean pending() {
      return this.pending;
   }

   public void pending(boolean waiting) {
      if (waiting && !this.pending) {
         this.pendingSinceServerTick = ServerClock.ticks();
      }

      this.pending = waiting;
   }

   public long pendingSinceServerTick() {
      return this.pendingSinceServerTick;
   }

   public void rearm() {
      this.activated = false;
      this.pending = false;
      this.pendingSinceServerTick = 0L;
      this.inside = false;
   }

   public boolean inside() {
      return this.inside;
   }

   public boolean firesOnce() {
      return this.firesOnce;
   }

   public void firesOnce(boolean once) {
      this.firesOnce = once;
   }

   public boolean shownInOverlay() {
      return this.shownInOverlay;
   }

   public void shownInOverlay(boolean shown) {
      this.shownInOverlay = shown;
   }

   public void inside(boolean now) {
      this.inside = now;
   }

   public boolean predictive() {
      return this.action instanceof P3Action$Walk;
   }

   public boolean aligns() {
      return this.action instanceof P3Action$Align;
   }

   public boolean holds() {
      return this.action instanceof P3Action$Stop stop && !stop.release();
   }

   public boolean crossed(Vec3 last, Vec3 now) {
      return shape != P3Ring.Shape.HITBOX
         ? P3Geometry.crossed(last.x, last.y, last.z, now.x, now.y, now.z, this.centre.x, this.centre.y, this.centre.z, this.radius, this.height)
         : P3Geometry.segmentIntersectsBox(last.x, last.y, last.z, now.x, now.y, now.z, this.centre.x, this.centre.y, this.centre.z, this.radius, this.height)
            || this.contains(now);
   }

   public boolean contains(Vec3 point) {
      return shape == P3Ring.Shape.HITBOX
         ? P3Geometry.pointInBox(point.x, point.y, point.z, this.centre.x, this.centre.y, this.centre.z, this.radius, this.height)
         : P3Geometry.pointInCylinder(point.x, point.y, point.z, this.centre.x, this.centre.y, this.centre.z, this.radius, this.height);
   }

   public String describe() {
      return this.action.describe() + this.waiting();
   }

   public String label() {
      return kind(this.action) + this.waiting();
   }

   public static String kindWord(P3Action action) {
      return switch (action) {
         case P3Action$Walk ignored -> "walk";
         case P3Action$Stop ignoredx -> "stop";
         case P3Action$Freeze ignoredxx -> "freeze";
         case P3Action$Jump ignoredxxx -> "jump";
         case P3Action$Edge ignoredxxxx -> "edge";
         case P3Action$Align ignoredxxxxx -> "align";
         case P3Action$Blink ignoredxxxxxx -> "blink";
         case P3Action$Look ignoredxxxxxxx -> "look";
         case P3Action$Boom ignoredxxxxxxxx -> "boom";
         case P3Action$Bonzo ignoredxxxxxxxxx -> "bonzo";
         case P3Action$Block ignoredxxxxxxxxxx -> "block";
         case P3Action$Say ignoredxxxxxxxxxxx -> "chat";
         case P3Action$Command ignoredxxxxxxxxxxxx -> "command";
         case P3Action$Key ignoredxxxxxxxxxxxxx -> "keybind";
         case P3Action$Timer ignoredxxxxxxxxxxxxxx -> "timer";
         case P3Action$Stopwatch ignoredxxxxxxxxxxxxxxx -> "stopwatch";
         case P3Action$Toggle ignoredxxxxxxxxxxxxxxxx -> "toggle";
         case P3Action$Leap ignoredxxxxxxxxxxxxxxxxx -> "leap";
         default -> throw new MatchException(null, null);
      };
   }

   private static String kind(P3Action action) {
      String word = kindWord(action);
      String capitalised = Character.toUpperCase(word.charAt(0)) + word.substring(1);

      return switch (action) {
         case P3Action$Blink blink -> blink.recorded() ? capitalised : capitalised + " (not recorded)";
         case P3Action$Leap leap -> leap.target().isEmpty() ? "Fast leap" : capitalised + " " + leap.target();
         case P3Action$Key key -> capitalised + " " + key.key().toLowerCase(Locale.ROOT);
         case P3Action$Freeze freeze -> freeze.release().isEmpty() ? capitalised : capitalised + " " + freeze.release();
         case P3Action$Command command -> capitalised + " " + shortened(command.line());
         case P3Action$Stopwatch stopwatch -> capitalised + (stopwatch.start() ? " start" : " stop");
         case P3Action$Stop stop -> stop.release() ? capitalised + " release" : capitalised;
         case P3Action$Toggle toggle -> capitalised + " " + toggle.module() + (toggle.on() ? " on" : " off");
         default -> capitalised;
      };
   }

   private static String shortened(String line) {
      return line.length() <= 28 ? line : line.substring(0, 27) + "…";
   }

   private String waiting() {
      StringBuilder text = new StringBuilder();

      for (int i = 0; i < this.gates.size(); i++) {
         text.append(i == 0 ? " when " : ", ").append(((P3Gate)this.gates.get(i)).describe());
      }

      if (this.delay > 0) {
         text.append(" delay ").append(this.delay).append('t');
      }

      return text.toString();
   }

   public String where() {
      return String.format("%.2f, %.2f, %.2f", this.centre.x, this.centre.y, this.centre.z);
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
   public static enum Shape {
      CIRCLE,
      SQUARE,
      HITBOX;
   }
}
