package com.notmeower.client.impl.modules.skyblock;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.accessories.AccessoryRun;
import com.notmeower.client.impl.modules.skyblock.Purchases.Bought;
import com.notmeower.client.impl.modules.skyblock.Purchases.Line;
import com.notmeower.client.impl.utils.ConfigPaths;
import com.notmeower.client.impl.utils.SafeFiles;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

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
public final class Purchases {
   private static final long KEEP_MS = 2592000000L;
   private static final int MATCH_TICKS = 40;
   private static final int LINES_TICKS = 10;
   private static final Pattern COMPLETED = Pattern.compile("^Trade completed with (?:\\[[^\\]]+\\] )?(\\S+?)!?$");
   public static final Pattern PURCHASED = Pattern.compile("^You purchased (.+) for ([\\d,.]+[kmbKMB]?) coins!$");
   static final Pattern CLAIMED = Pattern.compile("^You claimed (.+) from (?:\\[[^\\]]+\\] )?(\\S+?)'s auction!$");
   private static final int CLAIM_TICKS = 200;
   private static final Pattern LINE = Pattern.compile("^([+-])\\s*(?:(\\d[\\d,]*)x\\s+)?(.+)$");
   private final List<Bought> bought = new ArrayList();
   private boolean loaded;
   private Set<String> uuidsBefore;
   private Map<String, Integer> countsBefore;
   private String partner;
   private final List<Line> received = new ArrayList();
   private double paid;
   private int sinceSummary = -1;
   private long tradeSeenAt;
   private static final long SNAPSHOT_MS = 60000L;
   private int matchTicks = 40;

   void tradeOpened(Inventory inventory) {
      this.tradeSeenAt = System.currentTimeMillis();
      this.uuidsBefore = new HashSet();
      this.countsBefore = new HashMap();

      for (int i = 0; i < 36; i++) {
         ItemStack stack = inventory.getItem(i);
         String uuid = uuid(stack);
         if (!uuid.isEmpty()) {
            this.uuidsBefore.add(uuid);
         } else if (!id(stack).isEmpty()) {
            this.countsBefore.merge(id(stack), stack.getCount(), Integer::sum);
         }
      }
   }

   void tradeClosed() {
      this.tradeSeenAt = System.currentTimeMillis();
   }

   void chat(String message, Inventory inventory) {
      for (String raw : message.split("\n")) {
         String line = raw.strip();
         String from = partner(line);
         if (from != null) {
            this.partner = from;
            this.received.clear();
            this.paid = 0.0;
            this.sinceSummary = 0;
            this.matchTicks = 40;
            Logger.info("trade value: trade summary from=" + from);
         } else {
            Matcher purchased = PURCHASED.matcher(line);
            if (!purchased.matches() || !AccessoryRun.buying()) {
               if (purchased.matches()) {
                  this.tradeOpened(inventory);
                  this.partner = "";
                  this.received.clear();
                  this.received.add(new Line(true, 1, purchased.group(1).strip(), 0.0));
                  this.paid = TradeValueModule.amountOf(purchased.group(2));
                  this.sinceSummary = 10;
                  this.matchTicks = 200;
                  Logger.info("trade value: auction buy name=" + purchased.group(1).strip() + " paid=" + (long)this.paid);
               } else {
                  Matcher claimed = CLAIMED.matcher(line);
                  if (claimed.matches() && this.sinceSummary >= 0) {
                     this.partner = claimed.group(2);
                  } else if (this.sinceSummary >= 0 && this.sinceSummary <= 10) {
                     Line parsed = line(line);
                     if (parsed != null) {
                        if (parsed.received() && parsed.count() > 0) {
                           this.received.add(parsed);
                        } else if (!parsed.received() && parsed.coins() > 0.0) {
                           this.paid = this.paid + parsed.coins();
                        }
                     }
                  }
               }
            }
         }
      }
   }

   void tick(Inventory inventory) {
      if (this.sinceSummary >= 0) {
         this.sinceSummary++;
         if (this.sinceSummary >= 10) {
            if (this.received.isEmpty()) {
               this.sinceSummary = -1;
            } else {
               if (this.uuidsBefore != null && System.currentTimeMillis() - this.tradeSeenAt > 60000L) {
                  this.uuidsBefore = null;
               }

               if (this.uuidsBefore == null) {
                  Logger.info("trade value: purchase not recorded, no inventory snapshot from=" + this.partner);
                  this.sinceSummary = -1;
               } else {
                  List<Bought> found = this.match(inventory);
                  if (found.size() >= this.received.size() || this.sinceSummary >= this.matchTicks) {
                     long now = System.currentTimeMillis();
                     int items = this.received.size();

                     for (Bought b : found) {
                        if (!b.uuid().isEmpty()) {
                           this.bought.removeIf(old -> old.uuid().equals(b.uuid()));
                        }

                        this.bought.add(new Bought(b.uuid(), b.id(), b.name(), b.count(), this.paid, items, this.partner, now));
                     }

                     if (found.size() < this.received.size()) {
                        Logger.info("trade value: purchase partly recorded found=" + found.size() + " named=" + this.received.size() + " from=" + this.partner);
                     }

                     Logger.info("trade value: bought items=" + found.size() + " paid=" + (long)this.paid + " from=" + this.partner);
                     if (!found.isEmpty()) {
                        this.save();
                     }

                     this.sinceSummary = -1;
                     this.uuidsBefore = null;
                     this.countsBefore = null;
                  }
               }
            }
         }
      }
   }

   private List<Bought> match(Inventory inventory) {
      List<ItemStack> fresh = new ArrayList();
      Map<String, Integer> counts = new HashMap();

      for (int i = 0; i < 36; i++) {
         ItemStack stack = inventory.getItem(i);
         String uuid = uuid(stack);
         if (!uuid.isEmpty()) {
            if (!this.uuidsBefore.contains(uuid)) {
               fresh.add(stack);
            }
         } else if (!id(stack).isEmpty()) {
            counts.merge(id(stack), stack.getCount(), Integer::sum);
         }
      }

      for (int ix = 0; ix < 36; ix++) {
         ItemStack stack = inventory.getItem(ix);
         if (uuid(stack).isEmpty() && !id(stack).isEmpty()) {
            int gained = (Integer)counts.getOrDefault(id(stack), 0) - (Integer)this.countsBefore.getOrDefault(id(stack), 0);
            if (gained > 0 && fresh.stream().noneMatch(sx -> id(sx).equals(id(stack)))) {
               fresh.add(stack);
            }
         }
      }

      List<Bought> out = new ArrayList();
      List<Line> left = new ArrayList(this.received);
      Iterator<Line> it = left.iterator();

      while (it.hasNext()) {
         Line line = (Line)it.next();
         Iterator<ItemStack> s = fresh.iterator();

         while (s.hasNext()) {
            ItemStack stack = (ItemStack)s.next();
            if (sameName(ItemMatch.plain(stack.getHoverName().getString()), line.name())) {
               out.add(entry(stack, line.count()));
               s.remove();
               it.remove();
               break;
            }
         }
      }

      if (left.size() == 1 && fresh.size() == 1) {
         out.add(entry((ItemStack)fresh.get(0), ((Line)left.get(0)).count()));
      }

      return out;
   }

   private static Bought entry(ItemStack stack, int count) {
      return new Bought(uuid(stack), id(stack), ItemMatch.plain(stack.getHoverName().getString()), count, 0.0, 1, "", 0L);
   }

   public Bought bought(ItemStack stack) {
      this.load();
      if (stack.isEmpty()) {
         return null;
      } else {
         String uuid = uuid(stack);
         String id = id(stack);

         for (Bought b : this.bought) {
            if (!uuid.isEmpty() ? uuid.equals(b.uuid()) : b.uuid().isEmpty() && !id.isEmpty() && id.equals(b.id()) && stack.getCount() == b.count()) {
               return b;
            }
         }

         return null;
      }
   }

   void listed(ItemStack stack) {
      Bought b = this.bought(stack);
      if (b != null) {
         this.bought.remove(b);
         this.save();
      }
   }

   static String partner(String plain) {
      Matcher m = COMPLETED.matcher(plain.strip());
      return m.matches() ? m.group(1) : null;
   }

   static Line line(String plain) {
      Matcher m = LINE.matcher(plain.strip());
      if (!m.matches()) {
         return null;
      } else {
         boolean in = m.group(1).equals("+");
         String name = m.group(3).strip();
         if (m.group(2) == null) {
            double coins = TradeValueModule.coinsIn(name);
            return coins > 0.0 ? new Line(in, 0, name, coins) : null;
         } else {
            int count;
            try {
               count = Integer.parseInt(m.group(2).replace(",", ""));
            } catch (NumberFormatException var6) {
               return null;
            }

            return new Line(in, count, name, 0.0);
         }
      }
   }

   static boolean sameName(String a, String b) {
      String x = letters(a);
      String y = letters(b);
      return !x.isEmpty() && (x.equals(y) || x.contains(y) || y.contains(x)) && Math.min(x.length(), y.length()) >= 3;
   }

   private static String letters(String text) {
      StringBuilder out = new StringBuilder();

      for (char c : text.toLowerCase(Locale.ROOT).toCharArray()) {
         if (Character.isLetterOrDigit(c) && c < 128) {
            out.append(c);
         }
      }

      return out.toString();
   }

   static String uuid(ItemStack stack) {
      return data(stack).getStringOr("uuid", "");
   }

   static String id(ItemStack stack) {
      return data(stack).getStringOr("id", "");
   }

   private static CompoundTag data(ItemStack stack) {
      return stack.isEmpty() ? new CompoundTag() : ((CustomData)stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)).copyTag();
   }

   private static Path file() {
      return ConfigPaths.skyblock("tradevalue").resolve("bought.json");
   }

   private void load() {
      if (!this.loaded) {
         this.loaded = true;
         Path file = file();
         if (Files.exists(file, new LinkOption[0])) {
            try {
               long now = System.currentTimeMillis();

               for (JsonElement element : JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonArray()) {
                  JsonObject o = element.getAsJsonObject();
                  Bought b = new Bought(
                     str(o, "uuid"),
                     str(o, "id"),
                     str(o, "name"),
                     num(o, "count", 1),
                     o.has("paid") ? o.get("paid").getAsDouble() : 0.0,
                     num(o, "items", 1),
                     str(o, "from"),
                     o.has("at") ? o.get("at").getAsLong() : now
                  );
                  if (now - b.at() < 2592000000L) {
                     this.bought.add(b);
                  }
               }
            } catch (RuntimeException | IOException var8) {
               Logger.error("trade value: bought.json unreadable error=" + var8);
            }
         }
      }
   }

   private void save() {
      this.load();
      JsonArray out = new JsonArray();

      for (Bought b : this.bought) {
         JsonObject o = new JsonObject();
         o.addProperty("uuid", b.uuid());
         o.addProperty("id", b.id());
         o.addProperty("name", b.name());
         o.addProperty("count", b.count());
         o.addProperty("paid", b.paid());
         o.addProperty("items", b.items());
         o.addProperty("from", b.from());
         o.addProperty("at", b.at());
         out.add(o);
      }

      try {
         Files.createDirectories(file().getParent());
         SafeFiles.write(file(), new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(out));
      } catch (IOException var5) {
         Logger.error("trade value: bought.json not saved error=" + var5);
      }
   }

   private static String str(JsonObject o, String key) {
      return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
   }

   private static int num(JsonObject o, String key, int fallback) {
      return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsInt() : fallback;
   }
}
