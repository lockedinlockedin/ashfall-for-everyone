package com.notmeower.client.impl.modules.rift;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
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
public class RiftQolModule extends Module {
   public static RiftQolModule I;
   public final AntiShy antiShy = this.attach(new AntiShy());
   public final LarvaAura larvaAura = this.attach(new LarvaAura());
   public final OdonataAura odonataAura = this.attach(new OdonataAura());
   public final InfestedAura infestedAura = this.attach(new InfestedAura());
   public final MirrorverseHelper mirrorverseHelper = this.attach(new MirrorverseHelper());
   public final AutoGlyph autoGlyph = this.attach(new AutoGlyph());
   public final AutoJoey autoJoey = this.attach(new AutoJoey());
   public final FarmHelper farmHelper = this.attach(new FarmHelper());
   public final AutoHack autoHack = this.attach(new AutoHack());
   public final AutoScribe autoScribe = this.attach(new AutoScribe());
   public final LivingCave livingCave = this.attach(new LivingCave());

   public RiftQolModule() {
      super("Rift QoL", "Various helpers for rift", Category.SKYBLOCK_MISC, -1);
      I = this;
   }

   public static boolean holdAuras() {
      return heldByOthers() || LivingCave.breaking();
   }

   static boolean heldByOthers() {
      RiftQolModule module = I;
      return holdAttacks() || module != null && module.isEnabled() && module.autoScribe.busy();
   }

   public static boolean holdAttacks() {
      RiftQolModule module = I;
      return module != null && module.isEnabled() && module.antiShy.active() && AntiShy.shyNearby();
   }
}
