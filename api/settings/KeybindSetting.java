package com.notmeower.client.api.settings;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Arrays;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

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
public class KeybindSetting extends Setting<Integer> {
   public static final int UNBOUND = -1;
   private static final String[] KEY_LABELS = new String[349];
   private static final String[] MOUSE_LABELS = new String[8];

   public KeybindSetting(String name, int value) {
      super(name, value);
   }

   public int get() {
      return this.getValue();
   }

   public void set(int k) {
      this.setValue(k);
   }

   public void clear() {
      this.setValue(-1);
   }

   public boolean isDown(Minecraft minecraft) {
      int code = this.get();
      if (code != -1 && minecraft.getWindow() != null) {
         long window = minecraft.getWindow().handle();
         return code <= -100 ? GLFW.glfwGetMouseButton(window, -code - 100) == 1 : code >= 32 && GLFW.glfwGetKey(window, code) == 1;
      } else {
         return false;
      }
   }

   public boolean isBound() {
      return this.getValue() != -1;
   }

   public String display() {
      return label(this.getValue());
   }

   public static void forgetLabels() {
      Arrays.fill(KEY_LABELS, null);
   }

   public static String label(int key) {
      if (key >= 0 && key < KEY_LABELS.length) {
         String cached = KEY_LABELS[key];
         if (cached == null) {
            cached = describe(key);
            KEY_LABELS[key] = cached;
         }

         return cached;
      } else {
         int button = -key - 100;
         if (button >= 0 && button < MOUSE_LABELS.length) {
            String cached = MOUSE_LABELS[button];
            if (cached == null) {
               cached = describe(key);
               MOUSE_LABELS[button] = cached;
            }

            return cached;
         } else {
            return describe(key);
         }
      }
   }

   private static String describe(int key) {
      if (key == -1) {
         return "NONE";
      } else {
         switch (key) {
            case 32:
               return "SPACE";
            case 257:
               return "ENTER";
            case 258:
               return "TAB";
            case 260:
               return "INSERT";
            case 261:
               return "DELETE";
            case 262:
               return "RIGHT";
            case 263:
               return "LEFT";
            case 264:
               return "DOWN";
            case 265:
               return "UP";
            case 268:
               return "HOME";
            case 269:
               return "END";
            case 340:
               return "LSHIFT";
            case 341:
               return "LCTRL";
            case 342:
               return "LALT";
            case 344:
               return "RSHIFT";
            case 345:
               return "RCTRL";
            case 346:
               return "RALT";
            default:
               if (key <= -100) {
                  return switch (-key - 100) {
                     case 0 -> "LMB";
                     case 1 -> "RMB";
                     case 2 -> "MMB";
                     default -> "MOUSE" + (-key - 99);
                  };
               } else {
                  String n = GLFW.glfwGetKeyName(key, 0);
                  return n != null && !n.isEmpty() ? n.toUpperCase(Locale.ROOT) : "KEY" + key;
               }
         }
      }
   }

   public static int mouseCode(int button) {
      return -100 - button;
   }
}
