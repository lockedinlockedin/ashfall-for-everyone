package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.dungeon.m5.AutoM5;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;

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
public class AutoM5Module extends Module {
   public static AutoM5Module I;
   private final BooleanSetting autoMid = this.register(
      new BooleanSetting("Auto Mid", false).describe("Teleports you onto the middle pillar when the boss starts.")
   );
   private final BooleanSetting armorSwap = this.register(
      new BooleanSetting("Armor swap", true).describe("Opens the wardrobe and puts on the set with Ancient Storm's Chestplate in it.")
   );
   private final BooleanSetting buff = this.register(
      new BooleanSetting("Buff", false).describe("Pulls Ragnarock, a tuba, a power orb and Sword Of Bad Health into your hotbar.")
   );
   private final BooleanSetting autoAim = this.register(new BooleanSetting("Auto aim", false).describe("Aims at Livid for you."));
   private final BooleanSetting autoKill = this.register(
      new BooleanSetting("Auto kill", false).describe("Attacks the real Livid once it can be hit. Only works with Auto aim on.")
   );
   private final NumberSetting aimSmoothing = this.register(
      new NumberSetting("Smoothing", 0.3, 0.01, 1.0, 0.01).describe("How gently the aim moves onto Livid. Lower is smoother and slower.")
   );
   private final BooleanSetting aimAtHead = this.register(
      new BooleanSetting("Aim at head", false).describe("Aims at the head instead of the middle of the body.")
   );

   public AutoM5Module() {
      super("Auto M5", "Automates some tasks in M5 boss: mid, buffs, aim and kill", Category.DUNGEONS, -1);
      I = this;
      this.aimSmoothing.visibleWhen(this::aimRowsVisible).revealedBy(this.autoAim);
      this.aimAtHead.visibleWhen(this::aimRowsVisible).revealedBy(this.autoAim);
      this.autoMid.onChange(() -> whenSwitchedOff(this.autoMid, AutoM5::resetAutoMid));
      this.armorSwap.onChange(() -> whenSwitchedOff(this.armorSwap, AutoM5::resetAutoBuff));
      this.buff.onChange(() -> whenSwitchedOff(this.buff, AutoM5::resetAutoBuff));
      this.autoAim.onChange(() -> whenSwitchedOff(this.autoAim, AutoM5::resetAim));
   }

   private static void whenSwitchedOff(BooleanSetting row, Runnable reset) {
      Minecraft minecraft = Minecraft.getInstance();
      if (!row.get() && minecraft != null && minecraft.player != null) {
         reset.run();
      }
   }

   private boolean aimRowsVisible() {
      return this.autoAim.get() || this.autoKill.get();
   }

   public static boolean on() {
      return I != null && I.isEnabled();
   }

   public static boolean autoMidOn() {
      return on() && I.autoMid.get();
   }

   public static boolean armorSwap() {
      return I != null && I.armorSwap.get();
   }

   public static boolean buff() {
      return I != null && I.buff.get();
   }

   public static boolean autoAim() {
      return I != null && I.autoAim.get();
   }

   public static boolean autoAimOn() {
      return on() && I.autoAim.get();
   }

   public static boolean autoKill() {
      return I != null && I.autoKill.get();
   }

   public static double aimSmoothing() {
      return I == null ? 0.3 : I.aimSmoothing.get();
   }

   public static boolean aimAtHead() {
      return I != null && I.aimAtHead.get();
   }

   @Override
   protected void onDisable() {
      AutoM5.reset();
   }
}
