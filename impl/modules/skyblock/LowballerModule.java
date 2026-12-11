package com.notmeower.client.impl.modules.skyblock;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.gui.LowballerScreen;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.modules.skyblock.LowballCheckModule.Liquid;
import com.notmeower.client.impl.modules.skyblock.LowballerModule.Planned;
import com.notmeower.client.impl.modules.skyblock.LowballerModule.Visit;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.ScoreboardUtils;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

public class LowballerModule extends Module {
   public static LowballerModule I;
   private static final String REFUSED_REPEAT = "You cannot say the same message twice!";
   private static final Pattern PURSE = Pattern.compile("(?:Purse|Piggy): ([\\d,]+(?:\\.\\d+)?)");
   public static final int CHAT_LIMIT = 256;
   private static final long REPLY_AGAIN_MS = 600000L;
   private static final long HOUR_MS = 3600000L;
   private static final int RECENT = 3;
   public static final double TOO_ALIKE = 0.6;
   private final BooleanSetting autoDecide = this.register(
      new BooleanSetting("Auto Decide", true)
         .describe(
            "Fills in your ads by itself: your own name to /visit, and your purse plus bank as what you are lowballing with, kept up to date. Turn off to type them yourself."
         )
   );
   private final StringSetting visitName = this.register(
      new StringSetting("Visit name", "").describe("The name your ads tell people to /visit. Leave empty to use your own.")
   );
   private final StringSetting purse = this.register(
      new StringSetting("Purse", "")
         .describe(
            "What your ads say you are lowballing with. Leave empty to use the purse on your scoreboard. A plain number is read as billions, so 1 is 1b."
         )
   );
   private final NumberSetting minDelay = this.register(
      new NumberSetting("Min delay", 40.0, 5.0, 300.0, 1.0, "s").describe("The shortest wait between two ads.")
   );
   private final NumberSetting maxDelay = this.register(
      new NumberSetting("Max delay", 60.0, 5.0, 300.0, 1.0, "s").describe("The longest wait between two ads. Each wait is a random time between the two.")
   );
   private final BooleanSetting onlyHub = this.register(
      new BooleanSetting("Only in Hub", true).describe("Holds your ads while you are anywhere but the Hub, and starts them again when you are back.")
   );
   private final BooleanSetting variations = this.register(
      new BooleanSetting("Vary messages", true)
         .describe("Sometimes adds one of your extra words or changes the ending, so the same ad reads a little differently.")
   );
   private final NumberSetting breakEvery = this.register(
      new NumberSetting("Break every", 0.0, 0.0, 50.0, 1.0).describe("Takes a break after this many ads. 0 never does.")
   );
   private final NumberSetting breakFor = this.register(new NumberSetting("Break length", 120.0, 10.0, 900.0, 10.0, "s").describe("How long each break lasts."));
   private final BooleanSetting replies = this.register(
      new BooleanSetting("Reply to visitors", true)
         .describe("Messages each player who visits your island one of your replies, a few seconds after they arrive.")
   );
   private final ActionSetting editor = this.register(
      new ActionSetting("Messages", "Edit", this::openEditor)
         .describe(
            "Opens the message editor: your ads, your replies to visitors, and the words and endings used to vary them, with the next ads shown as they will be sent."
         )
   );
   private final ActionSetting preview = this.register(
      new ActionSetting("Preview", "Show", this::preview)
         .describe("Writes your next three ads in chat, in order, as they would be sent right now, without sending them.")
   );
   private final ActionSetting visitorList = this.register(
      new ActionSetting("Visitors", "Show", this::showVisitors).describe("Lists who visited your island in the last hour.")
   );
   private final LowballerMessages messages = new LowballerMessages();
   private final List<Planned> upcoming = new ArrayList();
   private int upcomingVersion = -1;
   private final Deque<String> recent = new ArrayDeque();
   private int lastReply = -1;
   private long lastSentAt;
   private long nextAt;
   private boolean paused;
   private boolean onBreak;
   private boolean refused;
   private int sinceBreak;
   private long startedAt;
   private int adsSent;
   private int visitors;
   private int repliesSent;
   private final Deque<Visit> visits = new ArrayDeque();
   private final Map<String, Long> repliedAt = new HashMap();
   private final List<Visit> pendingReplies = new ArrayList();
   private static final Pattern TAB_BANK = Pattern.compile("^Bank: ([^/]+?)(?: / (.+))?$");
   private long readAt;
   private double purseCoins = Double.NaN;
   private double tabBank = Double.NaN;
   private volatile double siteBank = Double.NaN;
   private volatile boolean siteAsking;
   private long siteAskedAt;
   private boolean waitingForPurse;

   public LowballerModule() {
      super("Lowballer", "Advertises your purse in chat on a timer and replies to people who visit you", Category.LOWBALL, -1, "LowBaller++");
      I = this;
      BooleanSupplier typed = new BooleanSupplier() {
         {
            Objects.requireNonNull(LowballerModule.this);
         }

         public boolean getAsBoolean() {
            return !LowballerModule.this.autoDecide.get();
         }
      };
      this.visitName.visibleWhen(typed);
      this.purse.visibleWhen(typed);
   }

   public LowballerMessages messages() {
      this.messages.reloadIfChanged();
      return this.messages;
   }

   @Override
   protected void onEnable() {
      this.messages.reloadIfChanged();
      this.refused = this.messages.get(LowballerMessages$Kind.ADS).isEmpty();
      if (this.refused) {
         Chat.error("Lowballer has no ads to send. Add some under Messages, then turn it on again.");
      } else {
         this.startedAt = System.currentTimeMillis();
         this.adsSent = 0;
         this.visitors = 0;
         this.repliesSent = 0;
         this.sinceBreak = 0;
         this.paused = false;
         this.onBreak = false;
         this.waitingForPurse = false;
         this.pendingReplies.clear();
         this.nextAt = this.startedAt + ThreadLocalRandom.current().nextLong(2000L, 5000L);
         Chat.send("Lowballer on: an ad every " + this.delayText() + (this.onlyHub.get() ? ", in the Hub." : "."));
      }
   }

   @Override
   protected void onDisable() {
      this.pendingReplies.clear();
      if (!this.refused) {
         long minutes = Math.max(1L, (System.currentTimeMillis() - this.startedAt) / 60000L);
         Chat.send("Lowballer off: " + this.adsSent + " ads, " + this.visitors + " visitors, " + this.repliesSent + " replies in " + minutes + " min.");
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      if (this.refused) {
         this.setEnabled(false);
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         ClientPacketListener connection = minecraft.getConnection();
         if (connection != null && minecraft.player != null) {
            long now = System.currentTimeMillis();
            this.sendDueReplies(connection, now);
            if (this.onlyHub.get() && !LocationUtils.isCurrentArea(Island.HUB)) {
               if (!this.paused) {
                  Chat.send("Lowballer paused until you're back in the Hub.");
               }

               this.paused = true;
               this.nextAt = Math.max(this.nextAt, now + 3000L);
            } else {
               this.paused = false;
               if (now >= this.nextAt) {
                  this.onBreak = false;
                  int every = (int)this.breakEvery.get();
                  if (every > 0 && this.sinceBreak >= every) {
                     this.sinceBreak = 0;
                     this.onBreak = true;
                     this.nextAt = now + (long)(this.breakFor.get() * 1000.0);
                     Logger.info("lowballer: break seconds=" + (int)this.breakFor.get());
                  } else {
                     this.messages.reloadIfChanged();
                     if (this.purseUnknown()) {
                        if (!this.waitingForPurse) {
                           Chat.warn(
                              "Lowballer is waiting for your purse to show on the scoreboard. "
                                 + (
                                    this.autoDecide.get()
                                       ? "Turn off Auto Decide and type an amount into Purse to use that instead."
                                       : "Type an amount into Purse to use that instead."
                                 )
                           );
                        }

                        this.waitingForPurse = true;
                        this.nextAt = now + 5000L;
                     } else {
                        this.waitingForPurse = false;
                        String ad = this.takeNext();
                        if (ad != null) {
                           connection.sendChat(ad);
                           this.remember(ad);
                           this.lastSentAt = now;
                           this.adsSent++;
                           this.sinceBreak++;
                           this.nextAt = now + this.delayMs();
                        }
                     }
                  }
               }
            }
         }
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer() && !this.refused) {
         String line = ChatFormatting.stripFormatting(event.getMessage());
         if (line != null) {
            line = line.strip();
            long now = System.currentTimeMillis();
            if (line.equals("You cannot say the same message twice!") && now - this.lastSentAt < 5000L) {
               this.adsSent = Math.max(0, this.adsSent - 1);
               this.nextAt = now + ThreadLocalRandom.current().nextLong(1000L, 3000L);
               Logger.info("lowballer: ad refused as a repeat, retrying with another");
            } else {
               Matcher visit = LocationUtils.ISLAND_VISITOR.matcher(line);
               if (visit.matches()) {
                  this.visited(visit.group(1), now);
               }
            }
         }
      }
   }

   private void visited(String name, long now) {
      this.visitors++;
      this.visits.addLast(new Visit(name, now));

      while (!this.visits.isEmpty() && now - ((Visit)this.visits.peekFirst()).at() > 3600000L) {
         this.visits.removeFirst();
      }

      if (this.replies.get() && !this.messages.get(LowballerMessages$Kind.REPLIES).isEmpty()) {
         String key = name.toLowerCase(Locale.ROOT);
         Long last = (Long)this.repliedAt.get(key);
         if (last == null || now - last >= 600000L) {
            this.repliedAt.put(key, now);
            this.pendingReplies.add(new Visit(name, now + ThreadLocalRandom.current().nextLong(1000L, 4000L)));
         }
      }
   }

   private void sendDueReplies(ClientPacketListener connection, long now) {
      Iterator<Visit> it = this.pendingReplies.iterator();

      while (it.hasNext()) {
         Visit due = (Visit)it.next();
         if (due.at() <= now) {
            it.remove();
            String reply = this.reply(due.name());
            if (reply != null) {
               connection.sendCommand("msg " + due.name() + " " + reply);
               this.repliesSent++;
            }
         }
      }
   }

   private String reply(String visitor) {
      List<String> lines = this.messages.get(LowballerMessages$Kind.REPLIES);
      if (lines.isEmpty()) {
         return null;
      } else {
         int pick = ThreadLocalRandom.current().nextInt(lines.size());
         if (pick == this.lastReply && lines.size() > 1) {
            pick = (pick + 1) % lines.size();
         }

         this.lastReply = pick;
         return this.fillReply((String)lines.get(pick), visitor);
      }
   }

   public String fillReply(String raw, String visitor) {
      String line = this.fill(raw).replace("{visitor}", visitor);
      int room = 251 - visitor.length();
      return line.length() > room ? line.substring(0, room) : line;
   }

   private String takeNext() {
      int at = this.pick(this.recent, Set.of());
      return at < 0 ? null : this.render((Planned)this.upcoming.remove(at));
   }

   public List<String> preview(int count) {
      this.messages.reloadIfChanged();
      Deque<String> seen = new ArrayDeque(this.recent);
      Set<Integer> taken = new HashSet();
      List<String> out = new ArrayList();

      for (int i = 0; i < count; i++) {
         int at = this.pick(seen, taken);
         if (at < 0) {
            break;
         }

         taken.add(at);
         String line = this.render((Planned)this.upcoming.get(at));
         out.add(line);
         seen.addLast(line);

         while (seen.size() > 3) {
            seen.removeFirst();
         }
      }

      return out;
   }

   public void reroll() {
      this.upcoming.clear();
   }

   private int pick(Deque<String> seen, Set<Integer> taken) {
      List<String> ads = this.messages.get(LowballerMessages$Kind.ADS);
      if (ads.isEmpty()) {
         return -1;
      } else {
         if (this.upcomingVersion != this.messages.version()) {
            this.upcoming.clear();
            this.upcomingVersion = this.messages.version();
         }

         while (this.upcoming.size() - taken.size() < ads.size()) {
            this.planRound(ads.size());
         }

         int best = -1;
         double bestScore = Double.MAX_VALUE;
         int looked = 0;

         for (int i = 0; i < this.upcoming.size() && looked < ads.size(); i++) {
            if (!taken.contains(i)) {
               looked++;
               String line = this.render((Planned)this.upcoming.get(i));
               double score = 0.0;

               for (String earlier : seen) {
                  score = Math.max(score, earlier.equalsIgnoreCase(line) ? 2.0 : LowballerMessages.alike(earlier, line));
               }

               if (score < 0.6) {
                  return i;
               }

               if (score < bestScore) {
                  bestScore = score;
                  best = i;
               }
            }
         }

         return best;
      }
   }

   private void planRound(int size) {
      List<Integer> order = new ArrayList(size);

      for (int i = 0; i < size; i++) {
         order.add(i);
      }

      ThreadLocalRandom random = ThreadLocalRandom.current();
      Collections.shuffle(order, random);
      List<String> words = this.messages.get(LowballerMessages$Kind.WORDS);
      List<String> endings = this.messages.get(LowballerMessages$Kind.ENDINGS);

      for (int index : order) {
         String word = null;
         String ending = null;
         if (random.nextDouble() < 0.4) {
            if (!words.isEmpty() && random.nextDouble() < 0.5) {
               word = (String)words.get(random.nextInt(words.size()));
            }

            if (!endings.isEmpty() && random.nextDouble() < 0.3) {
               ending = (String)endings.get(random.nextInt(endings.size()));
            }
         }

         this.upcoming.add(new Planned(index, word, ending));
      }
   }

   private void remember(String line) {
      this.recent.addLast(line);

      while (this.recent.size() > 3) {
         this.recent.removeFirst();
      }
   }

   private String render(Planned planned) {
      List<String> ads = this.messages.get(LowballerMessages$Kind.ADS);
      String ad = this.fill((String)ads.get(Math.min(planned.index(), ads.size() - 1)));
      if (this.variations.get()) {
         String varied = ad;
         if (planned.word() != null) {
            varied = ad + " " + planned.word();
         }

         if (planned.ending() != null) {
            varied = withEnding(varied, planned.ending());
         }

         if (varied.length() <= 256) {
            ad = varied;
         }
      }

      return ad.length() > 256 ? ad.substring(0, 256) : ad;
   }

   static String withEnding(String line, String ending) {
      String base = line.replaceFirst("[!.]*$", "");
      boolean punctuation = !ending.isEmpty() && "!.?".indexOf(ending.charAt(0)) >= 0;
      return punctuation ? base + ending : base + " " + ending;
   }

   public String fill(String raw) {
      return raw.replace("{username}", this.visitTarget()).replace("#b", this.purseText());
   }

   public String visitTarget() {
      String name = this.autoDecide.get() ? "" : this.visitName.get().strip();
      return name.isEmpty() ? Minecraft.getInstance().getUser().getName() : name;
   }

   public String purseText() {
      if (!this.autoDecide.get()) {
         String typed = this.purse.get().strip();
         if (!typed.isEmpty()) {
            return typed.matches("\\d+(?:\\.\\d+)?") ? typed + "b" : typed;
         }
      }

      this.read();
      if (Double.isNaN(this.purseCoins)) {
         return "?";
      } else {
         double coins = this.autoDecide.get() ? this.purseCoins + this.bankCoins() : this.purseCoins;
         return ItemMatch.coins(coins).toLowerCase(Locale.ROOT);
      }
   }

   private void read() {
      long now = System.currentTimeMillis();
      if (now - this.readAt >= 1000L) {
         this.readAt = now;
         Matcher matcher = PURSE.matcher(ScoreboardUtils.plainSidebar());
         this.purseCoins = matcher.find() ? Double.parseDouble(matcher.group(1).replace(",", "")) : Double.NaN;
         if (this.autoDecide.get()) {
            this.tabBank = tabBank();
         }
      }
   }

   private static double tabBank() {
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      if (connection == null) {
         return Double.NaN;
      } else {
         for (PlayerInfo info : connection.getOnlinePlayers()) {
            Component name = info.getTabListDisplayName();
            if (name != null) {
               String line = ChatFormatting.stripFormatting(name.getString());
               if (line != null) {
                  Matcher bank = TAB_BANK.matcher(line.strip());
                  if (bank.matches()) {
                     double total = TradeValueModule.amountOf(bank.group(1));
                     if (bank.group(2) != null) {
                        total += TradeValueModule.amountOf(bank.group(2));
                     }

                     return total;
                  }
               }
            }
         }

         return Double.NaN;
      }
   }

   private double bankCoins() {
      if (!Double.isNaN(this.tabBank)) {
         return this.tabBank;
      } else {
         long now = System.currentTimeMillis();
         if (!this.siteAsking && now - this.siteAskedAt > 300000L) {
            this.siteAsking = true;
            this.siteAskedAt = now;
            String own = Minecraft.getInstance().getUser().getName();
            LowballCheckModule.LOOKUPS.execute(() -> {
               Liquid liquid = LowballCheckModule.fetch(own, 0.0);
               if (liquid.problem() == null) {
                  this.siteBank = liquid.bank();
               }

               this.siteAsking = false;
            });
         }

         return Double.isNaN(this.siteBank) ? 0.0 : this.siteBank;
      }
   }

   public boolean purseUnknown() {
      return "?".equals(this.purseText()) && this.messages.get(LowballerMessages$Kind.ADS).stream().anyMatch(ad -> ad.contains("#b"));
   }

   private long delayMs() {
      double low = Math.min(this.minDelay.get(), this.maxDelay.get());
      double high = Math.max(this.minDelay.get(), this.maxDelay.get());
      return (long)((low + ThreadLocalRandom.current().nextDouble() * (high - low)) * 1000.0);
   }

   private String delayText() {
      int low = (int)Math.min(this.minDelay.get(), this.maxDelay.get());
      int high = (int)Math.max(this.minDelay.get(), this.maxDelay.get());
      return low == high ? low + " s" : low + "–" + high + " s";
   }

   public String status() {
      if (!this.isEnabled()) {
         return "Off";
      } else {
         long now = System.currentTimeMillis();
         String counts = " · " + this.adsSent + (this.adsSent == 1 ? " ad" : " ads") + ", " + this.visitors + (this.visitors == 1 ? " visitor" : " visitors");
         if (this.paused) {
            return "Paused until you're back in the Hub" + counts;
         } else if (this.waitingForPurse) {
            return "Waiting for your purse to show on the scoreboard" + counts;
         } else {
            long seconds = Math.max(0L, (this.nextAt - now + 999L) / 1000L);
            String wait = seconds >= 60L ? seconds / 60L + "m " + seconds % 60L + "s" : seconds + "s";
            return (this.onBreak ? "On a break, back in " : "Next ad in ") + wait + counts;
         }
      }
   }

   private void openEditor() {
      Minecraft minecraft = Minecraft.getInstance();
      minecraft.setScreen(new LowballerScreen(minecraft.screen, this));
   }

   private void preview() {
      List<String> next = this.preview(3);
      if (next.isEmpty()) {
         Chat.error("You have no ads yet. Add some under Messages.");
      } else {
         Chat.send("Your next " + next.size() + " ads:");

         for (String line : next) {
            Chat.send(line);
         }
      }
   }

   private void showVisitors() {
      long now = System.currentTimeMillis();

      while (!this.visits.isEmpty() && now - ((Visit)this.visits.peekFirst()).at() > 3600000L) {
         this.visits.removeFirst();
      }

      if (this.visits.isEmpty()) {
         Chat.send("No visitors in the last hour.");
      } else {
         StringBuilder names = new StringBuilder();

         for (Visit visit : this.visits) {
            if (names.length() > 0) {
               names.append(", ");
            }

            names.append(visit.name()).append(" (").append((now - visit.at()) / 60000L).append("m ago)");
         }

         Chat.send(this.visits.size() + " visitors in the last hour: " + names);
      }
   }
}
