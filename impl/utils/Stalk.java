package com.notmeower.client.impl.utils;

import com.notmeower.client.impl.modules.render.PlayerEspModule;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.Render3D;
import com.notmeower.client.render.threed.Render3D.View;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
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
public final class Stalk {
   private static String target;
   private static final float THICKNESS = 1.5F;
   private static final int COLOUR = -4616961;
   private static final double FOOT_DROP = 0.35;

   private Stalk() {
   }

   public static String target() {
      return target;
   }

   public static String toggle(String name) {
      if (name != null && !name.isBlank()) {
         String wanted = name.strip();
         if (target != null && target.equalsIgnoreCase(wanted)) {
            target = null;
            return null;
         } else {
            target = wanted;
            return target;
         }
      } else {
         return null;
      }
   }

   public static void clear() {
      target = null;
   }

   public static boolean following(Player player) {
      return target != null && player != null && player.getGameProfile().name() != null && player.getGameProfile().name().equalsIgnoreCase(target);
   }

   public static void render() {
      if (target != null) {
         Minecraft minecraft = Minecraft.getInstance();
         ClientLevel level = minecraft.level;
         LocalPlayer self = minecraft.player;
         if (level != null && self != null && !minecraft.options.hideGui) {
            AbstractClientPlayer found = null;

            for (AbstractClientPlayer player : level.players()) {
               if (player != self && player.getGameProfile().name().equalsIgnoreCase(target)) {
                  found = player;
                  break;
               }
            }

            if (found != null) {
               float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
               Vec3 at = found.getPosition(partialTick).add(0.0, found.getBbHeight() / 2.0, 0.0);
               View view = Render3D.camera(minecraft);
               if (!(Render3D.depth(at.x, at.y, at.z, view) <= 0.05)) {
                  float[] to = Render3D.project(at.x, at.y, at.z, view);
                  PlayerEspModule.drawStalked(found);
                  float[] from = origin(minecraft, self, partialTick, view);
                  SkijaRenderer.line(from[0], from[1], to[0], to[1], 1.5F, -4616961);
               }
            }
         }
      }
   }

   private static float[] origin(Minecraft minecraft, LocalPlayer self, float partialTick, View view) {
      Vec3 under = self.getPosition(partialTick).subtract(0.0, 0.35, 0.0);
      return Render3D.depth(under.x, under.y, under.z, view) > 0.05
         ? Render3D.project(under.x, under.y, under.z, view)
         : new float[]{minecraft.getWindow().getGuiScaledWidth() / 2.0F, minecraft.getWindow().getGuiScaledHeight()};
   }
}
