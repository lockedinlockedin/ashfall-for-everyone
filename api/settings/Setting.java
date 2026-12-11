package com.notmeower.client.api.settings;

import com.notmeower.client.AshFallClient;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Objects;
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
public abstract class Setting<T> {
   private String name;
   private T value;
   private final T initial;
   private String description;
   private boolean resettable = true;
   private BooleanSupplier visibility;
   private String legacyName;
   private String label;
   private Setting<?> revealedBy;
   private String movedFromModule;
   private String movedFromSetting;
   public static final String ENABLED = "enabled";
   private Runnable onChange;

   protected Setting(String name, T value) {
      this.name = name;
      this.value = value;
      this.initial = value;
   }

   public T initial() {
      return this.initial;
   }

   public boolean isDefault() {
      return Objects.equals(this.value, this.initial);
   }

   public void reset() {
      if (this.resettable && !this.isDefault()) {
         this.setValue(this.initial);
      }
   }

   public <S extends Setting<T>> S internal() {
      this.resettable = false;
      return (S)this;
   }

   public boolean resettable() {
      return this.resettable;
   }

   public Setting<T> visibleWhen(BooleanSupplier condition) {
      this.visibility = condition;
      return this;
   }

   public boolean visible() {
      return this.visibility == null || this.visibility.getAsBoolean();
   }

   public <S extends Setting<T>> S alias(String legacy) {
      this.legacyName = legacy;
      return (S)this;
   }

   public String legacyName() {
      return this.legacyName;
   }

   public <S extends Setting<T>> S movedFrom(String module, String setting) {
      this.movedFromModule = module;
      this.movedFromSetting = setting;
      return (S)this;
   }

   public String movedFromModule() {
      return this.movedFromModule;
   }

   public String movedFromSetting() {
      return this.movedFromSetting;
   }

   public <S extends Setting<T>> S label(String label) {
      this.label = label;
      return (S)this;
   }

   public String label() {
      return this.label != null ? this.label : this.name;
   }

   public <S extends Setting<T>> S describe(String description) {
      this.description = description;
      return (S)this;
   }

   public String description() {
      return this.description;
   }

   public Setting<T> revealedBy(Setting<?> parent) {
      this.revealedBy = parent;
      return this;
   }

   public Setting<?> revealedBy() {
      return this.revealedBy;
   }

   public String getName() {
      return this.name;
   }

   public String name() {
      return this.name;
   }

   public T getValue() {
      return this.value;
   }

   public void setValue(T value) {
      boolean changed = !Objects.equals(this.value, value);
      this.value = value;
      AshFallClient.config.save();
      if (changed && this.onChange != null) {
         this.onChange.run();
      }
   }

   public <S extends Setting<T>> S onChange(Runnable listener) {
      this.onChange = listener;
      return (S)this;
   }

   public void setValueSilently(T value) {
      this.value = value;
   }
}
