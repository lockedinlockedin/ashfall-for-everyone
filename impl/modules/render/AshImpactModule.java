package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.HeaderSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.Render3DEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.render.threed.FrameRings;
import com.notmeower.client.render.threed.ImpactPass;
import com.notmeower.client.render.threed.RingGizmo;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.ImpactPass.Look;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class AshImpactModule extends Module {
   public static AshImpactModule I;
   private static final float RING_LIFE = 0.35F;
   private static final float RING_STROKE = 2.0F;
   private static final float RING_FILL = 0.0F;
   private static final double RING_LIFT = 0.02;
   private final HeaderSetting landingSection = this.register(new HeaderSetting("Landing"));
   private final NumberSetting minFall = this.register(
      new NumberSetting("Min Fall", 0.8, 0.1, 6.0, 0.1, "m")
         .describe("How far you have to fall before any ash comes up. A jump from flat ground is about 1.2.")
   );
   private final NumberSetting fullFall = this.register(
      new NumberSetting("Full Fall", 5.0, 1.0, 30.0, 0.5, "m")
         .describe("The drop that throws up as much ash as it ever will. Bigger falls look the same as this one.")
   );
   private final HeaderSetting hitSection = this.register(new HeaderSetting("Hits"));
   private final BooleanSetting hits = this.register(
      new BooleanSetting("Hit Sparks", true).describe("Throws burning ash out of whatever you hit, at the point you hit it.")
   );
   private final NumberSetting sparks = this.register(new NumberSetting("Sparks", 85.0, 5.0, 300.0, 1.0).describe("How many bits fly off whatever you hit."));
   private final NumberSetting sparkSize = this.register(new NumberSetting("Spark Size", 0.045, 0.01, 0.3, 0.005).describe("How big each bit is, in blocks."));
   private final NumberSetting hitSpeed = this.register(
      new NumberSetting("Hit Speed", 6.0, 1.0, 20.0, 0.5).describe("How hard the sparks are thrown off whatever you hit.")
   );
   private final NumberSetting hitLinger = this.register(
      new NumberSetting("Hit Linger", 0.8, 0.1, 3.0, 0.05, "s").describe("How long the sparks last before they are gone.")
   );
   private final NumberSetting embers = this.register(
      new NumberSetting("Embers", 35.0, 0.0, 100.0, 1.0, "%").describe("How much of the spark is burning rather than grey ash.")
   );
   private final RgbSetting emberColour = this.register(new RgbSetting("Ember Color", -30157).describe("The colour of the burning bits."));
   private final BooleanSetting playersOnly = this.register(new BooleanSetting("Players Only", false).describe("Only sparks when you hit a player, not a mob."));
   private final HeaderSetting ashSection = this.register(new HeaderSetting("Ash"));
   private final NumberSetting motes = this.register(
      new NumberSetting("Amount", 200.0, 5.0, 500.0, 1.0).describe("How many bits of ash come up out of the ground.")
   );
   private final NumberSetting size = this.register(new NumberSetting("Ash Size", 0.16, 0.02, 0.5, 0.01).describe("How big each bit of ash is, in blocks."));
   private final RgbSetting colour = this.register(new RgbSetting("Ash Color", 1317832836).describe("The colour of the ash."));
   private final NumberSetting glow = this.register(
      new NumberSetting("Glow", 0.0, 0.0, 100.0, 1.0, "%").describe("Makes the ash give off light of its own, like embers. 0 leaves it dull.")
   );
   private final NumberSetting lift = this.register(
      new NumberSetting("Lift", 3.0, 0.2, 8.0, 0.1).describe("How hard the ash is thrown upward out of the floor.")
   );
   private final NumberSetting spread = this.register(new NumberSetting("Spread", 1.5, 0.2, 8.0, 0.1).describe("How far out from your feet the ash is thrown."));
   private final NumberSetting linger = this.register(
      new NumberSetting("Linger", 2.2, 0.3, 5.0, 0.1, "s").describe("How long the ash hangs in the air before it is gone.")
   );
   private final BooleanSetting ring = this.register(
      new BooleanSetting("Floor Ring", true)
         .describe("Opens a dark ring out across the floor where you land, which is what makes the ground look like it gave way.")
   );
   private final RgbSetting ringColour = this.register(new RgbSetting("Ring Color", 1591135940).describe("The colour of the ring on the floor."));
   private final double[] bursts = new double[66];
   private int count;
   private boolean wasOnGround = true;
   private double lastFall;
   private static final double REACH_RAY = 8.0;
   private static volatile boolean drew;

   public AshImpactModule() {
      super("Ash Impact", "Land from a jump and ash comes up out of the ground", Category.RENDER, -1);
      I = this;
      this.minFall.revealedBy(this.landingSection);
      this.fullFall.revealedBy(this.landingSection);
      this.lift.revealedBy(this.landingSection);
      this.spread.revealedBy(this.landingSection);
      this.linger.revealedBy(this.landingSection);
      this.ring.revealedBy(this.landingSection);
      this.ringColour.visibleWhen(this.ring::get).revealedBy(this.landingSection);
      this.hits.revealedBy(this.hitSection);
      this.sparks.visibleWhen(this.hits::get).revealedBy(this.hitSection);
      this.sparkSize.visibleWhen(this.hits::get).revealedBy(this.hitSection);
      this.hitSpeed.visibleWhen(this.hits::get).revealedBy(this.hitSection);
      this.hitLinger.visibleWhen(this.hits::get).revealedBy(this.hitSection);
      this.embers.visibleWhen(this.hits::get).revealedBy(this.hitSection);
      this.emberColour.visibleWhen(this.hits::get).revealedBy(this.hitSection);
      this.playersOnly.visibleWhen(this.hits::get).revealedBy(this.hitSection);
      this.motes.revealedBy(this.ashSection);
      this.size.revealedBy(this.ashSection);
      this.colour.revealedBy(this.ashSection);
      this.glow.revealedBy(this.ashSection);
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self == null) {
         this.wasOnGround = true;
         this.lastFall = 0.0;
      } else {
         boolean onGround = self.onGround();
         if (onGround && !this.wasOnGround && this.lastFall >= this.minFall.get()) {
            this.land(self, this.lastFall);
         }

         this.wasOnGround = onGround;
         this.lastFall = self.fallDistance;
         this.prune();
      }
   }

   private void prune() {
      long now = System.nanoTime();

      for (int i = 0; i < this.count; i++) {
         int row = i * 11;
         double life = this.bursts[row + 6] == 0.0 ? Math.max(this.bursts[row + 10], 0.35F) : this.bursts[row + 10];
         if (now - this.bursts[row + 3] < life * 1.0E9) {
            return;
         }
      }

      this.count = 0;
   }

   private void land(LocalPlayer self, double fall) {
      double span = this.fullFall.get() - this.minFall.get();
      float strength = span <= 0.0 ? 1.0F : (float)Math.min(1.0, Math.max(0.0, (fall - this.minFall.get()) / span));
      Vec3 at = self.position();
      this.record(at, strength, 0.35 + 0.3 * strength, 0, Vec3.ZERO, this.linger.get());
   }

   public static void attacked(Player player, Entity victim) {
      AshImpactModule module = I;
      if (module != null && module.isEnabled() && module.hits.get()) {
         if (!module.playersOnly.get() || victim instanceof Player) {
            if (player instanceof LocalPlayer self && self == Minecraft.getInstance().player) {
               Vec3 eye = self.getEyePosition();
               Vec3 look = RotationUtils.dir(SilentAim.sentYaw(self), SilentAim.sentPitch(self));
               AABB box = victim.getBoundingBox();
               Vec3 at = (Vec3)box.clip(eye, eye.add(look.scale(8.0))).orElse(null);
               if (at == null) {
                  at = RotationUtils.closestPoint(box, eye);
               }

               Vec3 way = at.subtract(eye);
               double length = way.length();
               module.record(at, 1.0F, 0.06, 1, length < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : way.scale(1.0 / length), module.hitLinger.get());
            }
         }
      }
   }

   private void record(Vec3 at, float strength, double radius, int kind, Vec3 way, double lifetime) {
      int slot = this.count < 6 ? this.count++ : this.oldest();
      int row = slot * 11;
      this.bursts[row] = at.x;
      this.bursts[row + 1] = at.y;
      this.bursts[row + 2] = at.z;
      this.bursts[row + 3] = System.nanoTime();
      this.bursts[row + 4] = strength;
      this.bursts[row + 5] = radius;
      this.bursts[row + 6] = kind;
      this.bursts[row + 7] = way.x;
      this.bursts[row + 8] = way.y;
      this.bursts[row + 9] = way.z;
      this.bursts[row + 10] = lifetime;
   }

   private int oldest() {
      int worst = 0;

      for (int i = 1; i < this.count; i++) {
         if (this.bursts[i * 11 + 3] < this.bursts[worst * 11 + 3]) {
            worst = i;
         }
      }

      return worst;
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.count = 0;
      this.wasOnGround = true;
      this.lastFall = 0.0;
   }

   @Override
   protected void onDisable() {
      this.count = 0;
   }

   @EventHandler
   private void onRender(Render3DEvent event) {
      if (this.count != 0 && this.ring.get()) {
         long now = System.nanoTime();
         int argb = this.ringColour.argb();

         for (int i = 0; i < this.count; i++) {
            int row = i * 11;
            if (this.bursts[row + 6] == 0.0) {
               float age = (float)((now - (long)this.bursts[row + 3]) / 1.0E9);
               if (!(age < 0.0F) && !(age >= 0.35F)) {
                  float t = age / 0.35F;
                  double radius = this.bursts[row + 5] * (0.6 + (1.1 + 1.3 * this.bursts[row + 4]) * t);
                  float left = (1.0F - t) * (1.0F - t);
                  int faded = WorldRender.fade(argb, left);
                  Vec3 centre = new Vec3(this.bursts[row], this.bursts[row + 1] + 0.02, this.bursts[row + 2]);
                  if (!FrameRings.submit(centre, (float)radius, faded, 2.0F, 0.0F * left, false, false)) {
                     RingGizmo.drawDepthTested(centre, (float)radius, faded, 2.0F, 0.0F * left, false, 0.0F, 0.0F, RingGizmo.NO_SPARKS);
                  }
               }
            }
         }
      }
   }

   public static boolean everDrew() {
      return drew;
   }

   public static Vec3 lastBurstAt() {
      AshImpactModule module = I;
      if (module != null && module.count != 0) {
         int row = module.newestSlot() * 11;
         return new Vec3(module.bursts[row], module.bursts[row + 1], module.bursts[row + 2]);
      } else {
         return null;
      }
   }

   private int newestSlot() {
      int best = 0;

      for (int i = 1; i < this.count; i++) {
         if (this.bursts[i * 11 + 3] > this.bursts[best * 11 + 3]) {
            best = i;
         }
      }

      return best;
   }

   public static void renderImpacts(Vec3 camera) {
      AshImpactModule module = I;
      if (module != null && module.isEnabled() && module.count != 0) {
         drew = drew
            | ImpactPass.draw(
               camera,
               module.bursts,
               module.count,
               System.nanoTime(),
               new Look(
                  (int)module.motes.get(),
                  module.colour.argb(),
                  (float)module.size.get(),
                  (float)(module.glow.get() / 100.0),
                  (float)module.lift.get(),
                  (float)module.spread.get(),
                  0.9F,
                  (float)module.hitSpeed.get(),
                  module.emberColour.argb(),
                  (float)(module.embers.get() / 100.0),
                  (float)module.sparkSize.get(),
                  (int)module.sparks.get()
               )
            );
      }
   }
}
