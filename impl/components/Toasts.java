package com.notmeower.client.impl.components;

import com.notmeower.client.commons.Theme;
import com.notmeower.client.impl.components.Toasts.Type;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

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
public final class Toasts {
   private static final long LIFETIME = 2000L;
   private static final long SLIDE = 300L;
   private static final float MARGIN = 4.0F;
   private static final float SPACING = 3.0F;
   private static final float HEIGHT = 33.5F;
   private static final float MIN_WIDTH = 140.0F;
   private static final float INSET = 3.0F;
   private static final float RADIUS = 0.5F;
   private static final float BAR_HEIGHT = 1.25F;
   private static final float TITLE_SIZE = 9.5F;
   private static final float BODY_SIZE = 8.5F;
   private static final int MAX_STACK = 6;
   private static final int BACKGROUND = 1711276032;
   private static final int OUTLINE = -16777216;
   private static final int OUTLINE_HOVER = -8355712;
   private static final float BLUR_SIGMA = 5.0F;
   private static final float SETTLE_TAU = 0.15F;
   private static final List<Toasts.Toast> TOASTS = new ArrayList();
   private static long lastFrame;

   private Toasts() {
   }

   public static void info(String title, String message) {
      add(title, message, Type.INFO);
   }

   public static void success(String title, String message) {
      add(title, message, Type.SUCCESS);
   }

   public static void warn(String title, String message) {
      add(title, message, Type.WARNING);
   }

   public static void error(String title, String message) {
      add(title, message, Type.ERROR);
   }

   public static void toggle(String module, boolean on) {
      add(module, on ? "Turned on." : "Turned off.", on ? Type.SUCCESS : Type.ERROR);
   }

   public static void add(String title, String message, Type type) {
      synchronized (TOASTS) {
         TOASTS.add(new Toasts.Toast(title, message == null ? "" : message, type, System.currentTimeMillis()));

         while (TOASTS.size() > 6) {
            TOASTS.remove(0);
         }
      }

      SkijaRenderer.wake();
   }

   public static void render(float screenWidth, float screenHeight) {
      long now = System.currentTimeMillis();
      float delta = lastFrame == 0L ? 0.0F : Math.min(0.1F, (float)(now - lastFrame) / 1000.0F);
      lastFrame = now;
      List<Toasts.Toast> live;
      synchronized (TOASTS) {
         TOASTS.removeIf(toastx -> now - toastx.created > 2300L);
         if (TOASTS.isEmpty()) {
            return;
         }

         live = new ArrayList(TOASTS);
      }

      Minecraft minecraft = Minecraft.getInstance();
      boolean pointer = minecraft.screen != null;
      double mouseX = pointer ? minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()) : -1.0;
      double mouseY = pointer ? minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()) : -1.0;
      int count = 0;

      for (Toasts.Toast toast : live) {
         if (toast.hovering) {
            toast.created += (long)(delta * 1000.0F);
         }

         long age = Math.max(0L, now - toast.created);
         float slide;
         if (age < 300L) {
            slide = easeOutExpo((float)age / 300.0F);
         } else if (age > 2000L) {
            slide = easeOutExpo(1.0F - Math.min(1.0F, (float)(age - 2000L) / 300.0F));
         } else {
            slide = 1.0F;
         }

         SkijaRenderer.keepLive("toasts");
         float width = width(toast);
         float rise = count > 0 ? 1.0F : slide;
         float targetX = screenWidth - 4.0F - width * slide;
         float targetY = screenHeight - 4.0F - 33.5F * rise - 36.5F * count;
         toast.x = targetX;
         if (Float.isNaN(toast.y)) {
            toast.y = targetY;
         } else if (!toast.hovering) {
            toast.y = toast.y + (targetY - toast.y) * (1.0F - (float)Math.exp(-delta / 0.15F));
         }

         float x = toast.x;
         float y = toast.y;
         toast.hovering = pointer && mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + 33.5F;
         toast.hover = clamp(toast.hover + (toast.hovering ? delta : -delta) / 0.3F);
         SkijaRenderer.blurBehind(x, y, width, 33.5F, 0.5F, 5.0F);
         SkijaRenderer.rect(x, y, width, 33.5F, 1711276032, 0.5F);
         SkijaRenderer.hollowRect(x, y, width, 33.5F, 1.0F, Theme.blend(-16777216, -8355712, easeInOutSine(toast.hover)), 0.5F);
         float barX = x + 3.0F;
         float barWidth = width - 6.0F;
         float barY = y + 33.5F - 1.25F - 3.0F + 0.5F;
         float remaining = 1.0F - Math.min(1.0F, (float)age / 2000.0F);
         SkijaRenderer.rect(barX, barY, barWidth, 1.25F, Theme.alpha(toast.type.accent(), 0.25F));
         SkijaRenderer.rect(barX, barY, barWidth * remaining, 1.25F, toast.type.accent());
         float textX = barX + 0.5F;
         SkijaRenderer.text(toast.title, textX, y + 4.0F, 9.5F, Theme.TEXT);
         if (!toast.message.isEmpty()) {
            SkijaRenderer.text(toast.message, textX, y + 6.0F + 9.5F, 8.5F, Theme.MUTED);
         }

         count++;
         if (targetY < -33.5F) {
            break;
         }
      }
   }

   private static float width(Toasts.Toast toast) {
      float titleWidth = SkijaRenderer.textWidth(toast.title, 9.5F) + 10.0F;
      float bodyWidth = toast.message.isEmpty() ? 0.0F : SkijaRenderer.textWidth(toast.message, 8.5F) + 10.0F;
      return Math.max(140.0F, Math.max(titleWidth, bodyWidth));
   }

   private static float easeOutExpo(float x) {
      return x >= 1.0F ? 1.0F : 1.0F - (float)Math.pow(2.0, -10.0 * x);
   }

   private static float easeInOutSine(float x) {
      return (float)(-(Math.cos(Math.PI * x) - 1.0) / 2.0);
   }

   private static float clamp(float value) {
      return value < 0.0F ? 0.0F : Math.min(value, 1.0F);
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
   private static final class Toast {
      final String title;
      final String message;
      final Type type;
      long created;
      float x = Float.NaN;
      float y = Float.NaN;
      float hover;
      boolean hovering;

      Toast(String title, String message, Type type, long created) {
         this.title = title;
         this.message = message;
         this.type = type;
         this.created = created;
      }
   }
}
