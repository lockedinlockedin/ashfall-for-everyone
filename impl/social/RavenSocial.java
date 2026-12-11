package com.notmeower.client.impl.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.social.RavenSocial.Pending;
import fr.mrrp.Transpile;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.net.http.WebSocket$Listener;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;

@Transpile
public final class RavenSocial {
   private static final int[] BACKOFF = new int[]{2, 5, 10, 20, 30, 60};
   private static final Map<UUID, RavenUser> USERS = new ConcurrentHashMap();
   private static final AtomicInteger FAILURES = new AtomicInteger();
   private static final AtomicBoolean CONNECTING = new AtomicBoolean();
   private static final Set<Class<?>> BAD_FRAMES = ConcurrentHashMap.newKeySet();
   private static final ScheduledExecutorService IO = Executors.newSingleThreadScheduledExecutor(
      Thread.ofPlatform().name("ashfall-social").daemon(true).factory()
   );
   private static volatile HttpClient http;
   private static volatile WebSocket socket;
   private static volatile boolean wanted;
   private static volatile String status = "Offline";
   private static volatile List<PartyListing> listings = List.of();
   private static volatile long listingsAt;
   private static volatile String ownListingId;
   private static volatile String customName = "";
   private static volatile boolean hideName;
   private static volatile String lastError = "";
   private static volatile String myPartyId;
   private static volatile boolean partyHost;
   private static volatile List<PartyMember> partyMembers = List.of();
   private static volatile String profileClass = "none";
   private static volatile int profileLevel;
   private static final String DEFAULT_ENDPOINT = "wss://ashfall.link/social/ws";
   private static volatile String endpoint = "wss://ashfall.link/social/ws";
   private static final Queue<Pending> COMMANDS = new ConcurrentLinkedQueue();
   private static final Pattern IGN = Pattern.compile("[A-Za-z0-9_]{1,16}");
   private static final Pattern DEPARTED = Pattern.compile(
      "^(?:\\[[^]]+] )?([A-Za-z0-9_]{1,16}) (?:has been removed from the party|was removed from the party|has left the party|has been kicked from the party)",
      2
   );
   private static final List<String> LEFT_LINES = List.of(
      "you left the party",
      "you have been removed from the party",
      "you have been kicked from the party",
      "you were kicked from the party",
      "the party was disbanded",
      "you are no longer in a party"
   );
   private static final Object SEND_LOCK = new Object();
   private static CompletableFuture<?> sendChain = CompletableFuture.completedFuture(null);

   private RavenSocial() {
   }

   public static boolean connected() {
      return socket != null && !socket.isOutputClosed();
   }

   public static String status() {
      return status;
   }

   public static String lastError() {
      return lastError;
   }

   public static RavenUser user(UUID uuid) {
      return (RavenUser)USERS.get(uuid);
   }

   public static List<RavenUser> users() {
      return List.copyOf(USERS.values());
   }

   public static int userCount() {
      return USERS.size();
   }

   public static List<PartyListing> listings() {
      return listings;
   }

   public static long sinceSnapshot() {
      return listingsAt == 0L ? 0L : System.currentTimeMillis() - listingsAt;
   }

   public static String ownListingId() {
      return ownListingId;
   }

   public static void connect() {
      wanted = true;
      IO.execute(RavenSocial::open);
   }

   public static void disconnect() {
      wanted = false;
      WebSocket ws = socket;
      socket = null;
      USERS.clear();
      listings = List.of();
      ownListingId = null;
      myPartyId = null;
      partyHost = false;
      partyMembers = List.of();
      COMMANDS.clear();
      status = "Offline";
      if (ws != null) {
         try {
            ws.sendClose(1000, "bye");
         } catch (Throwable var2) {
         }
      }
   }

   private static void open() {
      if (wanted && !connected()) {
         if (CONNECTING.compareAndSet(false, true)) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.getUser() == null) {
               CONNECTING.set(false);
               status = "Waiting for session…";
               IO.schedule(RavenSocial::open, 2L, TimeUnit.SECONDS);
            } else {
               status = "Connecting…";

               try {
                  if (http == null) {
                     http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10L)).build();
                  }

                  http.newWebSocketBuilder()
                     .connectTimeout(Duration.ofSeconds(10L))
                     .buildAsync(URI.create(endpoint), new RavenSocial.Handler())
                     .whenComplete((ws, error) -> {
                        CONNECTING.set(false);
                        if (error != null) {
                           fail(error.getMessage());
                        } else if (wanted && !connected()) {
                           IO.schedule(RavenSocial::open, 1L, TimeUnit.SECONDS);
                        }
                     });
               } catch (Throwable var2) {
                  CONNECTING.set(false);
                  fail(var2.getMessage());
               }
            }
         }
      }
   }

   public static void setEndpoint(String url) {
      endpoint = url != null && !url.isBlank() ? url.trim() : "wss://ashfall.link/social/ws";
   }

   public static void onIdentityChanged() {
      if (wanted) {
         reconnect();
      }
   }

   public static void reconnect() {
      disconnect();
      FAILURES.set(0);
      connect();
   }

   private static void fail(String why) {
      socket = null;
      int n = FAILURES.getAndIncrement();
      if (!wanted) {
         status = "Offline";
      } else {
         int delay = BACKOFF[Math.min(n, BACKOFF.length - 1)];
         status = "Offline, retrying in " + delay + "s";
         if (n == 0) {
            Logger.warn("social connect failed, error=" + scrubbed(why));
         }

         IO.schedule(RavenSocial::open, delay, TimeUnit.SECONDS);
      }
   }

   private static void send(JsonObject payload) {
      sendOn(socket, payload);
   }

   private static void sendOn(WebSocket ws, JsonObject payload) {
      if (ws != null) {
         String text = payload.toString();
         synchronized (SEND_LOCK) {
            sendChain = sendChain.handle((ignored, error) -> null).thenCompose(ignored -> ws.sendText(text, true)).exceptionally(t -> {
               Logger.warn("social send failed: " + t);
               return null;
            });
         }
      }
   }

   private static void queueCommand(String command, long delayMs) {
      COMMANDS.add(new Pending(command, System.currentTimeMillis() + delayMs));
   }

   public static void tick() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && mc.getConnection() != null) {
         Pending head = (Pending)COMMANDS.peek();
         if (head != null && System.currentTimeMillis() >= head.runAt()) {
            COMMANDS.poll();
            mc.getConnection().sendCommand(head.command());
         }
      }
   }

   private static JsonObject msg(String type) {
      JsonObject o = new JsonObject();
      o.addProperty("t", type);
      return o;
   }

   public static void setCustomName(String raw) {
      customName = raw == null ? "" : raw;
      JsonObject o = msg("name");
      o.addProperty("v", customName);
      send(o);
   }

   public static void seedCustomName(String raw) {
      customName = raw == null ? "" : raw;
   }

   public static void seedHideName(boolean hide) {
      hideName = hide;
   }

   public static void setHideName(boolean hide) {
      hideName = hide;
      JsonObject o = msg("privacy");
      o.addProperty("hide", hide);
      send(o);
   }

   public static void post(String title, String clazz, int level, int slots, String note) {
      JsonObject o = msg("post");
      o.addProperty("title", title);
      o.addProperty("clazz", clazz == null ? "none" : clazz);
      o.addProperty("level", Math.max(0, level));
      o.addProperty("slots", slots);
      o.addProperty("note", note == null ? "" : note);
      send(o);
   }

   public static void unpost() {
      send(msg("unpost"));
      ownListingId = null;
   }

   public static void join(String listingId) {
      JsonObject o = msg("join");
      o.addProperty("id", listingId);
      send(o);
   }

   public static void leave() {
      if (myPartyId != null) {
         queueCommand("p leave", 0L);
      }

      send(msg("leave"));
   }

   private static void leaveOnBackend() {
      send(msg("leave"));
   }

   public static List<String> pendingCommands() {
      return COMMANDS.stream().map(Pending::command).toList();
   }

   public static List<PartyMember> partyMembers() {
      return partyMembers;
   }

   public static void kick(String ign) {
      if (validIgn(ign, "kick")) {
         queueCommand("p kick " + ign, 0L);
         removeMember(ign);
      }
   }

   public static void seedProfile(String clazzWire, int level) {
      profileClass = clazzWire != null && !clazzWire.isEmpty() ? clazzWire : "none";
      profileLevel = Math.max(0, level);
   }

   public static void setProfile(String clazzWire, int level) {
      seedProfile(clazzWire, level);
      JsonObject o = msg("profile");
      o.addProperty("clazz", profileClass);
      o.addProperty("level", profileLevel);
      send(o);
   }

   private static List<PartyMember> readMembers(JsonArray array) {
      if (array == null) {
         return List.of();
      } else {
         List<PartyMember> out = new ArrayList(array.size());

         for (JsonElement e : array) {
            if (e.isJsonObject()) {
               JsonObject m = e.getAsJsonObject();
               out.add(new PartyMember(str(m, "ign"), str(m, "display"), str(m, "clazz"), num(m, "level", 0), m.has("host") && m.get("host").getAsBoolean()));
            }
         }

         out.sort(Comparator.comparing(p -> !p.host()).thenComparing(p -> p.display().toLowerCase(Locale.ROOT)));
         return List.copyOf(out);
      }
   }

   private static void removeMember(String ign) {
      JsonObject o = msg("remove");
      o.addProperty("name", ign);
      send(o);
   }

   public static String myPartyId() {
      return myPartyId;
   }

   public static boolean isPartyHost() {
      return partyHost;
   }

   public static void onGameMessage(String text) {
      if (text != null && !text.isEmpty()) {
         List<String> lines = systemLines(text);
         if (startsAny(lines, List.of("you are already in a party"))) {
            lastError = "Already in a Minecraft party, leave it first.";
            Minecraft.getInstance().execute(() -> Toasts.error("Party finder", "You're already in a party, do /p leave first"));
         } else if (myPartyId != null) {
            if (startsAny(lines, LEFT_LINES)) {
               leaveOnBackend();
            } else {
               if (partyHost) {
                  for (String line : lines) {
                     String who = departedPlayer(line);
                     if (who != null) {
                        removeMember(who);
                     }
                  }
               }
            }
         }
      }
   }

   static List<String> systemLines(String text) {
      String plain = ChatFormatting.stripFormatting(text);
      List<String> out = new ArrayList(3);

      for (String line : (plain == null ? text : plain).split("\n")) {
         String trimmed = line.trim();
         if (!trimmed.isEmpty() && !trimmed.chars().allMatch(c -> c == 45 || c == 9644)) {
            out.add(trimmed);
         }
      }

      return out;
   }

   private static boolean startsAny(List<String> lines, List<String> phrases) {
      for (String line : lines) {
         String lower = line.toLowerCase(Locale.ROOT);

         for (String phrase : phrases) {
            if (lower.startsWith(phrase)) {
               return true;
            }
         }
      }

      return false;
   }

   static String departedPlayer(String line) {
      Matcher matcher = DEPARTED.matcher(line.trim());
      return matcher.find() ? matcher.group(1) : null;
   }

   private static boolean validIgn(String name, String what) {
      if (name != null && IGN.matcher(name).matches()) {
         return true;
      } else {
         Logger.warn("social refused a party " + what + " for an invalid name, name=" + name);
         return false;
      }
   }

   private static void handle(String text) {
      JsonObject o;
      try {
         JsonElement parsed = JsonParser.parseString(text);
         if (!parsed.isJsonObject()) {
            return;
         }

         o = parsed.getAsJsonObject();
      } catch (Throwable var7) {
         return;
      }

      String type = o.has("t") ? o.get("t").getAsString() : "";
      switch (type) {
         case "users":
            readUsers(o.getAsJsonArray("v"));
            break;
         case "listings":
            readListings(o.getAsJsonArray("v"));
            break;
         case "posted":
            ownListingId = str(o, "id");
            break;
         case "you":
            myPartyId = o.has("listing") && !o.get("listing").isJsonNull() ? o.get("listing").getAsString() : null;
            partyHost = o.has("host") && o.get("host").getAsBoolean();
            ownListingId = partyHost ? myPartyId : null;
            partyMembers = readMembers(o.has("members") ? o.getAsJsonArray("members") : null);
            break;
         case "invite":
            String from = str(o, "from");
            if (validIgn(from, "invite")) {
               queueCommand("p invite " + from, 300L);
               Minecraft.getInstance().execute(() -> Toasts.success("Party finder", "Inviting " + from + "…"));
            }
            break;
         case "joining":
            String host = str(o, "host");
            if (validIgn(host, "join")) {
               queueCommand("p join " + host, 2000L);
               Minecraft.getInstance().execute(() -> Toasts.info("Party finder", "Joining " + host + "…"));
            }
            break;
         case "challenge":
            String nonce = str(o, "v");
            WebSocket ws = socket;
            if (!nonce.isEmpty() && ws != null) {
               IO.execute(() -> hello(ws, nonce));
            }
            break;
         case "err":
            String why = str(o, "v");
            boolean fresh = !why.equals(lastError);
            lastError = why;
            if (fresh) {
               Minecraft.getInstance().execute(() -> Toasts.error("Social", why));
            }
      }
   }

   private static void hello(WebSocket ws, String nonce) {
      Minecraft mc = Minecraft.getInstance();
      User user = mc.getUser();
      if (user != null && socket == ws) {
         try {
            mc.services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), serverIdFor(nonce));
         } catch (Throwable var5) {
            Logger.warn("social identity check could not join, error=" + var5.getClass().getSimpleName());
         }

         JsonObject hello = msg("hello");
         hello.addProperty("uuid", user.getProfileId().toString());
         hello.addProperty("name", user.getName());
         hello.addProperty("client", "ashfall");
         hello.addProperty("custom", customName);
         hello.addProperty("hide", hideName);
         hello.addProperty("clazz", profileClass);
         hello.addProperty("level", profileLevel);
         sendOn(ws, hello);
      }
   }

   static String serverIdFor(String nonce) {
      try {
         byte[] digest = MessageDigest.getInstance("SHA-1").digest(("ashfall-social:" + nonce).getBytes(StandardCharsets.UTF_8));
         return HexFormat.of().formatHex(digest);
      } catch (NoSuchAlgorithmException var2) {
         throw new IllegalStateException(var2);
      }
   }

   private static String scrubbed(String why) {
      return why == null ? "" : why.replaceAll("\\S+://\\S+", "<endpoint>");
   }

   private static void readUsers(JsonArray array) {
      if (array != null) {
         Map<UUID, RavenUser> fresh = new ConcurrentHashMap();

         for (JsonElement e : array) {
            if (e.isJsonObject()) {
               JsonObject u = e.getAsJsonObject();
               UUID id = uuid(str(u, "uuid"));
               if (id != null) {
                  fresh.put(id, new RavenUser(id, str(u, "name"), str(u, "custom")));
               }
            }
         }

         USERS.keySet().retainAll(fresh.keySet());
         USERS.putAll(fresh);
         status = "Online, " + USERS.size() + (USERS.size() == 1 ? " user" : " users");
      }
   }

   private static void readListings(JsonArray array) {
      if (array != null) {
         List<PartyListing> fresh = new ArrayList(array.size());

         for (JsonElement e : array) {
            if (e.isJsonObject()) {
               JsonObject l = e.getAsJsonObject();
               fresh.add(
                  new PartyListing(
                     str(l, "id"),
                     str(l, "host"),
                     str(l, "title"),
                     str(l, "clazz"),
                     num(l, "level", 0),
                     num(l, "slots", 2),
                     num(l, "filled", 1),
                     str(l, "note"),
                     num(l, "age", 0)
                  )
               );
            }
         }

         listings = List.copyOf(fresh);
         listingsAt = System.currentTimeMillis();
      }
   }

   private static String str(JsonObject o, String key) {
      return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
   }

   private static int num(JsonObject o, String key, int fallback) {
      try {
         return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsInt() : fallback;
      } catch (Throwable var4) {
         return fallback;
      }
   }

   private static UUID uuid(String s) {
      try {
         return s != null && !s.isEmpty() ? UUID.fromString(s) : null;
      } catch (IllegalArgumentException var2) {
         return null;
      }
   }

   private static final class Handler implements WebSocket$Listener {
      private final StringBuilder buffer = new StringBuilder();

      @Override
      public void onOpen(WebSocket ws) {
         RavenSocial.socket = ws;
         RavenSocial.FAILURES.set(0);
         RavenSocial.status = "Authenticating…";
         ws.request(1L);
         synchronized (RavenSocial.SEND_LOCK) {
            RavenSocial.sendChain = CompletableFuture.completedFuture(null);
         }
      }

      @Override
      public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
         this.buffer.append(data);
         if (last) {
            String complete = this.buffer.toString();
            this.buffer.setLength(0);

            try {
               RavenSocial.handle(complete);
            } catch (Throwable var6) {
               if (RavenSocial.BAD_FRAMES.add(var6.getClass())) {
                  Logger.error("social bad frame: " + var6);
               }
            }
         }

         ws.request(1L);
         return null;
      }

      private boolean stale(WebSocket ws) {
         return RavenSocial.socket != null && RavenSocial.socket != ws;
      }

      @Override
      public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
         if (this.stale(ws)) {
            return null;
         } else {
            RavenSocial.USERS.clear();
            RavenSocial.listings = List.of();
            RavenSocial.ownListingId = null;
            RavenSocial.fail("closed " + code + " " + reason);
            return null;
         }
      }

      @Override
      public void onError(WebSocket ws, Throwable error) {
         if (!this.stale(ws)) {
            RavenSocial.USERS.clear();
            RavenSocial.listings = List.of();
            RavenSocial.fail(error.getMessage());
         }
      }
   }
}
