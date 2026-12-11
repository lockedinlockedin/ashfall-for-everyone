package com.notmeower.client.impl.modules.misc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.ContainerContentsEvent;
import com.notmeower.client.impl.events.PacketSentEvent;
import com.notmeower.client.impl.events.WorldEvent;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpClient$Redirect;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest$BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse$BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public class AntiNickerModule extends Module {
   private static AntiNickerModule instance;
   private static final String MOJANG_BULK = "https://api.minecraftservices.com/minecraft/profile/lookup/bulk/byname";
   private static final String MOJANG_PROFILE = "https://sessionserver.mojang.com/session/minecraft/profile/";
   private static final String CRAFTY = "https://api.crafty.gg/api/v2/players/";
   private static final String COFL_SOLD = "https://sky.coflnet.com/api/auctions/uid/%s/sold";
   private static final String CRAFTY_SKIN = "https://api.crafty.gg/api/v2/skins/";
   private static final int RARE_SKIN = 25;
   private static final Pattern VALID_NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
   private static final Pattern SHOW_LINE = Pattern.compile("^(?:\\[[^\\]]+\\] )?([A-Za-z0-9_]{1,16}) (?:is |has )");
   private static final Duration TIMEOUT = Duration.ofSeconds(10L);
   private static final long MENU_WINDOW_MS = 5000L;
   private static final int ITEMS_TO_AGREE = 2;
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient$Redirect.NORMAL).build();
   private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("ashfall-antinick").daemon(true).factory());
   private final BooleanSetting realNames = this.register(
      new BooleanSetting("Find Real Names", true).describe("Guesses who a nicked player really is from who last bought the items they wear or show.")
   );
   private final Map<String, Boolean> checked = new ConcurrentHashMap();
   private final Map<UUID, String> nicked = new ConcurrentHashMap();
   private final Set<String> announced = ConcurrentHashMap.newKeySet();
   private final Map<UUID, Map<String, String>> itemBuyers = new ConcurrentHashMap();
   private final Set<UUID> identified = ConcurrentHashMap.newKeySet();
   private final Set<UUID> weakSaid = ConcurrentHashMap.newKeySet();
   private final Map<UUID, String> skins = new ConcurrentHashMap();
   private final Set<UUID> versionsLogged = ConcurrentHashMap.newKeySet();
   private UUID menuTarget;
   private String menuTargetName;
   private long menuTargetAt;
   private int sweep;

   public AntiNickerModule() {
      super("Anti Nicker", "Says in chat who in your lobby is nicked, and who they probably are", Category.MISC, -1);
      instance = this;
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.announced.clear();
      this.menuTarget = null;
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      if (++this.sweep % 20 == 0) {
         Minecraft minecraft = Minecraft.getInstance();
         ClientPacketListener connection = minecraft.getConnection();
         if (minecraft.player != null && minecraft.level != null && connection != null) {
            UUID self = minecraft.player.getUUID();
            Map<String, UUID> fresh = new HashMap();

            for (PlayerInfo info : connection.getOnlinePlayers()) {
               this.consider(info.getProfile().id(), info.getProfile().name(), self, fresh);
               this.rememberSkin(info.getProfile().id(), info.getProfile());
            }

            for (Player player : minecraft.level.players()) {
               if (this.person(player, connection)) {
                  this.consider(player.getUUID(), player.getGameProfile().name(), self, fresh);
                  this.rememberSkin(player.getUUID(), player.getGameProfile());
                  String nick = (String)this.nicked.get(player.getUUID());
                  if (nick != null && this.realNames.get()) {
                     this.lookUpItems(player.getUUID(), nick, equipped(player));
                  }
               }
            }

            for (Map$Entry<UUID, String> entry : this.nicked.entrySet()) {
               if (isPresent(connection, minecraft, entry.getKey())) {
                  this.announce(entry.getValue());
               }
            }

            if (!fresh.isEmpty()) {
               WORKER.execute(() -> this.check(fresh));
            }
         }
      }
   }

   private void consider(UUID id, String name, UUID self, Map<String, UUID> fresh) {
      if (id != null && name != null && !id.equals(self) && id.version() != 2 && VALID_NAME.matcher(name).matches()) {
         String key = name.toLowerCase(Locale.ROOT) + "|" + id;
         if (this.checked.putIfAbsent(key, Boolean.FALSE) == null) {
            fresh.put(name, id);
         }
      }
   }

   private boolean person(Player player, ClientPacketListener connection) {
      UUID id = player.getUUID();
      if (player == Minecraft.getInstance().player || id.version() == 2) {
         return false;
      } else if (!VALID_NAME.matcher(player.getGameProfile().name()).matches()) {
         return false;
      } else if (id.version() == 4) {
         return true;
      } else {
         boolean listed = player.tickCount >= 10 && connection.getPlayerInfo(id) != null;
         if (listed && this.versionsLogged.add(id)) {
            Logger.info("anti nicker: non-mojang player uuid, name=" + player.getGameProfile().name() + " version=" + id.version());
         }

         return listed;
      }
   }

   private static List<String> equipped(Player player) {
      List<String> items = new ArrayList();

      for (EquipmentSlot slot : EquipmentSlot.values()) {
         addItemUuid(player.getItemBySlot(slot), items);
      }

      return items;
   }

   private void rememberSkin(UUID id, GameProfile profile) {
      if (id != null && profile != null) {
         String hash = skinHash(profile.properties().get("textures"));
         if (hash != null) {
            this.skins.put(id, hash);
         }
      }
   }

   private static boolean isPresent(ClientPacketListener connection, Minecraft minecraft, UUID id) {
      return connection.getPlayerInfo(id) != null || minecraft.level.getPlayerByUUID(id) != null;
   }

   private void check(Map<String, UUID> players) {
      List<String> names = new ArrayList(players.keySet());

      for (int from = 0; from < names.size(); from += 10) {
         List<String> batch = names.subList(from, Math.min(names.size(), from + 10));

         Map<String, String> owners;
         try {
            owners = mojangOwners(batch);
         } catch (Exception var11) {
            Logger.warn("anti nicker: mojang lookup failed, names=" + batch.size() + " error=" + var11);

            for (String name : batch) {
               this.checked.remove(name.toLowerCase(Locale.ROOT) + "|" + players.get(name));
            }
            continue;
         }

         for (String name : batch) {
            UUID id = (UUID)players.get(name);
            String owner = (String)owners.get(name.toLowerCase(Locale.ROOT));
            if (owner == null || !owner.equals(compact(id))) {
               String second = craftyOwner(name);
               if (second == null || !second.equals(compact(id))) {
                  this.checked.put(name.toLowerCase(Locale.ROOT) + "|" + id, Boolean.TRUE);
                  this.nicked.put(id, name);
                  Minecraft.getInstance().execute(() -> this.announce(name));
                  if (this.realNames.get()) {
                     this.ownAccount(id, name);
                     this.skinSearch(id, name, owner != null ? owner : second);
                  }
               }
            }
         }
      }
   }

   private void announce(String name) {
      if (this.isEnabled() && this.announced.add(name.toLowerCase(Locale.ROOT))) {
         Chat.send(name + " is nicked!");
      }
   }

   private void ownAccount(UUID id, String nick) {
      String real = mojangName(compact(id));
      if (real != null && !real.equalsIgnoreCase(nick) && this.identified.add(id)) {
         Minecraft.getInstance().execute(() -> Chat.send(nick + " is " + real + " (their account's own name)"));
      }
   }

   private void skinSearch(UUID id, String nick, String nameOwner) {
      String hash = (String)this.skins.get(id);
      if (hash != null) {
         if (nameOwner != null && hash.equals(currentSkin(nameOwner))) {
            Logger.info("anti nicker: skin is the nick name's own, nick=" + nick);
         } else {
            try {
               String body = get("https://api.crafty.gg/api/v2/skins/" + hash);
               JsonObject skin = body == null ? null : data(body);
               if (skin == null || !skin.has("id")) {
                  return;
               }

               int wearers = skin.has("players_count") ? skin.get("players_count").getAsInt() : Integer.MAX_VALUE;
               if (wearers > 25) {
                  Logger.info("anti nicker: skin too common to follow, nick=" + nick + " wearers=" + wearers);
                  return;
               }

               String list = get("https://api.crafty.gg/api/v2/skins/" + skin.get("id").getAsString() + "/players");
               if (list == null) {
                  return;
               }

               List<String> now = new ArrayList();

               for (JsonElement element : JsonParser.parseString(list).getAsJsonObject().getAsJsonArray("data")) {
                  JsonObject player = element.getAsJsonObject();
                  String uuid = player.get("uuid").getAsString().replace("-", "").toLowerCase(Locale.ROOT);
                  if (!uuid.equals(compact(id)) && !uuid.equals(nameOwner) && hash.equals(currentSkin(uuid))) {
                     now.add(player.get("username").getAsString());
                  }
               }

               if (now.isEmpty()) {
                  return;
               }

               String said = now.size() == 1
                  ? nick + " is probably " + (String)now.get(0) + " (wears the same skin right now)"
                  : nick + "'s skin is worn right now by " + String.join(", ", now.subList(0, Math.min(3, now.size())));
               Minecraft.getInstance().execute(() -> Chat.send(said));
            } catch (Exception var14) {
               Logger.warn("anti nicker: skin search failed, nick=" + nick + " error=" + var14);
            }
         }
      }
   }

   @EventHandler
   private void onSent(PacketSentEvent event) {
      if (event.getPacket() instanceof ServerboundInteractPacket interact) {
         Minecraft minecraft = Minecraft.getInstance();
         if ((minecraft.level == null ? null : minecraft.level.getEntity(interact.entityId())) instanceof Player player && player != minecraft.player) {
            this.menuTarget = player.getUUID();
            this.menuTargetName = player.getGameProfile().name();
            this.menuTargetAt = System.currentTimeMillis();
            if (this.realNames.get()) {
               this.lookUpItems(this.menuTarget, (String)this.nicked.getOrDefault(this.menuTarget, this.menuTargetName), equipped(player));
            }
         }
      }
   }

   @EventHandler
   private void onContents(ContainerContentsEvent event) {
      UUID target = this.menuTarget;
      if (target != null && System.currentTimeMillis() - this.menuTargetAt <= 5000L && this.realNames.get()) {
         this.menuTarget = null;
         List<String> items = new ArrayList();

         for (Slot slot : event.menu().slots) {
            if (!(slot.container instanceof Inventory)) {
               addItemUuid(slot.getItem(), items);
            }
         }

         String nick = (String)this.nicked.getOrDefault(target, this.menuTargetName);
         Logger.info("anti nicker: menu items, player=" + nick + " items=" + items.size());
         if (!items.isEmpty()) {
            this.lookUpItems(target, nick, items);
         }
      }
   }

   private void lookUpItems(UUID player, String nick, List<String> items) {
      if (!this.identified.contains(player) && !items.isEmpty()) {
         Map<String, String> seen = (Map<String, String>)this.itemBuyers.computeIfAbsent(player, ignored -> new ConcurrentHashMap());
         List<String> fresh = new ArrayList();

         for (String item : items) {
            if (seen.putIfAbsent(item, "") == null) {
               fresh.add(item);
            }
         }

         if (!fresh.isEmpty()) {
            WORKER.execute(() -> {
               for (String itemx : fresh) {
                  String buyer = lastBuyer(itemx);
                  seen.put(itemx, buyer == null ? "" : buyer);
               }

               this.tally(player, nick, seen);
            });
         }
      }
   }

   private void tally(UUID player, String nick, Map<String, String> seen) {
      if (this.nicked.containsKey(player) && !this.identified.contains(player)) {
         Map<String, Integer> votes = new HashMap();

         for (String buyer : seen.values()) {
            if (!buyer.isEmpty() && !buyer.equals(compact(player))) {
               votes.merge(buyer, 1, Integer::sum);
            }
         }

         for (Map$Entry<String, Integer> vote : votes.entrySet()) {
            if (vote.getValue() >= 2 && this.identified.add(player)) {
               String real = mojangName(vote.getKey());
               String said = real != null ? real : vote.getKey();
               int count = vote.getValue();
               Minecraft.getInstance().execute(() -> Chat.send(nick + " is probably " + said + " (last bought " + count + " of the items they have)"));
               return;
            }
         }

         if (seen.size() == 1 && votes.size() == 1 && this.weakSaid.add(player)) {
            String buyerx = (String)votes.keySet().iterator().next();
            String real = mojangName(buyerx);
            String said = real != null ? real : buyerx;
            Minecraft.getInstance().execute(() -> Chat.send(nick + " might be " + said + " (last bought the only item they have, so a weak guess)"));
         }
      }
   }

   public static boolean inspectShown(ItemStack stack, String line) {
      AntiNickerModule module = instance;
      if (module != null && module.isEnabled()) {
         List<String> items = new ArrayList();
         addItemUuid(stack, items);
         if (items.isEmpty()) {
            Chat.send("that item has no id to look up");
            return true;
         } else {
            Matcher shower = SHOW_LINE.matcher(line == null ? "" : line);
            String who = shower.find() ? shower.group(1) : null;
            String item = (String)items.get(0);
            String itemName = stack.getHoverName().getString();
            Chat.send("looking up who owned " + itemName + "…");
            WORKER.execute(() -> {
               String buyer = lastBuyer(item);
               String real = buyer == null ? null : mojangName(buyer);
               String said = real != null ? real : buyer;
               Minecraft.getInstance().execute(() -> {
                  if (said == null) {
                     Chat.send("no recorded sale of " + itemName + ", so no owner to go on");
                  } else if (who != null && !who.equalsIgnoreCase(said)) {
                     Chat.send(who + " is probably " + said + " (last bought the " + itemName + " they showed)");
                  } else {
                     Chat.send(itemName + " was last bought by " + said);
                  }
               });
            });
            return true;
         }
      } else {
         return false;
      }
   }

   private static void addItemUuid(ItemStack stack, List<String> into) {
      if (stack != null && !stack.isEmpty()) {
         CompoundTag data = ((CustomData)stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)).copyTag();
         String uuid = data.getStringOr("uuid", "");
         if (uuid.isEmpty()) {
            String pet = data.getStringOr("petInfo", "");
            if (!pet.isEmpty()) {
               try {
                  JsonObject info = JsonParser.parseString(pet).getAsJsonObject();
                  if (info.has("uuid") && info.get("uuid").isJsonPrimitive()) {
                     uuid = info.get("uuid").getAsString();
                  }
               } catch (RuntimeException var6) {
               }
            }
         }

         if (!uuid.isEmpty() && !into.contains(uuid)) {
            into.add(uuid);
         }
      }
   }

   public static boolean isNicked(UUID id) {
      AntiNickerModule module = instance;
      return module != null && module.isEnabled() && id != null && module.nicked.containsKey(id);
   }

   private static String skinHash(Collection<Property> textures) {
      for (Property property : textures) {
         try {
            String json = new String(Base64.getDecoder().decode(property.value()), StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonObject skin = root.getAsJsonObject("textures").getAsJsonObject("SKIN");
            if (skin != null && skin.has("url")) {
               String url = skin.get("url").getAsString();
               return url.substring(url.lastIndexOf(47) + 1).toLowerCase(Locale.ROOT);
            }
         } catch (RuntimeException var7) {
         }
      }

      return null;
   }

   private static String currentSkin(String compactUuid) {
      try {
         String body = get("https://sessionserver.mojang.com/session/minecraft/profile/" + compactUuid);
         if (body != null && !body.isBlank()) {
            JsonObject profile = JsonParser.parseString(body).getAsJsonObject();
            if (!profile.has("properties")) {
               return null;
            } else {
               List<Property> textures = new ArrayList();

               for (JsonElement element : profile.getAsJsonArray("properties")) {
                  JsonObject property = element.getAsJsonObject();
                  if ("textures".equals(property.get("name").getAsString())) {
                     textures.add(new Property("textures", property.get("value").getAsString()));
                  }
               }

               return skinHash(textures);
            }
         } else {
            return null;
         }
      } catch (Exception var7) {
         Logger.warn("anti nicker: skin lookup failed, uuid=" + compactUuid + " error=" + var7);
         return null;
      }
   }

   private static JsonObject data(String body) {
      JsonObject root = JsonParser.parseString(body).getAsJsonObject();
      return root.has("data") && root.get("data").isJsonObject() ? root.getAsJsonObject("data") : null;
   }

   private static Map<String, String> mojangOwners(List<String> names) throws Exception {
      JsonArray body = new JsonArray();

      for (String name : names) {
         body.add(name);
      }

      HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.minecraftservices.com/minecraft/profile/lookup/bulk/byname"))
         .header("User-Agent", "Minecraft/26.1.2")
         .header("Content-Type", "application/json")
         .timeout(TIMEOUT)
         .POST(HttpRequest$BodyPublishers.ofString(body.toString()))
         .build();
      HttpResponse<String> response = HTTP.send(request, HttpResponse$BodyHandlers.ofString());
      if (response.statusCode() != 200) {
         throw new IllegalStateException("HTTP " + response.statusCode());
      } else {
         Map<String, String> owners = new HashMap();

         for (JsonElement element : JsonParser.parseString((String)response.body()).getAsJsonArray()) {
            JsonObject profile = element.getAsJsonObject();
            owners.put(profile.get("name").getAsString().toLowerCase(Locale.ROOT), profile.get("id").getAsString());
         }

         return owners;
      }
   }

   private static String craftyOwner(String name) {
      try {
         String body = get("https://api.crafty.gg/api/v2/players/" + URLEncoder.encode(name, StandardCharsets.UTF_8));
         if (body == null) {
            return null;
         } else {
            JsonObject root = JsonParser.parseString(body).getAsJsonObject();
            JsonObject data = root.has("data") && root.get("data").isJsonObject() ? root.getAsJsonObject("data") : null;
            return data != null && data.has("uuid") ? data.get("uuid").getAsString().replace("-", "").toLowerCase(Locale.ROOT) : null;
         }
      } catch (Exception var4) {
         Logger.warn("anti nicker: crafty lookup failed, name=" + name + " error=" + var4);
         return null;
      }
   }

   private static String mojangName(String compactUuid) {
      try {
         String body = get("https://sessionserver.mojang.com/session/minecraft/profile/" + compactUuid);
         if (body != null && !body.isBlank()) {
            JsonObject profile = JsonParser.parseString(body).getAsJsonObject();
            return profile.has("name") ? profile.get("name").getAsString() : null;
         } else {
            return null;
         }
      } catch (Exception var3) {
         Logger.warn("anti nicker: profile lookup failed, uuid=" + compactUuid + " error=" + var3);
         return null;
      }
   }

   private static String lastBuyer(String itemUuid) {
      try {
         String body = get(String.format(Locale.ROOT, "https://sky.coflnet.com/api/auctions/uid/%s/sold", URLEncoder.encode(itemUuid, StandardCharsets.UTF_8)));
         if (body == null) {
            return null;
         } else {
            String latest = null;
            String buyer = null;

            for (JsonElement element : JsonParser.parseString(body).getAsJsonArray()) {
               JsonObject sale = element.getAsJsonObject();
               if (sale.has("buyer") && !sale.get("buyer").isJsonNull() && sale.has("timestamp")) {
                  String when = sale.get("timestamp").getAsString();
                  if (latest == null || when.compareTo(latest) > 0) {
                     latest = when;
                     buyer = sale.get("buyer").getAsString().replace("-", "").toLowerCase(Locale.ROOT);
                  }
               }
            }

            return buyer;
         }
      } catch (Exception var8) {
         Logger.warn("anti nicker: coflnet lookup failed, item=" + itemUuid + " error=" + var8);
         return null;
      }
   }

   private static String get(String url) throws Exception {
      HttpRequest request = HttpRequest.newBuilder(URI.create(url))
         .header("User-Agent", "Minecraft/26.1.2")
         .header("Accept", "application/json")
         .timeout(TIMEOUT)
         .GET()
         .build();
      HttpResponse<String> response = HTTP.send(request, HttpResponse$BodyHandlers.ofString());
      if (response.statusCode() == 404 || response.statusCode() == 204) {
         return null;
      } else if (response.statusCode() != 200) {
         throw new IllegalStateException("HTTP " + response.statusCode());
      } else {
         return (String)response.body();
      }
   }

   private static String compact(UUID id) {
      return id.toString().replace("-", "").toLowerCase(Locale.ROOT);
   }
}
