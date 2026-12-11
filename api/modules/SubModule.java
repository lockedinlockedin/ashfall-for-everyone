package com.notmeower.client.api.modules;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.Setting;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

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
public abstract class SubModule {
   private final BooleanSetting toggle;
   private final List<Setting<?>> settings = new ArrayList();
   private Module owner;
   private boolean live;
   private boolean driven;

   protected SubModule(String name, boolean on) {
      this.toggle = new BooleanSetting(name, on);
   }

   protected <T extends Setting<?>> T register(T setting) {
      setting.visibleWhen(this.toggle::get).revealedBy(this.toggle);
      this.settings.add(setting);
      return setting;
   }

   protected void show(Setting<?> setting, BooleanSupplier condition) {
      setting.visibleWhen(() -> this.toggle.get() && condition.getAsBoolean());
   }

   public BooleanSetting toggle() {
      return this.toggle;
   }

   public List<Setting<?>> settings() {
      return this.settings;
   }

   public boolean active() {
      return this.live;
   }

   public void drivenBy(boolean on) {
      if (this.driven != on) {
         this.driven = on;
         this.sync();
      }
   }

   protected boolean driven() {
      return this.driven;
   }

   public Module owner() {
      return this.owner;
   }

   protected void onEnable() {
   }

   protected void onDisable() {
   }

   void attach(Module owner) {
      if (this.owner != null) {
         throw new IllegalStateException(this.getClass().getName() + " is already attached to " + this.owner.getName());
      } else {
         this.owner = owner;
         owner.register(this.toggle);

         for (Setting<?> setting : this.settings) {
            owner.register(setting);
         }

         this.toggle.onChange(this::sync);
      }
   }

   void sync() {
      boolean wanted = this.driven || this.owner != null && this.owner.isEnabled() && this.toggle.get();
      if (wanted != this.live) {
         this.live = wanted;
         if (wanted) {
            AshFallClient.eventBus.register(this);
            this.onEnable();
         } else {
            AshFallClient.eventBus.unregister(this);
            this.onDisable();
         }
      }
   }
}
