package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.events.BlockUpdateEvent;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.ScoreboardUtils;
import com.notmeower.client.render.threed.EntityMarks;
import com.notmeower.client.render.threed.EntityMarks$Look;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class DojoQolModule extends Module {
   public static DojoQolModule I;
   private final BooleanSetting testOfForce = this.register(
      new BooleanSetting("Test of Force", true).describe("Stops your aura hitting the mobs that take points away.")
   );
   private final BooleanSetting mastery = this.register(new BooleanSetting("Mastery", true).describe("Aims and times the bow through Test of Mastery."));
   private final NumberSetting masteryPreshoot = this.register(
      new NumberSetting("Mastery Pre-Shoot", 0.0, 0.0, 350.0, 5.0, "ms").describe("How early the shot is released, in milliseconds. About your ping is right.")
   );
   private final MasteryTrial masteryTrial = new MasteryTrial();
   private final BooleanSetting discipline = this.register(
      new BooleanSetting("Test of Discipline", true).describe("Swaps to the sword the zombie in front of you wants. Works with any aura.")
   );
   private final NumberSetting disciplineSettle = this.register(
      new NumberSetting("Discipline Settle", 50.0, 0.0, 300.0, 10.0, "ms").describe("How long your aura waits to hit after a sword swap.")
   );
   private final DisciplineTrial disciplineTrial = new DisciplineTrial();
   private final BooleanSetting swiftness = this.register(
      new BooleanSetting("Auto Swiftness", true).describe("Walks and jumps the snake of blocks through Test of Swiftness for you.")
   );
   private final SwiftnessTrial swiftnessTrial = new SwiftnessTrial();
   private final BooleanSetting control = this.register(
      new BooleanSetting("Test of Control", true)
         .describe("Keeps your aim on the skeleton through Test of Control, and knocks the mobs it sends off the platform.")
   );
   private final NumberSetting controlLead = this.register(
      new NumberSetting("Control Lead", 50.0, 0.0, 400.0, 5.0, "ms")
         .describe("How far ahead of the skeleton to look. About your ping is right; 0 looks straight at its head.")
   );
   private final ControlTrial controlTrial = new ControlTrial();
   private static boolean marksRegistered;
   private static final EntityMarks$Look CONTROL_OUTLINE = new EntityMarks$Look(-11141291, true, false, false, 0);
   private static final int CONTROL_BOX = -1;
   private static final String FORCE = "challenge: force";
   private static final String MASTERY = "mastery";
   private static final String DISCIPLINE = "discipline";
   private static final String SWIFTNESS = "swiftness";
   private static final double TAG_LIFT = 2.4;
   private static final double TAG_REACH = 0.6;
   private static final int LAVA_RINGS = 8;
   private static long cachedAt = Long.MIN_VALUE;
   private static final Map<Integer, Integer> lavaRings = new HashMap();

   @EventHandler
   private void onOverlay(WorldOverlayEvent event) {
      if (this.control.get()) {
         Minecraft minecraft = Minecraft.getInstance();
         Vec3 look = this.controlTrial.lookAt(minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true));
         WorldRender$View view = WorldRender.camera();
         if (look != null && view != null && minecraft.level != null) {
            Entity skeleton = minecraft.level.getEntity(this.controlTrial.skeletonId());
            double width = skeleton == null ? 0.6 : skeleton.getBbWidth();
            double height = skeleton == null ? 1.99 : skeleton.getBbHeight();
            double eye = skeleton == null ? 1.74 : skeleton.getEyeHeight();
            AABB box = new AABB(look.x - width / 2.0, look.y - eye, look.z - width / 2.0, look.x + width / 2.0, look.y - eye + height, look.z + width / 2.0);
            WorldRender.box(view, box, -1, 1.5F, 0.08F);
         }
      }
   }

   public DojoQolModule() {
      super("Dojo QoL", "Helps with certain dojo challenges", Category.SKYBLOCK_MISC, -1);
      I = this;
      this.masteryPreshoot.visibleWhen(this.mastery::get);
      this.controlLead.visibleWhen(this.control::get);
      if (!marksRegistered) {
         marksRegistered = true;
         EntityMarks.register(entity -> I != null && I.isEnabled() && I.control.get() && entity.getId() == I.controlTrial.skeletonId() ? CONTROL_OUTLINE : null);
      }

      this.disciplineSettle.visibleWhen(this.discipline::get);
   }

   @Override
   protected void onDisable() {
      this.masteryTrial.reset(Minecraft.getInstance(), this);
      this.swiftnessTrial.reset();
      this.controlTrial.reset();
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer() && this.control.get()) {
         this.controlTrial.chat(event.getMessage());
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.controlTrial.reset();
   }

   public static boolean masteryHoldingDraw() {
      return I != null && I.isEnabled() && I.mastery.get() && MasteryTrial.holdingDraw();
   }

   public static Input controlInput() {
      return I != null && I.isEnabled() && I.control.get() ? I.controlTrial.inputOverride() : null;
   }

   public static Input swiftnessInput() {
      return I != null && I.isEnabled() && I.swiftness.get() ? I.swiftnessTrial.inputOverride() : null;
   }

   public static boolean holdAttack(LivingEntity target) {
      if (I != null && I.isEnabled() && I.discipline.get() && ScoreboardUtils.contains("discipline")) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         return self != null && I.disciplineTrial.holdOff(minecraft, self, target, I.disciplineSettle.get());
      } else {
         return false;
      }
   }

   public static boolean avoid(Entity entity) {
      if (!forceRunning()) {
         return false;
      } else {
         Integer points = points(entity);
         return points != null && points < 0;
      }
   }

   public static Comparator<LivingEntity> order(Vec3 eye, double reach) {
      return !forceRunning()
         ? null
         : Comparator.comparing(entity -> eye.distanceTo(entity.position()) > reach)
            .thenComparing(Comparator.comparingInt(DojoQolModule::score).reversed())
            .thenComparingInt(DojoQolModule::lavaRing);
   }

   private static boolean forceRunning() {
      return I != null && I.isEnabled() && I.testOfForce.get() && ScoreboardUtils.contains("challenge: force");
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null) {
         if (this.mastery.get() && ScoreboardUtils.contains("mastery")) {
            this.masteryTrial.tick(minecraft, self, minecraft.level, this, this.masteryPreshoot.get());
         } else {
            this.masteryTrial.reset(minecraft, this);
         }

         if (this.discipline.get() && ScoreboardUtils.contains("discipline")) {
            this.disciplineTrial.tick(minecraft, self);
         }

         if (this.control.get()) {
            this.controlTrial.tick(minecraft, self, minecraft.level, this, this.controlLead.get());
         } else if (this.controlTrial.armed()) {
            this.controlTrial.reset();
         }

         if (this.swiftness.get() && ScoreboardUtils.contains("swiftness")) {
            this.swiftnessTrial.tick(self, minecraft.level);
         } else {
            this.swiftnessTrial.reset();
         }
      }
   }

   @EventHandler
   private void onBlockUpdate(BlockUpdateEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null && this.swiftness.get() && ScoreboardUtils.contains("swiftness")) {
         this.swiftnessTrial.blockChanged(minecraft.player, minecraft.level, event.pos(), event.oldState(), event.newState());
      }
   }

   private static int score(LivingEntity entity) {
      Integer points = points(entity);
      return points == null ? 0 : points;
   }

   static Integer points(Entity entity) {
      Integer own = parse(name(entity));
      if (own != null) {
         return own;
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         ClientLevel level = minecraft.level;
         if (level == null) {
            return null;
         } else {
            AABB above = new AABB(
               entity.getX() - 0.6,
               entity.getY() + entity.getBbHeight() * 0.5,
               entity.getZ() - 0.6,
               entity.getX() + 0.6,
               entity.getY() + 2.4,
               entity.getZ() + 0.6
            );

            for (Entity nearby : level.getEntities(entity, above)) {
               if (!(nearby instanceof LivingEntity) || nearby instanceof ArmorStand) {
                  Integer scored = parse(name(nearby));
                  if (scored != null) {
                     return scored;
                  }
               }
            }

            return null;
         }
      }
   }

   private static int lavaRing(Entity entity) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      if (level == null) {
         return 9;
      } else {
         long tick = level.getGameTime();
         if (tick != cachedAt) {
            cachedAt = tick;
            lavaRings.clear();
         }

         Integer known = (Integer)lavaRings.get(entity.getId());
         if (known != null) {
            return known;
         } else {
            int found = search(level, entity.blockPosition());
            lavaRings.put(entity.getId(), found);
            return found;
         }
      }
   }

   private static int search(ClientLevel level, BlockPos from) {
      MutableBlockPos cursor = new MutableBlockPos();

      for (int ring = 0; ring <= 8; ring++) {
         for (int dx = -ring; dx <= ring; dx++) {
            for (int dz = -ring; dz <= ring; dz++) {
               if (ring <= 0 || Math.abs(dx) == ring || Math.abs(dz) == ring) {
                  for (int dy = 0; dy >= -1; dy--) {
                     cursor.set(from.getX() + dx, from.getY() + dy, from.getZ() + dz);
                     if (level.getFluidState(cursor).is(FluidTags.LAVA)) {
                        return ring;
                     }
                  }
               }
            }
         }
      }

      return 9;
   }

   private static String name(Entity entity) {
      Component custom = entity.getCustomName();
      return custom == null ? null : custom.getString();
   }

   static Integer parse(String name) {
      if (name == null) {
         return null;
      } else {
         String text = name.toLowerCase(Locale.ROOT);
         int at = text.indexOf("pts");
         if (at < 0) {
            return null;
         } else {
            int end = at;

            while (end > 0 && Character.isWhitespace(text.charAt(end - 1))) {
               end--;
            }

            int start = end;

            while (start > 0 && Character.isDigit(text.charAt(start - 1))) {
               start--;
            }

            if (start == end) {
               return null;
            } else {
               boolean negative = start > 0 && text.charAt(start - 1) == '-';

               try {
                  int value = Integer.parseInt(text.substring(start, end));
                  return negative ? -value : value;
               } catch (NumberFormatException var7) {
                  return null;
               }
            }
         }
      }
   }
}
