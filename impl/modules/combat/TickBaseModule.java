package com.notmeower.client.impl.modules.combat;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.HandleKeybindsEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.utils.Setbacks;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.Stasis;
import com.notmeower.client.impl.utils.TickBlink;
import com.notmeower.client.impl.utils.TickBlink$Move;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

public class TickBaseModule extends Module {
   public static TickBaseModule I;
   private static final int FREEZE_SLACK = 2;
   private static final double MARGIN = 0.15;
   private static final double MIN_CLOSING = 0.05;
   private static final long TICK_MS = 50L;
   private static final long GIVE_UP_PAUSE_MS = 500L;
   private static final long WATCH_MS = 1000L;
   private final KeybindSetting dashKey = this.register(
      new KeybindSetting("Dash Key", -1).describe("Press to jump forward a split second of running all at once.")
   );
   private final NumberSetting maxTicks = this.register(
      new NumberSetting("Max Ticks", 4.0, 1.0, 10.0, 1.0, "t").describe("How far one jump can carry you. Bigger jumps cover more ground and stand out more.")
   );
   private final BooleanSetting combat = this.register(
      new BooleanSetting("In Combat", false).describe("Also jumps on its own the moment a jump would put the player you are fighting in reach.")
   );
   private final NumberSetting range = this.register(
      new NumberSetting("Range", 5.0, 3.0, 8.0, 0.05, "b").describe("How far away the player you are fighting can be for a jump to start.")
   );
   private boolean freezing;
   private int frozenFor;
   private int freezeBudget;
   private long freezeAgainAt;
   private static final int TARGET_HURT_SLACK = 2;
   private boolean borrowed;
   private int hurtAtFreeze;
   private int correctionsAtFreeze;
   private int dashWant;
   private boolean dashWasDown;
   private boolean testDashQueued;
   private boolean warnedBusy;
   private long watchUntilMs;
   private long jumpedAtMs;
   private int correctionsAtJump;
   private int watchedTicks;
   private String watchedMode = "";
   private static int kept;
   private static int pulledBack;
   private static int jumps;
   private static int freezes;
   private static int lastSpent;
   private static final String BORROWER = "Tick Base";

   public TickBaseModule() {
      super("Tick Base", "Jumps you forward a few ticks of running all at once", Category.COMBAT, -1);
      I = this;
      this.tag("bed wars", "sky wars", "dash");
      this.range.visibleWhen(this.combat::get).revealedBy(this.combat);
   }

   @Override
   protected void onEnable() {
      this.warnedBusy = false;
      this.dashWasDown = false;
   }

   @Override
   protected void onDisable() {
      this.giveUp("the module was turned off");
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.freezing = false;
      this.frozenFor = 0;
      this.dashWant = 0;
      this.borrowed = false;
   }

   @EventHandler
   private void onKeybinds(HandleKeybindsEvent event) {
      this.watchLastJump();
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null && minecraft.screen == null) {
         if (!this.borrowed || TickBlink.enabled() && "Tick Base".equals(TickBlink.borrower())) {
            if (!this.freezing || self.hurtTime <= this.hurtAtFreeze && Setbacks.corrections == this.correctionsAtFreeze) {
               boolean pressed = this.testDashQueued;
               this.testDashQueued = false;
               if (this.dashKey.isBound()) {
                  boolean down = this.dashKey.isDown(minecraft);
                  pressed |= down && !this.dashWasDown;
                  this.dashWasDown = down;
               }

               if (this.dashWant > 0) {
                  this.runDash(self);
               } else if (pressed && !this.freezing) {
                  this.startDash(self);
               } else {
                  if (this.combat.get()) {
                     this.runCombat(self);
                  } else {
                     this.giveUp(null);
                  }
               }
            } else {
               this.giveUp(self.hurtTime > this.hurtAtFreeze ? "took a hit mid-freeze" : "the server moved us mid-freeze");
               this.freezeAgainAt = System.currentTimeMillis() + 500L;
            }
         } else {
            this.borrowed = false;
            this.giveUp("the engine was reset");
         }
      } else {
         this.giveUp(!this.freezing && this.dashWant <= 0 ? null : "a screen opened");
         this.dashWasDown = false;
      }
   }

   private void runDash(LocalPlayer self) {
      if (engineBusy()) {
         this.giveUp("the tick engine went to another module mid-dash");
      } else {
         int charge = TickBlink.charge();
         if (charge >= this.dashWant && TickBlink.cooldownLeft() <= 0L && spendable()) {
            int want = this.dashWant;
            this.dashWant = 0;
            this.jump(self, want, 0, "Dash", "dash");
         } else {
            if (!this.freezing || !Stasis.frozen() || ++this.frozenFor > this.freezeBudget) {
               this.giveUp("the dash ran out of time at charge " + charge + " of " + this.dashWant);
               this.freezeAgainAt = System.currentTimeMillis() + 500L;
            }
         }
      }
   }

   private void startDash(LocalPlayer self) {
      if (engineBusy()) {
         if (!this.warnedBusy) {
            this.warnedBusy = true;
            Chat.warn("Tick Base is waiting for Blink or a route to finish.");
         }
      } else {
         int want = (int)this.maxTicks.get();
         long cooldown = TickBlink.cooldownLeft();
         if (TickBlink.charge() >= want && cooldown <= 0L && spendable()) {
            this.jump(self, want, 0, "Dash", "dash");
         } else if (!Stasis.frozen() && System.currentTimeMillis() >= this.freezeAgainAt && self.hurtTime <= 0) {
            if (this.arm()) {
               this.dashWant = want;
               this.beginFreeze(self, want - TickBlink.charge() + (int)Math.ceil(cooldown / 50.0));
            }
         }
      }
   }

   private void runCombat(LocalPlayer self) {
      MeleeAura aura = fightingAura();
      LivingEntity target = aura == null ? null : aura.target();
      if (target == null || !target.isAlive()) {
         this.giveUp(this.freezing ? "no target" : null);
      } else if (engineBusy()) {
         this.giveUp(this.freezing ? "the tick engine went to another module" : null);
      } else {
         Vec3 eye = SilentAim.sentEye(self);
         double box = MeleeAura.distanceToBox(target, eye);
         double gap = box - aura.attackReach();
         if (gap <= 0.0) {
            this.giveUp(this.freezing ? "in reach" : null);
         } else if (box > this.range.get()) {
            this.giveUp(this.freezing ? "out of range" : null);
         } else {
            double closing = closingPerTick(self, target);
            int needed = closing < 0.05 ? Integer.MAX_VALUE : (int)Math.ceil((gap + 0.15) / closing);
            int cap = (int)this.maxTicks.get();
            if (needed > cap) {
               this.giveUp(this.freezing ? "too far for " + cap + " ticks" : null);
            } else {
               boolean clickReady = aura.clickDueWithin(50L) && target.hurtTime <= 2;
               int charge = TickBlink.charge();
               long cooldown = TickBlink.cooldownLeft();
               if (charge >= needed && cooldown <= 0L && clickReady && spendable()) {
                  this.jump(
                     self,
                     needed,
                     this.gapFroze(),
                     "Combat",
                     "target=" + target.getName().getString() + String.format(Locale.ROOT, ", gap=%.2fb, closing=%.3fb/t", gap, closing)
                  );
               } else if (cooldown <= 0L || this.freezing) {
                  if (!this.freezing) {
                     if (!Stasis.frozen() && System.currentTimeMillis() >= this.freezeAgainAt) {
                        if (self.hurtTime <= 0) {
                           if (this.arm()) {
                              this.beginFreeze(self, needed - charge);
                           }
                        }
                     }
                  } else {
                     if (!Stasis.frozen() || ++this.frozenFor > this.freezeBudget) {
                        this.giveUp("the freeze ran out at charge " + charge + " of " + needed);
                        this.freezeAgainAt = System.currentTimeMillis() + 500L;
                     }
                  }
               }
            }
         }
      }
   }

   private int gapFroze() {
      return this.freezing ? this.frozenFor : 0;
   }

   private void jump(LocalPlayer self, int ticks, int froze, String how, String detail) {
      if (froze == 0) {
         froze = this.gapFroze();
      }

      this.unfreeze(null);
      int spent = TickBlink.replay(moves(self, ticks));
      this.endBorrow("the jump was spent");
      if (spent > 0) {
         jumps++;
         lastSpent = spent;
         this.jumpedAtMs = System.currentTimeMillis();
         this.watchUntilMs = this.jumpedAtMs + 1000L;
         this.correctionsAtJump = Setbacks.corrections;
         this.watchedTicks = spent;
         this.watchedMode = how + (froze > 0 ? ", froze " + froze + "t" : "");
      }

      Logger.info(String.format(Locale.ROOT, "tick base jumped ticks=%d of %d wanted (%s), froze=%dt, %s", spent, ticks, how, froze, detail));
   }

   private static boolean engineBusy() {
      return TickBlink.npcMode() || TickBlink.funding() || TickBlink.borrowed() && !"Tick Base".equals(TickBlink.borrower());
   }

   private static boolean spendable() {
      return !engineBusy();
   }

   private boolean arm() {
      if (TickBlink.enabled() && !TickBlink.borrowed()) {
         return !engineBusy();
      } else if (!TickBlink.borrow("Tick Base")) {
         return false;
      } else {
         this.borrowed = true;
         return true;
      }
   }

   private void beginFreeze(LocalPlayer self, int needed) {
      this.freezing = true;
      freezes++;
      this.frozenFor = 0;
      this.hurtAtFreeze = self.hurtTime;
      this.correctionsAtFreeze = Setbacks.corrections;
      this.freezeBudget = Math.max(1, needed) + 2;
      Stasis.hold(this.freezeBudget + 1);
   }

   private static List<TickBlink$Move> moves(LocalPlayer self, int ticks) {
      Input held = self.input.keyPresses;
      boolean steering = held.forward() || held.backward() || held.left() || held.right();
      Input input = steering
         ? new Input(held.forward(), held.backward(), held.left(), held.right(), false, held.shift(), held.forward() || held.sprint())
         : new Input(true, false, false, false, false, false, true);
      List<TickBlink$Move> moves = new ArrayList(ticks);

      for (int i = 0; i < ticks; i++) {
         moves.add(new TickBlink$Move(self.getYRot(), self.getXRot(), input));
      }

      return moves;
   }

   private static double closingPerTick(LocalPlayer self, LivingEntity target) {
      double tx = target.getX() - self.getX();
      double tz = target.getZ() - self.getZ();
      double toTarget = Math.hypot(tx, tz);
      if (toTarget < 1.0E-4) {
         return 0.0;
      } else {
         Vec3 motion = self.getDeltaMovement();
         double hx = motion.x;
         double hz = motion.z;
         double speed = Math.hypot(hx, hz);
         if (speed < 0.05) {
            double yaw = Math.toRadians(self.getYRot());
            hx = -Math.sin(yaw);
            hz = Math.cos(yaw);
            speed = 1.0;
         }

         double cos = (hx * tx + hz * tz) / (speed * toTarget);
         return cos <= 0.0 ? 0.0 : TickBlink.perTickTravel() * cos;
      }
   }

   private void watchLastJump() {
      if (this.watchUntilMs != 0L) {
         long now = System.currentTimeMillis();
         if (Setbacks.corrections != this.correctionsAtJump) {
            pulledBack++;
            Logger.warn(
               String.format(
                  Locale.ROOT,
                  "tick base jump pulled back by the server %dms after, %.2fb, ticks=%d (%s); kept %d, pulled back %d",
                  now - this.jumpedAtMs,
                  Setbacks.lastDist,
                  this.watchedTicks,
                  this.watchedMode,
                  kept,
                  pulledBack
               )
            );
            this.watchUntilMs = 0L;
         } else if (now >= this.watchUntilMs) {
            kept++;
            Logger.info("tick base jump kept, ticks=" + this.watchedTicks + " (" + this.watchedMode + "); kept " + kept + ", pulled back " + pulledBack);
            this.watchUntilMs = 0L;
         }
      }
   }

   private void giveUp(String why) {
      this.unfreeze(why);
      this.dashWant = 0;
      this.endBorrow(why);
   }

   private void unfreeze(String why) {
      if (this.freezing) {
         if (Stasis.frozen()) {
            Stasis.release();
         }

         if (why != null) {
            Logger.info("tick base let go of the freeze after " + this.frozenFor + "t: " + why + ", charge=" + TickBlink.charge());
         }

         this.freezing = false;
         this.frozenFor = 0;
      }
   }

   private void endBorrow(String why) {
      if (this.borrowed) {
         this.borrowed = false;
         TickBlink.handBack("Tick Base", why == null ? "let the bank go" : why);
      }
   }

   private static MeleeAura fightingAura() {
      if (PvpAuraModule.I != null && PvpAuraModule.I.target() != null) {
         return PvpAuraModule.I;
      } else {
         return SkyblockAuraModule.I != null && SkyblockAuraModule.I.target() != null ? SkyblockAuraModule.I : null;
      }
   }

   public static boolean freezingNow() {
      return I != null && I.freezing;
   }

   public static int jumps() {
      return jumps;
   }

   public static int freezes() {
      return freezes;
   }

   public static int lastSpent() {
      return lastSpent;
   }

   public void testDash() {
      this.testDashQueued = true;
   }

   public void testCombat(boolean on) {
      this.combat.set(on);
   }

   public void testRange(double blocks) {
      this.range.set(blocks);
   }

   public void testMaxTicks(int ticks) {
      this.maxTicks.set(ticks);
   }
}
