package com.notmeower.client.impl.modules.skyblock;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.ContainerContentsEvent;
import com.notmeower.client.impl.events.ContainerSlotEvent;
import com.notmeower.client.impl.modules.skyblock.LowballCheckModule.Ad;
import com.notmeower.client.impl.modules.skyblock.LowballCheckModule.BankApi;
import com.notmeower.client.impl.modules.skyblock.LowballCheckModule.Callout;
import com.notmeower.client.impl.modules.skyblock.LowballCheckModule.Liquid;
import com.notmeower.client.impl.modules.skyblock.LowballClaims.Gap;
import com.notmeower.client.impl.modules.skyblock.LowballClaims.Line;
import com.notmeower.client.impl.utils.InvActions;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.mixin.AccessorChatComponent;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpClient$Redirect;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse$BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.ClickEvent.RunCommand;
import net.minecraft.network.chat.HoverEvent.ShowText;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

public class LowballCheckModule extends Module {
   public static LowballCheckModule I;
   private static final String STATS_PAGE = "https://sky.shiiyu.moe/stats/";
   private static final String SOOPY = "https://soopy.dev/api/v2/player_skyblock/";
   private static final Pattern FIGURES = Pattern.compile("purse:(-?[0-9.]+(?:[eE][-+]?\\d+)?),bank:(-?[0-9.]+(?:[eE][-+]?\\d+)?)");
   private static final Pattern PROFILE = Pattern.compile("profile_cute_name:\"([^\"]*)\"");
   private static final Pattern UUID = Pattern.compile("uuid:\"([0-9a-f]{32})\",profile_id");
   private static final String REFUSED_REPEAT = "You cannot say the same message twice!";
   private static final long KEEP_MS = 300000L;
   private static final int SEARCH = 100;
   private static final int KEEP_CALLOUTS = 64;
   private static final int RECENT = 6;
   private static final Duration TIMEOUT = Duration.ofSeconds(8L);
   private static final Duration SOOPY_TIMEOUT = Duration.ofSeconds(25L);
   private static final int GREEN = 5635925;
   private static final int RED = 16733525;
   private static final int YELLOW = 16777045;
   private static final int GREY = 11184810;
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient$Redirect.NORMAL).build();
   static final ExecutorService LOOKUPS = Executors.newFixedThreadPool(3, Thread.ofPlatform().name("ashfall-lowball-check-", 0L).daemon(true).factory());
   private final NumberSetting calledOutCount = this.register(new NumberSetting("Callout count", 0.0, 0.0, 1.0E9, 1.0));
   private final ActionSetting counter = this.register((new ActionSetting("Called out", "", new Runnable() {
      {
         Objects.requireNonNull(LowballCheckModule.this);
      }

      public void run() {
         long count = (long)LowballCheckModule.this.calledOutCount.get();
         Chat.send("You've called out " + count + (count == 1L ? " lowballer." : " lowballers."));
      }
   }) {
      {
         Objects.requireNonNull(LowballCheckModule.this);
      }

      @Override
      public String button() {
         return String.valueOf((long)LowballCheckModule.this.calledOutCount.get());
      }
   }).describe("How many lowballers you've called out in all chat."));
   private final Map<String, Liquid> known = new HashMap();
   private final Map<String, List<Ad>> waiting = new HashMap();
   private final Queue<Map$Entry<String, Liquid>> arrived = new ConcurrentLinkedQueue();
   private final List<Ad> ready = new ArrayList();
   private final Map<Integer, Callout> callouts = new LinkedHashMap<Integer, Callout>() {
      {
         Objects.requireNonNull(LowballCheckModule.this);
      }

      protected boolean removeEldestEntry(Map$Entry<Integer, Callout> eldest) {
         return this.size() > 64;
      }
   };
   private final Set<Integer> calledOut = new HashSet();
   private int nextCallout;
   private final Deque<String> sent = new ArrayDeque();
   private Callout lastCallout;
   private long lastCalloutAt;
   private boolean retried;
   private boolean tagged;
   private static final String VISIT_BUTTON = "Visit player island";
   private static final long VISIT_WAIT_MS = 8000L;
   private static final Pattern NAME = Pattern.compile("\\w{1,16}");
   private String visiting;
   private long visitAskedAt;
   private int visitContainer = Integer.MIN_VALUE;
   private int visitSlot = -1;
   private long visitClickAt;

   public LowballCheckModule() {
      super("Lowball Checker", "Checks the purse and bank of players advertising lowballs in chat", Category.LOWBALL, -1);
      I = this;
      this.calledOutCount.internal();
      this.calledOutCount.visibleWhen(new BooleanSupplier() {
         {
            Objects.requireNonNull(LowballCheckModule.this);
         }

         public boolean getAsBoolean() {
            return false;
         }
      });
   }

   @Override
   protected void onDisable() {
      this.known.clear();
      this.waiting.clear();
      this.arrived.clear();
      this.ready.clear();
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer() && LocationUtils.inSkyblock()) {
         String plain = ChatFormatting.stripFormatting(event.getMessage());
         if (plain != null) {
            plain = plain.strip();
            if (plain.equals("You cannot say the same message twice!")) {
               this.refused();
            } else {
               Line line = LowballClaims.allChat(plain);
               if (line != null) {
                  Minecraft minecraft = Minecraft.getInstance();
                  if (minecraft.player == null || !line.sender().equalsIgnoreCase(minecraft.player.getGameProfile().name())) {
                     double claim = LowballClaims.claim(line.message());
                     if (claim <= 0.0) {
                        if (LowballClaims.mentions(line.message())) {
                           Logger.info("lowball check: mentions lowballing, no claim read name=" + line.sender() + " message=" + line.message());
                        }
                     } else {
                        Ad ad = new Ad(event.getComponent(), event.getMessage(), line.sender(), claim);
                        String key = line.sender().toLowerCase(Locale.ROOT);
                        Liquid liquid = (Liquid)this.known.get(key);
                        boolean needsBankApi = liquid != null && liquid.problem() == null && liquid.api() == BankApi.UNKNOWN && liquid.total() < claim * 0.95;
                        if (liquid != null && !needsBankApi && System.currentTimeMillis() - liquid.at() < 300000L) {
                           this.ready.add(ad);
                        } else {
                           List<Ad> ads = (List<Ad>)this.waiting.get(key);
                           if (ads != null) {
                              ads.add(ad);
                           } else {
                              List<Ad> var14 = new ArrayList();
                              var14.add(ad);
                              this.waiting.put(key, var14);
                              String name = line.sender();
                              LOOKUPS.execute(() -> this.arrived.add(Map.entry(key, fetch(name, claim))));
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      this.clickVisitButton();

      Map$Entry<String, Liquid> answer;
      while ((answer = (Map$Entry<String, Liquid>)this.arrived.poll()) != null) {
         if (answer.getValue().keep()) {
            this.known.put(answer.getKey(), answer.getValue());
         } else {
            this.known.remove(answer.getKey());
         }

         List<Ad> ads = (List<Ad>)this.waiting.remove(answer.getKey());
         if (ads != null) {
            for (Ad ad : ads) {
               this.tag(ad, answer.getValue());
            }
         }
      }

      if (!this.ready.isEmpty()) {
         for (Ad ad : this.ready) {
            this.tag(ad, (Liquid)this.known.get(ad.name().toLowerCase(Locale.ROOT)));
         }

         this.ready.clear();
      }

      if (this.known.size() > 256) {
         long now = System.currentTimeMillis();
         this.known.values().removeIf(liquid -> now - liquid.at() >= 300000L);
      }

      this.rescaleIfTagged();
   }

   private void tag(Ad ad, Liquid liquid) {
      Minecraft minecraft = Minecraft.getInstance();
      if (liquid != null && minecraft.gui != null) {
         List<GuiMessage> messages = ((AccessorChatComponent)minecraft.gui.getChat()).ashfall$getAllMessages();
         int end = Math.min(messages.size(), 100);
         int found = -1;

         for (int i = 0; i < end && found < 0; i++) {
            if (((GuiMessage)messages.get(i)).content() == ad.line()) {
               found = i;
            }
         }

         for (int ix = 0; ix < end && found < 0; ix++) {
            if (((GuiMessage)messages.get(ix)).content().getString().equals(ad.text())) {
               found = ix;
            }
         }

         if (found < 0) {
            Logger.info("lowball check: ad no longer in chat name=" + ad.name());
         } else {
            GuiMessage message = (GuiMessage)messages.get(found);
            Component content = message.content().copy().append(this.label(ad, liquid));
            messages.set(found, new GuiMessage(message.addedTime(), content, message.signature(), message.source(), message.tag()));
            this.tagged = true;
         }
      }
   }

   private void rescaleIfTagged() {
      if (this.tagged) {
         this.tagged = false;
         ChatComponent chat = Minecraft.getInstance().gui.getChat();
         int scroll = ((AccessorChatComponent)chat).ashfall$getScrollPos();
         chat.rescaleChat();
         ((AccessorChatComponent)chat).ashfall$setScrollPos(scroll);
      }
   }

   private MutableComponent label(Ad ad, Liquid liquid) {
      if (liquid.problem() != null) {
         return Component.literal(" [" + liquid.problem() + "]").setStyle(Style.EMPTY.withColor(11184810));
      } else {
         double total = liquid.total();
         Gap gap = LowballClaims.gap(total, ad.claim(), liquid.bankHidden());
         StringBuilder hover = new StringBuilder().append("Purse ").append(ItemMatch.coins(liquid.purse()));
         if (liquid.bankHidden()) {
            hover.append(" + personal bank ")
               .append(ItemMatch.coins(liquid.bank()))
               .append(" = ")
               .append(ItemMatch.coins(total))
               .append(" showing, co-op bank hidden");
         } else {
            hover.append(" + bank ").append(ItemMatch.coins(liquid.bank())).append(" = ").append(ItemMatch.coins(total)).append(" liquid");
         }

         hover.append("\nSays ").append(ItemMatch.coins(ad.claim()));
         if (liquid.bankHidden()) {
            hover.append("\nBank API is OFF: their co-op bank can't be seen, so this may not be a lie.");
         } else if (liquid.bank() <= 0.0) {
            hover.append(liquid.api() == BankApi.ON ? "\nBank API is on: their bank really is empty." : "\nBank reads 0: empty, or their bank API is off.");
         } else if (liquid.api() == BankApi.ON) {
            hover.append("\nBank API is on: co-op and personal bank both counted.");
         }

         hover.append("\nProfile ").append(liquid.profile()).append(", from SkyCrypt. Can be up to an hour old.");
         if (gap == Gap.HONEST) {
            hover.append("\n\nClick to visit their island.");
            return Component.literal(" [✔ " + ItemMatch.coins(total) + " liquid]")
               .setStyle(
                  Style.EMPTY
                     .withColor(5635925)
                     .withHoverEvent(new ShowText(Component.literal(hover.toString())))
                     .withClickEvent(new RunCommand("/th lbvisit " + ad.name()))
               );
         } else {
            int id = this.nextCallout++;
            this.callouts.put(id, new Callout(ad.name(), ad.claim(), total, gap));
            hover.append("\n\nClick to call them out in all chat.");
            String text = gap == Gap.BANK_HIDDEN
               ? " [? " + ItemMatch.coins(total) + " showing, co-op bank hidden vs " + ItemMatch.coins(ad.claim()) + "]"
               : " [✘ " + ItemMatch.coins(total) + " liquid vs " + ItemMatch.coins(ad.claim()) + "]";
            return Component.literal(text)
               .setStyle(
                  Style.EMPTY
                     .withColor(gap == Gap.BANK_HIDDEN ? 16777045 : 16733525)
                     .withHoverEvent(new ShowText(Component.literal(hover.toString())))
                     .withClickEvent(new RunCommand("/th lbcallout " + id))
               );
         }
      }
   }

   public void visit(String name) {
      name = name.strip();
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      if (connection != null && NAME.matcher(name).matches()) {
         this.visiting = name;
         this.visitAskedAt = System.currentTimeMillis();
         this.visitSlot = -1;
         connection.sendCommand("visit " + name);
         Logger.info("lowball check: visiting name=" + name);
      }
   }

   @EventHandler
   private void onMenu(ContainerContentsEvent event) {
      this.findVisitButton(event.menu());
   }

   @EventHandler
   private void onMenuSlot(ContainerSlotEvent event) {
      this.findVisitButton(event.menu());
   }

   private void findVisitButton(AbstractContainerMenu menu) {
      if (this.visiting != null && this.visitSlot < 0) {
         if (System.currentTimeMillis() - this.visitAskedAt > 8000L) {
            this.visiting = null;
         } else {
            int own = menu.slots.size() - 36;

            for (int slot = 0; slot < own; slot++) {
               ItemStack stack = menu.getSlot(slot).getItem();
               if (!stack.isEmpty() && "Visit player island".equals(ChatFormatting.stripFormatting(stack.getHoverName().getString()))) {
                  if (!listsPlayer(stack, this.visiting)) {
                     Logger.warn("lowball check: visit button does not name the player name=" + this.visiting);
                     this.visiting = null;
                     return;
                  }

                  this.visitContainer = menu.containerId;
                  this.visitSlot = slot;
                  this.visitClickAt = System.currentTimeMillis() + ThreadLocalRandom.current().nextLong(180L, 380L);
                  return;
               }
            }
         }
      }
   }

   private static boolean listsPlayer(ItemStack stack, String name) {
      ItemLore lore = (ItemLore)stack.get(DataComponents.LORE);
      if (lore == null) {
         return false;
      } else {
         Pattern word = Pattern.compile("(?i)(?<![\\w])" + Pattern.quote(name) + "(?![\\w])");

         for (Component line : lore.lines()) {
            if (word.matcher(line.getString()).find()) {
               return true;
            }
         }

         return false;
      }
   }

   private void clickVisitButton() {
      if (this.visitSlot >= 0 && System.currentTimeMillis() >= this.visitClickAt) {
         Minecraft minecraft = Minecraft.getInstance();
         int slot = this.visitSlot;
         this.visitSlot = -1;
         this.visiting = null;
         if (minecraft.player != null && minecraft.player.containerMenu.containerId == this.visitContainer) {
            InvActions.click(this.visitContainer, slot, 0, ContainerInput.PICKUP);
            Logger.info("lowball check: clicked visit button slot=" + slot);
         }
      }
   }

   public void callOut(String id) {
      int number;
      try {
         number = Integer.parseInt(id.strip());
      } catch (NumberFormatException var4) {
         return;
      }

      Callout callout = (Callout)this.callouts.get(number);
      if (callout == null) {
         Chat.send("That check is too old to call out now.");
      } else if (!this.calledOut.add(number)) {
         Chat.send("You already called " + callout.name() + " out for that one.");
      } else {
         this.retried = false;
         if (this.send(callout)) {
            this.calledOutCount.set(this.calledOutCount.get() + 1.0);
         }
      }
   }

   private boolean send(Callout callout) {
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      if (connection == null) {
         return false;
      } else {
         long count = (long)this.calledOutCount.get() + (this.retried ? 0 : 1);
         String percent = Math.round(100.0 * callout.liquid() / callout.claim()) + "%";
         String text = LowballClaims.pick(
            LowballClaims.callouts(callout.gap()),
            List.copyOf(this.sent),
            template -> template.replace("{name}", callout.name())
               .replace("{claim}", ItemMatch.coins(callout.claim()))
               .replace("{liquid}", ItemMatch.coins(callout.liquid()))
               .replace("{short}", ItemMatch.coins(callout.claim() - callout.liquid()))
               .replace("{percent}", percent)
               .replace("{count}", String.valueOf(count)),
            ThreadLocalRandom.current()
         );
         if (text == null) {
            Chat.send("Every callout for " + callout.name() + " was just used. Try again in a bit.");
            return false;
         } else {
            if (text.length() > 253) {
               text = text.substring(0, 253);
            }

            connection.sendCommand("ac " + text);
            this.sent.addLast(text);

            while (this.sent.size() > 6) {
               this.sent.removeFirst();
            }

            this.lastCallout = callout;
            this.lastCalloutAt = System.currentTimeMillis();
            Logger.info(
               "lowball check: called out name="
                  + callout.name()
                  + " gap="
                  + callout.gap()
                  + " claim="
                  + (long)callout.claim()
                  + " liquid="
                  + (long)callout.liquid()
            );
            return true;
         }
      }
   }

   private void refused() {
      if (this.lastCallout != null && System.currentTimeMillis() - this.lastCalloutAt <= 3000L) {
         Callout callout = this.lastCallout;
         this.lastCallout = null;
         if (this.retried) {
            this.calledOutCount.set(Math.max(0.0, this.calledOutCount.get() - 1.0));
            Chat.send("Hypixel wouldn't take that callout. Try again in a bit.");
         } else {
            this.retried = true;
            Logger.info("lowball check: callout refused as a repeat, sending another name=" + callout.name());
            if (!this.send(callout)) {
               this.calledOutCount.set(Math.max(0.0, this.calledOutCount.get() - 1.0));
            }
         }
      }
   }

   static Liquid fetch(String name, double claim) {
      long now = System.currentTimeMillis();

      try {
         HttpResponse<String> response = get(
            "https://sky.shiiyu.moe/stats/" + URLEncoder.encode(name, StandardCharsets.UTF_8), "text/html,application/xhtml+xml", TIMEOUT
         );
         String body = (String)response.body();
         Matcher figures = FIGURES.matcher(body);
         if (figures.find()) {
            double purse = Double.parseDouble(figures.group(1));
            double bank = Double.parseDouble(figures.group(2));
            Matcher profile = PROFILE.matcher(body);
            Matcher uuid = UUID.matcher(body);
            BankApi api = purse + bank < claim * 0.95 && uuid.find() ? bankApi(uuid.group(1)) : BankApi.UNKNOWN;
            return new Liquid(purse, bank, api, profile.find() ? profile.group(1) : "?", null, true, now);
         }

         if (body.contains("no profiles found")) {
            return problem("no SkyBlock profile", true, now);
         }

         if (body.contains("Failed to resolve player")) {
            return problem("unknown player", true, now);
         }

         Logger.warn("lowball check: no figures on the page name=" + name + " status=" + response.statusCode());
      } catch (Exception var15) {
         Logger.warn("lowball check: lookup failed name=" + name + " error=" + var15);
      }

      return problem("couldn't check", false, now);
   }

   private static BankApi bankApi(String uuid) {
      try {
         HttpResponse<String> response = get("https://soopy.dev/api/v2/player_skyblock/" + uuid, "application/json", SOOPY_TIMEOUT);
         JsonObject data = JsonParser.parseString((String)response.body()).getAsJsonObject().getAsJsonObject("data");
         String current = data.getAsJsonObject("stats").get("currentProfileId").getAsString();
         JsonElement profile = data.getAsJsonObject("profiles").get(current);
         JsonObject stats = profile.getAsJsonObject().getAsJsonObject("stats");
         return stats.has("bank_balance") ? BankApi.ON : BankApi.OFF;
      } catch (Exception var6) {
         Logger.warn("lowball check: bank api check failed uuid=" + uuid + " error=" + var6);
         return BankApi.UNKNOWN;
      }
   }

   private static HttpResponse<String> get(String url, String accept, Duration timeout) throws Exception {
      HttpRequest request = HttpRequest.newBuilder(URI.create(url))
         .header("User-Agent", "Minecraft/26.1.2")
         .header("Accept", accept)
         .timeout(timeout)
         .GET()
         .build();
      return HTTP.send(request, HttpResponse$BodyHandlers.ofString());
   }

   private static Liquid problem(String why, boolean keep, long now) {
      return new Liquid(0.0, 0.0, BankApi.UNKNOWN, null, why, keep, now);
   }
}
