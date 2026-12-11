package com.notmeower.client.impl.modules.settings;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Chat;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;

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
public class ConfigProfilesModule extends Module {
   public static ConfigProfilesModule I;
   public StringSetting name = this.register(new StringSetting("Name", "default").describe("The profile to load. Type a new name to start a blank one."));
   public BooleanSetting autosave = this.register(new BooleanSetting("Autosave", true).describe("Saves the profile whenever you change a setting."));

   public ConfigProfilesModule() {
      super("Config Profiles", "Save your setup under a name and load it back", Category.SETTINGS, -1);
      I = this;
   }

   @Override
   protected void onEnable() {
      if (!AshFallClient.config.isLoading()) {
         String profile = this.name.get();
         if (AshFallClient.config.hasProfile(profile)) {
            AshFallClient.config.loadProfile(profile);
            Chat.send("profile loaded: " + profile);
         } else {
            if (AshFallClient.config.saveProfile(profile)) {
               Chat.send("profile created: " + profile);
            }
         }
      }
   }

   @Override
   protected void onDisable() {
      if (this.autosave.get() && AshFallClient.config.saveProfile(this.name.get())) {
         Chat.send("profile saved: " + this.name.get());
      }
   }
}
