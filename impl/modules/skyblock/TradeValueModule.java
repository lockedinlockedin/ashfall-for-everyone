package com.notmeower.client.impl.modules.skyblock;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.gui.AutoListScreen;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.modules.skyblock.AutoList.Job;
import com.notmeower.client.impl.modules.skyblock.ItemMatch.Comparison;
import com.notmeower.client.impl.modules.skyblock.ItemMatch.Estimate;
import com.notmeower.client.impl.modules.skyblock.ItemMatch.Item;
import com.notmeower.client.impl.modules.skyblock.ItemMatch.Part;
import com.notmeower.client.impl.modules.skyblock.ItemMatch.Sale;
import com.notmeower.client.impl.modules.skyblock.ListPrice.Like;
import com.notmeower.client.impl.modules.skyblock.Lookup.Ask;
import com.notmeower.client.impl.modules.skyblock.Lookup.Book;
import com.notmeower.client.impl.modules.skyblock.Lookup.Priced;
import com.notmeower.client.impl.modules.skyblock.Lookup.Settings;
import com.notmeower.client.impl.modules.skyblock.MarketCheck.Result;
import com.notmeower.client.impl.modules.skyblock.Pricing.Cofl;
import com.notmeower.client.impl.modules.skyblock.Pricing.Kind;
import com.notmeower.client.impl.modules.skyblock.Pricing.Value;
import com.notmeower.client.impl.modules.skyblock.Purchases.Bought;
import com.notmeower.client.impl.modules.skyblock.TradeValueModule.2;
import com.notmeower.client.impl.modules.skyblock.TradeValueModule.Asked;
import com.notmeower.client.impl.modules.skyblock.TradeValueModule.Quote;
import com.notmeower.client.impl.modules.skyblock.TradeValueModule.QuoteState;
import com.notmeower.client.impl.modules.skyblock.TradeValueModule.Totals;
import com.notmeower.client.impl.utils.ItemPrices;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.Mayor;
import com.notmeower.client.mixin.AccessorAbstractContainerScreen;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpClient$Redirect;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest$BodyPublishers;
import java.net.http.HttpResponse$BodyHandlers;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.ClickEvent.OpenUrl;
import net.minecraft.network.chat.ClickEvent.RunCommand;
import net.minecraft.network.chat.HoverEvent.ShowText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

public class TradeValueModule extends Module {
   public static TradeValueModule I;
   private static final String AUCTION_URL = "https://sky.coflnet.com/auction/";
   private static final String WARM_URL = "https://sky.coflnet.com/";
   private static final int SETTLE_TICKS = 3;
   private static final long CACHE_MS = 300000L;
   private static final int THEIR_SLOTS = 16;
   private static final int PARTS_SHOWN = 6;
   private static final int PANEL_WIDTH = 220;
   private static final int PANEL_GAP = 4;
   private static final int PANEL_PAD = 4;
   private static final int BUTTON_PAD = 4;
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8L)).followRedirects(HttpClient$Redirect.NORMAL).build();
   private final ModeSetting panel = this.register(
      new ModeSetting("Trade panel", "Left", "Left", "Right", "Off").describe("Which side of the trade menu lists their items with what each is worth.")
   );
   private final NumberSetting strictness = this.register(
      new NumberSetting("Match strictness", 80.0, 10.0, 100.0, 5.0, "%")
         .describe(
            "How closely a past sale has to match on things that can't be bought and added, like stars, reforge and pet level. Books, potato books, recombs, master stars, gems and scrolls are priced and added on instead, so they never stop a sale from counting."
         )
   );
   private final NumberSetting compared = this.register(
      new NumberSetting("Sales compared", 1000.0, 50.0, 1000.0, 50.0).describe("How many recent sales of an item are looked through for ones like it.")
   );
   private final NumberSetting salesDays = this.register(
      new NumberSetting("Sales from the last", 7.0, 1.0, 30.0, 1.0, "days")
         .describe(
            "Only sales from this many days back count toward what an item is worth. Single sales go back a week; past that, the daily prices of items like it are used as well."
         )
   );
   private final NumberSetting offerCut = this.register(
      new NumberSetting("Offer below value", 10.0, 0.0, 60.0, 1.0, "%").describe("Your suggested offer is this much under what the item is worth.")
   );
   private final BooleanSetting includeTaxes = this.register(
      new BooleanSetting("Include taxes", true)
         .describe(
            "Takes the fees you would pay to sell the item again off your offer as well: the auction house's listing fee and claim tax, or the Bazaar's sales tax. You get the full amount when you sell."
         )
   );
   private final BooleanSetting chatLines = this.register(
      new BooleanSetting("Chat lines", true).describe("Also writes each item's value in chat, and their side's total.")
   );
   private final ModeSetting source = this.register(
      new ModeSetting("Value from", "Best of both", "Best of both", "Closest sales", "Coflnet estimate")
         .describe(
            "Where an item's value comes from. Best of both is the cheapest one most like it on the auction house now, kept close to what ones like it have sold for; with none like it listed, the closest sales, or Coflnet's estimate when nothing close sold. Closest sales takes the nearest real sales and adds or takes off every book and upgrade they differ by. Coflnet estimate is the middle price of sales of items built the same way. Both are shown on the item either way."
         )
   );
   private final NumberSetting listPrice = this.register(
      new NumberSetting("Auto list price", 100.0, 50.0, 150.0, 1.0, "%")
         .describe(
            "Scales the price ,autolist go picks for each item: just under the cheapest one like it on the auction house now, or what it is worth when none is listed. Lower sells faster. You can still type your own price on any item."
         )
   );
   private final ModeSetting listSpeed = this.register(
      new ModeSetting("Auto list speed", "Normal", "Careful", "Normal", "Fast")
         .describe(
            "How quickly ,autolist go clicks through the auction menus. Careful pauses like someone reading each menu, Fast is about as quick as a person who knows them."
         )
   );
   private final ActionSetting autoListButton = this.register(
      new ActionSetting("Auto list", "Open", this::openAutoList)
         .describe("Opens the picker to choose items from your inventory and list them on the auction house.")
   );
   private final Purchases purchases = new Purchases();
   private final AutoList autoList = new AutoList(this.purchases);
   private final Map<String, Value> values = new ConcurrentHashMap();
   private final Map<String, Like> likeByKey = new ConcurrentHashMap();
   private final Map<String, Priced> pricedByKey = new ConcurrentHashMap();
   private final List<String> queuedKeys = new ArrayList();
   private final List<Ask> queuedAsks = new ArrayList();
   private boolean flushQueued;
   private final PricingService service = new PricingService(new PricingService$Listener() {
      {
         Objects.requireNonNull(TradeValueModule.this);
      }

      @Override
      public void priced(String key, Priced priced) {
         TradeValueModule.this.pricedByKey.put(key, priced);
         TradeValueModule.this.publish(key, priced.value(), priced.listedValue().like());
      }

      @Override
      public void early(String key, Cofl cofl) {
         TradeValueModule.this.showEarly(key, cofl);
      }

      @Override
      public void fallback(String key, Value value) {
         TradeValueModule.this.pricedByKey.remove(key);
         TradeValueModule.this.publish(key, value, value.like());
      }
   });
   private boolean inTrade;
   private String tradeTitle = "";
   private long leftAt;
   private static final long RESUME_MS = 60000L;
   private int tick;
   private final ItemStack[] seen = new ItemStack[16];
   private final int[] changedAt = new int[16];
   private final String[] keys = new String[16];
   private final Map<ItemStack, String> keyOf = new IdentityHashMap();
   private final Set<String> said = new HashSet();
   private String totalSaid = "";
   private boolean failureSaid;
   private final TradeOffer autoOffer = new TradeOffer();
   private TradeValueModule.OfferButton button = new TradeValueModule.OfferButton("Finding prices…", 0L, false);
   private String offeredFor;
   private long offered;
   private int buttonX;
   private int buttonY;
   private int buttonW;
   private int buttonH;
   private int version;
   private int drawnVersion = -1;
   private int drawnWidth = -1;
   private List<FormattedCharSequence> drawn = List.of();
   private static final long LIST_FRESH_MS = 60000L;
   private Asked asked;
   private final Map<String, String> sellerNames = new ConcurrentHashMap();
   private static final String PROFILE_URL = "https://sessionserver.mojang.com/session/minecraft/profile/";

   public TradeValueModule() {
      super("Trade Value", "Shows what the items someone puts in a trade are worth, from recent auction sales", Category.LOWBALL, -1);
      I = this;
      ItemTooltipCallback.EVENT.register((ItemTooltipCallback)(stack, context, flag, lines) -> this.tooltip(stack, lines));
   }

   @Override
   protected void onEnable() {
      this.warm(System.currentTimeMillis());
   }

   @Override
   protected void onDisable() {
      this.autoOffer.cancel();
      this.autoList.cancel("Trade Value was turned off, so listing stopped.");
      this.leaveTrade();
      this.resetTrade();
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer() && event.getMessage() != null) {
         String line = ChatFormatting.stripFormatting(event.getMessage());
         if (line != null) {
            if (Minecraft.getInstance().player != null) {
               this.purchases.chat(line, Minecraft.getInstance().player.getInventory());
            }

            this.autoList.chat(line);
         }
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      this.autoOffer.tick(minecraft);
      this.autoList.tick(minecraft);
      if (minecraft.player != null) {
         this.purchases.tick(minecraft.player.getInventory());
      }

      if (minecraft.screen instanceof AbstractContainerScreen<?> screen && isTradeTitle(screen.getTitle().getString())) {
         AbstractContainerMenu menu = screen.getMenu();
         if (menu.slots.size() >= 36) {
            if (!this.inTrade) {
               if (minecraft.player != null) {
                  this.purchases.tradeOpened(minecraft.player.getInventory());
               }

               this.enterTrade(screen.getTitle().getString());
            }

            this.tick++;

            for (int i = 0; i < 16; i++) {
               ItemStack stack = menu.getSlot(i / 4 * 9 + i % 4 + 5).getItem();
               if (stack != this.seen[i] && sameItem(this.seen[i], this.keys[i], stack)) {
                  String key = (String)this.keyOf.remove(this.seen[i]);
                  if (key != null) {
                     this.keyOf.put(stack, key);
                  }

                  this.seen[i] = stack;
               } else if (stack != this.seen[i]) {
                  if (this.seen[i] != null) {
                     this.keyOf.remove(this.seen[i]);
                  }

                  this.seen[i] = stack;
                  this.changedAt[i] = this.tick;
                  this.keys[i] = stack.isEmpty() ? "" : null;
                  this.version++;
               } else if (this.keys[i] == null && this.tick - this.changedAt[i] >= 3) {
                  String key = this.request(stack);
                  this.keys[i] = key == null ? "" : key;
                  this.version++;
                  if (key != null) {
                     this.keyOf.put(stack, key);
                     this.priced(key);
                  }
               }
            }

            this.sayTotal();
            this.button = this.offerButton(menu);
         }
      } else {
         if (this.inTrade) {
            this.leaveTrade();
         }
      }
   }

   private static boolean sameItem(ItemStack before, String key, ItemStack now) {
      if (before == null) {
         return false;
      } else {
         return ItemStack.matches(before, now) ? true : key != null && !key.isEmpty() && key.equals(keyFor(now));
      }
   }

   private static String keyFor(ItemStack stack) {
      if (stack.isEmpty()) {
         return null;
      } else {
         CompoundTag data = ((CustomData)stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)).copyTag();
         if (data.getStringOr("id", "").isEmpty()) {
            String name = ItemMatch.plain(stack.getHoverName().getString());
            return coinsIn(name) > 0.0 ? "coins#" + name : null;
         } else {
            return data + "#" + stack.getCount();
         }
      }
   }

   static boolean isTradeTitle(String title) {
      return title != null && title.strip().startsWith("You     ");
   }

   private void enterTrade(String title) {
      long now = System.currentTimeMillis();
      this.inTrade = true;
      if (!title.equals(this.tradeTitle) || now - this.leftAt >= 60000L) {
         this.resetTrade();
         this.tradeTitle = title;
         this.tick = 0;
         this.version++;
         this.values.values().removeIf(value -> now - value.at() > 300000L);
         this.likeByKey.keySet().retainAll(this.values.keySet());
         this.pricedByKey.keySet().retainAll(this.values.keySet());
         this.warm(now);
         HTTP.sendAsync(
            HttpRequest.newBuilder(URI.create("https://sky.coflnet.com/"))
               .method("HEAD", HttpRequest$BodyPublishers.noBody())
               .timeout(Duration.ofSeconds(5L))
               .build(),
            HttpResponse$BodyHandlers.discarding()
         );
      }
   }

   private void warm(long now) {
      if (now - ItemPrices.updatedMs() > 300000L) {
         ItemPrices.refresh(ok -> {});
      }

      Mayor.refresh();
   }

   private void leaveTrade() {
      this.inTrade = false;
      this.leftAt = System.currentTimeMillis();
      this.purchases.tradeClosed();
   }

   private void resetTrade() {
      this.tradeTitle = "";
      this.offeredFor = null;
      Arrays.fill(this.seen, null);
      Arrays.fill(this.keys, null);
      this.keyOf.clear();
      this.said.clear();
      this.totalSaid = "";
      this.failureSaid = false;
      this.version++;
   }

   private String request(ItemStack stack) {
      String name = ItemMatch.plain(stack.getHoverName().getString());
      CompoundTag data = ((CustomData)stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)).copyTag();
      String id = data.getStringOr("id", "");
      int count = stack.getCount();
      if (id.isEmpty()) {
         double coins = coinsIn(name);
         if (coins <= 0.0) {
            return null;
         } else {
            String key = "coins#" + name;
            this.values.put(key, new Value(Kind.COINS, name, coins, 1, null, null, Result.NONE, null, null, null, "", false, System.currentTimeMillis()));
            return key;
         }
      } else {
         String key = data + "#" + count;
         Value known = (Value)this.values.get(key);
         if (known != null && known.kind() != Kind.FAILED) {
            return key;
         } else {
            this.values.put(key, new Value(Kind.PENDING, name, 0.0, count, null, null, Result.NONE, null, null, null, "", false, System.currentTimeMillis()));
            this.queuedKeys.add(key);
            this.queuedAsks.add(new Ask(id, stack.getHoverName().getString(), count, customData(data), loreOf(stack)));
            if (!this.flushQueued) {
               this.flushQueued = true;
               Minecraft.getInstance().schedule(() -> this.flush());
            }

            return key;
         }
      }
   }

   private void flush() {
      this.flushQueued = false;
      Settings settings = new Settings(
         this.strictness.get(), this.source.get(), (int)this.compared.get(), this.listPrice.get() / 100.0, 0L, (int)this.salesDays.get()
      );

      for (int from = 0; from < this.queuedKeys.size(); from += 40) {
         int to = Math.min(this.queuedKeys.size(), from + 40);
         this.service.price(List.copyOf(this.queuedKeys.subList(from, to)), List.copyOf(this.queuedAsks.subList(from, to)), settings);
      }

      this.queuedKeys.clear();
      this.queuedAsks.clear();
   }

   static JsonObject customData(CompoundTag data) {
      return json(data).getAsJsonObject();
   }

   private static JsonElement json(Tag tag) {
      if (tag instanceof CompoundTag compound) {
         JsonObject out = new JsonObject();

         for (String key : compound.keySet()) {
            out.add(key, json(compound.get(key)));
         }

         return out;
      } else if (!(tag instanceof ListTag list)) {
         if (tag instanceof NumericTag number) {
            double value = number.doubleValue();
            return value == Math.rint(value) ? new JsonPrimitive((long)value) : new JsonPrimitive(value);
         } else {
            return new JsonPrimitive(tag == null ? "" : (String)tag.asString().orElse(""));
         }
      } else {
         JsonArray out = new JsonArray();

         for (int i = 0; i < list.size(); i++) {
            out.add(json(list.get(i)));
         }

         return out;
      }
   }

   private static List<String> loreOf(ItemStack stack) {
      List<String> lore = new ArrayList();
      ItemLore lines = (ItemLore)stack.get(DataComponents.LORE);
      if (lines != null) {
         for (Component line : lines.lines()) {
            lore.add(line.getString());
         }
      }

      return lore;
   }

   static Item item(String id, String name, CompoundTag data) {
      return Pricing.item(id, name, customData(data));
   }

   static double coinsIn(String name) {
      return name != null && name.endsWith(" coins") ? amountOf(name.substring(0, name.length() - " coins".length())) : 0.0;
   }

   public static double amountOf(String text) {
      String number = text.replace(",", "").strip();
      if (number.isEmpty()) {
         return 0.0;
      } else {
         char unit = Character.toLowerCase(number.charAt(number.length() - 1));
         double scale = unit == 'k' ? 1000.0 : (unit == 'm' ? 1000000.0 : (unit == 'b' ? 1.0E9 : 1.0));
         if (scale != 1.0) {
            number = number.substring(0, number.length() - 1);
         }

         try {
            return Double.parseDouble(number) * scale;
         } catch (NumberFormatException var6) {
            return 0.0;
         }
      }
   }

   private void showEarly(String key, Cofl first) {
      if (!(first.median() <= 0.0)) {
         Value pending = (Value)this.values.get(key);
         if (pending != null && pending.kind() == Kind.PENDING) {
            Result early = Result.NONE.withSlow(MarketCheck.slowSeller(first.volume() > 0.0 ? first.volume() : -1.0));
            Value interim = new Value(
               Kind.AUCTION, pending.name(), first.median(), pending.count(), null, first, early, null, null, null, "Coflnet estimate", true, now()
            );
            if (this.values.computeIfPresent(key, (k, v) -> v.kind() == Kind.PENDING ? interim : v) == interim) {
               Minecraft.getInstance().execute(() -> this.priced(key));
            }
         }
      }
   }

   private void publish(String key, Value value, Like like) {
      if (like == null) {
         this.likeByKey.remove(key);
      } else {
         this.likeByKey.put(key, like);
      }

      this.values.put(key, value);
      Minecraft.getInstance().execute(() -> this.priced(key));
   }

   private static CompletableFuture<String> getAsync(String url) {
      return HTTP.sendAsync(
            HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15L)).header("Accept", "application/json").GET().build(),
            HttpResponse$BodyHandlers.ofString()
         )
         .handle((response, failure) -> {
            if (failure != null) {
               Logger.warn("trade value: http failed url=" + url + " error=" + failure);
               return null;
            } else if (response.statusCode() == 200) {
               return (String)response.body();
            } else {
               Logger.warn("trade value: http status=" + response.statusCode() + " url=" + url);
               return null;
            }
         });
   }

   private static long now() {
      return System.currentTimeMillis();
   }

   private void priced(String key) {
      this.version++;
      if (this.asked != null && this.asked.key().equals(key)) {
         this.answerGetPrice();
      }

      if (this.isEnabled() && this.inTrade && this.chatLines.get() && this.onTheirSide(key)) {
         Value value = (Value)this.values.get(key);
         if (value != null && value.kind() != Kind.PENDING && value.kind() != Kind.COINS && !value.partial()) {
            if (value.kind() == Kind.FAILED) {
               if (!this.failureSaid) {
                  Chat.warn("Couldn't reach the auction price site, so some items have no value.");
               }

               this.failureSaid = true;
            } else {
               if (this.said.add(key)) {
                  Chat.send(this.chatLine(key, value));
               }
            }
         }
      }
   }

   private boolean onTheirSide(String key) {
      for (String slotKey : this.keys) {
         if (key.equals(slotKey)) {
            return true;
         }
      }

      return false;
   }

   private MutableComponent chatLine(String key, Value value) {
      MutableComponent line = Component.literal(value.name() + " ").withStyle(ChatFormatting.WHITE).append(this.valueText(key, value));
      if (value.market().refused()) {
         line.append(Component.literal("  ⚠ don't take").withStyle(ChatFormatting.RED));
      } else if (value.market().manipulated()) {
         line.append(Component.literal(Pricing.boosted(value.market()) ? "  ⚠ tier boosted" : "  ⚠ possible manipulation").withStyle(ChatFormatting.RED));
      }

      if (value.market().slow() != null) {
         line.append(Component.literal("  ⌛ slow seller").withStyle(ChatFormatting.YELLOW));
      }

      List<Component> hover = this.details(key, value, true);
      String closest = closestUuid(value);
      if (closest != null) {
         hover.add(darkGray("Click to open the closest sale on Coflnet"));
      }

      if (!hover.isEmpty()) {
         MutableComponent text = Component.empty();

         for (int i = 0; i < hover.size(); i++) {
            if (i > 0) {
               text.append("\n");
            }

            text.append((Component)hover.get(i));
         }

         line.withStyle(style -> {
            style = style.withHoverEvent(new ShowText(text));
            return closest == null ? style : style.withClickEvent(new OpenUrl(URI.create("https://sky.coflnet.com/auction/" + closest)));
         });
      }

      return line;
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private MutableComponent valueText(String key, Value value) {
      return switch (2.$SwitchMap$com$notmeower$client$impl$modules$skyblock$Pricing$Kind[value.kind().ordinal()]) {
         case 1 -> darkGray("checking…");
         case 2 -> darkGray("couldn't reach the price site");
         case 3 -> gray("no sales to go on");
         default -> {
            MutableComponent out = Component.literal(ItemMatch.coins(value.total())).withStyle(ChatFormatting.GOLD);
            if (value.count() > 1) {
               out.append(gray(" (" + value.count() + " × " + ItemMatch.coins(value.each()) + ")"));
            }

            if (value.market().refused()) {
               out.append(gray(" · ")).append(Component.literal("don't take").withStyle(ChatFormatting.RED));
            } else if (estimateOnly(value)) {
               out.append(gray(" · ")).append(Component.literal("no offer").withStyle(ChatFormatting.YELLOW));
            } else if (value.kind() != Kind.COINS) {
               out.append(gray(" · ")).append(Component.literal("offer " + ItemMatch.coins(this.offer(key, value))).withStyle(ChatFormatting.GREEN));
            }

            yield out;
         }
      };
   }

   private static String source(Value value) {
      if (value.kind() == Kind.BAZAAR) {
         return "Bazaar price";
      } else if (value.kind() == Kind.COINS) {
         return "coins";
      } else {
         String basis = value.basis() == null ? "" : value.basis();
         return value.partial() ? basis + ", checking sales…" : basis;
      }
   }

   private List<Component> details(String key, Value value, boolean full) {
      List<Component> out = new ArrayList();
      if (value.kind() == Kind.BAZAAR) {
         out.add(gray("Bazaar: sells instantly for " + ItemMatch.coins(value.each()) + " each"));
         return out;
      } else {
         warnings(value.market(), out);
         String source = source(value);
         if (!source.isEmpty()) {
            out.add(gray("Based on " + source));
         }

         double fees = this.fees(value);
         double cut = this.cutFor(key);
         if (!Double.isNaN(cut) && !value.market().refused()) {
            out.add(gray("Offer is " + Math.round(cut * 100.0) + "% under its value, fees included"));
         } else if (this.includeTaxes.get() && fees > 0.0) {
            out.add(
               gray(
                  "Resale fees taken off the offer: "
                     + ItemMatch.coins(fees)
                     + (value.kind() == Kind.BAZAAR ? " (Bazaar tax)" : " (listing fee + claim tax" + (Mayor.derpy() ? ", Derpy" : "") + ")")
               )
            );
         }

         Cofl cofl = value.cofl();
         if (cofl != null && cofl.median() > 0.0) {
            StringBuilder line = new StringBuilder("Coflnet estimate: ").append(ItemMatch.coins(cofl.median()));
            if (cofl.volume() > 0.0) {
               line.append(" · ").append(rate(cofl.volume()).toLowerCase(Locale.ROOT));
            }

            out.add(gray(line.toString()));
         }

         lowest(value, out);
         Estimate estimate = value.estimate();
         if (estimate != null && !estimate.shown().isEmpty()) {
            long now = now();
            Comparison closest = (Comparison)estimate.shown().get(0);
            if (closest.exact()) {
               out.add(
                  Component.literal("Closest sale: " + ItemMatch.coins(closest.sale().each()) + ", " + when(closest.sale(), now) + ", exactly the same")
                     .withStyle(ChatFormatting.WHITE)
               );
            } else {
               out.add(
                  Component.literal("Vs the closest sale (" + ItemMatch.coins(closest.sale().each()) + ", " + when(closest.sale(), now) + "):")
                     .withStyle(ChatFormatting.WHITE)
               );
               parts(closest, out);
            }

            if (estimate.shown().size() > 1) {
               if (!full) {
                  out.add(darkGray("Hold Shift for the other close sales"));
               } else {
                  out.add(Component.literal("Other close sales:").withStyle(ChatFormatting.WHITE));

                  for (int i = 1; i < estimate.shown().size(); i++) {
                     Comparison c = (Comparison)estimate.shown().get(i);
                     String adjusted = c.exact() ? ", exactly the same" : ", worth " + ItemMatch.coins(c.adjusted()) + " as this one";
                     out.add(gray("  " + ItemMatch.coins(c.sale().each()) + " " + when(c.sale(), now) + adjusted));
                  }
               }
            }

            return out;
         } else {
            return out;
         }
      }
   }

   private static void lowest(Value value, List<Component> out) {
      List<Component> lines = new ArrayList();
      Comparison listing = value.listing();
      if (listing != null) {
         String how = listing.exact() ? "" : " (a " + ItemMatch.coins(listing.sale().each()) + " listing" + biggestChanges(listing) + ")";
         lines.add(gray("  Like it on the AH now: ").append(gold(ItemMatch.coins(listing.adjusted()))).append(gray(how)));
      }

      Cofl cofl = value.cofl();
      if (cofl != null && cofl.lbin() > 0.0) {
         lines.add(gray("  Coflnet's lowest for its kind: ").append(gold(ItemMatch.coins(cofl.lbin()))));
      }

      Comparison build = value.build();
      if (build != null) {
         String amount = (build.allPriced() ? "" : "at least ") + ItemMatch.coins(build.adjusted());
         lines.add(gray("  Cost to build: ").append(gold(amount)).append(gray(" (plain " + ItemMatch.coins(build.sale().each()) + " + upgrades)")));
      }

      if (!lines.isEmpty()) {
         out.add(Component.literal("Lowest prices:").withStyle(ChatFormatting.WHITE));
         out.addAll(lines);
      }
   }

   private static String biggestChanges(Comparison c) {
      StringBuilder out = new StringBuilder();

      for (int i = 0; i < Math.min(2, c.parts().size()); i++) {
         out.append(", ").append(((Part)c.parts().get(i)).label());
      }

      if (c.parts().size() > 2) {
         out.append(" +").append(c.parts().size() - 2).append(" more");
      }

      return out.toString();
   }

   private static MutableComponent gold(String text) {
      return Component.literal(text).withStyle(ChatFormatting.GOLD);
   }

   private static void warnings(Result market, List<Component> out) {
      if (market.refused()) {
         out.add(Component.literal("⚠ Don't take: " + market.refuse()).withStyle(new ChatFormatting[]{ChatFormatting.RED, ChatFormatting.BOLD}));
      }

      if (market.manipulated()) {
         List<String> reasons = market.manipulation();
         boolean boosted = Pricing.boosted(market);
         out.add(Component.literal("⚠ " + redFlag(market)).withStyle(new ChatFormatting[]{ChatFormatting.RED, ChatFormatting.BOLD}));
         if (boosted) {
            out.add(Component.literal("  Priced against other Tier Boosted ones, not the real rarity").withStyle(ChatFormatting.RED));
         }

         for (String reason : boosted ? reasons.subList(1, reasons.size()) : reasons) {
            out.add(Component.literal("  " + reason).withStyle(ChatFormatting.RED));
         }
      }

      if (market.slow() != null) {
         out.add(Component.literal("⌛ " + market.slow()).withStyle(ChatFormatting.YELLOW));
      }

      for (String caution : market.cautions()) {
         out.add(Component.literal("⚠ " + caution).withStyle(ChatFormatting.YELLOW));
      }
   }

   private static String redFlag(Result market) {
      return Pricing.boosted(market) ? (String)market.manipulation().get(0) : "Possible market manipulation";
   }

   private static String when(Sale sale, long now) {
      if (!sale.sold()) {
         return "listed now";
      } else {
         String ago = ItemMatch.ago(sale.endMs(), now);
         return ago.isEmpty() ? "sold" : "sold " + ago;
      }
   }

   static String rate(double perDay) {
      if (perDay >= 1.5) {
         return "About " + Math.round(perDay) + " sell a day";
      } else {
         return perDay >= 0.75 ? "About 1 sells a day" : "About 1 sells every " + Math.max(2L, Math.round(1.0 / perDay)) + " days";
      }
   }

   private static void parts(Comparison c, List<Component> out) {
      List<Part> parts = c.parts();
      int shown = 0;
      int small = 0;

      for (Part part : parts) {
         if ((!part.priced() || !(Math.abs(part.value()) < 1000000.0)) && shown != 6) {
            MutableComponent line = Component.literal("  " + part.label() + "  ").withStyle(ChatFormatting.GRAY);
            if (!part.priced()) {
               line.append(darkGray("no price"));
            } else {
               line.append(Component.literal(ItemMatch.signed(part.value())).withStyle(part.value() >= 0.0 ? ChatFormatting.GREEN : ChatFormatting.RED));
            }

            out.add(line);
            shown++;
         } else {
            small++;
         }
      }

      if (small > 0) {
         out.add(darkGray("  " + small + (small == 1 ? " smaller difference" : " smaller differences")));
      }
   }

   private static MutableComponent gray(String text) {
      return Component.literal(text).withStyle(ChatFormatting.GRAY);
   }

   private static MutableComponent darkGray(String text) {
      return Component.literal(text).withStyle(ChatFormatting.DARK_GRAY);
   }

   private static String closestUuid(Value value) {
      if (value.estimate() != null && !value.estimate().shown().isEmpty()) {
         String uuid = ((Comparison)value.estimate().shown().get(0)).sale().uuid();
         return uuid.isEmpty() ? null : uuid;
      } else {
         return null;
      }
   }

   private double offer(String key, Value value) {
      if (value.kind() == Kind.COINS) {
         return value.total();
      } else if (!value.market().refused() && !estimateOnly(value)) {
         double cut = this.cutFor(key);
         double offer = !Double.isNaN(cut)
            ? value.total() * (1.0 - cut)
            : value.total() * (1.0 - this.offerCut.get() / 100.0) - (this.includeTaxes.get() ? this.fees(value) : 0.0);
         Priced priced = key == null ? null : (Priced)this.pricedByKey.get(key);
         long list = priced == null ? 0L : priced.list().price();
         return offerWithin(offer, list, list <= 0L ? 0.0 : (value.kind() == Kind.BAZAAR ? Fees.bazaar(list) : Fees.auctionHouse(list, Mayor.derpy())));
      } else {
         return 0.0;
      }
   }

   static double offerWithin(double offer, long list, double listFees) {
      double capped = list > 0L ? Math.min(offer, list - listFees) : offer;
      return Math.max(0.0, capped);
   }

   private static boolean estimateOnly(Value value) {
      return "Coflnet estimate only (price service unreachable)".equals(value.basis());
   }

   private double cutFor(String key) {
      Priced priced = key == null ? null : (Priced)this.pricedByKey.get(key);
      return priced == null ? Double.NaN : priced.offerCut();
   }

   private Value listedOf(String key, Value value) {
      Priced priced = key == null ? null : (Priced)this.pricedByKey.get(key);
      return priced == null ? value : priced.listedValue();
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private double fees(Value value) {
      return switch (2.$SwitchMap$com$notmeower$client$impl$modules$skyblock$Pricing$Kind[value.kind().ordinal()]) {
         case 4 -> Fees.bazaar(value.total());
         case 5 -> Fees.auctionHouse(value.total(), Mayor.derpy());
         default -> 0.0;
      };
   }

   private void sayTotal() {
      if (this.chatLines.get()) {
         Totals totals = this.totals(false);
         if (totals != null && totals.priced() >= 2 && !totals.signature().equals(this.totalSaid)) {
            this.totalSaid = totals.signature();
            MutableComponent line = this.totalLine(totals);
            long amount = ListPrice.round(totals.offer());
            if (amount > 0L && totals.refused() == 0) {
               line.withStyle(
                  style -> style.withClickEvent(new RunCommand("/th tradeoffer " + amount))
                     .withHoverEvent(
                        new ShowText(
                           gray("Click to offer " + ItemMatch.coins(amount) + ": says it in chat, and puts the coins in the trade when the trade menu is open")
                        )
                     )
               );
            }

            Chat.send(line);
         }
      }
   }

   private Totals totals(boolean early) {
      double total = 0.0;
      double offer = 0.0;
      int priced = 0;
      int unpriced = 0;
      int flagged = 0;
      int refused = 0;
      Set<String> onSide = new TreeSet();

      for (String key : this.keys) {
         if (key == null) {
            return null;
         }

         if (!key.isEmpty()) {
            Value value = (Value)this.values.get(key);
            if (value == null || value.kind() == Kind.PENDING || value.partial() && !early) {
               return null;
            }

            onSide.add(key);
            if (value.market().manipulated()) {
               flagged++;
            }

            if (value.market().refused()) {
               refused++;
            }

            if (value.kind() != Kind.FAILED && value.kind() != Kind.NONE && !estimateOnly(value)) {
               total += value.total();
               offer += this.offer(key, value);
               priced++;
            } else {
               unpriced++;
            }
         }
      }

      return new Totals(total, offer, priced, unpriced, flagged, refused, String.join("|", onSide));
   }

   private MutableComponent totalLine(Totals totals) {
      MutableComponent line = Component.literal("Total ")
         .withStyle(new ChatFormatting[]{ChatFormatting.WHITE, ChatFormatting.BOLD})
         .append(Component.literal(ItemMatch.coins(totals.total())).withStyle(ChatFormatting.GOLD))
         .append(gray(" · "))
         .append(Component.literal("offer " + ItemMatch.coins(totals.offer())).withStyle(ChatFormatting.GREEN));
      if (totals.unpriced() > 0) {
         line.append(gray(" (" + totals.unpriced() + " not priced)"));
      }

      if (totals.refused() > 0) {
         line.append(Component.literal(" (" + totals.refused() + " don't take)").withStyle(ChatFormatting.RED));
      }

      if (totals.flagged() > 0) {
         line.append(Component.literal("  ⚠ " + totals.flagged()).withStyle(ChatFormatting.RED));
      }

      return line;
   }

   private void tooltip(ItemStack stack, List<Component> lines) {
      if (this.inTrade && this.isEnabled()) {
         String key = (String)this.keyOf.get(stack);
         Value value = key == null ? null : (Value)this.values.get(key);
         if (value != null) {
            lines.add(Component.empty());
            lines.add(Component.literal("Worth ").withStyle(ChatFormatting.WHITE).append(this.valueText(key, value)));
            lines.addAll(this.details(key, value, Minecraft.getInstance().hasShiftDown()));
         }
      }
   }

   public static void paintPanel(GuiGraphicsExtractor graphics, AbstractContainerScreen<?> screen, int mouseX, int mouseY) {
      TradeValueModule module = I;
      if (module != null && module.isEnabled() && module.inTrade && !module.panel.is("Off")) {
         AccessorAbstractContainerScreen geometry = (AccessorAbstractContainerScreen)screen;
         int left = geometry.ashfall$getLeftPos();
         int imageWidth = geometry.ashfall$getImageWidth();
         boolean onLeft = module.panel.is("Left");
         int room = (onLeft ? left : screen.width - left - imageWidth) - 8;
         int width = Math.min(220, room);
         if (width >= 80) {
            Font font = Minecraft.getInstance().font;
            if (module.drawnVersion != module.version || module.drawnWidth != width) {
               module.drawn = module.wrap(font, width - 8);
               module.drawnVersion = module.version;
               module.drawnWidth = width;
            }

            int x = onLeft ? -width - 4 : imageWidth + 4;
            int top = module.paintButton(graphics, font, x, width, mouseX - left, mouseY - geometry.ashfall$getTopPos());
            int height = module.drawn.size() * 9 + 8;
            graphics.fill(x, top, x + width, top + height, -1072689132);
            int y = top + 4;

            for (FormattedCharSequence line : module.drawn) {
               graphics.text(font, line, x + 4, y, -1, true);
               y += 9;
            }
         }
      }
   }

   private int paintButton(GuiGraphicsExtractor graphics, Font font, int x, int width, int mouseX, int mouseY) {
      TradeValueModule.OfferButton state = this.button;
      int w = Math.min(width, font.width(state.label()) + 8);
      int h = 9 + 8 - 2;
      this.buttonX = x;
      this.buttonY = 0;
      this.buttonW = w;
      this.buttonH = h;
      boolean hover = state.ready() && mouseX >= x && mouseX < x + w && mouseY >= 0 && mouseY < h;
      int fill = !state.ready() ? -534107602 : (hover ? -264463799 : -533758662);
      graphics.fill(x, 0, x + w, h, fill);
      graphics.text(font, state.label(), x + 4, 3, state.ready() ? -1 : -8750470, state.ready());
      return h + 2;
   }

   public static boolean mouseClicked(AbstractContainerScreen<?> screen, double mouseX, double mouseY, int mouseButton) {
      TradeValueModule module = I;
      if (module != null && module.autoList.busy()) {
         module.autoList.cancel("You clicked in the menu, so listing stopped.");
         return false;
      } else if (module != null && module.isEnabled() && module.inTrade && !module.panel.is("Off") && module.buttonW != 0) {
         AccessorAbstractContainerScreen geometry = (AccessorAbstractContainerScreen)screen;
         double x = mouseX - geometry.ashfall$getLeftPos();
         double y = mouseY - geometry.ashfall$getTopPos();
         if (!(x < module.buttonX) && !(x >= module.buttonX + module.buttonW) && !(y < module.buttonY) && !(y >= module.buttonY + module.buttonH)) {
            if (mouseButton == 0 && module.button.ready()) {
               module.offerNow(module.button);
            }

            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private TradeValueModule.OfferButton offerButton(AbstractContainerMenu menu) {
      if (this.autoOffer.busy()) {
         return new TradeValueModule.OfferButton("Offering…", 0L, false);
      } else {
         Totals totals = this.totals(false);
         if (totals == null) {
            return new TradeValueModule.OfferButton("Finding prices…", 0L, false);
         } else if (totals.refused() > 0) {
            return new TradeValueModule.OfferButton(
               "Don't take: " + totals.refused() + (totals.refused() == 1 ? " item" : " items") + " in the trade", 0L, false
            );
         } else {
            long amount = ListPrice.round(totals.offer());
            if (totals.priced() != 0 && amount > 0L) {
               if (totals.signature().equals(this.offeredFor)) {
                  return new TradeValueModule.OfferButton("Offered " + ItemMatch.coins(this.offered), 0L, false);
               } else {
                  int slot = TradeOffer.coinsSlot(menu);
                  if (slot < 0) {
                     return new TradeValueModule.OfferButton("No coins button in this menu", 0L, false);
                  } else {
                     double left = TradeOffer.limitLeft(menu.getSlot(slot).getItem());
                     return left >= 0.0 && amount > left
                        ? new TradeValueModule.OfferButton("Over your daily limit (" + ItemMatch.coins(left) + " left)", 0L, false)
                        : new TradeValueModule.OfferButton("Offer " + ItemMatch.coins(amount), amount, true);
                  }
               }
            } else {
               return new TradeValueModule.OfferButton("Nothing to offer yet", 0L, false);
            }
         }
      }
   }

   private void offerNow(TradeValueModule.OfferButton state) {
      Totals totals = this.totals(false);
      this.offeredFor = totals == null ? null : totals.signature();
      this.offered = state.amount();
      this.autoOffer.start(state.amount(), true);
      this.button = new TradeValueModule.OfferButton("Offering…", 0L, false);
   }

   public void offerFromChat(long amount) {
      Minecraft minecraft = Minecraft.getInstance();
      if (!this.autoOffer.busy()) {
         if (this.isEnabled() && this.inTrade && minecraft.screen instanceof AbstractContainerScreen<?> screen && isTradeTitle(screen.getTitle().getString())) {
            TradeValueModule.OfferButton state = this.offerButton(screen.getMenu());
            if (state.ready()) {
               this.offerNow(state);
            } else {
               Chat.warn("Can't offer yet: " + state.label().toLowerCase(Locale.ROOT).replace("…", "") + ".");
            }
         } else {
            this.autoOffer.start(amount, false);
         }
      }
   }

   public String likeUrl(ItemStack stack) {
      String key = keyFor(stack);
      Like like = key == null ? null : (Like)this.likeByKey.get(key);
      return like != null && !like.uuid().isEmpty() ? "https://sky.coflnet.com/auction/" + like.uuid() : null;
   }

   public String coflLowestUrl(ItemStack stack) {
      String key = keyFor(stack);
      Value value = key == null ? null : (Value)this.values.get(key);
      if (value != null && value.cofl() != null && value.cofl().lbinLink() != null && !value.cofl().lbinLink().isEmpty()) {
         String link = value.cofl().lbinLink();
         return link.startsWith("http") ? link : "https://sky.coflnet.com/auction/" + link;
      } else {
         return null;
      }
   }

   public void searchAuctionHouse(ItemStack stack) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.getConnection() != null) {
         String name = baseName(stack);
         if (!name.isEmpty()) {
            minecraft.setScreen(null);
            minecraft.getConnection().sendCommand("ahs " + name);
            Logger.info("trade value: searched the auction house name=" + name);
         }
      }
   }

   static String baseName(ItemStack stack) {
      String name = ItemMatch.plain(stack.getHoverName().getString()).replaceAll("[✪➊➋➌➍➎]", "").strip();
      String modifier = ((CustomData)stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)).copyTag().getStringOr("modifier", "");
      if (!modifier.isEmpty()) {
         String word = modifier.split("_", 2)[0];
         if (name.toLowerCase(Locale.ROOT).startsWith(word.toLowerCase(Locale.ROOT) + " ")) {
            name = name.substring(word.length() + 1).strip();
         }
      }

      return name.replaceFirst("^\\[Lvl \\d+\\] ", "");
   }

   public List<Component> why(ItemStack stack) {
      List<Component> out = new ArrayList();
      String key = keyFor(stack);
      Like like = key == null ? null : (Like)this.likeByKey.get(key);
      if (like != null) {
         out.add(
            gray(
               "Most like it on the AH: "
                  + ItemMatch.coins(like.raw())
                  + (like.loaded() ? ", as loaded or more" : (like.close() ? ", the same item" : ", " + like.name()))
            )
         );
      }

      Priced priced = key == null ? null : (Priced)this.pricedByKey.get(key);
      if (priced != null && !priced.books().isEmpty()) {
         List<String> names = new ArrayList();
         int cheap = 0;

         for (Book book : priced.books()) {
            if (book.counts()) {
               names.add(enchantLabel(book.key(), book.level()));
            } else {
               cheap++;
            }
         }

         if (!names.isEmpty()) {
            out.add(gray("Counts: " + String.join(", ", names)));
         }

         if (cheap > 0) {
            out.add(
               darkGray(
                  cheap
                     + (cheap == 1 ? " enchantment" : " enchantments")
                     + " under "
                     + ItemMatch.coins(2000000.0)
                     + " left out"
                     + (priced.loaded() ? " (matched by how many it has)" : "")
               )
            );
         }
      }

      return out;
   }

   public List<Component> breakdown(ItemStack stack) {
      List<Component> out = new ArrayList();
      out.add(Component.literal(ItemMatch.plain(stack.getHoverName().getString())).withStyle(new ChatFormatting[]{ChatFormatting.WHITE, ChatFormatting.BOLD}));
      String key = keyFor(stack);
      Value value = key == null ? null : (Value)this.values.get(key);
      Quote quote = this.quote(stack);
      if (quote.state() != QuoteState.PRICED) {
         out.add(gray(quote.note()));
         if (value != null && value.kind() == Kind.AUCTION && "Coflnet estimate only (price service unreachable)".equals(value.basis())) {
            out.add(Component.empty());

            for (Component line : this.details(null, value, true)) {
               if (!line.getString().startsWith("Resale fees")) {
                  out.add(line);
               }
            }
         }

         return out;
      } else {
         Value listed = value == null ? null : this.listedOf(key, value);
         out.add(Component.literal("Lists for ").withStyle(ChatFormatting.GRAY).append(gold(ItemMatch.coins(quote.price()))));
         out.add(darkGray("  " + quote.note()));
         if (listed != null) {
            out.add(
               gray("Worth " + ItemMatch.coins(listed.total()) + " by Trade Value")
                  .append(darkGray(source(listed).isEmpty() ? "" : " (" + source(listed) + ")"))
            );
         }

         Like like = (Like)this.likeByKey.get(key);
         out.add(Component.empty());
         if (like == null) {
            out.add(gray("Nothing like it on the auction house now."));
         } else {
            out.add(Component.literal(like.loaded() ? "On the AH now, as loaded or more:" : "Most like it on the AH now:").withStyle(ChatFormatting.WHITE));
            out.add(gray("  " + like.name() + " asking ").append(gold(ItemMatch.coins(like.raw()))));
            if (!like.loaded() && Math.abs(like.each() - like.raw()) >= 1.0) {
               out.add(darkGray("  worth " + ItemMatch.coins(like.each()) + " as yours, its differences priced in"));
            }

            if (like.ceiling() > 0.0) {
               out.add(gray("  Cheapest as good or better: " + ItemMatch.coins(like.ceiling())).append(darkGray(" (never listed over this)")));
            }

            if (like.floor() > 0.0) {
               out.add(gray("  Cheapest worse one: " + ItemMatch.coins(like.floor())).append(darkGray(" (never listed under this)")));
            }

            out.add(
               like.soldEach() > 0.0
                  ? gray("  Ones like it sold for " + ItemMatch.coins(like.soldEach()) + " (last " + like.sold() + ")")
                  : darkGray("  Too few sold like it to go by (" + like.sold() + ")")
            );
         }

         Priced priced = (Priced)this.pricedByKey.get(key);
         if (priced != null && !priced.books().isEmpty()) {
            boolean loaded = priced.loaded();
            out.add(Component.empty());
            out.add(
               Component.literal("Enchantments")
                  .withStyle(ChatFormatting.WHITE)
                  .append(darkGray(loaded ? " (all cheap: matched by how many it has)" : " (books under " + ItemMatch.coins(2000000.0) + " don't count)"))
            );

            for (Book book : priced.books()) {
               MutableComponent linex = Component.literal("  " + enchantLabel(book.key(), book.level()) + "  ")
                  .withStyle(book.counts() ? ChatFormatting.GREEN : ChatFormatting.GRAY);
               linex.append(Double.isNaN(book.price()) ? darkGray("no book price") : gold(ItemMatch.coins(book.price())));
               if (!book.counts() && !loaded) {
                  linex.append(darkGray("  left out"));
               }

               out.add(linex);
            }
         }

         if (listed != null) {
            out.add(Component.empty());

            for (Component linex : this.details(null, listed, true)) {
               if (!linex.getString().startsWith("Resale fees")) {
                  out.add(linex);
               }
            }
         }

         return out;
      }
   }

   private static String enchantLabel(String key, int level) {
      return ItemMatch.enchantName(key) + " " + ItemMatch.roman(level);
   }

   public void getPrice() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null) {
         ItemStack held = minecraft.player.getMainHandItem();
         String key = keyFor(held);
         if (!held.isEmpty() && key != null && !key.startsWith("coins#")) {
            long now = now();
            Value old = (Value)this.values.get(key);
            if (old != null && now - old.at() > 60000L) {
               this.values.remove(key);
               this.likeByKey.remove(key);
               this.pricedByKey.remove(key);
            }

            this.asked = new Asked(key, held.copy(), now);
            this.warm(now);
            if (this.values.get(key) == null) {
               this.request(held);
            }

            Value value = (Value)this.values.get(key);
            if (value != null && value.kind() != Kind.PENDING && !value.partial()) {
               this.answerGetPrice();
            } else {
               Chat.send("Checking the price of " + ItemMatch.plain(held.getHoverName().getString()) + "…");
            }
         } else {
            Chat.warn("Hold a SkyBlock item to price it.");
         }
      }
   }

   private void answerGetPrice() {
      Asked question = this.asked;
      if (question != null) {
         Value value = (Value)this.values.get(question.key());
         if (value != null && value.kind() != Kind.PENDING && !value.partial()) {
            this.asked = null;
            Like like = (Like)this.likeByKey.get(question.key());
            String seller = like == null ? "" : like.seller().replace("-", "");
            if (!seller.isEmpty() && !this.sellerNames.containsKey(seller)) {
               getAsync("https://sessionserver.mojang.com/session/minecraft/profile/" + seller)
                  .completeOnTimeout(null, 4L, TimeUnit.SECONDS)
                  .thenAccept(
                     body -> {
                        JsonElement profile = Pricing.parse(body);
                        String name = profile != null && profile.isJsonObject() && profile.getAsJsonObject().has("name")
                           ? profile.getAsJsonObject().get("name").getAsString()
                           : "";
                        if (!name.isEmpty()) {
                           this.sellerNames.put(seller, name);
                        }

                        Minecraft.getInstance().execute(() -> this.sayPrice(question, value, like, name));
                     }
                  );
            } else {
               this.sayPrice(question, value, like, seller.isEmpty() ? "" : (String)this.sellerNames.get(seller));
            }
         }
      }
   }

   private void sayPrice(Asked question, Value value, Like like, String sellerName) {
      String name = ItemMatch.plain(question.stack().getHoverName().getString());
      if (value.kind() == Kind.FAILED) {
         Chat.warn("Couldn't reach the price site for " + name + ".");
      } else {
         Quote quote = this.quote(question.stack());
         MutableComponent head = Component.literal(name + "  ").withStyle(ChatFormatting.WHITE);
         if (quote.state() == QuoteState.PRICED) {
            head.append(gray("lists for ")).append(gold(ItemMatch.coins(quote.price())));
         }

         Value listed = this.listedOf(question.key(), value);
         head.append(gray(" · worth ")).append(gold(ItemMatch.coins(listed.total())));
         List<Component> hover = this.breakdown(question.stack());
         head.withStyle(style -> style.withHoverEvent(new ShowText(joined(hover))));
         Chat.send(head);
         if (like == null) {
            Chat.send(gray("  Nothing like it on the auction house now."));
         } else {
            MutableComponent line = gray("  On the AH now: ")
               .append(Component.literal(like.name()).withStyle(ChatFormatting.WHITE))
               .append(gray(" for "))
               .append(gold(ItemMatch.coins(like.raw())))
               .append(gray(sellerName != null && !sellerName.isEmpty() ? " by " : ""))
               .append(Component.literal(sellerName == null ? "" : sellerName).withStyle(ChatFormatting.AQUA));
            if (!like.uuid().isEmpty()) {
               URI uri = URI.create("https://sky.coflnet.com/auction/" + like.uuid());
               line.withStyle(
                  style -> style.withClickEvent(new OpenUrl(uri))
                     .withHoverEvent(
                        new ShowText(
                           gray(
                                 like.loaded()
                                    ? "As loaded or more than yours."
                                    : (like.close() ? "The same item." : "The closest one listed; worth " + ItemMatch.coins(like.each()) + " as yours.")
                              )
                              .append("\n")
                              .append(darkGray("Click to open it on Coflnet"))
                        )
                     )
               );
            }

            Chat.send(line);
         }

         Cofl cofl = listed.cofl();
         if (cofl != null) {
            MutableComponent line = gray("  Coflnet: ").append(gold(ItemMatch.coins(cofl.median()))).append(gray(" middle"));
            if (cofl.lbin() > 0.0) {
               line.append(gray(", ")).append(gold(ItemMatch.coins(cofl.lbin()))).append(gray(" lowest for its kind"));
            }

            String lowest = this.coflLowestUrl(question.stack());
            if (lowest != null) {
               URI uri = URI.create(lowest);
               line.withStyle(
                  style -> style.withClickEvent(new OpenUrl(uri)).withHoverEvent(new ShowText(darkGray("Click to open Coflnet's lowest for its kind")))
               );
            }

            Chat.send(line);
         }
      }
   }

   private static Component joined(List<Component> lines) {
      MutableComponent text = Component.empty();

      for (int i = 0; i < lines.size(); i++) {
         if (i > 0) {
            text.append("\n");
         }

         text.append((Component)lines.get(i));
      }

      return text;
   }

   public void openAutoList() {
      if (this.autoList.busy()) {
         Chat.warn("Already listing. Use ,autolist stop to stop.");
      } else {
         long now = now();
         this.values.values().removeIf(value -> now - value.at() > 60000L);
         this.likeByKey.keySet().retainAll(this.values.keySet());
         this.pricedByKey.keySet().retainAll(this.values.keySet());
         this.warm(now);
         Minecraft minecraft = Minecraft.getInstance();
         minecraft.schedule(() -> minecraft.setScreen(new AutoListScreen(this)));
      }
   }

   public void stopAutoList() {
      if (!this.autoList.busy()) {
         Chat.send("Nothing is being listed.");
      } else {
         this.autoList.cancel("Listing stopped.");
      }
   }

   public boolean autoListBusy() {
      return this.autoList.busy();
   }

   public Bought bought(ItemStack stack) {
      return this.purchases.bought(stack);
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public Quote quote(ItemStack stack) {
      // $VF: Couldn't be decompiled
      // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
      // java.lang.StackOverflowError
      //   at org.jetbrains.java.decompiler.struct.gen.VarType.remap(VarType.java:428)
      //   at org.jetbrains.java.decompiler.struct.gen.generics.GenericType.remap(GenericType.java:350)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.FieldExprent.getInferredExprType(FieldExprent.java:82)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.InvocationExprent.toJava(InvocationExprent.java:775)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.FunctionExprent.wrapOperandString(FunctionExprent.java:761)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.FunctionExprent.wrapOperandString(FunctionExprent.java:727)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.FunctionExprent.toJava(FunctionExprent.java:612)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.AssignmentExprent.toJava(AssignmentExprent.java:154)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:200)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.SwitchExprent.toJava(SwitchExprent.java:167)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.getCastedExprent(ExprProcessor.java:1014)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.ExitExprent.toJava(ExitExprent.java:86)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.listToJava(ExprProcessor.java:891)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.BasicBlockStatement.toJava(BasicBlockStatement.java:91)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.IfStatement.toJava(IfStatement.java:238)
      //   at org.jetbrains.java.decompiler.modules.decompiler.ExprProcessor.jmpWrapper(ExprProcessor.java:829)
      //   at org.jetbrains.java.decompiler.modules.decompiler.stats.SequenceStatement.toJava(SequenceStatement.java:107)
      //
      // Bytecode:
      // 000: aload 1
      // 001: invokestatic com/notmeower/client/impl/modules/skyblock/TradeValueModule.keyFor (Lnet/minecraft/world/item/ItemStack;)Ljava/lang/String;
      // 004: astore 2
      // 005: aload 2
      // 006: ifnull 013
      // 009: aload 2
      // 00a: ldc_w "coins#"
      // 00d: invokevirtual java/lang/String.startsWith (Ljava/lang/String;)Z
      // 010: ifeq 023
      // 013: new com/notmeower/client/impl/modules/skyblock/TradeValueModule$Quote
      // 016: dup
      // 017: getstatic com/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState.NONE Lcom/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState;
      // 01a: lconst_0
      // 01b: ldc_w "Can't be priced"
      // 01e: lconst_0
      // 01f: invokespecial com/notmeower/client/impl/modules/skyblock/TradeValueModule$Quote.<init> (Lcom/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState;JLjava/lang/String;J)V
      // 022: areturn
      // 023: aload 0
      // 024: getfield com/notmeower/client/impl/modules/skyblock/TradeValueModule.values Ljava/util/Map;
      // 027: aload 2
      // 028: invokeinterface java/util/Map.get (Ljava/lang/Object;)Ljava/lang/Object; 2
      // 02d: checkcast com/notmeower/client/impl/modules/skyblock/Pricing$Value
      // 030: astore 3
      // 031: aload 3
      // 032: ifnonnull 049
      // 035: aload 0
      // 036: aload 1
      // 037: invokevirtual com/notmeower/client/impl/modules/skyblock/TradeValueModule.request (Lnet/minecraft/world/item/ItemStack;)Ljava/lang/String;
      // 03a: pop
      // 03b: aload 0
      // 03c: getfield com/notmeower/client/impl/modules/skyblock/TradeValueModule.values Ljava/util/Map;
      // 03f: aload 2
      // 040: invokeinterface java/util/Map.get (Ljava/lang/Object;)Ljava/lang/Object; 2
      // 045: checkcast com/notmeower/client/impl/modules/skyblock/Pricing$Value
      // 048: astore 3
      // 049: aload 3
      // 04a: ifnull 05e
      // 04d: aload 3
      // 04e: invokevirtual com/notmeower/client/impl/modules/skyblock/Pricing$Value.kind ()Lcom/notmeower/client/impl/modules/skyblock/Pricing$Kind;
      // 051: getstatic com/notmeower/client/impl/modules/skyblock/Pricing$Kind.PENDING Lcom/notmeower/client/impl/modules/skyblock/Pricing$Kind;
      // 054: if_acmpeq 05e
      // 057: aload 3
      // 058: invokevirtual com/notmeower/client/impl/modules/skyblock/Pricing$Value.partial ()Z
      // 05b: ifeq 06e
      // 05e: new com/notmeower/client/impl/modules/skyblock/TradeValueModule$Quote
      // 061: dup
      // 062: getstatic com/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState.PENDING Lcom/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState;
      // 065: lconst_0
      // 066: ldc_w "Checking its price…"
      // 069: lconst_0
      // 06a: invokespecial com/notmeower/client/impl/modules/skyblock/TradeValueModule$Quote.<init> (Lcom/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState;JLjava/lang/String;J)V
      // 06d: areturn
      // 06e: getstatic com/notmeower/client/impl/modules/skyblock/TradeValueModule$2.$SwitchMap$com$notmeower$client$impl$modules$skyblock$Pricing$Kind [I
      // 071: aload 3
      // 072: invokevirtual com/notmeower/client/impl/modules/skyblock/Pricing$Value.kind ()Lcom/notmeower/client/impl/modules/skyblock/Pricing$Kind;
      // 075: invokevirtual com/notmeower/client/impl/modules/skyblock/Pricing$Kind.ordinal ()I
      // 078: iaload
      // 079: tableswitch 71 2 6 35 53 71 71 53
      // 09c: new com/notmeower/client/impl/modules/skyblock/TradeValueModule$Quote
      // 09f: dup
      // 0a0: getstatic com/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState.NONE Lcom/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState;
      // 0a3: lconst_0
      // 0a4: ldc_w "Couldn't reach the price site"
      // 0a7: lconst_0
      // 0a8: invokespecial com/notmeower/client/impl/modules/skyblock/TradeValueModule$Quote.<init> (Lcom/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState;JLjava/lang/String;J)V
      // 0ab: goto 193
      // 0ae: new com/notmeower/client/impl/modules/skyblock/TradeValueModule$Quote
      // 0b1: dup
      // 0b2: getstatic com/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState.NONE Lcom/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState;
      // 0b5: lconst_0
      // 0b6: ldc_w "No sales to price it from"
      // 0b9: lconst_0
      // 0ba: invokespecial com/notmeower/client/impl/modules/skyblock/TradeValueModule$Quote.<init> (Lcom/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState;JLjava/lang/String;J)V
      // 0bd: goto 193
      // 0c0: aload 0
      // 0c1: getfield com/notmeower/client/impl/modules/skyblock/TradeValueModule.pricedByKey Ljava/util/Map;
      // 0c4: aload 2
      // 0c5: invokeinterface java/util/Map.get (Ljava/lang/Object;)Ljava/lang/Object; 2
      // 0ca: checkcast com/notmeower/client/impl/modules/skyblock/Lookup$Priced
      // 0cd: astore 4
      // 0cf: aload 0
      // 0d0: getfield com/notmeower/client/impl/modules/skyblock/TradeValueModule.listPrice Lcom/notmeower/client/api/settings/NumberSetting;
      // 0d3: invokevirtual com/notmeower/client/api/settings/NumberSetting.get ()D
      // 0d6: ldc2_w 100.0
      // 0d9: ddiv
      // 0da: dstore 5
      // 0dc: aload 4
      // 0de: ifnull 120
      // 0e1: aload 4
      // 0e3: invokevirtual com/notmeower/client/impl/modules/skyblock/Lookup$Priced.listShare ()D
      // 0e6: dload 5
      // 0e8: dsub
      // 0e9: invokestatic java/lang/Math.abs (D)D
      // 0ec: ldc2_w 1.0E-9
      // 0ef: dcmpl
      // 0f0: ifle 116
      // 0f3: aload 0
      // 0f4: getfield com/notmeower/client/impl/modules/skyblock/TradeValueModule.values Ljava/util/Map;
      // 0f7: aload 2
      // 0f8: invokeinterface java/util/Map.remove (Ljava/lang/Object;)Ljava/lang/Object; 2
      // 0fd: pop
      // 0fe: aload 0
      // 0ff: aload 1
      // 100: invokevirtual com/notmeower/client/impl/modules/skyblock/TradeValueModule.request (Lnet/minecraft/world/item/ItemStack;)Ljava/lang/String;
      // 103: pop
      // 104: new com/notmeower/client/impl/modules/skyblock/TradeValueModule$Quote
      // 107: dup
      // 108: getstatic com/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState.PENDING Lcom/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState;
      // 10b: lconst_0
      // 10c: ldc_w "Checking its price…"
      // 10f: lconst_0
      // 110: invokespecial com/notmeower/client/impl/modules/skyblock/TradeValueModule$Quote.<init> (Lcom/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState;JLjava/lang/String;J)V
      // 113: goto 193
      // 116: aload 4
      // 118: invokevirtual com/notmeower/client/impl/modules/skyblock/Lookup$Priced.list ()Lcom/notmeower/client/impl/modules/skyblock/ListPrice$Priced;
      // 11b: astore 7
      // 11d: goto 156
      // 120: aload 3
      // 121: invokevirtual com/notmeower/client/impl/modules/skyblock/Pricing$Value.kind ()Lcom/notmeower/client/impl/modules/skyblock/Pricing$Kind;
      // 124: getstatic com/notmeower/client/impl/modules/skyblock/Pricing$Kind.BAZAAR Lcom/notmeower/client/impl/modules/skyblock/Pricing$Kind;
      // 127: if_acmpne 140
      // 12a: bipush 1
      // 12b: aload 3
      // 12c: invokevirtual com/notmeower/client/impl/modules/skyblock/Pricing$Value.each ()D
      // 12f: dconst_0
      // 130: aconst_null
      // 131: aload 3
      // 132: invokevirtual com/notmeower/client/impl/modules/skyblock/Pricing$Value.count ()I
      // 135: bipush 0
      // 136: dload 5
      // 138: invokestatic com/notmeower/client/impl/modules/skyblock/ListPrice.listPrice (ZDDLcom/notmeower/client/impl/modules/skyblock/ListPrice$Cheapest;IZD)Lcom/notmeower/client/impl/modules/skyblock/ListPrice$Priced;
      // 13b: astore 7
      // 13d: goto 156
      // 140: new com/notmeower/client/impl/modules/skyblock/TradeValueModule$Quote
      // 143: dup
      // 144: getstatic com/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState.NONE Lcom/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState;
      // 147: lconst_0
      // 148: ldc_w "Price service unreachable: type a price"
      // 14b: aload 3
      // 14c: invokevirtual com/notmeower/client/impl/modules/skyblock/Pricing$Value.total ()D
      // 14f: d2l
      // 150: invokespecial com/notmeower/client/impl/modules/skyblock/TradeValueModule$Quote.<init> (Lcom/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState;JLjava/lang/String;J)V
      // 153: goto 193
      // 156: aload 7
      // 158: invokevirtual com/notmeower/client/impl/modules/skyblock/ListPrice$Priced.price ()J
      // 15b: lconst_0
      // 15c: lcmp
      // 15d: ifle 181
      // 160: new com/notmeower/client/impl/modules/skyblock/TradeValueModule$Quote
      // 163: dup
      // 164: getstatic com/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState.PRICED Lcom/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState;
      // 167: aload 7
      // 169: invokevirtual com/notmeower/client/impl/modules/skyblock/ListPrice$Priced.price ()J
      // 16c: aload 7
      // 16e: invokevirtual com/notmeower/client/impl/modules/skyblock/ListPrice$Priced.note ()Ljava/lang/String;
      // 171: aload 0
      // 172: aload 2
      // 173: aload 3
      // 174: invokevirtual com/notmeower/client/impl/modules/skyblock/TradeValueModule.listedOf (Ljava/lang/String;Lcom/notmeower/client/impl/modules/skyblock/Pricing$Value;)Lcom/notmeower/client/impl/modules/skyblock/Pricing$Value;
      // 177: invokevirtual com/notmeower/client/impl/modules/skyblock/Pricing$Value.total ()D
      // 17a: d2l
      // 17b: invokespecial com/notmeower/client/impl/modules/skyblock/TradeValueModule$Quote.<init> (Lcom/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState;JLjava/lang/String;J)V
      // 17e: goto 193
      // 181: new com/notmeower/client/impl/modules/skyblock/TradeValueModule$Quote
      // 184: dup
      // 185: getstatic com/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState.NONE Lcom/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState;
      // 188: lconst_0
      // 189: ldc_w "No sales to price it from"
      // 18c: lconst_0
      // 18d: invokespecial com/notmeower/client/impl/modules/skyblock/TradeValueModule$Quote.<init> (Lcom/notmeower/client/impl/modules/skyblock/TradeValueModule$QuoteState;JLjava/lang/String;J)V
      // 190: goto 193
      // 193: areturn
   }

   public void startAutoList(List<Job> jobs) {
      if (!LocationUtils.inSkyblock()) {
         Chat.warn("Auto List only works in SkyBlock.");
      } else if (jobs.isEmpty()) {
         Chat.warn("Nothing picked has a price yet, so nothing was listed.");
      } else {
         long total = 0L;
         int underCost = 0;

         for (Job job : jobs) {
            total += job.price();
            if (job.paid() > 0L && job.price() < job.paid()) {
               underCost++;
            }
         }

         String loss = underCost == 0 ? "" : " " + underCost + (underCost == 1 ? " is" : " are") + " under what you paid.";
         Chat.send(
            "Listing "
               + jobs.size()
               + (jobs.size() == 1 ? " item" : " items")
               + " for "
               + ItemMatch.coins(total)
               + "."
               + loss
               + " Close the menu or type ,autolist stop to stop."
         );
         AutoList$Pace pace = this.listSpeed.is("Fast") ? AutoList$Pace.FAST : (this.listSpeed.is("Careful") ? AutoList$Pace.CAREFUL : AutoList$Pace.NORMAL);
         this.autoList.start(jobs, pace);
      }
   }

   private List<FormattedCharSequence> wrap(Font font, int width) {
      List<FormattedCharSequence> out = new ArrayList();

      for (Component line : this.panelLines()) {
         out.addAll(font.split(line, width));
      }

      return out;
   }

   private List<Component> panelLines() {
      List<Component> out = new ArrayList();
      out.add(
         Component.literal("Their offer")
            .withStyle(new ChatFormatting[]{ChatFormatting.WHITE, ChatFormatting.BOLD})
            .append(darkGray("  hover an item for why"))
      );
      int items = 0;

      for (int i = 0; i < 16; i++) {
         if (this.seen[i] != null && !this.seen[i].isEmpty()) {
            String key = this.keys[i];
            if (!"".equals(key)) {
               items++;
               Value value = key == null ? null : (Value)this.values.get(key);
               String name = value != null ? value.name() : ItemMatch.plain(this.seen[i].getHoverName().getString());
               out.add(Component.literal(name + (this.seen[i].getCount() > 1 ? " ×" + this.seen[i].getCount() : "")).withStyle(ChatFormatting.WHITE));
               if (value == null) {
                  out.add(darkGray("  checking…"));
               } else {
                  MutableComponent line = Component.literal("  ").append(this.valueText(key, value));
                  String source = source(value);
                  if (!source.isEmpty() && value.kind() != Kind.COINS) {
                     line.append(darkGray("  " + source));
                  }

                  out.add(line);
                  if (value.market().refused()) {
                     out.add(Component.literal("  ⚠ Don't take: " + value.market().refuse()).withStyle(ChatFormatting.RED));
                  } else if (value.market().manipulated()) {
                     out.add(Component.literal("  ⚠ " + redFlag(value.market())).withStyle(ChatFormatting.RED));
                  }

                  if (value.market().slow() != null) {
                     out.add(Component.literal("  ⌛ " + value.market().slow()).withStyle(ChatFormatting.YELLOW));
                  } else if (!value.market().manipulated() && !value.market().cautions().isEmpty()) {
                     out.add(Component.literal("  ⚠ " + (String)value.market().cautions().get(0)).withStyle(ChatFormatting.YELLOW));
                  }
               }
            }
         }
      }

      if (items == 0) {
         out.add(darkGray("Nothing offered yet"));
         return out;
      } else {
         Totals totals = this.totals(true);
         if (totals != null && totals.priced() > 0) {
            out.add(Component.empty());
            out.add(this.totalLine(totals));
         }

         return out;
      }
   }

   private record OfferButton(String label, long amount, boolean ready) {
   }
}
