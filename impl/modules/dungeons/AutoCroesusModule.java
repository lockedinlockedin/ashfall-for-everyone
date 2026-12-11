package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.modules.dungeons.AutoCroesusModule.ChestData;
import com.notmeower.client.impl.modules.dungeons.AutoCroesusModule.ChestItem;
import com.notmeower.client.impl.modules.dungeons.AutoCroesusModule.ClaimingChestInfo;
import com.notmeower.client.impl.modules.dungeons.AutoCroesusModule.RunSlot;
import com.notmeower.client.impl.utils.ConfigPaths;
import com.notmeower.client.impl.utils.InvActions;
import com.notmeower.client.impl.utils.ItemPrices;
import com.notmeower.client.mixin.InvokerMinecraft;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.ToDoubleFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.EntityHitResult;

public class AutoCroesusModule extends Module {
   public static AutoCroesusModule I;
   static final int[] RUN_SLOTS = new int[]{10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
   private static final int PREV_PAGE_SLOT = 45;
   private static final int NEXT_PAGE_SLOT = 53;
   private static final int RUN_BACK_SLOT = 30;
   private static final int CLAIM_SLOT = 31;
   private static final int CHEST_BACK_SLOT = 49;
   private static final int REROLL_SLOT = 50;
   private static final long STALL_MS = 10000L;
   private static final long MENU_GRACE_MS = 1000L;
   private static final int MAX_RECOVERIES = 3;
   private static final long PRICE_MAX_AGE_MS = 1800000L;
   private static final int LOG_LINES = 2000;
   static final Map<String, String> SPECIAL_IDS = Map.ofEntries(
      Map.entry("WITHER_SHARD", "SHARD_WITHER"),
      Map.entry("THORN_SHARD", "SHARD_THORN"),
      Map.entry("APEX_DRAGON_SHARD", "SHARD_APEX_DRAGON"),
      Map.entry("POWER_DRAGON_SHARD", "SHARD_POWER_DRAGON"),
      Map.entry("SCARF_SHARD", "SHARD_SCARF"),
      Map.entry("NECROMANCERS_BROOCH", "NECROMANCER_BROOCH"),
      Map.entry("WITHER_SHIELD", "WITHER_SHIELD_SCROLL"),
      Map.entry("IMPLOSION", "IMPLOSION_SCROLL"),
      Map.entry("SHADOW_WARP", "SHADOW_WARP_SCROLL"),
      Map.entry("WARPED_STONE", "AOTE_STONE"),
      Map.entry("SPIRIT_STONE", "SPIRIT_DECOY"),
      Map.entry("NECRONS_HANDLE", "NECRON_HANDLE"),
      Map.entry("SHINY_NECRONS_HANDLE", "NECRON_HANDLE"),
      Map.entry("SHINY_WITHER_BOOTS", "WITHER_BOOTS"),
      Map.entry("SHINY_WITHER_LEGGINGS", "WITHER_LEGGINGS"),
      Map.entry("SHINY_WITHER_CHESTPLATE", "WITHER_CHESTPLATE"),
      Map.entry("SHINY_WITHER_HELMET", "WITHER_HELMET"),
      Map.entry("NECRON_DYE", "DYE_NECRON"),
      Map.entry("LIVID_DYE", "DYE_LIVID"),
      Map.entry("BONZOS_STAFF", "BONZO_STAFF"),
      Map.entry("BONZOS_MASK", "BONZO_MASK"),
      Map.entry("SCARFS_STUDIES", "SCARF_STUDIES"),
      Map.entry("SPIRIT_BOW", "ITEM_SPIRIT_BOW")
   );
   private static final Pattern CROESUS_TITLE = Pattern.compile("^(?:\\(\\d+/\\d+\\) )?Croesus$");
   private static final Pattern RUN_TITLE = Pattern.compile("^(?:Master )?Catacombs - .+$");
   private static final Pattern CHEST_TITLE = Pattern.compile("^(Wood|Gold|Diamond|Emerald|Obsidian|Bedrock)(?: Chest)?$");
   private static final Pattern CHEST_NAME = Pattern.compile("^(Wood|Gold|Diamond|Emerald|Obsidian|Bedrock)$");
   private static final Pattern BOOK = Pattern.compile("^Enchanted Book \\(([\\w ]+) ([IVX]+)\\)$");
   private static final Pattern ESSENCE = Pattern.compile("^(Wither|Undead) Essence x(\\d+)$");
   private static final Pattern COST = Pattern.compile("^(\\d[\\d,]+) Coins$");
   private static final Pattern FLOOR = Pattern.compile("^Floor (\\w+)$");
   private static final Pattern PAGE = Pattern.compile("^Page (\\d+)$");
   private final NumberSetting delay = this.register(new NumberSetting("Delay", 500.0, 50.0, 1000.0, 10.0, "ms").describe("How long to wait between clicks."));
   private final BooleanSetting autoClick = this.register(
      new BooleanSetting("Auto click", true).describe("Clicks the menus for you. Off, it tells you which slot to click and highlights it.")
   );
   private final BooleanSetting clickCroesus = this.register(
      new BooleanSetting("Click Croesus", true).describe("Opens Croesus for you while you look at him. Off, you open him yourself.")
   );
   private final BooleanSetting useKey = this.register(
      new BooleanSetting("Use chest key", true).describe("Also opens the second best chest with a Dungeon Chest Key when it is worth enough.")
   );
   private final NumberSetting keyProfit = this.register(
      new NumberSetting("Key profit", 200.0, 100.0, 3000.0, 100.0, "k")
         .describe("How much profit the second chest needs, key included, before a key is used on it.")
   );
   private final BooleanSetting useKismet = this.register(
      new BooleanSetting("Use Kismet", false).describe("Rerolls the Bedrock chest with a Kismet Feather when it is worth too little.")
   );
   private final NumberSetting kismetProfit = this.register(
      new NumberSetting("Kismet profit", 2.0, 0.5, 100.0, 0.5, "M").describe("A Bedrock chest worth less than this gets rerolled.")
   );
   private final StringSetting kismetFloors = this.register(
      new StringSetting("Kismet floors", "").describe("Which floors to reroll on, comma separated, like M5, M6, M7.")
   );
   private final KeybindSetting killSwitch = this.register(new KeybindSetting("Stop key", 340).describe("Hold to stop claiming."));
   private final Set<Integer> blacklistedSlots = new HashSet();
   private final Set<Integer> loggedRuns = new HashSet();
   private final ArrayDeque<String> log = new ArrayDeque();
   private boolean claiming;
   private boolean queCroesus;
   private boolean queChest;
   private boolean queRunChest;
   private int quePage = -1;
   private long lastClick = -1L;
   private long lastAction;
   private int slotToClick = -1;
   private int lastPage = -1;
   private ClaimingChestInfo currentChest;
   private boolean tryingToKismet;
   private boolean canKismet = true;
   private boolean rerollPending;
   private String clickTitle = "";
   private long closedSinceMs;
   private int recoveries;
   private boolean openedOnce;
   private boolean waitingForLook;
   private String lastScreen = "";

   public AutoCroesusModule() {
      super("Auto Croesus", "Claims your dungeon chests at Croesus. Start it with ,ac go", Category.DUNGEONS, -1);
      this.keyProfit.visibleWhen(this.useKey::get);
      this.kismetProfit.visibleWhen(this.useKismet::get);
      this.kismetFloors.visibleWhen(this.useKismet::get);
      I = this;
   }

   @Override
   protected void onDisable() {
      if (this.claiming) {
         Chat.send("Auto Croesus stopped.");
      }

      this.reset();
   }

   public void go() {
      if (!this.isEnabled()) {
         this.setEnabled(true);
      }

      if (this.claiming) {
         Chat.send("Auto Croesus is already running.");
      } else {
         this.log.clear();
         if (System.currentTimeMillis() - ItemPrices.updatedMs() <= 1800000L) {
            this.start();
         } else {
            Chat.send("Getting item prices...");
            ItemPrices.refresh(ok -> {
               if (!ok) {
                  Chat.error("Auto Croesus", "Couldn't get item prices. Try ,ac go again in a moment.");
               } else {
                  this.start();
               }
            });
         }
      }
   }

   public void forceReset() {
      this.add("force reset");
      this.reset();
      Chat.send("Auto Croesus reset.");
   }

   public void copyLog() {
      Minecraft.getInstance().keyboardHandler.setClipboard(String.join("\n", this.log));
      Chat.send("Copied the Auto Croesus log (" + this.log.size() + " lines).");
   }

   private void start() {
      this.reset();
      this.claiming = true;
      this.lastAction = System.currentTimeMillis();
      this.add("started");
      Logger.info("autocroesus started");
      Chat.send("Auto Croesus started. Hold " + KeybindSetting.label(this.killSwitch.get()) + " to stop.");
   }

   @EventHandler
   @Exclude(
      types = {
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.CALL_GRAPH_FLATTENING
      }
   )
   private void onTick(PreClientTickEvent event) {
      if (this.claiming) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player == null || minecraft.level == null) {
            this.stop("world gone", null);
         } else if (this.killSwitch.isBound() && this.killSwitch.isDown(minecraft)) {
            this.stop("kill switch", null);
            Chat.send("Auto Croesus stopped.");
         } else {
            this.noteScreen(minecraft);
            if (this.autoClick.get() && this.clickCroesus.get() && !this.waitingForLook && System.currentTimeMillis() - this.lastAction > 10000L) {
               Logger.warn("autocroesus stalled " + this.currentChest);
               this.stop("stalled", "Auto Croesus stopped: Croesus stopped answering.");
            } else {
               this.onClickTick(minecraft);
               this.onCroesusTick(minecraft);
               this.onClaimingTick(minecraft);
               this.onRunChestTick(minecraft);
               this.onChestTick(minecraft);
            }
         }
      }
   }

   private void noteScreen(Minecraft minecraft) {
      AbstractContainerScreen<?> screen = container(minecraft);
      String now = screen == null
         ? (minecraft.screen == null ? "none" : minecraft.screen.getClass().getSimpleName())
         : screen.getTitle().getString() + " #" + screen.getMenu().containerId;
      if (!now.equals(this.lastScreen)) {
         this.add("screen " + now);
         this.lastScreen = now;
      }
   }

   private void queueClick(AbstractContainerMenu menu, int slot) {
      this.slotToClick = slot;
      AbstractContainerScreen<?> screen = container(Minecraft.getInstance());
      this.clickTitle = screen == null ? "" : screen.getTitle().getString();
   }

   private void onClickTick(Minecraft minecraft) {
      long now = System.currentTimeMillis();
      if (this.slotToClick != -1 && !(now - this.lastClick < this.delay.get())) {
         AbstractContainerScreen<?> screen = container(minecraft);
         if (screen != null) {
            AbstractContainerMenu menu = screen.getMenu();
            String title = screen.getTitle().getString();
            if (!title.equals(this.clickTitle)) {
               this.add("dropped click " + this.slotToClick + " meant for " + this.clickTitle + ", now " + title);
               this.slotToClick = -1;
               this.queRunChest = false;
               this.queChest = false;
            } else if (menu.slots.size() > this.slotToClick) {
               if (!this.autoClick.get()) {
                  this.add("should click " + this.slotToClick);
                  Chat.send("Click slot " + this.slotToClick + ".");
                  this.slotToClick = -1;
               } else {
                  this.add("clicking " + this.slotToClick + " in " + screen.getTitle().getString() + " #" + menu.containerId);
                  InvActions.click(menu.containerId, this.slotToClick, 0, ContainerInput.PICKUP);
                  if (this.slotToClick == 31 && CHEST_TITLE.matcher(screen.getTitle().getString()).matches()) {
                     this.recoveries = 0;
                  }

                  this.lastClick = now;
                  this.lastAction = now;
                  this.slotToClick = -1;
               }
            }
         }
      }
   }

   private void onCroesusTick(Minecraft minecraft) {
      if (inCroesus(minecraft) && !this.queRunChest) {
         this.queCroesus = false;
         this.openedOnce = true;
         AbstractContainerMenu menu = container(minecraft).getMenu();
         if (invLoaded(menu) && this.slotToClick == -1) {
            int page = page(menu);
            if (page != -1 && (this.quePage == -1 || this.quePage == page)) {
               this.lastAction = System.currentTimeMillis();
               if (this.currentChest == null || this.currentChest.slot == -1) {
                  RunSlot run = this.unopenedChest(menu, page);
                  if (run != null) {
                     this.currentChest = new ClaimingChestInfo(run.floor, page, run.slot);
                     this.add("clicking unopened run " + this.currentChest);
                     this.queRunChest = true;
                     this.queueClick(menu, run.slot);
                  } else if (menu.getSlot(53).getItem().is(Items.ARROW)) {
                     this.lastPage = page;
                     this.queueClick(menu, 53);
                     this.quePage = page + 1;
                     this.add("next page " + this.quePage);
                  } else {
                     Logger.info("autocroesus done");
                     this.stop("all chests done", null);
                     Chat.success("Auto Croesus: all chests claimed.");
                     minecraft.player.closeContainer();
                  }
               } else if (page == this.currentChest.page) {
                  this.lastPage = -1;
                  this.queueClick(menu, this.currentChest.slot);
                  this.queRunChest = true;
               } else if (this.lastPage != page) {
                  this.lastPage = page;
                  this.queueClick(menu, 53);
               }
            }
         }
      }
   }

   private void onClaimingTick(Minecraft minecraft) {
      if (minecraft.screen != null) {
         this.closedSinceMs = 0L;
      } else if (!this.queCroesus) {
         long now = System.currentTimeMillis();
         if (this.queRunChest || this.queChest) {
            if (this.closedSinceMs == 0L) {
               this.closedSinceMs = now;
               return;
            }

            if (now - this.closedSinceMs < 1000L) {
               return;
            }

            if (++this.recoveries > 3) {
               this.stop("lost the menus " + this.recoveries + " times", "Auto Croesus lost track of the menus and stopped.");
               return;
            }

            this.add("menu lost queRunChest=" + this.queRunChest + " queChest=" + this.queChest + ", reopening croesus");
            this.queRunChest = false;
            this.queChest = false;
            this.tryingToKismet = false;
            this.slotToClick = -1;
         }

         this.closedSinceMs = 0L;
         this.startClaiming(minecraft);
      }
   }

   private void onRunChestTick(Minecraft minecraft) {
      if (inRunChest(minecraft)) {
         AbstractContainerMenu menu = container(minecraft).getMenu();
         if (invLoaded(menu) && !this.queChest && this.slotToClick == -1) {
            this.queRunChest = false;
            this.rerollPending = false;
            this.lastPage = -1;
            this.quePage = -1;
            this.lastAction = System.currentTimeMillis();
            if (this.currentChest != null && this.currentChest.bestClaimed && this.currentChest.chestSlot != -1) {
               this.queChest = true;
               this.queueClick(menu, this.currentChest.chestSlot);
               this.add("clicking key chest " + this.currentChest.chestSlot);
            } else {
               List<ChestData> data = new ArrayList();

               for (int idx = 0; idx <= 27 && idx < menu.slots.size(); idx++) {
                  ItemStack stack = menu.getSlot(idx).getItem();
                  Component custom = stack.getCustomName();
                  if (custom != null) {
                     String name = custom.getString();
                     if (CHEST_NAME.matcher(name).matches()) {
                        List<String> lore = lore(stack);
                        if (lore.isEmpty()) {
                           this.add("skipping " + name + ", no lore");
                        } else {
                           data.add(parseChest(name, idx, lore, ItemPrices::buyPrice, this::add));
                        }
                     }
                  }
               }

               boolean anyOpened = false;

               for (ChestData chest : data) {
                  anyOpened |= chest.purchased;
               }

               List<ChestData> sorted = sortByProfit(data);
               ChestData best = sorted.isEmpty() ? null : (ChestData)sorted.get(0);
               if (this.currentChest != null && !anyOpened && best != null) {
                  ChestData bedrock = null;

                  for (ChestData chest : data) {
                     if ("Bedrock".equals(chest.name)) {
                        bedrock = chest;
                     }
                  }

                  if (this.useKismet.get()
                     && bedrock != null
                     && !this.currentChest.skipKismet
                     && this.kismetFloor(this.currentChest.floor)
                     && bedrock.profit() < this.kismetProfit.get() * 1000000.0) {
                     this.add("rerolling bedrock profit=" + bedrock.profit());
                     this.tryingToKismet = true;
                     this.queueClick(menu, bedrock.slot);
                     this.queChest = true;
                  } else {
                     List<ChestData> claimed = new ArrayList();
                     claimed.add(best);
                     ChestData second = sorted.size() > 1 && ((ChestData)sorted.get(1)).profit() > 0L ? (ChestData)sorted.get(1) : null;
                     this.currentChest.chestSlot = -1;
                     if (second != null && this.useKey.get() && second.profit() >= this.keyProfit.get() * 1000.0) {
                        Chat.send("Using a Dungeon Chest Key on the " + second.name + " chest.");
                        this.currentChest.chestSlot = second.slot;
                        claimed.add(second);
                     }

                     int runIndex = this.currentChest.slot + (this.currentChest.page - 1) * 54;
                     if (this.loggedRuns.add(runIndex)) {
                        CroesusLootLog.append(this.currentChest.floor, data.size(), claimed);
                     }

                     this.add("claiming " + best + (claimed.size() > 1 ? " and " + second : ""));
                     this.queueClick(menu, best.slot);
                     this.queChest = true;
                     this.blacklistCurrent();
                  }
               } else {
                  this.add("run finished, back to croesus opened=" + anyOpened + " run=" + this.currentChest + " " + data);
                  this.blacklistCurrent();
                  this.currentChest = null;
                  this.queueClick(menu, 30);
               }
            }
         }
      }
   }

   private void onChestTick(Minecraft minecraft) {
      AbstractContainerScreen<?> screen = container(minecraft);
      if (screen != null) {
         Matcher title = CHEST_TITLE.matcher(screen.getTitle().getString());
         if (title.matches()) {
            AbstractContainerMenu menu = screen.getMenu();
            if (this.rerollPending
               && !this.queChest
               && this.slotToClick == -1
               && menu.slots.size() > 50
               && lore(menu.getSlot(50).getItem()).contains("You already rerolled a chest!")) {
               this.add("reroll done, back to run");
               this.rerollPending = false;
               this.queueClick(menu, 49);
               this.queRunChest = true;
            } else if (this.queChest && this.slotToClick == -1) {
               if (invLoaded(menu) && menu.slots.size() >= 32) {
                  this.queChest = false;
                  this.lastAction = System.currentTimeMillis();
                  if (this.tryingToKismet && "Bedrock".equals(title.group(1)) && this.currentChest != null && !this.currentChest.skipKismet) {
                     this.tryingToKismet = false;
                     ItemStack reroll = menu.slots.size() > 50 ? menu.getSlot(50).getItem() : ItemStack.EMPTY;
                     Component rerollName = reroll.getCustomName();
                     List<String> rerollLore = lore(reroll);
                     if (rerollName == null || !"Reroll Chest".equals(rerollName.getString()) || rerollLore.contains("Bring a Kismet Feather")) {
                        this.canKismet = false;
                        this.add("no kismet feathers " + rerollName + " " + rerollLore);
                        Chat.warn("Out of Kismet Feathers: skipping " + this.kismetFloors.get().trim() + " runs until you get more or turn Use Kismet off.");
                        this.blacklistCurrent();
                        this.currentChest = null;
                        minecraft.player.closeContainer();
                     } else if (rerollLore.contains("You already rerolled a chest!")) {
                        this.add("already rerolled");
                        this.currentChest.skipKismet = true;
                        this.queueClick(menu, 49);
                        this.queRunChest = true;
                     } else {
                        this.currentChest.skipKismet = true;
                        this.rerollPending = true;
                        this.queueClick(menu, 50);
                        Chat.send("Rerolling the Bedrock chest with a Kismet Feather.");
                     }
                  } else {
                     this.tryingToKismet = false;
                     this.queueClick(menu, 31);
                     if (this.currentChest != null) {
                        if (!this.currentChest.bestClaimed && this.currentChest.chestSlot != -1) {
                           this.currentChest.bestClaimed = true;
                        } else {
                           this.currentChest = null;
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void startClaiming(Minecraft minecraft) {
      if (!(System.currentTimeMillis() - this.lastClick < this.delay.get())) {
         if (this.clickCroesus(minecraft)) {
            if (this.waitingForLook) {
               this.add("looking at croesus again");
            }

            this.waitingForLook = false;
            this.queCroesus = true;
         } else if (!this.openedOnce) {
            this.stop("croesus not under the crosshair at start", "Auto Croesus stopped: look at Croesus, close enough to click him.");
         } else {
            if (!this.waitingForLook) {
               this.waitingForLook = true;
               Chat.warn("Look at Croesus to keep claiming (hold " + KeybindSetting.label(this.killSwitch.get()) + " to stop).");
            }
         }
      }
   }

   private boolean clickCroesus(Minecraft minecraft) {
      if (!this.clickCroesus.get()) {
         Chat.send("Open Croesus to keep claiming.");
         return true;
      } else {
         ClientLevel level = minecraft.level;
         LocalPlayer player = minecraft.player;
         if (minecraft.hitResult instanceof EntityHitResult hit) {
            Entity entity = hit.getEntity();
            if (entity.getUUID().version() != 2) {
               this.addOnce("crosshair on " + entity.getType().toShortString() + " uuid version " + entity.getUUID().version());
               return false;
            } else {
               boolean tagged = !level.getEntities(
                     entity,
                     entity.getBoundingBox().expandTowards(1.0, 1.0, 1.0),
                     other -> {
                        Component name = other.getCustomName();
                        return name != null
                           && name.getString().toLowerCase(Locale.ROOT).equals("croesus")
                           && other.getX() == entity.getX()
                           && other.getY() == entity.getY()
                           && other.getZ() == entity.getZ();
                     }
                  )
                  .isEmpty();
               if (tagged && player != null) {
                  ((InvokerMinecraft)minecraft).ashfall$startUseItem();
                  long now = System.currentTimeMillis();
                  this.lastClick = now;
                  this.lastAction = now;
                  this.add("clicked croesus");
                  return true;
               } else {
                  this.addOnce("no croesus name tag on the entity");
                  return false;
               }
            }
         } else {
            this.addOnce("crosshair not on an entity");
            return false;
         }
      }
   }

   private RunSlot unopenedChest(AbstractContainerMenu menu, int page) {
      for (int idx : RUN_SLOTS) {
         int jdx = idx + (page - 1) * 54;
         if (!this.blacklistedSlots.contains(jdx) && idx < menu.slots.size()) {
            ItemStack stack = menu.getSlot(idx).getItem();
            if (stack.is(Items.PLAYER_HEAD)) {
               Component custom = stack.getCustomName();
               List<String> lore = lore(stack);
               if (custom != null && !lore.isEmpty() && lore.contains("No chests opened yet!")) {
                  String floor = floorOf(custom.getString(), lore);
                  if (floor == null) {
                     this.add("skipping unrecognised run " + jdx + " " + custom.getString() + " " + lore);
                     this.blacklistedSlots.add(jdx);
                  } else {
                     if (this.canKismet || !this.kismetFloor(floor)) {
                        return new RunSlot(idx, floor);
                     }

                     this.blacklistedSlots.add(jdx);
                  }
               }
            }
         }
      }

      return null;
   }

   static String floorOf(String name, List<String> lore) {
      boolean master = name.equals("Master Mode The Catacombs");

      for (String line : lore) {
         Matcher floor = FLOOR.matcher(line);
         if (floor.matches()) {
            int number = parseRoman(floor.group(1));
            if (number > 0) {
               return (master ? "M" : "F") + number;
            }
         }
      }

      return name.contains("Catacombs") ? "E" : null;
   }

   static int page(AbstractContainerMenu menu) {
      if (menu.slots.size() <= 53) {
         return -1;
      } else {
         ItemStack prev = menu.getSlot(45).getItem();
         ItemStack next = menu.getSlot(53).getItem();
         boolean isNext = next.is(Items.ARROW);
         if (!isNext && !prev.is(Items.ARROW)) {
            return 1;
         } else {
            List<String> lore = lore(isNext ? next : prev);
            if (lore.isEmpty()) {
               return -1;
            } else {
               Matcher match = PAGE.matcher((CharSequence)lore.get(0));
               return !match.matches() ? -1 : Integer.parseInt(match.group(1)) + (isNext ? -1 : 1);
            }
         }
      }
   }

   static ChestData parseChest(String name, int slot, List<String> lore, ToDoubleFunction<String> prices, Consumer<String> log) {
      ChestData chest = new ChestData(name, slot);

      for (int j = 0; j < lore.size(); j++) {
         String line = (String)lore.get(j);
         if (!line.equals("Contents") && !line.isBlank()) {
            if (line.equals("Already opened!")) {
               chest.purchased = true;
               break;
            }

            if (line.equals("Cost")) {
               String priceLine = j + 1 < lore.size() ? (String)lore.get(j + 1) : "";
               String keyLine = j + 2 < lore.size() ? (String)lore.get(j + 2) : "";
               Matcher cost = COST.matcher(priceLine);
               long price = cost.matches() ? Long.parseLong(cost.group(1).replace(",", "")) : 0L;
               if (keyLine.equals("Dungeon Chest Key")) {
                  price += Math.round(prices.applyAsDouble("DUNGEON_CHEST_KEY"));
                  chest.requiresKey = true;
               }

               chest.price = price;
               break;
            }

            Matcher book = BOOK.matcher(line);
            if (book.matches()) {
               String clean = book.group(1).replace(" ", "_").toUpperCase(Locale.ROOT);
               int tier = parseRoman(book.group(2));
               String id = "ENCHANTMENT_" + clean + "_" + tier;
               long price = Math.round(prices.applyAsDouble(id));
               if (price == 0L) {
                  id = "ENCHANTMENT_ULTIMATE_" + clean + "_" + tier;
                  price = Math.round(prices.applyAsDouble(id));
               }

               chest.items.add(new ChestItem(id, 1, price, false));
            } else {
               Matcher essence = ESSENCE.matcher(line);
               if (essence.matches()) {
                  String id = "ESSENCE_" + essence.group(1).toUpperCase(Locale.ROOT);
                  int amount = Integer.parseInt(essence.group(2));
                  chest.items.add(new ChestItem(id, amount, Math.round(prices.applyAsDouble(id)), true));
               } else {
                  String id = line.toUpperCase(Locale.ROOT).replace("- ", "").replace("'", "").replace(" ", "_");
                  id = (String)SPECIAL_IDS.getOrDefault(id, id);
                  long price = Math.round(prices.applyAsDouble(id));
                  if (price == 0L) {
                     log.accept("no price for id=" + id + " line=\"" + line + "\"");
                  } else {
                     chest.items.add(new ChestItem(id, 1, price, false));
                  }
               }
            }
         }
      }

      return chest;
   }

   static List<ChestData> sortByProfit(List<ChestData> data) {
      List<ChestData> sorted = new ArrayList(data);
      sorted.sort(Comparator.comparingLong(ChestData::profit).reversed().thenComparingLong(chest -> chest.price));
      return sorted;
   }

   static int parseRoman(String numeral) {
      if (numeral.chars().allMatch(Character::isDigit)) {
         return Integer.parseInt(numeral);
      } else {
         int total = 0;
         int previous = 0;

         for (int i = numeral.length() - 1; i >= 0; i--) {
            int value = switch (numeral.charAt(i)) {
               case 'C' -> 100;
               case 'I' -> 1;
               case 'L' -> 50;
               case 'V' -> 5;
               case 'X' -> 10;
               default -> 0;
            };
            if (value == 0) {
               return 0;
            }

            total += value < previous ? -value : value;
            previous = Math.max(previous, value);
         }

         return total;
      }
   }

   private static List<String> lore(ItemStack stack) {
      ItemLore lore = (ItemLore)stack.get(DataComponents.LORE);
      if (lore == null) {
         return List.of();
      } else {
         List<String> lines = new ArrayList(lore.lines().size());

         for (Component line : lore.lines()) {
            lines.add(line.getString());
         }

         return lines;
      }
   }

   private boolean kismetFloor(String floor) {
      for (String entry : this.kismetFloors.get().split("[,\\s]+")) {
         if (entry.trim().equalsIgnoreCase(floor)) {
            return true;
         }
      }

      return false;
   }

   private static AbstractContainerScreen<?> container(Minecraft minecraft) {
      return minecraft.screen instanceof AbstractContainerScreen<?> screen ? screen : null;
   }

   private static boolean inCroesus(Minecraft minecraft) {
      AbstractContainerScreen<?> screen = container(minecraft);
      return screen != null && CROESUS_TITLE.matcher(screen.getTitle().getString()).matches();
   }

   private static boolean inRunChest(Minecraft minecraft) {
      AbstractContainerScreen<?> screen = container(minecraft);
      return screen != null && RUN_TITLE.matcher(screen.getTitle().getString()).matches();
   }

   private static boolean invLoaded(AbstractContainerMenu menu) {
      int size = menu.slots.size();
      return size > 45 && !menu.getSlot(size - 45).getItem().isEmpty();
   }

   private void blacklistCurrent() {
      if (this.currentChest != null) {
         this.blacklistedSlots.add(this.currentChest.slot + (this.currentChest.page - 1) * 54);
      }
   }

   private void add(String line) {
      if (this.log.size() >= 2000) {
         this.log.removeFirst();
      }

      this.log.addLast(line);
   }

   private void stop(String reason, String message) {
      this.add("stop: " + reason);

      try {
         Path file = ConfigPaths.dungeons("croesus").resolve("last-run.log");
         Files.createDirectories(file.getParent());
         Files.writeString(file, String.join("\n", this.log) + "\n", StandardCharsets.UTF_8);
      } catch (IOException var4) {
         Logger.error("autocroesus log write failed error=" + var4);
      }

      this.reset();
      if (message != null) {
         Chat.error("Auto Croesus", message);
      }
   }

   private void addOnce(String line) {
      if (!line.equals(this.log.peekLast())) {
         this.add(line);
      }
   }

   private void reset() {
      this.claiming = false;
      this.clickTitle = "";
      this.closedSinceMs = 0L;
      this.recoveries = 0;
      this.openedOnce = false;
      this.waitingForLook = false;
      this.lastScreen = "";
      this.queCroesus = false;
      this.queChest = false;
      this.queRunChest = false;
      this.quePage = -1;
      this.lastClick = -1L;
      this.slotToClick = -1;
      this.lastPage = -1;
      this.currentChest = null;
      this.blacklistedSlots.clear();
      this.loggedRuns.clear();
      this.tryingToKismet = false;
      this.canKismet = true;
      this.rerollPending = false;
   }

   public void paintSlot(GuiGraphicsExtractor graphics, Slot slot) {
      if (this.claiming && this.slotToClick != -1 && slot.index == this.slotToClick) {
         graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, -1);
      }
   }
}
