package com.notmeower.client.autop3;

import com.notmeower.client.impl.utils.TickBlink.Move;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
public sealed interface P3Action
   permits P3Action.Walk,
   P3Action.Look,
   P3Action.Boom,
   P3Action.Block,
   P3Action.Bonzo,
   P3Action.Leap,
   P3Action.Stop,
   P3Action.Freeze,
   P3Action.Jump,
   P3Action.Edge,
   P3Action.Align,
   P3Action.Blink,
   P3Action.Say,
   P3Action.Command,
   P3Action.Timer,
   P3Action.Stopwatch,
   P3Action.Toggle,
   P3Action.Key {
   String describe();

   default boolean blocking() {
      return false;
   }

   default boolean emits() {
      return false;
   }

   private static String word(Boolean set, String on, String off) {
      return set == null ? "" : " " + (set ? on : off);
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
   public record Align(boolean instant) implements P3Action {
      public Align() {
         this(false);
      }

      @Override
      public String describe() {
         return this.instant ? "align instant" : "align";
      }

      @Override
      public boolean blocking() {
         return true;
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
   public record Blink(int ticks, List<Move> route, List<Vec3> path, P3Action.Blink.Start start) implements P3Action {
      public Blink(int ticks, List<Move> route) {
         this(ticks, route, List.of(), null);
      }

      public Blink(int ticks, List<Move> route, List<Vec3> path) {
         this(ticks, route, path, null);
      }

      public Blink(int ticks, List<Move> route, List<Vec3> path, P3Action.Blink.Start start) {
         route = List.copyOf(route);
         path = List.copyOf(path);
         this.ticks = ticks;
         this.route = route;
         this.path = path;
         this.start = start;
      }

      public P3Action.Blink.Start from() {
         return this.start != null ? this.start : P3Action.Blink.Start.STANDING;
      }

      public boolean recorded() {
         return this.route.size() >= this.ticks && this.ticks > 0;
      }

      @Override
      public String describe() {
         return "blink " + this.ticks + (this.recorded() ? "" : " (not recorded)");
      }

      @Override
      public boolean blocking() {
         return true;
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
      public record Start(Vec3 offset, Vec3 velocity, boolean onGround, boolean crouched, boolean sprinting) {
         public static final P3Action.Blink.Start STANDING = new P3Action.Blink.Start(Vec3.ZERO, new Vec3(0.0, -0.0784000015258789, 0.0), true, false, false);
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
   public record Block(BlockPos against, Direction face, String item) implements P3Action {
      public Block(BlockPos against, Direction face, String item) {
         item = item == null ? "" : item.trim();
         this.against = against;
         this.face = face;
         this.item = item;
      }

      public BlockPos target() {
         return this.against.relative(this.face);
      }

      @Override
      public String describe() {
         BlockPos target = this.target();
         return "block " + this.item + " at " + target.getX() + " " + target.getY() + " " + target.getZ();
      }

      @Override
      public boolean blocking() {
         return true;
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
   public record Bonzo(float yaw, float pitch, Boolean fix) implements P3Action {
      public Bonzo(float yaw, float pitch) {
         this(yaw, pitch, null);
      }

      @Override
      public String describe() {
         return String.format("bonzo %.1f / %.1f", this.yaw, this.pitch) + P3Action.word(this.fix, "bf", "nbf");
      }

      @Override
      public boolean blocking() {
         return true;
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
   public record Boom(float yaw, float pitch) implements P3Action {
      @Override
      public String describe() {
         return String.format("boom %.1f / %.1f", this.yaw, this.pitch);
      }

      @Override
      public boolean blocking() {
         return true;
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
   public record Command(String line) implements P3Action {
      @Override
      public String describe() {
         return "command \"" + this.line + "\"";
      }

      @Override
      public boolean emits() {
         return true;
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
   public record Edge(boolean early) implements P3Action {
      public Edge() {
         this(false);
      }

      @Override
      public String describe() {
         return this.early ? "edge early" : "edge";
      }

      @Override
      public boolean blocking() {
         return true;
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
   public record Freeze(int ticks, P3Gate until) implements P3Action {
      public static final int MAX_TICKS = 1200;

      public Freeze(int ticks, P3Gate until) {
         ticks = Math.max(0, Math.min(ticks, 1200));
         this.ticks = ticks;
         this.until = until;
      }

      public String release() {
         String count = this.ticks > 0 ? this.ticks + "t" : "";
         String condition = this.until == null ? "" : "until " + this.until.describe();
         return !count.isEmpty() && !condition.isEmpty() ? count + " " + condition : count + condition;
      }

      @Override
      public String describe() {
         String release = this.release();
         return release.isEmpty() ? "freeze" : "freeze " + release;
      }

      @Override
      public boolean blocking() {
         return true;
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
   public record Jump() implements P3Action {
      @Override
      public String describe() {
         return "jump";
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
   public record Key(String key, boolean hold) implements P3Action {
      @Override
      public String describe() {
         return "key " + this.key + (this.hold ? " (hold)" : " (tap)");
      }

      @Override
      public boolean emits() {
         return true;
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
   public record Leap(String target) implements P3Action {
      public Leap(String target) {
         target = target == null ? "" : target.trim();
         this.target = target;
      }

      @Override
      public String describe() {
         return this.target.isEmpty() ? "fast leap" : "leap " + this.target;
      }

      @Override
      public boolean blocking() {
         return true;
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
   public record Look(float yaw, float pitch, boolean server) implements P3Action {
      public Look(float yaw, float pitch) {
         this(yaw, pitch, false);
      }

      @Override
      public String describe() {
         return String.format("look %.1f / %.1f", this.yaw, this.pitch) + (this.server ? " server" : "");
      }

      @Override
      public boolean emits() {
         return true;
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
   public record Say(String text) implements P3Action {
      @Override
      public String describe() {
         return "chat \"" + this.text + "\"";
      }

      @Override
      public boolean emits() {
         return true;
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
   public record Stop(boolean release) implements P3Action {
      public Stop() {
         this(false);
      }

      @Override
      public String describe() {
         return this.release ? "stop release" : "stop";
      }

      @Override
      public boolean blocking() {
         return !this.release;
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
   public record Stopwatch(boolean start, boolean proper) implements P3Action {
      public Stopwatch(boolean start) {
         this(start, false);
      }

      @Override
      public String describe() {
         return "stopwatch " + (this.start ? "start" : (this.proper ? "stop proper" : "stop"));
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
   public record Timer(int cap) implements P3Action {
      public static final int DEFAULT_CAP = 40;

      public Timer(int cap) {
         cap = cap <= 0 ? 40 : cap;
         this.cap = cap;
      }

      @Override
      public String describe() {
         return "timer" + (this.cap == 40 ? "" : " (cap " + this.cap + "t)");
      }

      @Override
      public boolean blocking() {
         return true;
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
   public record Toggle(String module, boolean on) implements P3Action {
      public Toggle(String module) {
         this(module, true);
      }

      public Toggle(String module, boolean on) {
         module = module.trim();
         this.module = module;
         this.on = on;
      }

      @Override
      public String describe() {
         return "toggle " + this.module + (this.on ? " on" : " off");
      }

      @Override
      public boolean emits() {
         return true;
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
   public record Walk(float yaw, float pitch, Boolean rotationFix, Boolean strafe) implements P3Action {
      public Walk(float yaw, float pitch) {
         this(yaw, pitch, null, null);
      }

      @Override
      public String describe() {
         return String.format("walk %.1f / %.1f", this.yaw, this.pitch)
            + P3Action.word(this.strafe, "45s", "n45")
            + P3Action.word(this.rotationFix, "rf", "nrf");
      }
   }
}
