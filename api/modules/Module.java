package com.notmeower.client.api.modules;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;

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
public abstract class Module {
   private final String name;
   private final String description;
   private final Category category;
   private int key;
   private final int defaultKey;
   private List<Setting<?>> settings = new ArrayList();
   private boolean enabled;
   public float fill;
   private final String[] legacyNames;
   private String[] tags = new String[0];
   private final boolean listed;
   private final boolean arrayListByDefault;
   private BooleanSetting arrayRow;
   private final List<SubModule> parts = new ArrayList();

   protected Module(String name, String description, Category category, int key) {
      this(name, description, category, key, true, true);
   }

   protected Module(String name, String description, Category category, int key, String... legacyNames) {
      this(name, description, category, key, true, true, legacyNames);
   }

   protected Module(String name, String description, Category category, int key, boolean listed, boolean arrayListByDefault, String... legacyNames) {
      this.name = name;
      this.description = description;
      this.category = category;
      this.key = key;
      this.defaultKey = key;
      this.legacyNames = (String[])legacyNames.clone();
      this.listed = listed;
      this.arrayListByDefault = arrayListByDefault;
   }

   public void resetSettings() {
      AshFallClient.config.bulk(() -> {
         for (Setting<?> setting : this.settings) {
            setting.reset();
         }

         this.key = this.defaultKey;
      });
   }

   public boolean isDefault() {
      if (this.key != this.defaultKey) {
         return false;
      } else {
         for (Setting<?> setting : this.settings) {
            if (setting.resettable() && !setting.isDefault()) {
               return false;
            }
         }

         return true;
      }
   }

   public void toggle() {
      this.setEnabled(!this.enabled);
   }

   public void setEnabled(boolean enabled) {
      if (this.enabled != enabled) {
         this.enabled = enabled;
         if (enabled) {
            AshFallClient.eventBus.register(this);

            try {
               this.onEnable();
            } catch (RuntimeException var5) {
               this.enabled = false;
               AshFallClient.eventBus.unregister(this);
               Logger.error("module failed to enable, module=" + this.name + ", error=" + var5);
               return;
            }
         } else {
            AshFallClient.eventBus.unregister(this);

            try {
               this.onDisable();
            } catch (RuntimeException var4) {
               Logger.error("module failed to disable cleanly, module=" + this.name + ", error=" + var4);
            }
         }

         for (SubModule part : this.parts) {
            part.sync();
         }

         this.announce(enabled);
         AshFallClient.config.save();
      }
   }

   private void announce(boolean on) {
      if (!AshFallClient.config.isLoading()) {
         SkijaRenderer.wake();
         if (ClickGuiModule.I == null || ClickGuiModule.I.toggleToasts.get()) {
            if (this.announcesToggle()) {
               Toasts.toggle(this.name, on);
            }
         }
      }
   }

   protected boolean announcesToggle() {
      return true;
   }

   public void setEnabledSilent(boolean v) {
      this.enabled = v;
      this.fill = v ? 1.0F : 0.0F;
   }

   protected void onEnable() {
   }

   protected void onDisable() {
   }

   protected <T extends Setting<?>> T register(T setting) {
      for (Setting<?> existing : this.settings) {
         if (existing.getName().equals(setting.getName())) {
            throw new IllegalStateException(
               "duplicate setting name '"
                  + setting.getName()
                  + "' on module "
                  + this.name
                  + " — config saves settings by name, so the two would share one saved value"
            );
         }
      }

      this.settings.add(setting);
      return setting;
   }

   void addArrayListRow() {
      if (this.listed) {
         this.arrayRow = this.register(
            new BooleanSetting("Array List", this.arrayListByDefault).describe("Shows this module in the on-screen list of enabled modules.")
         );
         this.arrayRow.label("Show in ArrayList");
      }
   }

   public boolean showsInArrayList() {
      return this.listed && (this.arrayRow == null || this.arrayRow.get());
   }

   protected <T extends SubModule> T attach(T part) {
      part.attach(this);
      this.parts.add(part);
      return part;
   }

   public List<SubModule> parts() {
      return this.parts;
   }

   public boolean onByDefault() {
      return false;
   }

   public String[] legacyNames() {
      return this.legacyNames;
   }

   protected final void tag(String... words) {
      this.tags = (String[])words.clone();
   }

   public String[] tags() {
      return this.tags;
   }

   public boolean listed() {
      return this.listed;
   }

   public String getName() {
      return this.name;
   }

   public String getDescription() {
      return this.description;
   }

   public Category getCategory() {
      return this.category;
   }

   public int getKey() {
      return this.key;
   }

   public void setKey(int key) {
      this.key = key;
      AshFallClient.config.save();
   }

   public boolean isEnabled() {
      return this.enabled;
   }

   public List<Setting<?>> getSettings() {
      return this.settings;
   }

   public String name() {
      return this.name;
   }

   public String description() {
      return this.description;
   }

   public Category category() {
      return this.category;
   }

   public List<Setting<?>> settings() {
      return this.settings;
   }

   public int keybind() {
      return this.key;
   }

   public void setKeybind(int k) {
      this.setKey(k);
   }

   public void clearKeybind() {
      this.setKey(-1);
   }

   public boolean hasKeybind() {
      return this.key != -1;
   }
}
