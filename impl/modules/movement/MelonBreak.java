package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.combat.MeleeAura;
import com.notmeower.client.impl.modules.misc.AutoToolModule;
import com.notmeower.client.impl.utils.Digs;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.InstantTransmission;
import com.notmeower.client.impl.utils.InvActions;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class MelonBreak {
   static final int MAX_TICKS = 200;
   static final int CONFIRM_TICKS = 20;
   static final int MAX_ATTEMPTS = 3;
   private static final String MINING_FATIGUE = "Mining Fatigue";
   private static final Pattern COLOUR_CODE = Pattern.compile("§.");
   private static final float MAX_YAW = 30.0F;
   private static final float MAX_PITCH = 20.0F;
   private static final MelonBreak LISTENER = new MelonBreak();
   private static boolean ours;
   private static LocalPlayer body;
   private static ClientLevel world;
   private static BlockPos around;
   private static Consumer<String> onDone;
   private static int startedAt;
   private static BlockPos target;
   private static Direction face;
   private static Vec3 aimPoint;
   private static boolean dug;
   private static int brokeAt = -1;
   private static int attempts;
   private static int axeSlot = -1;
   private static int originalSlot = -1;
   private static int selectedAt = -1;
   private static boolean swapped;
   private static boolean aiming;
   private static final float[] carry = new float[2];
   private static long attackTick = Long.MIN_VALUE;
   private static int lentAt;
   private static boolean heldDig;
   private static boolean fatigueRefused;
   private static int groundTicks;

   private MelonBreak() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static boolean running() {
      return ours;
   }

   public static boolean goneByServer() {
      return ours && brokeAt >= 0 && !heldDig && target != null && world != null && !world.getBlockState(target).is(Blocks.MELON);
   }

   public static boolean digSent() {
      return ours && dug && !heldDig && brokeAt < 0;
   }

   public static int hotbarAxe(LocalPlayer self) {
      return bestAxe(self.getInventory(), 0, Inventory.getSelectionSize(), Blocks.MELON.defaultBlockState());
   }

   public static String start(BlockPos near, Consumer<String> done, int grounded) {
      String refused = start(near, done);
      if (refused == null) {
         groundTicks = Math.max(0, grounded);
      }

      return refused;
   }

   public static String start(BlockPos near, Consumer<String> done) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null && minecraft.gameMode != null) {
         if (ours) {
            cancel();
         }

         ours = true;
         body = minecraft.player;
         world = minecraft.level;
         around = near;
         onDone = done;
         startedAt = body.tickCount;
         target = null;
         face = null;
         aimPoint = null;
         dug = false;
         brokeAt = -1;
         attempts = 0;
         heldDig = false;
         fatigueRefused = false;
         groundTicks = 0;
         axeSlot = -1;
         originalSlot = -1;
         selectedAt = -1;
         swapped = false;
         return null;
      } else {
         return "not in a world";
      }
   }

   public static void cancel() {
      if (ours) {
         Logger.info("melon break: cancelled");
         standDown();
      }
   }

   private static void end(String outcome) {
      Consumer<String> done = onDone;
      Logger.info(
         "melon break: over after "
            + (body == null ? 0 : body.tickCount - startedAt)
            + " ticks: "
            + (outcome == null ? "broke the melon at " + (target == null ? "?" : target.toShortString()) : outcome)
      );
      standDown();
      if (done != null) {
         done.accept(outcome);
      }
   }

   private static void standDown() {
      Minecraft minecraft = Minecraft.getInstance();
      if (dug && brokeAt < 0 && minecraft.gameMode != null && minecraft.gameMode.isDestroying()) {
         minecraft.gameMode.stopDestroyBlock();
      }

      releaseAim();
      handBack(minecraft.player);
      ours = false;
      body = null;
      world = null;
      onDone = null;
      target = null;
      aimPoint = null;
   }

   @EventHandler
   private void onPacketSend(PacketSendEvent event) {
      if (ours && event.getPacket() instanceof ServerboundAttackPacket && world != null) {
         attackTick = world.getGameTime();
      }
   }

   @EventHandler
   private void onWorldChange(WorldEvent event) {
      if (ours) {
         end("left the world");
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (ours && !fatigueRefused && !heldDig && event.isFromServer()) {
         String line = COLOUR_CODE.matcher(event.getMessage()).replaceAll("");
         if (line.contains("Mining Fatigue")) {
            fatigueRefused = true;
         }
      }
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      if (ours) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         if (self == null || minecraft.level != world || minecraft.gameMode == null) {
            end("left the world");
         } else if (self == body && !self.isDeadOrDying()) {
            ClientLevel level = world;
            int now = self.tickCount;
            groundTicks = self.onGround() ? groundTicks + 1 : 0;
            if (brokeAt >= 0) {
               releaseAim();
               if (!SilentSwap.isSilent()) {
                  handBack(self);
               }

               if (level.getBlockState(target).is(Blocks.MELON) && !heldDig) {
                  brokeAt = -1;
                  heldDig("the server put it back after the one-tick dig");
               } else if (level.getBlockState(target).is(Blocks.MELON)) {
                  if (++attempts < 3) {
                     Logger.info("melon break: the server put " + target.toShortString() + " back, digging again (" + (attempts + 1) + "/3)");
                     brokeAt = -1;
                     dug = false;
                     selectedAt = -1;
                  } else {
                     end("the melon didn't break");
                  }
               } else if (now - brokeAt >= 20) {
                  end(null);
               }
            } else if (now - startedAt > 200) {
               end("couldn't break the melon");
            } else if (dug && !level.getBlockState(target).is(Blocks.MELON)) {
               broke(now);
            } else if ((minecraft.screen == null || minecraft.screen instanceof ChatScreen) && !self.isUsingItem()) {
               Vec3 eye = SilentAim.sentEye(self);
               double range = HitVectors.interactionRange(self);
               if (!dug && (target == null || !level.getBlockState(target).is(Blocks.MELON))) {
                  if (!pick(level, eye, range)) {
                     end("no melon in reach here");
                     return;
                  }
               } else if (HitVectors.cubeReach(eye, target) > range) {
                  end("the melon is out of reach");
                  return;
               }

               if (!dug && MeleeAura.anyEngaged()) {
                  releaseAim();
               } else if (!heldDig) {
                  if (fatigueRefused) {
                     heldDig("Hypixel wants the axe's own time (no Mining Fatigue)");
                  } else if (attackTick != level.getGameTime() && !Digs.sameTick() && SilentSwap.free()) {
                     if (axeOnHotbar(self, level.getBlockState(target), now)) {
                        if (dug || groundTicks >= 1) {
                           if (!dug) {
                              int slot = axeSlot;
                              BlockPos pos = target;
                              SilentSwap.useSlot(slot, "Break Melon", () -> lendAxe(minecraft, self, slot, pos, now));
                           } else if (now - lentAt > 20) {
                              heldDig("the one-tick dig did not take");
                           }
                        }
                     }
                  }
               } else if (holdAxe(self, level.getBlockState(target), now)) {
                  if (!turn(self, eye)) {
                     abort(minecraft);
                  } else if (selectedAt < now && attackTick != level.getGameTime() && !Digs.sameTick()) {
                     AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
                     if (!HitVectors.rayReaches(eye, sent.ashfall$lastSentYRot(), sent.ashfall$lastSentXRot(), target, range)) {
                        abort(minecraft);
                     } else {
                        if (!dug) {
                           Logger.info(
                              "melon break: digging "
                                 + target.toShortString()
                                 + " face "
                                 + face.getSerializedName()
                                 + " with slot "
                                 + axeSlot
                                 + " ("
                                 + self.getInventory().getItem(axeSlot).getHoverName().getString()
                                 + ")"
                           );
                        }

                        if (minecraft.gameMode.continueDestroyBlock(target, face)) {
                           self.swing(InteractionHand.MAIN_HAND);
                        }

                        Digs.sent();
                        dug = true;
                        if (!level.getBlockState(target).is(Blocks.MELON)) {
                           broke(now);
                        }
                     }
                  }
               }
            } else {
               abort(minecraft);
               releaseAim();
            }
         } else {
            end("you died");
         }
      }
   }

   private static void lendAxe(Minecraft minecraft, LocalPlayer self, int slot, BlockPos pos, int now) {
      if (ours && minecraft.gameMode != null && self == minecraft.player) {
         MultiPlayerGameModeAccessor game = (MultiPlayerGameModeAccessor)minecraft.gameMode;
         boolean inHand = game.getCarriedIndex() == slot;
         game.ashfall$syncCarriedItem();
         if (!inHand) {
            Logger.info("melon break: the axe to hand, tick " + now + ", grounded " + groundTicks);
         } else if (groundTicks >= 2) {
            BlockHitResult hit = HitVectors.hitVector(pos, SilentAim.sentEye(self));
            if (hit != null) {
               Logger.info(
                  "melon break: one-tick dig at "
                     + pos.toShortString()
                     + " face "
                     + hit.getDirection().getSerializedName()
                     + " with slot "
                     + slot
                     + " ("
                     + self.getInventory().getItem(slot).getHoverName().getString()
                     + "), tick "
                     + now
                     + ", grounded "
                     + groundTicks
                     + ", "
                     + (now - startedAt)
                     + " ticks after the start"
               );
               Direction face = hit.getDirection();
               ((MultiPlayerGameModeAccessor)minecraft.gameMode)
                  .ashfall$startPrediction(minecraft.level, sequence -> new ServerboundPlayerActionPacket(Action.START_DESTROY_BLOCK, pos, face, sequence));
               self.swing(InteractionHand.MAIN_HAND);
               Digs.sent();
               dug = true;
               lentAt = now;
            }
         }
      }
   }

   private static void heldDig(String why) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.gameMode != null && minecraft.gameMode.isDestroying()) {
         minecraft.gameMode.stopDestroyBlock();
      }

      Logger.info("melon break: " + why + ", digging " + (target == null ? "it" : target.toShortString()) + " the held way");
      heldDig = true;
      dug = false;
      selectedAt = -1;
   }

   private static void broke(int now) {
      brokeAt = now;
      Logger.info("melon break: " + target.toShortString() + " gone after " + (now - startedAt) + " ticks, waiting on the server");
   }

   private static boolean pick(ClientLevel level, Vec3 eye, double range) {
      int r = Mth.ceil(range) + 1;
      int cx = Mth.floor(eye.x);
      int cy = Mth.floor(eye.y);
      int cz = Mth.floor(eye.z);
      MutableBlockPos cursor = new MutableBlockPos();
      BlockPos best = null;
      Direction bestFace = null;
      double bestDistance = Double.MAX_VALUE;

      for (int x = cx - r; x <= cx + r; x++) {
         for (int y = cy - r; y <= cy + r; y++) {
            for (int z = cz - r; z <= cz + r; z++) {
               cursor.set(x, y, z);
               if (level.getBlockState(cursor).is(Blocks.MELON) && !(HitVectors.cubeReach(eye, cursor) > range)) {
                  double distance = cursor.distSqr(around);
                  if (!(distance >= bestDistance)) {
                     Direction through = HitVectors.digFace(level, eye, cursor);
                     if (through != null) {
                        best = cursor.immutable();
                        bestFace = through;
                        bestDistance = distance;
                     }
                  }
               }
            }
         }
      }

      if (best == null) {
         return false;
      } else {
         target = best;
         face = bestFace;
         aimPoint = HitVectors.faceCentre(level, best, bestFace);
         Logger.info(
            "melon break: picked "
               + best.toShortString()
               + " face "
               + bestFace.getSerializedName()
               + ", "
               + String.format(Locale.ROOT, "%.1f", Math.sqrt(bestDistance))
               + " from "
               + around.toShortString()
         );
         return true;
      }
   }

   private static boolean holdAxe(LocalPlayer self, BlockState melon, int now) {
      Inventory inventory = self.getInventory();
      if (SilentSwap.isSilent() || !SilentSwap.free()) {
         return false;
      } else if (!axeOnHotbar(self, melon, now)) {
         return false;
      } else if (inventory.getSelectedSlot() == axeSlot) {
         return true;
      } else if (dug) {
         end("you switched off the axe");
         return false;
      } else {
         if (originalSlot < 0) {
            originalSlot = inventory.getSelectedSlot();
         }

         inventory.setSelectedSlot(axeSlot);
         selectedAt = now;
         return true;
      }
   }

   private static boolean axeOnHotbar(LocalPlayer self, BlockState melon, int now) {
      Inventory inventory = self.getInventory();
      if (axeSlot >= 0 && axeSlot < Inventory.getSelectionSize() && isAxe(inventory.getItem(axeSlot))) {
         return true;
      } else {
         int hotbar = bestAxe(inventory, 0, Inventory.getSelectionSize(), melon);
         if (hotbar >= 0) {
            axeSlot = hotbar;
            return true;
         } else if (swapped) {
            end("couldn't take the axe out of your bag");
            return false;
         } else {
            int bag = bestAxe(inventory, Inventory.getSelectionSize(), 36, melon);
            if (bag < 0) {
               end("Break Melon needs an axe in your inventory");
               return false;
            } else if (!still(self)) {
               if (now - startedAt > 195) {
                  end("couldn't take the axe out while you were moving");
               }

               return false;
            } else {
               int into = hotbarFor(self);
               Logger.info("melon break: axe in the bag, slot=" + bag + ", onto hotbar " + into);
               InvActions.click(self.inventoryMenu.containerId, bag, into, ContainerInput.SWAP);
               axeSlot = into;
               swapped = true;
               return false;
            }
         }
      }
   }

   public static String axeToHotbar(LocalPlayer self, int keep) {
      Inventory inventory = self.getInventory();
      BlockState melon = Blocks.MELON.defaultBlockState();
      if (bestAxe(inventory, 0, Inventory.getSelectionSize(), melon) >= 0) {
         return null;
      } else {
         int bag = bestAxe(inventory, Inventory.getSelectionSize(), 36, melon);
         if (bag < 0) {
            return "put an axe in your inventory, the melon needs one";
         } else if (!still(self)) {
            return "your axe is in your bag and it couldn't be moved to the hotbar while you were moving; put it there";
         } else {
            Integer aotv = InstantTransmission.slot(self);
            int held = inventory.getSelectedSlot();
            int into = -1;

            for (int slot = 0; slot < Inventory.getSelectionSize() - 1 && into < 0; slot++) {
               if (slot != keep && inventory.getItem(slot).isEmpty()) {
                  into = slot;
               }
            }

            for (int slotx = Inventory.getSelectionSize() - 2; slotx >= 0 && into < 0; slotx--) {
               if (slotx != held && slotx != keep && (aotv == null || slotx != aotv) && !ItemTags.isWeapon(inventory.getItem(slotx))) {
                  into = slotx;
               }
            }

            if (into < 0) {
               return "your axe is in your bag and there's no free hotbar slot for it; put it on your hotbar";
            } else {
               Logger.info(
                  "melon break: axe in the bag, slot="
                     + bag
                     + ", onto hotbar "
                     + into
                     + " ahead of the run, in place of "
                     + inventory.getItem(into).getHoverName().getString()
               );
               InvActions.click(self.inventoryMenu.containerId, bag, into, ContainerInput.SWAP);
               return null;
            }
         }
      }
   }

   private static int bestAxe(Inventory inventory, int from, int to, BlockState melon) {
      int best = -1;
      float bestScore = -1.0F;

      for (int slot = from; slot < to; slot++) {
         ItemStack stack = inventory.getItem(slot);
         if (isAxe(stack)) {
            float score = AutoToolModule.score(stack, melon);
            if (score > bestScore) {
               best = slot;
               bestScore = score;
            }
         }
      }

      return best;
   }

   static boolean isAxe(ItemStack stack) {
      return !stack.isEmpty() && (stack.is(net.minecraft.tags.ItemTags.AXES) || "AXE".equals(ItemTags.skyblockCategory(stack)));
   }

   private static int hotbarFor(LocalPlayer self) {
      Inventory inventory = self.getInventory();
      int held = inventory.getSelectedSlot();
      Integer aotv = InstantTransmission.slot(self);
      int last = Inventory.getSelectionSize() - 2;

      for (int slot = 0; slot <= last; slot++) {
         if (inventory.getItem(slot).isEmpty()) {
            return slot;
         }
      }

      int fallback = -1;

      for (int slotx = last; slotx >= 0; slotx--) {
         if (slotx != held && (aotv == null || slotx != aotv)) {
            if (!ItemTags.isWeapon(inventory.getItem(slotx))) {
               return slotx;
            }

            if (fallback < 0) {
               fallback = slotx;
            }
         }
      }

      return fallback >= 0 ? fallback : (held == last ? last - 1 : last);
   }

   private static boolean still(LocalPlayer self) {
      Input sent = self.getLastSentInput();
      return !sent.forward()
         && !sent.backward()
         && !sent.left()
         && !sent.right()
         && !sent.jump()
         && !sent.shift()
         && !sent.sprint()
         && !self.isSprinting()
         && !self.isSwimming();
   }

   private static boolean turn(LocalPlayer self, Vec3 eye) {
      AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
      float[] want = RotationUtils.look(eye, aimPoint);
      float[] step = RotationUtils.snapStep(sent.ashfall$lastSentYRot(), sent.ashfall$lastSentXRot(), want[0], want[1], 30.0F, 20.0F, carry);
      aiming = SilentAim.set(step[0], step[1], LISTENER);
      return aiming;
   }

   private static void abort(Minecraft minecraft) {
      if (dug && minecraft.gameMode != null && minecraft.gameMode.isDestroying()) {
         minecraft.gameMode.stopDestroyBlock();
      }

      dug = false;
   }

   private static void releaseAim() {
      if (aiming) {
         SilentAim.release(LISTENER);
         aiming = false;
      }

      carry[0] = 0.0F;
      carry[1] = 0.0F;
   }

   private static void handBack(LocalPlayer self) {
      if (self != null && originalSlot >= 0 && self.getInventory().getSelectedSlot() == axeSlot) {
         self.getInventory().setSelectedSlot(originalSlot);
      }

      originalSlot = -1;
   }
}
