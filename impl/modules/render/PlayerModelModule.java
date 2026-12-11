package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.PathSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.render.model.ModelFile;
import com.notmeower.client.render.model.ModelFile$Failure;
import com.notmeower.client.render.model.PlayerModelRenderer;
import com.notmeower.client.render.model.ModelFile.Parsed;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;

public class PlayerModelModule extends Module {
   public static PlayerModelModule I;
   private static final int HEAVY = 5000;
   private final PathSetting model = this.register(
      new PathSetting("Model", "", "Model", "bbmodel", "json", "gltf", "glb")
         .describe(
            "The model to wear instead of your own: a Blockbench .bbmodel, a Bedrock .geo.json, or a .gltf/.glb like the ones Sketchfab gives you. Only you see it."
         )
   );
   private final PathSetting texture = this.register(
      new PathSetting("Texture", "", "Image", "png")
         .describe("A picture for a model that doesn't carry its own, like most .geo.json files. A model with its own picture always uses that.")
   );
   private final NumberSetting size = this.register(
      new NumberSetting("Size", 1.0, 0.1, 4.0, 0.05).describe("How big the model is drawn. Your hitbox stays the same.")
   );
   private String builtFrom;

   public PlayerModelModule() {
      super("Player Model", "Wear a 3D model instead of your skin", Category.RENDER, -1);
      I = this;
   }

   public static boolean active() {
      return I != null && I.isEnabled() && PlayerModelRenderer.loaded();
   }

   public static float size() {
      return I == null ? 1.0F : (float)I.size.get();
   }

   @Override
   protected void onEnable() {
      this.builtFrom = null;
      this.reload();
   }

   @Override
   protected void onDisable() {
      PlayerModelRenderer.release();
      this.builtFrom = null;
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      this.reload();
   }

   private void reload() {
      String modelPath = unquoted(this.model.get().trim());
      String texturePath = unquoted(this.texture.get().trim());
      String key = modelPath + "\n" + texturePath;
      if (!key.equals(this.builtFrom)) {
         if (modelPath.isEmpty()) {
            this.builtFrom = key;
            PlayerModelRenderer.release();
            Chat.warn("Player model: choose a model file in its settings.");
         } else {
            Path modelFile;
            Path textureFile;
            try {
               modelFile = Path.of(modelPath);
               textureFile = texturePath.isEmpty() ? null : Path.of(texturePath);
            } catch (InvalidPathException var12) {
               this.builtFrom = key;
               PlayerModelRenderer.release();
               Chat.warn("Player model: that is not a file path: " + var12.getInput());
               return;
            }

            if (!Files.isRegularFile(modelFile, new LinkOption[0])) {
               this.builtFrom = key;
               PlayerModelRenderer.release();
               Chat.warn("Player model: there's no file at " + modelPath);
            } else if (textureFile != null && !Files.isRegularFile(textureFile, new LinkOption[0])) {
               this.builtFrom = key;
               PlayerModelRenderer.release();
               Chat.warn("Player model: there's no texture at " + texturePath);
            } else {
               Parsed parsed;
               try {
                  parsed = ModelFile.read(modelFile, textureFile);
               } catch (ModelFile$Failure var10) {
                  this.builtFrom = key;
                  PlayerModelRenderer.release();
                  Chat.warn("Player model: " + var10.getMessage());
                  return;
               } catch (RuntimeException var11) {
                  this.builtFrom = key;
                  PlayerModelRenderer.release();
                  Logger.error("player model read failed, file=" + modelFile.getFileName() + " error=" + var11);
                  Chat.warn("Player model: that model file couldn't be read.");
                  return;
               }

               try {
                  PlayerModelRenderer.load(parsed);
               } catch (IOException var8) {
                  this.builtFrom = key;
                  PlayerModelRenderer.release();
                  Logger.error("player model texture decode failed, file=" + modelFile.getFileName() + " error=" + var8);
                  Chat.warn("Player model: its texture isn't a picture it can read. Use a png.");
                  return;
               } catch (RuntimeException var9) {
                  return;
               }

               this.builtFrom = key;
               Logger.info(
                  "player model loaded, file="
                     + modelFile.getFileName()
                     + " bones="
                     + parsed.bones().size()
                     + " faces="
                     + parsed.quads()
                     + " textures="
                     + parsed.textures().size()
               );
               if (parsed.textureIgnored()) {
                  Chat.warn("Player model: that model has its own texture, so the Texture row isn't used.");
               }

               if (parsed.quads() > 5000) {
                  Chat.warn("Player model: that model is very detailed (" + parsed.quads() + " faces) and may lower your frame rate.");
               }
            }
         }
      }
   }

   private static String unquoted(String path) {
      if (path.length() >= 2) {
         char first = path.charAt(0);
         char last = path.charAt(path.length() - 1);
         if ((first == '"' || first == '\'') && last == first) {
            return path.substring(1, path.length() - 1).trim();
         }
      }

      return path;
   }
}
