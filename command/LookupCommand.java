package com.notmeower.client.command;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.command.LookupCommand.History;
import com.notmeower.client.command.LookupCommand.Name;
import com.notmeower.client.command.LookupCommand.Skyblock;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpClient$Redirect;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse$BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map$Entry;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

public final class LookupCommand implements Command {
   private static final String NAMES_API = "https://api.crafty.gg/api/v2/players/";
   private static final String PLAYER_API = "https://soopy.dev/api/v2/player/";
   private static final String STATS_PAGE = "https://sky.shiiyu.moe/stats/";
   private static final String USER_AGENT = "Minecraft/26.1.2";
   private static final Pattern NETWORTH_IN_PAGE = Pattern.compile("networth:\\{normal:([0-9]+(?:\\.[0-9]+)?)");
   private static final Duration TIMEOUT = Duration.ofSeconds(10L);
   private static final DateTimeFormatter WHEN_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT);
   private static final int CURRENT = 16777215;
   private static final int PAST = 10133670;
   private static final int WHEN = 7239297;
   private static final int DISCORD = 5793266;
   private static final int NETWORTH = 16755200;
   private static final int DISABLED = 16733525;
   private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient$Redirect.NORMAL).build();
   private static final ExecutorService LOOKUPS = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("ashfall-lookup").daemon(true).factory());

   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("lookup").executes(context -> lookup(own())))
            .then(ClientCommands.argument("ign", StringArgumentType.word()).executes(context -> lookup(StringArgumentType.getString(context, "ign"))))
      );
   }

   private static String own() {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft.player == null ? null : minecraft.player.getGameProfile().name();
   }

   private static int lookup(String name) {
      if (name != null && !name.isBlank()) {
         Chat.send("looking up " + name + "…");
         LOOKUPS.execute(() -> {
            History history;
            try {
               history = names(name);
            } catch (Exception var3) {
               Logger.error("lookup failed for " + name + ": " + var3);
               say(() -> Chat.send("couldn't look up " + name + " right now, try again in a bit"));
               return;
            }

            Skyblock skyblock = history != null && history.uuid() != null ? skyblock(name, history.uuid()) : null;
            report(name, history, skyblock);
         });
         return 1;
      } else {
         Chat.send("not in a world, use .lookup <ign>");
         return 0;
      }
   }

   private static History names(String name) throws Exception {
      String body = get("https://api.crafty.gg/api/v2/players/" + URLEncoder.encode(name, StandardCharsets.UTF_8));
      if (body == null) {
         return null;
      } else {
         JsonObject root = JsonParser.parseString(body).getAsJsonObject();
         JsonObject data = object(root, "data");
         if (data == null) {
            return new History(null, List.of());
         } else {
            String uuid = string(data, "uuid");
            JsonArray names = data.has("usernames") && data.get("usernames").isJsonArray() ? data.getAsJsonArray("usernames") : null;
            List<Name> out = new ArrayList();
            if (names == null) {
               return new History(uuid, out);
            } else {
               for (JsonElement element : names) {
                  if (element.isJsonObject()) {
                     JsonObject entry = element.getAsJsonObject();
                     String username = string(entry, "username");
                     if (username != null) {
                        out.add(dated(username, string(entry, "changed_at")));
                     }
                  }
               }

               return new History(uuid, out);
            }
         }
      }
   }

   private static Name dated(String username, String raw) {
      if (raw != null && !raw.isBlank()) {
         try {
            OffsetDateTime when = OffsetDateTime.parse(raw).withOffsetSameInstant(ZoneOffset.UTC).truncatedTo(ChronoUnit.DAYS);
            long days = ChronoUnit.DAYS.between(when.toInstant(), Instant.now());
            return new Name(username, WHEN_FORMAT.format(when), Math.max(0L, days));
         } catch (RuntimeException var5) {
            return new Name(username, null, -1L);
         }
      } else {
         return new Name(username, null, -1L);
      }
   }

   private static Skyblock skyblock(String name, String uuid) {
      String discord = null;

      try {
         JsonObject player = data(get("https://soopy.dev/api/v2/player/" + uuid));
         JsonObject social = object(object(player, "stats"), "socialMedia");
         discord = string(social, "DISCORD");
         if (discord == null) {
            discord = string(object(social, "links"), "DISCORD");
         }
      } catch (Exception var8) {
         Logger.error("discord lookup failed for " + uuid + ": " + var8);
      }

      try {
         String page = page("https://sky.shiiyu.moe/stats/" + name);
         if (page == null) {
            return new Skyblock(null, discord, true);
         } else {
            Matcher matcher = NETWORTH_IN_PAGE.matcher(page);
            if (!matcher.find()) {
               return new Skyblock(null, discord, true);
            } else {
               double value = Double.parseDouble(matcher.group(1));
               return new Skyblock(value == 0.0 ? null : compact(value), discord, value == 0.0);
            }
         }
      } catch (Exception var7) {
         Logger.error("networth lookup failed for " + name + ": " + var7);
         return new Skyblock(null, discord, true);
      }
   }

   private static JsonObject data(String body) {
      if (body == null) {
         return null;
      } else {
         JsonObject root = JsonParser.parseString(body).getAsJsonObject();
         return object(root, "data");
      }
   }

   private static void report(String name, History found, Skyblock skyblock) {
      say(
         () -> {
            if (found == null) {
               Chat.send("no record of " + name);
            } else {
               List<Name> history = found.names();
               if (history.isEmpty()) {
                  Chat.send(name + " has no name history on record");
               } else {
                  Name current = (Name)history.get(0);
                  MutableComponent head = Component.literal("- ")
                     .append(Component.literal(current.name()).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(16777215)).withBold(true)));
                  appendWhen(head, current);
                  if (skyblock != null) {
                     head.append(
                        skyblock.discord() != null
                           ? Component.literal(" " + skyblock.discord()).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(5793266)))
                           : Component.literal(" NO DISCORD").setStyle(Style.EMPTY.withColor(TextColor.fromRgb(16733525)))
                     );
                  }

                  if (skyblock != null && skyblock.apiOff()) {
                     head.append(Component.literal(" API Disabled").setStyle(Style.EMPTY.withColor(TextColor.fromRgb(16733525))));
                  } else if (skyblock != null && skyblock.networth() != null) {
                     head.append(Component.literal(" " + skyblock.networth()).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(16755200))));
                  }

                  Chat.plain(head);

                  for (int i = 1; i < history.size(); i++) {
                     Name past = (Name)history.get(i);
                     MutableComponent line = Component.literal("  ")
                        .append(Component.literal(past.name()).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(10133670))));
                     appendWhen(line, past);
                     Chat.plain(line);
                  }
               }
            }
         }
      );
   }

   private static void appendWhen(MutableComponent line, Name entry) {
      if (entry.when() != null) {
         String text = " " + entry.when() + (entry.days() >= 0L ? " (" + entry.days() + "d)" : "");
         line.append(Component.literal(text).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(7239297))));
      }
   }

   private static String compact(double value) {
      double magnitude = Math.abs(value);
      if (magnitude >= 1.0E12) {
         return trim(value / 1.0E12) + "T";
      } else if (magnitude >= 1.0E9) {
         return trim(value / 1.0E9) + "B";
      } else if (magnitude >= 1000000.0) {
         return trim(value / 1000000.0) + "M";
      } else {
         return magnitude >= 1000.0 ? trim(value / 1000.0) + "k" : String.valueOf(Math.round(value));
      }
   }

   private static String trim(double value) {
      return String.format(Locale.ROOT, "%.1f", value);
   }

   private static String get(String url) throws Exception {
      String body = fetch(url, "application/json");
      if (body != null && !body.stripLeading().startsWith("{")) {
         throw new IllegalStateException("expected json, got " + body.stripLeading().charAt(0));
      } else {
         return body;
      }
   }

   private static String page(String url) throws Exception {
      return fetch(url, "text/html,application/xhtml+xml");
   }

   private static String fetch(String url, String accept) throws Exception {
      HttpRequest request = HttpRequest.newBuilder(URI.create(url))
         .header("User-Agent", "Minecraft/26.1.2")
         .header("Accept", accept)
         .timeout(TIMEOUT)
         .GET()
         .build();
      HttpResponse<String> response = CLIENT.send(request, HttpResponse$BodyHandlers.ofString());
      if (response.statusCode() == 404) {
         return null;
      } else if (response.statusCode() != 200) {
         throw new IllegalStateException("HTTP " + response.statusCode());
      } else {
         return (String)response.body();
      }
   }

   private static JsonObject object(JsonObject parent, String key) {
      return parent != null && parent.has(key) && parent.get(key).isJsonObject() ? parent.getAsJsonObject(key) : null;
   }

   private static String string(JsonObject parent, String... keys) {
      if (parent == null) {
         return null;
      } else {
         for (String key : keys) {
            if (parent.has(key) && parent.get(key).isJsonPrimitive()) {
               String value = parent.get(key).getAsString();
               if (!value.isBlank()) {
                  return value;
               }
            }
         }

         return null;
      }
   }

   private static JsonObject find(JsonObject root, String key, int depth) {
      JsonElement found = search(root, key, depth);
      return found != null && found.isJsonObject() ? found.getAsJsonObject() : null;
   }

   private static JsonElement search(JsonObject root, String key, int depth) {
      if (root != null && depth > 0) {
         for (Map$Entry<String, JsonElement> entry : root.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(key)) {
               return entry.getValue();
            }
         }

         for (Map$Entry<String, JsonElement> entryx : root.entrySet()) {
            if (entryx.getValue().isJsonObject()) {
               JsonElement found = search(entryx.getValue().getAsJsonObject(), key, depth - 1);
               if (found != null) {
                  return found;
               }
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static void say(Runnable message) {
      Minecraft.getInstance().execute(message);
   }
}
