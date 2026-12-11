package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.render.MobEspModule.1;
import com.notmeower.client.impl.utils.EspList;
import com.notmeower.client.impl.utils.EspStyle;
import com.notmeower.client.impl.utils.SlayerBoss;
import com.notmeower.client.impl.utils.SlayerBoss$Attunement;
import com.notmeower.client.impl.utils.SlayerBoss$Part;
import com.notmeower.client.impl.utils.SlayerBoss$Sighting;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.EntityMarks;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$Bounds;
import com.notmeower.client.render.threed.WorldRender$View;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class MobEspModule extends Module {
   private static final int TEXT = -1513236;
   public static MobEspModule I;
   private final EspList mobs = new EspList(this, "Mobs", "");
   private final ActionSetting addLooked;
   private final ActionSetting clearList;
   private final BooleanSetting matchNames;
   private final BooleanSetting slayer;
   private final BooleanSetting onlyMine;
   private final BooleanSetting shieldColor;
   private final RgbSetting bossColor;
   private final RgbSetting quaziiColor;
   private final RgbSetting typhoeusColor;
   private final RgbSetting seraphColor;
   private final RgbSetting bloodfiendColor;
   private final EspStyle style;
   private final BooleanSetting healthBar;
   private final BooleanSetting throughWalls;
   private final NumberSetting range;
   private Map<Integer, Integer> marked;
   private Set<Integer> hiddenTags;
   private static final MobEspModule.Found NOTHING = new MobEspModule.Found(null, null);
   private final Map<Integer, MobEspModule.Found> matches;
   private static String[] listWords = new String[0];
   private static String[] listKeys = new String[0];
   private int matchesTick;

   public MobEspModule() {
      super("Mob ESP", "Custom ESP for mobs you decide to select", Category.RENDER, -1, "Inferno ESP");
      this.register(this.mobs.setting());
      this.addLooked = this.register(
         new ActionSetting("Add mob in crosshair", "Add", this::addLooked)
            .armedWhen(() -> looked() != null)
            .describe("Adds whatever mob you are looking at to the list of mobs to box.")
      );
      this.clearList = this.register(
         new ActionSetting("Clear list", "Clear", this.mobs::clear).armedWhen(() -> !this.mobs.ids().isEmpty()).describe("Empties that list.")
      );
      this.matchNames = this.register(
         new BooleanSetting("Match names", true).describe("Also matches mobs by their name and nametag, so renamed mobs still count.")
      );
      this.slayer = this.register(new BooleanSetting("Slayer boss", true).movedFrom("Inferno ESP", "enabled").describe("Boxes your slayer boss."));
      this.onlyMine = this.register(new BooleanSetting("Only mine", true).alias("Only Mine").describe("Only boxes your own boss."));
      this.shieldColor = this.register(
         new BooleanSetting("Attunement colour", true).alias("Attunement Colour").describe("Colours a Voidgloom by its current attunement.")
      );
      this.bossColor = this.register(new RgbSetting("Boss", -42451).describe("The box colour for a slayer boss."));
      this.quaziiColor = this.register(new RgbSetting("Quazii", -5219073).describe("The box colour for the Quazii attunement."));
      this.typhoeusColor = this.register(new RgbSetting("Typhoeus", -20422).describe("The box colour for the Typhoeus attunement."));
      this.seraphColor = this.register(new RgbSetting("Voidgloom", -5157889).describe("The box colour for the Voidgloom Seraph."));
      this.bloodfiendColor = this.register(new RgbSetting("Bloodfiend", -7732477).describe("The box colour for the Riftstalker Bloodfiend."));
      this.style = new EspStyle("3D corners", 28.0, 2.0, 18.0);

      for (Setting<?> row : this.style.settings()) {
         this.register(row);
      }

      this.healthBar = this.register(new BooleanSetting("Health bar", true).alias("Health Bar").describe("Draws the boss's health over its box."));
      this.throughWalls = this.register(new BooleanSetting("Through walls", true).alias("Through Walls").describe("Draws the box through walls."));
      this.range = this.register(new NumberSetting("Range", 60.0, 10.0, 120.0, 5.0, "m").describe("How far away the boss can be and still be boxed."));
      this.marked = Map.of();
      this.hiddenTags = Set.of();
      this.matches = new HashMap();
      this.matchesTick = Integer.MIN_VALUE;
      I = this;
      this.mobs.attach();
      EntityMarks.register(entity -> {
         if (!this.isEnabled()) {
            return null;
         } else {
            Integer argb = (Integer)this.marked.get(entity.getId());
            return argb == null ? null : this.style.look(argb, 0);
         }
      });
      this.onlyMine.visibleWhen(this.slayer::get).revealedBy(this.slayer);
      this.shieldColor.visibleWhen(this.slayer::get).revealedBy(this.slayer);
      this.bossColor.visibleWhen(this.slayer::get).revealedBy(this.slayer);
      this.quaziiColor.visibleWhen(this.slayer::get).revealedBy(this.slayer);
      this.typhoeusColor.visibleWhen(this.slayer::get).revealedBy(this.slayer);
      this.seraphColor.visibleWhen(this.slayer::get).revealedBy(this.slayer);
      this.bloodfiendColor.visibleWhen(this.slayer::get).revealedBy(this.slayer);
      this.healthBar.visibleWhen(this.style::labelsOn).revealedBy(this.style.labelsSetting());
   }

   public EspList mobs() {
      return this.mobs;
   }

   public static boolean hidesTag(int entityId) {
      MobEspModule module = I;
      return module != null && module.isEnabled() && module.hiddenTags.contains(entityId);
   }

   public static String looked() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity living && !(living instanceof Player)) {
         Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(living.getType());
         return id == null ? null : id.getPath();
      } else {
         return null;
      }
   }

   private void addLooked() {
      this.mobs.add(looked());
   }

   @EventHandler
   private void onRender2D(WorldOverlayEvent event) {
      this.drawOverlay(event);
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
   private void drawOverlay(WorldOverlayEvent event) {
      this.marked = Map.of();
      this.hiddenTags = Set.of();
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      if (level != null && self != null && Screens.worldOverlaysVisible() && !minecraft.options.hideGui) {
         Set<String> list = this.mobs.ids();
         List<SlayerBoss$Sighting> sightings = this.slayer.get() ? SlayerBoss.sightings() : List.of();
         if (!sightings.isEmpty() || !list.isEmpty()) {
            WorldRender$View view = WorldRender.camera();
            if (view != null) {
               float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
               Vec3 eye = self.getPosition(partialTick);
               double maxDist = this.range.get();
               float stroke = this.style.lineWidth();
               float size = this.style.textSize();
               SlayerBoss$Attunement shield = SlayerBoss.attunement();
               this.style.ring(view);
               Map<Integer, Integer> next = new HashMap();
               Set<Integer> hidden = new HashSet();
               if (!list.isEmpty()) {
                  this.drawList(level, self, view, eye, maxDist, stroke, partialTick, list, next);
               }

               for (SlayerBoss$Sighting sighting : sightings) {
                  if (!this.onlyMine.get() || sighting.mine()) {
                     AABB bounds3d = EspStyle.interpolated(sighting.body(), partialTick);
                     double distance = eye.distanceTo(bounds3d.getCenter());
                     if (!(distance > maxDist) && (this.throughWalls.get() || WorldRender.lineOfSight(sighting.body().getId(), bounds3d))) {
                        SlayerBoss$Attunement worn = sighting.part() == SlayerBoss$Part.BLOODFIEND ? null : shield;
                        int argb = this.colourOf(sighting, worn);
                        if (sighting.immune()) {
                           argb = WorldRender.fade(argb, 0.45F);
                        }

                        double fraction = distance / Math.max(1.0, maxDist);
                        WorldRender$Bounds bounds = this.style.draw(view, bounds3d, argb, stroke, fraction);
                        if (bounds != null) {
                           this.style.tracer(view, bounds3d.getCenter(), argb, fraction);
                           if (this.style.labelsOn()) {
                              float cardTop = this.drawLabel(sighting, worn, bounds, argb, size, distance);
                              if (sighting.label() != null) {
                                 hidden.add(sighting.label().getId());
                              }

                              if (sighting.part() == SlayerBoss$Part.BLOODFIEND) {
                                 if (sighting.ownerLine() != null) {
                                    hidden.add(sighting.ownerLine().getId());
                                 }

                                 this.drawStatus(sighting, bounds, cardTop, size);

                                 for (Entity line : sighting.status()) {
                                    hidden.add(line.getId());
                                 }
                              }
                           }

                           next.put(sighting.body().getId(), argb);
                        }
                     }
                  }
               }

               this.marked = next;
               this.hiddenTags = hidden;
            }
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
   private void drawList(
      ClientLevel level,
      LocalPlayer self,
      WorldRender$View view,
      Vec3 eye,
      double maxDist,
      float stroke,
      float partialTick,
      Set<String> list,
      Map<Integer, Integer> next
   ) {
      boolean byName = this.matchNames.get();
      this.freshMatches(self, list);

      for (Entity entity : level.entitiesForRendering()) {
         MobEspModule.Found found = this.foundFor(entity, list, byName);
         if (found != NOTHING) {
            LivingEntity body;
            if (entity instanceof ArmorStand stand) {
               if (!(level.getEntity(stand.getId() - 1) instanceof LivingEntity below) || below instanceof Player || below instanceof ArmorStand) {
                  continue;
               }

               body = below;
            } else {
               body = (LivingEntity)entity;
            }

            String key = found.key();
            String text = found.text();
            if (body != self && !next.containsKey(body.getId())) {
               AABB box = EspStyle.interpolated(body, partialTick);
               double dist = eye.distanceTo(box.getCenter());
               if (!(dist > maxDist) && (this.throughWalls.get() || WorldRender.lineOfSight(body.getId(), box))) {
                  int argb = this.mobs.colourOf(key);
                  next.put(body.getId(), argb);
                  double fraction = dist / Math.max(1.0, maxDist);
                  WorldRender$Bounds bounds = this.style.draw(view, box, argb, stroke, fraction);
                  if (bounds != null) {
                     this.style.tracer(view, box.getCenter(), argb, fraction);
                     if (this.style.labelsOn()) {
                        this.style.label(bounds, text, argb, dist);
                     }
                  }
               }
            }
         }
      }
   }

   private void freshMatches(LocalPlayer self, Set<String> list) {
      if (self.tickCount != this.matchesTick) {
         this.matchesTick = self.tickCount;
         this.matches.clear();
         listKeys = (String[])list.toArray(new String[0]);
         listWords = new String[listKeys.length];

         for (int i = 0; i < listKeys.length; i++) {
            listWords[i] = listKeys[i].replace('_', ' ');
         }
      }
   }

   private MobEspModule.Found foundFor(Entity entity, Set<String> list, boolean byName) {
      MobEspModule.Found known = (MobEspModule.Found)this.matches.get(entity.getId());
      if (known != null) {
         return known;
      } else {
         MobEspModule.Found found = NOTHING;
         if (entity instanceof ArmorStand stand) {
            String name = byName ? plain(stand.getCustomName()) : null;
            String key = name == null ? null : nameKey(name, list);
            if (key != null) {
               found = new MobEspModule.Found(key, name);
            }
         } else if (entity instanceof LivingEntity living && !(living instanceof Player)) {
            String key = match(living, list, byName);
            if (key != null) {
               found = new MobEspModule.Found(key, living.getDisplayName().getString());
            }
         }

         this.matches.put(entity.getId(), found);
         return found;
      }
   }

   private static String match(LivingEntity living, Set<String> list, boolean byName) {
      Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(living.getType());
      if (id != null && list.contains(id.getPath())) {
         return id.getPath();
      } else if (!byName) {
         return null;
      } else {
         String name = plain(living.getCustomName());
         return name == null ? null : nameKey(name, list);
      }
   }

   private static String plain(Component name) {
      return name == null ? null : ChatFormatting.stripFormatting(name.getString());
   }

   private static String nameKey(String name, Set<String> list) {
      String lower = name.toLowerCase(Locale.ROOT);
      String[] keys = listKeys;
      String[] words = listWords;

      for (int i = 0; i < keys.length; i++) {
         if (lower.contains(words[i])) {
            return keys[i];
         }
      }

      return null;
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
   private float drawLabel(SlayerBoss$Sighting sighting, SlayerBoss$Attunement shield, WorldRender$Bounds bounds, int argb, float size, double distance) {
      String text = this.title(sighting, shield, distance);
      float width = SkijaRenderer.textWidth(text, size);
      float padX = 3.0F;
      float padY = 1.5F;
      float barH = !this.healthBar.get() || !sighting.known() && !sighting.shielded() ? 0.0F : 1.5F;
      float panelW = width + padX * 2.0F;
      float panelH = size + padY * 2.0F + barH + (barH > 0.0F ? 1.5F : 0.0F);
      float left = bounds.centerX() - panelW / 2.0F;
      float top = bounds.minY() - panelH - 4.0F;
      SkijaRenderer.rect(left, top, panelW, panelH, 1711276032, 2.0F);
      SkijaRenderer.text(text, left + padX, top + padY, size, -1513236);
      if (barH > 0.0F) {
         float barY = top + panelH - padY - barH;
         float barW = panelW - padX * 2.0F;
         SkijaRenderer.rect(left + padX, barY, barW, barH, 1090519039, 0.75F);
         double filled = sighting.shielded() ? sighting.hitFraction() : sighting.fraction();
         SkijaRenderer.rect(left + padX, barY, barW * (float)filled, barH, argb, 0.75F);
      }

      return top;
   }

   private void drawStatus(SlayerBoss$Sighting sighting, WorldRender$Bounds bounds, float cardTop, float size) {
      if (!sighting.status().isEmpty()) {
         StringBuilder text = new StringBuilder();

         for (Entity line : sighting.status()) {
            String read = SlayerBoss.nametagText(line);
            if (read != null && !read.isBlank()) {
               if (!text.isEmpty()) {
                  text.append("  ");
               }

               text.append(read);
            }
         }

         if (!text.isEmpty()) {
            String shown = text.toString();
            float small = size * 0.9F;
            float width = SkijaRenderer.textWidth(shown, small);
            float padX = 3.0F;
            float padY = 1.5F;
            float panelW = width + padX * 2.0F;
            float panelH = small + padY * 2.0F;
            float left = bounds.centerX() - panelW / 2.0F;
            float top = cardTop - panelH - 2.0F;
            SkijaRenderer.rect(left, top, panelW, panelH, 1711276032, 2.0F);
            SkijaRenderer.text(shown, left + padX, top + padY, small, -1513236);
         }
      }
   }

   private String title(SlayerBoss$Sighting sighting, SlayerBoss$Attunement shield, double distance) {
      StringBuilder builder = new StringBuilder(sighting.part().wireName());
      if (sighting.tier() > 0) {
         builder.append(' ').append(roman(sighting.tier()));
      }

      if (sighting.shielded()) {
         builder.append("  ").append(sighting.hits()).append(" hits");
      } else if (sighting.known()) {
         builder.append("  ").append(Math.round(sighting.fraction() * 100.0)).append('%');
      }

      if (sighting.immune()) {
         builder.append("  IMMUNE");
      } else if (shield != null) {
         builder.append("  ").append(shield.label());
      }

      if (this.style.showsDistance()) {
         builder.append("  ").append(Math.round(distance)).append('m');
      }

      return builder.toString();
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private int colourOf(SlayerBoss$Sighting sighting, SlayerBoss$Attunement shield) {
      if (this.shieldColor.get() && shield != null) {
         return shield.argb();
      } else {
         return switch (1.$SwitchMap$com$notmeower$client$impl$utils$SlayerBoss$Part[sighting.part().ordinal()]) {
            case 1 -> this.bossColor.argb();
            case 2 -> this.quaziiColor.argb();
            case 3 -> this.typhoeusColor.argb();
            case 4 -> this.seraphColor.argb();
            case 5 -> this.bloodfiendColor.argb();
            default -> throw new MatchException(null, null);
         };
      }
   }

   private static String roman(int tier) {
      return switch (tier) {
         case 1 -> "I";
         case 2 -> "II";
         case 3 -> "III";
         case 4 -> "IV";
         case 5 -> "V";
         default -> "";
      };
   }

   private record Found(String key, String text) {
   }
}
