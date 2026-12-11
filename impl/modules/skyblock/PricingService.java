package com.notmeower.client.impl.modules.skyblock;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.skyblock.LegacyNbt.Item;
import com.notmeower.client.impl.modules.skyblock.Lookup.Answer;
import com.notmeower.client.impl.modules.skyblock.Lookup.Ask;
import com.notmeower.client.impl.modules.skyblock.Lookup.Fetch;
import com.notmeower.client.impl.modules.skyblock.Lookup.Priced;
import com.notmeower.client.impl.modules.skyblock.Lookup.Settings;
import com.notmeower.client.impl.modules.skyblock.Lookup.Step;
import com.notmeower.client.impl.modules.skyblock.MarketCheck.Result;
import com.notmeower.client.impl.modules.skyblock.Pricing.Cofl;
import com.notmeower.client.impl.modules.skyblock.Pricing.Kind;
import com.notmeower.client.impl.modules.skyblock.Pricing.Value;
import com.notmeower.client.impl.utils.ItemPrices;
import fr.mrrp.Transpile;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpClient$Redirect;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest$BodyPublishers;
import java.net.http.HttpRequest$Builder;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse$BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPOutputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;

@Transpile
final class PricingService {
   private static final String SERVICE = "https://ashfall.link/pricing/v1/";
   private static final Duration SERVICE_TIMEOUT = Duration.ofSeconds(8L);
   private static final long BACKOFF_MS = 30000L;
   private static final int PER_MINUTE = 200;
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5L)).followRedirects(HttpClient$Redirect.NEVER).build();
   private static final ExecutorService ROUNDS = Executors.newFixedThreadPool(2, Thread.ofPlatform().name("ashfall-pricing-", 0L).daemon(true).factory());
   private final PricingService.Listener listener;
   private volatile String token;
   private volatile long serviceDownUntil;
   private volatile long coflnetPausedUntil;
   private final Deque<Long> recent = new ArrayDeque();
   static final String FALLBACK_BASIS = "Coflnet estimate only (price service unreachable)";

   PricingService(PricingService.Listener listener) {
      this.listener = listener;
   }

   void price(List<String> keys, List<Ask> asks, Settings settings) {
      ROUNDS.execute(() -> {
         try {
            this.lookup(keys, asks, settings);
         } catch (RuntimeException var5) {
            Logger.error("trade value: lookup failed error=" + var5);
            this.fallback(keys, asks);
         }
      });
   }

   private void lookup(List<String> keys, List<Ask> asks, Settings settings) {
      if (System.currentTimeMillis() < this.serviceDownUntil) {
         this.fallback(keys, asks);
      } else {
         List<Answer> answers = List.of();
         boolean[] done = new boolean[asks.size()];

         for (int round = 1; round <= 4; round++) {
            Step step = this.exchange(asks, settings, answers);
            if (step == null) {
               this.serviceDownUntil = System.currentTimeMillis() + 30000L;
               List<String> leftKeys = new ArrayList();
               List<Ask> leftAsks = new ArrayList();

               for (int i = 0; i < asks.size(); i++) {
                  if (!done[i]) {
                     leftKeys.add((String)keys.get(i));
                     leftAsks.add((Ask)asks.get(i));
                  }
               }

               this.fallback(leftKeys, leftAsks);
               return;
            }

            for (int ix = 0; ix < asks.size() && ix < step.priced().size(); ix++) {
               Priced priced = (Priced)step.priced().get(ix);
               if (priced != null && !done[ix]) {
                  done[ix] = true;
                  this.listener.priced((String)keys.get(ix), priced);
               }
            }

            if (step.fetch().isEmpty()) {
               break;
            }

            answers = this.fetch(step.fetch(), keys);
         }

         for (int ixx = 0; ixx < asks.size(); ixx++) {
            if (!done[ixx]) {
               this.listener.fallback((String)keys.get(ixx), failed((Ask)asks.get(ixx)));
            }
         }
      }
   }

   private Step exchange(List<Ask> asks, Settings settings, List<Answer> answers) {
      byte[] body = gzip(PricingJson.request(asks, settings, answers).toString());

      for (int attempt = 0; attempt < 2; attempt++) {
         String session = this.token != null ? this.token : this.signIn();
         if (session == null) {
            return null;
         }

         HttpResponse<String> response = send(
            HttpRequest.newBuilder(URI.create(base() + "price"))
               .timeout(SERVICE_TIMEOUT)
               .header("Content-Type", "application/json")
               .header("Content-Encoding", "gzip")
               .header("Authorization", "Bearer " + session)
               .POST(HttpRequest$BodyPublishers.ofByteArray(body))
               .build()
         );
         if (response == null) {
            return null;
         }

         if (response.statusCode() != 401) {
            if (response.statusCode() != 200) {
               Logger.error("trade value: pricing service status=" + response.statusCode());
               return null;
            }

            JsonElement parsed = Pricing.parse((String)response.body());
            if (parsed != null && parsed.isJsonObject()) {
               try {
                  return PricingJson.step(parsed.getAsJsonObject(), System.currentTimeMillis());
               } catch (RuntimeException var10) {
                  Logger.error("trade value: pricing service answer unreadable error=" + var10);
                  return null;
               }
            }

            return null;
         }

         this.token = null;
      }

      return null;
   }

   private String signIn() {
      HttpResponse<String> challenge = send(
         HttpRequest.newBuilder(URI.create(base() + "challenge")).timeout(SERVICE_TIMEOUT).POST(HttpRequest$BodyPublishers.noBody()).build()
      );
      if (challenge != null && challenge.statusCode() == 200) {
         JsonElement nonce = field((String)challenge.body(), "nonce");
         if (nonce == null) {
            return null;
         } else {
            Minecraft mc = Minecraft.getInstance();
            User user = mc.getUser();
            if (user == null) {
               return null;
            } else {
               try {
                  mc.services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), serverIdFor(nonce.getAsString()));
               } catch (Throwable var8) {
                  Logger.warn("trade value: pricing identity check could not join, error=" + var8.getClass().getSimpleName());
               }

               JsonObject ask = new JsonObject();
               ask.addProperty("uuid", user.getProfileId().toString());
               ask.addProperty("name", user.getName());
               ask.addProperty("nonce", nonce.getAsString());
               HttpResponse<String> session = send(
                  HttpRequest.newBuilder(URI.create(base() + "session"))
                     .timeout(SERVICE_TIMEOUT)
                     .header("Content-Type", "application/json")
                     .POST(HttpRequest$BodyPublishers.ofString(ask.toString()))
                     .build()
               );
               if (session != null && session.statusCode() == 200) {
                  JsonElement issued = field((String)session.body(), "token");
                  this.token = issued == null ? null : issued.getAsString();
                  return this.token;
               } else {
                  Logger.error("trade value: pricing service refused the session status=" + (session == null ? "none" : session.statusCode()));
                  return null;
               }
            }
         }
      } else {
         return null;
      }
   }

   static String serverIdFor(String nonce) {
      try {
         byte[] digest = MessageDigest.getInstance("SHA-1").digest(("ashfall-pricing:" + nonce).getBytes(StandardCharsets.UTF_8));
         return HexFormat.of().formatHex(digest);
      } catch (NoSuchAlgorithmException var2) {
         throw new IllegalStateException(var2);
      }
   }

   private static String base() {
      String local = Dev.on() ? System.getProperty("ashfall.pricing", "") : "";
      if (local.isEmpty()) {
         return "https://ashfall.link/pricing/v1/";
      } else {
         return local.endsWith("/") ? local : local + "/";
      }
   }

   private List<Answer> fetch(List<Fetch> requests, List<String> keys) {
      List<CompletableFuture<Answer>> pending = new ArrayList();
      int taken = 0;

      for (Fetch request : requests) {
         if (taken < 80 && Lookup.allowed(request) && this.admit()) {
            taken++;
            pending.add(this.coflnet(request).thenApply(answer -> {
               if (request.items() != null && answer.status() == 200) {
                  this.early(request, answer, keys);
               }

               return answer;
            }));
         } else {
            pending.add(CompletableFuture.completedFuture(new Answer(request.id(), 0, null, request.items())));
            if (!Lookup.allowed(request)) {
               Logger.error("trade value: refused a request the service asked for");
            }
         }
      }

      List<Answer> out = new ArrayList();

      for (CompletableFuture<Answer> one : pending) {
         out.add((Answer)one.join());
      }

      return out;
   }

   private void early(Fetch request, Answer answer, List<String> keys) {
      JsonArray each = Pricing.array(answer.body());
      if (each != null && each.size() == request.items().size()) {
         for (int j = 0; j < each.size(); j++) {
            int index = (Integer)request.items().get(j);
            if (index >= 0 && index < keys.size()) {
               JsonArray one = new JsonArray();
               one.add(each.get(j));
               Cofl cofl = Pricing.coflOf(one.toString());
               if (cofl != null) {
                  this.listener.early((String)keys.get(index), cofl);
               }
            }
         }
      }
   }

   private CompletableFuture<Answer> coflnet(Fetch request) {
      HttpRequest$Builder builder = HttpRequest.newBuilder(URI.create(request.url())).timeout(Duration.ofSeconds(15L)).header("Accept", "application/json");
      if (request.method().equals("POST")) {
         builder.header("Content-Type", "application/json").POST(HttpRequest$BodyPublishers.ofString(request.body()));
      } else {
         builder.GET();
      }

      return HTTP.sendAsync(builder.build(), HttpResponse$BodyHandlers.ofString()).handle((response, failure) -> {
         if (failure != null) {
            Logger.warn("trade value: coflnet failed url=" + request.url() + " error=" + failure);
            return new Answer(request.id(), 0, null, request.items());
         } else {
            if (response.statusCode() == 429) {
               this.pauseCoflnet(response);
            }

            if (response.statusCode() != 200) {
               Logger.warn("trade value: coflnet status=" + response.statusCode() + " url=" + request.url());
               return new Answer(request.id(), response.statusCode(), null, request.items());
            } else {
               return new Answer(request.id(), 200, (String)response.body(), request.items());
            }
         }
      });
   }

   private void pauseCoflnet(HttpResponse<?> response) {
      long seconds = 10L;

      try {
         seconds = Long.parseLong(((String)response.headers().firstValue("Retry-After").orElse("10")).strip());
      } catch (NumberFormatException var5) {
      }

      this.coflnetPausedUntil = System.currentTimeMillis() + Math.max(1L, Math.min(300L, seconds)) * 1000L;
      Logger.error("trade value: coflnet rate limited, pausing seconds=" + seconds);
   }

   private synchronized boolean admit() {
      long now = System.currentTimeMillis();
      if (now < this.coflnetPausedUntil) {
         return false;
      } else {
         while (!this.recent.isEmpty() && this.recent.peekFirst() < now - 60000L) {
            this.recent.pollFirst();
         }

         if (this.recent.size() >= 200) {
            return false;
         } else {
            this.recent.addLast(now);
            return true;
         }
      }
   }

   private void fallback(List<String> keys, List<Ask> asks) {
      List<Integer> others = new ArrayList();

      for (int i = 0; i < asks.size(); i++) {
         Ask ask = (Ask)asks.get(i);
         String name = ItemMatch.plain(ask.name());
         com.notmeower.client.impl.modules.skyblock.ItemMatch.Item item = Pricing.item(ask.id(), name, ask.data());
         if (ItemPrices.updatedMs() > 0L && ItemPrices.onBazaar(item.tag())) {
            this.listener.fallback((String)keys.get(i), Pricing.bazaar(item, name, ask.count()));
         } else {
            others.add(i);
         }
      }

      if (!others.isEmpty()) {
         List<Item> items = new ArrayList();

         for (int ix : others) {
            Ask ask = (Ask)asks.get(ix);
            items.add(new Item(ask.data(), ask.name(), ask.lore(), ask.count()));
         }

         String nbt = LegacyNbt.inventory(items);
         Answer answer = nbt != null && this.admit()
            ? (Answer)this.coflnet(new Fetch("fallback", "POST", "https://sky.coflnet.com/api/price/nbt", LegacyNbt.body(nbt), null)).join()
            : null;
         JsonArray each = answer != null && answer.status() == 200 ? Pricing.array(answer.body()) : null;

         for (int j = 0; j < others.size(); j++) {
            int ix = (Integer)others.get(j);
            Cofl cofl = null;
            if (each != null && each.size() == others.size()) {
               JsonArray one = new JsonArray();
               one.add(each.get(j));
               cofl = Pricing.coflOf(one.toString());
            }

            this.listener
               .fallback((String)keys.get(ix), cofl != null && !(cofl.median() <= 0.0) ? estimateOnly((Ask)asks.get(ix), cofl) : failed((Ask)asks.get(ix)));
         }
      }
   }

   private static Value estimateOnly(Ask ask, Cofl cofl) {
      Result market = Result.NONE
         .withCaution("The price service couldn't be reached, so this is only Coflnet's estimate")
         .withSlow(MarketCheck.slowSeller(cofl.volume() > 0.0 ? cofl.volume() : -1.0));
      return new Value(
         Kind.AUCTION,
         ItemMatch.plain(ask.name()),
         cofl.median(),
         ask.count(),
         null,
         cofl,
         market,
         null,
         null,
         null,
         "Coflnet estimate only (price service unreachable)",
         false,
         System.currentTimeMillis()
      );
   }

   private static Value failed(Ask ask) {
      return new Value(
         Kind.FAILED, ItemMatch.plain(ask.name()), 0.0, ask.count(), null, null, Result.NONE, null, null, null, "", false, System.currentTimeMillis()
      );
   }

   private static HttpResponse<String> send(HttpRequest request) {
      try {
         return HTTP.send(request, HttpResponse$BodyHandlers.ofString());
      } catch (IOException var2) {
         Logger.warn("trade value: pricing service unreachable error=" + var2.getClass().getSimpleName());
         return null;
      } catch (InterruptedException var3) {
         Thread.currentThread().interrupt();
         return null;
      }
   }

   private static JsonElement field(String body, String key) {
      try {
         JsonElement parsed = JsonParser.parseString(body);
         if (!parsed.isJsonObject()) {
            return null;
         } else {
            JsonElement value = parsed.getAsJsonObject().get(key);
            return value != null && !value.isJsonNull() ? value : null;
         }
      } catch (RuntimeException var4) {
         return null;
      }
   }

   private static byte[] gzip(String text) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();

      try {
         GZIPOutputStream zip = new GZIPOutputStream(out);

         try {
            zip.write(text.getBytes(StandardCharsets.UTF_8));
         } catch (Throwable var6) {
            try {
               zip.close();
            } catch (Throwable var5) {
               var6.addSuppressed(var5);
            }

            throw var6;
         }

         zip.close();
      } catch (IOException var7) {
         throw new IllegalStateException(var7);
      }

      return out.toByteArray();
   }

   interface Listener {
      void priced(String var1, Priced var2);

      void early(String var1, Cofl var2);

      void fallback(String var1, Value var2);
   }
}
