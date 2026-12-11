package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.ServerTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.utils.KeyState;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public class StormBowModule extends Module {
   public static final String DEBUG = "stormbow";
   private static final String STORM_START = "[BOSS] Storm: Pathetic Maxor, just like expected.";
   private static final String STORM_END = "[BOSS] Storm: I should have known that I stood no chance.";
   private static final double TICK = 0.05;
   private static final double WALK_X = 88.5;
   private static final double WALK_Z = 74.5;
   private static final double WALK_RADIUS_SQ = 2.25;
   private static final double FLOOR_MIN_Y = 168.0;
   private static final double FLOOR_MAX_Y = 170.0;
   private static final int WALK_TICKS = 14;
   private static final double BACK_MIN_X = 53.5;
   private static final double BACK_MAX_X = 59.5;
   private static final double BAND_MIN_Z = 63.5;
   private static final double BAND_MAX_Z = 69.5;
   private static final double CROUCH_X = 36.5;
   private static final long BACK_HOLD_MS = 500L;
   private static final long CROUCH_HOLD_MS = 1000L;
   private static final long RELEASE_VISIBLE_MS = 800L;
   public static StormBowModule I;
   private final BooleanSetting autoRelease = this.register(
      new BooleanSetting("Auto Release", false).describe("Lets the arrow go on its own at the time below.")
   );
   private final NumberSetting releaseTime = this.register(
      new NumberSetting("Release Time", 34.25, 20.0, 45.0, 0.05, "s")
         .describe("Seconds into the fight the shot is due. With Auto Release off, a sound plays instead.")
   );
   private final BooleanSetting autoWalk = this.register(new BooleanSetting("Auto Walk", false).describe("Walks you into position before the shot."));
   private final NumberSetting walkStartTime = this.register(
      new NumberSetting("Walk Start Time", 30.0, 20.0, 45.0, 0.05, "s").describe("How far into the fight the walk begins, in seconds.")
   );
   private final StringSetting bow = this.register(
      new StringSetting("Held Bow", "Last Breath").describe("The bow it waits for you to hold. Part of the name is enough.")
   );
   private final StringSetting swapTo = this.register(new StringSetting("Swap to", "Terminator").describe("What to hold once the shot has gone."));
   private volatile int serverTicks;
   private volatile boolean running;
   private volatile boolean releaseFired;
   private volatile int releaseCountdown = -1;
   private volatile boolean pendingNotify;
   private volatile boolean walkForwardStarted;
   private volatile boolean walkForwardDone;
   private volatile boolean walkBackStarted;
   private volatile boolean crouchHeld;
   private volatile boolean crouchReleased;
   private boolean walkAbandoned;
   private volatile int walkTicksRemaining;
   private long crouchStartTime;
   private volatile long releaseVisibleUntil;
   private boolean scheduleSwap;
   private int swapTickDelay;
   private boolean ownsUse;
   private boolean ownsCrouchToggle;
   private ItemStack terminatorStack;
   private boolean terminatorHeld;

   public StormBowModule() {
      super("Storm Bow", "Times your M7 bow shots", Category.DUNGEONS, -1);
      I = this;
      this.walkStartTime.visibleWhen(this.autoWalk::get).revealedBy(this.autoWalk);
   }

   public double currentTime() {
      return this.serverTicks * 0.05;
   }

   public boolean isRunning() {
      return this.running;
   }

   public boolean shouldShowRelease() {
      return System.currentTimeMillis() <= this.releaseVisibleUntil;
   }

   @Override
   protected void onEnable() {
      this.reset();
   }

   @Override
   protected void onDisable() {
      this.reset();
   }

   @EventHandler
   private void onWorld(WorldEvent$Load event) {
      this.reset();
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundSystemChatPacket chat) {
         String message = ChatFormatting.stripFormatting(chat.content().getString());
         if (message != null) {
            if (message.contains("[BOSS] Storm: Pathetic Maxor, just like expected.")) {
               this.startClock();
               Minecraft.getInstance().execute(() -> {
                  this.resetWalk();
                  Debug.chat("stormbow", "storm started");
               });
            }

            if (message.contains("[BOSS] Storm: I should have known that I stood no chance.")) {
               this.running = false;
               Minecraft.getInstance().execute(this::resetWalk);
            }
         }
      }
   }

   @EventHandler
   private void onServerTick(ServerTickEvent event) {
      if (event.getId() != 0 && this.running) {
         this.serverTicks++;
         if (!this.releaseFired && this.currentTime() >= this.releaseTime.get()) {
            this.releaseFired = true;
            this.releaseVisibleUntil = System.currentTimeMillis() + 800L;
            if (this.autoRelease.get()) {
               this.releaseCountdown = 0;
            } else {
               this.pendingNotify = true;
            }

            Debug.log("stormbow", "release mark at " + this.currentTime() + "s");
         }
      }
   }

   private void startWalkWhenDue(Minecraft minecraft, LocalPlayer self) {
      if (this.autoWalk.get() && !this.walkForwardStarted && this.running && self != null && !(this.currentTime() < this.walkStartTime.get())) {
         Vec3 at = self.position();
         double dx = at.x - 88.5;
         double dz = at.z - 74.5;
         if (dx * dx + dz * dz <= 2.25 && onFloor(at)) {
            this.walkForwardStarted = true;
            this.walkTicksRemaining = 14;
            minecraft.options.keyUp.setDown(true);
         }
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null) {
         if (this.pendingNotify) {
            this.pendingNotify = false;
            if (self != null) {
               self.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0F, 1.0F);
            }
         }

         if (this.releaseCountdown >= 0) {
            if (this.releaseCountdown == 0) {
               this.releaseCountdown = -1;
               this.releaseBow(minecraft, self);
            } else {
               this.releaseCountdown--;
            }
         }

         this.tickSwap(minecraft);
         this.startWalkWhenDue(minecraft, self);
         this.tickAutoWalk(minecraft, self);
      }
   }

   private void releaseBow(Minecraft minecraft, LocalPlayer self) {
      if (self != null && minecraft.getConnection() != null) {
         if (!holding(self, this.bow.get().trim())) {
            Debug.log("stormbow", "not holding \"" + this.bow.get().trim() + "\", left the shot alone");
         } else {
            self.releaseUsingItem();
            minecraft.getConnection().send(new ServerboundPlayerActionPacket(Action.RELEASE_USE_ITEM, BlockPos.ZERO, Direction.DOWN));
            self.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0F, 1.5F);
            this.scheduleSwap = true;
            this.swapTickDelay = 2;
            Debug.chat("stormbow", "released at " + this.currentTime() + "s");
         }
      }
   }

   private void tickSwap(Minecraft minecraft) {
      if (this.scheduleSwap) {
         if (this.swapTickDelay == 2) {
            minecraft.options.keyUse.setDown(false);
         } else if (this.swapTickDelay == 1) {
            minecraft.options.keyUse.setDown(true);
            this.ownsUse = true;
         }

         if (this.swapTickDelay > 0) {
            this.swapTickDelay--;
         } else {
            String wanted = this.swapTo.get().trim();
            LocalPlayer self = minecraft.player;
            if (self != null && !wanted.isEmpty()) {
               Integer slot = slotOf(self, wanted);
               if (slot != null && self.getInventory().getSelectedSlot() != slot) {
                  self.getInventory().setSelectedSlot(slot);
                  if (minecraft.gameMode != null) {
                     ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem();
                  }
               }
            }

            this.scheduleSwap = false;
            this.releaseUse(minecraft);
         }
      }
   }

   private static boolean holding(LocalPlayer self, String name) {
      if (SilentSwap.isSilent()) {
         return false;
      } else {
         ItemStack held = self.getMainHandItem();
         if (held.isEmpty()) {
            return false;
         } else {
            return name.isEmpty() ? true : held.getHoverName().getString().toLowerCase(Locale.ROOT).contains(name.toLowerCase(Locale.ROOT));
         }
      }
   }

   private static Integer slotOf(LocalPlayer self, String name) {
      String wanted = name.toLowerCase(Locale.ROOT);

      for (int slot = 0; slot < 9; slot++) {
         ItemStack stack = self.getInventory().getItem(slot);
         if (!stack.isEmpty() && stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(wanted)) {
            return slot;
         }
      }

      return null;
   }

   private void tickAutoWalk(Minecraft minecraft, LocalPlayer self) {
      if (this.autoWalk.get() && this.walkForwardStarted && !this.walkAbandoned) {
         if (!this.walkForwardDone) {
            if (this.walkTicksRemaining > 0) {
               minecraft.options.keyUp.setDown(true);
               this.walkTicksRemaining--;
            } else {
               KeyState.restore(minecraft, minecraft.options.keyUp, false);
               this.walkForwardDone = true;
            }
         } else if (self != null) {
            Vec3 at = self.position();
            long crouchElapsed = this.crouchStartTime > 0L ? System.currentTimeMillis() - this.crouchStartTime : 0L;
            if (this.walkBackStarted && !this.crouchReleased && crouchElapsed < 500L) {
               minecraft.options.keyDown.setDown(true);
            }

            if (this.crouchHeld && !this.crouchReleased && (!(Boolean)minecraft.options.toggleCrouch().get() || !minecraft.options.keyShift.isDown())) {
               minecraft.options.keyShift.setDown(true);
               this.ownsCrouchToggle = this.ownsCrouchToggle | (Boolean)minecraft.options.toggleCrouch().get();
            }

            if (!this.walkBackStarted) {
               if (at.x >= 53.5 && at.x <= 59.5 && inBand(at) && onFloor(at)) {
                  this.walkBackStarted = true;
                  minecraft.options.keyDown.setDown(true);
               }
            } else if (this.crouchHeld) {
               if (!this.crouchReleased) {
                  long elapsed = System.currentTimeMillis() - this.crouchStartTime;
                  if (elapsed >= 500L) {
                     KeyState.restore(minecraft, minecraft.options.keyDown, false);
                  }

                  if (elapsed >= 1000L) {
                     this.releaseCrouch(minecraft);
                     this.crouchReleased = true;
                  }
               }
            } else if (inBand(at) && !(at.y < 168.0)) {
               if (at.x <= 36.5) {
                  this.crouchHeld = true;
                  this.crouchStartTime = System.currentTimeMillis();
                  if (!(Boolean)minecraft.options.toggleCrouch().get() || !minecraft.options.keyShift.isDown()) {
                     minecraft.options.keyShift.setDown(true);
                     this.ownsCrouchToggle = this.ownsCrouchToggle | (Boolean)minecraft.options.toggleCrouch().get();
                  }
               }
            } else {
               KeyState.restore(minecraft, minecraft.options.keyDown, false);
               this.walkAbandoned = true;
               Debug.log("stormbow", "left the lane on the way back; the walk stops");
            }
         }
      }
   }

   public static boolean refiresTerminator(Minecraft minecraft) {
      StormBowModule module = I;
      LocalPlayer self = minecraft.player;
      if (module != null && module.isEnabled() && self != null && minecraft.options.keyUse.isDown()) {
         ItemStack held = self.getMainHandItem();
         if (held != module.terminatorStack) {
            module.terminatorStack = held;
            module.terminatorHeld = !held.isEmpty() && held.getHoverName().getString().toLowerCase(Locale.ROOT).contains("terminator");
         }

         return module.terminatorHeld;
      } else {
         return false;
      }
   }

   private static boolean onFloor(Vec3 at) {
      return at.y >= 168.0 && at.y <= 170.0;
   }

   private static boolean inBand(Vec3 at) {
      return at.z >= 63.5 && at.z <= 69.5;
   }

   private void startClock() {
      this.serverTicks = 0;
      this.running = true;
      this.releaseFired = false;
      this.releaseCountdown = -1;
      this.pendingNotify = false;
      this.releaseVisibleUntil = 0L;
   }

   private void reset() {
      this.releaseUse(Minecraft.getInstance());
      this.serverTicks = 0;
      this.running = false;
      this.releaseFired = false;
      this.releaseCountdown = -1;
      this.pendingNotify = false;
      this.releaseVisibleUntil = 0L;
      this.scheduleSwap = false;
      this.swapTickDelay = 0;
      this.resetWalk();
   }

   private void resetWalk() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft != null && minecraft.options != null) {
         if (this.walkForwardStarted) {
            KeyState.restore(minecraft, minecraft.options.keyUp, false);
         }

         if (this.walkBackStarted) {
            KeyState.restore(minecraft, minecraft.options.keyDown, false);
         }

         if (this.crouchHeld) {
            this.releaseCrouch(minecraft);
         }
      }

      this.walkForwardStarted = false;
      this.walkForwardDone = false;
      this.walkBackStarted = false;
      this.crouchHeld = false;
      this.crouchReleased = false;
      this.walkAbandoned = false;
      this.walkTicksRemaining = 0;
      this.crouchStartTime = 0L;
      this.ownsCrouchToggle = false;
   }

   private void releaseCrouch(Minecraft minecraft) {
      if ((Boolean)minecraft.options.toggleCrouch().get()) {
         if (this.ownsCrouchToggle && minecraft.options.keyShift.isDown()) {
            minecraft.options.keyShift.setDown(true);
         }

         this.ownsCrouchToggle = false;
      } else {
         KeyState.restore(minecraft, minecraft.options.keyShift, false);
      }
   }

   private void releaseUse(Minecraft minecraft) {
      if (this.ownsUse && minecraft != null && minecraft.options != null) {
         KeyState.restore(minecraft, minecraft.options.keyUse, false);
      }

      this.ownsUse = false;
   }

   void forceTicks(int ticks) {
      this.serverTicks = ticks;
   }

   boolean releaseFired() {
      return this.releaseFired;
   }

   int releaseCountdown() {
      return this.releaseCountdown;
   }

   public boolean walkStarted() {
      return this.walkForwardStarted;
   }

   void feedChat(String line) {
      if (line.contains("[BOSS] Storm: Pathetic Maxor, just like expected.")) {
         this.startClock();
         this.resetWalk();
      }

      if (line.contains("[BOSS] Storm: I should have known that I stood no chance.")) {
         this.running = false;
      }
   }

   void tickClock() {
      if (this.running) {
         this.serverTicks++;
      }
   }
}
