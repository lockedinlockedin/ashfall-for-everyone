package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.ServerTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.events.WorldEvent$Unload;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.render.FairySoulsModule.Marker;
import com.notmeower.client.impl.modules.render.FairySoulsModule.Soul;
import com.notmeower.client.impl.utils.BlockInteraction;
import com.notmeower.client.impl.utils.EspStyle;
import com.notmeower.client.impl.utils.FairySouls;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$Bounds;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class FairySoulsModule extends Module {
   private static final Pattern LEGACY_CODE = Pattern.compile("(?i)§[0-9A-FK-OR]");
   private static final String FOUND = "SOUL! You found a Fairy Soul!";
   private static final String ALREADY = "You have already found that Fairy Soul!";
   private static final double PICKUP_RANGE_SQ = 100.0;
   public static final String DEBUG = "fairysouls";
   private static final double SOUL_RADIUS_SQ = 4.0;
   private static final int INTERACT_COOLDOWN_TICKS = 15;
   private final EspStyle style = new EspStyle("3D", 25.0, 1.5, 20.0, true).withoutModel();
   private final RgbSetting colour;
   private final NumberSetting nearby;
   private final BooleanSetting beam;
   private final NumberSetting beamHeight;
   private final BooleanSetting showFound;
   private final ActionSetting markFound;
   private final ActionSetting markMissing;
   private final BooleanSetting aura;
   private final NumberSetting auraRange;
   private List<String> keys;
   private List<Soul> here;
   private final List<Marker> shown;
   private BlockPos lastPos;
   public static FairySoulsModule I;
   private final Set<UUID> clicked;
   private final Set<UUID> unclickable;
   private int pending;

   public FairySoulsModule() {
      super("Fairy Souls", "Fairy soul waypoints and aura", Category.SKYBLOCK_MISC, -1);

      for (Setting<?> row : this.style.settings()) {
         this.register(row);
      }

      this.colour = this.register(new RgbSetting("Soul colour", -5752370).describe("The colour a soul is marked in."));
      this.nearby = this.register(new NumberSetting("Nearby souls", 15.0, 1.0, 40.0, 1.0).describe("How many of the closest souls are marked at once."));
      this.beam = this.register(new BooleanSetting("Beam", true).describe("Draws a beam up from each soul so it is visible from a distance."));
      this.beamHeight = this.register(new NumberSetting("Beam height", 24.0, 4.0, 96.0, 4.0, "m").describe("How tall that beam is."));
      this.showFound = this.register(new BooleanSetting("Show collected", false).describe("Also marks souls you already collected."));
      this.markFound = this.register(
         new ActionSetting("Mark island collected", "Mark", () -> this.markAll(true))
            .armedWhen(() -> !this.keys.isEmpty())
            .describe("Marks every soul on this island as already found.")
      );
      this.markMissing = this.register(
         new ActionSetting("Reset island", "Reset", () -> this.markAll(false))
            .armedWhen(() -> !this.keys.isEmpty())
            .describe("Forgets what you have found on this island.")
      );
      this.aura = this.register(new BooleanSetting("Aura", false).describe("Grabs a soul on its own when you get close enough."));
      this.auraRange = this.register(new NumberSetting("Aura range", 3.0, 1.0, 4.0, 0.1, "m").describe("How close you have to be for that."));
      this.keys = List.of();
      this.here = List.of();
      this.shown = new ArrayList();
      this.clicked = new HashSet();
      this.unclickable = new HashSet();
      this.beamHeight.visibleWhen(this.beam::get).revealedBy(this.beam);
      this.auraRange.visibleWhen(this.aura::get).revealedBy(this.aura);
      this.nearby.onChange(() -> this.lastPos = null);
      this.showFound.onChange(() -> this.lastPos = null);
      I = this;
   }

   public int soulsHere() {
      return this.here.size();
   }

   @Override
   protected void onEnable() {
      this.keys = List.of();
      this.lastPos = null;
   }

   @Override
   protected void onDisable() {
      this.forget();
   }

   @EventHandler
   private void onWorldLoad(WorldEvent$Load event) {
      this.forget();
   }

   @EventHandler
   private void onWorldUnload(WorldEvent$Unload event) {
      this.forget();
   }

   private void forget() {
      this.keys = List.of();
      this.here = List.of();
      this.shown.clear();
      this.lastPos = null;
      this.clicked.clear();
      this.unclickable.clear();
      this.pending = 0;
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      if (this.aura.get() && !this.here.isEmpty() && this.pending <= 0) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         MultiPlayerGameMode gameMode = minecraft.gameMode;
         if (self != null && gameMode != null && minecraft.level != null) {
            if (minecraft.screen == null && !self.hasContainerOpen() && !BlockInteraction.active()) {
               if (LocationUtils.inSkyblock()) {
                  Vec3 eye = sentEye(self);
                  Entity target = null;
                  double best = this.auraRange.get();

                  for (Entity entity : minecraft.level.entitiesForRendering()) {
                     if (entity instanceof ArmorStand stand && !this.clicked.contains(stand.getUUID())) {
                        double distance = Math.sqrt(stand.getBoundingBox().distanceToSqr(eye));
                        if (!(distance >= best) && this.isSoul(stand)) {
                           best = distance;
                           target = stand;
                        }
                     }
                  }

                  if (target != null) {
                     AABB box = target.getBoundingBox();
                     Optional<Vec3> hit = box.clip(self.getEyePosition(), box.getCenter());
                     if (hit.isEmpty()) {
                        if (this.unclickable.add(target.getUUID())) {
                           Logger.info(
                              "fairy soul aura: no hit point, stand="
                                 + target.blockPosition().toShortString()
                                 + " box="
                                 + String.format("%.3fx%.3fx%.3f", box.getXsize(), box.getYsize(), box.getZsize())
                           );
                        }
                     } else {
                        gameMode.interact(self, target, new EntityHitResult(target, (Vec3)hit.get()), InteractionHand.MAIN_HAND);
                        this.clicked.add(target.getUUID());
                        this.pending = 15;
                        Logger.info(
                           "fairy soul aura: clicked, stand="
                              + target.blockPosition().toShortString()
                              + " distance="
                              + String.format("%.2f", best)
                              + " box="
                              + String.format("%.3fx%.3fx%.3f", box.getXsize(), box.getYsize(), box.getZsize())
                        );
                     }
                  }
               }
            } else {
               Debug.state("fairysouls", "aura", "standing down: the player owns this tick");
            }
         }
      }
   }

   @EventHandler
   private void onServerTick(ServerTickEvent event) {
      if (this.pending > 0) {
         this.pending--;
      }
   }

   private boolean isSoul(ArmorStand stand) {
      ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
      BlockPos at = stand.blockPosition();
      FairySouls.reportHead(head, at);
      if (FairySouls.isSoulHead(head)) {
         return true;
      } else {
         for (Soul soul : this.here) {
            if (soul.at().distSqr(at) <= 4.0 && !FairySouls.isFound(soul.key(), soul.index())) {
               return true;
            }
         }

         return false;
      }
   }

   private static Vec3 sentEye(LocalPlayer self) {
      AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
      return new Vec3(sent.ashfall$lastSentX(), sent.ashfall$lastSentY() + self.getEyeHeight(), sent.ashfall$lastSentZ());
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null) {
         if (!LocationUtils.inSkyblock()) {
            if (!this.keys.isEmpty()) {
               this.forget();
            }
         } else {
            List<String> resolved = FairySouls.keysFor(LocationUtils.currentArea(), LocationUtils.areaName());
            if (!resolved.equals(this.keys)) {
               this.keys = resolved;
               this.rebuild();
               this.refresh(player, true);
            } else {
               this.refresh(player, false);
            }
         }
      }
   }

   private void rebuild() {
      List<Soul> souls = new ArrayList();

      for (String key : this.keys) {
         List<BlockPos> list = FairySouls.at(key);

         for (int i = 0; i < list.size(); i++) {
            souls.add(new Soul(key, i, (BlockPos)list.get(i)));
         }
      }

      this.here = List.copyOf(souls);
   }

   private void refresh(LocalPlayer player, boolean force) {
      BlockPos pos = player.blockPosition();
      if (force || !pos.equals(this.lastPos)) {
         this.lastPos = pos;
         this.shown.clear();
         if (!this.here.isEmpty()) {
            boolean withCollected = this.showFound.get();
            List<Marker> candidates = new ArrayList();

            for (Soul soul : this.here) {
               boolean collected = FairySouls.isFound(soul.key(), soul.index());
               if (withCollected || !collected) {
                  candidates.add(new Marker(soul.at(), collected));
               }
            }

            candidates.sort(Comparator.comparingDouble(marker -> marker.at().distSqr(pos)));
            this.shown.addAll(candidates.subList(0, Math.min(candidates.size(), (int)this.nearby.get())));
         }
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer() && !this.here.isEmpty()) {
         String line = LEGACY_CODE.matcher(event.getMessage()).replaceAll("").trim();
         if (line.equals("SOUL! You found a Fairy Soul!") || line.equals("You have already found that Fairy Soul!")) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player != null) {
               BlockPos pos = player.blockPosition();
               Soul nearest = null;
               double best = 100.0;

               for (Soul soul : this.here) {
                  double distance = soul.at().distSqr(pos);
                  if (distance < best) {
                     best = distance;
                     nearest = soul;
                  }
               }

               if (nearest != null) {
                  FairySouls.markFound(nearest.key(), nearest.index());
                  this.refresh(player, true);
               }
            }
         }
      }
   }

   private void markAll(boolean asFound) {
      if (this.keys.isEmpty()) {
         Chat.send("No fairy souls on this island.");
      } else {
         int souls = 0;

         for (String key : this.keys) {
            FairySouls.markAll(key, asFound);
            souls += FairySouls.at(key).size();
         }

         LocalPlayer player = Minecraft.getInstance().player;
         if (player != null) {
            this.refresh(player, true);
         }

         Chat.send(souls + (asFound ? " fairy souls marked collected here." : " fairy souls marked missing here."));
      }
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && !this.shown.isEmpty() && !minecraft.options.hideGui && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
            Vec3 eye = player.getPosition(partialTick);
            double far = Math.max(1.0, Math.sqrt(((Marker)this.shown.get(this.shown.size() - 1)).at().distSqr(this.lastPos)));
            float height = (float)this.beamHeight.get();
            boolean drawBeam = this.beam.get();
            this.style.ring(view);

            for (Marker soul : this.shown) {
               Vec3 centre = soul.at().getCenter();
               double dist = eye.distanceTo(centre);
               double fraction = Math.min(1.0, dist / far);
               int argb = soul.collected() ? WorldRender.fade(this.colour.argb(), 0.33F) : this.colour.argb();
               if (drawBeam) {
                  WorldRender.line(view, centre, centre.add(0.0, height, 0.0), this.style.faded(argb, fraction), this.style.lineWidth());
               }

               WorldRender$Bounds bounds = this.style.draw(view, new AABB(soul.at()), argb, this.style.lineWidth(), fraction);
               if (bounds != null) {
                  this.style.tracer(view, centre, argb, fraction);
                  this.style.label(bounds, "Fairy Soul", argb, dist, true);
               }
            }
         }
      }
   }
}
