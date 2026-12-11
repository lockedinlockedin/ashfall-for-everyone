package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.modules.HudPlate;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.impl.events.HandleKeybindsEvent;
import com.notmeower.client.impl.events.PostProcessingEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.utils.BlinkChain;
import com.notmeower.client.impl.utils.PacketBlink;
import com.notmeower.client.impl.utils.TickBlink;
import com.notmeower.client.impl.utils.TickBlink$PongPacing;
import com.notmeower.client.impl.utils.TickBlinkDebug;
import com.notmeower.client.render.bindings.SkijaRenderer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public class TickBlinkModule extends HudElementModule {
   public static TickBlinkModule I;
   private final ModeSetting blinkMode = this.register(
      new ModeSetting("Blink Mode", "Blink 1", "Blink 1", "Blink 2", "Blink 1 Npc")
         .describe("Three ways to charge and use the dash. Npc holds your run and sends it when you let go of the key.")
   );
   private final NumberSetting depth = this.register(
      new NumberSetting("Blink Ticks", 20.0, 1.0, 26.0, 1.0, "t").describe("How much charge builds up while you stand still. More charge, longer dash.")
   );
   private final NumberSetting settle = this.register(
      new NumberSetting("Settle Ticks", 10.0, 0.0, 26.0, 1.0, "t").describe("How long to wait after a big charge before you can dash.")
   );
   private final NumberSetting packetCap = this.register(
      new NumberSetting("Packet Charge Limit", 10.0, 5.0, 13.0, 1.0, "t").describe("Caps how much charge Blink 2 can build up.")
   );
   private final BooleanSetting autoCharge = this.register(
      new BooleanSetting("Auto Charge", true).describe("Builds up charge whenever you stand still, with no key to hold.")
   );
   private final KeybindSetting blinkKey = this.register(
      new KeybindSetting("Blink", -1).describe("Spends the charge and dashes. In Npc, hold it to run and let go to arrive.")
   );
   private final KeybindSetting chargeKey = this.register(
      new KeybindSetting("Charge Toggle", -1).describe("Starts and stops charging by hand. In Npc, starts the run and sends it.")
   );
   private final BooleanSetting npcAtLimit = this.register(
      new BooleanSetting("Let Go At Limit", true).describe("In Npc, arrives on its own once your run is as long as the charge can carry.")
   );
   private final BooleanSetting rotationDesync = this.register(
      new BooleanSetting("Rotation Desync", false).describe("Lets you look around while you charge. Off, looking around drops the charge.")
   );
   private final BooleanSetting useRealInput = this.register(
      new BooleanSetting("Use Real Input", true).describe("Dashes the way you're walking instead of always straight forward.")
   );
   private final BooleanSetting forceSprint = this.register(
      new BooleanSetting("Force Sprint", true).describe("Dashes at sprint speed even from standing still. You keep sprinting after while you hold forward.")
   );
   private final NumberSetting cooldown = this.register(
      new NumberSetting("Blink Cooldown", 500.0, 0.0, 10000.0, 50.0, "ms").describe("How long to wait after a dash before another one is allowed.")
   );
   private final BooleanSetting flushBeforeInteractions = this.register(
      new BooleanSetting("Flush Before Interactions", false).describe("Spends the charge before you click something, so the click happens where you are.")
   );
   private final BooleanSetting autoStop = this.register(
      new BooleanSetting("Auto Stop", true).describe("Stops charging after a dash. With Auto Charge on, it starts again right away.")
   );
   private final NumberSetting maxBlocks = this.register(
      new NumberSetting("Max Blocks", 0.0, 0.0, 24.0, 0.5, "b").describe("Caps how far one dash may carry you. Zero is no cap.")
   );
   private final BooleanSetting groundOnly = this.register(new BooleanSetting("Ground Only", false).describe("Only dashes while you are on the ground."));
   private final NumberSetting chainBursts = this.register(
      new NumberSetting("Chain Bursts", 1.0, 1.0, 4.0, 1.0, "").describe("How many dashes in a row one press gives you.")
   );
   private final NumberSetting chainGap = this.register(
      new NumberSetting("Chain Gap", 1500.0, 0.0, 5000.0, 50.0, "ms").describe("How long to wait between those dashes.")
   );
   private final BooleanSetting chainRecharge = this.register(new BooleanSetting("Chain Recharge", true).describe("Refills between the dashes of a chain."));
   private static final int STARVATION_MS = 3000;
   private final BooleanSetting showHud = this.register(
      new BooleanSetting("Show HUD", true).describe("Shows how much charge you have, as one number on screen.")
   );
   private final HudPlate plate = new HudPlate(this, -649848291);
   private final BooleanSetting messages = this.register(
      new BooleanSetting("Chat Messages", true).describe("Says in chat how many ticks each dash used and how many are left.")
   );
   private boolean manualCharging;
   private boolean npcHold;
   private int blinkCapOverride;
   private TickBlink$PongPacing pacingOverride = TickBlink$PongPacing.AT_END;
   private int lastSlider = -1;
   private boolean blinkDown;
   private boolean chargeDown;
   private boolean wasBlinkTwo;
   private int keySettle = -1;
   private int keySettleFrom;
   private boolean keyReady;
   private static final int KEY_SETTLE_LIMIT = 40;
   private boolean npcTestHold;
   private boolean blinkTestPress;
   private boolean npcLettingGo;
   private boolean npcToggled;
   private boolean saidLent;
   private static final float NUMBER_SIZE = 16.0F;
   private static final float PAD_X = 9.0F;
   private static final float PAD_Y = 7.0F;
   private boolean debugWanted;

   public TickBlinkModule() {
      super("Blink", "Banks packets while you stand still, release on key or ring", Category.MOVEMENT, -1, 6, 120);
      I = this;
      this.chainGap.visibleWhen(() -> this.chainBursts.get() > 1.0);
      this.chainRecharge.visibleWhen(() -> this.chainBursts.get() > 1.0);

      for (Setting<?> setting : this.getSettings()) {
         if (setting != this.blinkMode
            && setting != this.packetCap
            && setting != this.blinkKey
            && setting != this.posX
            && setting != this.posY
            && setting != this.scale
            && setting != this.hideInMenus
            && setting != this.showHud
            && setting != this.messages
            && !this.plate.owns(setting)) {
            boolean shared = setting == this.depth || setting == this.cooldown || setting == this.chargeKey || setting == this.npcAtLimit;
            setting.visibleWhen(shared ? this::onTickBlink : this::blinkOne);
         }
      }

      this.packetCap.visibleWhen(this::blinkTwo);
      this.plate.restoreVisibility();
      this.chainGap.visibleWhen(() -> this.blinkOne() && this.chainBursts.get() > 1.0);
      this.chainRecharge.visibleWhen(() -> this.blinkOne() && this.chainBursts.get() > 1.0);
   }

   public boolean onTickBlink() {
      return !this.blinkTwo();
   }

   public boolean blinkOne() {
      return !this.blinkTwo() && !this.npcMode();
   }

   public boolean npcMode() {
      return "Blink 1 Npc".equals(this.blinkMode.get());
   }

   public boolean blinkTwo() {
      return "Blink 2".equals(this.blinkMode.get());
   }

   @Override
   protected void onEnable() {
      TickBlinkDebug.setEnabled(this.debugWanted);
      if (TickBlink.borrowed()) {
         this.lastSlider = -1;
      } else {
         this.lastSlider = (int)this.depth.get();
         TickBlink.setMaxCharge(this.lastSlider);
      }

      this.wasBlinkTwo = this.blinkTwo();
      if (this.wasBlinkTwo) {
         PacketBlink.hold(this);
      }
   }

   public void testCharge(boolean on) {
      this.manualCharging = on;
   }

   public void testAutoCharge(boolean on) {
      this.autoCharge.set(on);
   }

   public void testNpcHold(boolean on) {
      this.npcTestHold = on;
   }

   public void testBlinkPress() {
      this.blinkTestPress = true;
   }

   public void testBlinkMode(String mode) {
      this.blinkMode.setValue(mode);
   }

   public void testConfigure(double blocks, String pacingMode, int cooldownMs) {
      this.testConfigureBody(blocks, pacingMode, cooldownMs);
   }

   public void testConfigure(double blocks, String pacingMode, int cooldownMs, boolean coalesce) {
      this.testConfigureBody(blocks, pacingMode, cooldownMs);
   }

   public void testBlinkCap(int ticks) {
      this.blinkCapOverride = ticks;
      TickBlink.setBlinkCap(ticks);
   }

   public void testJoinGrace(int ticks) {
   }

   public void testDepth(int ticks) {
      this.depth.set(ticks);
      this.lastSlider = ticks;
      TickBlink.setMaxCharge(ticks);
   }

   private void testConfigureBody(double blocks, String pacingMode, int cooldownMs) {
      this.testJoinGrace(0);
      if (blocks >= 0.0) {
         this.maxBlocks.set(blocks);
      }

      if (pacingMode != null) {
         this.pacingOverride = switch (pacingMode) {
            case "Interleaved" -> TickBlink$PongPacing.INTERLEAVED;
            case "Drain" -> TickBlink$PongPacing.DRAIN;
            default -> TickBlink$PongPacing.AT_END;
         };
      }

      if (cooldownMs >= 0) {
         this.cooldown.set(cooldownMs);
      }
   }

   @Override
   protected void onDisable() {
      this.cancelKeySettle();
      this.npcHold = false;
      this.npcTestHold = false;
      this.npcLettingGo = false;
      this.npcToggled = false;
      PacketBlink.release(this);
      this.wasBlinkTwo = false;
      if (!TickBlink.borrowed()) {
         if (TickBlink.npcMode() && TickBlink.npcHolding()) {
            TickBlink.blinkNpc();
         }

         TickBlink.settle("the module was turned off");
         TickBlink.stop();
         TickBlink.reset("the module was turned off");
         TickBlink.setSettleTicks(10);
         TickBlink.setNpc(false);
      }

      BlinkChain.cancel();
      TickBlinkDebug.setEnabled(false);
      this.manualCharging = false;
      this.lastSlider = -1;
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      PacketBlink.setChargeLimit((int)this.packetCap.get());
      TickBlink.setBlinkMessages(this.messages.get());
      boolean two = this.blinkTwo();
      boolean lent = TickBlink.borrowed();
      if (two != this.wasBlinkTwo) {
         this.wasBlinkTwo = two;
         if (two) {
            if (!lent) {
               TickBlink.settle("Blink 2 took over");
               TickBlink.stop();
               TickBlink.reset("Blink 2 took over");
            }

            BlinkChain.cancel();
         } else {
            PacketBlink.release(this);
         }
      }

      if (two) {
         this.cancelKeySettle();
         if (TickBlink.enabled() && !TickBlink.funding() && !lent) {
            TickBlink.stop();
         }

         PacketBlink.hold(this);
      } else {
         boolean npc = this.npcMode();
         if (lent) {
            this.cancelKeySettle();
            boolean wanted = npc ? this.npcHold || this.npcLettingGo : this.autoCharge.get() || this.manualCharging;
            if (wanted && !this.saidLent) {
               this.saidLent = true;
               Logger.info("tick blink module left the engine to " + TickBlink.borrower() + ", its own charge waits for the hand-back");
            }
         } else {
            this.saidLent = false;
            TickBlink.setNpc(npc);
            if (npc) {
               this.cancelKeySettle();
            } else if (this.keySettle >= 0) {
               this.keySettleTick();
            }

            TickBlink.setRotationDesync(!npc && this.rotationDesync.get());
            TickBlink.setUseRealInput(this.useRealInput.get());
            TickBlink.setForceSprint(this.forceSprint.get());
            TickBlink.setSettleTicks((int)this.settle.get());
            TickBlink.setBlinkCap(this.blinkCapOverride);
            int wanted = (int)this.depth.get();
            if (wanted != this.lastSlider) {
               this.lastSlider = wanted;
               TickBlink.setMaxCharge(wanted);
            }

            TickBlink.setCooldownMs((int)this.cooldown.get());
            TickBlink.setHoldPongs(true);
            TickBlink.setMaxHeldPongs(Math.max(1, (int)this.depth.get()));
            TickBlink.setPongPacing(this.pacingOverride);
            TickBlink.setFlushBeforeInteractions(!npc && this.flushBeforeInteractions.get());
            TickBlink.setAutoStop(!npc && this.autoStop.get());
            TickBlink.setMessages(this.messages.get());
            TickBlink.setMaxBlocks(this.maxBlocks.get());
            TickBlink.setGroundOnly(this.groundOnly.get());
            TickBlink.setStarvationMs(3000);
            BlinkChain.onTick();
            boolean wantArmed = npc ? this.npcHold || this.npcLettingGo : this.autoCharge.get() || this.manualCharging;
            if (wantArmed && TickBlink.funding()) {
               Logger.info("tick blink took the charge back from funding, charge=" + TickBlink.charge());
               TickBlink.stop();
               TickBlink.reset("Blink took the charge back from funding");
            }

            if (!TickBlink.funding()) {
               if (wantArmed && !TickBlink.enabled()) {
                  TickBlink.start();
               } else if (!wantArmed && TickBlink.enabled()) {
                  TickBlink.stop();
               }
            }
         }
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.cancelKeySettle();
      this.npcHold = false;
      this.npcLettingGo = false;
      this.npcToggled = false;
   }

   @EventHandler
   private void onKeybinds(HandleKeybindsEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.screen == null) {
         if (this.keyReady) {
            this.cancelKeySettle();
            if (!this.blinkTwo()) {
               this.spendNow();
            }
         }

         if (!this.npcMode()) {
            this.blinkDown = this.edge(minecraft, this.blinkKey, this.blinkDown, this::blink);
            if (this.blinkTestPress) {
               this.blinkTestPress = false;
               this.blink();
            }

            if (this.blinkTwo()) {
               this.chargeDown = false;
            } else {
               this.chargeDown = this.edge(minecraft, this.chargeKey, this.chargeDown, this::toggleCharging);
               BlinkChain.fire();
            }
         } else {
            if (this.npcLettingGo) {
               this.npcFlush();
            }

            if (this.npcHold && this.npcAtLimit.get() && TickBlink.npcHeld() >= (int)this.depth.get() && !TickBlink.borrowed()) {
               this.npcLetGo();
            }

            boolean down = this.npcTestHold || this.blinkKey.isDown(minecraft);
            if (down && !this.blinkDown && !TickBlink.serverIsListening()) {
               this.say("Just joined. Blink is ready in a moment.");
               this.blinkDown = down;
            } else {
               if (down && !this.blinkDown) {
                  this.npcHold = true;
                  this.npcToggled = false;
                  if (!TickBlink.funding() && !TickBlink.borrowed()) {
                     TickBlink.start();
                  }
               } else if (!down && this.blinkDown) {
                  this.npcLetGo();
               }

               this.blinkDown = down;
               this.chargeDown = this.edge(minecraft, this.chargeKey, this.chargeDown, this::toggleNpcHold);
            }
         }
      } else {
         this.blinkDown = this.chargeDown = false;
         if (this.npcHold) {
            this.npcLetGo();
         }
      }
   }

   private void blink() {
      if (!TickBlink.serverIsListening()) {
         this.say("Just joined. Blink is ready in a moment.");
      } else if (this.blinkTwo()) {
         TickBlink.sayUsed(PacketBlink.blink(), PacketBlink.charge());
      } else if (TickBlink.borrowed()) {
         Logger.info("tick blink key ignored, the engine is borrowed by " + TickBlink.borrower());
      } else if (this.npcMode()) {
         this.npcLetGo();
      } else if (!this.startKeySettle()) {
         this.spendNow();
      }
   }

   private boolean startKeySettle() {
      if (this.keySettle >= 0) {
         return true;
      } else if (TickBlink.settled()) {
         return false;
      } else {
         this.keySettle = 0;
         this.keySettleFrom = TickBlink.charge();
         this.keyReady = false;
         return true;
      }
   }

   private void keySettleTick() {
      if (Minecraft.getInstance().screen != null) {
         this.cancelKeySettle();
      } else {
         int banked = TickBlink.charge();
         if (banked < this.keySettleFrom) {
            this.cancelKeySettle();
            this.say("Blink cancelled, press again.");
         } else if (TickBlink.settled()) {
            this.keyReady = true;
         } else {
            if (++this.keySettle > 40) {
               this.cancelKeySettle();
               this.say("Blink cancelled, press again.");
            }
         }
      }
   }

   private void cancelKeySettle() {
      this.keySettle = -1;
      this.keyReady = false;
   }

   private void spendNow() {
      int bursts = (int)this.chainBursts.get();
      if (bursts > 1) {
         int cap = this.blinkCapOverride;
         int perBurst = cap > 0 ? cap : (this.chainRecharge.get() ? (int)this.depth.get() : Math.max(1, (int)this.depth.get() / bursts));
         BlinkChain.start(bursts, perBurst, (int)this.chainGap.get(), this.chainRecharge.get());
         BlinkChain.fire();
      } else {
         TickBlink.releaseForward();
      }
   }

   private void toggleCharging() {
      this.manualCharging = !this.manualCharging;
      this.say(this.manualCharging ? "Charging." : "Charging paused.");
   }

   private void toggleNpcHold() {
      if (this.npcHold || TickBlink.npcHolding()) {
         this.npcToggled = false;
         this.npcLetGo();
      } else if (this.npcToggled) {
         this.npcToggled = false;
      } else {
         this.npcHold = true;
         this.npcToggled = true;
         if (!TickBlink.funding() && !TickBlink.borrowed()) {
            TickBlink.start();
         }
      }
   }

   private void npcLetGo() {
      this.npcHold = false;
      this.npcLettingGo = true;
      this.npcFlush();
   }

   private void npcFlush() {
      if (TickBlink.borrowed()) {
         this.npcLettingGo = false;
      } else {
         TickBlink.blinkNpc();
         if (!TickBlink.npcHolding()) {
            this.npcLettingGo = false;
            TickBlink.stop();
         }
      }
   }

   private boolean edge(Minecraft minecraft, KeybindSetting key, boolean wasDown, Runnable action) {
      boolean down = key.isDown(minecraft);
      if (down && !wasDown) {
         action.run();
      }

      return down;
   }

   @Override
   protected void drawLocal(float[] outSize) {
      if (this.showHud.get() && Minecraft.getInstance().player != null) {
         String count = String.valueOf(this.blinkTwo() ? PacketBlink.charge() : TickBlink.charge());
         float capHeight = SkijaRenderer.textCapHeight(16.0F);
         float width = SkijaRenderer.textWidthBold(count.length() > 2 ? count : "00", 16.0F) + 18.0F;
         float height = capHeight + 14.0F;
         outSize[0] = width;
         outSize[1] = height;
         this.plate.draw(width, height);
         float baseline = (height + capHeight) * 0.5F;
         SkijaRenderer.textBold(
            count, (width - SkijaRenderer.textWidthBold(count, 16.0F)) * 0.5F, baseline + SkijaRenderer.textAscent(16.0F), 16.0F, Theme.TEXT
         );
      } else {
         outSize[0] = 0.0F;
         outSize[1] = 0.0F;
      }
   }

   @EventHandler
   private void onPostProcessing(PostProcessingEvent event) {
      this.plate.onPostProcessing(event);
   }

   private void say(String message) {
      if (this.messages.get()) {
         Chat.send(message);
      }
   }

   public String toggleDebug() {
      boolean wanted = !TickBlinkDebug.on();
      this.debugWanted = wanted;
      TickBlinkDebug.setEnabled(wanted);
      return wanted ? "debug log on" : "debug log off";
   }

   public List<String> dumpDebug(int lines) {
      return TickBlinkDebug.recent(lines);
   }
}
