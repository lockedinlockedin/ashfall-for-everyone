package com.notmeower.client.impl.dungeon.rooms;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.AssetPack;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;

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
public final class Rooms {
   private static final String PATH = "/assets/ashfall/rooms.json";
   private static Map<Integer, RoomData> byCore;
   private static List<RoomData> all;

   private Rooms() {
   }

   public static synchronized Map<Integer, RoomData> byCore() {
      if (byCore == null) {
         load();
      }

      return byCore;
   }

   public static synchronized List<RoomData> all() {
      if (all == null) {
         load();
      }

      return all;
   }

   public static RoomData forCore(int core) {
      return (RoomData)byCore().get(core);
   }

   private static void load() {
      byCore = new HashMap();
      all = new ArrayList();

      try {
         InputStream in = AssetPack.open("/assets/ashfall/rooms.json");

         label87: {
            try {
               if (in == null) {
                  Logger.error("room list missing from the jar at /assets/ashfall/rooms.json");
                  break label87;
               }

               for (JsonElement element : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray()) {
                  JsonObject room = element.getAsJsonObject();
                  List<Integer> cores = new ArrayList();

                  for (JsonElement core : room.getAsJsonArray("cores")) {
                     cores.add(core.getAsInt());
                  }

                  RoomData data = new RoomData(
                     room.get("name").getAsString(),
                     RoomType.byId(room.get("type").getAsString()),
                     cores,
                     RoomShape.byId(room.get("shape").getAsString()),
                     optional(room, "crypts"),
                     optional(room, "secrets"),
                     optional(room, "trappedChests"),
                     trapChests(room)
                  );
                  all.add(data);

                  for (int core : cores) {
                     RoomData clash = (RoomData)byCore.put(core, data);
                     if (clash != null) {
                        Logger.error("two rooms share core " + core + ": " + clash.name() + " and " + data.name());
                     }
                  }
               }

               Logger.info("room list loaded, rooms=" + all.size() + ", cores=" + byCore.size());
            } catch (Throwable var11) {
               if (in != null) {
                  try {
                     in.close();
                  } catch (Throwable var10) {
                     var11.addSuppressed(var10);
                  }
               }

               throw var11;
            }

            if (in != null) {
               in.close();
            }

            return;
         }

         if (in != null) {
            in.close();
         }
      } catch (Exception var12) {
         Logger.error("room list failed to load: " + var12);
      }
   }

   private static List<BlockPos> trapChests(JsonObject room) {
      List<BlockPos> out = new ArrayList();
      if (!room.has("trapChests")) {
         return out;
      } else {
         for (JsonElement raw : room.getAsJsonArray("trapChests")) {
            String[] parts = raw.getAsString().split(",");
            if (parts.length != 3) {
               Logger.error("room " + room.get("name").getAsString() + " has an unreadable trap chest: " + raw);
            } else {
               out.add(new BlockPos(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()), Integer.parseInt(parts[2].trim())));
            }
         }

         return out;
      }
   }

   private static int optional(JsonObject room, String key) {
      return room.has(key) ? room.get(key).getAsInt() : 0;
   }
}
