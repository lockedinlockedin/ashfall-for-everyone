package com.notmeower.client.autoroute.steps;

import com.notmeower.client.autoroute.Chains;
import com.notmeower.client.autoroute.api.ActionStep;
import com.notmeower.client.autoroute.api.StepContext;
import com.notmeower.client.autoroute.api.StepResult;
import com.notmeower.client.autoroute.route.RouteWatch;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.SwapTicket;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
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
public abstract class BreakAction extends ActionStep {
   private static final double RANGE = 6.0;
   private static final double EYE_HEIGHT = 1.62;
   private final List<BlockPos> positions;
   private static final int SETTLE_TIMEOUT_TICKS = 40;
   private static final boolean WAIT_FOR_BLOCKS = true;
   private static final Set<BlockPos> STUBBORN = ConcurrentHashMap.newKeySet();
   private static volatile long REFUSED_AT;
   private static final long REFUSAL_WINDOW_MS = 1500L;
   private boolean fired;
   private boolean done;
   private List<BlockPos> queue;
   private final SwapTicket swaps = new SwapTicket();
   private final List<BlockPos> struck = new ArrayList();
   private int settling;
   private long startedSettlingAt;

   public static void forgetStubborn() {
      STUBBORN.clear();
   }

   public static void refused() {
      REFUSED_AT = System.currentTimeMillis();
   }

   protected BreakAction(List<BlockPos> positions) {
      this.positions = List.copyOf(positions);
   }

   public List<BlockPos> positions() {
      return this.positions;
   }

   protected abstract String item();

   protected abstract void strike(Minecraft var1, LocalPlayer var2, BlockPos var3, Direction var4);

   protected boolean waitsForStruck() {
      return true;
   }

   protected boolean splitBurst() {
      return false;
   }

   private static boolean isAir(BlockPos pos) {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft.level != null && minecraft.level.getBlockState(pos).isAir();
   }

   private static Vec3 sentEyePosition(LocalPlayer self) {
      AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
      return new Vec3(sent.ashfall$lastSentX(), sent.ashfall$lastSentY() + 1.62, sent.ashfall$lastSentZ());
   }

   private static boolean reachable(BlockPos pos, Vec3 eye) {
      return !isAir(pos) && eye.distanceTo(Vec3.atLowerCornerOf(pos)) <= 6.0 && HitVectors.hitVector(pos, eye) != null;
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

            RouteWatch.note("RETRIED — the hotbar swap for " + this.describe() + " was never served, so it was asked for again");
            this.fired = false;
         }

         LocalPlayer self = Minecraft.getInstance().player;
         if (self == null) {
            return StepResult.ABORT;
         } else {
            Vec3 eyePos = sentEyePosition(self);
            if (this.queue == null) {
               this.queue = new ArrayList();
               int blocked = 0;

               for (BlockPos pos : this.positions) {
                  if (reachable(pos, eyePos)) {
                     this.queue.add(pos);
                  } else {
                     if (!isAir(pos)) {
                        blocked++;
                     }

                     boolean gone = isAir(pos);
                     String why = gone
                        ? "already gone"
                        : (
                           eyePos.distanceTo(Vec3.atLowerCornerOf(pos)) > 6.0
                              ? String.format("%.1f blocks away, limit is %.0f", eyePos.distanceTo(Vec3.atLowerCornerOf(pos)), 6.0)
                              : "nothing can see it from here"
                        );
                     String message = this.describe() + " skipped " + pos.toShortString() + " — " + why;
                     Debug.log("autoroute", message);
                     if (!gone) {
                        RouteWatch.note("SKIPPED — " + message);
                     }
                  }
               }

               this.queue.sort(Comparator.comparingDouble(posx -> eyePos.distanceTo(Vec3.atLowerCornerOf(posx))));
               if (this.queue.isEmpty() && blocked > 0) {
                  String message = this.describe()
                     + " broke nothing — "
                     + blocked
                     + " target(s) were out of reach or had no line from here. Check where the step is standing.";
                  Chat.warn("Auto Route: a ring couldn't reach the blocks it breaks from where it is. Check where the ring is.");
                  RouteWatch.note("SKIPPED — " + message);
               }
            }

            while (!this.queue.isEmpty() && !reachable((BlockPos)this.queue.get(0), eyePos)) {
               this.queue.remove(0);
            }

            if (this.queue.isEmpty()) {
               return this.settle();
            } else {
               BlockPos target = (BlockPos)this.queue.get(0);
               Integer slot = Hotbar.slotOf(this.item());
               if (slot == null) {
                  String message = "no \"" + this.item() + "\" on your hotbar, so " + this.describe() + " was skipped";
                  Chat.warnOnce("Auto Route: no \"" + this.item() + "\" in your hotbar, so a ring skipped breaking its blocks.");
                  RouteWatch.note("SKIPPED — " + message);
                  this.done = true;
                  return StepResult.DONE;
               } else {
                  this.fired = true;
                  this.swaps
                     .request(
                        slot,
                        this.describe(),
                        () -> {
                           Minecraft minecraft = Minecraft.getInstance();
                           LocalPlayer player = minecraft.player;
                           List<BlockPos> batch = this.splitBurst() && EtherwarpHandler.zeroTick && Chains.breakSplit
                              ? new ArrayList(this.queue).subList(0, Math.min(this.queue.size(), EtherwarpHandler.safeWidth()))
                              : List.of(target);

                           for (int index = 0; index < batch.size(); index++) {
                              BlockPos block = (BlockPos)batch.get(index);
                              if (index > 0 && minecraft.getConnection() != null) {
                                 minecraft.getConnection().send(ServerboundClientTickEndPacket.INSTANCE);
                              }

                              if (player != null && minecraft.gameMode != null && minecraft.level != null) {
                                 this.swing(minecraft, player, block);
                              }

                              this.queue.remove(block);
                              this.struck.add(block);
                           }

                           this.fired = false;
                        }
                     );
                  return StepResult.PENDING;
               }
            }
         }
      }
   }

   private StepResult settle() {
      if (!this.waitsForStruck()) {
         this.struck.clear();
         this.done = true;
         return StepResult.DONE;
      } else {
         if (this.startedSettlingAt == 0L) {
            this.startedSettlingAt = System.currentTimeMillis();
         }

         this.struck.removeIf(BreakAction::isAir);
         this.struck.removeIf(STUBBORN::contains);
         if (this.struck.isEmpty()) {
            this.done = true;
            return StepResult.DONE;
         } else if (this.startedSettlingAt > 0L && REFUSED_AT >= this.startedSettlingAt && System.currentTimeMillis() - REFUSED_AT <= 1500L) {
            STUBBORN.addAll(this.struck);
            RouteWatch.note(
               "REFUSED — "
                  + this.describe()
                  + " was told \"a mystical force prevents you from digging that block\", so the wait for "
                  + this.struck.size()
                  + " block(s) ended early and they will not be waited on again"
            );
            this.struck.clear();
            this.done = true;
            return StepResult.DONE;
         } else if (++this.settling < 40) {
            return StepResult.PENDING;
         } else {
            STUBBORN.addAll(this.struck);
            RouteWatch.note(
               "STILL THERE — "
                  + this.describe()
                  + " struck "
                  + this.struck.size()
                  + " block(s) that were still solid 40 ticks later, the first at "
                  + ((BlockPos)this.struck.get(0)).toShortString()
                  + ". A teleport aimed through one of them will stop the chain, so this is what to look at when the next hop says it cannot be reached"
            );
            this.done = true;
            return StepResult.DONE;
         }
      }
   }

   private void swing(Minecraft minecraft, LocalPlayer self, BlockPos target) {
      ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem();
      BlockHitResult hit = HitVectors.hitVector(target, null);
      if (hit == null) {
         Debug.log("autoroute", "no line to " + target.toShortString() + ", not hitting it");
      } else {
         this.strike(minecraft, self, target, hit.getDirection());
         Debug.log("autoroute", this.describe() + " hit " + target.toShortString());
      }
   }

   @Override
   public void reset() {
      super.reset();
      this.restart();
   }

   @Override
   public void abort() {
      super.abort();
      this.restart();
   }

   private void restart() {
      this.swaps.forget();
      this.fired = false;
      this.done = false;
      this.queue = null;
      this.struck.clear();
      this.settling = 0;
      this.startedSettlingAt = 0L;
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
   public static final class Boom extends BreakAction {
      private static final String ITEM = "TNT";

      public Boom(List<BlockPos> positions) {
         super(positions);
      }

      @Override
      protected String item() {
         return "TNT";
      }

      @Override
      protected void strike(Minecraft minecraft, LocalPlayer self, BlockPos target, Direction face) {
         minecraft.gameMode.startDestroyBlock(target, face);
         self.swing(InteractionHand.MAIN_HAND);
      }

      @Override
      protected boolean waitsForStruck() {
         return false;
      }

      @Override
      public String describe() {
         return "boom " + this.positions().size();
      }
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
   public static final class Destroy extends BreakAction {
      public static final String ITEM = "Dungeonbreaker";
      private static final String ITEM_SPACED = "Dungeon Breaker";

      public Destroy(List<BlockPos> positions) {
         super(positions);
      }

      @Override
      protected String item() {
         String wanted = Chains.destroyItem != null && !Chains.destroyItem.isBlank() ? Chains.destroyItem : "Dungeonbreaker";
         return Hotbar.slotOf(wanted) == null && Hotbar.slotOf("Dungeon Breaker") != null ? "Dungeon Breaker" : wanted;
      }

      @Override
      protected void strike(Minecraft minecraft, LocalPlayer self, BlockPos target, Direction face) {
         ((MultiPlayerGameModeAccessor)minecraft.gameMode)
            .ashfall$startPrediction(minecraft.level, sequence -> new ServerboundPlayerActionPacket(Action.START_DESTROY_BLOCK, target, face, sequence));
         if (self.connection != null) {
            self.connection.send(new ServerboundSwingPacket(InteractionHand.MAIN_HAND));
         }
      }

      @Override
      protected boolean splitBurst() {
         return true;
      }

      @Override
      public String describe() {
         return "destroy " + this.positions().size();
      }
   }
}
