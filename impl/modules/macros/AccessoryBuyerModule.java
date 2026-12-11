package com.notmeower.client.impl.modules.macros;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudCard;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.gui.AccessoryScreen;
import com.notmeower.client.gui.HudEditorScreen;
import com.notmeower.client.impl.accessories.AccessoryCatalog;
import com.notmeower.client.impl.accessories.AccessoryPlanner$Prices;
import com.notmeower.client.impl.accessories.AccessoryRun;
import com.notmeower.client.impl.accessories.AuctionBuy;
import com.notmeower.client.impl.accessories.AccessoryCatalog.Accessory;
import com.notmeower.client.impl.accessories.AccessoryPlanner.Owned;
import com.notmeower.client.impl.accessories.AccessoryRun.Item;
import com.notmeower.client.impl.accessories.AccessoryStore.Scan;
import com.notmeower.client.impl.accessories.AuctionBuy.Listing;
import com.notmeower.client.impl.alchemy.Speed;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.macros.AccessoryBuyerModule.1;
import com.notmeower.client.impl.modules.skyblock.AutoList;
import com.notmeower.client.impl.utils.Automation;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterInit;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.AllowMouseClick;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.AllowMouseRelease;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;

public class AccessoryBuyerModule extends HudElementModule {
   public static AccessoryBuyerModule I;
   private final ModeSetting speed = this.register(
      new ModeSetting("Speed", "Normal", "Careful", "Normal", "Fast")
         .describe("How quickly it clicks through your Accessory Bag and the shops. Careful takes the most time.")
   );
   private final NumberSetting overpay = this.register(
      new NumberSetting("Max Overpay", 5.0, 0.0, 25.0, 1.0, "%")
         .describe("How far over the price on the list an accessory may have gone by the time it is bought. Dearer than that, it is skipped.")
   );
   private static final String ICON = "assets/minecraft/textures/item/totem_of_undying.png";
   private final HudCard card = new HudCard(this, "assets/minecraft/textures/item/totem_of_undying.png");
   private AccessoryRun run;
   private boolean reopen;

   public AccessoryBuyerModule() {
      super("Accessory Buyer", "Finds the accessories that add the most magical power for the coins, and buys them", Category.MACROS, -1, 6, 260);
      this.register(
         new ActionSetting("Accessories", "Open", () -> openScreen())
            .describe("Shows what you're missing and what to buy next for the most magical power per coin.")
      );
      I = this;
      ScreenEvents.AFTER_INIT.register((AfterInit)(client, screen, width, height) -> {
         if (screen instanceof AbstractContainerScreen) {
            ScreenMouseEvents.allowMouseClick(screen).register((AllowMouseClick)(shown, click) -> this.run == null);
            ScreenMouseEvents.allowMouseRelease(screen).register((AllowMouseRelease)(shown, click) -> this.run == null);
         }
      });
   }

   public static void openScreen() {
      Minecraft minecraft = Minecraft.getInstance();
      minecraft.schedule(() -> minecraft.setScreen(new AccessoryScreen(minecraft.screen)));
   }

   public boolean running() {
      return this.run != null;
   }

   public double overpay() {
      return this.overpay.get() / 100.0;
   }

   public Speed speed() {
      String var1 = this.speed.get();

      return switch (var1) {
         case "Careful" -> Speed.CAREFUL;
         case "Fast" -> Speed.FAST;
         default -> Speed.NORMAL;
      };
   }

   public static AccessoryPlanner$Prices prices() {
      return new 1();
   }

   public static List<Owned> owned(Scan scan, AccessoryCatalog catalog) {
      List<Owned> out = new ArrayList();

      for (Owned item : scan.owned()) {
         if (item.shown() != null) {
            out.add(item);
         } else {
            Accessory known = catalog.get(item.id());
            if (known != null) {
               out.add(new Owned(item.id(), known.rarity(), item.recombobulated(), item.inBag()));
            }
         }
      }

      return out;
   }

   public void scan() {
      String refusal = this.refusal();
      if (refusal != null) {
         Chat.error(refusal);
      } else {
         this.reopen = true;
         this.begin(AccessoryRun.scan(this.speed()));
      }
   }

   public void buy(List<Item> items, double total) {
      String refusal = this.refusal();
      if (refusal != null) {
         Chat.error(refusal);
      } else if (!items.isEmpty()) {
         this.reopen = false;
         this.begin(AccessoryRun.buy(items, total, this.speed()));
         Chat.send(
            "Accessory Buyer is buying "
               + items.size()
               + (items.size() == 1 ? " thing" : " things")
               + " for up to "
               + AutoList.coins(total)
               + ". Move, or type ,acc stop, to stop it."
         );
      }
   }

   public void open(String id, String name) {
      Minecraft minecraft = Minecraft.getInstance();
      if ("RECOMBOBULATOR_3000".equals(id)) {
         minecraft.schedule(() -> {
            minecraft.setScreen(null);
            if (minecraft.getConnection() != null) {
               minecraft.getConnection().sendCommand("bz Recombobulator 3000");
            }
         });
      } else {
         CompletableFuture.supplyAsync(() -> AuctionBuy.cheapestListing(id)).thenAccept(listing -> minecraft.execute(() -> opened(minecraft, listing, name)));
      }
   }

   private static void opened(Minecraft minecraft, Listing listing, String name) {
      if (listing == null) {
         Chat.error("Nobody is selling " + name + " on the Auction House right now.");
      } else {
         minecraft.setScreen(null);
         if (minecraft.getConnection() != null) {
            minecraft.getConnection().sendCommand("viewauction " + listing.uuid());
         }
      }
   }

   public void stop() {
      if (this.run == null) {
         Chat.send("Accessory Buyer isn't running.");
      } else {
         AccessoryRun ended = this.run;
         this.run = null;
         ended.cancel(Minecraft.getInstance());
         Chat.send(ended.ended());
      }
   }

   private String refusal() {
      if (this.run != null) {
         return "Accessory Buyer is already running. ,acc stop stops it.";
      } else if (LocationUtils.currentArea() == Island.RIFT) {
         return "Accessory Buyer can't open your bag in the Rift.";
      } else if (Automation.automating() && !this.getName().equals(Automation.runner())) {
         return "Accessory Buyer waits while " + Automation.runner() + " is running.";
      } else {
         return Minecraft.getInstance().player == null ? "Join a world first." : null;
      }
   }

   private void begin(AccessoryRun started) {
      this.run = started;
      Minecraft minecraft = Minecraft.getInstance();
      minecraft.schedule(() -> minecraft.setScreen(null));
      if (!this.isEnabled()) {
         this.setEnabled(true);
      }
   }

   @Override
   protected void onDisable() {
      if (this.run != null) {
         this.run.cancel(Minecraft.getInstance());
         Chat.send(this.run.ended());
         this.run = null;
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      if (this.run != null) {
         Minecraft minecraft = Minecraft.getInstance();
         if (!this.run.tick(minecraft)) {
            AccessoryRun ended = this.run;
            this.run = null;
            String line = ended.ended();
            if (line != null && !line.isEmpty()) {
               Chat.send(line);
            }

            Logger.info("accessories: run over buying=" + ended.isBuying());
            if (this.reopen && !ended.isBuying() && minecraft.screen == null) {
               openScreen();
            }

            this.reopen = false;
         }
      }
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      AccessoryRun running = this.run;
      if (running != null && event.getPacket() instanceof ClientboundPlayerPositionPacket) {
         running.interrupt("the server moved you");
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      AccessoryRun running = this.run;
      if (running != null && event.isFromServer() && event.getMessage() != null) {
         String line = ChatFormatting.stripFormatting(event.getMessage());
         if (line != null) {
            running.chat(line.strip());
         }
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      AccessoryRun running = this.run;
      if (running != null) {
         running.interrupt("you changed worlds");
      }
   }

   @Override
   protected void drawLocal(float[] outSize) {
      boolean editing = Minecraft.getInstance().screen instanceof HudEditorScreen;
      AccessoryRun running = this.run;
      if (!editing && running == null) {
         outSize[0] = 0.0F;
         outSize[1] = 0.0F;
      } else {
         String doing = running == null ? "Buying Nether Artifact (2 of 6)" : running.status();
         String bought = running == null
            ? "+12 MP · 47.50M spent"
            : (running.isBuying() ? "+" + running.mp() + " MP · " + AutoList.coins(running.spent()) + " spent" : null);
         this.card.begin("Accessory Buyer", doing, bought).end(outSize);
      }
   }
}
