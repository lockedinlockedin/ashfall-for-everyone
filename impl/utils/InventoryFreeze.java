package com.notmeower.client.impl.utils;

import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;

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
public final class InventoryFreeze {
   private static boolean enabled = true;
   private static int tailTicks = 5;
   private static long until = -1L;

   private InventoryFreeze() {
   }

   public static void setEnabled(boolean value) {
      enabled = value;
   }

   public static boolean enabled() {
      return enabled;
   }

   public static void setTailTicks(int value) {
      tailTicks = Math.max(0, Math.min(40, value));
   }

   public static int tailTicks() {
      return tailTicks;
   }

   public static void reset() {
      until = -1L;
   }

   public static void clicksSent(int clicks) {
      if (clicks > 0) {
         extend();
      }
   }

   public static void queuePending() {
      extend();
   }

   private static void extend() {
      if (Minecraft.getInstance().player != null) {
         until = Math.max(until, SkijaRenderer.ticks() + tailTicks);
      }
   }

   public static boolean withholding() {
      if (!enabled) {
         return false;
      } else {
         return Minecraft.getInstance().player == null ? false : SkijaRenderer.ticks() <= until || InventoryManager.queued() > 0;
      }
   }

   public static Input inputOverride(Input current) {
      if (current == null || !withholding()) {
         return null;
      } else {
         return !current.forward() && !current.backward() && !current.left() && !current.right() && !current.jump() && !current.sprint()
            ? null
            : new Input(false, false, false, false, false, current.shift(), false);
      }
   }

   public static void neutralise() {
      if (enabled) {
         LocalPlayer self = Minecraft.getInstance().player;
         if (self != null && self.input != null) {
            Input current = self.input.keyPresses;
            if (current != null) {
               self.input.keyPresses = new Input(false, false, false, false, false, current.shift(), false);
            }
         }
      }
   }
}
