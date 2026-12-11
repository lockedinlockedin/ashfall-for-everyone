package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.gui.ashfall.EspPreview;
import com.notmeower.client.impl.events.Render2DEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.inventory.InvItemIcons;
import com.notmeower.client.impl.inventory.InvItemIcons.Icon;
import com.notmeower.client.impl.modules.housing.CheatDetectorModule;
import com.notmeower.client.impl.modules.misc.AntiBotModule;
import com.notmeower.client.impl.modules.partygames.MurderMysteryModule;
import com.notmeower.client.impl.modules.partygames.MurderMysteryModule.Mark;
import com.notmeower.client.impl.modules.render.PlayerEspModule.Boxed;
import com.notmeower.client.impl.modules.render.PlayerEspModule.Plan;
import com.notmeower.client.impl.modules.render.PlayerEspModule.Run;
import com.notmeower.client.impl.modules.render.PlayerEspModule.Tag;
import com.notmeower.client.impl.utils.EspStyle;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.ScoreboardUtils;
import com.notmeower.client.impl.utils.SkinHeads;
import com.notmeower.client.impl.utils.Teams;
import com.notmeower.client.impl.utils.TextHider;
import com.notmeower.client.render.bindings.Image;
import com.notmeower.client.render.bindings.SkijaFont;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.ChamsMaterials;
import com.notmeower.client.render.threed.EntityMarks;
import com.notmeower.client.render.threed.EntityMarks$Look;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$Bounds;
import com.notmeower.client.render.threed.WorldRender$View;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringDecomposer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;

public class PlayerEspModule extends Module {
   public static PlayerEspModule I;
   public static final String DEBUG = "chams";
   private static final int PLAIN = -1;
   private static final double BOX_LIFT = 0.1;
   private static final int MAX_GLASS_TAGS = 6;
   private static final double FULL_SIZE_RANGE = 10.0;
   private static final float MIN_SCALE = 0.45F;
   private static final int DIM = -5197640;
   private static boolean equipmentRegistered;
   private final BooleanSetting box = this.register(new BooleanSetting("Box", false).movedFrom("ESP", "Players").describe("Draws a box around each player."));
   private final EspStyle style = new EspStyle("3D", 25.0, 1.5, 14.0).under(this.box).withoutLabels().withoutHighlightFill().withoutChamsTint();
   private final NumberSetting glowThickness = new NumberSetting("Highlight outline width", 2.0, 0.0, 6.0, 1.0)
      .alias("Highlight thickness")
      .describe("How wide every highlight outline in the client is. 2 is the normal Minecraft width.");
   private final ModeSetting chamsStyle = new ModeSetting("Chams style", "Default", ChamsMaterials.NAMES)
      .describe("How players look through walls and in sight: their own skin, or a coloured material.");
   private final RgbSetting flatColour = new RgbSetting("Flat colour", -10835457).describe("The one colour Flat chams draw players in.");
   private final RgbSetting glowBody = new RgbSetting("Glow body colour", -14998989).describe("The colour of the body under the glow.");
   private final RgbSetting glowEdge = new RgbSetting("Glow edge colour", -11024385).describe("The colour the glow burns in round the player's edges.");
   private final RgbSetting chromeTint = new RgbSetting("Chrome tint", -1).describe("The colour the chrome mirror is tinted.");
   private final RgbSetting ghostColour = new RgbSetting("Ghost colour", -4660993).describe("The colour of the see-through ghost.");
   private final RgbSetting plasmaColour = new RgbSetting("Plasma colour", -5226241).describe("The first of the two colours the plasma swirls between.");
   private final RgbSetting plasmaSecond = new RgbSetting("Plasma second colour", -13573889)
      .describe("The second of the two colours the plasma swirls between.");
   private final RgbSetting iridescentTint = new RgbSetting("Iridescent tint", -1).describe("The colour mixed into the shifting rainbow.");
   private final ModeSetting highlightStyle = new ModeSetting("Highlight style", "Static", "Static", "Small glow", "Big glow")
      .describe("Static is a plain outline. Small glow and Big glow add a soft halo around it.");
   private final RgbSetting glowColor = new RgbSetting("Highlight colour", -6595338)
      .alias("Custom outline colour")
      .describe("The colour of the highlight outline around each player.");
   private final RgbSetting haloColour = new RgbSetting("Highlight glow colour", -11024385)
      .alias("Custom halo colour")
      .describe("The colour of the soft glow around the outline, with Small glow or Big glow.");
   private final ModeSetting tint;
   private final RgbSetting custom;
   private final RgbSetting plainColor;
   private final BooleanSetting nametag;
   private final ModeSetting tagStyle;
   private final BooleanSetting tagAccent;
   private final ModeSetting tagPosition;
   private final BooleanSetting hideVanillaNames;
   private final ModeSetting tagFont;
   private final NumberSetting tagSize;
   private final BooleanSetting tagShrink;
   private final ModeSetting tagColorMode;
   private final RgbSetting tagColor;
   private final RgbSetting tagBackground;
   private final NumberSetting tagRadius;
   private final NumberSetting tagPadding;
   private final NumberSetting tagGap;
   private final RgbSetting tagGlassBorder;
   private final BooleanSetting tagShadow;
   private final RgbSetting tagShadowColor;
   private final RgbSetting tagOutlineColor;
   private final BooleanSetting tagHead;
   private final BooleanSetting tagLevel;
   private final BooleanSetting tagDistance;
   private final ModeSetting tagHealthText;
   private final RgbSetting tagReadout;
   private final BooleanSetting healthBar;
   private final ModeSetting barSide;
   private final ModeSetting barStyle;
   private final NumberSetting barThickness;
   private final NumberSetting barLength;
   private final NumberSetting barGap;
   private final NumberSetting barRadius;
   private final NumberSetting barSegments;
   private final RgbSetting barTrack;
   private final BooleanSetting barBorder;
   private final RgbSetting barBorderColor;
   private final RgbSetting healthFull;
   private final RgbSetting healthEmpty;
   private final BooleanSetting barTrail;
   private final RgbSetting barTrailColor;
   private final BooleanSetting barSmooth;
   private final BooleanSetting equipment;
   private final ModeSetting gearShown;
   private final NumberSetting equipMin;
   private final NumberSetting equipMax;
   private final RgbSetting levelColor;
   private final ModeSetting gearSide;
   private final ModeSetting itemSide;
   private final NumberSetting armourScale;
   private final NumberSetting itemScale;
   private final StringSetting partOrder;
   private final NumberSetting range;
   private final BooleanSetting hideTeammates;
   private final BooleanSetting lineOfSight;
   private final BooleanSetting markedOnly;
   private final BooleanSetting alignDebug;
   private final Map<UUID, PlayerEspModule.Health> health;
   private long lastPruneNanos;
   private static final long PRUNE_INTERVAL_NANOS = 5000000000L;
   private static final long STALE_NANOS = 30000000000L;
   private static volatile Set<UUID> tagged = Set.of();
   private static volatile long taggedAt;
   private static final long TAGGED_TTL_NANOS = 250000000L;
   private final Map<Integer, Integer> nameColours;
   private final Map<Integer, Boolean> inSight;
   private int answersTick;
   private static final float[] PREVIEW_HEALTH = new float[]{1.0F, 0.72F, 0.45F, 0.86F};
   private static final long PREVIEW_STEP_NANOS = 1600000000L;
   private static final int PREVIEW_MAX_HEALTH = 20;
   private static final String[] PREVIEW_GEAR = new String[]{
      "minecraft:diamond_chestplate", "minecraft:diamond_leggings", "minecraft:diamond_boots", "minecraft:diamond_sword"
   };
   private final PlayerEspModule.Health previewHealth;
   private final float[] lastBar;
   private final float[] lastTag;
   public final ModeSetting previewMotion;
   public static final int PART_BOX = 0;
   public static final int PART_BAR = 1;
   public static final int PART_TAG = 2;
   public static final int PART_ARMOUR = 3;
   public static final int PART_ITEM = 4;
   private final float[][] previewParts;
   private static final String[] PART_NAMES = new String[]{"box", "bar", "tag", "armour", "item"};
   private static final int LEFT = 0;
   private static final int TOP = 1;
   private static final int RIGHT = 2;
   private static final int BOTTOM = 3;
   private static final float GEAR_GAP = 3.0F;
   private static final float ROW_GAP = 4.0F;
   private String orderRead;
   private int[] orderParsed;
   private static final float BAR_SPEED = 9.0F;
   private static final float TRAIL_DRAIN = 0.55F;
   private static final float MAX_DELTA = 0.25F;

   private int[] chamsColours() {
      String var1 = this.chamsStyle.get();

      return switch (var1) {
         case "Flat" -> new int[]{this.flatColour.argb(), this.flatColour.argb()};
         case "Glow" -> new int[]{this.glowBody.argb(), this.glowEdge.argb()};
         case "Chrome" -> new int[]{this.chromeTint.argb(), this.chromeTint.argb()};
         case "Ghost" -> new int[]{this.ghostColour.argb(), this.ghostColour.argb()};
         case "Plasma" -> new int[]{this.plasmaColour.argb(), this.plasmaSecond.argb()};
         case "Iridescent" -> new int[]{this.iridescentTint.argb(), this.iridescentTint.argb()};
         default -> new int[]{0, 0};
      };
   }

   public PlayerEspModule() {
      super("Player ESP", "Very customizable ESP for other players with different displayed info", Category.RENDER, -1, "Nametags", "ESP");

      for (Setting<?> row : this.style.settings()) {
         this.register(row);
         if (row == this.style.highlightSetting()) {
            this.register(this.glowColor);
            this.register(this.highlightStyle);
            this.register(this.haloColour);
            this.register(this.glowThickness);
         }

         if (row == this.style.chamsSetting()) {
            this.register(this.chamsStyle);
            this.register(this.flatColour);
            this.register(this.glowBody);
            this.register(this.glowEdge);
            this.register(this.chromeTint);
            this.register(this.ghostColour);
            this.register(this.plasmaColour);
            this.register(this.plasmaSecond);
            this.register(this.iridescentTint);
         }
      }

      this.tint = this.register(
         new ModeSetting("Box colour", "Rank", "Rank", "Custom")
            .alias("Box Colour")
            .describe("Rank colours each box by the player's rank. Custom uses the colour below.")
      );
      this.custom = this.register(new RgbSetting("Custom colour", -6595338).alias("Custom Colour").describe("The box colour when Box colour is set to Custom."));
      this.plainColor = this.register(
         new RgbSetting("Default name colour", -1).describe("The box colour for players with no rank colour, when Box colour is Rank.")
      );
      this.style.highlightSetting().alias("Glow");
      this.nametag = this.register(
         new BooleanSetting("Nametag", true).movedFrom("Nametags", "enabled").describe("Draws the client's own nametag over each player.")
      );
      this.tagStyle = this.register(
         new ModeSetting("Nametag style", "Card", "Clean", "Card", "Glass", "Outline", "Minimal")
            .movedFrom("ESP", "Nametag")
            .describe("How that tag is laid out.")
      );
      this.tagAccent = this.register(
         new BooleanSetting("Nametag bar", true).alias("Nametag accent bar").describe("The thin coloured bar along the bottom of a Card or Glass nametag.")
      );
      this.tagPosition = this.register(
         new ModeSetting("Nametag position", "Above", "Above", "Below").describe("Whether the tag sits over the player's head or under their feet.")
      );
      this.hideVanillaNames = this.register(
         new BooleanSetting("Hide vanilla nametag", true)
            .movedFrom("ESP", "Hide vanilla nametag")
            .describe("Hides Minecraft's own nametag so the two don't overlap.")
      );
      this.tagFont = this.register(
         new ModeSetting("Nametag font", "Bold", "Default", "Bold", "Roboto", "Barlow", "Open Sans", "Titillium")
            .movedFrom("ESP", "Nametag font")
            .describe("Which typeface the tag is drawn in.")
      );
      this.tagSize = this.register(new NumberSetting("Nametag size", 9.0, 5.0, 24.0, 0.5).movedFrom("Nametags", "Size").describe("How large the tag is."));
      this.tagShrink = this.register(
         new BooleanSetting("Shrink with distance", true)
            .movedFrom("Nametags", "Scale With Distance")
            .describe("Makes tags smaller the further away the player is.")
      );
      this.tagColorMode = this.register(
         new ModeSetting("Nametag colour", "Server", "Server", "Static", "Health", "Box", "Rainbow")
            .describe("Server keeps the name's own colours, like rank and level. The other modes replace them.")
      );
      this.tagColor = this.register(
         new RgbSetting("Nametag text colour", -1).movedFrom("ESP", "Nametag text colour").describe("The text colour, when the mode above is not Server.")
      );
      this.tagBackground = this.register(
         new RgbSetting("Nametag plate", -1307766764).movedFrom("Nametags", "Background").describe("The colour of the plate behind the tag.")
      );
      this.tagRadius = this.register(
         new NumberSetting("Nametag radius", 3.0, 0.0, 12.0, 0.5).movedFrom("ESP", "Nametag radius").describe("How rounded that plate's corners are.")
      );
      this.tagPadding = this.register(
         new NumberSetting("Nametag padding", 3.5, 0.0, 12.0, 0.5)
            .movedFrom("ESP", "Nametag padding")
            .describe("Space between the text and the edge of the plate.")
      );
      this.tagGap = this.register(
         new NumberSetting("Nametag gap", 4.0, 0.0, 24.0, 0.5).movedFrom("ESP", "Nametag gap").describe("How far above the player the tag floats.")
      );
      this.tagGlassBorder = this.register(new RgbSetting("Glass border colour", 788529151).describe("The thin border around a Glass tag."));
      this.tagShadow = this.register(new BooleanSetting("Nametag shadow", true).movedFrom("ESP", "Nametag shadow").describe("A soft edge around the tag."));
      this.tagShadowColor = this.register(new RgbSetting("Nametag shadow colour", -1610612736).describe("The soft shadow under Clean and Minimal tags."));
      this.tagOutlineColor = this.register(new RgbSetting("Nametag outline colour", -436207616).describe("The outline round the letters of an Outline tag."));
      this.tagHead = this.register(
         new BooleanSetting("Player head", true).movedFrom("Nametags", "Player Head").describe("The player's face beside their name.")
      );
      this.tagLevel = this.register(new BooleanSetting("Level in nametag", true).describe("Puts their SkyBlock level in the tag."));
      this.tagDistance = this.register(
         new BooleanSetting("Distance in nametag", false).movedFrom("ESP", "Distance in nametag").describe("Puts how far away they are in the tag.")
      );
      this.tagHealthText = this.register(
         new ModeSetting("Health text", "Off", "Off", "Number", "Percent", "Current / max")
            .movedFrom("ESP", "Health text")
            .describe("Whether their health is written in the tag, and in what form.")
      );
      this.tagReadout = this.register(new RgbSetting("Nametag readout colour", -5197640).describe("The colour of the distance and health text in the tag."));
      this.healthBar = this.register(new BooleanSetting("Health bar", false).describe("Draws a health bar beside each player."));
      this.barSide = this.register(
         new ModeSetting("Health bar side", "Left", "Left", "Right", "Top", "Bottom")
            .movedFrom("ESP", "Health bar")
            .describe("Which side of the player it sits on.")
      );
      this.barStyle = this.register(
         new ModeSetting("Health bar style", "Gradient", "Flat", "Gradient", "Segmented", "Glow")
            .movedFrom("ESP", "Health bar style")
            .describe("How the bar is drawn.")
      );
      this.barThickness = this.register(
         new NumberSetting("Health bar thickness", 3.5, 1.0, 12.0, 0.5).movedFrom("ESP", "Health bar thickness").describe("How thick the bar is.")
      );
      this.barLength = this.register(
         new NumberSetting("Health bar length", 100.0, 20.0, 100.0, 5.0, "%")
            .movedFrom("ESP", "Health bar length")
            .describe("How long the bar is, as a percent of the player's height.")
      );
      this.barGap = this.register(
         new NumberSetting("Health bar gap", 3.0, 0.0, 20.0, 0.5).movedFrom("ESP", "Health bar gap").describe("How far the bar sits from the player.")
      );
      this.barRadius = this.register(
         new NumberSetting("Health bar radius", 1.75, 0.0, 6.0, 0.25).movedFrom("ESP", "Health bar radius").describe("How rounded its ends are.")
      );
      this.barSegments = this.register(
         new NumberSetting("Health bar segments", 10.0, 2.0, 30.0, 1.0)
            .movedFrom("ESP", "Health bar segments")
            .describe("How many notches it is divided into.")
      );
      this.barTrack = this.register(
         new RgbSetting("Health bar track", -1307766764).movedFrom("ESP", "Health bar track").describe("The colour of the empty part of the bar.")
      );
      this.barBorder = this.register(new BooleanSetting("Health bar border", true).movedFrom("ESP", "Health bar border").describe("A line around the bar."));
      this.barBorderColor = this.register(
         new RgbSetting("Health bar border colour", 1493172224).movedFrom("ESP", "Health bar border colour").describe("The colour of that line.")
      );
      this.healthFull = this.register(
         new RgbSetting("Health full colour", -12853126).movedFrom("ESP", "Health full colour").describe("The bar's colour at full health.")
      );
      this.healthEmpty = this.register(
         new RgbSetting("Health empty colour", -1950403).movedFrom("ESP", "Health empty colour").describe("The bar's colour at low health.")
      );
      this.barTrail = this.register(
         new BooleanSetting("Damage trail", true).movedFrom("ESP", "Damage trail").describe("A trailing mark showing the health that was just lost.")
      );
      this.barTrailColor = this.register(
         new RgbSetting("Damage trail colour", -922746881).movedFrom("ESP", "Damage trail colour").describe("The colour of that mark.")
      );
      this.barSmooth = this.register(
         new BooleanSetting("Smooth health", true).movedFrom("ESP", "Smooth health").describe("Slides the bar to its new value instead of jumping.")
      );
      this.equipment = this.register(
         new BooleanSetting("Equipment", false).movedFrom("ESP", "Player equipment").describe("Draws what each player is wearing and holding.")
      );
      this.gearShown = this.register(
         new ModeSetting("Equipment shows", "Both", "Both", "Armour", "Held item")
            .describe("Whether the armour, the held item, or both are shown next to each player.")
      );
      this.equipMin = this.register(
         new NumberSetting("Equip min size", 12.0, 6.0, 40.0, 1.0).movedFrom("ESP", "Equip min size").describe("The smallest those icons are drawn.")
      );
      this.equipMax = this.register(
         new NumberSetting("Equip max size", 20.0, 8.0, 60.0, 1.0).movedFrom("ESP", "Equip max size").describe("The largest they are drawn.")
      );
      this.levelColor = this.register(
         new RgbSetting("Level colour", -10934).describe("The colour of the level number drawn with the equipment. The level only shows in Ravengard.")
      );
      this.gearSide = this.register(
         new ModeSetting("Armour side", "Right", "Left", "Right", "Top", "Bottom")
            .describe("Which side of the player their armour is shown on. Left and right stand it up, top and bottom lay it flat.")
      );
      this.itemSide = this.register(
         new ModeSetting("Held item side", "Right", "Left", "Right", "Top", "Bottom").describe("Which side of the player the item in their hand is shown on.")
      );
      this.armourScale = this.register(
         new NumberSetting("Armour size", 100.0, 40.0, 300.0, 5.0, "%").describe("How big the armour icons are, compared with their usual size.")
      );
      this.itemScale = this.register(
         new NumberSetting("Held item size", 100.0, 40.0, 300.0, 5.0, "%").describe("How big the held item's icon is, compared with its usual size.")
      );
      this.partOrder = this.register(
         new StringSetting("Part order", "bar,armour,item,tag")
            .describe("The order the health bar, armour, held item and nametag sit in where they share a side.")
      );
      this.partOrder.visibleWhen(() -> false);
      this.range = this.register(new NumberSetting("Range", 64.0, 8.0, 128.0, 1.0, "m").describe("How far away a player can be and still be drawn."));
      this.hideTeammates = this.register(
         new BooleanSetting("Hide teammates", true).movedFrom("ESP", "Hide teammates").describe("Doesn't draw players in your party.")
      );
      this.lineOfSight = this.register(
         new BooleanSetting("Line of sight only", false)
            .movedFrom("ESP", "Line of sight only")
            .describe("Boxes and tags only for players you can actually see.")
      );
      this.markedOnly = this.register(
         new BooleanSetting("Marked players only", false).describe("Only players a game module has picked out, such as the murderer and the detective.")
      );
      this.alignDebug = this.register(
         new BooleanSetting("Alignment debug", false).devOnly().describe("Shows where the nearest player's box is placed, with the raw numbers.")
      );
      this.health = new HashMap();
      this.nameColours = new HashMap();
      this.inSight = new HashMap();
      this.answersTick = Integer.MIN_VALUE;
      this.previewHealth = new PlayerEspModule.Health();
      this.lastBar = new float[4];
      this.lastTag = new float[4];
      this.previewMotion = this.register(
         new ModeSetting("Preview motion", "Static", "Static", "Rotating", "Moving")
            .describe("How the player in the menu's preview moves: standing still, turning, or walking around.")
      );
      this.previewMotion.visibleWhen(() -> false);
      this.previewParts = new float[5][];
      this.orderRead = "";
      this.orderParsed = new int[]{1, 3, 4, 2};
      I = this;
      this.wireVisibility();
      EntityMarks.register(this::look);
      if (!equipmentRegistered) {
         equipmentRegistered = true;
         EspPreview.register();
         HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("ashfall", "esp_equipment"), (graphics, deltaTracker) -> {
            if (I != null) {
               I.renderEquipment(graphics);
            }
         });
      }
   }

   private void wireVisibility() {
      this.tint.visibleWhen(this.box::get).revealedBy(this.box);
      this.custom.visibleWhen(() -> this.box.get() && this.tint.is("Custom")).revealedBy(this.tint);
      this.plainColor.visibleWhen(() -> this.box.get() && this.tint.is("Rank")).revealedBy(this.tint);
      this.glowColor.visibleWhen(() -> this.style.highlightSetting().get()).revealedBy(this.style.highlightSetting());
      this.glowThickness.visibleWhen(() -> this.style.highlightSetting().get()).revealedBy(this.style.highlightSetting());
      this.glowThickness.onChange(() -> EntityMarks.outlineRadius = (float)this.glowThickness.get());
      this.highlightStyle.visibleWhen(() -> this.style.highlightSetting().get()).revealedBy(this.style.highlightSetting());
      this.highlightStyle.onChange(() -> EntityMarks.outlineStyle = this.highlightStyle.is("Big glow") ? 2 : (this.highlightStyle.is("Small glow") ? 1 : 0));
      BooleanSupplier glowing = () -> this.style.highlightSetting().get() && !this.highlightStyle.is("Static");
      this.haloColour.visibleWhen(glowing).revealedBy(this.style.highlightSetting());
      this.haloColour.onChange(() -> EntityMarks.glowColour = 0xFF000000 | this.haloColour.argb());
      BooleanSupplier tagOn = this.nametag::get;
      BooleanSupplier plate = () -> this.nametag.get() && (this.tagStyle.is("Card") || this.tagStyle.is("Glass"));
      this.tagStyle.visibleWhen(tagOn).revealedBy(this.nametag);
      this.tagPosition.visibleWhen(() -> false);
      this.hideVanillaNames.visibleWhen(tagOn).revealedBy(this.nametag);
      this.tagFont.visibleWhen(tagOn).revealedBy(this.nametag);
      this.tagSize.visibleWhen(tagOn).revealedBy(this.nametag);
      this.tagShrink.visibleWhen(tagOn).revealedBy(this.nametag);
      this.tagColorMode.visibleWhen(tagOn).revealedBy(this.nametag);
      this.tagColor.visibleWhen(() -> this.nametag.get() && this.tagColorMode.is("Static")).revealedBy(this.tagColorMode);
      this.tagBackground.visibleWhen(plate).revealedBy(this.tagStyle);
      this.tagRadius.visibleWhen(plate).revealedBy(this.tagStyle);
      this.tagPadding.visibleWhen(plate).revealedBy(this.tagStyle);
      this.tagAccent.visibleWhen(plate).revealedBy(this.nametag);
      BooleanSupplier chamsOn = this.style.chamsSetting()::get;
      this.chamsStyle.visibleWhen(chamsOn).revealedBy(this.style.chamsSetting());
      this.flatColour.visibleWhen(() -> chamsOn.getAsBoolean() && this.chamsStyle.is("Flat")).revealedBy(this.chamsStyle);
      this.glowBody.visibleWhen(() -> chamsOn.getAsBoolean() && this.chamsStyle.is("Glow")).revealedBy(this.chamsStyle);
      this.glowEdge.visibleWhen(() -> chamsOn.getAsBoolean() && this.chamsStyle.is("Glow")).revealedBy(this.chamsStyle);
      this.chromeTint.visibleWhen(() -> chamsOn.getAsBoolean() && this.chamsStyle.is("Chrome")).revealedBy(this.chamsStyle);
      this.ghostColour.visibleWhen(() -> chamsOn.getAsBoolean() && this.chamsStyle.is("Ghost")).revealedBy(this.chamsStyle);
      this.plasmaColour.visibleWhen(() -> chamsOn.getAsBoolean() && this.chamsStyle.is("Plasma")).revealedBy(this.chamsStyle);
      this.plasmaSecond.visibleWhen(() -> chamsOn.getAsBoolean() && this.chamsStyle.is("Plasma")).revealedBy(this.chamsStyle);
      this.iridescentTint.visibleWhen(() -> chamsOn.getAsBoolean() && this.chamsStyle.is("Iridescent")).revealedBy(this.chamsStyle);
      this.tagShadow.visibleWhen(() -> this.nametag.get() && (this.tagStyle.is("Clean") || this.tagStyle.is("Minimal"))).revealedBy(this.tagStyle);
      this.tagShadowColor
         .visibleWhen(() -> this.nametag.get() && this.tagShadow.get() && (this.tagStyle.is("Clean") || this.tagStyle.is("Minimal")))
         .revealedBy(this.tagShadow);
      this.tagOutlineColor.visibleWhen(() -> this.nametag.get() && this.tagStyle.is("Outline")).revealedBy(this.tagStyle);
      this.tagGlassBorder.visibleWhen(() -> this.nametag.get() && this.tagStyle.is("Glass")).revealedBy(this.tagStyle);
      this.tagReadout.visibleWhen(() -> this.nametag.get() && (this.tagDistance.get() || !this.tagHealthText.is("Off"))).revealedBy(this.nametag);
      this.tagGap.visibleWhen(tagOn).revealedBy(this.nametag);
      this.tagHead.visibleWhen(tagOn).revealedBy(this.nametag);
      this.tagLevel.visibleWhen(tagOn).revealedBy(this.nametag);
      this.tagDistance.visibleWhen(tagOn).revealedBy(this.nametag);
      this.tagHealthText.visibleWhen(tagOn).revealedBy(this.nametag);
      BooleanSupplier barOn = this.healthBar::get;
      this.barSide.visibleWhen(() -> false);
      this.barStyle.visibleWhen(barOn).revealedBy(this.healthBar);
      this.barThickness.visibleWhen(barOn).revealedBy(this.healthBar);
      this.barLength.visibleWhen(barOn).revealedBy(this.healthBar);
      this.barGap.visibleWhen(barOn).revealedBy(this.healthBar);
      this.barRadius.visibleWhen(barOn).revealedBy(this.healthBar);
      this.barSegments.visibleWhen(() -> this.healthBar.get() && this.barStyle.is("Segmented")).revealedBy(this.barStyle);
      this.barTrack.visibleWhen(barOn).revealedBy(this.healthBar);
      this.barBorder.visibleWhen(barOn).revealedBy(this.healthBar);
      this.barBorderColor.visibleWhen(() -> this.healthBar.get() && this.barBorder.get()).revealedBy(this.barBorder);
      this.healthFull.visibleWhen(barOn).revealedBy(this.healthBar);
      this.healthEmpty.visibleWhen(barOn).revealedBy(this.healthBar);
      this.barTrail.visibleWhen(barOn).revealedBy(this.healthBar);
      this.barTrailColor.visibleWhen(() -> this.healthBar.get() && this.barTrail.get()).revealedBy(this.barTrail);
      this.barSmooth.visibleWhen(barOn).revealedBy(this.healthBar);
      this.equipMin.visibleWhen(this.equipment::get).revealedBy(this.equipment);
      this.equipMax.visibleWhen(this.equipment::get).revealedBy(this.equipment);
      this.levelColor.visibleWhen(this.equipment::get).revealedBy(this.equipment);
      this.gearSide.visibleWhen(() -> false);
      this.itemSide.visibleWhen(() -> false);
      this.armourScale.visibleWhen(() -> false);
      this.itemScale.visibleWhen(() -> false);
      this.gearShown.visibleWhen(this.equipment::get).revealedBy(this.equipment);
   }

   @Override
   protected void onDisable() {
      this.health.clear();
      tagged = Set.of();
   }

   public static boolean hidesName(UUID id) {
      Set<UUID> current = tagged;
      return !current.isEmpty() && System.nanoTime() - taggedAt <= 250000000L ? current.contains(id) : false;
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
   private EntityMarks$Look look(Entity entity) {
      if (this.isEnabled() && entity instanceof Player player) {
         LocalPlayer self = Minecraft.getInstance().player;
         if (self != null && player != self && this.wanted(self, player)) {
            Mark mark = MurderMysteryModule.mark(player);
            EntityMarks$Look look = this.lookFor(this.colourFor(player, mark), mark);
            Debug.state("chams", "body", look != null && look.chams() ? "through" : "left alone");
            return look;
         } else {
            return null;
         }
      } else {
         return null;
      }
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
   private EntityMarks$Look lookFor(int boxArgb, Mark mark) {
      EntityMarks$Look look = this.style.look(boxArgb, mark == null ? 0 : mark.argb());
      if (look != null) {
         int glow = this.glowColor.argb();
         int tintArgb = mark != null ? mark.argb() : 0;
         if (look.chams()) {
            int[] colours = this.chamsColours();
            look = new EntityMarks$Look(
               glow, look.highlight(), look.highlightFill(), true, tintArgb, ChamsMaterials.of(this.chamsStyle.get()), colours[0], colours[1]
            );
         } else {
            look = new EntityMarks$Look(glow, look.highlight(), look.highlightFill(), false, tintArgb);
         }
      }

      return look;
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
   private boolean wanted(LocalPlayer self, Player player) {
      double reach = this.range.get();
      if (self.distanceToSqr(player) > reach * reach) {
         return false;
      } else if (AntiBotModule.isBot(player)) {
         return false;
      } else {
         return this.hideTeammates.get() && AntiBotModule.isTeammate(player) ? false : !this.markedOnly.get() || MurderMysteryModule.mark(player) != null;
      }
   }

   private int colourFor(Player player, Mark mark) {
      int flagged = CheatDetectorModule.flagColour(player);
      if (flagged != 0) {
         return flagged;
      } else if (mark != null) {
         return mark.argb();
      } else if (this.tint.is("Custom")) {
         return this.custom.argb();
      } else {
         int named = this.nameColour(player);
         return named >= 0 ? 0xFF000000 | named : this.plainColor.argb();
      }
   }

   private void freshAnswers() {
      LocalPlayer self = Minecraft.getInstance().player;
      int tick = self == null ? Integer.MIN_VALUE : self.tickCount;
      if (tick != this.answersTick) {
         this.answersTick = tick;
         this.nameColours.clear();
         this.inSight.clear();
      }
   }

   private int nameColour(Player player) {
      this.freshAnswers();
      Integer known = (Integer)this.nameColours.get(player.getId());
      if (known != null) {
         return known;
      } else {
         int colour = Teams.nameColour(player);
         this.nameColours.put(player.getId(), colour);
         return colour;
      }
   }

   private boolean seen(LocalPlayer self, Player player) {
      this.freshAnswers();
      Boolean known = (Boolean)this.inSight.get(player.getId());
      if (known != null) {
         return known;
      } else {
         boolean seen = self.hasLineOfSight(player);
         this.inSight.put(player.getId(), seen);
         return seen;
      }
   }

   @EventHandler
   private void onWorldOverlay(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      if (level != null && self != null && Screens.worldOverlaysVisible() && !minecraft.options.hideGui) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            boolean drawBox = this.box.get();
            boolean drawTracer = this.style.tracersOn();
            if (drawBox || drawTracer || this.alignDebug.get()) {
               this.style.ring(view);
               double reach = Math.max(1.0, this.range.get());
               float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
               List<Boxed> drawn = this.collect(level, self, partialTick);

               for (int i = 0; i < drawn.size(); i++) {
                  Boxed boxed = (Boxed)drawn.get(i);
                  Mark mark = MurderMysteryModule.mark(boxed.player());
                  int colour = this.colourFor(boxed.player(), mark);
                  double fraction = boxed.dist() / reach;
                  if (this.style.draw(view, boxed.box(), colour, this.style.lineWidth(), fraction) != null) {
                     if (this.alignDebug.get() && i == drawn.size() - 1) {
                        this.drawAlignmentProbe(view, boxed);
                     }

                     this.style.tracer(view, boxed.box().getCenter(), colour, fraction);
                  }
               }
            }
         }
      }
   }

   @EventHandler
   private void onRender2D(Render2DEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      if (level != null && self != null) {
         tagged = Set.of();
         taggedAt = System.nanoTime();
         if (Screens.worldOverlaysVisible() && !minecraft.options.hideGui) {
            boolean drawTag = this.nametag.get();
            boolean drawBar = this.healthBar.get();
            if (drawTag || drawBar) {
               WorldRender$View view = WorldRender.camera();
               if (view != null) {
                  float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
                  List<Boxed> drawn = this.collect(level, self, partialTick);
                  Set<UUID> tagging = new HashSet();

                  for (int i = 0; i < drawn.size(); i++) {
                     Boxed boxed = (Boxed)drawn.get(i);
                     Mark mark = MurderMysteryModule.mark(boxed.player());
                     int colour = this.colourFor(boxed.player(), mark);
                     WorldRender$Bounds bounds = this.style.bounds(view, boxed.box());
                     if (bounds != null && this.drawPlayerOverlay(level, boxed.player(), bounds, boxed.dist(), colour, mark, i >= drawn.size() - 6)) {
                        tagging.add(boxed.player().getUUID());
                     }
                  }

                  tagged = tagging;
                  taggedAt = System.nanoTime();
                  this.prune();
               }
            }
         }
      }
   }

   private List<Boxed> collect(ClientLevel level, LocalPlayer self, float partialTick) {
      Vec3 eye = self.getPosition(partialTick);
      List<Boxed> drawn = new ArrayList();

      for (AbstractClientPlayer player : level.players()) {
         if (player != self && this.wanted(self, player) && (!this.lineOfSight.get() || this.seen(self, player))) {
            AABB hit = EspStyle.interpolated(player, partialTick);
            AABB at = new AABB(hit.minX, hit.minY, hit.minZ, hit.maxX, hit.maxY + 0.1, hit.maxZ);
            drawn.add(new Boxed(player, at, eye.distanceTo(at.getCenter())));
         }
      }

      drawn.sort((a, b) -> Double.compare(b.dist(), a.dist()));
      return drawn;
   }

   private void prune() {
      long now = System.nanoTime();
      if (now - this.lastPruneNanos >= 5000000000L) {
         this.lastPruneNanos = now;
         this.health.entrySet().removeIf(entry -> now - ((PlayerEspModule.Health)entry.getValue()).lastNanos > 30000000000L);
      }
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
   private boolean drawPlayerOverlay(
      ClientLevel level, AbstractClientPlayer player, WorldRender$Bounds bounds, double dist, int colour, Mark mark, boolean glassAllowed
   ) {
      boolean wantTag = this.nametag.get();
      boolean wantBar = this.healthBar.get();
      if (!wantTag && !wantBar) {
         return false;
      } else {
         int current = -1;
         PlayerEspModule.Health state = null;
         float fraction = -1.0F;
         if (LocationUtils.inRavengard()) {
            current = ScoreboardUtils.belowNameHealth(level, player);
            if (current >= 0) {
               state = (PlayerEspModule.Health)this.health.computeIfAbsent(player.getUUID(), key -> new PlayerEspModule.Health());
               state.max = Math.max(state.max, current);
               fraction = state.max > 0 ? clamp01((float)current / state.max) : 0.0F;
            }
         } else {
            float hp = player.getHealth() + player.getAbsorptionAmount();
            float cap = Math.max(player.getMaxHealth(), hp);
            if (cap > 0.0F) {
               current = Math.round(hp);
               state = (PlayerEspModule.Health)this.health.computeIfAbsent(player.getUUID(), key -> new PlayerEspModule.Health());
               state.max = Math.round(cap);
               fraction = clamp01(hp / cap);
            }
         }

         if (state != null) {
            this.advance(state, fraction);
         }

         float[] rect = new float[]{bounds.minX(), bounds.minY(), bounds.maxX(), bounds.maxY()};
         Tag tag = wantTag ? this.tag(player, dist, colour, mark, current, state == null ? 0 : state.max, fraction, false, (rect[0] + rect[2]) * 0.5F) : null;
         Plan plan = this.plan(rect, levelShown(level, player), tag, wantBar && state != null, guiWidth(), guiHeight());
         float[] bar = plan.parts()[1];
         if (bar != null) {
            this.drawHealthBar(bar, plan.barStands(), state);
         }

         float[] at = plan.parts()[2];
         if (at == null) {
            return false;
         } else {
            this.drawNametag(tag, (at[0] + at[2]) * 0.5F, at[3], colour, fraction, glassAllowed);
            return this.hideVanillaNames.get();
         }
      }
   }

   public static void drawStalked(AbstractClientPlayer player) {
      PlayerEspModule module = I;
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (module != null && self != null && !minecraft.options.hideGui) {
         if (!module.isEnabled() || !module.nametag.get() || !module.wanted(self, player) || module.lineOfSight.get() && !self.hasLineOfSight(player)) {
            WorldRender$View view = WorldRender.camera();
            if (view != null) {
               float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
               AABB hit = EspStyle.interpolated(player, partialTick);
               AABB at = new AABB(hit.minX, hit.minY, hit.minZ, hit.maxX, hit.maxY + 0.1, hit.maxZ);
               WorldRender$Bounds bounds = WorldRender.bounds(view, at);
               if (bounds != null) {
                  double dist = self.getPosition(partialTick).distanceTo(at.getCenter());
                  float centre = (bounds.minX() + bounds.maxX()) * 0.5F;
                  Tag tag = module.tag(player, dist, -1, null, -1, 0, -1.0F, true, centre);
                  if (tag != null) {
                     module.drawNametag(tag, centre, bounds.minY() - (float)module.tagGap.get(), -1, -1.0F, true);
                  }
               }
            }
         }
      }
   }

   public EntityMarks$Look previewLook(Player player) {
      return this.lookFor(this.colourFor(player, null), null);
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
   public void drawPreview(WorldRender$View view, AbstractClientPlayer player, AABB hit, double dist, int floating, float pointerX, float pointerY) {
      AABB at = new AABB(hit.minX, hit.minY, hit.minZ, hit.maxX, hit.maxY + 0.1, hit.maxZ);
      int colour = this.colourFor(player, null);
      double fraction = dist / Math.max(1.0, this.range.get());
      WorldRender$Bounds bounds = this.style.draw(view, at, colour, this.style.lineWidth(), fraction);
      if (bounds != null) {
         this.style.tracer(view, at.getCenter(), colour, fraction);
         float target = PREVIEW_HEALTH[(int)(System.nanoTime() / 1600000000L % PREVIEW_HEALTH.length)];
         this.previewHealth.max = 20;
         this.advance(this.previewHealth, target);
         float[] rect = new float[]{bounds.minX(), bounds.minY(), bounds.maxX(), bounds.maxY()};
         int current = Math.round(target * 20.0F);
         Tag tag = this.nametag.get() ? this.tag(player, dist, colour, null, current, 20, target, false, (rect[0] + rect[2]) * 0.5F) : null;
         Plan plan = this.plan(rect, false, tag, this.healthBar.get(), (float)view.basis()[5], (float)view.basis()[6]);
         Arrays.fill(this.previewParts, null);
         this.previewParts[0] = rect;

         for (int part = 1; part <= 4; part++) {
            float[] place = plan.parts()[part];
            if (place != null) {
               float dx = 0.0F;
               float dy = 0.0F;
               if (part == floating) {
                  dx = pointerX - (place[0] + place[2]) * 0.5F;
                  dy = pointerY - (place[1] + place[3]) * 0.5F;
                  SkijaRenderer.save();
                  SkijaRenderer.translate(dx, dy);
               }

               try {
                  switch (part) {
                     case 1:
                        this.drawHealthBar(place, plan.barStands(), this.previewHealth);
                        break;
                     case 2:
                        this.drawNametag(tag, (place[0] + place[2]) * 0.5F, place[3], colour, target, true);
                        break;
                     case 3:
                        this.drawPreviewGear(player, plan, false);
                        break;
                     case 4:
                        this.drawPreviewGear(player, plan, true);
                  }
               } finally {
                  if (part == floating) {
                     SkijaRenderer.restore();
                  }
               }

               this.previewParts[part] = new float[]{place[0] + dx, place[1] + dy, place[2] + dx, place[3] + dy};
            }
         }
      }
   }

   public float[][] previewParts() {
      return this.previewParts;
   }

   public void dropPart(int part, float pointerX, float pointerY) {
      float[] box = this.previewParts[0];
      if (box != null && part >= 1 && part <= 4) {
         float dx = (pointerX - (box[0] + box[2]) * 0.5F) / Math.max(1.0F, (box[2] - box[0]) * 0.5F);
         float dy = (pointerY - (box[1] + box[3]) * 0.5F) / Math.max(1.0F, (box[3] - box[1]) * 0.5F);
         String named = Math.abs(dx) > Math.abs(dy) ? (dx < 0.0F ? "Left" : "Right") : (dy < 0.0F ? "Top" : "Bottom");
         int nearest = -1;
         float best = Float.MAX_VALUE;

         for (int other = 1; other <= 4; other++) {
            float[] place = this.previewParts[other];
            if (other != part && place != null) {
               float ox = Math.max(0.0F, Math.max(place[0] - pointerX, pointerX - place[2]));
               float oy = Math.max(0.0F, Math.max(place[1] - pointerY, pointerY - place[3]));
               float reach = Math.max(12.0F, Math.max(place[2] - place[0], place[3] - place[1]) * 0.75F);
               float off = (float)Math.sqrt(ox * ox + oy * oy);
               if (off <= reach && off < best) {
                  best = off;
                  nearest = other;
               }
            }
         }

         if (nearest >= 0) {
            int joined = this.sideOf(nearest);
            if (part != 2 || joined != 0 && joined != 2) {
               named = switch (joined) {
                  case 0 -> "Left";
                  case 1 -> "Top";
                  default -> "Right";
                  case 3 -> "Bottom";
               };
            } else {
               nearest = -1;
            }
         }

         if (part == 2 && nearest < 0) {
            named = dy < 0.0F ? "Top" : "Bottom";
         }

         switch (part) {
            case 1:
               setIfChanged(this.barSide, named);
               break;
            case 2:
            default:
               setIfChanged(this.tagPosition, named.equals("Top") ? "Above" : "Below");
               break;
            case 3:
               setIfChanged(this.gearSide, named);
               break;
            case 4:
               setIfChanged(this.itemSide, named);
         }

         int landed = this.sideOf(part);
         List<Integer> order = new ArrayList();

         for (int otherx : this.order()) {
            if (otherx != part) {
               order.add(otherx);
            }
         }

         int before = order.size();

         for (int k = 0; k < order.size(); k++) {
            int otherxx = (Integer)order.get(k);
            float[] place = this.previewParts[otherxx];
            if (place != null && this.sideOf(otherxx) == landed) {
               boolean past = switch (landed) {
                  case 0 -> box[0] - place[2] > box[0] - pointerX;
                  case 2 -> place[0] - box[2] > pointerX - box[2];
                  default -> (place[0] + place[2]) * 0.5F > pointerX;
               };
               if (past) {
                  before = k;
                  break;
               }
            }
         }

         order.add(before, part);
         StringBuilder written = new StringBuilder();

         for (int kx = 0; kx < order.size(); kx++) {
            if (kx > 0) {
               written.append(',');
            }

            written.append(PART_NAMES[order.get(kx)]);
         }

         if (!written.toString().equals(this.partOrder.get())) {
            this.partOrder.setValue(written.toString());
         }
      }
   }

   public void resizePart(int part, double amount) {
      switch (part) {
         case 1:
            nudge(this.barThickness, amount * 0.5);
            break;
         case 2:
            nudge(this.tagSize, amount * 0.5);
            break;
         case 3:
            nudge(this.armourScale, amount * 10.0);
            break;
         case 4:
            nudge(this.itemScale, amount * 10.0);
      }
   }

   private static void nudge(NumberSetting row, double by) {
      double next = Math.max(row.getMin(), Math.min(row.getMax(), row.get() + by));
      if (next != row.get()) {
         row.setValue(next);
      }
   }

   private static void setIfChanged(ModeSetting row, String value) {
      if (!row.is(value)) {
         row.setValue(value);
      }
   }

   private int sideOf(int part) {
      return switch (part) {
         case 1 -> side(this.barSide);
         default -> this.tagPosition.is("Below") ? 3 : 1;
         case 3 -> side(this.gearSide);
         case 4 -> side(this.itemSide);
      };
   }

   private static int side(ModeSetting row) {
      String var1 = row.get();

      return switch (var1) {
         case "Left" -> 0;
         case "Top" -> 1;
         case "Bottom" -> 3;
         default -> 2;
      };
   }

   private int[] order() {
      String written = this.partOrder.get();
      if (!written.equals(this.orderRead)) {
         int[] parsed = new int[4];
         int n = 0;

         for (String name : written.split(",")) {
            for (int part = 1; part <= 4; part++) {
               if (PART_NAMES[part].equals(name.trim()) && n < 4 && !contains(parsed, n, part)) {
                  parsed[n++] = part;
               }
            }
         }

         for (int partx : new int[]{1, 3, 4, 2}) {
            if (n < 4 && !contains(parsed, n, partx)) {
               parsed[n++] = partx;
            }
         }

         this.orderParsed = parsed;
         this.orderRead = written;
      }

      return this.orderParsed;
   }

   private static boolean contains(int[] values, int count, int value) {
      for (int k = 0; k < count; k++) {
         if (values[k] == value) {
            return true;
         }
      }

      return false;
   }

   private float[] healthOf(ClientLevel level, Player player) {
      if (LocationUtils.inRavengard()) {
         int current = ScoreboardUtils.belowNameHealth(level, player);
         if (current < 0) {
            return new float[]{-1.0F, 0.0F, -1.0F};
         } else {
            PlayerEspModule.Health state = (PlayerEspModule.Health)this.health.get(player.getUUID());
            int max = Math.max(current, state == null ? 0 : state.max);
            return new float[]{current, max, max > 0 ? clamp01((float)current / max) : 0.0F};
         }
      } else {
         float hp = player.getHealth() + player.getAbsorptionAmount();
         float cap = Math.max(player.getMaxHealth(), hp);
         return cap <= 0.0F ? new float[]{-1.0F, 0.0F, -1.0F} : new float[]{Math.round(hp), Math.round(cap), clamp01(hp / cap)};
      }
   }

   private static float guiWidth() {
      return Minecraft.getInstance().getWindow().getGuiScaledWidth();
   }

   private static float guiHeight() {
      return Minecraft.getInstance().getWindow().getGuiScaledHeight();
   }

   private static boolean levelShown(ClientLevel level, Player player) {
      return LocationUtils.inRavengard() && !ScoreboardUtils.levelNumber(level, player).isEmpty();
   }

   private Plan plan(float[] box, boolean level, Tag tag, boolean bar, float screenWidth, float screenHeight) {
      float[] rect = new float[]{Math.max(box[0], 0.0F), Math.max(box[1], 0.0F), Math.min(box[2], screenWidth), Math.min(box[3], screenHeight)};
      if (rect[2] <= rect[0] || rect[3] <= rect[1]) {
         rect = box;
      }

      float boxWidth = rect[2] - rect[0];
      float boxHeight = rect[3] - rect[1];
      float[] widths = new float[5];
      float[] heights = new float[5];
      float[] gaps = new float[5];
      boolean[] on = new boolean[5];
      boolean barStands = this.barSide.is("Left") || this.barSide.is("Right");
      if (bar) {
         float span = (barStands ? boxHeight : boxWidth) * (float)(this.barLength.get() / 100.0);
         float thickness = (float)this.barThickness.get();
         if (span >= 4.0F) {
            on[1] = true;
            widths[1] = barStands ? thickness : span;
            heights[1] = barStands ? span : thickness;
            gaps[1] = (float)this.barGap.get();
         }
      }

      float low = (float)this.equipMin.get();
      float high = Math.max(low, (float)this.equipMax.get());
      float base = Math.max(low, Math.min(high, boxHeight / 5.0F));
      float armourSlot = base * (float)(this.armourScale.get() / 100.0);
      float itemSlot = base * (float)(this.itemScale.get() / 100.0);
      int lineLength = level ? 4 : 3;
      boolean armourStands = this.gearSide.is("Left") || this.gearSide.is("Right");
      boolean itemEndsColumn = armourStands && this.gearSide.get().equals(this.itemSide.get()) && this.gearShown.is("Both");
      if (this.equipment.get() && boxHeight >= 3.0F) {
         on[3] = !this.gearShown.is("Held item");
         widths[3] = armourStands ? Math.max(armourSlot, itemEndsColumn ? itemSlot : 0.0F) : armourSlot * lineLength;
         heights[3] = armourStands ? armourSlot * lineLength + (itemEndsColumn ? itemSlot : 0.0F) : armourSlot;
         gaps[3] = 3.0F;
         on[4] = !itemEndsColumn && !this.gearShown.is("Armour");
         widths[4] = itemSlot;
         heights[4] = itemSlot;
         gaps[4] = 3.0F;
      }

      if (tag != null) {
         on[2] = true;
         widths[2] = tag.outerWidth();
         heights[2] = tag.height();
         gaps[2] = (float)this.tagGap.get();
      }

      float[][] parts = new float[5][];
      float centreX = (rect[0] + rect[2]) * 0.5F;
      float centreY = (rect[1] + rect[3]) * 0.5F;
      int[] order = this.order();

      for (int sideNow = 0; sideNow <= 3; sideNow++) {
         if (sideNow != 1 && sideNow != 3) {
            float out = 0.0F;
            boolean first = true;

            for (int part : order) {
               if (on[part] && this.sideOf(part) == sideNow) {
                  out += first ? gaps[part] : 3.0F;
                  first = false;
                  float y = centreY - heights[part] * 0.5F;
                  float x = sideNow == 0 ? rect[0] - out - widths[part] : rect[2] + out;
                  parts[part] = new float[]{x, y, x + widths[part], y + heights[part]};
                  out += widths[part];
               }
            }
         } else {
            float row = 0.0F;
            int count = 0;

            for (int partx : order) {
               if (on[partx] && this.sideOf(partx) == sideNow) {
                  row += widths[partx];
                  count++;
               }
            }

            if (count != 0) {
               float x = centreX - (row + 4.0F * (count - 1)) * 0.5F;

               for (int partxx : order) {
                  if (on[partxx] && this.sideOf(partxx) == sideNow) {
                     float y = sideNow == 1 ? rect[1] - gaps[partxx] - heights[partxx] : rect[3] + gaps[partxx];
                     parts[partxx] = new float[]{x, y, x + widths[partxx], y + heights[partxx]};
                     x += widths[partxx] + 4.0F;
                  }
               }
            }
         }
      }

      float[] slots = new float[10];
      Arrays.fill(slots, Float.NaN);
      float[] armour = parts[3];
      if (armour != null) {
         int first = level ? 0 : 1;

         for (int k = 0; k < lineLength; k++) {
            slots[(first + k) * 2] = armourStands ? armour[0] : armour[0] + k * armourSlot;
            slots[(first + k) * 2 + 1] = armourStands ? armour[1] + k * armourSlot : armour[1];
         }
      }

      if (armour != null && itemEndsColumn) {
         float y = armour[1] + armourSlot * lineLength;
         parts[3] = new float[]{armour[0], armour[1], armour[2], y};
         parts[4] = new float[]{armour[0], y, armour[0] + itemSlot, y + itemSlot};
      }

      float[] item = parts[4];
      if (item != null) {
         slots[8] = item[0];
         slots[9] = item[1];
      }

      return new Plan(parts, barStands, armourSlot, itemSlot, slots);
   }

   private void drawPreviewGear(Player player, Plan plan, boolean held) {
      ItemStack[] gear = new ItemStack[]{
         player.getItemBySlot(EquipmentSlot.CHEST),
         player.getItemBySlot(EquipmentSlot.LEGS),
         player.getItemBySlot(EquipmentSlot.FEET),
         player.getMainHandItem()
      };
      InvItemIcons.beginFrame();

      for (int i = held ? 3 : 0; i < (held ? 4 : 3); i++) {
         float x = plan.slots()[(i + 1) * 2];
         float y = plan.slots()[(i + 1) * 2 + 1];
         float slot = held ? plan.itemSlot() : plan.armourSlot();
         if (!Float.isNaN(x)) {
            String id = gear[i].isEmpty() ? PREVIEW_GEAR[i] : BuiltInRegistries.ITEM.getKey(gear[i].getItem()).toString();
            Icon icon = InvItemIcons.icon(id);
            if (icon != null && icon.image() != null) {
               SkijaRenderer.imageRect(icon.image(), icon.x(), icon.y(), icon.w(), icon.h(), x, y, slot, slot, 0.0F);
               if (icon.hat()) {
                  SkijaRenderer.imageRect(icon.image(), 40.0F, 8.0F, 8.0F, 8.0F, x, y, slot, slot, 0.0F);
               }
            }
         }
      }
   }

   private void advance(PlayerEspModule.Health state, float target) {
      long now = System.nanoTime();
      float delta = state.lastNanos == 0L ? 0.0F : (float)(now - state.lastNanos) / 1.0E9F;
      state.lastNanos = now;
      delta = Math.max(0.0F, Math.min(0.25F, delta));
      if (!(state.shown < 0.0F) && this.barSmooth.get()) {
         state.shown = state.shown + (target - state.shown) * Math.min(1.0F, delta * 9.0F);
      } else {
         state.shown = target;
      }

      if (state.trail < 0.0F || !this.barTrail.get()) {
         state.trail = state.shown;
      } else if (target >= state.trail) {
         state.trail = target;
      } else {
         state.trail = Math.max(state.shown, state.trail - delta * 0.55F);
      }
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
   private void drawHealthBar(float[] at, boolean vertical, PlayerEspModule.Health state) {
      float thickness = (float)this.barThickness.get();
      float radius = Math.min((float)this.barRadius.get(), thickness * 0.5F);
      float x = at[0];
      float y = at[1];
      float width = at[2] - at[0];
      float height = at[3] - at[1];
      this.lastBar[0] = x;
      this.lastBar[1] = y;
      this.lastBar[2] = x + width;
      this.lastBar[3] = y + height;
      int empty = this.healthEmpty.argb();
      int full = this.healthFull.argb();
      float shown = clamp01(state.shown);
      SkijaRenderer.rect(x, y, width, height, this.barTrack.argb(), radius);
      if (this.barTrail.get() && state.trail > shown + 0.001F) {
         portion(x, y, width, height, vertical, clamp01(state.trail), this.barTrailColor.argb(), radius);
      }

      if (shown > 0.001F) {
         String var13 = this.barStyle.get();
         switch (var13) {
            case "Flat":
               portion(x, y, width, height, vertical, shown, lerpColor(empty, full, shown), radius);
               break;
            case "Segmented":
               this.segments(x, y, width, height, vertical, shown, empty, full, radius);
               break;
            case "Glow":
               glowBar(x, y, width, height, vertical, shown, lerpColor(empty, full, shown), radius);
               break;
            default:
               SkijaRenderer.pushScissorRound(x, y, width, height, radius);
               int tip = lerpColor(empty, full, shown);
               if (vertical) {
                  SkijaRenderer.gradientRect(x, y + height * (1.0F - shown), width, height * shown, tip, empty, true);
               } else {
                  SkijaRenderer.gradientRect(x, y, width * shown, height, empty, tip, false);
               }

               SkijaRenderer.popScissor();
         }
      }

      if (this.barBorder.get()) {
         SkijaRenderer.hollowRect(x, y, width, height, 1.0F, this.barBorderColor.argb(), radius);
      }
   }

   private static void portion(float x, float y, float width, float height, boolean vertical, float fraction, int color, float radius) {
      if (vertical) {
         SkijaRenderer.rect(x, y + height * (1.0F - fraction), width, height * fraction, color, radius);
      } else {
         SkijaRenderer.rect(x, y, width * fraction, height, color, radius);
      }
   }

   private void segments(float x, float y, float width, float height, boolean vertical, float fraction, int empty, int full, float radius) {
      int count = (int)this.barSegments.get();
      float gap = 1.0F;
      float step = (vertical ? height : width) / count;
      float cell = Math.max(1.0F, step - gap);

      for (int i = 0; i < count; i++) {
         float lit = Math.min(1.0F, (fraction - (float)i / count) * count);
         if (lit <= 0.0F) {
            break;
         }

         int color = lerpColor(empty, full, (float)(i + 1) / count);
         if (vertical) {
            float top = y + height - (i + 1) * step;
            SkijaRenderer.rect(x, top + cell * (1.0F - lit), width, cell * lit, color, radius);
         } else {
            SkijaRenderer.rect(x + i * step, y, cell * lit, height, color, radius);
         }
      }
   }

   private static void glowBar(float x, float y, float width, float height, boolean vertical, float fraction, int color, float radius) {
      float thickness = vertical ? width : height;
      float[] line = vertical
         ? new float[]{x + width * 0.5F, y + height, x + width * 0.5F, y + height * (1.0F - fraction)}
         : new float[]{x, y + height * 0.5F, x + width * fraction, y + height * 0.5F};
      SkijaRenderer.polylineGlow(line, thickness, color, thickness * 0.9F, false);
      portion(x, y, width, height, vertical, fraction, color, radius);
   }

   private Tag tag(AbstractClientPlayer player, double dist, int boxArgb, Mark mark, int current, int max, float fraction, boolean stalked, float centerX) {
      List<Run> runs = runs(player.getDisplayName());
      if (runs.isEmpty()) {
         return null;
      } else {
         int split = levelEnd(plain(runs));
         boolean keepLevel = this.tagLevel.get() && !stalked;
         List<Run> name = split > 0 && !keepLevel ? take(runs, split) : runs;
         if (name.isEmpty()) {
            return null;
         } else {
            float size = (float)(this.tagSize.get() * this.scaleFor(dist));
            String text = this.tagColorMode.get();

            int argb = switch (text) {
               case "Health" -> fraction < 0.0F ? this.tagColor.argb() : lerpColor(this.healthEmpty.argb(), this.healthFull.argb(), fraction);
               case "Box" -> boxArgb;
               case "Rainbow" -> rainbow(centerX);
               case "Static" -> this.tagColor.argb();
               default -> 0;
            };
            List<Run> text = new ArrayList(name.size() + 3);

            for (Run run : name) {
               text.add(argb == 0 ? run : new Run(run.text(), argb));
            }

            if (current >= 0) {
               String var26 = this.tagHealthText.get();
               switch (var26) {
                  case "Number":
                     text.add(new Run(String.valueOf(current), this.tagReadout.argb()));
                     break;
                  case "Percent":
                     text.add(new Run(Math.round(fraction * 100.0F) + "%", this.tagReadout.argb()));
                     break;
                  case "Current / max":
                     text.add(new Run(current + "/" + max, this.tagReadout.argb()));
               }
            }

            if (this.tagDistance.get() || stalked) {
               text.add(new Run(Math.round(dist) + "m", this.tagReadout.argb()));
            }

            if (mark != null) {
               text.add(new Run(mark.label(), mark.argb()));
            }

            SkijaFont face = this.tagFace();
            Image head = this.tagHead.get() ? face(player) : null;
            float gap = Math.max(1.5F, size * 0.25F);
            float width = -gap;

            for (Run run : text) {
               width += SkijaRenderer.textWidthFace(run.text(), size, face) + gap;
            }

            if (head != null) {
               width += size + gap;
            }

            boolean plated = this.tagStyle.is("Card") || this.tagStyle.is("Glass");
            float pad = plated ? (float)this.tagPadding.get() : 0.0F;
            return new Tag(text, size, face, head, gap, width, size + pad * 2.0F, pad);
         }
      }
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
   private boolean drawNametag(Tag tag, float centerX, float bottom, int boxArgb, float fraction, boolean glassAllowed) {
      List<Run> text = tag.text();
      float size = tag.size();
      SkijaFont face = tag.face();
      Image head = tag.head();
      float gap = tag.gap();
      float width = tag.width();
      float textX = centerX - width * 0.5F;
      this.lastTag[0] = textX - tag.padX();
      this.lastTag[1] = bottom - tag.height();
      this.lastTag[2] = textX + width + tag.padX();
      this.lastTag[3] = bottom;
      String style = this.tagStyle.get();

      float baseline = switch (style) {
         case "Card", "Glass" -> {
            float pad = (float)this.tagPadding.get();
            float radius = (float)this.tagRadius.get();
            float plateW = width + pad * 2.0F;
            float plateH = size + pad * 2.0F;
            float plateX = centerX - plateW * 0.5F;
            float plateY = bottom - plateH;
            boolean glass = style.equals("Glass") && glassAllowed;
            if (glass) {
               SkijaRenderer.blurBehind(plateX, plateY, plateW, plateH, radius, 6.0F);
            } else {
               SkijaRenderer.dropShadow(plateX, plateY, plateW, plateH, 5.0F, 0.0F, radius);
            }

            SkijaRenderer.rect(plateX, plateY, plateW, plateH, glass ? WorldRender.fade(this.tagBackground.argb(), 0.55F) : this.tagBackground.argb(), radius);
            if (glass) {
               SkijaRenderer.hollowRect(plateX, plateY, plateW, plateH, 1.0F, this.tagGlassBorder.argb(), radius);
            }

            if (this.tagAccent.get()) {
               int accent = fraction < 0.0F ? boxArgb : lerpColor(this.healthEmpty.argb(), this.healthFull.argb(), fraction);
               SkijaRenderer.rect(plateX + radius, plateY + plateH - 1.5F, plateW - radius * 2.0F, 1.5F, accent, 0.75F);
            }

            yield plateY + pad;
         }
         default -> bottom - size;
      };
      float pen = textX;

      for (Run run : text) {
         switch (style) {
            case "Outline":
               SkijaRenderer.textFaceOutline(run.text(), pen, baseline, size, this.tagOutlineColor.argb(), Math.max(0.5F, size * 0.075F), face);
               SkijaRenderer.textFace(run.text(), pen, baseline, size, run.colour(), face);
               break;
            case "Minimal":
               if (this.tagShadow.get()) {
                  SkijaRenderer.textFace(run.text(), pen + 1.0F, baseline + 1.0F, size, WorldRender.fade(this.tagShadowColor.argb(), 0.875F), face);
               }

               SkijaRenderer.textFace(run.text(), pen, baseline, size, WorldRender.fade(run.colour(), 0.82F), face);
               break;
            case "Clean":
               if (this.tagShadow.get()) {
                  SkijaRenderer.textFace(run.text(), pen + 1.0F, baseline + 1.0F, size, this.tagShadowColor.argb(), face);
               }

               SkijaRenderer.textFace(run.text(), pen, baseline, size, run.colour(), face);
               break;
            default:
               SkijaRenderer.textFace(run.text(), pen, baseline, size, run.colour(), face);
         }

         pen += SkijaRenderer.textWidthFace(run.text(), size, face) + gap;
      }

      if (head != null) {
         SkijaRenderer.imageRect(head, 8.0F, 8.0F, 8.0F, 8.0F, pen, baseline, size, size, 0.0F);
         SkijaRenderer.imageRect(head, 40.0F, 8.0F, 8.0F, 8.0F, pen, baseline, size, size, 0.0F);
      }

      return true;
   }

   private double scaleFor(double distance) {
      return !this.tagShrink.get() ? 1.0 : Math.max(0.45F, 10.0 / Math.max(10.0, distance));
   }

   private SkijaFont tagFace() {
      String var1 = this.tagFont.get();

      return switch (var1) {
         case "Bold" -> SkijaRenderer.boldFont;
         case "Roboto" -> swappable(0);
         case "Barlow" -> swappable(1);
         case "Open Sans" -> swappable(2);
         case "Titillium" -> swappable(3);
         default -> SkijaRenderer.defaultFont;
      };
   }

   private static SkijaFont swappable(int index) {
      SkijaFont[] fonts = SkijaRenderer.swappableFonts;
      return index >= 0 && index < fonts.length ? fonts[index] : SkijaRenderer.defaultFont;
   }

   private static Image face(AbstractClientPlayer player) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.getConnection() == null) {
         return null;
      } else {
         PlayerInfo info = minecraft.getConnection().getPlayerInfo(player.getUUID());
         return info != null && info.getProfile() != null && info.getProfile().id() != null
            ? SkinHeads.head(info.getProfile().id().toString(), SkinHeads.urlFrom(info.getProfile()))
            : null;
      }
   }

   static int levelEnd(String text) {
      if (!text.isEmpty() && text.charAt(0) == '[') {
         int close = text.indexOf(93);
         if (close < 2) {
            return -1;
         } else {
            boolean digit = false;

            for (int i = 1; i < close; i++) {
               char c = text.charAt(i);
               if (c >= '0' && c <= '9') {
                  digit = true;
               } else if (Character.isLetter(c)) {
                  return -1;
               }
            }

            return digit ? close + 1 : -1;
         }
      } else {
         return -1;
      }
   }

   private static boolean emblem(int codePoint) {
      return codePoint > 127;
   }

   private static List<Run> runs(Component component) {
      List<Run> runs = new ArrayList();
      StringBuilder current = new StringBuilder();
      int[] open = new int[]{-1};
      int[] last = new int[]{-1};
      StringDecomposer.iterateFormatted(component, Style.EMPTY, (position, style, codePoint) -> {
         if (emblem(codePoint)) {
            return true;
         } else if (codePoint == 32 && last[0] == 32) {
            return true;
         } else {
            last[0] = codePoint;
            TextColor colour = style.getColor();
            int argb = colour != null ? 0xFF000000 | colour.getValue() : -1;
            if (argb != open[0]) {
               if (current.length() > 0) {
                  runs.add(new Run(current.toString(), open[0]));
               }

               current.setLength(0);
               open[0] = argb;
            }

            current.appendCodePoint(codePoint);
            return true;
         }
      });
      if (current.length() > 0) {
         runs.add(new Run(current.toString(), open[0]));
      }

      List<Run> hidden = new ArrayList(runs.size());

      for (Run run : runs) {
         hidden.add(new Run(TextHider.rewrite(run.text()), run.colour()));
      }

      return trimEnd(hidden);
   }

   private static List<Run> trimEnd(List<Run> runs) {
      while (!runs.isEmpty()) {
         Run last = (Run)runs.get(runs.size() - 1);
         if (last.text().endsWith(" ")) {
            String trimmed = last.text().substring(0, last.text().length() - 1);
            if (trimmed.isEmpty()) {
               runs.remove(runs.size() - 1);
               continue;
            }

            runs.set(runs.size() - 1, new Run(trimmed, last.colour()));
            continue;
         }
         break;
      }

      return runs;
   }

   private static List<Run> take(List<Run> runs, int from) {
      List<Run> out = new ArrayList();
      int seen = 0;

      for (Run run : runs) {
         int start = Math.max(from, seen);
         int end = seen + run.text().length();
         if (start < end) {
            out.add(new Run(run.text().substring(start - seen), run.colour()));
         }

         seen = end;
      }

      while (!out.isEmpty() && ((Run)out.get(0)).text().startsWith(" ")) {
         Run first = (Run)out.get(0);
         out.set(0, new Run(first.text().substring(1), first.colour()));
         if (((Run)out.get(0)).text().isEmpty()) {
            out.remove(0);
         }
      }

      return out;
   }

   private static String plain(List<Run> runs) {
      StringBuilder text = new StringBuilder();

      for (Run run : runs) {
         text.append(run.text());
      }

      return text.toString();
   }

   private static int rainbow(float offset) {
      float hue = ((float)(System.currentTimeMillis() % 3600L) / 3600.0F + offset / 900.0F) % 1.0F;
      float sector = hue * 6.0F;
      int index = (int)sector;
      float f = sector - index;
      int peak = 255;
      int rise = Math.round(255.0F * f);
      int fall = 255 - rise;

      return switch (index % 6) {
         case 0 -> 0xFF000000 | peak << 16 | rise << 8;
         case 1 -> 0xFF000000 | fall << 16 | peak << 8;
         case 2 -> 0xFF000000 | peak << 8 | rise;
         case 3 -> 0xFF000000 | fall << 8 | peak;
         case 4 -> 0xFF000000 | rise << 16 | peak;
         default -> 0xFF000000 | peak << 16 | fall;
      };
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
   private void renderEquipment(GuiGraphicsExtractor graphics) {
      if (this.isEnabled() && this.equipment.get() && Screens.worldOverlaysVisible()) {
         Minecraft minecraft = Minecraft.getInstance();
         ClientLevel level = minecraft.level;
         LocalPlayer self = minecraft.player;
         if (level != null && self != null && !minecraft.options.hideGui) {
            try {
               WorldRender$View view = WorldRender.camera();
               if (view == null) {
                  return;
               }

               float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
               boolean ravengard = LocationUtils.inRavengard();

               for (AbstractClientPlayer player : level.players()) {
                  if (player != self && this.wanted(self, player) && (!this.lineOfSight.get() || self.hasLineOfSight(player))) {
                     AABB hit = EspStyle.interpolated(player, partialTick);
                     AABB at = new AABB(hit.minX, hit.minY, hit.minZ, hit.maxX, hit.maxY + 0.1, hit.maxZ);
                     WorldRender$Bounds bounds = this.style.bounds(view, at);
                     if (bounds != null) {
                        float[] rect = new float[]{bounds.minX(), bounds.minY(), bounds.maxX(), bounds.maxY()};
                        String levelText = ravengard ? ScoreboardUtils.levelNumber(level, player) : "";
                        float[] life = this.healthOf(level, player);
                        int current = (int)life[0];
                        boolean known = current >= 0;
                        Mark mark = MurderMysteryModule.mark(player);
                        Tag tag = this.nametag.get()
                           ? this.tag(
                              player,
                              self.getPosition(partialTick).distanceTo(at.getCenter()),
                              this.colourFor(player, mark),
                              mark,
                              current,
                              (int)life[1],
                              life[2],
                              false,
                              (rect[0] + rect[2]) * 0.5F
                           )
                           : null;
                        Plan plan = this.plan(rect, !levelText.isEmpty(), tag, this.healthBar.get() && known, guiWidth(), guiHeight());
                        float slotHeight = plan.armourSlot();
                        float[] slots = plan.slots();
                        if (!Float.isNaN(slots[2]) || !Float.isNaN(slots[8])) {
                           Matrix3x2fStack pose = graphics.pose();
                           if (!levelText.isEmpty() && !Float.isNaN(slots[0])) {
                              float levelScale = slotHeight / 11.0F;
                              pose.pushMatrix();

                              try {
                                 pose.translate(slots[0], slots[1] + slotHeight * 0.2F);
                                 pose.scale(levelScale, levelScale);
                                 graphics.text(minecraft.font, levelText, 0, 0, this.levelColor.argb(), true);
                              } finally {
                                 pose.popMatrix();
                              }
                           }

                           ItemStack[] gear = new ItemStack[]{
                              player.getItemBySlot(EquipmentSlot.CHEST),
                              player.getItemBySlot(EquipmentSlot.LEGS),
                              player.getItemBySlot(EquipmentSlot.FEET),
                              player.getMainHandItem()
                           };

                           for (int i = 0; i < gear.length; i++) {
                              float x = slots[(i + 1) * 2];
                              if (!gear[i].isEmpty() && !Float.isNaN(x)) {
                                 float iconScale = (i == 3 ? plan.itemSlot() : slotHeight) / 16.0F;
                                 pose.pushMatrix();

                                 try {
                                    pose.translate(x, slots[(i + 1) * 2 + 1]);
                                    pose.scale(iconScale, iconScale);
                                    graphics.item(gear[i], 0, 0);
                                 } finally {
                                    pose.popMatrix();
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            } catch (RuntimeException var37) {
            }
         }
      }
   }

   private void drawAlignmentProbe(WorldRender$View view, Boxed boxed) {
      AABB box = boxed.box();
      double midX = (box.minX + box.maxX) / 2.0;
      double midZ = (box.minZ + box.maxZ) / 2.0;
      float[] feet = WorldRender.project(view, midX, box.minY, midZ);
      float[] head = WorldRender.project(view, midX, box.maxY, midZ);

      for (float[] point : new float[][]{feet, head}) {
         if (point[2] == 1.0F) {
            SkijaRenderer.line(point[0] - 9.0F, point[1], point[0] + 9.0F, point[1], 1.5F, -53931);
            SkijaRenderer.line(point[0], point[1] - 9.0F, point[0], point[1] + 9.0F, 1.5F, -53931);
         }
      }

      if (feet[2] == 1.0F) {
         double[] basis = view.basis();
         double[] forward = view.forward();
         double[] right = view.right();
         double[] up = view.up();
         double relX = midX - basis[0];
         double relY = box.minY - basis[1];
         double relZ = midZ - basis[2];
         double depth = relX * forward[0] + relY * forward[1] + relZ * forward[2];
         String gap = "behind";
         if (depth > 0.05) {
            double h = relX * right[0] + relY * right[1] + relZ * right[2];
            double v = relX * up[0] + relY * up[1] + relZ * up[2];
            float oldX = (float)((0.5 + 0.5 * (h / (depth * basis[3] * basis[4]))) * basis[5]);
            float oldY = (float)((0.5 - 0.5 * (v / (depth * basis[3]))) * basis[6]);
            SkijaRenderer.line(oldX - 7.0F, oldY - 7.0F, oldX + 7.0F, oldY + 7.0F, 1.5F, -13318311);
            SkijaRenderer.line(oldX - 7.0F, oldY + 7.0F, oldX + 7.0F, oldY - 7.0F, 1.5F, -13318311);
            gap = String.format("%+.1f,%+.1f", oldX - feet[0], oldY - feet[1]);
         }

         Minecraft minecraft = Minecraft.getInstance();
         Camera camera = minecraft.gameRenderer.getMainCamera();
         String[] lines = new String[]{
            "red + = game matrix (used now), green x = old basis maths",
            String.format("basis minus matrix = %s px", gap),
            String.format("cam yaw=%.2f pitch=%.2f fov=%.2f", camera.yRot(), camera.xRot(), camera.getFov()),
            String.format("gui=%.0fx%.0f tanHalf=%.4f aspect=%.4f", basis[5], basis[6], basis[3], basis[4]),
            String.format("feet=%.1f,%.1f  target=%s", feet[0], feet[1], boxed.player().getName().getString())
         };

         for (int i = 0; i < lines.length; i++) {
            SkijaRenderer.text(lines[i], 6.0F, 20.0F + i * 11.0F, 9.0F, -7076);
         }
      }
   }

   private static int lerpColor(int from, int to, float t) {
      float amount = clamp01(t);
      int a = Math.round((from >>> 24 & 0xFF) + ((to >>> 24 & 0xFF) - (from >>> 24 & 0xFF)) * amount);
      int r = Math.round((from >> 16 & 0xFF) + ((to >> 16 & 0xFF) - (from >> 16 & 0xFF)) * amount);
      int g = Math.round((from >> 8 & 0xFF) + ((to >> 8 & 0xFF) - (from >> 8 & 0xFF)) * amount);
      int b = Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * amount);
      return a << 24 | r << 16 | g << 8 | b;
   }

   private static float clamp01(float value) {
      return value < 0.0F ? 0.0F : Math.min(value, 1.0F);
   }

   private static final class Health {
      int max;
      float shown = -1.0F;
      float trail = -1.0F;
      long lastNanos;
   }
}
