package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PostProcessingEvent;
import com.notmeower.client.impl.events.PostProcessingEvent$Type;
import com.notmeower.client.impl.events.Render2DEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.render.TargetHudModule.Reading;
import com.notmeower.client.impl.utils.Auras;
import com.notmeower.client.impl.utils.ScoreboardUtils;
import com.notmeower.client.impl.utils.TargetVisualizer;
import com.notmeower.client.impl.utils.TextHider;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.post.PostProcessing;
import com.notmeower.client.render.threed.OverlayPass;
import com.notmeower.client.render.threed.Render3D;
import com.notmeower.client.render.threed.Render3D.View;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class TargetHudModule extends Module {
   private static final float PAD = 4.0F;
   private static final float FONT = 8.0F;
   private static final float HEAD = 20.0F;
   private static final float GAP = 4.0F;
   private static final float LINE_GAP = 2.0F;
   private static final int HEALTH_GREEN = -11742095;
   private static final int HEALTH_RED = -50373;
   private static final int NAME_COLOUR = -1;
   private static final int DAMAGE_COLOUR = -50373;
   private static final int BAR_TRACK = 1711276032;
   private static final float BAR_HEIGHT = 4.0F;
   private static final float BAR_MIN_WIDTH = 46.0F;
   private static final float BAR_FAST_RATE = 9.0F;
   private static final float BAR_TRAIL_RATE = 2.2F;
   private static final int BAR_TRAIL = -1593885893;
   private static final float FLASH_SECONDS = 0.55F;
   private static final long DAMAGE_HOLD_MS = 1400L;
   private static final float DAMAGE_FADE_SECONDS = 0.35F;
   private static final long TARGET_HOLD_MS = 6000L;
   private static final float POP_IN_SECONDS = 0.17F;
   private static final float POP_OUT_SECONDS = 0.16F;
   private static final float POP_OVERSHOOT = 1.7F;
   private static final float POP_FLOOR = 0.82F;
   private static final float WORLD_GAP = 10.0F;
   private static final double UNPLACED = -1.0;
   private static final float GRAB_SLACK = 2.0F;
   private static final float DEFAULT_CENTRE_X = 0.5F;
   private static final float DEFAULT_CENTRE_Y = 0.6F;
   private static final Pattern HEALTH = Pattern.compile("([\\d.,]+)([kKmMbB]?)\\s*/\\s*([\\d.,]+)([kKmMbB]?)\\s*❤|([\\d.,]+)([kKmMbB]?)\\s*❤");
   private static final Pattern LEVEL = Pattern.compile("^\\s*\\[[^\\]]*\\]\\s*");
   private static final Pattern AMOUNT = Pattern.compile("^\\s*([\\d.,]+)\\s*([kKmMbB]?)\\s*$");
   private static final double UNKNOWN = -1.0;
   private final NumberSetting size = this.register(
      new NumberSetting("Size", 1.4, 0.5, 3.0, 0.05).movedFrom("SkyBlock Target", "Size").describe("How large the card is drawn.")
   );
   private final NumberSetting radius = this.register(
      new NumberSetting("Radius", 4.0, 0.0, 16.0, 0.5).movedFrom("SkyBlock Target", "Radius").describe("How rounded its corners are.")
   );
   private final StringSetting minimumHealth = this.register(
      new StringSetting("Minimum Health", "0").movedFrom("SkyBlock Target", "Minimum Health").describe("Ignores anything with less health than this.")
   );
   private final RgbSetting background = this.register(
      new RgbSetting("Background", -1728053248).movedFrom("SkyBlock Target", "Background").describe("The card's colour.")
   );
   private final BooleanSetting blur = this.register(
      new BooleanSetting("Blur", true).movedFrom("SkyBlock Target", "Blur").describe("Blurs the game behind the card.")
   );
   private final NumberSetting centreX = this.register(
      new NumberSetting("Centre X", -1.0, -1.0, 1.0, 1.0E-4)
         .movedFrom("SkyBlock Target", "Centre X")
         .describe("Where the card sits left to right. You can also drag it with chat open.")
   );
   private final NumberSetting centreY = this.register(
      new NumberSetting("Centre Y", -1.0, -1.0, 1.0, 1.0E-4)
         .movedFrom("SkyBlock Target", "Centre Y")
         .describe("Where the card sits top to bottom. You can also drag it with chat open.")
   );
   private final ModeSetting healthDisplay = this.register(
      new ModeSetting("HP Display", "Number", "Number", "HP Bar")
         .movedFrom("SkyBlock Target", "HP Display")
         .describe("Whether health is shown as a number or as a bar.")
   );
   private final ModeSetting anchor = this.register(
      new ModeSetting("Anchor", "World", "World", "Screen")
         .movedFrom("SkyBlock Target", "Anchor")
         .describe("World keeps the card on the target as it moves. Screen keeps it in one place.")
   );
   private final BooleanSetting auraOnly = this.register(
      new BooleanSetting("Aura Only", true).movedFrom("SkyBlock Target", "Aura Only").describe("Only shows the card for whatever an aura is fighting.")
   );
   private final BooleanSetting rivals = this.register(
      new BooleanSetting("Players you hit", true)
         .alias("Rival players")
         .movedFrom("Target HUD", "enabled")
         .describe("Also shows a card for whoever you are hitting.")
   );
   private int hitId = -1;
   private long hitAt;
   private final Map<UUID, Integer> maxSeen = new HashMap();
   private boolean dragging;
   private boolean wasHeld;
   private float grabX;
   private float grabY;
   private boolean plateDrawn;
   private float plateX;
   private float plateY;
   private float plateW;
   private float plateH;
   private Entity target;
   private String targetName;
   private double health;
   private double maxHealth;
   private long targetSeenAt;
   private double lastDamage;
   private long damageAt;
   private float flash;
   private long lastFrameNanos;
   private float barShown;
   private float barTrail;
   private boolean dying;
   private float presence;
   private boolean leaving;

   public TargetHudModule() {
      super("Target HUD", "Target HUD for the entity you are currently targeting", Category.RENDER, -1, "SkyBlock Target");
      this.centreX.visibleWhen(() -> false);
      this.centreY.visibleWhen(() -> false);
      this.targetName = "";
      this.barShown = -1.0F;
      this.barTrail = -1.0F;
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.maxSeen.clear();
      this.hitId = -1;
   }

   @EventHandler
   public void onPacketSend(PacketSendEvent event) {
      if (event.getPacket() instanceof ServerboundAttackPacket attack) {
         this.hitId = attack.entityId();
         this.hitAt = System.currentTimeMillis();
      }
   }

   @EventHandler
   public void onPostProcessing(PostProcessingEvent event) {
      if (this.plateDrawn) {
         float corner = (float)this.radius.get() * (float)this.size.get();
         if (event.type == PostProcessingEvent$Type.BLUR && this.blur.get() && !backdropAlreadyBlurred()) {
            PostProcessing.maskRect(this.plateX, this.plateY, this.plateW, this.plateH, corner, this.presence);
         }
      }
   }

   private static boolean backdropAlreadyBlurred() {
      Screen screen = Minecraft.getInstance().screen;
      return screen != null && !(screen instanceof ChatScreen);
   }

   @EventHandler
   public void onTick(ClientTickEvent event) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && mc.level != null) {
         this.track(mc);
      }
   }

   @EventHandler
   public void onWorldOverlay(WorldOverlayEvent event) {
      this.drawBesideTarget(event);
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
   private void drawBesideTarget(WorldOverlayEvent event) {
      if (this.anchor.is("World")) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && mc.level != null && !mc.options.hideGui) {
            this.advance();
            if (Screens.worldOverlaysVisible()) {
               if (this.target != null && !(this.presence <= 0.0F)) {
                  float s = (float)this.size.get();
                  float font = 8.0F * s;
                  float pad = 4.0F * s;
                  float head = 20.0F * s;
                  float gap = 4.0F * s;
                  float corner = (float)this.radius.get() * s;
                  boolean bar = this.healthDisplay.is("HP Bar") && this.health != -1.0;
                  String healthText = this.health == -1.0 ? (int)mc.player.distanceTo(this.target) + "m" : format(this.health);
                  float damageAlpha = this.damageAlpha();
                  String damageText = damageAlpha > 0.0F ? "-" + format(this.lastDamage) : "";
                  int healthColour = Theme.blend(-11742095, -50373, this.flash);
                  float nameWidth = SkijaRenderer.textWidthBold(this.targetName, font);
                  float statsWidth = SkijaRenderer.textWidth(healthText, font)
                     + (damageText.isEmpty() ? 0.0F : gap * 2.0F + SkijaRenderer.textWidth(damageText, font));
                  if (bar) {
                     statsWidth = Math.max(statsWidth + 46.0F * s + gap, nameWidth);
                  }

                  float textWidth = Math.max(nameWidth, statsWidth);
                  float boxW = pad * 2.0F + head + gap + textWidth;
                  float boxH = pad * 2.0F + Math.max(head, font * 2.0F + 2.0F * s);
                  float screenW = mc.getWindow().getGuiScaledWidth();
                  float screenH = mc.getWindow().getGuiScaledHeight();
                  float[] beside = this.besideTarget(mc, event.getTickDelta(), boxW, boxH, screenW, screenH);
                  if (beside != null) {
                     float x = beside[0];
                     float y = beside[1];
                     if (this.blur.get() && !backdropAlreadyBlurred()) {
                        PostProcessing.maskRectLive(x, y, boxW, boxH, corner, this.presence);
                     }

                     SkijaRenderer.globalAlpha(this.popAlpha());

                     try {
                        SkijaRenderer.rect(x, y, boxW, boxH, this.background.argb(), corner);
                        float headX = x + pad;
                        float headY = y + (boxH - head) * 0.5F;
                        MobHead.draw(this.target, headX, headY, head);
                        float textX = headX + head + gap;
                        float textY = y + (boxH - (font * 2.0F + 2.0F * s)) * 0.5F;
                        SkijaRenderer.textBold(this.targetName, textX, textY, font, -1);
                        float statsY = textY + font + 2.0F * s;
                        float statsX = textX;
                        if (bar) {
                           float numberWidth = SkijaRenderer.textWidth(healthText, font);
                           float damageWidth = damageText.isEmpty() ? 0.0F : gap * 2.0F + SkijaRenderer.textWidth(damageText, font);
                           float barWidth = Math.max(46.0F * s, textWidth - numberWidth - damageWidth - gap);
                           float barHeight = 4.0F * s;
                           float barY = statsY + (font - barHeight) * 0.5F;
                           this.drawBar(textX, barY, barWidth, barHeight, false, healthColour);
                           statsX = textX + barWidth + gap;
                        }

                        SkijaRenderer.text(healthText, statsX, statsY, font, healthColour);
                        if (!damageText.isEmpty()) {
                           SkijaRenderer.text(
                              damageText, statsX + SkijaRenderer.textWidth(healthText, font) + gap * 2.0F, statsY, font, Theme.alpha(-50373, damageAlpha)
                           );
                        }
                     } finally {
                        SkijaRenderer.globalAlpha(1.0F);
                     }
                  }
               }
            }
         }
      }
   }

   @EventHandler
   public void onRender2D(Render2DEvent event) {
      this.drawHud(event);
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
   private void drawHud(Render2DEvent event) {
      this.plateDrawn = false;
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && mc.level != null && !mc.options.hideGui) {
         boolean preview = this.target == null && this.anchor.is("Screen") && mc.screen instanceof ChatScreen;
         if (!this.anchor.is("World") || preview) {
            this.advance();
            if (preview) {
               this.presence = 1.0F;
            }

            if (this.target != null || preview) {
               if (!(this.presence <= 0.0F)) {
                  float s = (float)this.size.get();
                  float font = 8.0F * s;
                  float pad = 4.0F * s;
                  float head = 20.0F * s;
                  float gap = 4.0F * s;
                  float corner = (float)this.radius.get() * s;
                  String shownName = preview ? mc.player.getName().getString() : this.targetName;
                  boolean bar = this.healthDisplay.is("HP Bar") && (preview || this.health != -1.0);
                  String healthText = preview ? "1.4m" : (this.health == -1.0 ? (int)mc.player.distanceTo(this.target) + "m" : format(this.health));
                  float damageAlpha = preview ? 1.0F : this.damageAlpha();
                  String damageText = preview ? "-12.5k" : (damageAlpha > 0.0F ? "-" + format(this.lastDamage) : "");
                  int healthColour = preview ? -11742095 : Theme.blend(-11742095, -50373, this.flash);
                  float nameWidth = SkijaRenderer.textWidthBold(shownName, font);
                  float statsWidth = SkijaRenderer.textWidth(healthText, font)
                     + (damageText.isEmpty() ? 0.0F : gap * 2.0F + SkijaRenderer.textWidth(damageText, font));
                  if (bar) {
                     statsWidth = Math.max(statsWidth + 46.0F * s + gap, nameWidth);
                  }

                  float textWidth = Math.max(nameWidth, statsWidth);
                  float boxW = pad * 2.0F + head + gap + textWidth;
                  float boxH = pad * 2.0F + Math.max(head, font * 2.0F + 2.0F * s);
                  float screenW = mc.getWindow().getGuiScaledWidth();
                  float screenH = mc.getWindow().getGuiScaledHeight();
                  float x;
                  float y;
                  if (this.anchor.is("World") && !preview) {
                     float[] beside = this.besideTarget(mc, event.getTickDelta(), boxW, boxH, screenW, screenH);
                     if (beside == null) {
                        return;
                     }

                     x = beside[0];
                     y = beside[1];
                  } else {
                     this.handleDrag(mc, screenW, screenH, boxW, boxH);
                     x = this.placedX(screenW, boxW);
                     y = this.placedY(screenH, boxH);
                  }

                  this.plateX = x;
                  this.plateY = y;
                  this.plateW = boxW;
                  this.plateH = boxH;
                  this.plateDrawn = true;
                  float pop = this.popScale();
                  SkijaRenderer.save();
                  if (pop != 1.0F) {
                     SkijaRenderer.translate(x + boxW * 0.5F, y + boxH * 0.5F);
                     SkijaRenderer.scale(pop, pop);
                     SkijaRenderer.translate(-(x + boxW * 0.5F), -(y + boxH * 0.5F));
                  }

                  SkijaRenderer.globalAlpha(this.popAlpha());
                  SkijaRenderer.rect(x, y, boxW, boxH, this.background.argb(), corner);
                  float headX = x + pad;
                  float headY = y + (boxH - head) * 0.5F;
                  if (preview) {
                     MobHead.drawPlayer(mc, headX, headY, head);
                  } else {
                     MobHead.draw(this.target, headX, headY, head);
                  }

                  float textX = headX + head + gap;
                  float textY = y + (boxH - (font * 2.0F + 2.0F * s)) * 0.5F;
                  SkijaRenderer.textBold(shownName, textX, textY, font, -1);
                  float statsY = textY + font + 2.0F * s;
                  float statsX = textX;
                  if (bar) {
                     float numberWidth = SkijaRenderer.textWidth(healthText, font);
                     float damageWidth = damageText.isEmpty() ? 0.0F : gap * 2.0F + SkijaRenderer.textWidth(damageText, font);
                     float barWidth = Math.max(46.0F * s, textWidth - numberWidth - damageWidth - gap);
                     float barHeight = 4.0F * s;
                     float barY = statsY + (font - barHeight) * 0.5F;
                     this.drawBar(textX, barY, barWidth, barHeight, preview, healthColour);
                     statsX = textX + barWidth + gap;
                  }

                  SkijaRenderer.text(healthText, statsX, statsY, font, healthColour);
                  if (!damageText.isEmpty()) {
                     SkijaRenderer.text(
                        damageText, statsX + SkijaRenderer.textWidth(healthText, font) + gap * 2.0F, statsY, font, Theme.alpha(-50373, damageAlpha)
                     );
                  }

                  SkijaRenderer.restore();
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
   private float[] besideTarget(Minecraft mc, float tickDelta, float boxW, float boxH, float screenW, float screenH) {
      if (this.target == null) {
         return null;
      } else {
         View view = Render3D.camera(mc);
         AABB box = this.target.getBoundingBox();
         Vec3 now = this.target.getPosition(tickDelta);
         double halfX = box.getXsize() * 0.5;
         double halfZ = box.getZsize() * 0.5;
         float right = -Float.MAX_VALUE;
         float top = Float.MAX_VALUE;
         float bottom = -Float.MAX_VALUE;

         for (int corner = 0; corner < 8; corner++) {
            double cx = now.x + ((corner & 1) == 0 ? -halfX : halfX);
            double cy = now.y + ((corner & 2) == 0 ? 0.0 : box.getYsize());
            double cz = now.z + ((corner & 4) == 0 ? -halfZ : halfZ);
            if (Render3D.depth(cx, cy, cz, view) <= 0.05) {
               return null;
            }

            float[] screen = Render3D.project(cx, cy, cz, view);
            right = Math.max(right, screen[0]);
            top = Math.min(top, screen[1]);
            bottom = Math.max(bottom, screen[1]);
         }

         float gap = 10.0F * (float)this.size.get();
         float x = Math.max(0.0F, Math.min(screenW - boxW, right + gap));
         float y = Math.max(0.0F, Math.min(screenH - boxH, (top + bottom) * 0.5F - boxH * 0.5F));
         return new float[]{x, y};
      }
   }

   private void drawBar(float x, float y, float width, float height, boolean preview, int colour) {
      float fill = Math.max(0.0F, Math.min(1.0F, preview ? 0.62F : Math.max(0.0F, this.barShown)));
      float trail = Math.max(0.0F, Math.min(1.0F, preview ? 0.78F : Math.max(0.0F, this.barTrail)));
      float round = height * 0.5F;
      SkijaRenderer.rect(x, y, width, height, 1711276032, round);
      if (trail > fill) {
         SkijaRenderer.rect(x, y, width * trail, height, -1593885893, round);
      }

      if (fill > 0.0F) {
         SkijaRenderer.rect(x, y, width * fill, height, colour, round);
      }
   }

   private float damageAlpha() {
      if (this.lastDamage <= 0.0) {
         return 0.0F;
      } else {
         long age = System.currentTimeMillis() - this.damageAt;
         if (age <= 1400L) {
            return 1.0F;
         } else {
            float fading = (float)(age - 1400L) / 1000.0F / 0.35F;
            return Math.max(0.0F, 1.0F - fading);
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
   private void advance() {
      long now = System.nanoTime();
      float delta = this.lastFrameNanos == 0L ? 0.0F : (float)(now - this.lastFrameNanos) / 1.0E9F;
      this.lastFrameNanos = now;
      delta = Math.max(0.0F, Math.min(0.1F, delta));
      this.flash = Math.max(0.0F, this.flash - delta / 0.55F);
      boolean wanted = this.target != null && !this.leaving;
      this.presence = wanted ? Math.min(1.0F, this.presence + delta / 0.17F) : Math.max(0.0F, this.presence - delta / 0.16F);
      if ((this.presence != (wanted ? 1.0F : 0.0F) || this.flash > 0.0F) && !OverlayPass.submitting()) {
         SkijaRenderer.keepLive("target hud");
      }

      if (!wanted && this.presence <= 0.0F) {
         this.target = null;
         this.leaving = false;
         this.dying = false;
         this.lastDamage = 0.0;
      }

      float fraction = this.target == null ? -1.0F : (this.maxHealth > 0.0 ? (float)(this.health / this.maxHealth) : 1.0F);
      if (fraction < 0.0F) {
         this.barShown = -1.0F;
         this.barTrail = -1.0F;
      } else if (this.barShown < 0.0F) {
         this.barShown = fraction;
         this.barTrail = fraction;
      } else {
         this.barShown = approach(this.barShown, fraction, delta, 9.0F);
         this.barTrail = approach(this.barTrail, fraction, delta, 2.2F);
         if ((Math.abs(this.barShown - fraction) > 0.001F || Math.abs(this.barTrail - fraction) > 0.001F) && !OverlayPass.submitting()) {
            SkijaRenderer.keepLive("target hud");
         }
      }
   }

   private static float approach(float value, float goal, float delta, float rate) {
      return value + (goal - value) * (1.0F - (float)Math.exp(-rate * delta));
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
   private void track(Minecraft mc) {
      boolean aura = this.auraOnly.get();
      Entity looked = (Entity)(aura ? Auras.activeTarget() : mc.crosshairPickEntity);
      if (this.rivals.get() && !(looked instanceof LivingEntity)) {
         looked = this.recentlyHit(mc);
      }

      if (looked instanceof LivingEntity && looked != mc.player) {
         Reading reading = this.read(mc, looked);
         if (reading != null && this.passes(reading, looked)) {
            if (looked != this.target) {
               this.adopt(looked, reading);
            }

            this.targetName = reading.name();
            this.targetSeenAt = System.currentTimeMillis();
         }
      }

      if (this.target != null) {
         if (!this.target.isAlive() || this.target.isRemoved()) {
            this.died(mc);
         } else if (aura && looked == null && !this.dying) {
            this.clear();
         } else {
            if (looked != null) {
               this.leaving = false;
            }

            if (System.currentTimeMillis() - this.targetSeenAt > 6000L) {
               this.clear();
            } else {
               Reading reading = this.read(mc, this.target);
               if (reading != null) {
                  this.targetName = reading.name();
                  this.maxHealth = reading.max();
                  if (reading.current() < this.health) {
                     this.lastDamage = this.health - reading.current();
                     this.damageAt = System.currentTimeMillis();
                     this.flash = 1.0F;
                  }

                  this.health = reading.current();
                  if (this.health == 0.0) {
                     this.died(mc);
                  }
               }
            }
         }
      }
   }

   private boolean passes(Reading reading, Entity entity) {
      return entity instanceof Player || reading.max() == -1.0 || reading.max() >= this.minimum();
   }

   private Player recentlyHit(Minecraft mc) {
      if (this.hitId >= 0 && System.currentTimeMillis() - this.hitAt <= 6000L) {
         Entity hit = mc.level.getEntity(this.hitId);
         return hit instanceof Player player && hit != mc.player && player.isAlive() ? player : null;
      } else {
         return null;
      }
   }

   private void died(Minecraft mc) {
      this.health = 0.0;
      LivingEntity next = Auras.activeTarget();
      if (next != null && next != this.target && next.isAlive() && !next.isRemoved()) {
         Reading reading = this.read(mc, next);
         if (reading != null && this.passes(reading, next)) {
            this.adopt(next, reading);
            this.targetName = reading.name();
            this.targetSeenAt = System.currentTimeMillis();
            return;
         }
      }

      this.dying = true;
      this.clear();
   }

   private void adopt(Entity entity, Reading reading) {
      this.target = entity;
      this.health = reading.current();
      this.maxHealth = reading.max();
      this.lastDamage = 0.0;
      this.flash = 0.0F;
      this.barShown = -1.0F;
      this.barTrail = -1.0F;
      this.dying = false;
   }

   private void clear() {
      if (!TargetVisualizer.holding(this.target)) {
         this.leaving = true;
      }
   }

   private boolean exiting() {
      return this.leaving || this.target == null || this.dying;
   }

   private float popScale() {
      if (this.presence >= 1.0F) {
         return 1.0F;
      } else {
         float shifted = this.presence - 1.0F;
         float eased = this.exiting() ? this.presence * this.presence * (2.7F * this.presence - 1.7F) : 1.0F + 2.7F * cube(shifted) + 1.7F * square(shifted);
         return 0.82F + 0.18F * eased;
      }
   }

   private float popAlpha() {
      return !this.exiting() ? this.presence : TargetVisualizer.fadeAlpha(this.presence);
   }

   private static float cube(float value) {
      return value * value * value;
   }

   private static float square(float value) {
      return value * value;
   }

   private Reading read(Minecraft mc, Entity entity) {
      if (entity instanceof Player player) {
         return this.readPlayer(mc, player);
      } else {
         Reading own = parse(nameOf(entity));
         if (own != null) {
            return own;
         } else {
            AABB box = entity.getBoundingBox().inflate(0.6, 0.0, 0.6).expandTowards(0.0, 2.4, 0.0);
            List<Entity> nearby = mc.level.getEntities(entity, box, otherx -> otherx != entity && nameOf(otherx) != null);
            Reading best = null;
            double bestDistance = Double.MAX_VALUE;

            for (Entity other : nearby) {
               Reading reading = parse(nameOf(other));
               if (reading != null) {
                  double distance = other.distanceToSqr(entity);
                  if (distance < bestDistance) {
                     bestDistance = distance;
                     best = reading;
                  }
               }
            }

            return best;
         }
      }
   }

   private Reading readPlayer(Minecraft mc, Player player) {
      String name = TextHider.rewrite(player.getName().getString());
      int published = ScoreboardUtils.belowNameHealth(mc.level, player);
      if (published >= 0) {
         int max = Math.max(published, (Integer)this.maxSeen.getOrDefault(player.getUUID(), published));
         this.maxSeen.put(player.getUUID(), max);
         return new Reading(name, published, max);
      } else {
         double current = player.getHealth() + player.getAbsorptionAmount();
         double max = Math.max(player.getMaxHealth(), current);
         return max <= 0.0 ? new Reading(name, -1.0, -1.0) : new Reading(name, current, max);
      }
   }

   private static String nameOf(Entity entity) {
      return entity.getCustomName() == null ? null : entity.getCustomName().getString();
   }

   private static Reading parse(String text) {
      if (text == null) {
         return null;
      } else {
         Matcher matcher = HEALTH.matcher(text);
         if (!matcher.find()) {
            return null;
         } else {
            double current;
            double max;
            if (matcher.group(1) != null) {
               current = amount(matcher.group(1), matcher.group(2));
               max = amount(matcher.group(3), matcher.group(4));
            } else {
               current = amount(matcher.group(5), matcher.group(6));
               max = current;
            }

            String name = plainName(LEVEL.matcher(text.substring(0, matcher.start()).trim()).replaceFirst(""));
            if (name.isEmpty()) {
               name = "Target";
            }

            return new Reading(name, current, max);
         }
      }
   }

   private static String plainName(String text) {
      StringBuilder plain = new StringBuilder(text.length());

      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         if (c >= 8192 && !Character.isLetterOrDigit(c)) {
            plain.append(' ');
         } else {
            plain.append(c);
         }
      }

      return plain.toString().replaceAll("\\s{2,}", " ").trim();
   }

   private double minimum() {
      Matcher matcher = AMOUNT.matcher(this.minimumHealth.get());
      return !matcher.matches() ? 0.0 : amount(matcher.group(1), matcher.group(2));
   }

   private static double amount(String digits, String suffix) {
      try {
         double value = Double.parseDouble(digits.replace(",", ""));
         if (suffix != null && !suffix.isEmpty()) {
            return switch (Character.toLowerCase(suffix.charAt(0))) {
               case 'b' -> value * 1.0E9;
               case 'k' -> value * 1000.0;
               case 'm' -> value * 1000000.0;
               default -> value;
            };
         } else {
            return value;
         }
      } catch (NumberFormatException var4) {
         return 0.0;
      }
   }

   private static String format(double value) {
      if (value >= 1.0E9) {
         return trim(value / 1.0E9) + "b";
      } else if (value >= 1000000.0) {
         return trim(value / 1000000.0) + "m";
      } else {
         return value >= 1000.0 ? trim(value / 1000.0) + "k" : trim(value);
      }
   }

   private static String trim(double value) {
      return value == Math.floor(value) && !Double.isInfinite(value) ? String.valueOf((long)value) : String.format(Locale.ROOT, "%.1f", value);
   }

   private float placedX(float screenW, float boxW) {
      double stored = this.centreX.get();
      float centre = (stored <= -1.0 ? 0.5F : (float)stored) * screenW;
      return Math.max(0.0F, Math.min(screenW - boxW, centre - boxW * 0.5F));
   }

   private float placedY(float screenH, float boxH) {
      double stored = this.centreY.get();
      float centre = (stored <= -1.0 ? 0.6F : (float)stored) * screenH;
      return Math.max(0.0F, Math.min(screenH - boxH, centre - boxH * 0.5F));
   }

   private static double clamp01(double value) {
      return Math.max(0.0, Math.min(1.0, value));
   }

   private void handleDrag(Minecraft mc, float screenW, float screenH, float boxW, float boxH) {
      if (!(mc.screen instanceof ChatScreen)) {
         this.dragging = false;
         this.wasHeld = false;
      } else {
         long handle = mc.getWindow().handle();
         boolean held = GLFW.glfwGetMouseButton(handle, 0) == 1;
         float mouseX = (float)mc.mouseHandler.getScaledXPos(mc.getWindow());
         float mouseY = (float)mc.mouseHandler.getScaledYPos(mc.getWindow());
         if (held && !this.dragging && !this.wasHeld) {
            float x = this.placedX(screenW, boxW);
            float y = this.placedY(screenH, boxH);
            if (mouseX >= x - 2.0F && mouseX <= x + boxW + 2.0F && mouseY >= y - 2.0F && mouseY <= y + boxH + 2.0F) {
               this.dragging = true;
               this.grabX = mouseX - x;
               this.grabY = mouseY - y;
            }
         }

         if (this.dragging) {
            double fx = clamp01((mouseX - this.grabX + boxW * 0.5F) / screenW);
            double fy = clamp01((mouseY - this.grabY + boxH * 0.5F) / screenH);
            this.centreX.setSilently(fx);
            this.centreY.setSilently(fy);
            if (!held) {
               this.dragging = false;
               this.centreX.set(fx);
               this.centreY.set(fy);
            }
         }

         this.wasHeld = held;
      }
   }
}
