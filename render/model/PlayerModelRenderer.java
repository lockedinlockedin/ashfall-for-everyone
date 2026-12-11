package com.notmeower.client.render.model;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.notmeower.client.impl.modules.render.PlayerModelModule;
import com.notmeower.client.render.model.ModelFile.Bone;
import com.notmeower.client.render.model.ModelFile.Parsed;
import com.notmeower.client.render.model.ModelFile.Role;
import com.notmeower.client.render.model.PlayerModelRenderer.1;
import com.notmeower.client.render.model.PlayerModelRenderer.Faces;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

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
public final class PlayerModelRenderer {
   private static Parsed model;
   private static int[][] children = new int[0][];
   private static RenderType[] types = new RenderType[0];
   private static final List<Identifier> registered = new ArrayList();

   private PlayerModelRenderer() {
   }

   public static void load(Parsed parsed) throws IOException {
      List<NativeImage> images = new ArrayList();

      try {
         for (byte[] png : parsed.textures()) {
            images.add(NativeImage.read(png));
         }
      } catch (IOException var10) {
         images.forEach(NativeImage::close);
         throw var10;
      }

      release();
      RenderType[] made = new RenderType[images.size()];

      for (int i = 0; i < images.size(); i++) {
         Identifier id = Identifier.fromNamespaceAndPath("ashfall", "player_model/" + i);

         DynamicTexture texture;
         try {
            texture = new DynamicTexture(() -> "ashfall player model", (NativeImage)images.get(i));
         } catch (RuntimeException var9) {
            for (int rest = i; rest < images.size(); rest++) {
               ((NativeImage)images.get(rest)).close();
            }

            release();
            throw var9;
         }

         try {
            Minecraft.getInstance().getTextureManager().register(id, texture);
         } catch (RuntimeException var8) {
            texture.close();

            for (int rest = i + 1; rest < images.size(); rest++) {
               ((NativeImage)images.get(rest)).close();
            }

            release();
            throw var8;
         }

         registered.add(id);
         made[i] = RenderTypes.entityCutout(id);
      }

      int[][] kids = new int[parsed.bones().size()][];
      int[] counts = new int[kids.length];

      for (Bone bone : parsed.bones()) {
         if (bone.parent() >= 0) {
            counts[bone.parent()]++;
         }
      }

      for (int i = 0; i < kids.length; i++) {
         kids[i] = new int[counts[i]];
         counts[i] = 0;
      }

      for (int i = 0; i < kids.length; i++) {
         int parent = ((Bone)parsed.bones().get(i)).parent();
         if (parent >= 0) {
            kids[parent][counts[parent]++] = i;
         }
      }

      types = made;
      children = kids;
      model = parsed;
   }

   public static void release() {
      model = null;
      types = new RenderType[0];
      children = new int[0][];

      for (Identifier id : registered) {
         Minecraft.getInstance().getTextureManager().release(id);
      }

      registered.clear();
   }

   public static boolean loaded() {
      return model != null;
   }

   public static boolean draws(Object state) {
      if (model != null && state instanceof AvatarRenderState avatar && !avatar.isInvisible && PlayerModelModule.active()) {
         LocalPlayer player = Minecraft.getInstance().player;
         return player != null && avatar.id == player.getId();
      } else {
         return false;
      }
   }

   public static void submit(AvatarRenderState state, PoseStack poses, SubmitNodeCollector collector, int light, int overlay, int color) {
      Parsed worn = model;
      if (worn != null && !worn.bones().isEmpty()) {
         poses.pushPose();
         poses.translate(0.0F, 1.501F, 0.0F);
         poses.scale(-1.0F, -1.0F, 1.0F);
         float size = PlayerModelModule.size();
         poses.scale(size, size, size);
         draw(worn, 0, state, poses, collector, light, overlay, color, new Quaternionf());
         poses.popPose();
      }
   }

   private static void draw(
      Parsed worn, int index, AvatarRenderState state, PoseStack poses, SubmitNodeCollector collector, int light, int overlay, int color, Quaternionf scratch
   ) {
      Bone bone = (Bone)worn.bones().get(index);
      poses.pushPose();
      poses.translate(bone.x(), bone.y(), bone.z());
      if (limb(bone.role(), state, scratch)) {
         poses.mulPose(scratch);
      }

      if (bone.rest() != null) {
         poses.mulPose(bone.rest());
      }

      if (bone.scale() != null) {
         poses.scale(bone.scale().x, bone.scale().y, bone.scale().z);
      }

      float[][] quads = bone.quads();

      for (int t = 0; t < quads.length && t < types.length; t++) {
         if (quads[t] != null) {
            collector.submitCustomGeometry(poses, types[t], new Faces(quads[t], light, overlay, color));
         }
      }

      for (int child : children[index]) {
         draw(worn, child, state, poses, collector, light, overlay, color, scratch);
      }

      poses.popPose();
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static boolean limb(Role role, AvatarRenderState state, Quaternionf out) {
      if (role != Role.NONE && role != Role.BODY) {
         float swing = state.walkAnimationPos * 0.6662F;
         float amount = state.walkAnimationSpeed / (state.speedValue > 0.0F ? state.speedValue : 1.0F);
         float y = 0.0F;
         float z = 0.0F;
         float x;
         switch (1.$SwitchMap$com$notmeower$client$render$model$ModelFile$Role[role.ordinal()]) {
            case 1:
               x = state.xRot * (float) (Math.PI / 180.0);
               y = state.yRot * (float) (Math.PI / 180.0);
               break;
            case 2:
            case 3:
               boolean right = role == Role.RIGHT_ARM;
               x = Mth.cos(right ? swing + (float) Math.PI : swing) * 2.0F * amount * 0.5F;
               if (state.isPassenger) {
                  x += (float) (-Math.PI / 5);
               }

               float side = right ? 1.0F : -1.0F;
               z += side * (Mth.cos(state.ageInTicks * 0.09F) * 0.05F + 0.05F);
               x += side * (Mth.sin(state.ageInTicks * 0.067F) * 0.05F);
               break;
            case 4:
               x = Mth.cos(swing) * 1.4F * amount;
               if (state.isPassenger) {
                  x = -1.4137167F;
                  y = (float) (Math.PI / 10);
                  z = 0.07853982F;
               }
               break;
            case 5:
               x = Mth.cos(swing + (float) Math.PI) * 1.4F * amount;
               if (state.isPassenger) {
                  x = -1.4137167F;
                  y = (float) (-Math.PI / 10);
                  z = -0.07853982F;
               }
               break;
            default:
               return false;
         }

         out.rotationZYX(z, -y, -x);
         return true;
      } else {
         return false;
      }
   }
}
