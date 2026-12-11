package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.puzzles.CreeperBeamsSolver;
import com.notmeower.client.impl.dungeon.puzzles.CreeperBeamsSolver.Beam;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.BlockUpdateEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.BlockInteraction;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.ShortbowPace;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class CreeperBeamsPuzzle extends SubModule {
   public static final String DEBUG = "creeperbeams";
   static final String TERMINATOR = "Terminator";
   static final String SHORTBOW = "Shortbow";
   private final BooleanSetting tracers = this.register(
      new BooleanSetting("Creeper Beam Lines", true).describe("Draws a line along each beam as well as boxing its ends.")
   );
   private final BooleanSetting autoShoot = this.register(
      new BooleanSetting("Creeper Auto Shoot", false).describe("Shoots the beams for you with a Terminator or a shortbow, from the creeper's platform.")
   );
   private final NumberSetting shootSpeed = this.register(
      new NumberSetting("Creeper Shoot Speed", 8.0, 1.0, 10.0, 1.0)
         .describe("Shot speed from 1 (one a second) to 10 (four a second), never faster than your bow's shot cooldown.")
   );
   private final BooleanSetting autoStand = this.register(
      new BooleanSetting("Creeper Auto Stand", true).describe("Warps you onto the platform under the creeper first.")
   );
   private final PuzzleHand hand = new PuzzleHand("creeperbeams", "creeper beams");
   private List<Beam> beams = List.of();
   private boolean dirty = true;
   private final Deque<BlockPos> queue = new ArrayDeque();
   private final Set<BlockPos> shot = new HashSet();
   private long lastShotMs;
   private boolean aiming;
   private BlockPos firing;
   private long firedAtMs;
   private final Set<Integer> arrowsBefore = new HashSet();
   private int noArrows;
   private static final int NO_ARROWS_STOP = 4;
   private final Map<Long, Long> pairShotAt = new HashMap();
   private static final long PAIR_OUT_MS = 1500L;
   private final Map<Long, Integer> pairAgain = new HashMap();
   private static final int PAIR_AGAIN_MAX = 2;
   private final ConcurrentLinkedQueue<String> heard = new ConcurrentLinkedQueue();
   private volatile Vec3 listenAt;
   private volatile long listenUntilMs;
   private volatile boolean arrowHeard;
   private static final int[] BEAM_COLOURS = new int[]{-22016, -11141291, -43521, -11141121, -171, -5636096, -1, -5635926};

   boolean automatic() {
      return this.driven() || this.autoShoot.get();
   }

   boolean stopped() {
      return this.noArrows >= 4;
   }

   public CreeperBeamsPuzzle() {
      super("Creeper Beams", true);
      this.show(this.shootSpeed, this.autoShoot::get);
      this.show(this.autoStand, this.autoShoot::get);
      this.shootSpeed.revealedBy(this.autoShoot);
      this.autoStand.revealedBy(this.autoShoot);
   }

   @Override
   protected void onEnable() {
      this.beams = List.of();
      this.dirty = true;
      this.resetArm();
   }

   @Override
   protected void onDisable() {
      this.resetArm();
   }

   private void resetArm() {
      this.queue.clear();
      this.shot.clear();
      this.lastShotMs = 0L;
      this.firing = null;
      this.arrowsBefore.clear();
      this.noArrows = 0;
      this.pairShotAt.clear();
      this.pairAgain.clear();
      this.listenAt = null;
      this.heard.clear();
      this.hand.reset();
      this.standDown();
   }

   private void standDown() {
      if (this.aiming) {
         LocalPlayer self = Minecraft.getInstance().player;
         if (self != null) {
            float wanted = RotationUtils.unwrap(self.getYRot(), RotationUtils.wireYaw(self));
            float shift = wanted - self.getYRot();
            if (shift != 0.0F) {
               self.setYRot(wanted);
               self.yRotO += shift;
            }
         }

         SilentAim.release(this);
         this.aiming = false;
      }
   }

   public List<Beam> resolvedBeams() {
      return this.beams;
   }

   public void scanNow() {
      this.dirty = true;
      this.recalculate();
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.beams = List.of();
      this.dirty = true;
      this.resetArm();
   }

   @EventHandler
   private void onBlockUpdate(BlockUpdateEvent event) {
      this.dirty = true;
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      if (this.dirty) {
         try {
            this.recalculate();
         } catch (RuntimeException var4) {
            this.beams = List.of();
            this.dirty = false;
            PuzzleSolversModule.reportOnce("creeperbeams", var4);
         }
      }

      if (!this.automatic()) {
         this.standDown();
      } else {
         try {
            this.shootWhenReady();
         } catch (RuntimeException var3) {
            this.resetArm();
            PuzzleSolversModule.reportOnce("creeperbeams", var3);
         }
      }
   }

   private void shootWhenReady() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      Room room = currentRoom();
      if (level != null && self != null && minecraft.gameMode != null && room != null) {
         if (!PuzzleStarts.ready(room)) {
            this.standDown();
         } else if (minecraft.screen == null && !self.hasContainerOpen() && !BlockInteraction.active()) {
            BlockPos stand = room.toWorld(CreeperBeamsSolver.STAND);
            if (!self.blockPosition().equals(stand.above())) {
               this.standDown();
               if (this.autoStand.get() && !this.beams.isEmpty()) {
                  PuzzleHand.pumpWarps();
                  this.hand.travelTo(level, self, room, stand);
               } else {
                  Debug.state(
                     "creeperbeams",
                     "stand",
                     "not on the platform at " + stand.above().toShortString() + (this.beams.isEmpty() ? " and no live beams" : " - stand there and it fires")
                  );
               }
            } else {
               this.hand.arrived();
               if (!this.stopped()) {
                  EtherwarpHandler.standUpNow();
                  long now = System.currentTimeMillis();
                  this.logHeard();
                  Integer slot = Hotbar.slotOf(self, "Terminator");
                  if (slot == null) {
                     slot = Hotbar.slotOf(self, "Shortbow");
                  }

                  if (slot == null) {
                     Debug.state("creeperbeams", "shoot", "no Terminator and no shortbow in the hotbar");
                  } else {
                     double speedDelay = 1000.0 - (this.shootSpeed.get() - 1.0) * 750.0 / 9.0;
                     double pace = Math.max(ShortbowPace.cooldownMs(self.getInventory().getItem(slot)), speedDelay);
                     if (this.firing != null) {
                        boolean flew = this.arrowHeard || this.arrowLeft(level, self);
                        if (flew) {
                           this.noArrows = 0;
                           PuzzleSolversModule.arrowsAgain();
                        }

                        if (!flew && level.getBlockState(this.firing).is(Blocks.SEA_LANTERN)) {
                           if (now - this.firedAtMs < pace) {
                              return;
                           }

                           Logger.info("creeper beams: no arrow left the bow for the lantern at " + this.firing.toShortString() + ", shooting it again");
                           this.firing = null;
                           if (++this.noArrows >= 4) {
                              Logger.warn("creeper beams stops: " + this.noArrows + " shots in a row with no arrow");
                              Chat.warn("Creeper Beams stopped: your bow isn't firing. Is your quiver empty?");
                              this.standDown();
                              return;
                           }
                        } else {
                           this.queue.remove(this.firing);
                           this.shot.add(this.firing);
                           this.notePair(room, this.firing, now);
                           Debug.chat("creeperbeams", "shot the lantern at " + this.firing.toShortString() + " (" + this.shot.size() + " so far)");
                           this.firing = null;
                        }
                     }

                     this.shootAgainLit(room, now);
                     if (!(now - this.lastShotMs < pace)) {
                        if (this.queue.isEmpty()) {
                           for (Beam beam : this.beams) {
                              BlockPos first = room.toWorld(beam.first());
                              BlockPos second = room.toWorld(beam.second());
                              if (!this.shot.contains(first) && !this.shot.contains(second)) {
                                 this.queue.add(first);
                                 this.queue.add(second);
                                 break;
                              }
                           }

                           if (this.queue.isEmpty()) {
                              Debug.state(
                                 "creeperbeams",
                                 "shoot",
                                 this.beams.isEmpty() ? "no live beams" : "every live beam has been shot; waiting for the lanterns to go out"
                              );
                              this.standDown();
                              return;
                           }
                        }

                        BlockPos target = (BlockPos)this.queue.peekFirst();
                        Vec3 eye = SilentAim.sentEye(self);
                        Vec3 face = CreeperBeamsSolver.visibleFace(eye, target, pos -> level.getBlockState(pos).isAir());
                        if (face == null) {
                           Debug.state("creeperbeams", "shoot", "no face of the lantern at " + target.toShortString() + " can be seen from the eye");
                        } else if (!SilentSwap.free()) {
                           Debug.state("creeperbeams", "shoot", "waiting for " + SilentSwap.holder());
                        } else {
                           float[] look = RotationUtils.look(eye, face.add(0.0, 0.35, 0.0));
                           if (!SilentAim.set(RotationUtils.continuous(self, look[0]), look[1], this)) {
                              Debug.state("creeperbeams", "shoot", "silent aim is held by " + SilentAim.holder());
                           } else {
                              this.aiming = true;
                              float pitch = look[1];
                              SilentSwap.useSlot(
                                 slot,
                                 "creeper beams",
                                 () -> {
                                    this.arrowsBefore.clear();

                                    for (Entity arrow : arrowsNear(level, self)) {
                                       this.arrowsBefore.add(arrow.getId());
                                    }

                                    SharpShooter.use(minecraft, self, SilentAim.sentYaw(self), pitch);
                                    this.firing = target;
                                    this.arrowHeard = false;
                                    this.firedAtMs = System.currentTimeMillis();
                                    this.lastShotMs = this.firedAtMs;
                                    this.listenAt = Vec3.atCenterOf(target);
                                    this.listenUntilMs = this.firedAtMs + 1500L;
                                    Debug.chat(
                                       "creeperbeams",
                                       "fired at the lantern at "
                                          + target.toShortString()
                                          + " facing "
                                          + String.format("%.1f %.1f", SilentAim.sentYaw(self), pitch)
                                    );
                                 }
                              );
                           }
                        }
                     }
                  }
               }
            }
         }
      } else {
         if (room == null && (!this.queue.isEmpty() || !this.shot.isEmpty())) {
            this.resetArm();
         }

         this.standDown();
      }
   }

   private static List<Entity> arrowsNear(ClientLevel level, LocalPlayer self) {
      return level.getEntities(self, self.getBoundingBox().inflate(12.0), entity -> entity instanceof Projectile);
   }

   private boolean arrowLeft(ClientLevel level, LocalPlayer self) {
      for (Entity arrow : arrowsNear(level, self)) {
         if (!this.arrowsBefore.contains(arrow.getId()) && arrow.tickCount <= 12) {
            return true;
         }
      }

      return false;
   }

   private void notePair(Room room, BlockPos lantern, long now) {
      for (Beam beam : this.beams) {
         BlockPos first = room.toWorld(beam.first());
         BlockPos second = room.toWorld(beam.second());
         if ((first.equals(lantern) || second.equals(lantern)) && this.shot.contains(first) && this.shot.contains(second)) {
            this.pairShotAt.put(first.asLong(), now);
         }
      }
   }

   private void shootAgainLit(Room room, long now) {
      if (!this.pairShotAt.isEmpty()) {
         for (Beam beam : this.beams) {
            BlockPos first = room.toWorld(beam.first());
            Long at = (Long)this.pairShotAt.get(first.asLong());
            if (at != null && now - at >= 1500L) {
               BlockPos second = room.toWorld(beam.second());
               this.pairShotAt.remove(first.asLong());
               int again = (Integer)this.pairAgain.merge(first.asLong(), 1, Integer::sum);
               if (again > 2) {
                  Logger.info(
                     "creeper beams: the pair "
                        + first.toShortString()
                        + " / "
                        + second.toShortString()
                        + " is still lit after "
                        + again
                        + " volleys; leaving it"
                  );
               } else {
                  this.shot.remove(first);
                  this.shot.remove(second);
                  Logger.info(
                     "creeper beams: the pair "
                        + first.toShortString()
                        + " / "
                        + second.toShortString()
                        + " is still lit "
                        + (now - at)
                        + " ms after both arrows left; shooting it again"
                  );
               }
            }
         }
      }
   }

   private void logHeard() {
      String line;
      while ((line = (String)this.heard.poll()) != null) {
         Logger.info("creeper beams heard " + line);
      }
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      Vec3 near = this.listenAt;
      if (near != null && event.getPacket() instanceof ClientboundSoundPacket sound) {
         long now = System.currentTimeMillis();
         if (now <= this.listenUntilMs) {
            double distance = near.distanceTo(new Vec3(sound.getX(), sound.getY(), sound.getZ()));
            if (distance <= 4.0) {
               String path = ((SoundEvent)sound.getSound().value()).location().getPath();
               this.heard
                  .add(
                     String.format(
                        Locale.ROOT,
                        "%s %.1f from the lantern, volume %.2f pitch %.2f, %d ms after the shot",
                        path,
                        distance,
                        sound.getVolume(),
                        sound.getPitch(),
                        now - this.firedAtMs
                     )
                  );
               if ("entity.arrow.hit".equals(path)) {
                  this.arrowHeard = true;
               }
            }
         }
      }
   }

   private void recalculate() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      Room room = currentRoom();
      if (level != null && room != null) {
         this.dirty = false;
         this.beams = CreeperBeamsSolver.solve(relative -> level.getBlockState(room.toWorld(relative)).is(Blocks.SEA_LANTERN));
         Debug.state("creeperbeams", "beams", "live beams=" + this.beams.size() + "/" + CreeperBeamsSolver.candidates().size());
      } else {
         this.beams = List.of();
      }
   }

   private static Room currentRoom() {
      Room room = DungeonScanner.current();
      return room != null && "Creeper Beams".equals(room.data().name()) ? room : null;
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (!this.beams.isEmpty() && Screens.worldOverlaysVisible()) {
         Room room = currentRoom();
         WorldRender$View view = WorldRender.camera();
         if (room != null && view != null) {
            for (int i = 0; i < this.beams.size(); i++) {
               Beam beam = (Beam)this.beams.get(i);
               int colour = BEAM_COLOURS[i % BEAM_COLOURS.length];
               BlockPos first = room.toWorld(beam.first());
               BlockPos second = room.toWorld(beam.second());
               WorldRender.blocks(view, List.of(first, second), colour, 2.0F, 0.25F);
               if (this.tracers.get()) {
                  WorldRender.line(view, Vec3.atCenterOf(first), Vec3.atCenterOf(second), colour, 2.0F);
               }
            }
         }
      }
   }
}
