package com.notmeower.client.api.modules;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.modules.ModuleManager.Hit;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.commons.Logger;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Comparator;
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
public class ModuleManager {
   private List<Module> modules = new ArrayList();
   private static final int RANK_NAME_EXACT = 0;
   private static final int RANK_NAME_PREFIX = 1;
   private static final int RANK_NAME_CONTAINS = 2;
   private static final int RANK_GROUP = 3;
   private static final int RANK_SETTING_EXACT = 4;
   private static final int RANK_SETTING_PREFIX = 5;
   private static final int RANK_SETTING_CONTAINS = 6;
   private static final int RANK_DESCRIPTION = 7;
   private static final int GROUP_CONTAINS_MIN = 3;

   public void load() {
      this.modules.clear();

      for (Class<? extends Module> type : Modules.ALL) {
         try {
            Module module = (Module)type.getDeclaredConstructor().newInstance();
            module.addArrayListRow();
            this.modules.add(module);
         } catch (Throwable var9) {
            Throwable cause = var9 instanceof InvocationTargetException && var9.getCause() != null ? var9.getCause() : var9;
            StringBuilder chain = new StringBuilder();
            int depth = 0;
            Throwable at = cause;

            while (true) {
               if (at != null && depth < 8) {
                  chain.append(depth == 0 ? "" : " <- ").append(at);
                  StackTraceElement[] frames = at.getStackTrace();
                  if (frames.length > 0) {
                     chain.append(" at ").append(frames[0]);
                  }

                  if (at.getCause() != at) {
                     at = at.getCause();
                     depth++;
                     continue;
                  }
               }

               Logger.error("module " + type.getSimpleName() + " failed to load: " + chain);
               break;
            }
         }
      }

      this.modules.sort(Comparator.comparing(Module::getName));
      if (this.modules.isEmpty()) {
         Logger.error("no modules loaded at all — nothing will work.");
      }
   }

   public Module get(String name) {
      for (Module module : this.modules) {
         if (module.getName().equalsIgnoreCase(name)) {
            return module;
         }
      }

      return null;
   }

   public List<Module> getModules() {
      return this.modules;
   }

   public static List<Module> all() {
      return AshFallClient.modules.getModules();
   }

   public static List<Module> byCategory(Category c) {
      List<Module> out = new ArrayList();

      for (Module m : all()) {
         if (m.category() == c) {
            out.add(m);
         }
      }

      return out;
   }

   public static Module byId(String id) {
      return AshFallClient.modules.get(id);
   }

   public static Module byName(String name) {
      if (name == null) {
         return null;
      } else {
         String wanted = compactName(name);

         for (Module module : all()) {
            if (compactName(module.name()).equals(wanted)) {
               return module;
            }

            for (String legacy : module.legacyNames()) {
               if (compactName(legacy).equals(wanted)) {
                  return module;
               }
            }
         }

         return null;
      }
   }

   private static String compactName(String name) {
      StringBuilder compact = new StringBuilder(name.length());

      for (int i = 0; i < name.length(); i++) {
         char c = name.charAt(i);
         if (Character.isLetterOrDigit(c)) {
            compact.append(Character.toLowerCase(c));
         }
      }

      return compact.toString();
   }

   public static int enabledCount() {
      int n = 0;

      for (Module m : all()) {
         if (m.isEnabled()) {
            n++;
         }
      }

      return n;
   }

   public static int enabledCount(Category c) {
      int n = 0;

      for (Module m : byCategory(c)) {
         if (m.isEnabled()) {
            n++;
         }
      }

      return n;
   }

   private static String fold(String text) {
      return text.toLowerCase(Locale.ROOT).replace("colour", "color").replace("centre", "center").replace("grey", "gray").replace("armour", "armor");
   }

   private static String squash(String text) {
      StringBuilder out = new StringBuilder(text.length());

      for (char c : fold(text).toCharArray()) {
         if (Character.isLetterOrDigit(c)) {
            out.append(c);
         }
      }

      return out.toString();
   }

   private static boolean inGroup(Module module, String squashedNeedle) {
      if (!namesGroup(squashedNeedle, module.category().label()) && !namesGroup(squashedNeedle, module.category().fullLabel())) {
         for (String tag : module.tags()) {
            if (namesGroup(squashedNeedle, tag)) {
               return true;
            }
         }

         return false;
      } else {
         return true;
      }
   }

   private static boolean namesGroup(String squashedNeedle, String group) {
      String hay = squash(group);
      if (!hay.isEmpty() && !squashedNeedle.isEmpty()) {
         return squashedNeedle.length() >= 3 ? hay.contains(squashedNeedle) : hay.startsWith(squashedNeedle);
      } else {
         return false;
      }
   }

   public static List<Hit> search(String q) {
      return search(q, all());
   }

   static List<Hit> search(String q, List<Module> candidates) {
      String needle = fold(q.trim());
      String grouped = squash(q);
      List<Hit> out = new ArrayList();
      if (needle.isEmpty()) {
         return out;
      } else {
         for (Module module : candidates) {
            String name = fold(module.name());
            int rank = Integer.MAX_VALUE;
            Setting<?> matched = null;
            if (name.equals(needle)) {
               rank = 0;
            } else if (name.startsWith(needle)) {
               rank = 1;
            } else if (name.contains(needle)) {
               rank = 2;
            }

            if (rank > 3 && inGroup(module, grouped)) {
               rank = 3;
            }

            for (Setting<?> setting : module.settings()) {
               String label = fold(setting.label());
               int here = label.equals(needle) ? 4 : (label.startsWith(needle) ? 5 : (label.contains(needle) ? 6 : Integer.MAX_VALUE));
               if (here < rank) {
                  rank = here;
                  matched = setting;
               }
            }

            if (rank == Integer.MAX_VALUE && fold(module.description()).contains(needle)) {
               rank = 7;
            }

            if (rank != Integer.MAX_VALUE) {
               out.add(new Hit(module, matched, rank));
            }
         }

         out.sort(Comparator.comparingInt(Hit::rank));
         return out;
      }
   }
}
