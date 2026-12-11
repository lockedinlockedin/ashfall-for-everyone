package com.notmeower.client.autoroute.steps;

import com.notmeower.client.autoroute.api.ActionStep;
import com.notmeower.client.autoroute.api.StepContext;
import com.notmeower.client.autoroute.api.StepResult;
import com.notmeower.client.autoroute.route.RouteWatch;
import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.SwapTicket;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.TickTasks;
import com.notmeower.client.impl.utils.TickTasks$Task;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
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
public final class UseItemAction extends ActionStep {
   private static final String BAT_ITEM = "Hyperion";
   private static final String BAT_FALLBACK = "Spirit Sceptre";
   private final String item;
   private final List<Aim> aims;
   private final BlockPos landing;
   private boolean fired;
   private boolean done;
   private boolean awaitingLanding;
   private int landedSeen;
   private static final int SETTLE_TICKS = 4;
   private final List<TickTasks$Task> scheduled = new ArrayList();
   private final SwapTicket swaps = new SwapTicket();
   private int used;
   private boolean broken;

   public UseItemAction(String item, List<Aim> aims) {
      this(item, aims, null);
   }

   public UseItemAction(String item, List<Aim> aims, BlockPos landing) {
      this.item = item;
      this.aims = List.copyOf(aims);
      this.landing = landing;
   }

   public BlockPos landing() {
      return this.landing;
   }

   public String item() {
      return this.item;
   }

   public List<Aim> aims() {
      return this.aims;
   }

   public static boolean teleports(String item) {
      String lower = item.toLowerCase(Locale.ROOT);
      return lower.contains("aspect of the void") || lower.contains("aspect of the end") || lower.contains("etherwarp conduit");
   }

   @Override
   public boolean movesPlayer() {
      return teleports(this.item);
   }

   @Override
   protected StepResult execute(StepContext context) {
      if (this.done) {
         return StepResult.DONE;
      } else if (this.awaitingLanding) {
         if (EtherwarpHandler.landings() <= this.landedSeen) {
            return StepResult.PENDING;
         } else {
            this.awaitingLanding = false;
            this.done = true;
            EtherwarpHandler.startingFrom(null);
            if (this.landing != null) {
               EtherwarpHandler.startingFrom(new Vec3(this.landing.getX() + 0.5, this.landing.getY(), this.landing.getZ() + 0.5));
            }

            return StepResult.DONE;
         }
      } else if (this.broken) {
         RouteWatch.note(
            "ABORTED — "
               + this.describe()
               + " lost a use after "
               + this.used
               + " of "
               + this.aims.size()
               + " had gone out; the rest were not sent out of order"
         );
         return StepResult.ABORT;
      } else {
         if (this.fired) {
            if (!this.swaps.dropped()) {
               return StepResult.PENDING;
            }

            if (this.used > 0) {
               this.broken = true;
               return this.execute(context);
            }

            RouteWatch.note("RETRIED — the hotbar swap for " + this.describe() + " was never served, so it was asked for again");
            this.release();
         }

         LocalPlayer self = Minecraft.getInstance().player;
         if (self == null) {
            return StepResult.ABORT;
         } else if (teleports(this.item) && !ready()) {
            return StepResult.PENDING;
         } else {
            String wanted = this.item.equalsIgnoreCase("Hyperion") && !Hotbar.has(this.item) ? "Spirit Sceptre" : this.item;
            if (Hotbar.slotOf(wanted) == null) {
               Chat.warnOnce("Auto Route: no \"" + wanted + "\" in your hotbar, so a ring was skipped.");
               RouteWatch.note("ABORTED — no hotbar item matching \"" + wanted + "\"");
               return StepResult.ABORT;
            } else {
               this.fired = true;
               this.landedSeen = EtherwarpHandler.landings();
               if (EtherwarpHandler.zeroTick && this.aims.size() > 1) {
                  Integer slot = Hotbar.slotOf(wanted);
                  if (slot == null) {
                     return StepResult.ABORT;
                  } else {
                     this.swaps.request(slot, "use " + wanted, () -> {
                        for (int indexx = 0; indexx < this.aims.size(); indexx++) {
                           if (indexx > 0 && Minecraft.getInstance().getConnection() != null) {
                              Minecraft.getInstance().getConnection().send(ServerboundClientTickEndPacket.INSTANCE);
                           }

                           this.use((Aim)this.aims.get(indexx), indexx == 0, indexx == this.aims.size() - 1);
                        }
                     });
                     return StepResult.PENDING;
                  }
               } else {
                  for (int index = 0; index < this.aims.size(); index++) {
                     Aim aim = (Aim)this.aims.get(index);
                     boolean first = index == 0;
                     boolean last = index == this.aims.size() - 1;
                     if (first) {
                        this.fire(wanted, aim, true, last);
                     } else {
                        this.scheduled.add(TickTasks.scheduleServer(index, () -> this.fire(wanted, aim, false, last)));
                     }
                  }

                  return StepResult.PENDING;
               }
            }
         }
      }
   }

   private static boolean ready() {
      if (EtherwarpHandler.shifted()) {
         EtherwarpHandler.standUpNow();
         return false;
      } else {
         return EtherwarpHandler.sinceLanding() >= 4 && EtherwarpHandler.sinceStanding() >= 4;
      }
   }

   private void fire(String wanted, Aim aim, boolean first, boolean last) {
      if (Minecraft.getInstance().player != null) {
         if (!this.swaps.request(Hotbar.slotOf(wanted), "use " + wanted, () -> this.use(aim, first, last))) {
            this.broken = true;
         }
      }
   }

   private void use(Aim aim, boolean first, boolean last) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.gameMode != null && minecraft.level != null) {
         MultiPlayerGameModeAccessor gameMode = (MultiPlayerGameModeAccessor)minecraft.gameMode;
         if (first) {
            gameMode.ashfall$syncCarriedItem();
         }

         float yaw = RotationUtils.continuous(minecraft.player, aim.yaw());
         float pitch = aim.pitch();
         gameMode.ashfall$startPrediction(minecraft.level, sequence -> new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, sequence, yaw, pitch));
         SilentAim.told(minecraft.player, yaw, pitch);
         this.used++;
         Debug.log("autoroute", String.format(Locale.ROOT, "used \"%s\" facing %.1f %.1f", this.item, yaw, pitch));
         if (last) {
            if (teleports(this.item)) {
               this.awaitingLanding = true;
            } else {
               this.done = true;
            }
         }
      }
   }

   @Override
   public void abort() {
      super.abort();
      this.release();
   }

   @Override
   public void reset() {
      super.reset();
      this.release();
   }

   private void release() {
      for (TickTasks$Task task : this.scheduled) {
         task.cancel();
      }

      this.scheduled.clear();
      this.swaps.forget();
      this.fired = false;
      this.done = false;
      this.awaitingLanding = false;
      this.used = 0;
      this.broken = false;
   }

   @Override
   public String describe() {
      return "use " + this.item + (this.aims.size() > 1 ? " x" + this.aims.size() : "") + (this.landing == null ? "" : " -> " + this.landing.toShortString());
   }
}
