package com.notmeower.client.impl.modules.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.math.Axis;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.mixin.AccessorItemStackRenderState;
import com.notmeower.client.mixin.AccessorLivingEntity;
import com.notmeower.client.mixin.InvokerLayerRenderState;
import com.notmeower.client.render.hand.HandPass;
import com.notmeower.client.render.procedural.Procedural;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public class HandModule extends Module {
   public static final String DEBUG = "hand";
   public static HandModule I;
   private long started = System.currentTimeMillis();
   private float swingStart = Float.NaN;
   private int lastSwingSignal;
   private int lastSwingTime;
   private boolean wasSwinging;
   private final BooleanSetting position = this.register(
      new BooleanSetting("Position", true).describe("Turns on the position and rotation settings below. Off keeps the normal hand.")
   );
   private final NumberSetting scale = this.register(new NumberSetting("Scale", 0.95, 0.1, 4.0, 0.05, "x").describe("How large the held item is drawn."));
   private final NumberSetting posX = this.register(new NumberSetting("X", 0.02, -1.5, 1.5, 0.01).describe("Slides the hand left and right."));
   private final NumberSetting posY = this.register(new NumberSetting("Y", 0.02, -1.5, 1.5, 0.01).describe("Slides the hand up and down."));
   private final NumberSetting posZ = this.register(new NumberSetting("Z", 0.0, -1.5, 1.5, 0.01).describe("Slides the hand toward you or away from you."));
   private final NumberSetting rotX = this.register(new NumberSetting("Rotate X", 0.0, -180.0, 180.0, 1.0, "°").describe("Tilts the hand forward and back."));
   private final NumberSetting rotY = this.register(new NumberSetting("Rotate Y", 0.0, -180.0, 180.0, 1.0, "°").describe("Turns the hand left and right."));
   private final NumberSetting rotZ = this.register(new NumberSetting("Rotate Z", 0.0, -180.0, 180.0, 1.0, "°").describe("Rolls the hand over."));
   private final BooleanSetting offHandToo = this.register(
      new BooleanSetting("Off Hand Too", false).describe("Applies all of the above to the off hand as well.")
   );
   private final NumberSetting swingSpeed = this.register(
      new NumberSetting("Swing Speed", 1.0, 0.05, 2.0, 0.05, "x").describe("How fast the swing animation plays. Only visual, your hits are not affected.")
   );
   private final BooleanSetting finishSwing = this.register(
      new BooleanSetting("Finish Swing", true).describe("Lets each swing finish before the next one starts, no matter how fast you click.")
   );
   private final BooleanSetting keepSwingPosition = this.register(
      new BooleanSetting("Keep Swing Position", false).describe("Keeps the item in place during a swing and just tips it forward and back.")
   );
   private final NumberSetting rockAngle = this.register(
      new NumberSetting("Rock Angle", 30.0, 5.0, 90.0, 1.0, "°").describe("How far the tip swings at the top of the swing.")
   );
   private final BooleanSetting ignoreHand = this.register(
      new BooleanSetting("Ignore Hand", false).describe("Only applies swing speed and the shader while you're holding something.")
   );
   private final BooleanSetting visualBlock = this.register(
      new BooleanSetting("Visual Block Animation", false).describe("Shows the old sword blocking pose while you hold right click. Only visual.")
   );
   private final ModeSetting blockStyle = this.register(
      new ModeSetting("Block Style", "1.8", "1.8", "1.7").describe("1.8 holds the sword still while blocking. 1.7 keeps swinging while blocking.")
   );
   private final BooleanSetting noSwapUpdate = this.register(
      new BooleanSetting("No Swap Update", false)
         .describe("Shows the new item right away when you switch slots, with no dip animation, and hides the attack charge under your crosshair. Only visual.")
   );
   private final BooleanSetting shader = this.register(new BooleanSetting("Shader", true).describe("Repaints the held item with the effect chosen below."));
   private final ModeSetting mode = this.register(
      new ModeSetting("Mode", "Procedural", "Procedural", "Gradient", "Glow")
         .describe("Procedural is a moving pattern, Gradient is a colour fade, Glow is a lit outline.")
   );
   private final ModeSetting preset = this.register(new ModeSetting("Preset", "Plasma", Procedural.PRESETS).describe("Which moving pattern is used."));
   private final NumberSetting fieldScale = this.register(
      new NumberSetting("Field Scale", 1.85, 0.2, 6.0, 0.05, "x").describe("How large that pattern is on the item.")
   );
   private final NumberSetting intensity = this.register(new NumberSetting("Intensity", 1.2, 0.2, 3.0, 0.05, "x").describe("How strong it is."));
   private final NumberSetting speed = this.register(new NumberSetting("Speed", 1.0, 0.0, 3.0, 0.05, "x").describe("How fast it moves."));
   private final NumberSetting shade = this.register(
      new NumberSetting("Keep Shading", 0.35, 0.0, 1.0, 0.05).describe("How much of the item's own light and shade is kept under the effect.")
   );
   private final BooleanSetting keepItem = this.register(new BooleanSetting("Keep Item", true).describe("Draws the real item under the effect."));
   private final RgbSetting glowColour = this.register(new RgbSetting("Glow Colour", -8758017).describe("The colour of the glow."));
   private final BooleanSetting blur = this.register(new BooleanSetting("Blur", true).describe("Softens the edge of the glow."));
   private final NumberSetting radius = this.register(new NumberSetting("Radius", 4.0, 0.1, 10.0, 0.1, "px").describe("How far the glow spreads."));
   private final NumberSetting glowMix = this.register(
      new NumberSetting("Glow Mix", 0.6, 0.0, 1.0, 0.05).describe("How much of the glow is blended into the item itself.")
   );
   private final NumberSetting glowAlpha = this.register(new NumberSetting("Glow Alpha", 1.0, 0.0, 1.0, 0.05).describe("How solid the glow is."));
   private final RgbSetting first = this.register(new RgbSetting("Colour 1", -5219073).describe("The first colour of the gradient."));
   private final RgbSetting second = this.register(new RgbSetting("Colour 2", -11219457).describe("The second colour of the gradient."));
   private final RgbSetting third = this.register(new RgbSetting("Colour 3", -42451).describe("The third colour, used only when Colour Count is Three."));
   private final ModeSetting colours = this.register(
      new ModeSetting("Colour Count", "Two", "Two", "Three").describe("Whether the gradient runs between two colours or three.")
   );
   private final ModeSetting direction = this.register(
      new ModeSetting("Direction", "Horizontal", "Horizontal", "Vertical", "Radial", "Diagonal").describe("Which way the gradient runs across the item.")
   );
   private final NumberSetting spread = this.register(new NumberSetting("Spread", 1.0, 0.2, 4.0, 0.05, "x").describe("How far the gradient is stretched."));
   private final NumberSetting fillAlpha = this.register(
      new NumberSetting("Fill Alpha", 0.65, 0.0, 1.0, 0.05).describe("How solid the gradient is over the item.")
   );
   private final RgbSetting outlineColour = this.register(new RgbSetting("Outline", -6029057).describe("The colour of the outline drawn round the item."));
   private final NumberSetting outlineAlpha = this.register(new NumberSetting("Outline Alpha", 1.0, 0.0, 1.0, 0.05).describe("How solid that outline is."));
   private final NumberSetting outlineWidth = this.register(
      new NumberSetting("Outline Width", 2.0, 0.0, 10.0, 0.5, "px").describe("How thick it is. Zero draws none.")
   );
   private static boolean offsetApplied;
   private static float rockProgress;
   private static boolean rockPending;
   private static final Pose BASE_POSE = new Pose();
   private static final Vector3f BASE_POINT = new Vector3f();
   private static final Vector3f SCRATCH = new Vector3f();
   private static final Map<BakedQuad, Vector3f> BASES = new IdentityHashMap();
   private static final int BASES_KEPT = 64;

   public HandModule() {
      super("Hand", "Customize your held item with custom shaders and different swing/block animations", Category.RENDER, -1, false, true);
      I = this;
      this.scale.visibleWhen(this.position::get);
      this.posX.visibleWhen(this.position::get);
      this.posY.visibleWhen(this.position::get);
      this.posZ.visibleWhen(this.position::get);
      this.rotX.visibleWhen(this.position::get);
      this.rotY.visibleWhen(this.position::get);
      this.rotZ.visibleWhen(this.position::get);
      this.offHandToo.visibleWhen(this.position::get);
      this.rockAngle.visibleWhen(this.keepSwingPosition::get);
      this.blockStyle.visibleWhen(this.visualBlock::get);
      this.mode.visibleWhen(this.shader::get);
      this.preset.visibleWhen(this::procedural);
      this.fieldScale.visibleWhen(this::procedural);
      this.intensity.visibleWhen(this::procedural);
      this.speed.visibleWhen(this::procedural);
      this.shade.visibleWhen(this::procedural);
      this.keepItem.visibleWhen(this.shader::get);
      this.glowColour.visibleWhen(this::glow);
      this.blur.visibleWhen(this::glow);
      this.radius.visibleWhen(() -> this.glow() && this.blur.get());
      this.glowMix.visibleWhen(this::glow);
      this.glowAlpha.visibleWhen(this::glow);
      this.first.visibleWhen(this::gradient);
      this.second.visibleWhen(this::gradient);
      this.third.visibleWhen(() -> this.gradient() && this.colours.is("Three"));
      this.colours.visibleWhen(this::gradient);
      this.direction.visibleWhen(this::gradient);
      this.spread.visibleWhen(this::gradient);
      this.fillAlpha.visibleWhen(() -> this.gradient() || this.procedural());
      this.outlineColour.visibleWhen(() -> this.gradient() || this.procedural());
      this.outlineAlpha.visibleWhen(() -> this.gradient() || this.procedural());
      this.outlineWidth.visibleWhen(() -> this.gradient() || this.procedural());
   }

   @EventHandler
   private void onWorldLoad(WorldEvent$Load event) {
      this.started = System.currentTimeMillis();
      this.swingStart = Float.NaN;
      this.wasSwinging = false;
   }

   private boolean procedural() {
      return this.shader.get() && this.mode.is("Procedural");
   }

   private boolean glow() {
      return this.shader.get() && this.mode.is("Glow");
   }

   private boolean gradient() {
      return this.shader.get() && this.mode.is("Gradient");
   }

   public static int handles(ItemDisplayContext context) {
      HandModule self = I;
      if (self != null && self.isEnabled() && self.position.get()) {
         boolean right = context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
         boolean left = context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
         if (!right && !left) {
            return 0;
         } else {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player == null) {
               return 0;
            } else {
               boolean mainSide = right == (minecraft.player.getMainArm() == HumanoidArm.RIGHT);
               if (!mainSide && !self.offHandToo.get()) {
                  return 0;
               } else {
                  return right ? 1 : -1;
               }
            }
         }
      } else {
         return 0;
      }
   }

   public static void apply(PoseStack poseStack, int side) {
      HandModule self = I;
      if (self != null) {
         if (offsetApplied) {
            offsetApplied = false;
         } else {
            poseStack.translate(self.posX.get() * side, self.posY.get(), self.posZ.get());
         }

         poseStack.mulPose(Axis.XP.rotationDegrees((float)self.rotX.get()));
         poseStack.mulPose(Axis.YP.rotationDegrees((float)self.rotY.get()));
         poseStack.mulPose(Axis.ZP.rotationDegrees((float)self.rotZ.get()));
         float size = (float)self.scale.get();
         poseStack.scale(size, size, size);
         if (Debug.on("hand")) {
            Debug.state("hand", "transform", "side=" + side + " scale=" + size + " xyz=" + self.posX.get() + "," + self.posY.get() + "," + self.posZ.get());
         }
      }
   }

   public static boolean shading() {
      HandModule self = I;
      Minecraft minecraft = Minecraft.getInstance();
      return self != null
         && self.isEnabled()
         && self.shader.get()
         && minecraft.level != null
         && minecraft.player != null
         && !self.leavesAlone(minecraft.player);
   }

   private boolean leavesAlone(LocalPlayer player) {
      return this.ignoreHand.get() && player.getMainHandItem().isEmpty();
   }

   public static boolean replacesInstantly(ItemStack shown, ItemStack now, boolean slotChanged) {
      HandModule self = I;
      return self != null && self.isEnabled() && self.noSwapUpdate.get() ? true : !slotChanged && ItemStack.isSameItem(shown, now);
   }

   public static boolean hidesCharge() {
      HandModule self = I;
      return self != null && self.isEnabled() && self.noSwapUpdate.get();
   }

   public static boolean blocking(HumanoidArm arm) {
      HandModule self = I;
      if (self != null && self.isEnabled() && self.visualBlock.get()) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer player = minecraft.player;
         return player != null
            && minecraft.screen == null
            && minecraft.options.keyUse.isDown()
            && arm == player.getMainArm()
            && player.getMainHandItem().is(ItemTags.SWORDS);
      } else {
         return false;
      }
   }

   public static void block(PoseStack poses, float progress, int side) {
      HandModule self = I;
      if (self != null) {
         block(poses, progress, side, self.blockStyle.is("1.7"), 1.0F);
      }
   }

   public static void block(PoseStack poses, float progress, int side, boolean oldStyle, float amount) {
      HandModule self = I;
      if (self != null) {
         if (self.isEnabled() && self.position.get()) {
            poses.translate(self.posX.get() * side, self.posY.get(), self.posZ.get());
            offsetApplied = true;
         }

         poses.mulPose(Axis.YP.rotationDegrees(side * 45.0F));
         if (oldStyle) {
            float chop = Mth.sin(progress * progress * (float) Math.PI);
            float sway = Mth.sin(Mth.sqrt(progress) * (float) Math.PI);
            poses.mulPose(Axis.YP.rotationDegrees(side * chop * -20.0F));
            poses.mulPose(Axis.ZP.rotationDegrees(side * sway * -20.0F));
            poses.mulPose(Axis.XP.rotationDegrees(sway * -80.0F));
         }

         poses.translate(side * -0.2F * amount, 0.08F * amount, 0.0F);
         poses.mulPose(Axis.YP.rotationDegrees(side * 30.0F * amount));
         poses.mulPose(Axis.XP.rotationDegrees(-80.0F * amount));
         poses.mulPose(Axis.YP.rotationDegrees(side * 60.0F * amount));
         poses.mulPose(Axis.YP.rotationDegrees(side * -45.0F));
      }
   }

   public static boolean keepsSwingPosition() {
      HandModule self = I;
      return self != null && self.isEnabled() && self.keepSwingPosition.get();
   }

   private static Vector3f baseOf(InvokerLayerRenderState layer, Matrix4f toHand) {
      List<BakedQuad> quads = layer.ashfall$quads();
      if (quads.isEmpty()) {
         return extentBase(layer, toHand);
      } else {
         BakedQuad key = (BakedQuad)quads.getFirst();
         Vector3f base = (Vector3f)BASES.get(key);
         if (base == null) {
            base = lowestVertex(quads, toHand, true);
            if (base == null) {
               base = lowestVertex(quads, toHand, false);
            }

            if (BASES.size() >= 64) {
               BASES.clear();
            }

            BASES.put(key, base);
         }

         return BASE_POINT.set(base).mulPosition(toHand);
      }
   }

   private static Vector3f extentBase(InvokerLayerRenderState layer, Matrix4f toHand) {
      Supplier<Vector3fc[]> extents = layer.ashfall$extents();
      Vector3fc[] points = extents == null ? null : (Vector3fc[])extents.get();
      if (points != null && points.length != 0) {
         float minX = Float.MAX_VALUE;
         float minY = Float.MAX_VALUE;
         float minZ = Float.MAX_VALUE;
         float maxX = -Float.MAX_VALUE;
         float maxY = -Float.MAX_VALUE;
         float maxZ = -Float.MAX_VALUE;

         for (Vector3fc point : points) {
            minX = Math.min(minX, point.x());
            minY = Math.min(minY, point.y());
            minZ = Math.min(minZ, point.z());
            maxX = Math.max(maxX, point.x());
            maxY = Math.max(maxY, point.y());
            maxZ = Math.max(maxZ, point.z());
         }

         return BASE_POINT.set((minX + maxX) * 0.5F, (minY + maxY) * 0.5F, (minZ + maxZ) * 0.5F).mulPosition(toHand);
      } else {
         return null;
      }
   }

   private static Vector3f lowestVertex(List<BakedQuad> quads, Matrix4f toHand, boolean edgesOnly) {
      Vector3f lowest = null;
      float lowestY = Float.MAX_VALUE;

      for (BakedQuad quad : quads) {
         if (!edgesOnly || quad.direction().getAxis() != net.minecraft.core.Direction.Axis.Z) {
            for (int i = 0; i < 4; i++) {
               Vector3fc vertex = quad.position(i);
               float y = SCRATCH.set(vertex).mulPosition(toHand).y;
               if (y < lowestY) {
                  lowestY = y;
                  lowest = new Vector3f(vertex);
               }
            }
         }
      }

      return lowest;
   }

   public static void holdSwing(float progress) {
      rockProgress = progress;
      rockPending = true;
   }

   public static void rockAt(PoseStack poses, ItemStackRenderState state) {
      if (rockPending) {
         rockPending = false;
         HandModule self = I;
         if (self != null && !(rockProgress <= 0.0F)) {
            AccessorItemStackRenderState layers = (AccessorItemStackRenderState)state;
            if (layers.ashfall$activeLayerCount() != 0) {
               InvokerLayerRenderState layer = (InvokerLayerRenderState)layers.ashfall$layers()[0];
               BASE_POSE.setIdentity();
               layer.ashfall$applyTransform(BASE_POSE);
               Vector3f base = baseOf(layer, BASE_POSE.pose());
               if (base != null) {
                  float sway = Mth.sin(Mth.sqrt(rockProgress) * (float) Math.PI);
                  poses.translate(base.x, base.y, base.z);
                  poses.mulPose(Axis.XP.rotationDegrees(-sway * (float)self.rockAngle.get()));
                  poses.translate(-base.x, -base.y, -base.z);
               }
            }
         }
      }
   }

   public static float swingProgress(LocalPlayer player, float partialTick, float vanilla) {
      HandModule self = I;
      if (self != null && self.isEnabled() && !self.leavesAlone(player)) {
         float speed = (float)self.swingSpeed.get();
         boolean finish = self.finishSwing.get();
         if (speed == 1.0F && !finish) {
            return vanilla;
         } else {
            boolean began = player.swinging && (!self.wasSwinging || player.swingTime < self.lastSwingTime);
            self.wasSwinging = player.swinging;
            self.lastSwingTime = player.swingTime;
            if (began) {
               self.lastSwingSignal = player.tickCount;
            }

            int duration = Math.max(1, ((AccessorLivingEntity)player).ashfall$currentSwingDuration());
            float length = duration / speed;
            float now = player.tickCount + partialTick;
            float progress = self.progressAt(now, length);
            if (!began || finish && progress < 1.0F) {
               if (finish
                  && progress >= 1.0F
                  && !Float.isNaN(self.swingStart)
                  && player.swinging
                  && player.tickCount - self.lastSwingSignal <= duration / 2 + 1) {
                  self.swingStart = self.swingStart + length * (float)Math.floor(progress);
                  progress = self.progressAt(now, length);
               }
            } else {
               self.swingStart = player.tickCount - player.swingTime + 1;
               progress = self.progressAt(now, length);
            }

            return progress >= 1.0F ? 0.0F : progress;
         }
      } else {
         return vanilla;
      }
   }

   private float progressAt(float now, float length) {
      return Float.isNaN(this.swingStart) ? 1.0F : Math.max(0.0F, now - this.swingStart) / length;
   }

   public static boolean keepsItem() {
      HandModule self = I;
      return self == null || self.keepItem.get();
   }

   public static void draw() {
      HandModule self = I;
      if (self != null) {
         if (self.procedural()) {
            HandPass.drawProcedural(
               self.preset.index(),
               (float)self.age(),
               (float)self.fieldScale.get(),
               (float)self.intensity.get(),
               (float)self.fillAlpha.get(),
               (float)self.shade.get(),
               rgb(self.outlineColour.argb()),
               (float)self.outlineAlpha.get(),
               (float)self.outlineWidth.get()
            );
         } else {
            self.drawCustom();
         }
      }
   }

   private double age() {
      return (System.currentTimeMillis() - this.started) / 1000.0 * this.speed.get();
   }

   private void drawCustom() {
      if (this.mode.is("Glow")) {
         float[] colour = rgb(this.glowColour.argb());
         HandPass.drawGlow(colour[0], colour[1], colour[2], (float)this.radius.get(), (float)this.glowMix.get(), (float)this.glowAlpha.get(), this.blur.get());
      } else {
         HandPass.drawGradient(
            rgb(this.first.argb()),
            rgb(this.second.argb()),
            rgb(this.third.argb()),
            this.colours.is("Three"),
            this.direction.index(),
            (float)this.spread.get(),
            (float)this.fillAlpha.get(),
            rgb(this.outlineColour.argb()),
            (float)this.outlineAlpha.get(),
            (float)this.outlineWidth.get()
         );
      }
   }

   private static float[] rgb(int argb) {
      return new float[]{(argb >> 16 & 0xFF) / 255.0F, (argb >> 8 & 0xFF) / 255.0F, (argb & 0xFF) / 255.0F};
   }
}
