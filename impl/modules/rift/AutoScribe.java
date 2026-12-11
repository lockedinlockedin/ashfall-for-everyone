package com.notmeower.client.impl.modules.rift;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.BlockUpdateEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.MoveFix;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Iterator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class AutoScribe extends SubModule {
   private static final double NAME_SIDE = 0.6;
   private static final double NAME_ABOVE = 3.0;
   private static final long OURS_TICKS = 2400L;
   private static final double CLAIM_RANGE = 10.0;
   private static final double RIVAL_RANGE = 24.0;
   private static final double FAR_RANGE = 20.0;
   private static final double RANGE = 10.0;
   private static final int PREDICT_DWELL_TICKS = 2;
   private static final int PREDICT_TIMEOUT_TICKS = 30;
   private static final int PREDICT_TRIES = 3;
   private static final float MOVING_CONE = 45.0F;
   private static final double MIN_MOVING_DISTANCE = 2.0;
   private final NumberSetting speed = this.register(
      new NumberSetting("Rotation Speed", 80.0, 5.0, 100.0, 5.0, "%")
         .describe("How quickly your view turns from one coal block to the next. Higher is faster.")
   );
   private final Long2LongOpenHashMap predicted = new Long2LongOpenHashMap();
   private final Long2IntOpenHashMap tries = new Long2IntOpenHashMap();
   private final EasedAim aim = new EasedAim(this);
   private final LongOpenHashSet coal = new LongOpenHashSet();
   private final LongOpenHashSet setAside = new LongOpenHashSet();
   private BlockPos target;
   private boolean refusalLogged;
   private int refusedTicks;
   private Vec3 aimPoint;
   private int lookedTicks;
   private Entity ours;
   private Entity oursName;
   private Vec3 oursAt;
   private long oursHitAt = -4611686018427387904L;
   private boolean roundOn;

   public AutoScribe() {
      super("Auto Scribe", false);
      this.toggle()
         .describe(
            "When a Scribe starts turning the ground into coal blocks, turns your view to each one in turn so they become gold. Your camera does not move."
         );
   }

   @EventHandler
   private void onBlockUpdate(BlockUpdateEvent event) {
      boolean nowCoal = event.newState().is(Blocks.COAL_BLOCK);
      long pos = event.pos().asLong();
      if (!nowCoal) {
         this.coal.remove(pos);
         this.setAside.remove(pos);
         this.predicted.remove(pos);
         this.tries.remove(pos);
      } else if (!event.oldState().is(Blocks.COAL_BLOCK) && LocationUtils.isCurrentArea(Island.RIFT)) {
         if (this.ourCoal(event.pos())) {
            if (!this.roundOn) {
               this.roundOn = true;
               Logger.info("auto scribe: our scribe's coal is down, looking at it");
            }

            this.coal.add(pos);
         }
      }
   }

   private boolean ourCoal(BlockPos pos) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && this.oursAt != null) {
         if (minecraft.level.getGameTime() - this.oursHitAt > 2400L && this.coal.isEmpty()) {
            return false;
         } else {
            Vec3 centre = pos.getCenter();
            double mine = horizontal(centre, this.oursAt);
            if (mine > 10.0) {
               return false;
            } else {
               for (Entity other : minecraft.level.getEntities((Entity)null, new AABB(pos).inflate(24.0), AutoScribe::isScribeName)) {
                  if (other != this.ours
                     && other != this.oursName
                     && !(horizontal(other.position(), this.oursAt) < 1.5)
                     && horizontal(centre, other.position()) < mine) {
                     return false;
                  }
               }

               return true;
            }
         }
      } else {
         return false;
      }
   }

   private static double horizontal(Vec3 a, Vec3 b) {
      return Math.hypot(a.x - b.x, a.z - b.z);
   }

   private static boolean isScribeName(Entity entity) {
      return entity.getName().getString().contains("Scribe");
   }

   @EventHandler
   private void onSent(PacketSendEvent event) {
      if (event.getPacket() instanceof ServerboundAttackPacket attack) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null && LocationUtils.isCurrentArea(Island.RIFT)) {
            Entity hit = minecraft.level.getEntity(attack.entityId());
            if (hit != null) {
               Entity name = isScribeName(hit) ? hit : null;
               if (name == null) {
                  AABB body = hit.getBoundingBox();
                  AABB over = new AABB(body.minX - 0.6, body.minY, body.minZ - 0.6, body.maxX + 0.6, body.maxY + 3.0, body.maxZ + 0.6);
                  Iterator var8 = minecraft.level.getEntities(hit, over, AutoScribe::isScribeName).iterator();
                  if (var8.hasNext()) {
                     Entity stand = (Entity)var8.next();
                     name = stand;
                  }
               }

               if (name != null) {
                  if (hit != this.ours) {
                     Logger.info("auto scribe: hit a scribe, watching for its coal");
                  }

                  this.ours = hit;
                  this.oursName = name;
                  this.oursAt = hit.position();
                  this.oursHitAt = minecraft.level.getGameTime();
               }
            }
         }
      }
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null && LocationUtils.isCurrentArea(Island.RIFT)) {
         if (this.ours != null && !this.ours.isRemoved()) {
            this.oursAt = this.ours.position();
         }

         if (this.roundOn && !this.hasWork()) {
            this.roundOn = false;
            this.coal.clear();
            this.setAside.clear();
            Logger.info("auto scribe: coal done, the aura is free again");
         }

         if (this.coal.isEmpty()) {
            this.standDown();
         } else {
            LongIterator it = this.coal.iterator();

            while (it.hasNext()) {
               if (!minecraft.level.getBlockState(BlockPos.of(it.nextLong())).is(Blocks.COAL_BLOCK)) {
                  it.remove();
               }
            }

            AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
            Vec3 eye = SilentAim.sentEye(self);
            Vec3 motion = self.onGround() ? self.getDeltaMovement().multiply(1.0, 0.0, 1.0) : self.getDeltaMovement();
            Vec3 next = eye.add(motion);
            float wireYaw = sent.ashfall$lastSentYRot();
            float wirePitch = sent.ashfall$lastSentXRot();
            float walking = walkingYaw(minecraft, self);
            boolean fallback = this.target != null && !Float.isNaN(walking) && !preferred(next, this.target, walking);
            long now = minecraft.level.getGameTime();
            if (!this.predicted.isEmpty()) {
               this.predicted.long2LongEntrySet().removeIf(entry -> {
                  if (now - entry.getLongValue() <= 30L) {
                     return false;
                  } else {
                     long packed = entry.getLongKey();
                     int looks = this.tries.addTo(packed, 1) + 1;
                     if (looks >= 3) {
                        Logger.info("auto scribe: coal at " + BlockPos.of(packed).toShortString() + " still coal after " + looks + " looks, skipping");
                        this.setAside.add(packed);
                     } else {
                        Logger.info("auto scribe: looked-at coal at " + BlockPos.of(packed).toShortString() + " still coal after 30 ticks, looking again");
                     }

                     return true;
                  }
               });
            }

            if (fallback
               || this.target == null
               || !this.coal.contains(this.target.asLong())
               || this.setAside.contains(this.target.asLong())
               || this.predicted.containsKey(this.target.asLong())) {
               this.pick(minecraft, self, next, wireYaw, wirePitch, walking);
            }

            if (this.target == null) {
               this.standDown();
            } else {
               Vec3 end = eye.add(RotationUtils.dir(wireYaw, wirePitch).scale(10.0));
               BlockHitResult hit = minecraft.level.clip(new ClipContext(eye, end, Block.OUTLINE, Fluid.NONE, self));
               boolean onTarget = hit.getType() == Type.BLOCK && hit.getBlockPos().equals(this.target);
               if (onTarget && ++this.lookedTicks >= 2) {
                  this.predicted.put(this.target.asLong(), now);
                  this.pick(minecraft, self, next, wireYaw, wirePitch, walking);
                  if (this.target == null) {
                     this.standDown();
                     return;
                  }
               }

               float share = (float)(this.speed.get() / 100.0);
               Vec3 lead = eye.add(motion.scale(1.0 / share));
               if (!this.aim.step(lead, this.aimPoint, wireYaw, wirePitch, share)) {
                  if (++this.refusedTicks >= 5 && !this.refusalLogged) {
                     this.refusalLogged = true;
                     Logger.warn("auto scribe: aim held by " + SilentAim.holder() + ", cannot look at the coal");
                  }

                  this.standDown();
               } else {
                  this.refusedTicks = 0;
                  SilentAim.straightenWalk(this);
               }
            }
         }
      } else {
         this.standDown();
      }
   }

   private static float walkingYaw(Minecraft minecraft, LocalPlayer self) {
      float forward = MoveFix.impulse(minecraft.options.keyUp.isDown(), minecraft.options.keyDown.isDown());
      float strafe = MoveFix.impulse(minecraft.options.keyLeft.isDown(), minecraft.options.keyRight.isDown());
      return forward == 0.0F && strafe == 0.0F ? Float.NaN : (float)Math.toDegrees(MoveFix.direction(self.getYRot(), forward, strafe));
   }

   private static boolean inCone(Vec3 eye, BlockPos pos, float walking) {
      float[] look = RotationUtils.look(eye, topFace(pos, 0.0, 0.0));
      return Math.abs(RotationUtils.wrapDegrees(look[0] - walking)) <= 45.0F;
   }

   private static boolean preferred(Vec3 eye, BlockPos pos, float walking) {
      return inCone(eye, pos, walking) && Math.hypot(pos.getX() + 0.5 - eye.x, pos.getZ() + 0.5 - eye.z) >= 2.0;
   }

   private void pick(Minecraft minecraft, LocalPlayer self, Vec3 eye, float yaw, float pitch, float walking) {
      BlockPos previous = this.target;
      this.target = null;
      boolean moving = !Float.isNaN(walking);
      int bestTier = Integer.MAX_VALUE;
      float best = Float.MAX_VALUE;
      LongIterator var11 = this.coal.iterator();

      while (var11.hasNext()) {
         long packed = (Long)var11.next();
         if (!this.setAside.contains(packed) && !this.predicted.containsKey(packed)) {
            BlockPos pos = BlockPos.of(packed);
            Vec3 point = topFace(pos, 0.0, 0.0);
            double distance = eye.distanceTo(point);
            if (!(distance > 20.0)) {
               int tier = distance > 10.0 ? 2 : (moving && !preferred(eye, pos, walking) ? 1 : 0);
               if (tier <= bestTier) {
                  BlockHitResult hit = minecraft.level.clip(new ClipContext(eye, point, Block.COLLIDER, Fluid.NONE, self));
                  if (hit.getType() != Type.BLOCK || hit.getBlockPos().equals(pos)) {
                     float[] look = RotationUtils.look(eye, point);
                     float score = (tier != 0 || !moving) && tier != 2 ? RotationUtils.angleBetween(yaw, pitch, look[0], look[1]) : (float)distance;
                     if (tier < bestTier || score < best) {
                        bestTier = tier;
                        best = score;
                        this.target = pos;
                     }
                  }
               }
            }
         }
      }

      if (this.target != null && !this.target.equals(previous)) {
         this.lookedTicks = 0;
         this.aimPoint = topFace(this.target, (Math.random() - 0.5) * 0.5, (Math.random() - 0.5) * 0.5);
      }
   }

   private static Vec3 topFace(BlockPos pos, double dx, double dz) {
      return new Vec3(pos.getX() + 0.5 + dx, pos.getY() + 1.0, pos.getZ() + 0.5 + dz);
   }

   public boolean busy() {
      return this.active() && this.hasWork() && LocationUtils.isCurrentArea(Island.RIFT);
   }

   private boolean hasWork() {
      LongIterator var1 = this.coal.iterator();

      while (var1.hasNext()) {
         long packed = (Long)var1.next();
         if (!this.setAside.contains(packed)) {
            return true;
         }
      }

      return false;
   }

   private void standDown() {
      this.aim.release();
      this.target = null;
      this.lookedTicks = 0;
      if (this.coal.isEmpty()) {
         this.setAside.clear();
         this.predicted.clear();
         this.tries.clear();
         this.refusalLogged = false;
      }
   }

   @EventHandler
   private void onWorld(WorldEvent$Load event) {
      this.coal.clear();
      this.roundOn = false;
      this.ours = null;
      this.oursName = null;
      this.oursAt = null;
      this.oursHitAt = -4611686018427387904L;
      this.standDown();
   }

   @Override
   protected void onDisable() {
      this.coal.clear();
      this.roundOn = false;
      this.standDown();
   }
}
