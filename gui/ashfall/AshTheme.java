package com.notmeower.client.gui.ashfall;

import com.notmeower.client.impl.utils.Unlocks;
import com.notmeower.client.impl.utils.Unlocks$Unlock;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;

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
public enum AshTheme {
   ASH("Ash", "Neutral graphite", 592396, 1513756, 14277596, 9738396, 0.25F, AshTheme.ParticleStyle.FRAGMENT),
   FROST("Frost", "Cool blue-gray", 528405, 1385515, 10209240, 8431290, 0.38F, AshTheme.ParticleStyle.FLAKE),
   EMBER("Ember", "Restrained warmth", 1051143, 2825494, 13929044, 11366210, 0.4F, AshTheme.ParticleStyle.SPARK),
   AMETHYST("Amethyst", "Muted violet", 788752, 2169388, 10783696, 8745134, 0.42F, AshTheme.ParticleStyle.SHARD),
   VOID("Void", "Deep black-blue", 328967, 1119002, 9278373, 7370374, 0.34F, AshTheme.ParticleStyle.MOTE),
   VERDANT("Verdant", "Dark forest green", 462859, 1386524, 7912847, 6002543, 0.39F, AshTheme.ParticleStyle.SPORE),
   CRIMSON("Crimson", "Dark red cinders", 1115913, 3151388, 13591151, 11423323, 0.4F, AshTheme.ParticleStyle.CINDER),
   AURORA("Aurora", "Soft teal light", 462867, 1322030, 7522498, 5218717, 0.4F, AshTheme.ParticleStyle.STREAK),
   SKYTILS("Skytils", "1.8.9, in blue", 461842, 1188402, 7328744, 7645630, 0.36F, AshTheme.ParticleStyle.PIXEL),
   DOOM("Doom", "1993, in rust", 853509, 2822670, 14964026, 11690058, 0.42F, AshTheme.ParticleStyle.BLOOD);

   private final String label;
   private final String note;
   private final int deep;
   private final int mid;
   private final int accent;
   private final int borderTint;
   private final float borderAlpha;
   private final AshTheme.ParticleStyle particles;
   private static final AshTheme[] ALL = values();
   private static AshTheme[] shownCache;
   private static long shownMask;

   private AshTheme(String label, String note, int deep, int mid, int accent, int borderTint, float borderAlpha, AshTheme.ParticleStyle particles) {
      this.label = label;
      this.note = note;
      this.deep = deep;
      this.mid = mid;
      this.accent = accent;
      this.borderTint = borderTint;
      this.borderAlpha = borderAlpha;
      this.particles = particles;
   }

   public String label() {
      return this.label;
   }

   public String note() {
      return this.note;
   }

   public AshTheme.ParticleStyle particles() {
      return this.particles;
   }

   public int[] swatches() {
      return new int[]{opaque(this.deep), opaque(this.mid), opaque(this.accent)};
   }

   public int accent() {
      return opaque(this.accent);
   }

   public int accent(float alpha) {
      return alpha(this.accent, alpha);
   }

   public int onAccent() {
      return luminance(this.accent) > 0.55F ? -15395046 : -789001;
   }

   public int scrim() {
      return -1945959419;
   }

   public int panel() {
      return alpha(this.deep, 0.91F);
   }

   public int panelBorder() {
      return alpha(this.borderTint, this.borderAlpha);
   }

   public int glass() {
      return alpha(this.deep, 0.42F);
   }

   public int glassField() {
      return alpha(mix(this.deep, this.mid, 0.72F), 0.66F);
   }

   public int glassFieldHover() {
      return alpha(mix(this.deep, this.mid, 1.0F), 0.8F);
   }

   public int rail() {
      return alpha(this.deep, 0.95F);
   }

   public int railDivider() {
      return alpha(mix(this.mid, this.accent, 0.12F), 0.85F);
   }

   public int workTop() {
      return alpha(mix(this.mid, 16777215, 0.04F), 0.8F);
   }

   public int workBottom() {
      return alpha(this.deep, 0.9F);
   }

   public int row() {
      return alpha(mix(this.deep, this.mid, 0.62F), 0.91F);
   }

   public int rowHover() {
      return alpha(mix(this.deep, this.mid, 0.8F), 0.96F);
   }

   public int rowActive() {
      return alpha(mix(this.deep, this.mid, 0.9F), 0.98F);
   }

   public int rowBorder() {
      return opaque(mix(this.deep, this.mid, 1.35F));
   }

   public int rowBorderHover() {
      return opaque(mix(this.mid, 16777215, 0.14F));
   }

   public int rowBorderActive() {
      return opaque(mix(this.mid, 16777215, 0.28F));
   }

   public int drawer() {
      return alpha(mix(this.deep, this.mid, 0.3F), 0.985F);
   }

   public int drawerBorder() {
      return opaque(mix(this.mid, 16777215, 0.08F));
   }

   public int hairline() {
      return alpha(mix(this.mid, 16777215, 0.05F), 0.85F);
   }

   public int field() {
      return opaque(mix(this.deep, this.mid, 0.72F));
   }

   public int fieldHover() {
      return opaque(mix(this.deep, this.mid, 1.0F));
   }

   public int fieldBorder() {
      return opaque(mix(this.mid, 16777215, 0.1F));
   }

   public int fieldBorderActive() {
      return opaque(mix(this.mid, 16777215, 0.26F));
   }

   public int menu() {
      return opaque(mix(this.deep, this.mid, 1.15F));
   }

   public int menuBorder() {
      return opaque(mix(this.mid, 16777215, 0.16F));
   }

   public int menuRowHover() {
      return opaque(mix(this.mid, 16777215, 0.08F));
   }

   public int menuRowSelected() {
      return opaque(mix(this.mid, 16777215, 0.2F));
   }

   public int glider() {
      return alpha(16777215, 0.065F);
   }

   public int hoverWash() {
      return alpha(16777215, 0.035F);
   }

   public int track() {
      return opaque(mix(this.deep, this.mid, 0.95F));
   }

   public int trackBorder() {
      return opaque(mix(this.mid, 16777215, 0.12F));
   }

   public int knob() {
      return opaque(mix(this.mid, 16777215, 0.42F));
   }

   public int textBright() {
      return -1249553;
   }

   public int text() {
      return -1578775;
   }

   public int textLabel() {
      return -4078394;
   }

   public int textIdle() {
      return -8551800;
   }

   public int textHover() {
      return -2762792;
   }

   public int textMuted() {
      return -8749179;
   }

   public int textFaint() {
      return -10854555;
   }

   public int warn() {
      return -2075297;
   }

   private static int opaque(int rgb) {
      return 0xFF000000 | rgb & 16777215;
   }

   private static int alpha(int rgb, float a) {
      int value = Math.max(0, Math.min(255, Math.round(a * 255.0F)));
      return value << 24 | rgb & 16777215;
   }

   private static int mix(int from, int towards, float factor) {
      int r = channel(from >> 16 & 0xFF, towards >> 16 & 0xFF, factor);
      int g = channel(from >> 8 & 0xFF, towards >> 8 & 0xFF, factor);
      int b = channel(from & 0xFF, towards & 0xFF, factor);
      return r << 16 | g << 8 | b;
   }

   private static int channel(int from, int towards, float factor) {
      return Math.max(0, Math.min(255, Math.round(from + (towards - from) * factor)));
   }

   private static float luminance(int rgb) {
      return (0.2126F * (rgb >> 16 & 0xFF) + 0.7152F * (rgb >> 8 & 0xFF) + 0.0722F * (rgb & 0xFF)) / 255.0F;
   }

   public static int blend(int from, int to, float factor) {
      float f = Math.max(0.0F, Math.min(1.0F, factor));
      int a = channel(from >>> 24 & 0xFF, to >>> 24 & 0xFF, f);
      int r = channel(from >> 16 & 0xFF, to >> 16 & 0xFF, f);
      int g = channel(from >> 8 & 0xFF, to >> 8 & 0xFF, f);
      int b = channel(from & 0xFF, to & 0xFF, f);
      return a << 24 | r << 16 | g << 8 | b;
   }

   public static AshTheme byLabel(String name) {
      for (AshTheme theme : values()) {
         if (theme.label.equalsIgnoreCase(name)) {
            return theme;
         }
      }

      return ASH;
   }

   private Unlocks$Unlock gate() {
      return switch (this) {
         case SKYTILS -> Unlocks$Unlock.SKYTILS_THEME;
         case DOOM -> Unlocks$Unlock.DOOM_THEME;
         default -> null;
      };
   }

   public boolean unlocked() {
      Unlocks$Unlock gate = this.gate();
      return gate == null || Unlocks.has(gate);
   }

   public static AshTheme[] shown() {
      long mask = 0L;

      for (AshTheme theme : ALL) {
         if (theme.unlocked()) {
            mask |= 1L << theme.ordinal();
         }
      }

      AshTheme[] cached = shownCache;
      if (cached != null && mask == shownMask) {
         return cached;
      } else {
         AshTheme[] out = new AshTheme[Long.bitCount(mask)];
         int count = 0;

         for (AshTheme themex : ALL) {
            if ((mask & 1L << themex.ordinal()) != 0L) {
               out[count++] = themex;
            }
         }

         shownMask = mask;
         shownCache = out;
         return out;
      }
   }

   public static String[] labels() {
      AshTheme[] all = shown();
      String[] names = new String[all.length];

      for (int i = 0; i < all.length; i++) {
         names[i] = all[i].label;
      }

      return names;
   }

   public static String[] allLabels() {
      AshTheme[] all = values();
      String[] names = new String[all.length];

      for (int i = 0; i < all.length; i++) {
         names[i] = all[i].label;
      }

      return names;
   }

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
   public static enum ParticleStyle {
      FRAGMENT,
      FLAKE,
      SPARK,
      SHARD,
      MOTE,
      SPORE,
      CINDER,
      STREAK,
      PIXEL,
      BLOOD;
   }
}
