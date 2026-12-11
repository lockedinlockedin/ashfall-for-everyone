package com.notmeower.client.impl.modules.slayer;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.rift.EasedAim;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SkinHeads;
import com.notmeower.client.impl.utils.VanillaClick;
import com.notmeower.client.impl.utils.VanillaClick.Result;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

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
class AutoCandle {
   static final String SPRING = "77f7a7bc8ac86f23ca7bf98afeb76960227e1832fe209a3026f6ceb8bde74f54";
   private static final double REACH = 2.9;
   private static final int CLICK_EVERY = 2;
   private final EasedAim aim = new EasedAim(this);
   private Entity spring;
   private boolean left = true;
   private int sinceClick;
   private int clicks;

   boolean active() {
      return this.spring != null;
   }

   int clicks() {
      return this.clicks;
   }

   void yieldAim() {
      this.aim.release();
   }

   void reset() {
      this.aim.release();
      this.spring = null;
      this.sinceClick = 0;
   }

   void tick(Minecraft minecraft, LocalPlayer self, boolean fight, boolean handBusy) {
      Entity found = fight ? nearest(minecraft, self) : null;
      if (found == null) {
         if (this.spring != null) {
            Logger.info("auto candle: spring gone after " + this.clicks + " click(s)");
         }

         this.reset();
      } else {
         if (this.spring == null) {
            Logger.info("auto candle: spring at " + found.blockPosition().toShortString());
         }

         this.spring = found;
         Vec3 eye = self.getEyePosition();
         Vec3 centre = found.getBoundingBox().getCenter();
         float sentYaw = SilentAim.sentYaw(self);
         float sentPitch = SilentAim.sentPitch(self);
         if (!handBusy || !SilentAim.active() || SilentAim.heldBy(this)) {
            if (!handBusy && ++this.sinceClick >= 2 && SilentAim.heldBy(this)) {
               SilentAim.set(sentYaw, sentPitch, this, true);
               boolean useLeft = this.left || !VanillaClick.ready(minecraft);
               Result result = useLeft
                  ? VanillaClick.leftClick(minecraft, self, AutoCandle::onSpring)
                  : VanillaClick.rightClick(minecraft, self, AutoCandle::onSpring);
               if (result.clicked()) {
                  this.clicks++;
                  this.sinceClick = 0;
                  this.left = !useLeft;
               } else {
                  this.aim.step(eye, centre, sentYaw, sentPitch, 0.6F);
               }
            } else {
               this.aim.step(eye, centre, sentYaw, sentPitch, 0.6F);
            }
         }
      }
   }

   private static boolean onSpring(HitResult pick) {
      return pick instanceof EntityHitResult hit && hit.getEntity() instanceof ArmorStand stand && isSpring(stand);
   }

   private static Entity nearest(Minecraft minecraft, LocalPlayer self) {
      if (minecraft.level == null) {
         return null;
      } else {
         Vec3 eye = self.getEyePosition();
         Entity best = null;
         double bestDistance = 8.41;

         for (Entity entity : minecraft.level.getEntities(self, self.getBoundingBox().inflate(4.9), other -> other instanceof ArmorStand)) {
            if (isSpring((ArmorStand)entity)) {
               AABB box = entity.getBoundingBox();
               double distance = box.distanceToSqr(eye);
               if (distance <= bestDistance && box.getSize() > 0.0) {
                  bestDistance = distance;
                  best = entity;
               }
            }
         }

         return best;
      }
   }

   static boolean isSpring(ArmorStand stand) {
      ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
      if (!head.is(Items.PLAYER_HEAD)) {
         return false;
      } else {
         ResolvableProfile profile = (ResolvableProfile)head.get(DataComponents.PROFILE);
         String url = profile == null ? null : SkinHeads.urlFrom(profile.partialProfile());
         return url != null && url.endsWith("77f7a7bc8ac86f23ca7bf98afeb76960227e1832fe209a3026f6ceb8bde74f54");
      }
   }
}
