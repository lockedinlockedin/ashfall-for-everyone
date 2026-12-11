package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.modules.dungeons.MasteryTrial.Spot;
import com.notmeower.client.impl.modules.dungeons.MasteryTrial.Stage;
import com.notmeower.client.impl.utils.ArrowAim;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map$Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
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
final class MasteryTrial {
   private static final String DEBUG = "mastery";
   private static final int FULL_DRAW = 20;
   private static final float MAX_TURN = 60.0F;
   private static final float TURN_FACTOR = 0.85F;
   private static final int SHOT_BLIND = 20;
   private static final int REDRAW_GAP = 2;
   private static final long YELLOW_TICKS = 60L;
   private static final int SWEEP_TICKS = 40;
   private static final int SWEEP_HEIGHT = 6;
   private static final double RANGE = 40.0;
   private static final int MAX_SPOTS = 256;
   private static final double STILL = 0.01;
   private final Map<BlockPos, Spot> spots = new HashMap();
   private Map<Block, Stage> wool;
   private long lastSweep = Long.MIN_VALUE;
   private long redrawAt = Long.MIN_VALUE;
   private long yellowLasts = 60L;
   private BlockPos aimingAt;
   private float sentYaw;
   private float sentPitch;
   private boolean sentValid;
   private float yawRemainder;
   private float pitchRemainder;
   private static volatile boolean holding;

   void reset(Minecraft minecraft, Object owner) {
      this.spots.clear();
      this.yellowLasts = 60L;
      this.aimingAt = null;
      this.sentValid = false;
      this.yawRemainder = 0.0F;
      this.pitchRemainder = 0.0F;
      standDown(minecraft, owner);
   }

   void tick(Minecraft minecraft, LocalPlayer self, ClientLevel level, Object owner, double preshootMs) {
      long now = level.getGameTime();
      this.watch(level, self, now);
      if (now >= this.lastSweep + 40L) {
         this.lastSweep = now;
         this.sweep(level, self, now);
      }

      Integer slot = bowSlot(self);
      if (slot == null) {
         Debug.state("mastery", "bow", "no bow in the hotbar");
         standDown(minecraft, owner);
      } else {
         Debug.state("mastery", "bow", "bow in slot " + slot);
         Inventory inventory = self.getInventory();
         if (inventory.getSelectedSlot() != slot) {
            standDown(minecraft, owner);
            inventory.setSelectedSlot(slot);
         } else {
            Spot target = this.pick(now);
            if (target == null) {
               this.aimingAt = null;
               this.sentValid = false;
               letGo(self, owner);
               hold(minecraft);
            } else {
               this.aimingAt = target.pos;
               Vec3 from = ArrowAim.launchPoint(self);
               Vec3 to = centre(target.pos);
               double[] shot = ArrowAim.solve(from, to, 3.0);
               if (shot == null) {
                  Debug.state("mastery", "reach", "cannot reach " + target.pos.toShortString());
                  hold(minecraft);
               } else {
                  float wantYaw = RotationUtils.look(from, to)[0];
                  float wantPitch = (float)shot[0];
                  boolean settled = this.sentValid
                     && RotationUtils.angleBetween(this.sentYaw, this.sentPitch, wantYaw, wantPitch) <= tolerance(from.distanceTo(to));
                  boolean drawing = !self.isUsingItem() && now >= this.redrawAt;
                  boolean holdForDraw = drawing && this.sentValid;
                  if (holdForDraw ? SilentAim.set(this.sentYaw, this.sentPitch, owner) : this.aim(self, owner, wantYaw, wantPitch)) {
                     boolean charged = self.isUsingItem() && self.getTicksUsingItem() >= 20;
                     if (settled && charged && still(self) && this.worthLoosing(target, now, shot[1], preshootMs)) {
                        holding = false;
                        minecraft.options.keyUse.setDown(false);
                        minecraft.gameMode.releaseUsingItem(self);
                        target.shotAt = now;
                        this.redrawAt = now + 2L;
                        Debug.log(
                           "mastery",
                           "loosing at "
                              + target.pos.toShortString()
                              + " ("
                              + target.stage
                              + " for "
                              + (now - target.since)
                              + "t"
                              + (target.stage == Stage.YELLOW ? ", turns in " + (target.since + this.yellowLasts - now) + "t" : "")
                              + "), flight "
                              + Math.round(shot[1])
                              + "t, range "
                              + String.format("%.1f", from.distanceTo(to))
                        );
                     } else {
                        if (holdForDraw) {
                           this.draw(minecraft, self);
                        }

                        if (self.isUsingItem()) {
                           hold(minecraft);
                        } else if (minecraft.options.keyUse.isDown()) {
                           minecraft.options.keyUse.setDown(false);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void watch(ClientLevel level, LocalPlayer self, long now) {
      double drop = 2304.0;
      Iterator<Map$Entry<BlockPos, Spot>> iterator = this.spots.entrySet().iterator();

      while (iterator.hasNext()) {
         Spot spot = (Spot)((Map$Entry)iterator.next()).getValue();
         if (self.position().distanceToSqr(centre(spot.pos)) > drop) {
            iterator.remove();
         } else {
            Stage stage = this.stageOf(level.getBlockState(spot.pos).getBlock());
            if (stage != spot.stage) {
               if (spot.stage == Stage.YELLOW && stage == Stage.RED && spot.yellowFromGreen) {
                  this.yellowLasts = now - spot.since;
                  Debug.log("mastery", "yellow lasts " + this.yellowLasts + "t");
               }

               spot.yellowFromGreen = spot.stage == Stage.GREEN && stage == Stage.YELLOW;
               spot.stage = stage;
               spot.since = now;
            }
         }
      }
   }

   private void sweep(ClientLevel level, LocalPlayer self, long now) {
      int reach = (int)Math.ceil(40.0);
      BlockPos from = self.blockPosition();
      MutableBlockPos cursor = new MutableBlockPos();

      for (int dx = -reach; dx <= reach; dx++) {
         for (int dz = -reach; dz <= reach; dz++) {
            for (int dy = -6; dy <= 6; dy++) {
               cursor.set(from.getX() + dx, from.getY() + dy, from.getZ() + dz);
               Stage stage = this.stageOf(level.getBlockState(cursor).getBlock());
               if (stage != null && !this.spots.containsKey(cursor)) {
                  if (stage == Stage.OTHER) {
                     Debug.state(
                        "mastery", "unmapped", "wool the trial does not know: " + BuiltInRegistries.BLOCK.getKey(level.getBlockState(cursor).getBlock())
                     );
                  } else {
                     if (this.spots.size() >= 256) {
                        return;
                     }

                     BlockPos pos = cursor.immutable();
                     this.spots.put(pos, new Spot(pos, stage, now));
                  }
               }
            }
         }
      }

      Debug.state("mastery", "spots", this.spots.size() + " pillars known");
   }

   private boolean worthLoosing(Spot target, long now, double flight, double preshootMs) {
      if (target.stage == Stage.RED) {
         return true;
      } else {
         return target.stage != Stage.YELLOW ? false : now + flight + preshootMs / 50.0 >= target.since + this.yellowLasts;
      }
   }

   private Spot pick(long now) {
      Spot best = null;
      int bestRank = Integer.MAX_VALUE;

      for (Spot spot : this.spots.values()) {
         if (spot.stage != null && spot.stage != Stage.GREEN && spot.stage != Stage.OTHER && now >= spot.shotAt + 20L) {
            int rank = spot.stage == Stage.RED ? 0 : 1;
            if (rank <= bestRank) {
               if (rank < bestRank) {
                  best = spot;
                  bestRank = rank;
               } else if (spot.pos.equals(this.aimingAt)) {
                  best = spot;
               } else if (!best.pos.equals(this.aimingAt)) {
                  boolean better = rank == 0 ? spot.since > best.since : spot.since < best.since;
                  if (better) {
                     best = spot;
                  }
               }
            }
         }
      }

      return best;
   }

   private boolean aim(LocalPlayer self, Object owner, float wantYaw, float wantPitch) {
      float fromYaw = this.sentValid ? this.sentYaw : self.getYRot();
      float fromPitch = this.sentValid ? this.sentPitch : self.getXRot();
      float jitter = 0.85F + (float)Math.random() * 0.3F;
      float factor = 0.85F * jitter;
      float yawDelta = RotationUtils.wrapDegrees(wantYaw - fromYaw) * factor;
      float pitchDelta = (wantPitch - fromPitch) * factor;
      yawDelta = Math.clamp(yawDelta, -60.0F, 60.0F);
      pitchDelta = Math.clamp(pitchDelta, -36.0F, 36.0F);
      float gcd = RotationUtils.gcd();
      if (gcd > 0.0F) {
         float accumulatedYaw = yawDelta + this.yawRemainder;
         float accumulatedPitch = pitchDelta + this.pitchRemainder;
         yawDelta = Math.round(accumulatedYaw / gcd) * gcd;
         pitchDelta = Math.round(accumulatedPitch / gcd) * gcd;
         this.yawRemainder = accumulatedYaw - yawDelta;
         this.pitchRemainder = accumulatedPitch - pitchDelta;
      }

      float yaw = fromYaw + yawDelta;
      float pitch = Math.clamp(fromPitch + pitchDelta, -90.0F, 90.0F);
      if (!SilentAim.set(yaw, pitch, owner)) {
         return false;
      } else {
         this.sentYaw = yaw;
         this.sentPitch = pitch;
         this.sentValid = true;
         return true;
      }
   }

   private void draw(Minecraft minecraft, LocalPlayer self) {
      float realYaw = self.getYRot();
      float realPitch = self.getXRot();
      RotationUtils.face(self, this.sentYaw, this.sentPitch);
      float wireYaw = self.getYRot();
      float wirePitch = self.getXRot();
      minecraft.gameMode.useItem(self, InteractionHand.MAIN_HAND);
      self.setYRot(realYaw);
      self.setXRot(realPitch);
      SilentAim.told(self, wireYaw, wirePitch);
   }

   static boolean holdingDraw() {
      return holding;
   }

   private static void hold(Minecraft minecraft) {
      holding = true;
      if (!minecraft.options.keyUse.isDown()) {
         minecraft.options.keyUse.setDown(true);
      }
   }

   private static void standDown(Minecraft minecraft, Object owner) {
      boolean ours = holding;
      holding = false;
      letGo(minecraft.player, owner);
      if (ours && minecraft.options.keyUse.isDown()) {
         minecraft.options.keyUse.setDown(false);
      }
   }

   private static void letGo(LocalPlayer self, Object owner) {
      if (SilentAim.heldBy(owner)) {
         SilentAim.release(owner);
         if (self != null) {
            float wanted = RotationUtils.continuous(self, self.getYRot());
            float shift = wanted - self.getYRot();
            if (shift != 0.0F) {
               self.setYRot(wanted);
               self.yRotO += shift;
            }
         }
      }
   }

   private static Integer bowSlot(LocalPlayer self) {
      for (int slot = 0; slot < 9; slot++) {
         ItemStack stack = self.getInventory().getItem(slot);
         if (stack.getItem() instanceof BowItem) {
            return slot;
         }
      }

      return null;
   }

   private static boolean still(LocalPlayer self) {
      Vec3 movement = self.getKnownMovement();
      return self.onGround() && movement.horizontalDistanceSqr() < 1.0E-4;
   }

   private static float tolerance(double distance) {
      return (float)Math.toDegrees(Math.atan2(0.35, Math.max(distance, 1.0)));
   }

   private static Vec3 centre(BlockPos pos) {
      return new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
   }

   private Stage stageOf(Block block) {
      if (this.wool == null) {
         this.wool = buildWool();
      }

      return (Stage)this.wool.get(block);
   }

   private static Map<Block, Stage> buildWool() {
      Map<Block, Stage> map = new IdentityHashMap();

      for (Block block : BuiltInRegistries.BLOCK) {
         String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
         if (name.endsWith("_wool")) {
            map.put(block, switch (name) {
               case "red_wool" -> Stage.RED;
               case "yellow_wool", "orange_wool" -> Stage.YELLOW;
               case "green_wool", "lime_wool" -> Stage.GREEN;
               default -> Stage.OTHER;
            });
         }
      }

      return map;
   }
}
