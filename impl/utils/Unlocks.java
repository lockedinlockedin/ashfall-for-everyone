package com.notmeower.client.impl.utils;

import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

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
public final class Unlocks {
   private static final Unlocks.Snapshot EMPTY = new Unlocks.Snapshot(null, EnumSet.noneOf(Unlocks.Unlock.class));
   private static volatile Unlocks.Snapshot unlockedSnapshot = EMPTY;
   private static volatile Unlocks.Snapshot offSnapshot = EMPTY;

   private Unlocks() {
   }

   public static boolean has(Unlocks.Unlock unlock) {
      return unlocked().contains(unlock);
   }

   public static boolean on(Unlocks.Unlock unlock) {
      return has(unlock) && (!unlock.toggleable() || !off().contains(unlock));
   }

   public static boolean enabled(Unlocks.Unlock unlock) {
      return !off().contains(unlock);
   }

   public static boolean unlock(Unlocks.Unlock unlock) {
      if (has(unlock)) {
         return false;
      } else {
         EnumSet<Unlocks.Unlock> now = EnumSet.copyOf(unlocked());
         now.add(unlock);
         writeUnlocked(now);
         if (off().contains(unlock)) {
            enable(unlock, true);
         }

         return true;
      }
   }

   public static void enable(Unlocks.Unlock unlock, boolean value) {
      EnumSet<Unlocks.Unlock> now = EnumSet.copyOf(off());
      if (value ? now.remove(unlock) : now.add(unlock)) {
         writeOff(now);
      }
   }

   public static List<Unlocks.Unlock> found() {
      List<Unlocks.Unlock> list = new ArrayList();

      for (Unlocks.Unlock unlock : Unlocks.Unlock.values()) {
         if (has(unlock)) {
            list.add(unlock);
         }
      }

      return list;
   }

   private static EnumSet<Unlocks.Unlock> unlocked() {
      String raw = read(true);
      Unlocks.Snapshot snapshot = unlockedSnapshot;
      if (!raw.equals(snapshot.raw())) {
         snapshot = new Unlocks.Snapshot(raw, parse(raw));
         unlockedSnapshot = snapshot;
      }

      return snapshot.set();
   }

   private static EnumSet<Unlocks.Unlock> off() {
      String raw = read(false);
      Unlocks.Snapshot snapshot = offSnapshot;
      if (!raw.equals(snapshot.raw())) {
         snapshot = new Unlocks.Snapshot(raw, parse(raw));
         offSnapshot = snapshot;
      }

      return snapshot.set();
   }

   private static String read(boolean unlockedList) {
      ClickGuiModule module = ClickGuiModule.I;
      if (module == null) {
         return "";
      } else {
         return unlockedList ? module.unlocked.get() : module.unlocksOff.get();
      }
   }

   private static void writeUnlocked(EnumSet<Unlocks.Unlock> set) {
      if (ClickGuiModule.I != null) {
         ClickGuiModule.I.unlocked.set(join(set));
      }
   }

   private static void writeOff(EnumSet<Unlocks.Unlock> set) {
      if (ClickGuiModule.I != null) {
         ClickGuiModule.I.unlocksOff.set(join(set));
      }
   }

   private static EnumSet<Unlocks.Unlock> parse(String raw) {
      EnumSet<Unlocks.Unlock> set = EnumSet.noneOf(Unlocks.Unlock.class);
      if (raw != null && !raw.isBlank()) {
         for (String part : raw.split(",")) {
            String name = part.trim().toUpperCase(Locale.ROOT);

            for (Unlocks.Unlock unlock : Unlocks.Unlock.values()) {
               if (unlock.name().equals(name)) {
                  set.add(unlock);
                  break;
               }
            }
         }

         return set;
      } else {
         return set;
      }
   }

   private static String join(EnumSet<Unlocks.Unlock> set) {
      StringBuilder out = new StringBuilder();

      for (Unlocks.Unlock unlock : set) {
         if (!out.isEmpty()) {
            out.append(',');
         }

         out.append(unlock.name());
      }

      return out.toString();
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
   private record Snapshot(String raw, EnumSet<Unlocks.Unlock> set) {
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
   public static enum Unlock {
      SKYTILS_THEME("Skytils", "A ClickGUI theme in 1.8.9's blue. Pick it in Settings.", false),
      DOOM_THEME(
         "Doom",
         "A ClickGUI theme in 1993's rust. While it is the theme you are wearing, a bow is held out in front of you the way Doom held a shotgun.",
         false
      ),
      SMOL_PLAYA(
         "Smol Playa", "Your own player model, shrunk. Yours only, on your screen only — nobody else sees it and nothing you stand on knows about it.", true
      );

      private final String label;
      private final String note;
      private final boolean toggle;

      private Unlock(String label, String note, boolean toggle) {
         this.label = label;
         this.note = note;
         this.toggle = toggle;
      }

      public String label() {
         return this.label;
      }

      public String note() {
         return this.note;
      }

      public boolean toggleable() {
         return this.toggle;
      }
   }
}
