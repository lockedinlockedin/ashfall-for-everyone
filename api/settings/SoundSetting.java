package com.notmeower.client.api.settings;

import com.notmeower.client.impl.utils.CustomSounds;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.function.DoubleSupplier;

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
public class SoundSetting extends StringSetting {
   public static final String VANILLA = "vanilla";
   public static final String CUSTOM = "custom";
   private DoubleSupplier pitch = () -> 1.0;

   public SoundSetting(String name, String value) {
      super(name, value);
   }

   public SoundSetting pitchFrom(DoubleSupplier source) {
      this.pitch = source;
      return this;
   }

   public float previewPitch() {
      return (float)this.pitch.getAsDouble();
   }

   public String source() {
      String value = this.get();
      int colon = value.indexOf(58);
      return colon < 0 ? null : value.substring(0, colon);
   }

   public String sound() {
      String value = this.get();
      int colon = value.indexOf(58);
      return colon < 0 ? "" : value.substring(colon + 1);
   }

   public boolean isSet() {
      return this.source() != null && !this.sound().isEmpty();
   }

   public void pick(String source, String sound) {
      this.set(source + ":" + sound);
   }

   public String display() {
      if (!this.isSet()) {
         return "None";
      } else {
         String sound = this.sound();
         return sound.startsWith("minecraft:") ? sound.substring("minecraft:".length()) : sound;
      }
   }

   public void play(float atPitch) {
      if (this.isSet()) {
         CustomSounds.playSound(this.source(), this.sound(), atPitch);
      }
   }
}
