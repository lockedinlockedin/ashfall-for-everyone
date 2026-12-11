package com.notmeower.client.impl.modules.dungeons.leaps;

import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.dungeon.api.DungeonPhase;
import com.notmeower.client.impl.dungeon.api.P3Sections;
import com.notmeower.client.impl.dungeon.api.P3Sections$Section;
import com.notmeower.client.impl.dungeon.api.PhaseTracker;
import com.notmeower.client.impl.modules.dungeons.leaps.FastLeap.1;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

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
public class FastLeap extends SubModule {
   private static final long CLICK_GAP_MS = 500L;
   private final BooleanSetting ee2 = this.register(
      new BooleanSetting("EE2", false).describe("Left clicking your leap in the first terminals section leaps to this class.")
   );
   private final ModeSetting ee2Class = this.register(
      new ModeSetting("EE2 Class", "Archer", AutoLeap.CLASSES).describe("Who you leap to from the first section.")
   );
   private final BooleanSetting ee3 = this.register(
      new BooleanSetting("EE3", false).describe("Left clicking your leap in the second terminals section leaps to this class.")
   );
   private final ModeSetting ee3Class = this.register(
      new ModeSetting("EE3 Class", "Archer", AutoLeap.CLASSES).describe("Who you leap to from the second section.")
   );
   private final BooleanSetting outCore = this.register(
      new BooleanSetting("Out Core", false).describe("Left clicking your leap in the third terminals section leaps to this class.")
   );
   private final ModeSetting outCoreClass = this.register(
      new ModeSetting("Out Core Class", "Archer", AutoLeap.CLASSES).describe("Who you leap to from the third section.")
   );
   private final BooleanSetting inCore = this.register(
      new BooleanSetting("In Core", false).describe("Left clicking your leap in the fourth terminals section leaps to this class.")
   );
   private final ModeSetting inCoreClass = this.register(
      new ModeSetting("In Core Class", "Archer", AutoLeap.CLASSES).describe("Who you leap to from the fourth section.")
   );
   private long lastClickMs;

   public FastLeap() {
      super("Fast Leap", true);
      this.show(this.ee2Class, this.ee2::get);
      this.show(this.ee3Class, this.ee3::get);
      this.show(this.outCoreClass, this.outCore::get);
      this.show(this.inCoreClass, this.inCore::get);
   }

   public boolean leap() {
      if (this.active() && LeapsModule.I != null) {
         LeapTarget target = this.target();
         return target != null && LeapsModule.I.request(target, "fast leap in " + section());
      } else {
         return false;
      }
   }

   public static LeapTarget sectionTarget() {
      return LeapsModule.I == null ? null : LeapsModule.I.fast.target();
   }

   public static String sectionName() {
      P3Sections$Section section = section();
      return section == null ? "none" : section.name();
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   LeapTarget target() {
      if (PhaseTracker.current() != DungeonPhase.TERMINALS) {
         return null;
      } else {
         P3Sections$Section section = section();
         if (section == null) {
            return null;
         } else {
            return switch (1.$SwitchMap$com$notmeower$client$impl$dungeon$api$P3Sections$Section[section.ordinal()]) {
               case 1 -> this.ee2.get() ? LeapTarget.named(this.ee2Class.get()) : null;
               case 2 -> this.ee3.get() ? LeapTarget.named(this.ee3Class.get()) : null;
               case 3 -> this.outCore.get() ? LeapTarget.named(this.outCoreClass.get()) : null;
               case 4 -> this.inCore.get() ? LeapTarget.named(this.inCoreClass.get()) : null;
               default -> throw new MatchException(null, null);
            };
         }
      }
   }

   private static P3Sections$Section section() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft == null ? null : minecraft.player;
      if (self == null) {
         return P3Sections.current();
      } else {
         P3Sections$Section here = sectionAt(self.getX(), self.getZ());
         if (here != null) {
            return here;
         } else {
            return inCore(self.getX(), self.getZ()) ? null : P3Sections.current();
         }
      }
   }

   static P3Sections$Section sectionAt(double x, double z) {
      if (x >= 89.0 && x <= 113.0 && z >= 30.0 && z <= 122.0) {
         return P3Sections$Section.S1;
      } else if (x >= 19.0 && x <= 111.0 && z >= 121.0 && z <= 145.0) {
         return P3Sections$Section.S2;
      } else if (x >= -6.0 && x <= 19.0 && z >= 51.0 && z <= 143.0) {
         return P3Sections$Section.S3;
      } else {
         return x >= -2.0 && x <= 90.0 && z >= 27.0 && z <= 51.0 ? P3Sections$Section.S4 : null;
      }
   }

   static boolean inCore(double x, double z) {
      return x >= 41.0 && x <= 68.0 && z >= 59.0 && z <= 117.0;
   }

   public static boolean takesAttack() {
      FastLeap self = LeapsModule.I == null ? null : LeapsModule.I.fast;
      if (self != null && self.armed()) {
         long now = System.currentTimeMillis();
         if (now - self.lastClickMs < 500L) {
            return true;
         } else {
            self.lastClickMs = now;
            if (!LeapsModule.I.busy() && self.leap()) {
               Debug.chat("leaps", "leap clicked");
            }

            return true;
         }
      } else {
         return false;
      }
   }

   public static boolean swallowsHeldAttack() {
      FastLeap self = LeapsModule.I == null ? null : LeapsModule.I.fast;
      return self != null && self.armed();
   }

   public static boolean swallowsUse() {
      FastLeap self = LeapsModule.I == null ? null : LeapsModule.I.fast;
      if (self != null && self.armed()) {
         long now = System.currentTimeMillis();
         if (now - self.lastClickMs < 500L) {
            return true;
         } else {
            self.lastClickMs = now;
            LeapsModule.I.noteOwnUse();
            return false;
         }
      } else {
         return false;
      }
   }

   private boolean armed() {
      if (this.active() && this.target() != null) {
         LocalPlayer self = Minecraft.getInstance().player;
         return self != null && LeapsModule.holdingLeap(self);
      } else {
         return false;
      }
   }
}
