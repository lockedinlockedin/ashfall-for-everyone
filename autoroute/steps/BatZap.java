package com.notmeower.client.autoroute.steps;

import com.notmeower.client.autoroute.Bats;
import com.notmeower.client.autoroute.api.ActionStep;
import com.notmeower.client.autoroute.api.StepContext;
import com.notmeower.client.autoroute.api.StepResult;
import com.notmeower.client.autoroute.route.RouteWatch;
import com.notmeower.client.autoroute.warp.SwapTicket;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;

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
public final class BatZap extends ActionStep {
   private static final String ITEM = "Hyperion";
   private static final String FALLBACK = "Spirit Sceptre";
   private static final float PITCH = 90.0F;
   private boolean fired;
   private boolean done;
   private int waited;
   private static final int NO_BAT_TICKS = 200;
   private final SwapTicket swaps = new SwapTicket();

   @Override
   protected long defaultTimeoutMs() {
      return 0L;
   }

   @Override
   public boolean endsWhenSteppedOff() {
      return true;
   }

   @Override
   protected StepResult execute(StepContext context) {
      if (this.done) {
         return StepResult.DONE;
      } else {
         if (this.fired) {
            if (!this.swaps.dropped()) {
               return StepResult.PENDING;
            }

            RouteWatch.note("RETRIED — the hotbar swap for the bat ring was never served, so it was asked for again");
            this.fired = false;
         }

         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         if (self == null || minecraft.level == null) {
            return StepResult.ABORT;
         } else if (!Bats.near(minecraft.level, self)) {
            if (++this.waited == 200) {
               String message = "no bat within 10 blocks after 10s — the bat ring is still waiting, and the steps after it will not run until one turns up. Step off the ring to abandon it.";
               Chat.warn("Auto Route: the bat ring is still waiting for a bat. Step off the ring to skip it.");
               RouteWatch.note("NO BAT — " + message);
            }

            return StepResult.PENDING;
         } else {
            this.waited = 0;
            String wanted = Hotbar.has("Hyperion") ? "Hyperion" : "Spirit Sceptre";
            Integer slot = Hotbar.slotOf(wanted);
            if (slot == null) {
               String message = "no \"Hyperion\" or \"Spirit Sceptre\" on the hotbar, so the bat ring was aborted";
               Chat.warnOnce("Auto Route: the bat ring needs a Hyperion or Spirit Sceptre in your hotbar.");
               RouteWatch.note("ABORTED — " + message);
               return StepResult.ABORT;
            } else {
               this.fired = true;
               float[] aim = new float[]{SilentAim.sentYaw(self), 90.0F};
               if (!wanted.equals("Hyperion")) {
                  Entity bat = Bats.nearest(minecraft.level, self);
                  if (bat != null) {
                     aim = RotationUtils.look(SilentAim.sentEye(self), bat.getBoundingBox().getCenter());
                  }
               }

               float[] shot = aim;
               this.swaps.request(slot, "bat " + wanted, () -> this.zap(wanted, shot[0], shot[1]));
               return StepResult.PENDING;
            }
         }
      }
   }

   private void zap(String wanted, float wantYaw, float pitch) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.gameMode != null && minecraft.level != null) {
         float yaw = RotationUtils.continuous(minecraft.player, wantYaw);
         MultiPlayerGameModeAccessor gameMode = (MultiPlayerGameModeAccessor)minecraft.gameMode;
         gameMode.ashfall$syncCarriedItem();
         gameMode.ashfall$startPrediction(minecraft.level, sequence -> new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, sequence, yaw, pitch));
         SilentAim.told(minecraft.player, yaw, pitch);
         Debug.log("autoroute", String.format(Locale.ROOT, "bat ring used \"%s\" at %.1f/%.1f", wanted, yaw, pitch));
         this.done = true;
      }
   }

   @Override
   public void abort() {
      super.abort();
      this.restart();
   }

   @Override
   public void reset() {
      super.reset();
      this.restart();
   }

   private void restart() {
      this.swaps.forget();
      this.waited = 0;
      this.fired = false;
      this.done = false;
   }

   @Override
   public String describe() {
      return "bat";
   }
}
