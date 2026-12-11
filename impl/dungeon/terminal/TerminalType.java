package com.notmeower.client.impl.dungeon.terminal;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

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
public enum TerminalType {
   NUMBERS("^Click in order!$", 36),
   PANES("^Correct all the panes!$", 45),
   RUBIX("^Change all to same color!$", 45),
   STARTS_WITH("^What starts with: '(.+?)'\\?$", 45),
   SELECT_ALL("^Select all the (.+?) items!$", 54),
   MELODY("^Click the button on time!$", 54);

   private static final Pattern LEGACY = Pattern.compile("(?i)§[0-9A-FK-OR]");
   private final Pattern pattern;
   private final int windowSize;

   private TerminalType(String regex, int windowSize) {
      this.pattern = Pattern.compile(regex);
      this.windowSize = windowSize;
   }

   public int windowSize() {
      return this.windowSize;
   }

   public static TerminalType onScreen() {
      return Minecraft.getInstance().screen instanceof AbstractContainerScreen<?> container ? identify(container.getTitle().getString()) : null;
   }

   public static TerminalType identify(String rawTitle) {
      if (rawTitle == null) {
         return null;
      } else {
         String title = strip(rawTitle);

         for (TerminalType type : values()) {
            if (type.pattern.matcher(title).matches()) {
               return type;
            }
         }

         return null;
      }
   }

   public String capture(String rawTitle) {
      if (rawTitle == null) {
         return null;
      } else {
         Matcher matcher = this.pattern.matcher(strip(rawTitle));
         if (matcher.matches() && matcher.groupCount() >= 1) {
            String group = matcher.group(1);
            return group == null ? null : group.toLowerCase(Locale.ROOT);
         } else {
            return null;
         }
      }
   }

   static String strip(String text) {
      return LEGACY.matcher(text).replaceAll("");
   }
}
