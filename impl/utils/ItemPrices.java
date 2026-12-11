package com.notmeower.client.impl.utils;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpClient$Redirect;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse$BodyHandlers;
import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

public final class ItemPrices {
   private static final String BAZAAR_URL = "https://api.hypixel.net/v2/skyblock/bazaar";
   private static final String LOWEST_BIN_URL = "https://lb.tricked.pro/lowestbins";
   private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8L)).followRedirects(HttpClient$Redirect.NORMAL).build();
   private static volatile Map<String, Double> bazaar = Map.of();
   private static volatile Map<String, Double> bazaarSell = Map.of();
   private static volatile Map<String, Double> bazaarWeek = Map.of();
   private static volatile Map<String, Double> lowestBin = Map.of();
   private static volatile Map<String, JsonObject> essence = Map.of();
   private static final String ESSENCE_URL = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/essencecosts.json";
   private static volatile Map<String, JsonObject> slots = Map.of();
   private static final String SLOTS_URL = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/gemstonecosts.json";
   private static volatile long updatedMs;
   private static volatile boolean fetching;
   private static final double RELIABLE_SPREAD = 1.3;
   private static final double RELIABLE_WEEK = 100.0;
   private static volatile Executor answers;
   private static volatile boolean parseFailureReported;
   private static volatile boolean essenceFailureReported;

   private ItemPrices() {
   }

   public static double buyPrice(String id) {
      Double bz = (Double)bazaar.get(id);
      if (bz != null) {
         return bz;
      } else {
         Double bin = (Double)lowestBin.get(id);
         return bin == null ? 0.0 : bin;
      }
   }

   public static double bazaarSellPrice(String id) {
      Double sell = (Double)bazaarSell.get(id);
      return sell == null ? 0.0 : sell;
   }

   public static double value(String id) {
      double sell = bazaarSellPrice(id);
      Double buy = (Double)bazaar.get(id);
      if (buy == null) {
         Double bin = (Double)lowestBin.get(id);
         return bin == null ? 0.0 : bin;
      } else {
         return sell > 0.0 && buy > 0.0 ? (sell + buy) / 2.0 : Math.max(sell, buy);
      }
   }

   public static double starCost(String tag, int star) {
      JsonObject entry = (JsonObject)essence.get(tag);
      if (entry != null && entry.has(String.valueOf(star)) && entry.has("type")) {
         double essencePrice = value("ESSENCE_" + entry.get("type").getAsString().toUpperCase(Locale.ROOT));
         if (essencePrice <= 0.0) {
            return Double.NaN;
         } else {
            double total = entry.get(String.valueOf(star)).getAsDouble() * essencePrice;
            JsonObject items = entry.has("items") && entry.get("items").isJsonObject() ? entry.getAsJsonObject("items") : null;
            if (items != null && items.has(String.valueOf(star))) {
               for (JsonElement need : items.getAsJsonArray(String.valueOf(star))) {
                  String[] idAndCount = need.getAsString().split(":");
                  double count = idAndCount.length > 1 ? Double.parseDouble(idAndCount[1]) : 1.0;
                  double each = idAndCount[0].equals("SKYBLOCK_COIN") ? 1.0 : value(idAndCount[0]);
                  if (each <= 0.0) {
                     return Double.NaN;
                  }

                  total += count * each;
               }
            }

            return total;
         }
      } else {
         return Double.NaN;
      }
   }

   public static double slotCost(String tag, String slot) {
      JsonObject entry = (JsonObject)slots.get(tag);
      JsonElement needs = entry == null ? null : entry.get(slot);
      if (needs != null && needs.isJsonArray()) {
         double total = 0.0;

         for (JsonElement need : needs.getAsJsonArray()) {
            String[] idAndCount = need.getAsString().split(":");
            double count = idAndCount.length > 1 ? Double.parseDouble(idAndCount[1]) : 1.0;
            double each = idAndCount[0].equals("SKYBLOCK_COIN") ? 1.0 : value(idAndCount[0]);
            if (each <= 0.0) {
               return Double.NaN;
            }

            total += count * each;
         }

         return total;
      } else {
         return 0.0;
      }
   }

   public static boolean reliable(String id) {
      Double buy = (Double)bazaar.get(id);
      double sell = bazaarSellPrice(id);
      Double week = (Double)bazaarWeek.get(id);
      return buy != null && week != null && buy > 0.0 && sell > 0.0 && buy / sell <= 1.3 && week >= 100.0;
   }

   public static boolean onBazaar(String id) {
      return bazaar.containsKey(id);
   }

   public static long updatedMs() {
      return updatedMs;
   }

   public static void answerOn(Executor where) {
      answers = where;
   }

   public static void refresh(Consumer<Boolean> onDone) {
      if (fetching) {
         onDone.accept(false);
      } else {
         fetching = true;
         Thread worker = new Thread(() -> {
            boolean ok = fetchNow();
            fetching = false;
            Executor where = answers;
            if (where == null) {
               onDone.accept(ok);
            } else {
               where.execute(() -> onDone.accept(ok));
            }
         }, "ashfall-prices");
         worker.setDaemon(true);
         worker.start();
      }
   }

   public static boolean fetchNow() {
      String[] bodies = download();
      return bodies == null ? false : load(bodies[0], bodies[1], bodies[2], bodies[3]);
   }

   public static String[] download() {
      String bazaarBody = get("https://api.hypixel.net/v2/skyblock/bazaar");
      String binBody = get("https://lb.tricked.pro/lowestbins");
      if (bazaarBody != null && binBody != null) {
         return new String[]{
            bazaarBody,
            binBody,
            get("https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/essencecosts.json"),
            get("https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/gemstonecosts.json")
         };
      } else {
         PricingLog.warn("prices fetch failed bazaar=" + (bazaarBody != null) + " lowestbin=" + (binBody != null));
         return null;
      }
   }

   public static boolean load(String bazaarBody, String binBody, String essenceBody) {
      return load(bazaarBody, binBody, essenceBody, null);
   }

   public static boolean load(String bazaarBody, String binBody, String essenceBody, String slotsBody) {
      try {
         Map<String, Double> bz = new HashMap();
         Map<String, Double> bzSell = new HashMap();
         Map<String, Double> bzWeek = new HashMap();
         JsonObject products = JsonParser.parseString(bazaarBody).getAsJsonObject().getAsJsonObject("products");

         for (Map$Entry<String, JsonElement> entry : products.entrySet()) {
            JsonObject quick = entry.getValue().getAsJsonObject().getAsJsonObject("quick_status");
            if (quick != null && quick.has("buyPrice")) {
               bz.put(entry.getKey(), quick.get("buyPrice").getAsDouble());
            }

            if (quick != null && quick.has("sellPrice")) {
               bzSell.put(entry.getKey(), quick.get("sellPrice").getAsDouble());
            }

            if (quick != null && quick.has("sellMovingWeek") && quick.has("buyMovingWeek")) {
               bzWeek.put(entry.getKey(), quick.get("sellMovingWeek").getAsDouble() + quick.get("buyMovingWeek").getAsDouble());
            }
         }

         Map<String, Double> bin = new HashMap();

         for (Map$Entry<String, JsonElement> entry : JsonParser.parseString(binBody).getAsJsonObject().entrySet()) {
            bin.put(entry.getKey(), entry.getValue().getAsDouble());
         }

         bazaar = bz;
         bazaarSell = bzSell;
         bazaarWeek = bzWeek;
         lowestBin = bin;
         loadEssence(essenceBody);
         loadSlots(slotsBody);
         updatedMs = System.currentTimeMillis();
         PricingLog.info("prices fetched bazaar=" + bz.size() + " lowestbin=" + bin.size());
         return true;
      } catch (RuntimeException var11) {
         if (!parseFailureReported) {
            parseFailureReported = true;
            PricingLog.error("prices parse failed error=" + var11);
         }

         return false;
      }
   }

   private static void loadEssence(String body) {
      if (body == null) {
         PricingLog.warn("prices: no essence costs, stars stay unpriced");
      } else {
         try {
            Map<String, JsonObject> costs = new HashMap();

            for (Map$Entry<String, JsonElement> entry : JsonParser.parseString(body).getAsJsonObject().entrySet()) {
               if (entry.getValue().isJsonObject()) {
                  costs.put(entry.getKey(), entry.getValue().getAsJsonObject());
               }
            }

            essence = costs;
         } catch (RuntimeException var4) {
            if (!essenceFailureReported) {
               essenceFailureReported = true;
               PricingLog.error("prices: essence costs unreadable error=" + var4);
            }
         }
      }
   }

   private static void loadSlots(String body) {
      if (body != null) {
         try {
            Map<String, JsonObject> costs = new HashMap();

            for (Map$Entry<String, JsonElement> entry : JsonParser.parseString(body).getAsJsonObject().entrySet()) {
               if (entry.getValue().isJsonObject()) {
                  costs.put(entry.getKey(), entry.getValue().getAsJsonObject());
               }
            }

            slots = costs;
         } catch (RuntimeException var4) {
            PricingLog.error("prices: gem slot costs unreadable error=" + var4);
         }
      }
   }

   private static String get(String url) {
      try {
         HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(Duration.ofSeconds(20L))
            .header("Accept", "application/json")
            .GET()
            .build();
         HttpResponse<String> response = CLIENT.send(request, HttpResponse$BodyHandlers.ofString());
         return response.statusCode() >= 200 && response.statusCode() < 300 ? (String)response.body() : null;
      } catch (InterruptedException var3) {
         Thread.currentThread().interrupt();
         return null;
      } catch (Exception var4) {
         return null;
      }
   }
}
