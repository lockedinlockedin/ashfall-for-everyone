package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.ContainerContentsEvent;
import com.notmeower.client.impl.events.ContainerSlotEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSentEvent;
import com.notmeower.client.impl.events.ScreenEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.dungeons.leaps.LeapTarget;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import java.util.BitSet;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PlayerHeadItem;

public final class SpiritLeap {
   public static final String DEBUG = "leaps";
   private static final String MENU_TITLE = "Spirit Leap";
   private static final String INFINILEAP_TITLE = "Teleport to Player";
   private static final String LEAP_ITEM = "Leap";
   private static final long COOLDOWN_MS = 500L;
   private static final int MAX_SLOT = 34;
   private static final String FAIL_PREFIX = "This ability is on cooldown for";
   private static final long EXPECT_TIMEOUT_MS = 3000L;
   private static final int LEAP_TIMEOUT_TICKS = 20;
   private static final SpiritLeap.Hooks HOOKS = new SpiritLeap.Hooks();
   private static volatile boolean expectingGui;
   private static volatile boolean leaping;
   private static volatile long expectingSince;
   private static volatile int lastWindowId;
   private static volatile long lastAskMs;
   private static volatile LeapTarget pending;
   private static volatile boolean hideMenu;
   private static final BitSet SLOTS_SEEN = new BitSet();
   private static volatile boolean menuHidden;
   private static int ticks;
   private static volatile int leapingSinceTick;

   private SpiritLeap() {
   }

   public static void install() {
      AshFallClient.eventBus.register(HOOKS);
   }

   public static boolean request(LeapTarget target, String why, boolean hide) {
      if (target == null) {
         return false;
      } else {
         long now = System.currentTimeMillis();
         if (now - lastAskMs >= 500L && !leaping && !expecting()) {
            Minecraft minecraft = Minecraft.getInstance();
            LocalPlayer self = minecraft.player;
            if (self != null && minecraft.level != null && minecraft.gameMode != null) {
               Integer slot = Hotbar.slotOf(self, "Leap");
               if (slot == null) {
                  Logger.info("leap refused, why=" + why + " cause=no-leap-on-hotbar");
                  return false;
               } else {
                  pending = target;
                  hideMenu = hide;
                  expectingGui = true;
                  expectingSince = now;
                  lastAskMs = now;
                  Logger.info("leap asked, why=" + why + " target=" + target.describe() + " slot=" + slot);
                  return SilentSwap.useSlot(slot, "spirit leap", SpiritLeap::useLeapItem, () -> {
                     Logger.warn("leap swap dropped, why=" + why + " target=" + target.describe());
                     if (pending == target) {
                        expectingGui = false;
                        pending = null;
                        Chat.warn("Couldn't leap: another item swap was in the way.");
                     }
                  });
               }
            } else {
               return false;
            }
         } else {
            Logger.info(
               "leap refused, why="
                  + why
                  + " cause="
                  + (leaping ? "menu-in-flight" : (expectingGui ? "waiting-for-menu" : "ask-gap"))
                  + " sinceLastAskMs="
                  + (now - lastAskMs)
            );
            return false;
         }
      }
   }

   public static void noteOwnUse() {
      lastAskMs = System.currentTimeMillis();
   }

   public static boolean holdingLeap(LocalPlayer self) {
      ItemStack held = self.getMainHandItem();
      return !held.isEmpty() && held.getHoverName().getString().toLowerCase(Locale.ROOT).contains("Leap".toLowerCase(Locale.ROOT));
   }

   private static void useLeapItem() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null && minecraft.gameMode != null) {
         float yaw = SilentAim.sentYaw(self);
         float pitch = SilentAim.sentPitch(self);
         MultiPlayerGameModeAccessor gameMode = (MultiPlayerGameModeAccessor)minecraft.gameMode;
         gameMode.ashfall$syncCarriedItem();
         gameMode.ashfall$startPrediction(minecraft.level, sequence -> new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, sequence, yaw, pitch));
      }
   }

   private static boolean expecting() {
      if (expectingGui && System.currentTimeMillis() - expectingSince > 3000L) {
         LeapTarget target = pending;
         Logger.info("leap gave up, cause=no-menu waitedMs=3000 target=" + (target == null ? "none" : target.describe()));
         expectingGui = false;
         pending = null;
         Chat.warn("Couldn't leap: the leap menu didn't open.");
      }

      return expectingGui;
   }

   public static boolean busy() {
      return expectingGui || leaping;
   }

   private static void clear() {
      expectingGui = false;
      leaping = false;
      pending = null;
      synchronized (SLOTS_SEEN) {
         SLOTS_SEEN.clear();
      }
   }

   private static int seenCount() {
      synchronized (SLOTS_SEEN) {
         return SLOTS_SEEN.cardinality();
      }
   }

   private static void closeIfHidden() {
      if (menuHidden) {
         menuHidden = false;
         closeContainer();
      }
   }

   private static void onMenuOpened(ClientboundOpenScreenPacket open) {
      lastWindowId = open.getContainerId();
      leaping = false;
      menuHidden = false;
      String title = ChatFormatting.stripFormatting(open.getTitle().getString());
      String trimmed = title == null ? null : title.trim();
      if (!"Spirit Leap".equals(trimmed) && !"Teleport to Player".equals(trimmed)) {
         clear();
      } else {
         leaping = expecting();
         expectingGui = false;
         synchronized (SLOTS_SEEN) {
            SLOTS_SEEN.clear();
         }

         leapingSinceTick = ticks;
         if (!leaping) {
            pending = null;
         }
      }
   }

   private static int containerSlots(AbstractContainerMenu menu) {
      return menu instanceof ChestMenu chest ? chest.getRowCount() * 9 : Math.max(0, menu.slots.size() - 36);
   }

   private static boolean pick(AbstractContainerMenu menu) {
      LeapTarget target = pending;
      if (target == null) {
         leaping = false;
         closeContainer();
         return true;
      } else {
         int last = Math.min(menu.slots.size() - 1, 34);

         for (int slot = 0; slot <= last; slot++) {
            ItemStack stack = menu.getSlot(slot).getItem();
            if (stack.getItem() instanceof PlayerHeadItem) {
               String name = ChatFormatting.stripFormatting(stack.getHoverName().getString());
               if (name != null) {
                  String chosen = name.trim().replaceFirst("^\\[[^\\]]*]\\s+", "");
                  if (target.matches(chosen)) {
                     int containerId = menu.containerId;
                     clear();
                     InvActions.click(containerId, slot, 0, ContainerInput.CLONE);
                     closeContainer();
                     target.clicked(chosen);
                     Logger.info("leap clicked, target=" + target.describe() + " head=" + chosen + " slot=" + slot);
                     return true;
                  }
               }
            }
         }

         return false;
      }
   }

   private static void giveUp() {
      LeapTarget target = pending;
      Logger.info("leap gave up, cause=no-matching-head target=" + (target == null ? "none" : target.describe()));
      if (target != null) {
         Chat.warn("Couldn't leap: no " + target.who() + " in the leap menu.");
      }

      clear();
      closeIfHidden();
   }

   private static void closeContainer() {
      Minecraft.getInstance().execute(() -> {
         LocalPlayer self = Minecraft.getInstance().player;
         if (self != null) {
            self.closeContainer();
         }
      });
   }

   private static final class Hooks {
      @EventHandler
      private void onPacket(PacketReceivedEvent event) {
         if (event.getPacket() instanceof ClientboundOpenScreenPacket open) {
            SpiritLeap.onMenuOpened(open);
         } else if (event.getPacket() instanceof ClientboundPlayerPositionPacket) {
            SpiritLeap.clear();
         }
      }

      @EventHandler
      private void onSent(PacketSentEvent event) {
         if (event.getPacket() instanceof ServerboundContainerClosePacket close && SpiritLeap.leaping && close.getContainerId() == SpiritLeap.lastWindowId) {
            Logger.info("leap gave up, cause=menu-closed container=" + close.getContainerId());
            SpiritLeap.clear();
         }
      }

      @EventHandler
      private void onTick(ClientTickEvent event) {
         SpiritLeap.ticks++;
         if (SpiritLeap.busy()) {
            SpiritLeap.expecting();
            if (SpiritLeap.leaping && SpiritLeap.ticks - SpiritLeap.leapingSinceTick > 20) {
               LeapTarget target = SpiritLeap.pending;
               Logger.info(
                  "leap gave up, cause=menu-incomplete slots=" + SpiritLeap.seenCount() + " ticks=20 target=" + (target == null ? "none" : target.describe())
               );
               SpiritLeap.clear();
               SpiritLeap.closeIfHidden();
               if (target != null) {
                  Chat.warn("Couldn't leap: the leap menu didn't finish loading.");
               }
            }
         }
      }

      @EventHandler
      private void onContents(ContainerContentsEvent event) {
         AbstractContainerMenu menu = event.menu();
         if (SpiritLeap.leaping && menu.containerId == SpiritLeap.lastWindowId) {
            int container = SpiritLeap.containerSlots(menu);
            synchronized (SpiritLeap.SLOTS_SEEN) {
               for (int slot = 0; slot < container && slot < menu.slots.size(); slot++) {
                  if (!menu.getSlot(slot).getItem().isEmpty()) {
                     SpiritLeap.SLOTS_SEEN.set(slot);
                  }
               }
            }

            if (!SpiritLeap.pick(menu) && SpiritLeap.seenCount() >= container) {
               SpiritLeap.giveUp();
            }
         }
      }

      @EventHandler
      private void onSlot(ContainerSlotEvent event) {
         AbstractContainerMenu menu = event.menu();
         if (SpiritLeap.leaping && menu.containerId == SpiritLeap.lastWindowId) {
            int container = SpiritLeap.containerSlots(menu);
            if (event.slot() < container) {
               int seen;
               synchronized (SpiritLeap.SLOTS_SEEN) {
                  SpiritLeap.SLOTS_SEEN.set(event.slot());
                  seen = SpiritLeap.SLOTS_SEEN.cardinality();
               }

               if (seen >= container) {
                  if (!SpiritLeap.pick(menu)) {
                     SpiritLeap.giveUp();
                  }
               }
            }
         }
      }

      @EventHandler
      private void onChat(ChatPacketEvent event) {
         if (event.isFromServer() && SpiritLeap.expectingGui) {
            String message = ChatFormatting.stripFormatting(event.getMessage());
            if (message != null && message.trim().startsWith("This ability is on cooldown for") && Hotbar.has("Leap")) {
               Logger.info("leap gave up, cause=ability-refused");
               SpiritLeap.expectingGui = false;
               SpiritLeap.pending = null;
            }
         }
      }

      @EventHandler
      private void onScreen(ScreenEvent event) {
         if (SpiritLeap.hideMenu && SpiritLeap.busy() && event.getScreen() != null) {
            if (LocationUtils.isCurrentArea(Island.DUNGEON) && LocationUtils.isFloor(7) && LocationUtils.inDungeonBoss()) {
               event.cancel();
               SpiritLeap.menuHidden = true;
            }
         }
      }

      @EventHandler
      private void onWorld(WorldEvent event) {
         SpiritLeap.clear();
      }
   }
}
