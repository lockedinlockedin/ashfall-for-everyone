package com.notmeower.client.impl.dungeon.practice;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.ConfigPaths;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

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
public final class PracticeInventory {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

   private PracticeInventory() {
   }

   private static Path file() {
      return ConfigPaths.dungeons("Practice").resolve("inventory.json");
   }

   public static void save(ServerPlayer player) {
      DynamicOps<JsonElement> ops = player.registryAccess().createSerializationContext(JsonOps.INSTANCE);
      Inventory inventory = player.getInventory();
      JsonArray slots = new JsonArray();

      for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
         ItemStack stack = inventory.getItem(slot);
         if (!stack.isEmpty()) {
            int index = slot;
            ItemStack.CODEC
               .encodeStart(ops, stack)
               .resultOrPartial(error -> Logger.error("practice inventory: slot " + index + " not saved, error=" + error))
               .ifPresent(item -> {
                  JsonObject entry = new JsonObject();
                  entry.addProperty("slot", index);
                  entry.add("item", item);
                  slots.add(entry);
               });
         }
      }

      JsonObject root = new JsonObject();
      root.add("slots", slots);

      try {
         Path path = file();
         Files.createDirectories(path.getParent());
         Files.writeString(path, GSON.toJson(root), StandardCharsets.UTF_8);
      } catch (Exception var7) {
         Logger.error("practice inventory not saved, error=" + var7);
      }
   }

   public static void restore(PracticeSession session, ServerPlayer player) {
      Path path = file();
      if (Files.isRegularFile(path, new LinkOption[0])) {
         JsonObject root;
         try {
            root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
         } catch (Exception var10) {
            Logger.error("practice inventory not read, error=" + var10);
            return;
         }

         DynamicOps<JsonElement> ops = player.registryAccess().createSerializationContext(JsonOps.INSTANCE);
         Inventory inventory = player.getInventory();
         inventory.clearContent();

         for (JsonElement element : root.getAsJsonArray("slots")) {
            JsonObject entry = element.getAsJsonObject();
            int slot = entry.get("slot").getAsInt();
            if (slot >= 0 && slot < inventory.getContainerSize()) {
               ItemStack.CODEC
                  .parse(ops, entry.get("item"))
                  .resultOrPartial(error -> Logger.error("practice inventory: slot " + slot + " not restored, error=" + error))
                  .ifPresent(stack -> {
                     if (PracticeItems.is(stack, "DUNGEONBREAKER")) {
                        stack = PracticeItems.dungeonbreaker(session.breaker.charges(), session.breaker.max());
                     }

                     inventory.setItem(slot, stack);
                  });
            }
         }
      }
   }
}
