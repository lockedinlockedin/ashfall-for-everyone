package com.notmeower.client.gui.ashfall;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.modules.ModuleManager;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(types = {ObfuscationTypes.DEBUG_STRIPPING, ObfuscationTypes.METHOD_INLINER})
public enum GuiCategory {
   COMBAT("Combat", Category.COMBAT),
   MOVEMENT("Movement", Category.MOVEMENT),
   SKYBLOCK("SkyBlock", Category.DUNGEONS, Category.KUUDRA, Category.SLAYER, Category.MINING, Category.LOWBALL, Category.SKYBLOCK_MISC),
   RAVENGUARD("Ravengard", Category.RAVENGUARD),
   HOUSING("Housing", Category.HOUSING),
   RENDER("Render", Category.RENDER),
   UTILITY("Utility", Category.UTILITY),
   MACROS("Macros", Category.MACROS),
   MISC("Misc", Category.MISC),
   PARTY_GAMES("Party Games", Category.PARTY_GAMES);

   private final String label;
   private final Category[] sections;

   private GuiCategory(String label, Category... sections) {
      this.label = label;
      this.sections = sections;
   }

   public String label() {
      return this.label;
   }

   public Category[] sections() {
      return this.sections;
   }

   public boolean sectioned() {
      return this.sections.length > 1;
   }

   public Category defaultSection() {
      return this.sections[0];
   }

   public boolean covers(Category category) {
      for (Category section : this.sections) {
         if (section == category) {
            return true;
         }
      }

      return false;
   }

   public static GuiCategory of(Category category) {
      for (GuiCategory entry : values()) {
         if (entry.covers(category)) {
            return entry;
         }
      }

      return null;
   }

   public static List<Module> modules(Category section) {
      List<Module> modules = new ArrayList();

      for (Module module : ModuleManager.all()) {
         if (module.category() == section) {
            modules.add(module);
         }
      }

      return modules;
   }
}
