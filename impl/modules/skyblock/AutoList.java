package com.notmeower.client.impl.modules.skyblock;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.skyblock.AutoList.Job;
import com.notmeower.client.impl.modules.skyblock.AutoList.Menu;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.mixin.AccessorAbstractSignEditScreen;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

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
public final class AutoList {
   private AutoList.Pace pace = AutoList.Pace.CAREFUL;
   private static final int OPEN_TIMEOUT = 100;
   private static final int SIGN_TIMEOUT = 60;
   private static final int STARTED_TIMEOUT = 100;
   private static final int ITEM_TIMEOUT = 900;
   private static final int UNKNOWN_TIMEOUT = 80;
   private static final int CLOSED_GRACE = 20;
   private static final int SIGN_RETURN = 60;
   private static final int CARRIED_TIMEOUT = 40;
   private static final int MAX_SAME = 3;
   private static final int MAX_ACTIONS = 16;
   private static final int VERIFY_TRIES = 3;
   private static final double MIN_HOURS = 48.0;
   private static final double MAX_DURATION_FEE = 55200.0;
   private static final Pattern DURATION = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(minute|hour|day|week)s?", 2);
   private static final Pattern ITEM_LINE = Pattern.compile("^Item:\\s*(?:(\\d[\\d,]*)x\\s+)?(.+)$");
   private static final Pattern SELLING_LINE = Pattern.compile("^Selling:\\s*(?:(\\d[\\d,]*)x\\s+)?(.+)$");
   private static final String STARTED = "BIN Auction started for ";
   private final Purchases purchases;
   private final ArrayDeque<Job> queue = new ArrayDeque();
   private Job job;
   private AutoList.Stage stage = AutoList.Stage.IDLE;
   private int tick;
   private int wait;
   private int stageTicks;
   private int itemTicks;
   private int actions;
   private int verifyFails;
   private int unknownFor;
   private int closedFor;
   private int carriedFor;
   private int expectCloseUntil;
   private boolean ahSent;
   private Screen sentFrom;
   private boolean started;
   private boolean priceTyped;
   private AbstractSignEditScreen priceSign;
   private boolean progressed;
   private final Map<String, Integer> pressed = new HashMap();
   private Vec3 startedAt;
   private static final double MOVED = 0.5;
   private int menuId = -1;
   private ItemStack[] menuSeen = new ItemStack[0];
   private ItemStack carriedSeen = ItemStack.EMPTY;
   private int stillFor;
   private int settleNeed;
   private String lastLogged = "";
   private int listed;
   private long listedTotal;
   private int skipped;
   private static final double TWO_DAY_FEE = 1200.0;

   AutoList(Purchases purchases) {
      this.purchases = purchases;
   }

   public boolean busy() {
      return this.stage != AutoList.Stage.IDLE;
   }

   void start(List<Job> jobs, AutoList.Pace pace) {
      if (!this.busy() && !jobs.isEmpty()) {
         this.pace = pace;
         Minecraft minecraft = Minecraft.getInstance();
         this.startedAt = minecraft.player == null ? null : minecraft.player.position();
         this.queue.clear();
         this.queue.addAll(jobs);
         this.listed = 0;
         this.listedTotal = 0L;
         this.skipped = 0;
         this.ahSent = false;
         this.nextJob();
         this.stage = AutoList.Stage.OPEN;
         this.stageTicks = 0;
         this.wait = this.between();
         Logger.info("auto list: start items=" + jobs.size());
      }
   }

   void cancel(String why) {
      if (this.busy()) {
         this.stop(why);
      }
   }

   void chat(String line) {
      if (this.stage == AutoList.Stage.CONFIRMED && line.strip().startsWith("BIN Auction started for ")) {
         this.started = true;
      }
   }

   void tick(Minecraft minecraft) {
      if (this.stage != AutoList.Stage.IDLE) {
         this.tick++;
         this.stageTicks++;
         this.itemTicks++;
         if (minecraft.player == null || minecraft.getConnection() == null || minecraft.gameMode == null) {
            this.stop("You left the server, so listing stopped.");
         } else if (!LocationUtils.inSkyblock()) {
            this.stop("You left SkyBlock, so listing stopped.");
         } else if (this.moved(minecraft)) {
            this.stop("You moved, so listing stopped.");
         } else if (this.itemTicks > 900) {
            this.stop("Listing " + this.job.name() + " took too long, so listing stopped.");
         } else if (this.wait > 0) {
            this.wait--;
         } else {
            switch (this.stage) {
               case IDLE:
               default:
                  break;
               case OPEN:
                  this.open(minecraft);
                  break;
               case MENU:
                  this.menu(minecraft);
                  break;
               case SIGN:
                  this.awaitSign(minecraft);
                  break;
               case TYPE:
                  this.type(minecraft);
                  break;
               case CONFIRMED:
                  this.awaitStarted(minecraft);
            }
         }
      }
   }

   private void open(Minecraft minecraft) {
      if (!this.ahSent) {
         this.ahSent = true;
         this.sentFrom = minecraft.screen;
         minecraft.getConnection().sendCommand("ah");
         Logger.info("auto list: sent /ah");
         this.stageTicks = 0;
      } else if (minecraft.screen instanceof AbstractContainerScreen && minecraft.screen != this.sentFrom && !(minecraft.screen instanceof InventoryScreen)) {
         this.enter(AutoList.Stage.MENU);
      } else {
         if (this.stageTicks > 100) {
            this.stop("The auction house didn't open (/ah needs a Booster Cookie active), so nothing was listed.");
         }
      }
   }

   private void menu(Minecraft minecraft) {
      Screen screen = minecraft.screen;
      if (screen instanceof AbstractSignEditScreen) {
         this.stop("A sign opened that wasn't the price, so listing stopped.");
      } else if (screen instanceof AbstractContainerScreen<?> container && !(container instanceof InventoryScreen)) {
         this.closedFor = 0;
         AbstractContainerMenu menu = container.getMenu();
         Menu m = new Menu(menu);
         if (this.changed(menu, m)) {
            this.log(container, m);
         } else if (++this.stillFor >= this.settleNeed) {
            if (!menu.getCarried().isEmpty()) {
               if (++this.carriedFor > 40) {
                  this.stop("Something stayed on your cursor, so listing stopped.");
               }
            } else {
               this.carriedFor = 0;
               this.progressed = false;
               if (m.has("Switch to BIN") || m.has("Switch to Auction") || m.has("Click an item in your inventory!")) {
                  this.create(minecraft, menu, m);
               } else if (m.has("Confirm BIN Auction")) {
                  this.confirm(minecraft, menu, m);
               } else if (m.slot("2 Days") >= 0 && m.loreHas(m.slot("2 Days"), "Click to pick")) {
                  this.press(minecraft, menu, "2 Days", m.slot("2 Days"));
               } else if (m.slot("Go Back") >= 0 && m.loreHas(m.slot("Go Back"), "Create BIN Auction")) {
                  this.press(minecraft, menu, "Go Back", m.slot("Go Back"));
               } else if (m.has("Create Auction") && !isCreateMenu(m)) {
                  this.press(minecraft, menu, "Create Auction", m.slot("Create Auction"));
               } else if (m.has("Manage Auctions")) {
                  this.press(minecraft, menu, "Manage Auctions", m.slot("Manage Auctions"));
               }

               if (this.stage == AutoList.Stage.MENU) {
                  if (this.progressed) {
                     this.unknownFor = 0;
                  } else {
                     this.unknownFor = this.unknownFor + this.stillFor;
                     this.stillFor = 0;
                     if (this.unknownFor > 80) {
                        this.stop("Couldn't find the auction button it needed, so listing stopped.");
                     }
                  }
               }
            }
         }
      } else if (this.tick >= this.expectCloseUntil) {
         if (++this.closedFor > 20) {
            this.stop("The auction menu was closed, so listing stopped.");
         }
      }
   }

   private static boolean isCreateMenu(Menu m) {
      return m.prefixed("Duration:") >= 0 || m.prefixed("Item price:") >= 0 || m.prefixed("Starting bid:") >= 0;
   }

   private void create(Minecraft minecraft, AbstractContainerMenu menu, Menu m) {
      if (m.has("Switch to BIN")) {
         this.press(minecraft, menu, "Switch to BIN", m.slot("Switch to BIN"));
      } else {
         int clock = m.prefixed("Duration:");
         if (clock >= 0) {
            double hours = hours(m.name(clock));
            if (hours >= 0.0 && hours < 48.0) {
               this.press(minecraft, menu, "Duration", clock);
               return;
            }
         }

         int placed = this.placedSlot(m);
         if (placed < 0) {
            if (!m.has("Click an item in your inventory!")) {
               this.stop("Something else is in the auction slot. Take it out, then try again.");
            } else {
               int slot = this.inventorySlot(menu);
               if (slot < 0) {
                  Logger.info("auto list skipped an item no longer in the inventory, item=" + this.job.name());
                  this.skipped++;
                  this.progressed = true;
                  if (!this.nextJob()) {
                     this.finish(minecraft);
                  } else {
                     this.fresh();
                  }
               } else {
                  this.press(minecraft, menu, "item", slot);
               }
            }
         } else {
            int price = m.prefixed("Item price:");
            if (price >= 0) {
               if (this.priceTyped && shows(after(m.name(price)), this.job.price())) {
                  int button = m.slot("Create BIN Auction");
                  if (button >= 0) {
                     String wrong = this.checkCreate(m.lore(button));
                     if (wrong != null) {
                        Logger.info("auto list: create lore does not read back field=" + wrong + " lore=" + m.lore(button));
                        this.progressed = true;
                        if (++this.verifyFails >= 3) {
                           this.stop("The auction for " + this.job.name() + " didn't show the right " + wrong + ", so it wasn't created.");
                        } else {
                           this.fresh();
                        }
                     } else {
                        this.press(minecraft, menu, "Create BIN Auction", button);
                     }
                  }
               } else {
                  this.press(minecraft, menu, "Item price", price);
                  if (this.stage == AutoList.Stage.MENU) {
                     this.enter(AutoList.Stage.SIGN);
                  }
               }
            }
         }
      }
   }

   private void confirm(Minecraft minecraft, AbstractContainerMenu menu, Menu m) {
      int button = m.slot("Confirm BIN Auction");
      String wrong = checkConfirm(m.lore(button), this.job);
      if (wrong != null) {
         Logger.info("auto list: confirm lore does not read back field=" + wrong + " lore=" + m.lore(button));
         this.progressed = true;
         if (++this.verifyFails >= 3) {
            this.stop("The confirm menu showed the wrong " + wrong + " for " + this.job.name() + ", so it wasn't listed.");
         } else {
            this.fresh();
         }
      } else {
         this.press(minecraft, menu, "Confirm BIN Auction", button);
         if (this.stage == AutoList.Stage.MENU) {
            this.started = false;
            this.enter(AutoList.Stage.CONFIRMED);
         }
      }
   }

   private void awaitSign(Minecraft minecraft) {
      if (minecraft.screen instanceof AbstractSignEditScreen sign) {
         if (!isPriceSign(((AccessorAbstractSignEditScreen)sign).ashfall$getMessages())) {
            this.stop("A sign opened that wasn't the price, so listing stopped.");
         } else {
            this.priceSign = sign;
            this.enter(AutoList.Stage.TYPE);
            this.wait = ThreadLocalRandom.current().nextInt(this.pace.typeMin(), this.pace.typeMax() + 1);
         }
      } else {
         if (this.stageTicks > 60) {
            this.stop("The price sign didn't open, so listing stopped.");
         }
      }
   }

   private void type(Minecraft minecraft) {
      if (minecraft.screen instanceof AbstractSignEditScreen sign
         && sign == this.priceSign
         && isPriceSign(((AccessorAbstractSignEditScreen)sign).ashfall$getMessages())) {
         for (char c : Long.toString(this.job.price()).toCharArray()) {
            sign.charTyped(new CharacterEvent(c));
         }

         this.expectCloseUntil = this.tick + 60;
         sign.onClose();
         this.priceTyped = true;
         this.priceSign = null;
         Logger.info("auto list: typed price=" + this.job.price() + " item=" + this.job.name());
         this.enter(AutoList.Stage.MENU);
      } else {
         this.stop("The price sign changed before the price went in, so listing stopped.");
      }
   }

   private void awaitStarted(Minecraft minecraft) {
      if (!this.started) {
         if (this.stageTicks > 100) {
            this.stop("Hypixel didn't say " + this.job.name() + " was listed. Check chat and your auctions.");
         }
      } else {
         this.listed++;
         this.listedTotal = this.listedTotal + this.job.price();
         this.purchases.listed(this.job.stack());
         Logger.info("auto list: listed item=" + this.job.name() + " price=" + this.job.price());
         if (!this.nextJob()) {
            this.finish(minecraft);
         } else {
            this.enter(AutoList.Stage.MENU);
            this.wait = this.between();
         }
      }
   }

   private void press(Minecraft minecraft, AbstractContainerMenu menu, String what, int slot) {
      int times = (Integer)this.pressed.merge(what, 1, Integer::sum);
      if (times > 3) {
         this.stop("Clicking " + what + " didn't do anything, so listing stopped.");
      } else if (++this.actions > 16) {
         this.stop("Listing " + this.job.name() + " took too many clicks, so listing stopped.");
      } else {
         minecraft.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.PICKUP, minecraft.player);
         Logger.info("auto list: click what=" + what + " slot=" + slot + " item=" + this.job.name());
         this.progressed = true;
         this.fresh();
      }
   }

   private boolean moved(Minecraft minecraft) {
      Options options = minecraft.options;

      for (KeyMapping key : new KeyMapping[]{options.keyUp, options.keyDown, options.keyLeft, options.keyRight, options.keyJump, options.keyShift}) {
         Key bound = InputConstants.getKey(key.saveString());
         if (bound.getType() == Type.KEYSYM
            && bound.getValue() != InputConstants.UNKNOWN.getValue()
            && InputConstants.isKeyDown(minecraft.getWindow(), bound.getValue())
            && !(minecraft.screen instanceof AbstractSignEditScreen)) {
            return true;
         }
      }

      return this.startedAt != null && minecraft.player.position().distanceTo(this.startedAt) > 0.5;
   }

   private void fresh() {
      this.stillFor = 0;
      this.settleNeed = ThreadLocalRandom.current().nextInt(this.pace.settleMin(), this.pace.settleMax() + 1);
   }

   private int between() {
      return ThreadLocalRandom.current().nextInt(this.pace.betweenMin(), this.pace.betweenMax() + 1);
   }

   private boolean changed(AbstractContainerMenu menu, Menu m) {
      boolean changed = menu.containerId != this.menuId || menu.getCarried() != this.carriedSeen || this.menuSeen.length != m.own;
      if (!changed) {
         for (int i = 0; i < m.own; i++) {
            if (menu.getSlot(i).getItem() != this.menuSeen[i]) {
               changed = true;
               break;
            }
         }
      }

      if (!changed) {
         return false;
      } else {
         this.menuId = menu.containerId;
         this.carriedSeen = menu.getCarried();
         this.menuSeen = new ItemStack[m.own];

         for (int ix = 0; ix < m.own; ix++) {
            this.menuSeen[ix] = menu.getSlot(ix).getItem();
         }

         this.stillFor = 0;
         if (this.settleNeed == 0) {
            this.fresh();
         }

         return true;
      }
   }

   private void log(AbstractContainerScreen<?> screen, Menu m) {
      String line = screen.getTitle().getString() + " " + m.names();
      if (!line.equals(this.lastLogged)) {
         this.lastLogged = line;
         Logger.info("auto list: menu title=" + screen.getTitle().getString() + " buttons=" + m.names());
      }
   }

   private boolean isJob(ItemStack stack, boolean inMenu) {
      if (stack.isEmpty()) {
         return false;
      } else {
         return !this.job.uuid().isEmpty()
            ? this.job.uuid().equals(Purchases.uuid(stack))
            : this.job.id().equals(Purchases.id(stack))
               && stack.getCount() == this.job.count()
               && (inMenu || Purchases.sameName(ItemMatch.plain(stack.getHoverName().getString()), this.job.name()));
      }
   }

   private int placedSlot(Menu m) {
      for (int i = 0; i < m.own; i++) {
         if (this.isJob(m.menu.getSlot(i).getItem(), true)) {
            return i;
         }
      }

      return -1;
   }

   private int inventorySlot(AbstractContainerMenu menu) {
      for (int i = 0; i < menu.slots.size(); i++) {
         Slot slot = menu.getSlot(i);
         if (slot.container instanceof Inventory && this.isJob(slot.getItem(), false)) {
            return i;
         }
      }

      return -1;
   }

   private String checkCreate(List<String> lore) {
      boolean item = false;
      boolean duration = false;
      boolean price = false;

      for (String line : lore) {
         Matcher m = ITEM_LINE.matcher(line);
         if (m.matches()) {
            item = sameItem(m.group(1), m.group(2), this.job);
         }

         if (line.startsWith("Auction duration:")) {
            duration = hours(line) >= 48.0;
         }

         if (line.startsWith("Item price:")) {
            price = shows(after(line), this.job.price());
         }
      }

      return !item ? "item" : (!duration ? "duration" : (!price ? "price" : null));
   }

   static String checkConfirm(List<String> lore, Job job) {
      boolean item = false;
      double cost = -1.0;

      for (String line : lore) {
         Matcher m = SELLING_LINE.matcher(line);
         if (m.matches()) {
            item = sameItem(m.group(1), m.group(2), job);
         }

         if (line.startsWith("Cost:")) {
            cost = TradeValueModule.amountOf(after(line).replace("coins", ""));
         }
      }

      if (!item) {
         return "item";
      } else {
         return !(cost <= 0.0) && !(cost > maxCost(job.price())) && !(cost < minCost(job.price())) ? null : "cost";
      }
   }

   private static boolean sameItem(String count, String name, Job job) {
      int n = count == null ? 1 : Integer.parseInt(count.replace(",", ""));
      return n == job.count() && Purchases.sameName(name, job.name());
   }

   static double maxCost(long price) {
      return Fees.binListing(price) * 1.05 + 2.0 + 55200.0;
   }

   static double minCost(long price) {
      return Fees.binListing(price) * 0.95 - 2.0;
   }

   static double hours(String text) {
      Matcher m = DURATION.matcher(text);
      double hours = 0.0;
      boolean any = false;

      while (m.find()) {
         any = true;
         double n = Double.parseDouble(m.group(1));
         String var7 = m.group(2).toLowerCase(Locale.ROOT);

         hours += switch (var7) {
            case "minute" -> n / 60.0;
            case "hour" -> n;
            case "day" -> n * 24.0;
            default -> n * 24.0 * 7.0;
         };
      }

      return any ? hours : -1.0;
   }

   static boolean shows(String text, long target) {
      String number = text.replace("coins", "").replace(",", "").strip();
      if (number.isEmpty()) {
         return false;
      } else {
         char unit = Character.toLowerCase(number.charAt(number.length() - 1));
         double scale = unit == 'k' ? 1000.0 : (unit == 'm' ? 1000000.0 : (unit == 'b' ? 1.0E9 : 1.0));
         if (scale != 1.0) {
            number = number.substring(0, number.length() - 1);
         }

         int dot = number.indexOf(46);
         int decimals = dot < 0 ? 0 : number.length() - dot - 1;

         double value;
         try {
            value = Double.parseDouble(number) * scale;
         } catch (NumberFormatException var13) {
            return false;
         }

         double tolerance = scale == 1.0 ? 0.5 : Math.pow(10.0, -decimals) * scale / 2.0 + 0.5;
         return Math.abs(value - target) <= tolerance;
      }
   }

   static String after(String line) {
      int colon = line.indexOf(58);
      return colon < 0 ? line : line.substring(colon + 1).strip();
   }

   static boolean isPriceSign(String[] lines) {
      if (lines != null && lines.length >= 4 && lines[0] != null && lines[0].isEmpty()) {
         String rest = String.join(" ", lines[1], lines[2], lines[3]).toLowerCase(Locale.ROOT);
         return lines[1] != null && lines[1].contains("^^^") && rest.contains("starting bid");
      } else {
         return false;
      }
   }

   private void enter(AutoList.Stage next) {
      this.stage = next;
      this.stageTicks = 0;
      if (next == AutoList.Stage.MENU) {
         this.closedFor = 0;
         this.unknownFor = 0;
         this.fresh();
      }
   }

   private boolean nextJob() {
      this.job = (Job)this.queue.pollFirst();
      this.priceTyped = false;
      this.pressed.clear();
      this.actions = 0;
      this.verifyFails = 0;
      this.itemTicks = 0;
      return this.job != null;
   }

   private void finish(Minecraft minecraft) {
      String total = ItemMatch.coins(this.listedTotal);
      String line = this.listed == 0 ? "Nothing was listed." : "Listed " + this.listed + (this.listed == 1 ? " item" : " items") + " for " + total + ".";
      if (this.skipped > 0) {
         line = line + " " + this.skipped + " skipped.";
      }

      Chat.success(line);
      Logger.info("auto list: done listed=" + this.listed + " total=" + this.listedTotal + " skipped=" + this.skipped);
      if (minecraft.screen instanceof AbstractContainerScreen<?> screen) {
         screen.onClose();
      }

      this.reset();
   }

   private void stop(String why) {
      String line = why;
      if (this.listed > 0) {
         line = why + " Listed " + this.listed + " before that (" + ItemMatch.coins(this.listedTotal) + ").";
      }

      Chat.warn(line);
      Logger.info("auto list: stopped reason=" + why + " stage=" + this.stage + " item=" + (this.job == null ? "" : this.job.name()));
      this.reset();
   }

   private void reset() {
      this.stage = AutoList.Stage.IDLE;
      this.queue.clear();
      this.job = null;
      this.menuId = -1;
      this.menuSeen = new ItemStack[0];
      this.carriedSeen = ItemStack.EMPTY;
      this.settleNeed = 0;
      this.expectCloseUntil = 0;
      this.lastLogged = "";
      this.carriedFor = 0;
      this.unknownFor = 0;
      this.closedFor = 0;
      this.priceSign = null;
      this.sentFrom = null;
      this.startedAt = null;
   }

   public static double afterFees(long price) {
      return price - Fees.binListing(price) - Fees.claim(price, false) - 1200.0;
   }

   public static Job job(ItemStack stack, long price, long paid) {
      return new Job(stack.copy(), Purchases.uuid(stack), Purchases.id(stack), ItemMatch.plain(stack.getHoverName().getString()), stack.getCount(), price, paid);
   }

   public static Job job(ItemStack stack, long price) {
      return job(stack, price, 0L);
   }

   public static String coins(double value) {
      return ItemMatch.coins(value);
   }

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
   public record Pace(int settleMin, int settleMax, int typeMin, int typeMax, int betweenMin, int betweenMax) {
      public static final AutoList.Pace CAREFUL = new AutoList.Pace(7, 13, 18, 34, 14, 30);
      public static final AutoList.Pace NORMAL = new AutoList.Pace(4, 7, 8, 16, 6, 12);
      public static final AutoList.Pace FAST = new AutoList.Pace(2, 4, 3, 6, 2, 5);
   }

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
   private static enum Stage {
      IDLE,
      OPEN,
      MENU,
      SIGN,
      TYPE,
      CONFIRMED;
   }
}
