package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.dungeon.api.BloodRoom;
import com.notmeower.client.impl.dungeon.api.BloodRoom$Mob;
import com.notmeower.client.impl.dungeon.api.DungeonPhase;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.api.PhaseTracker;
import com.notmeower.client.impl.dungeon.api.PhaseTracker$Start;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.DungeonPhaseEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.dungeons.BloodCampModule.Target;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.ServerClock;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Giant;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public class BloodCampModule extends Module {
   public static BloodCampModule I;
   private static final int ARRIVAL_TICKS = 40;
   private static final int AIM_AFTER_TICKS = 20;
   private static final int CLICK_GAP_TICKS = 2;
   private static final int FIRST_WAVE_SIZE = 4;
   private static final double REACH_SAFETY = 0.05;
   private static final double MAX_SURVIVAL_REACH = 3.0;
   private static final double TARGET_RADIUS_SQR = 36.0;
   private static final int BLOOD_MARKER_GREEN = 43520;
   private static final List<String> BOSS_NAMES = List.of("livid", "bonzo", "scarf", "professor", "thorn", "spirit bear");
   private final BooleanSetting solver = this.register(new BooleanSetting("Blood Solver", true).describe("Marks the predicted landing of every blood skull."));
   private final BooleanSetting targetEsp = this.register(new BooleanSetting("Blood Target ESP", true).describe("Highlights the blood mobs as they spawn."));
   private final BooleanSetting disableInInventory = this.register(
      new BooleanSetting("Disable In Inventory", true).describe("Stops while you have an inventory or a menu open.")
   );
   private final NumberSetting clickOffset = this.register(
      new NumberSetting("Blood Click Offset", 1.0, 0.0, 8.0, 1.0, " ticks").describe("How many ticks before a predicted landing to prepare its first click.")
   );
   private final BooleanSetting autoAim = this.register(
      new BooleanSetting("Blood Auto Aim", true).describe("Aims at the blood mob, or where its skull will land if it hasn't spawned yet.")
   );
   private final Map<Integer, Target> targetsBySkull = new HashMap();
   private final Map<Integer, Target> groundedTargets = new HashMap();
   private final Set<Integer> consumedSkulls = new HashSet();
   private final Set<Integer> stalledClicks = new HashSet();
   private final Set<Integer> watcherBodies = new HashSet();
   private final LinkedHashSet<Integer> firstWave = new LinkedHashSet();
   private boolean rotated;
   private boolean cueShown;
   private boolean firstPackStarted;
   private int lastClickTick = Integer.MIN_VALUE;
   private int aimedBodyId = -1;
   private int aimedBodyTick = Integer.MIN_VALUE;

   public BloodCampModule() {
      super("Blood Camp", "Automatically aims and kills blood mobs once they spawn", Category.DUNGEONS, -1);
      I = this;
   }

   @Override
   protected void onEnable() {
      this.clearTargets();
      this.rotated = false;
      this.cueShown = false;
      this.firstPackStarted = false;
      this.lastClickTick = Integer.MIN_VALUE;
   }

   @Override
   protected void onDisable() {
      this.clearTargets();
      this.dropAim();
   }

   public boolean solving() {
      return this.isEnabled() && this.solver.get();
   }

   public static boolean suppressingInput() {
      BloodCampModule camp = I;
      return camp != null && camp.isEnabled() && camp.rotated;
   }

   @EventHandler
   private void onPhase(DungeonPhaseEvent event) {
      if (event.getPhase() == DungeonPhase.PORTAL) {
         PhaseTracker$Start start = PhaseTracker.startOf(DungeonPhase.WATCHER);
         PhaseTracker$Start end = PhaseTracker.startOf(DungeonPhase.PORTAL);
         if (start.entered() && end.entered() && end.millis() >= start.millis()) {
            Chat.send(String.format(Locale.ROOT, "Blood took %.1fs", (end.millis() - start.millis()) / 1000.0));
            this.clearTargets();
            this.dropAim();
         }
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      ClientLevel level = minecraft.level;
      if (self != null && level != null) {
         if (!this.disableInInventory.get() || !self.hasContainerOpen() && minecraft.screen == null) {
            if (!BloodRoom.isInBlood()) {
               this.clearTargets();
               this.dropAim();
               this.cueShown = false;
            } else if (PhaseTracker.current() == DungeonPhase.PORTAL) {
               this.clearTargets();
               this.dropAim();
            } else {
               int now = BloodRoom.ticks();
               boolean cueReady = BloodRoom.killCueReady();
               if (cueReady && !this.cueShown) {
                  this.cueShown = true;
                  if (minecraft.gui != null) {
                     minecraft.gui.setTitle(Component.literal("KILL MOBS").withStyle(new ChatFormatting[]{ChatFormatting.RED, ChatFormatting.BOLD}));
                  }
               }

               List<BloodRoom$Mob> skulls = BloodRoom.active();
               List<BloodRoom$Mob> recentSkulls = BloodRoom.tracked()
                  .stream()
                  .filter(BloodRoom$Mob::moved)
                  .filter(skull -> now - skull.tickStarted() <= 80)
                  .toList();
               Map<Integer, LivingEntity> bodies = this.namedBodies(level, self);
               this.pruneTargets(level);
               this.fillFirstWave(bodies, recentSkulls);
               this.associate(recentSkulls, bodies, now);
               this.recoverGroundedBodies(recentSkulls, bodies, now);
               Target target = this.selectTarget(level, now);
               boolean groundedCueReady = this.firstWave.size() >= 4 && BloodRoom.killCueGroundedFallbackReady();
               if (target == null) {
                  this.aimAtLanding(self, skulls, now);
               } else {
                  LivingEntity body = (LivingEntity)level.getEntity(target.bodyId());
                  if (body != null && body.isAlive() && !body.isRemoved() && !this.isWatcherBody(body)) {
                     Vec3 aimPoint = body.getBoundingBox().getCenter().add(0.0, body.getBbHeight() * 0.25, 0.0);
                     boolean aiming = this.aim(self, aimPoint);
                     if (this.aimedBodyId != body.getId()) {
                        this.aimedBodyId = body.getId();
                        this.aimedBodyTick = now;
                     }

                     boolean headingSent = aiming && now > this.aimedBodyTick && this.serverRayPointsAt(self, body);
                     boolean stalled = ServerClock.stalled();
                     if (!stalled) {
                        this.stalledClicks.remove(body.getId());
                     }

                     boolean ready = this.firstWave.size() >= 4
                        && (cueReady || groundedCueReady)
                        && headingSent
                        && (!stalled || !this.stalledClicks.contains(body.getId()));
                     if (ready && (this.lastClickTick == Integer.MIN_VALUE || now - this.lastClickTick >= 2)) {
                        this.click(self, body, now, target);
                        if (stalled) {
                           this.stalledClicks.add(body.getId());
                        }
                     }
                  } else {
                     this.firstWave.remove(target.bodyId());
                     this.groundedTargets.remove(target.bodyId());
                     this.targetsBySkull.values().removeIf(mapped -> mapped.bodyId() == target.bodyId());
                     this.dropAim();
                  }
               }
            }
         } else {
            this.dropAim();
         }
      }
   }

   private void associate(List<BloodRoom$Mob> skulls, Map<Integer, LivingEntity> bodies, int now) {
      Set<Integer> claimed = new HashSet();
      claimed.addAll(this.firstWave);
      claimed.addAll(this.groundedTargets.keySet());

      for (Target target : this.targetsBySkull.values()) {
         claimed.add(target.bodyId());
      }

      for (BloodRoom$Mob skull : skulls) {
         if (!this.consumedSkulls.contains(skull.entity().getId())
            && skull.predictedPos() != null
            && !(now - skull.tickStarted() < 40.0 - this.clickOffset.get())) {
            LivingEntity closest = (LivingEntity)bodies.values()
               .stream()
               .filter(body -> !claimed.contains(body.getId()))
               .filter(body -> body.position().distanceToSqr(skull.predictedPos()) <= 36.0)
               .min(Comparator.comparingDouble(body -> body.position().distanceToSqr(skull.predictedPos())))
               .orElse(null);
            if (closest != null) {
               boolean isFirst = this.firstWave.contains(closest.getId());
               Target target = new Target(skull.entity().getId(), closest.getId(), isFirst, now);
               this.targetsBySkull.put(target.skullId(), target);
               this.consumedSkulls.add(target.skullId());
               claimed.add(target.bodyId());
            }
         }
      }
   }

   private void recoverGroundedBodies(List<BloodRoom$Mob> skulls, Map<Integer, LivingEntity> bodies, int now) {
      if (this.firstPackStarted) {
         Set<Integer> claimed = new HashSet(this.firstWave);
         claimed.addAll(this.groundedTargets.keySet());

         for (Target target : this.targetsBySkull.values()) {
            claimed.add(target.bodyId());
         }

         bodies.values()
            .stream()
            .filter(body -> !claimed.contains(body.getId()))
            .sorted(Comparator.comparingInt(Entity::getId))
            .forEach(
               body -> {
                  BloodRoom$Mob source = (BloodRoom$Mob)skulls.stream()
                     .filter(skull -> !this.consumedSkulls.contains(skull.entity().getId()))
                     .min(Comparator.comparingInt(BloodRoom$Mob::tickStarted))
                     .orElse(null);
                  int skullId = source == null ? -1 : source.entity().getId();
                  if (skullId >= 0) {
                     this.consumedSkulls.add(skullId);
                  }

                  this.groundedTargets.put(body.getId(), new Target(skullId, body.getId(), false, now));
                  claimed.add(body.getId());
               }
            );
      }
   }

   private void fillFirstWave(Map<Integer, LivingEntity> bodies, List<BloodRoom$Mob> recentSkulls) {
      if (!this.firstPackStarted && (!recentSkulls.isEmpty() || BloodRoom.killCueScheduled() && !bodies.isEmpty())) {
         this.firstPackStarted = true;
      }

      if (this.firstPackStarted && this.firstWave.size() < 4) {
         bodies.values()
            .stream()
            .filter(body -> !this.firstWave.contains(body.getId()))
            .sorted(Comparator.comparingInt(Entity::getId))
            .limit(4 - this.firstWave.size())
            .forEach(body -> this.firstWave.add(body.getId()));
      }
   }

   private Target selectTarget(ClientLevel level, int now) {
      for (int bodyId : this.firstWave) {
         if (level.getEntity(bodyId) instanceof LivingEntity living && living.isAlive() && !living.isRemoved()) {
            return new Target(-1, bodyId, true, now);
         }
      }

      Target predicted = (Target)this.targetsBySkull
         .values()
         .stream()
         .filter(target -> target != null && !target.firstWave())
         .filter(target -> level.getEntity(target.bodyId()) instanceof LivingEntity livingx && livingx.isAlive() && !livingx.isRemoved())
         .min(Comparator.comparingInt(Target::mappedTick))
         .orElse(null);
      Target grounded = (Target)this.groundedTargets
         .values()
         .stream()
         .filter(target -> level.getEntity(target.bodyId()) instanceof LivingEntity livingx && livingx.isAlive() && !livingx.isRemoved())
         .min(Comparator.comparingInt(Target::mappedTick))
         .orElse(null);
      if (predicted == null) {
         return grounded;
      } else {
         return grounded != null && predicted.mappedTick() > grounded.mappedTick() ? grounded : predicted;
      }
   }

   private void aimAtLanding(LocalPlayer self, List<BloodRoom$Mob> skulls, int now) {
      if (!this.autoAim.get()) {
         this.dropAim();
      } else {
         for (BloodRoom$Mob skull : skulls) {
            if (skull.predictedPos() != null && now - skull.tickStarted() >= 20) {
               this.aim(self, skull.predictedPos().add(0.0, 1.0, 0.0));
               return;
            }
         }

         this.dropAim();
      }
   }

   private boolean aim(LocalPlayer self, Vec3 point) {
      if (!this.autoAim.get()) {
         this.dropAim();
         return false;
      } else {
         float[] look = RotationUtils.look(self.getEyePosition(), point);
         if (SilentAim.set(RotationUtils.continuous(self, look[0]), look[1], this, false)) {
            this.rotated = true;
            return true;
         } else {
            return false;
         }
      }
   }

   private boolean serverRayReaches(LocalPlayer self, LivingEntity body) {
      Vec3 eye = SilentAim.sentEye(self);
      double reach = Math.min(3.0, self.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE)) - 0.05;
      return !(reach <= 0.0) && !(eye.distanceTo(RotationUtils.closestPoint(body.getBoundingBox(), eye)) > reach)
         ? this.serverRayIntersects(self, body, reach)
         : false;
   }

   private boolean serverRayPointsAt(LocalPlayer self, LivingEntity body) {
      Vec3 eye = SilentAim.sentEye(self);
      double rayLength = eye.distanceTo(body.getBoundingBox().getCenter()) + body.getBbWidth() + body.getBbHeight() + 1.0;
      return this.serverRayIntersects(self, body, rayLength);
   }

   private boolean serverRayIntersects(LocalPlayer self, LivingEntity body, double rayLength) {
      AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
      Vec3 eye = SilentAim.sentEye(self);
      Vec3 end = eye.add(RotationUtils.dir(sent.ashfall$lastSentYRot(), sent.ashfall$lastSentXRot()).scale(rayLength));
      return body.getBoundingBox().inflate(0.02).clip(eye, end).isPresent();
   }

   private void click(LocalPlayer self, LivingEntity body, int now, Target target) {
      Minecraft minecraft = Minecraft.getInstance();
      boolean direct = minecraft.gameMode != null && this.serverRayReaches(self, body);
      if (direct) {
         minecraft.gameMode.attack(self, body);
      }

      self.swing(InteractionHand.MAIN_HAND);
      this.lastClickTick = now;
   }

   private Map<Integer, LivingEntity> namedBodies(ClientLevel level, LocalPlayer self) {
      Map<Integer, LivingEntity> bodies = new HashMap();
      List<ArmorStand> nameplates = new ArrayList();

      for (Entity entity : level.entitiesForRendering()) {
         if (entity instanceof ArmorStand stand && stand.getCustomName() != null) {
            nameplates.add(stand);
            String name = ChatFormatting.stripFormatting(stand.getCustomName().getString()).toLowerCase(Locale.ROOT);
            if ((name.contains("watcher") || name.contains("watchful"))
               && level.getEntity(stand.getId() - 1) instanceof LivingEntity body
               && this.isBloodBody(body, self, stand)) {
               this.watcherBodies.add(body.getId());
            }
         }
      }

      List<LivingEntity> candidates = new ArrayList();

      for (Entity entityx : level.entitiesForRendering()) {
         if (entityx instanceof LivingEntity body
            && (body instanceof Player || body instanceof Zombie || body instanceof Giant)
            && body != self
            && body.isAlive()
            && !body.isRemoved()
            && !this.isWatcherBody(body)
            && this.insideBloodRoom(body)) {
            candidates.add(body);
         }
      }

      for (ArmorStand standx : nameplates) {
         String name = ChatFormatting.stripFormatting(standx.getCustomName().getString()).trim();
         if (this.eligibleNameplate(standx.getCustomName(), name) && this.insideBloodRoom(standx)) {
            if (level.getEntity(standx.getId() - 1) instanceof LivingEntity body
               && this.isBloodBody(body, self, standx)
               && !this.isWatcherBody(body)
               && this.insideBloodRoom(body)) {
               bodies.put(body.getId(), body);
            } else {
               LivingEntity closest = null;
               double closestDistance = Double.MAX_VALUE;

               for (LivingEntity body : candidates) {
                  if (this.isBloodBody(body, self, standx)) {
                     double x = body.getX() - standx.getX();
                     double z = body.getZ() - standx.getZ();
                     if (!(x * x + z * z > 0.5625)) {
                        double distance = body.position().distanceToSqr(standx.position());
                        if (distance < closestDistance) {
                           closest = body;
                           closestDistance = distance;
                        }
                     }
                  }
               }

               if (closest != null) {
                  bodies.put(closest.getId(), closest);
               }
            }
         }
      }

      return bodies;
   }

   private boolean eligibleNameplate(Component component, String plain) {
      String lower = plain.toLowerCase(Locale.ROOT);
      if (!lower.contains("watchful") && !lower.contains("watcher") && !lower.equals("armor stand")) {
         return BOSS_NAMES.stream().anyMatch(lower::contains) ? true : this.hasBloodMarker(component);
      } else {
         return false;
      }
   }

   private boolean insideBloodRoom(Entity entity) {
      Room room = DungeonScanner.current();
      return room != null && "Blood".equals(room.data().name()) && room.cells().contains(DungeonScanner.cellCentre(entity.getBlockX(), entity.getBlockZ()));
   }

   private boolean isBloodBody(LivingEntity body, LocalPlayer self, ArmorStand stand) {
      if ((body instanceof Player || body instanceof Zombie || body instanceof Giant)
         && body != self
         && body.isAlive()
         && !body.isRemoved()
         && !(body.getY() > stand.getY())
         && !(stand.getY() - body.getY() > body.getBbHeight() + 2.5)) {
         double x = body.getX() - stand.getX();
         double z = body.getZ() - stand.getZ();
         return x * x + z * z <= 0.5625;
      } else {
         return false;
      }
   }

   private boolean isWatcherBody(LivingEntity body) {
      String name = ChatFormatting.stripFormatting(body.getName().getString()).toLowerCase(Locale.ROOT);
      return this.watcherBodies.contains(body.getId()) || name.contains("watcher") || name.contains("watchful");
   }

   private boolean hasBloodMarker(Component component) {
      TextColor colour = component.getStyle().getColor();
      if (colour != null && (colour.getValue() & 16777215) == 43520) {
         return true;
      } else {
         for (Component child : component.getSiblings()) {
            if (this.hasBloodMarker(child)) {
               return true;
            }
         }

         return false;
      }
   }

   private void pruneTargets(ClientLevel level) {
      this.targetsBySkull
         .entrySet()
         .removeIf(entry -> !(level.getEntity(((Target)entry.getValue()).bodyId()) instanceof LivingEntity living && !living.isRemoved() && living.isAlive()));
      this.groundedTargets
         .entrySet()
         .removeIf(entry -> !(level.getEntity((Integer)entry.getKey()) instanceof LivingEntity living && !living.isRemoved() && living.isAlive()));
   }

   private void clearTargets() {
      this.targetsBySkull.clear();
      this.groundedTargets.clear();
      this.consumedSkulls.clear();
      this.stalledClicks.clear();
      this.watcherBodies.clear();
      this.firstWave.clear();
      this.firstPackStarted = false;
      this.lastClickTick = Integer.MIN_VALUE;
      this.aimedBodyId = -1;
      this.aimedBodyTick = Integer.MIN_VALUE;
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (this.targetEsp.get() && this.isEnabled() && BloodRoom.isInBlood()) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         ClientLevel level = minecraft.level;
         WorldRender$View view = WorldRender.camera();
         if (self != null && level != null && view != null) {
            Set<Integer> ids = new HashSet(this.firstWave);

            for (Target target : this.targetsBySkull.values()) {
               ids.add(target.bodyId());
            }

            ids.addAll(this.groundedTargets.keySet());

            for (int id : ids) {
               if (level.getEntity(id) instanceof LivingEntity body && !body.isRemoved() && !this.isWatcherBody(body)) {
                  int color = this.firstWave.contains(id) ? -16711681 : -65281;
                  WorldRender.box(view, body.getBoundingBox().inflate(0.12), color, 2.0F, 0.13F);
                  WorldRender.line(view, self.getEyePosition(), body.getBoundingBox().getCenter(), color, 1.3F);
               }
            }
         }
      }
   }

   private void dropAim() {
      if (this.rotated) {
         SilentAim.release(this);
         this.rotated = false;
      }
   }
}
