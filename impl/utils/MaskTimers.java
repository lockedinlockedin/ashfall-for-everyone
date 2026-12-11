package com.notmeower.client.impl.utils;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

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
public final class MaskTimers {
   private static final Pattern LEGACY = Pattern.compile("(?i)§[0-9A-FK-OR]");
   private static final float TICK_MS = 50.0F;
   private static final Pattern PET_AUTO = Pattern.compile("§cAutopet §eequipped your §7\\[Lvl .*] (?<pet>.*)§e! §a§lVIEW RULE");
   private static final Pattern PET_SUMMON = Pattern.compile("§aYou summoned your (?<pet>.*)§a!");
   private static final Pattern PET_DESPAWN = Pattern.compile("§aYou despawned your .*§a!");
   private static long lastTickMs = System.currentTimeMillis();
   private static String activePet = "";
   private static ItemStack lastHelmet;
   private static String lastHelmetId = "";

   private MaskTimers() {
   }

   public static void tick() {
      lastTickMs = System.currentTimeMillis();

      for (MaskTimers.Mask mask : MaskTimers.Mask.values()) {
         if (mask.invulnLeft > 0) {
            mask.invulnLeft--;
         }

         if (mask.cdLeft > 0) {
            mask.cdLeft--;
            mask.notifiedReady = false;
         }
      }
   }

   public static MaskTimers.Mask match(String plain) {
      if (plain != null && !plain.isEmpty()) {
         for (MaskTimers.Mask mask : MaskTimers.Mask.values()) {
            if (mask.proc.matcher(plain).matches()) {
               return mask;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   public static String strip(String formatted) {
      return formatted == null ? "" : LEGACY.matcher(formatted).replaceAll("");
   }

   public static void proc(MaskTimers.Mask mask, boolean withInvulnerability) {
      mask.cdLeft = mask.cooldownTicks;
      if (withInvulnerability) {
         mask.invulnLeft = mask.invulnTicks;
      }
   }

   public static boolean pet(String formatted) {
      if (formatted == null || formatted.isEmpty()) {
         return false;
      } else if (PET_DESPAWN.matcher(formatted).find()) {
         activePet = "";
         return true;
      } else {
         Matcher summon = PET_SUMMON.matcher(formatted);
         if (summon.find()) {
            activePet = summon.group("pet");
            return true;
         } else {
            Matcher auto = PET_AUTO.matcher(formatted);
            if (auto.find()) {
               activePet = auto.group("pet");
               return true;
            } else {
               return false;
            }
         }
      }
   }

   public static String activePet() {
      return strip(activePet);
   }

   public static void refreshWorn() {
      LocalPlayer player = Minecraft.getInstance().player;
      ItemStack helmetStack = player == null ? ItemStack.EMPTY : player.getItemBySlot(EquipmentSlot.HEAD);
      if (helmetStack != lastHelmet) {
         lastHelmet = helmetStack;
         lastHelmetId = ItemTags.skyblockId(helmetStack);
      }

      String helmet = lastHelmetId;
      String pet = activePet();

      for (MaskTimers.Mask mask : MaskTimers.Mask.values()) {
         mask.worn = mask.skyblockId == null ? pet.contains(mask.displayName) : helmet.contains(mask.skyblockId);
      }
   }

   public static void reset() {
      for (MaskTimers.Mask mask : MaskTimers.Mask.values()) {
         mask.reset();
      }

      activePet = "";
      lastHelmet = null;
      lastHelmetId = "";
      lastTickMs = System.currentTimeMillis();
   }

   public static float partial() {
      float elapsed = (float)(System.currentTimeMillis() - lastTickMs) / 50.0F;
      return Math.max(0.0F, Math.min(1.0F, elapsed));
   }

   public static float cooldownSeconds(MaskTimers.Mask mask) {
      return Math.max(0.0F, (mask.cdLeft - partial()) / 20.0F);
   }

   public static float invulnSeconds(MaskTimers.Mask mask) {
      return Math.max(0.0F, (mask.invulnLeft - partial()) / 20.0F);
   }

   public static float recovery(MaskTimers.Mask mask) {
      return mask.cdLeft <= 0 ? 1.0F : 1.0F - (mask.cdLeft - partial()) / mask.cooldownTicks;
   }

   public static MaskTimers.Mask invulnLeader() {
      MaskTimers.Mask best = null;

      for (MaskTimers.Mask mask : MaskTimers.Mask.values()) {
         if (mask.invulnLeft > 0 && (best == null || mask.invulnLeft > best.invulnLeft)) {
            best = mask;
         }
      }

      return best;
   }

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
   public static enum Mask {
      BONZO("Bonzo", "Mask", ChatFormatting.BLUE, 3600, 60, Pattern.compile("Your (?:.+ )?Bonzo's Mask saved your life!"), "BONZO_MASK"),
      SPIRIT("Spirit", "Mask", ChatFormatting.WHITE, 600, 60, Pattern.compile("Second Wind Activated! Your Spirit Mask saved your life!"), "SPIRIT_MASK"),
      PHOENIX("Phoenix", "Pet", ChatFormatting.RED, 1200, 80, Pattern.compile("Your Phoenix Pet saved you from certain death!"), null);

      private final String displayName;
      private final String suffix;
      private final int colour;
      private final int cooldownTicks;
      private final int invulnTicks;
      private final Pattern proc;
      private final String skyblockId;
      private int cdLeft;
      private int invulnLeft;
      private boolean worn;
      private boolean notifiedReady = true;

      private Mask(String displayName, String suffix, ChatFormatting colour, int cooldownTicks, int invulnTicks, Pattern proc, String skyblockId) {
         this.displayName = displayName;
         this.suffix = suffix;
         this.colour = 0xFF000000 | colour.getColor();
         this.cooldownTicks = cooldownTicks;
         this.invulnTicks = invulnTicks;
         this.proc = proc;
         this.skyblockId = skyblockId;
      }

      public String label() {
         return this.displayName + " " + this.suffix;
      }

      public String displayName() {
         return this.displayName;
      }

      public int colour() {
         return this.colour;
      }

      public int cooldownTicks() {
         return this.cooldownTicks;
      }

      public int invulnTicks() {
         return this.invulnTicks;
      }

      public int cooldownLeft() {
         return this.cdLeft;
      }

      public int invulnLeft() {
         return this.invulnLeft;
      }

      public boolean worn() {
         return this.worn;
      }

      public boolean consumeReady() {
         if (this.cdLeft <= 0 && !this.notifiedReady) {
            this.notifiedReady = true;
            return true;
         } else {
            return false;
         }
      }

      void reset() {
         this.cdLeft = 0;
         this.invulnLeft = 0;
         this.worn = false;
         this.notifiedReady = true;
      }
   }
}
