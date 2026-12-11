package com.notmeower.client.impl.utils;

import com.notmeower.client.impl.modules.movement.InvWalkModule;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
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
public final class InvWalk {
   private static final boolean[] KEYS = new boolean[InvWalk.InvKey.values().length];
   private static Input latched;
   private static Input lastFree = Input.EMPTY;

   private InvWalk() {
   }

   public static void observe(Minecraft minecraft, long window, int action, KeyEvent event) {
      if (window == minecraft.getWindow().handle() && (action == 1 || action == 0)) {
         boolean down = action == 1;
         Options options = minecraft.options;

         for (InvWalk.InvKey key : InvWalk.InvKey.values()) {
            if (key.matches(options, event)) {
               KEYS[key.ordinal()] = down;
            }
         }
      }
   }

   public static boolean containerOpen() {
      return Minecraft.getInstance().screen instanceof AbstractContainerScreen;
   }

   public static boolean inContainer() {
      Screen screen = Minecraft.getInstance().screen;
      return !(screen instanceof AbstractContainerScreen) ? false : !(screen.getFocused() instanceof EditBox);
   }

   public static Input latched() {
      return latched;
   }

   public static Input inputOverride(Input current) {
      InvWalkModule module = InvWalkModule.I;
      if (module != null && module.isEnabled() && inContainer()) {
         if (latched == null) {
            latched = lastFree;
         }

         return latched;
      } else {
         latched = null;
         lastFree = current;
         return null;
      }
   }

   public static float steerYaw(float baseYaw) {
      if (latched == null) {
         return Float.NaN;
      } else {
         float wantForward = impulse(KEYS[InvWalk.InvKey.FORWARD.ordinal()], KEYS[InvWalk.InvKey.BACK.ordinal()]);
         float wantLeft = impulse(KEYS[InvWalk.InvKey.LEFT.ordinal()], KEYS[InvWalk.InvKey.RIGHT.ordinal()]);
         if (wantForward == 0.0F && wantLeft == 0.0F) {
            return Float.NaN;
         } else {
            float haveForward = impulse(latched.forward(), latched.backward());
            float haveLeft = impulse(latched.left(), latched.right());
            return haveForward == 0.0F && haveLeft == 0.0F
               ? Float.NaN
               : baseYaw - (float)Math.toDegrees(Math.atan2(wantLeft, wantForward)) + (float)Math.toDegrees(Math.atan2(haveLeft, haveForward));
         }
      }
   }

   private static float impulse(boolean positive, boolean negative) {
      if (positive == negative) {
         return 0.0F;
      } else {
         return positive ? 1.0F : -1.0F;
      }
   }

   public static void resetKeys() {
      Arrays.fill(KEYS, false);
      latched = null;
   }

   public static void unlatch() {
      latched = null;
   }

   public static boolean anyKeyHeld() {
      return KEYS[InvWalk.InvKey.FORWARD.ordinal()]
         || KEYS[InvWalk.InvKey.BACK.ordinal()]
         || KEYS[InvWalk.InvKey.LEFT.ordinal()]
         || KEYS[InvWalk.InvKey.RIGHT.ordinal()];
   }

   static LocalPlayer player() {
      return Minecraft.getInstance().player;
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
   private static enum InvKey {
      FORWARD,
      BACK,
      LEFT,
      RIGHT,
      JUMP,
      SHIFT,
      SPRINT;

      boolean matches(Options options, KeyEvent event) {
         return switch (this) {
            case FORWARD -> options.keyUp.matches(event);
            case BACK -> options.keyDown.matches(event);
            case LEFT -> options.keyLeft.matches(event);
            case RIGHT -> options.keyRight.matches(event);
            case JUMP -> options.keyJump.matches(event);
            case SHIFT -> options.keyShift.matches(event);
            case SPRINT -> options.keySprint.matches(event);
         };
      }
   }
}
