package com.notmeower.client.impl.dungeon.m5;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.m5.AutoM5.QueuedUse;
import com.notmeower.client.impl.dungeon.m5.AutoM5.Aim.WeaponCandidate;
import com.notmeower.client.impl.dungeon.m5.AutoM5.Aim.WeaponType;
import com.notmeower.client.impl.dungeon.m5.AutoM5.AutoBuff.BuffHotbarPrepResult;
import com.notmeower.client.impl.dungeon.m5.AutoM5.AutoMid.ReadyCheck;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.HandleKeybindsEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.Render3DEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.dungeons.AutoM5Module;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.ScoreboardUtils;
import com.notmeower.client.impl.utils.Wardrobe;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.mixin.AccessorMinecraft;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.TooltipContext;
import net.minecraft.world.item.TooltipFlag.Default;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class AutoM5 {
   private static final AutoM5 LISTENER = new AutoM5();
   private static final List<QueuedUse> QUEUED_USES = new ArrayList();
   private static final Pattern LIVID_START_REGEX = Pattern.compile(
      "^\\[BOSS\\] Livid: Welcome, you've arrived right on time\\. I am Livid, the Master of Shadows\\.$"
   );
   private static final Pattern LIVID_END_REGEX = Pattern.compile(
      "^\\[BOSS\\] (?:.+ )?Livid: (?:Impossible! How did you figure out which one I was\\?!|If you think this is the end, you are so wrong!|My shadows are everywhere, THEY WILL FIND YOU!!)$"
   );
   private static final BlockPos WOOL_LOCATION = new BlockPos(5, 108, 43);
   private static final Pattern FLOOR_V_PATTERN = Pattern.compile("(?i).*\\bfloor\\s*(?:5|v)\\b.*");
   private static final Pattern FLOOR_ID_PATTERN = Pattern.compile("(?i).*(?:\\((?:f|m)5\\)|\\b(?:f|m)5\\b).*+");

   private AutoM5() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   @EventHandler
   private void onChat(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundSystemChatPacket chat) {
         String plain = ChatFormatting.stripFormatting(chat.content().getString());
         if (plain != null && !plain.isBlank()) {
            Minecraft.getInstance().execute(() -> onChatMessagePlain(plain.trim()));
         }
      }
   }

   @EventHandler
   private void onClientTick(ClientTickEvent event) {
      GuiInventorySwap.onTick();
      onTick();
   }

   @EventHandler
   private void onRender3D(Render3DEvent event) {
      onRenderFrame();
   }

   @EventHandler
   private void onKeybinds(HandleKeybindsEvent event) {
      flushQueuedUses();
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      reset();
      AutoM5.Aim.forgetFight();
      clearQueuedUses();
      GuiInventorySwap.reset();
   }

   private static void enqueueUse(Runnable action) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (action != null && player != null) {
         synchronized (QUEUED_USES) {
            QUEUED_USES.add(new QueuedUse(player.tickCount, action));
         }
      }
   }

   public static void flushQueuedUses() {
      List<QueuedUse> queued;
      synchronized (QUEUED_USES) {
         if (QUEUED_USES.isEmpty()) {
            return;
         }

         queued = new ArrayList(QUEUED_USES);
         QUEUED_USES.clear();
      }

      LocalPlayer player = Minecraft.getInstance().player;
      int now = player == null ? Integer.MIN_VALUE : player.tickCount;
      int stale = 0;

      for (QueuedUse use : queued) {
         if (use.tick() != now) {
            stale++;
         } else {
            use.action().run();
         }
      }

      if (stale > 0) {
         Logger.info("auto m5 dropped stale queued uses, count=" + stale);
      }
   }

   private static void clearQueuedUses() {
      synchronized (QUEUED_USES) {
         QUEUED_USES.clear();
      }
   }

   public static void onChatMessagePlain(String plain) {
      AutoM5.AutoMid.onChatMessagePlain(plain);
      AutoM5.AutoBuff.onChatMessagePlain(plain);
      AutoM5.BossFlow.onChatMessagePlain(plain);
      AutoM5.Aim.onChatMessagePlain(plain);
   }

   public static void onTick() {
      Minecraft minecraft = Minecraft.getInstance();
      AutoM5.AutoMid.onEndTick(minecraft);
      AutoM5.AutoBuff.onEndTick(minecraft);
      AutoM5.BossFlow.onEndTick(minecraft);
      AutoM5.Aim.onEndClientTick(minecraft);
   }

   public static void onRenderFrame() {
      AutoM5.Aim.onRenderFrame(Minecraft.getInstance());
   }

   public static void reset() {
      clearQueuedUses();
      AutoM5.AutoMid.reset();
      AutoM5.AutoBuff.reset();
      AutoM5.Aim.reset();
      AutoM5.BossFlow.reset();
   }

   public static void resetAutoMid() {
      clearQueuedUses();
      AutoM5.AutoMid.reset();
   }

   public static void resetAutoBuff() {
      AutoM5.AutoBuff.reset();
   }

   public static void resetAim() {
      AutoM5.Aim.reset();
   }

   public static int triggerManualSwap() {
      return AutoM5.AutoBuff.triggerManualSwap();
   }

   private static String strip(String text) {
      return text == null ? null : ChatFormatting.stripFormatting(text);
   }

   private static String normalisedText(String text) {
      String stripped = strip(text);
      return stripped == null ? "" : stripped.trim().toLowerCase(Locale.ROOT);
   }

   private static boolean isInF5OrM5() {
      String sidebar = ScoreboardUtils.plainSidebar();
      if (sidebar.isBlank()) {
         return false;
      } else {
         for (String line : sidebar.split("\n")) {
            String lower = line.trim().toLowerCase(Locale.ROOT);
            if (!lower.isBlank() && (FLOOR_ID_PATTERN.matcher(lower).matches() || FLOOR_V_PATTERN.matcher(lower).matches())) {
               return true;
            }
         }

         return false;
      }
   }

   private static boolean isAspectOfTheVoid(ItemStack stack) {
      if (stack == null || stack.isEmpty()) {
         return false;
      } else {
         return "ASPECT_OF_THE_VOID".equalsIgnoreCase(ItemTags.skyblockId(stack)) ? true : EtherwarpHandler.isWand(stack);
      }
   }

   private static CompoundTag extraAttributes(ItemStack stack) {
      if (stack != null && !stack.isEmpty()) {
         CustomData data = (CustomData)stack.get(DataComponents.CUSTOM_DATA);
         return data == null ? null : data.copyTag();
      } else {
         return null;
      }
   }

   private static final class Aim {
      private static final RandomSource RNG = RandomSource.create();
      private static final int LIVID_INVULN_TICKS = 390;
      private static final int PLAYER_INVENTORY_SLOT_COUNT = 36;
      private static final long AUTO_KILL_BASE_DELAY_MS = 92L;
      private static final int AUTO_KILL_DELAY_JITTER_MS = 7;
      private static final float AUTO_KILL_EXTRA_PAUSE_CHANCE = 0.14F;
      private static final long AUTO_KILL_EXTRA_PAUSE_MS = 50L;
      private static final long AUTO_KILL_SWAP_DEFER_MS = 125L;
      private static final float AUTO_KILL_RANGED_YAW_TOLERANCE_DEG = 1.35F;
      private static final float AUTO_KILL_RANGED_PITCH_TOLERANCE_DEG = 1.35F;
      private static AutoM5.Aim.Livid currentLivid = AutoM5.Aim.Livid.HOCKEY;
      private static LivingEntity currentTarget;
      private static int invulnTicks;
      private static long nextAutoKillClickAtMs;
      private static boolean sessionActive;
      private static boolean attacking;
      private static String lastStatusKey = "";
      private static String lastWeaponKey = "";
      private static String lastTargetKey = "";
      private static String lastLividKey = "";
      private static String activeWeaponLabel = "";
      private static boolean waitingForNextLividStart;
      private static boolean autoKillSuppressedBySequence;

      private static void onChatMessagePlain(String plain) {
         if (plain != null && !plain.isBlank()) {
            if (AutoM5.LIVID_START_REGEX.matcher(plain).matches()) {
               waitingForNextLividStart = false;
               invulnTicks = 390;
               sessionActive = true;
               sendInfo("Livid start detected. Tracking invulnerability and target selection.");
            } else {
               if (AutoM5.LIVID_END_REGEX.matcher(plain).matches()) {
                  sendSuccess("Livid death line detected. Stopping clicks and clearing tracking.");
                  waitingForNextLividStart = true;
                  reset();
               }
            }
         }
      }

      private static void onEndClientTick(Minecraft minecraft) {
         if (minecraft.level != null && minecraft.player != null) {
            if (waitingForNextLividStart) {
               if (!isBossContext(minecraft)) {
                  waitingForNextLividStart = false;
               }
            } else {
               if (invulnTicks > 0) {
                  invulnTicks--;
               }

               if (!AutoM5Module.autoAimOn()) {
                  if (sessionActive) {
                     sendInfo("M5 Auto Aim disabled. Stopping Livid tracking.");
                  }

                  currentTarget = null;
                  clearRuntimeState();
               } else if (!isBossContext(minecraft)) {
                  if (sessionActive) {
                     sendInfo("Livid boss context lost. Stopping tracking.");
                  }

                  currentTarget = null;
                  clearRuntimeState();
               } else {
                  sessionActive = true;
                  updateCurrentLivid(minecraft);
                  reportLividChange();
                  currentTarget = resolveTarget(minecraft);
                  reportTargetState();
                  if (autoKillSuppressedBySequence) {
                     clearAttackScheduling();
                     attacking = false;
                     activeWeaponLabel = "";
                  } else {
                     tickAutoKill(minecraft);
                  }
               }
            }
         }
      }

      private static void onRenderFrame(Minecraft minecraft) {
         if (canAim(minecraft)) {
            LivingEntity target = getCurrentTarget(minecraft);
            if (target != null) {
               aimAt(minecraft.player, target);
            }
         }
      }

      private static LivingEntity getCurrentTarget(Minecraft minecraft) {
         if (minecraft.level == null || minecraft.player == null || waitingForNextLividStart) {
            return null;
         } else if (AutoM5Module.autoAimOn() && isBossContext(minecraft)) {
            if (currentTarget != null && currentTarget.isAlive() && currentTarget.level() == minecraft.level) {
               return currentTarget;
            } else {
               currentTarget = resolveTarget(minecraft);
               return currentTarget;
            }
         } else {
            return null;
         }
      }

      private static void reset() {
         currentLivid = AutoM5.Aim.Livid.HOCKEY;
         currentTarget = null;
         clearRuntimeState();
      }

      private static void forgetFight() {
         reset();
         invulnTicks = 0;
      }

      private static boolean canAim(Minecraft minecraft) {
         return AutoM5Module.autoAimOn() && hasCommonAimPreconditions(minecraft) && minecraft.screen == null;
      }

      private static boolean hasCommonAimPreconditions(Minecraft minecraft) {
         if (minecraft.level == null || minecraft.player == null) {
            return false;
         } else {
            return !minecraft.player.isSpectator() && isBossContext(minecraft) ? minecraft.player.getEffect(MobEffects.BLINDNESS) == null : false;
         }
      }

      private static void aimAt(LocalPlayer player, LivingEntity target) {
         double targetY = target.getY() + (AutoM5Module.aimAtHead() ? target.getEyeHeight() : target.getBbHeight() * 0.5);
         float[] wanted = RotationUtils.look(new Vec3(player.getX(), player.getEyeY(), player.getZ()), new Vec3(target.getX(), targetY, target.getZ()));
         float factor = (float)AutoM5Module.aimSmoothing();
         float yaw = lerpAngle(player.getYRot(), wanted[0], factor);
         float pitch = lerp(player.getXRot(), Mth.clamp(wanted[1], -90.0F, 90.0F), factor);
         player.setYRot(yaw);
         player.setXRot(pitch);
         player.setYHeadRot(yaw);
      }

      private static void tickAutoKill(Minecraft minecraft) {
         if (!AutoM5Module.autoKill()) {
            stopAttackingIfNeeded("Auto Kill disabled. Click loop stopped.");
            clearAttackScheduling();
         } else if (minecraft.gameMode == null) {
            stopAttackingIfNeeded("Auto Kill paused. Aim preconditions are not met.");
            clearAttackScheduling();
         } else {
            LivingEntity target = currentTarget;
            if (target == null || !target.isAlive() || target.level() != minecraft.level) {
               announceInfoOnce("wait_target", "Waiting for the matching Livid target.");
               stopAttackingIfNeeded("Target died or was lost. Stopping clicks.");
               clearAttackScheduling();
            } else if (GuiInventorySwap.isBusy()) {
               announceInfoOnce("gui_swap_wait", "Waiting for the GUI inventory swap to finish.");
               deferNextAutoKillClick(125L);
            } else if (!hasCommonAimPreconditions(minecraft)) {
               stopAttackingIfNeeded("Auto Kill paused. Aim preconditions are not met.");
               clearAttackScheduling();
            } else if (minecraft.screen != null && !(minecraft.screen instanceof InventoryScreen)) {
               stopAttackingIfNeeded("Auto Kill paused. Close your current screen to continue.");
               clearAttackScheduling();
            } else if (ensureBestWeaponReady(minecraft)) {
               if (minecraft.screen != null) {
                  announceWarnOnce("wait_inventory_close", "Close your inventory so Auto Kill can attack.");
                  stopAttackingIfNeeded("Auto Kill paused while your inventory is open.");
                  clearAttackScheduling();
               } else {
                  aimAt(minecraft.player, target);
                  if (invulnTicks > 0) {
                     announceInfoOnce("wait_invuln", "Target found and weapon ready. Waiting for invulnerability to end.");
                     stopAttackingIfNeeded("Invulnerability returned. Click loop stopped.");
                     clearAttackScheduling();
                  } else {
                     announceInfoOnce("weapon_ready", "Weapon ready. Auto Kill is clear to swing.");
                     if (!attacking) {
                        attacking = true;
                        sendSuccess("Starting clicks on " + targetLabel(target) + " with " + activeWeaponLabel + ".");
                     }

                     long now = System.currentTimeMillis();
                     if (now >= nextAutoKillClickAtMs) {
                        attackTarget(minecraft, target);
                        nextAutoKillClickAtMs = now + nextHumanizedClickDelayMs();
                     }
                  }
               }
            }
         }
      }

      private static boolean ensureBestWeaponReady(Minecraft minecraft) {
         LocalPlayer player = minecraft.player;
         WeaponCandidate best = findBestWeapon(player);
         if (best == null) {
            activeWeaponLabel = "";
            announceWarnOnce("missing_weapon", "No Claymore, Midas Sword, or Hyperion found for Auto Kill.");
            stopAttackingIfNeeded("No valid weapon found. Stopping clicks.");
            clearAttackScheduling();
            return false;
         } else {
            activeWeaponLabel = describeWeapon(best);
            if (best.isHotbar()) {
               if (player.getInventory().getSelectedSlot() == best.inventorySlot()) {
                  reportWeaponState(best, "ready");
                  return true;
               } else {
                  reportWeaponState(best, "swap_hotbar");
                  AutoM5.AutoMid.swapToSlot(minecraft, best.inventorySlot());
                  deferNextAutoKillClick(125L);
                  return false;
               }
            } else {
               int hotbarSlot = pickHotbarDestinationSlot(player);
               if (hotbarSlot < 0) {
                  announceWarnOnce("no_hotbar_slot", "No free hotbar slot for your weapon.");
                  stopAttackingIfNeeded("Weapon could not be moved to the hotbar. Stopping clicks.");
                  clearAttackScheduling();
                  return false;
               } else if (GuiInventorySwap.isBusy()) {
                  announceInfoOnce("gui_swap_wait", "Waiting for the inventory-to-hotbar swap to finish.");
                  deferNextAutoKillClick(125L);
                  return false;
               } else {
                  reportWeaponState(best, "move_inventory_" + hotbarSlot);
                  if (!moveInventoryItemToHotbar(minecraft, best.inventorySlot(), hotbarSlot)) {
                     announceWarnOnce("move_failed", "Could not move your weapon into your hotbar.");
                     stopAttackingIfNeeded("Weapon move failed. Stopping clicks.");
                     clearAttackScheduling();
                     return false;
                  } else {
                     announceInfoOnce("gui_swap_started", "Moving the weapon from inventory into the hotbar.");
                     deferNextAutoKillClick(125L);
                     return false;
                  }
               }
            }
         }
      }

      private static WeaponCandidate findBestWeapon(LocalPlayer player) {
         if (player == null) {
            return null;
         } else {
            WeaponCandidate best = null;
            int selectedSlot = player.getInventory().getSelectedSlot();

            for (int slot = 0; slot < 36; slot++) {
               ItemStack stack = player.getInventory().getItem(slot);
               WeaponType type = WeaponType.byStack(stack);
               if (type != null) {
                  WeaponCandidate candidate = new WeaponCandidate(type, slot, getChimeraLevel(stack));
                  if (best == null || candidate.isBetterThan(best, selectedSlot)) {
                     best = candidate;
                  }
               }
            }

            return best;
         }
      }

      private static int getChimeraLevel(ItemStack stack) {
         CompoundTag extra = AutoM5.extraAttributes(stack);
         if (extra == null) {
            return 0;
         } else {
            return extra.get("enchantments") instanceof CompoundTag enchantments
               ? Math.max(readNumericTag(enchantments.get("ultimate_chimera")), readNumericTag(enchantments.get("chimera")))
               : 0;
         }
      }

      private static int readNumericTag(Tag tag) {
         return tag instanceof NumericTag numeric ? numeric.intValue() : 0;
      }

      private static int pickHotbarDestinationSlot(LocalPlayer player) {
         int selectedSlot = player.getInventory().getSelectedSlot();
         if (player.getInventory().getItem(selectedSlot).isEmpty()) {
            return selectedSlot;
         } else {
            for (int slot = 0; slot < 9; slot++) {
               if (player.getInventory().getItem(slot).isEmpty()) {
                  return slot;
               }
            }

            return selectedSlot;
         }
      }

      private static boolean moveInventoryItemToHotbar(Minecraft minecraft, int inventorySlot, int hotbarSlot) {
         if (minecraft.player == null || minecraft.gameMode == null) {
            return false;
         } else {
            return inventorySlot >= 9 && inventorySlot < 36
               ? GuiInventorySwap.requestSwap(minecraft, inventorySlot, Math.max(0, Math.min(8, hotbarSlot)), true)
               : false;
         }
      }

      private static void attackTarget(Minecraft minecraft, LivingEntity target) {
         AutoM5.enqueueUse(() -> attackNow(minecraft, target));
      }

      private static void attackNow(Minecraft minecraft, LivingEntity target) {
         if (minecraft.player != null && minecraft.gameMode != null && target != null && target.isAlive()) {
            if (isAlignedForRangedClick(minecraft.player, target)) {
               AccessorLocalPlayer sent = (AccessorLocalPlayer)minecraft.player;
               if (isAlignedAt(minecraft.player, target, sent.ashfall$lastSentYRot(), sent.ashfall$lastSentXRot())) {
                  ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem();
                  ((AccessorMinecraft)minecraft).ashfall$startAttack();
               }
            }
         }
      }

      private static boolean isAlignedForRangedClick(LocalPlayer player, LivingEntity target) {
         return isAlignedAt(player, target, player.getYRot(), player.getXRot());
      }

      private static boolean isAlignedAt(LocalPlayer player, LivingEntity target, float yaw, float pitch) {
         float[] wanted = RotationUtils.look(
            new Vec3(player.getX(), player.getEyeY(), player.getZ()),
            new Vec3(target.getX(), target.getY() + (AutoM5Module.aimAtHead() ? target.getEyeHeight() : target.getBbHeight() * 0.5), target.getZ())
         );
         float yawError = Math.abs(normalizeAngle(wanted[0] - yaw));
         float pitchError = Math.abs(wanted[1] - pitch);
         return yawError <= 1.35F && pitchError <= 1.35F;
      }

      private static long nextHumanizedClickDelayMs() {
         long delay = 92L + RNG.nextInt(7);
         if (RNG.nextFloat() < 0.14F) {
            delay += 50L;
         }

         return delay;
      }

      private static void deferNextAutoKillClick(long delayMs) {
         long deferredUntil = System.currentTimeMillis() + Math.max(0L, delayMs);
         if (deferredUntil > nextAutoKillClickAtMs) {
            nextAutoKillClickAtMs = deferredUntil;
         }
      }

      private static void clearAttackScheduling() {
         nextAutoKillClickAtMs = 0L;
      }

      private static void clearRuntimeState() {
         clearAttackScheduling();
         sessionActive = false;
         attacking = false;
         lastStatusKey = "";
         lastWeaponKey = "";
         lastTargetKey = "";
         lastLividKey = "";
         activeWeaponLabel = "";
         autoKillSuppressedBySequence = false;
      }

      private static void reportLividChange() {
         String key = currentLivid.entityName;
         if (!key.equals(lastLividKey)) {
            lastLividKey = key;
            sendInfo("Real Livid identified as " + currentLivid.entityName + ".");
         }
      }

      private static void reportTargetState() {
         if (currentTarget == null) {
            if (!lastTargetKey.isEmpty()) {
               lastTargetKey = "";
               sendInfo("Lost the current Livid target. Waiting for reacquire.");
            }
         } else {
            String key = currentTarget.getStringUUID();
            if (!key.equals(lastTargetKey)) {
               lastTargetKey = key;
               sendInfo("Locked onto " + targetLabel(currentTarget) + ".");
            }
         }
      }

      private static void reportWeaponState(WeaponCandidate best, String action) {
         String key = action + ":" + best.type().name() + ":" + best.inventorySlot() + ":" + best.chimeraLevel();
         if (!key.equals(lastWeaponKey)) {
            lastWeaponKey = key;
            if ("ready".equals(action)) {
               sendInfo("Using " + describeWeapon(best) + " in hotbar slot " + (best.inventorySlot() + 1) + ".");
            } else if ("swap_hotbar".equals(action)) {
               sendInfo("Swapping to " + describeWeapon(best) + " in hotbar slot " + (best.inventorySlot() + 1) + ".");
            } else {
               int hotbarSlot = Integer.parseInt(action.substring("move_inventory_".length()));
               sendInfo(
                  "Pulling "
                     + describeWeapon(best)
                     + " from inventory slot "
                     + inventorySlotLabel(best.inventorySlot())
                     + " into hotbar slot "
                     + (hotbarSlot + 1)
                     + "."
               );
            }
         }
      }

      private static void stopAttackingIfNeeded(String reason) {
         if (attacking) {
            attacking = false;
            activeWeaponLabel = "";
            sendInfo(reason);
         }
      }

      private static void announceInfoOnce(String key, String text) {
         if (!key.equals(lastStatusKey)) {
            lastStatusKey = key;
            sendInfo(text);
         }
      }

      private static void announceWarnOnce(String key, String text) {
         if (!key.equals(lastStatusKey)) {
            lastStatusKey = key;
            sendWarn(text);
         }
      }

      private static LivingEntity resolveTarget(Minecraft minecraft) {
         Player self = minecraft.player;
         String expectedName = currentLivid.entityName + " Livid";
         Player best = null;
         double bestDistance = Double.MAX_VALUE;

         for (Player candidate : minecraft.level.players()) {
            if (candidate != self && candidate.isAlive()) {
               String stripped = AutoM5.strip(candidate.getName().getString());
               if (stripped != null && stripped.equalsIgnoreCase(expectedName)) {
                  double distance = candidate.distanceToSqr(self);
                  if (distance < bestDistance) {
                     bestDistance = distance;
                     best = candidate;
                  }
               }
            }
         }

         return best;
      }

      private static void updateCurrentLivid(Minecraft minecraft) {
         if (minecraft.level != null && WorldSlab.chunkLoaded(minecraft.level, AutoM5.WOOL_LOCATION.getX(), AutoM5.WOOL_LOCATION.getZ())) {
            AutoM5.Aim.Livid byWool = AutoM5.Aim.Livid.byWool(minecraft.level.getBlockState(AutoM5.WOOL_LOCATION).getBlock());
            if (byWool != null) {
               currentLivid = byWool;
            }
         }
      }

      private static boolean isBossContext(Minecraft minecraft) {
         if (minecraft.level == null) {
            return false;
         } else {
            return AutoM5.isInF5OrM5() && WorldSlab.chunkLoaded(minecraft.level, AutoM5.WOOL_LOCATION.getX(), AutoM5.WOOL_LOCATION.getZ())
               ? AutoM5.Aim.Livid.byWool(minecraft.level.getBlockState(AutoM5.WOOL_LOCATION).getBlock()) != null
               : false;
         }
      }

      private static float lerp(float current, float target, float factor) {
         return current + (target - current) * factor;
      }

      private static float lerpAngle(float current, float target, float factor) {
         return current + normalizeAngle(target - current) * factor;
      }

      private static float normalizeAngle(float angle) {
         float normalized = angle % 360.0F;
         if (normalized > 180.0F) {
            normalized -= 360.0F;
         }

         if (normalized < -180.0F) {
            normalized += 360.0F;
         }

         return normalized;
      }

      private static String describeWeapon(WeaponCandidate candidate) {
         StringBuilder builder = new StringBuilder(candidate.type().displayName);
         if (candidate.chimeraLevel() > 0) {
            builder.append(" (Chimera ").append(toRoman(candidate.chimeraLevel())).append(')');
         }

         return builder.toString();
      }

      private static String targetLabel(LivingEntity target) {
         String stripped = AutoM5.strip(target.getName().getString());
         return stripped != null && !stripped.isBlank() ? stripped : currentLivid.entityName + " Livid";
      }

      private static String inventorySlotLabel(int slot) {
         return Integer.toString(slot < 9 ? slot + 1 : slot - 8);
      }

      private static String toRoman(int value) {
         return switch (Math.max(0, Math.min(10, value))) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            case 6 -> "VI";
            case 7 -> "VII";
            case 8 -> "VIII";
            case 9 -> "IX";
            case 10 -> "X";
            default -> "0";
         };
      }

      private static void sendInfo(String text) {
         Logger.info("auto m5 aim: " + text);
      }

      private static void sendWarn(String text) {
         Chat.warn("Auto M5: " + text);
      }

      private static void sendSuccess(String text) {
         Logger.info("auto m5 aim: " + text);
      }

      private static enum Livid {
         VENDETTA("Vendetta", Blocks.WHITE_WOOL),
         CROSSED("Crossed", Blocks.MAGENTA_WOOL),
         ARCADE("Arcade", Blocks.YELLOW_WOOL),
         SMILE("Smile", Blocks.LIME_WOOL),
         DOCTOR("Doctor", Blocks.GRAY_WOOL),
         PURPLE("Purple", Blocks.PURPLE_WOOL),
         SCREAM("Scream", Blocks.BLUE_WOOL),
         FROG("Frog", Blocks.GREEN_WOOL),
         HOCKEY("Hockey", Blocks.RED_WOOL);

         private final String entityName;
         private final Block wool;

         private Livid(String entityName, Block wool) {
            this.entityName = entityName;
            this.wool = wool;
         }

         private static AutoM5.Aim.Livid byWool(Block block) {
            for (AutoM5.Aim.Livid livid : values()) {
               if (livid.wool == block) {
                  return livid;
               }
            }

            return null;
         }
      }
   }

   private static final class AutoBuff {
      private static final Pattern TARGET_CHESTPLATE_REGEX = Pattern.compile("ancient storm's chestplate(?:\\b|$)");
      private static final int START_DELAY_TICKS = 60;
      private static final int WARDROBE_PIECE_ROWS = 4;
      private static final int WARDROBE_SLOT_START = 36;
      private static final int WARDROBE_SLOT_END = 44;
      private static final int PREVIOUS_PAGE_SLOT = 45;
      private static final int NEXT_PAGE_SLOT = 53;
      private static final int PAGE_ACTION_DELAY_TICKS = 2;
      private static final int CLOSE_DELAY_TICKS = 1;
      private static final int OPEN_TIMEOUT_TICKS = 40;
      private static boolean bossActive;
      private static boolean queuedStart;
      private static boolean ranThisBoss;
      private static boolean manualTriggerActive;
      private static boolean forceArmorSwapThisRun;
      private static boolean forceBuffThisRun;
      private static boolean forceWeaponPrepThisRun;
      private static boolean buffSwapSessionActive;
      private static boolean openedWardrobeByFeature;
      private static int startQueuedTick = Integer.MIN_VALUE;
      private static int nextActionTick = Integer.MIN_VALUE;
      private static int openDeadlineTick = Integer.MIN_VALUE;
      private static AutoM5.AutoBuff.BuffStage stage = AutoM5.AutoBuff.BuffStage.IDLE;
      private static final EnumSet<AutoM5.AutoBuff.BuffItem> reportedHotbarBuffItems = EnumSet.noneOf(AutoM5.AutoBuff.BuffItem.class);
      private static final EnumSet<AutoM5.AutoBuff.BuffItem> reportedMissingBuffItems = EnumSet.noneOf(AutoM5.AutoBuff.BuffItem.class);
      private static final EnumSet<AutoM5.AutoBuff.BuffItem> reportedSkippedBuffItems = EnumSet.noneOf(AutoM5.AutoBuff.BuffItem.class);
      private static boolean reportedHotbarWeapon;
      private static boolean reportedMissingWeapon;
      private static boolean reportedSkippedWeapon;

      private static void onChatMessagePlain(String plain) {
         if (plain != null && !plain.isBlank()) {
            if (AutoM5.LIVID_END_REGEX.matcher(plain).matches()) {
               clearState(Minecraft.getInstance(), true);
            } else if (AutoM5Module.on() && AutoM5.LIVID_START_REGEX.matcher(plain).matches()) {
               bossActive = true;
               queuedStart = false;
               ranThisBoss = false;
               manualTriggerActive = false;
               forceArmorSwapThisRun = false;
               forceBuffThisRun = false;
               forceWeaponPrepThisRun = false;
               buffSwapSessionActive = false;
               openedWardrobeByFeature = false;
               stage = AutoM5.AutoBuff.BuffStage.IDLE;
               resetBuffPrepReports();
               startQueuedTick = Integer.MIN_VALUE;
               nextActionTick = Integer.MIN_VALUE;
               openDeadlineTick = Integer.MIN_VALUE;
            }
         }
      }

      private static int triggerManualSwap() {
         if (!AutoM5Module.on()) {
            sendWarn("Enable Auto M5 before using the armour swap.");
            return 0;
         } else {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player == null || minecraft.gameMode == null) {
               sendWarn("You need to be in game to swap armor.");
               return 0;
            } else if (stage != AutoM5.AutoBuff.BuffStage.IDLE || queuedStart) {
               sendWarn("An armor swap is already running.");
               return 0;
            } else if (isDesiredChestplateEquipped(minecraft.player) && !AutoM5Module.buff()) {
               sendWarn("Ancient Storm's Chestplate is already equipped.");
               return 0;
            } else {
               manualTriggerActive = true;
               forceArmorSwapThisRun = true;
               forceBuffThisRun = false;
               forceWeaponPrepThisRun = false;
               buffSwapSessionActive = false;
               bossActive = true;
               queuedStart = true;
               ranThisBoss = false;
               openedWardrobeByFeature = false;
               startQueuedTick = minecraft.player.tickCount;
               nextActionTick = Integer.MIN_VALUE;
               openDeadlineTick = Integer.MIN_VALUE;
               stage = AutoM5.AutoBuff.BuffStage.IDLE;
               resetBuffPrepReports();
               sendSuccess("Manual armor swap armed.");
               return 1;
            }
         }
      }

      private static void onEndTick(Minecraft minecraft) {
         if (shouldTick()) {
            if (minecraft.level != null && minecraft.player != null && minecraft.gameMode != null) {
               if (!manualTriggerActive && !isBossContext(minecraft)) {
                  clearState(minecraft, false);
               } else {
                  switch (stage) {
                     case WAIT_FOR_WARDROBE_OPEN:
                        tickWaitForWardrobeOpen(minecraft);
                        return;
                     case REWIND_TO_FIRST_PAGE:
                        tickRewindToFirstPage(minecraft);
                        return;
                     case SCAN_PAGES:
                        tickScanPages(minecraft);
                        return;
                     case WAIT_TO_CLOSE:
                        tickWaitToClose(minecraft);
                        return;
                     case WAIT_FOR_BUFF_SWAP:
                        tickWaitForBuffSwap(minecraft);
                        return;
                     default:
                        if (queuedStart && !ranThisBoss && bossActive) {
                           int tick = minecraft.player.tickCount;
                           if (startQueuedTick == Integer.MIN_VALUE) {
                              startQueuedTick = tick + 60;
                           } else if (tick >= startQueuedTick) {
                              boolean shouldArmorSwap = shouldRunArmorSwap(minecraft.player);
                              if (!shouldArmorSwap && !shouldRunBuffPrep() && !shouldRunWeaponPrep()) {
                                 clearState(minecraft, false);
                                 ranThisBoss = true;
                              } else if (!shouldArmorSwap) {
                                 startBuffPrepOrFinish(minecraft);
                              } else if (isWardrobeScreen(minecraft)) {
                                 stage = AutoM5.AutoBuff.BuffStage.REWIND_TO_FIRST_PAGE;
                                 nextActionTick = tick;
                              } else if (minecraft.screen == null && minecraft.getConnection() != null) {
                                 minecraft.getConnection().sendCommand("wardrobe");
                                 stage = AutoM5.AutoBuff.BuffStage.WAIT_FOR_WARDROBE_OPEN;
                                 openedWardrobeByFeature = true;
                                 nextActionTick = tick + 1;
                                 openDeadlineTick = tick + 40;
                              }
                           }
                        }
                  }
               }
            }
         }
      }

      private static void reset() {
         clearState(Minecraft.getInstance(), true);
      }

      private static boolean isBusy() {
         return queuedStart || stage != AutoM5.AutoBuff.BuffStage.IDLE || GuiInventorySwap.isBusy();
      }

      private static boolean beginCoordinatedPrep(Minecraft minecraft, boolean includeArmor, boolean includeBuff, boolean includeWeapon) {
         if (minecraft.player == null || minecraft.gameMode == null) {
            return false;
         } else if (isBusy()) {
            return true;
         } else if (!hasPendingPrepWork(minecraft.player, includeArmor, includeBuff, includeWeapon)) {
            forceArmorSwapThisRun = false;
            forceBuffThisRun = false;
            forceWeaponPrepThisRun = false;
            queuedStart = false;
            return false;
         } else {
            manualTriggerActive = false;
            bossActive = true;
            queuedStart = true;
            ranThisBoss = false;
            forceArmorSwapThisRun = includeArmor;
            forceBuffThisRun = includeBuff;
            forceWeaponPrepThisRun = includeWeapon;
            buffSwapSessionActive = false;
            openedWardrobeByFeature = false;
            startQueuedTick = minecraft.player.tickCount;
            nextActionTick = Integer.MIN_VALUE;
            openDeadlineTick = Integer.MIN_VALUE;
            stage = AutoM5.AutoBuff.BuffStage.IDLE;
            resetBuffPrepReports();
            return true;
         }
      }

      private static void tickWaitForWardrobeOpen(Minecraft minecraft) {
         if (minecraft.player != null) {
            int tick = minecraft.player.tickCount;
            if (tick >= nextActionTick) {
               if (isDesiredChestplateEquipped(minecraft.player)) {
                  clearState(minecraft, true);
                  ranThisBoss = true;
               } else if (isWardrobeScreen(minecraft)) {
                  stage = AutoM5.AutoBuff.BuffStage.REWIND_TO_FIRST_PAGE;
                  nextActionTick = tick;
               } else if (tick > openDeadlineTick) {
                  sendWarn("Could not open the wardrobe in time.");
                  clearState(minecraft, true);
                  ranThisBoss = true;
               }
            }
         }
      }

      private static void tickRewindToFirstPage(Minecraft minecraft) {
         if (minecraft.player != null && minecraft.player.tickCount >= nextActionTick) {
            if (!isWardrobeScreen(minecraft)) {
               sendWarn("The wardrobe closed before the armor swap finished.");
               clearState(minecraft, false);
               ranThisBoss = true;
            } else {
               int[] page = wardrobePage(minecraft);
               if (page != null) {
                  if (page[0] > 1) {
                     clickMenuSlot(minecraft, 45);
                     nextActionTick = minecraft.player.tickCount + 2;
                  } else {
                     stage = AutoM5.AutoBuff.BuffStage.SCAN_PAGES;
                     nextActionTick = minecraft.player.tickCount;
                  }
               }
            }
         }
      }

      private static void tickScanPages(Minecraft minecraft) {
         if (minecraft.player != null && minecraft.player.tickCount >= nextActionTick) {
            if (!isWardrobeScreen(minecraft)) {
               sendWarn("The wardrobe closed before the armor swap finished.");
               clearState(minecraft, false);
               ranThisBoss = true;
            } else {
               int[] page = wardrobePage(minecraft);
               if (page != null) {
                  int matchingSlot = findMatchingWardrobeSlot(minecraft, minecraft.player.containerMenu);
                  if (matchingSlot >= 0) {
                     clickMenuSlot(minecraft, matchingSlot);
                     stage = AutoM5.AutoBuff.BuffStage.WAIT_TO_CLOSE;
                     nextActionTick = minecraft.player.tickCount + 1;
                  } else if (page[0] < page[1]) {
                     clickMenuSlot(minecraft, 53);
                     nextActionTick = minecraft.player.tickCount + 2;
                  } else {
                     sendWarn("No wardrobe set has Ancient Storm's Chestplate.");
                     closeWardrobe(minecraft);
                     clearState(minecraft, false);
                     ranThisBoss = true;
                  }
               }
            }
         }
      }

      private static void tickWaitToClose(Minecraft minecraft) {
         if (minecraft.player != null && minecraft.player.tickCount >= nextActionTick) {
            closeWardrobe(minecraft);
            sendSuccess("Put on the wardrobe set with Ancient Storm's Chestplate.");
            openedWardrobeByFeature = false;
            forceArmorSwapThisRun = false;
            startBuffPrepOrFinish(minecraft);
         }
      }

      private static void tickWaitForBuffSwap(Minecraft minecraft) {
         if (!GuiInventorySwap.isBusy()) {
            startBuffPrepOrFinish(minecraft);
         }
      }

      // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
      // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
      private static void startBuffPrepOrFinish(Minecraft minecraft) {
         forceArmorSwapThisRun = false;
         if (!shouldRunBuffPrep() && !shouldRunWeaponPrep()) {
            clearState(minecraft, false);
            ranThisBoss = true;
         } else if (minecraft.player == null || minecraft.gameMode == null) {
            clearState(minecraft, false);
            ranThisBoss = true;
         } else if (GuiInventorySwap.isBusy()) {
            stage = AutoM5.AutoBuff.BuffStage.WAIT_FOR_BUFF_SWAP;
         } else {
            switch (startNextBuffItemSwap(minecraft).ordinal()) {
               case 0:
                  stage = AutoM5.AutoBuff.BuffStage.WAIT_FOR_BUFF_SWAP;
                  break;
               case 1:
               case 2:
                  closeBuffSwapSession(minecraft);
                  clearState(minecraft, false);
                  ranThisBoss = true;
            }
         }
      }

      private static BuffHotbarPrepResult startNextBuffItemSwap(Minecraft minecraft) {
         Player player = minecraft.player;

         for (AutoM5.AutoBuff.BuffItem buffItem : AutoM5.AutoBuff.BuffItem.values()) {
            if (findHotbarSlotForBuff(player, buffItem) >= 0) {
               if (reportedHotbarBuffItems.add(buffItem)) {
                  Logger.info("auto m5 buff prep skipped, item=" + buffItem.displayName + " reason=already in hotbar");
               }
            } else {
               int inventorySlot = findMainInventorySlotForBuff(player, buffItem);
               if (inventorySlot < 0) {
                  if (reportedMissingBuffItems.add(buffItem)) {
                     sendWarn(buffItem.displayName + " is not in your inventory.");
                  }
               } else {
                  int hotbarSlot = pickBuffHotbarDestinationSlot(player);
                  if (hotbarSlot < 0) {
                     if (reportedSkippedBuffItems.add(buffItem)) {
                        sendWarn("No free hotbar slot for " + buffItem.displayName + ".");
                     }
                  } else {
                     if (GuiInventorySwap.requestSwap(minecraft, inventorySlot, hotbarSlot, false)) {
                        buffSwapSessionActive = true;
                        return BuffHotbarPrepResult.STARTED;
                     }

                     if (reportedSkippedBuffItems.add(buffItem)) {
                        sendWarn("Could not move " + buffItem.displayName + " into your hotbar.");
                     }
                  }
               }
            }
         }

         return startWeaponPrepSwap(minecraft);
      }

      private static BuffHotbarPrepResult startWeaponPrepSwap(Minecraft minecraft) {
         if (shouldRunWeaponPrep() && minecraft.player != null) {
            forceWeaponPrepThisRun = false;
            WeaponCandidate best = AutoM5.Aim.findBestWeapon(minecraft.player);
            if (best == null) {
               if (!reportedMissingWeapon) {
                  reportedMissingWeapon = true;
                  sendWarn("No Claymore, Midas Sword or Hyperion in your inventory.");
               }

               return BuffHotbarPrepResult.DONE;
            } else if (best.isHotbar()) {
               if (!reportedHotbarWeapon) {
                  reportedHotbarWeapon = true;
                  Logger.info("auto m5 weapon prep skipped, weapon=" + AutoM5.Aim.describeWeapon(best) + " reason=already in hotbar");
               }

               return BuffHotbarPrepResult.DONE;
            } else {
               int hotbarSlot = pickBuffHotbarDestinationSlot(minecraft.player);
               if (hotbarSlot < 0) {
                  if (!reportedSkippedWeapon) {
                     reportedSkippedWeapon = true;
                     sendWarn("No free hotbar slot for " + AutoM5.Aim.describeWeapon(best) + ".");
                  }

                  return BuffHotbarPrepResult.DONE;
               } else if (!GuiInventorySwap.requestSwap(minecraft, best.inventorySlot(), hotbarSlot, false)) {
                  if (!reportedSkippedWeapon) {
                     reportedSkippedWeapon = true;
                     sendWarn("Could not move " + AutoM5.Aim.describeWeapon(best) + " into your hotbar.");
                  }

                  return BuffHotbarPrepResult.DONE;
               } else {
                  buffSwapSessionActive = true;
                  return BuffHotbarPrepResult.STARTED;
               }
            }
         } else {
            return BuffHotbarPrepResult.DONE;
         }
      }

      private static void closeBuffSwapSession(Minecraft minecraft) {
         if (buffSwapSessionActive && minecraft.player != null) {
            if (minecraft.screen instanceof InventoryScreen) {
               minecraft.player.closeContainer();
               minecraft.setScreen(null);
            }

            buffSwapSessionActive = false;
         }
      }

      private static int findMatchingWardrobeSlot(Minecraft minecraft, AbstractContainerMenu menu) {
         if (menu == null) {
            return -1;
         } else {
            for (int column = 0; column < 9; column++) {
               if (wardrobeColumnContainsTarget(menu, column)) {
                  return 36 + column;
               }
            }

            for (int slot = 36; slot <= 44; slot++) {
               if (slot >= 0 && slot < menu.slots.size() && wardrobeSelectorContainsTarget(minecraft, menu.getSlot(slot).getItem())) {
                  return slot;
               }
            }

            return -1;
         }
      }

      private static boolean wardrobeColumnContainsTarget(AbstractContainerMenu menu, int column) {
         if (menu != null && column >= 0 && column <= 8) {
            for (int row = 0; row < 4; row++) {
               int slot = column + row * 9;
               if (slot >= 0 && slot < menu.slots.size() && matchesTargetChestplateStack(menu.getSlot(slot).getItem())) {
                  return true;
               }
            }

            return false;
         } else {
            return false;
         }
      }

      private static boolean wardrobeSelectorContainsTarget(Minecraft minecraft, ItemStack stack) {
         if (matchesTargetChestplateStack(stack)) {
            return true;
         } else {
            TooltipContext tooltipContext = minecraft.level != null ? TooltipContext.of(minecraft.level) : TooltipContext.EMPTY;

            for (Component line : stack.getTooltipLines(tooltipContext, minecraft.player, Default.NORMAL)) {
               if (matchesTargetChestplateName(line.getString())) {
                  return true;
               }
            }

            return false;
         }
      }

      private static boolean matchesTargetChestplateStack(ItemStack stack) {
         if (stack != null && !stack.isEmpty()) {
            if (matchesTargetChestplateName(stack.getHoverName().getString())) {
               return true;
            } else {
               ItemLore lore = (ItemLore)stack.get(DataComponents.LORE);
               if (lore == null) {
                  return false;
               } else {
                  for (Component line : lore.lines()) {
                     if (matchesTargetChestplateName(line.getString())) {
                        return true;
                     }
                  }

                  return false;
               }
            }
         } else {
            return false;
         }
      }

      private static boolean isDesiredChestplateEquipped(Player player) {
         if (player == null) {
            return false;
         } else {
            ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
            return !chest.isEmpty() && matchesTargetChestplateName(chest.getHoverName().getString());
         }
      }

      private static boolean shouldRunArmorSwap(Player player) {
         return player != null && (forceArmorSwapThisRun || AutoM5Module.armorSwap()) && !isDesiredChestplateEquipped(player);
      }

      private static boolean shouldRunBuffPrep() {
         return forceBuffThisRun || AutoM5Module.buff();
      }

      private static boolean shouldRunWeaponPrep() {
         return forceWeaponPrepThisRun;
      }

      private static int findHotbarSlotForBuff(Player player, AutoM5.AutoBuff.BuffItem buffItem) {
         if (player == null) {
            return -1;
         } else {
            for (int slot = 0; slot < 9; slot++) {
               if (buffItem.matches(player.getInventory().getItem(slot))) {
                  return slot;
               }
            }

            return -1;
         }
      }

      private static int findMainInventorySlotForBuff(Player player, AutoM5.AutoBuff.BuffItem buffItem) {
         if (player == null) {
            return -1;
         } else {
            for (int slot = 9; slot < 36; slot++) {
               if (buffItem.matches(player.getInventory().getItem(slot))) {
                  return slot;
               }
            }

            return -1;
         }
      }

      private static int pickBuffHotbarDestinationSlot(Player player) {
         if (player == null) {
            return -1;
         } else {
            int fallback = -1;

            for (int slot = 0; slot < 9; slot++) {
               ItemStack stack = player.getInventory().getItem(slot);
               if (!isProtectedHotbarItem(stack) && !isBuffItem(stack)) {
                  if (stack.isEmpty()) {
                     return slot;
                  }

                  if (fallback < 0) {
                     fallback = slot;
                  }
               }
            }

            return fallback;
         }
      }

      private static boolean isProtectedHotbarItem(ItemStack stack) {
         return isLcmWeapon(stack) || AutoM5.isAspectOfTheVoid(stack);
      }

      private static boolean isBuffItem(ItemStack stack) {
         for (AutoM5.AutoBuff.BuffItem buffItem : AutoM5.AutoBuff.BuffItem.values()) {
            if (buffItem.matches(stack)) {
               return true;
            }
         }

         return false;
      }

      private static boolean isLcmWeapon(ItemStack stack) {
         if (stack != null && !stack.isEmpty()) {
            String skyblockId = ItemTags.skyblockId(stack);
            if (!skyblockId.isEmpty()) {
               String upper = skyblockId.toUpperCase(Locale.ROOT);
               if ("DARK_CLAYMORE".equals(upper) || "CLAYMORE".equals(upper) || "MIDAS_SWORD".equals(upper) || "HYPERION".equals(upper)) {
                  return true;
               }
            }

            String lowerName = AutoM5.normalisedText(stack.getHoverName().getString());
            if (lowerName.contains("claymore")) {
               return true;
            } else {
               return lowerName.contains("midas") && lowerName.contains("sword") ? true : lowerName.contains("hyperion");
            }
         } else {
            return false;
         }
      }

      private static boolean matchesTargetChestplateName(String text) {
         return TARGET_CHESTPLATE_REGEX.matcher(AutoM5.normalisedText(text)).find();
      }

      private static void clickMenuSlot(Minecraft minecraft, int slot) {
         if (minecraft.player != null && minecraft.gameMode != null) {
            if (slot >= 0 && slot < minecraft.player.containerMenu.slots.size()) {
               minecraft.gameMode.handleContainerInput(minecraft.player.containerMenu.containerId, slot, 0, ContainerInput.PICKUP, minecraft.player);
            }
         }
      }

      private static boolean isWardrobeScreen(Minecraft minecraft) {
         if (minecraft.player == null || minecraft.screen == null) {
            return false;
         } else {
            return minecraft.player.containerMenu == minecraft.player.inventoryMenu ? false : wardrobePage(minecraft) != null;
         }
      }

      private static int[] wardrobePage(Minecraft minecraft) {
         if (minecraft.screen == null) {
            return null;
         } else {
            String title = AutoM5.strip(minecraft.screen.getTitle().getString());
            return !Wardrobe.isWardrobeTitle(title) ? null : Wardrobe.pagesIn(title);
         }
      }

      private static void closeWardrobe(Minecraft minecraft) {
         if (minecraft.player != null) {
            if (openedWardrobeByFeature || isWardrobeScreen(minecraft)) {
               minecraft.player.closeContainer();
               if (minecraft.screen != null) {
                  minecraft.setScreen(null);
               }
            }
         }
      }

      private static boolean shouldTick() {
         return AutoM5Module.on() || queuedStart || stage != AutoM5.AutoBuff.BuffStage.IDLE;
      }

      private static void resetBuffPrepReports() {
         reportedHotbarBuffItems.clear();
         reportedMissingBuffItems.clear();
         reportedSkippedBuffItems.clear();
         reportedHotbarWeapon = false;
         reportedMissingWeapon = false;
         reportedSkippedWeapon = false;
      }

      private static boolean hasPendingPrepWork(Player player, boolean includeArmor, boolean includeBuff, boolean includeWeapon) {
         return includeArmor && shouldRunArmorSwap(player) || includeBuff && needsAnyBuffPrep(player) || includeWeapon && needsWeaponPrep(player);
      }

      private static boolean needsAnyBuffPrep(Player player) {
         if (player == null) {
            return false;
         } else {
            for (AutoM5.AutoBuff.BuffItem buffItem : AutoM5.AutoBuff.BuffItem.values()) {
               if (findHotbarSlotForBuff(player, buffItem) < 0 && findMainInventorySlotForBuff(player, buffItem) >= 0) {
                  return true;
               }
            }

            return false;
         }
      }

      private static boolean needsWeaponPrep(Player player) {
         if (!(player instanceof LocalPlayer localPlayer)) {
            return false;
         } else {
            WeaponCandidate best = AutoM5.Aim.findBestWeapon(localPlayer);
            return best != null && !best.isHotbar();
         }
      }

      private static void clearState(Minecraft minecraft, boolean closeIfOpened) {
         if (closeIfOpened && openedWardrobeByFeature) {
            closeWardrobe(minecraft);
         }

         bossActive = false;
         queuedStart = false;
         manualTriggerActive = false;
         forceArmorSwapThisRun = false;
         forceBuffThisRun = false;
         forceWeaponPrepThisRun = false;
         buffSwapSessionActive = false;
         openedWardrobeByFeature = false;
         startQueuedTick = Integer.MIN_VALUE;
         nextActionTick = Integer.MIN_VALUE;
         openDeadlineTick = Integer.MIN_VALUE;
         stage = AutoM5.AutoBuff.BuffStage.IDLE;
         resetBuffPrepReports();
      }

      private static boolean isBossContext(Minecraft minecraft) {
         if (minecraft.level != null && AutoM5.isInF5OrM5()) {
            return !WorldSlab.chunkLoaded(minecraft.level, AutoM5.WOOL_LOCATION.getX(), AutoM5.WOOL_LOCATION.getZ())
               ? false
               : isLividWool(minecraft.level.getBlockState(AutoM5.WOOL_LOCATION).getBlock());
         } else {
            return false;
         }
      }

      private static boolean isLividWool(Block block) {
         return block == Blocks.WHITE_WOOL
            || block == Blocks.MAGENTA_WOOL
            || block == Blocks.YELLOW_WOOL
            || block == Blocks.LIME_WOOL
            || block == Blocks.GRAY_WOOL
            || block == Blocks.PURPLE_WOOL
            || block == Blocks.BLUE_WOOL
            || block == Blocks.GREEN_WOOL
            || block == Blocks.RED_WOOL;
      }

      private static void sendWarn(String text) {
         Chat.warn("Auto M5: " + text);
      }

      private static void sendSuccess(String text) {
         Chat.send("Auto M5: " + text);
      }

      private static enum BuffItem {
         RAGNAROCK("Ragnarock", new String[]{"RAGNAROCK_AXE", "RAGNAROK_AXE"}, new String[]{"ragnarock axe", "ragnarok axe", "ragnarock", "ragnarok"}),
         TUBA("Tuba", new String[]{"WEIRD_TUBA", "WEIRDER_TUBA"}, new String[]{"weird tuba", "weirder tuba", "tuba"}),
         POWER_ORB(
            "Power Orb",
            new String[]{"RADIANT_POWER_ORB", "MANA_FLUX_POWER_ORB", "OVERFLUX_POWER_ORB", "PLASMAFLUX_POWER_ORB"},
            new String[]{"radiant power orb", "mana flux power orb", "overflux power orb", "plasmaflux power orb"}
         ),
         SWORD_OF_BAD_HEALTH("Sword Of Bad Health", new String[]{"SWORD_OF_BAD_HEALTH"}, new String[]{"sword of bad health"});

         private final String displayName;
         private final String[] skyblockIds;
         private final String[] nameFragments;

         private BuffItem(String displayName, String[] skyblockIds, String[] nameFragments) {
            this.displayName = displayName;
            this.skyblockIds = skyblockIds;
            this.nameFragments = nameFragments;
         }

         private boolean matches(ItemStack stack) {
            if (stack != null && !stack.isEmpty()) {
               String skyblockId = ItemTags.skyblockId(stack);
               if (!skyblockId.isEmpty()) {
                  for (String candidate : this.skyblockIds) {
                     if (candidate.equalsIgnoreCase(skyblockId)) {
                        return true;
                     }
                  }
               }

               String lowerName = AutoM5.normalisedText(stack.getHoverName().getString());

               for (String fragment : this.nameFragments) {
                  if (lowerName.contains(fragment)) {
                     return true;
                  }
               }

               return false;
            } else {
               return false;
            }
         }
      }

      private static enum BuffStage {
         IDLE,
         WAIT_FOR_WARDROBE_OPEN,
         REWIND_TO_FIRST_PAGE,
         SCAN_PAGES,
         WAIT_TO_CLOSE,
         WAIT_FOR_BUFF_SWAP;
      }
   }

   private static final class AutoMid {
      private static final BlockPos[] TARGET_POSITIONS = new BlockPos[]{new BlockPos(8, 68, 0), new BlockPos(5, 69, 42)};
      private static final String[] TARGET_LABELS = new String[]{"8 68 0", "5 69 42"};
      private static final double MAX_ETHER_RANGE = 72.0;
      private static final int MAX_START_WINDOW_TICKS = 80;
      private static final int TELEPORT_AWAIT_TICKS = 20;
      private static final double TARGET_POSITION_TOLERANCE = 0.5;
      private static final double LEGACY_SNEAK_EYE_HEIGHT = 1.54F;
      private static final double TARGET_FACE_HORIZONTAL_BIAS = 0.06;
      private static final double TARGET_FACE_CLAMP_INSET = 0.1;
      private static final double TARGET_FACE_Y_EPSILON = 0.001;
      private static boolean bossActive;
      private static boolean queuedStart;
      private static boolean sequenceDoneThisBoss;
      private static boolean sneakPressedByFeature;
      private static boolean sneakKeyForcedByFeature;
      private static int startQueuedTick = Integer.MIN_VALUE;
      private static int stageTick = Integer.MIN_VALUE;
      private static int stageDeadlineTick = Integer.MIN_VALUE;
      private static int nextRetryTick = Integer.MIN_VALUE;
      private static int previousSlot = -1;
      private static int targetSlot = -1;
      private static int currentHop;
      private static String lastBlockerKey = "";
      private static Vec3 clickStartPos;
      private static AutoM5.AutoMid.RunStage stage = AutoM5.AutoMid.RunStage.IDLE;

      private static void onChatMessagePlain(String plain) {
         if (plain != null && !plain.isBlank()) {
            if (AutoM5.LIVID_END_REGEX.matcher(plain).matches()) {
               clearBossRunState();
            } else if (AutoM5Module.autoMidOn() && AutoM5.LIVID_START_REGEX.matcher(plain).matches()) {
               bossActive = true;
               sequenceDoneThisBoss = false;
               queuedStart = true;
               currentHop = 0;
               startQueuedTick = currentTick();
               nextRetryTick = Integer.MIN_VALUE;
               lastBlockerKey = "";
            }
         }
      }

      private static void onEndTick(Minecraft minecraft) {
         if (shouldTick()) {
            if (minecraft.level != null && minecraft.player != null && minecraft.gameMode != null) {
               if (stage == AutoM5.AutoMid.RunStage.WAIT_FOR_RESTORE) {
                  handleRestore(minecraft);
               } else if (isAtMid(minecraft.player)) {
                  if (stage != AutoM5.AutoMid.RunStage.IDLE) {
                     restoreAndIdle(minecraft);
                  }

                  queuedStart = false;
                  sequenceDoneThisBoss = true;
                  nextRetryTick = Integer.MIN_VALUE;
               } else if (stage == AutoM5.AutoMid.RunStage.WAIT_FOR_AIM) {
                  if (minecraft.player.tickCount > stageTick) {
                     maintainAimAndSneak(minecraft);
                     if (!hasSentSneak(minecraft.player)) {
                        stageTick = minecraft.player.tickCount;
                     } else {
                        stage = AutoM5.AutoMid.RunStage.WAIT_FOR_CLICK;
                        stageTick = minecraft.player.tickCount;
                     }
                  }
               } else if (stage == AutoM5.AutoMid.RunStage.WAIT_FOR_CLICK) {
                  if (minecraft.player.tickCount > stageTick) {
                     maintainAimAndSneak(minecraft);
                     if (!hasSentSneak(minecraft.player)) {
                        sendWarn("Sneak dropped before click. Re-entering crouched aim wait.");
                        stage = AutoM5.AutoMid.RunStage.WAIT_FOR_AIM;
                        stageTick = minecraft.player.tickCount;
                     } else {
                        clickTarget(minecraft);
                     }
                  }
               } else if (stage != AutoM5.AutoMid.RunStage.WAIT_FOR_NEXT_HOP) {
                  int tick = minecraft.player.tickCount;
                  if (bossActive
                     && !queuedStart
                     && stage == AutoM5.AutoMid.RunStage.IDLE
                     && !sequenceDoneThisBoss
                     && nextRetryTick != Integer.MIN_VALUE
                     && tick >= nextRetryTick) {
                     queuedStart = true;
                     currentHop = 0;
                     startQueuedTick = tick;
                     nextRetryTick = Integer.MIN_VALUE;
                     lastBlockerKey = "";
                  }

                  if (queuedStart && !sequenceDoneThisBoss && bossActive) {
                     if (startQueuedTick == Integer.MIN_VALUE || tick >= startQueuedTick) {
                        if (startQueuedTick != Integer.MIN_VALUE && tick - startQueuedTick > 80) {
                           scheduleRetry(tick);
                        } else {
                           skipInitialHopIfAlreadyThere(minecraft.player);
                           ReadyCheck ready = checkReady(minecraft);
                           if (ready != ReadyCheck.READY) {
                              noteBlocker(ready);
                           } else {
                              lastBlockerKey = "";
                              int aotvSlot = findAotvHotbarSlot(minecraft.player);
                              targetSlot = aotvSlot;
                              int currentSlot = minecraft.player.getInventory().getSelectedSlot();
                              if (stage == AutoM5.AutoMid.RunStage.WAIT_FOR_SWAP) {
                                 if (tick > stageTick) {
                                    prepareAimAndSneak(minecraft);
                                 }
                              } else if (currentSlot == aotvSlot) {
                                 prepareAimAndSneak(minecraft);
                              } else {
                                 if (previousSlot == -1) {
                                    previousSlot = currentSlot;
                                 }

                                 swapToSlot(minecraft, aotvSlot);
                                 stage = AutoM5.AutoMid.RunStage.WAIT_FOR_SWAP;
                                 stageTick = tick;
                              }
                           }
                        }
                     }
                  }
               } else if (minecraft.player.tickCount > stageTick) {
                  prepareAimAndSneak(minecraft);
               }
            }
         }
      }

      private static void reset() {
         clearBossRunState();
      }

      private static void clearBossRunState() {
         releaseSneak(Minecraft.getInstance());
         bossActive = false;
         queuedStart = false;
         sequenceDoneThisBoss = false;
         sneakPressedByFeature = false;
         startQueuedTick = Integer.MIN_VALUE;
         stageTick = Integer.MIN_VALUE;
         stageDeadlineTick = Integer.MIN_VALUE;
         nextRetryTick = Integer.MIN_VALUE;
         previousSlot = -1;
         targetSlot = -1;
         currentHop = 0;
         lastBlockerKey = "";
         clearTeleportTracking();
         stage = AutoM5.AutoMid.RunStage.IDLE;
      }

      private static boolean shouldTick() {
         return AutoM5Module.autoMidOn() || queuedStart || stage != AutoM5.AutoMid.RunStage.IDLE;
      }

      private static void handleRestore(Minecraft minecraft) {
         if (minecraft.player != null && minecraft.gameMode != null) {
            if (minecraft.player.tickCount > stageTick) {
               if (isStandingOnTargetTop(minecraft.player, currentTargetPos())) {
                  logSuccessfulTeleportLanding(minecraft);
                  if (hasNextHop()) {
                     currentHop++;
                     releaseSneak(minecraft);
                     stage = AutoM5.AutoMid.RunStage.WAIT_FOR_NEXT_HOP;
                     stageTick = minecraft.player.tickCount;
                  } else {
                     sequenceDoneThisBoss = true;
                     nextRetryTick = Integer.MIN_VALUE;
                     restoreAndIdle(minecraft);
                  }
               } else if (minecraft.player.tickCount > stageDeadlineTick) {
                  logFailedTeleportLanding(minecraft);
                  restoreAndIdle(minecraft);
                  scheduleRetry(minecraft.player.tickCount);
               }
            }
         }
      }

      private static ReadyCheck checkReady(Minecraft minecraft) {
         if (minecraft.player == null || minecraft.level == null) {
            return ReadyCheck.READY;
         } else if (minecraft.player.isSpectator()) {
            return ReadyCheck.SPECTATOR;
         } else if (!isInDungeons()) {
            return ReadyCheck.NOT_IN_DUNGEONS;
         } else if (!AutoM5.isInF5OrM5()) {
            return ReadyCheck.NOT_IN_F5_OR_M5;
         } else if (minecraft.screen != null) {
            return ReadyCheck.SCREEN_OPEN;
         } else {
            BlockPos target = currentTargetPos();
            if (!WorldSlab.chunkLoaded(minecraft.level, target.getX(), target.getZ())) {
               return ReadyCheck.TARGET_CHUNK_UNLOADED;
            } else if (minecraft.level.getBlockState(currentTargetPos()).isAir()) {
               return ReadyCheck.TARGET_BLOCK_AIR;
            } else if (sneakEyePosition(minecraft.player).distanceToSqr(currentTargetHitVec()) > 5184.0) {
               return ReadyCheck.TARGET_OUT_OF_RANGE;
            } else {
               return findAotvHotbarSlot(minecraft.player) < 0 ? ReadyCheck.AOTV_MISSING : ReadyCheck.READY;
            }
         }
      }

      // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
      // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
      private static void noteBlocker(ReadyCheck ready) {
         if (ready != ReadyCheck.READY && !ready.key.equals(lastBlockerKey)) {
            lastBlockerKey = ready.key;
            switch (ready.ordinal()) {
               case 4:
                  sendWarn("Target chunk for hop " + hopLabel() + " at " + currentTargetLabel() + " is not loaded yet.");
                  break;
               case 5:
                  sendWarn("Target block for hop " + hopLabel() + " at " + currentTargetLabel() + " is air.");
                  break;
               case 6:
                  sendWarn("Move within 72 blocks of hop " + hopLabel() + " target " + currentTargetLabel() + " from crouch eye height.");
                  break;
               default:
                  sendWarn(ready.message);
            }
         }
      }

      private static void prepareAimAndSneak(Minecraft minecraft) {
         if (minecraft.player != null) {
            maintainAimAndSneak(minecraft);
            stage = AutoM5.AutoMid.RunStage.WAIT_FOR_AIM;
            stageTick = minecraft.player.tickCount;
         }
      }

      private static void clickTarget(Minecraft minecraft) {
         if (minecraft.player != null && minecraft.gameMode != null) {
            float[] rotation = targetRotation(minecraft.player);
            minecraft.player.setYRot(rotation[0]);
            minecraft.player.setXRot(rotation[1]);
            minecraft.player.setYHeadRot(rotation[0]);
            beginTeleportTracking(minecraft.player);
            interactBlock(minecraft, rotation[0], rotation[1]);
            boolean finalHop = !hasNextHop();
            queuedStart = false;
            startQueuedTick = Integer.MIN_VALUE;
            stageTick = minecraft.player.tickCount;
            stageDeadlineTick = minecraft.player.tickCount + 20;
            stage = finalHop
               ? (
                  !sneakPressedByFeature && (previousSlot < 0 || previousSlot == targetSlot)
                     ? AutoM5.AutoMid.RunStage.IDLE
                     : AutoM5.AutoMid.RunStage.WAIT_FOR_RESTORE
               )
               : AutoM5.AutoMid.RunStage.WAIT_FOR_RESTORE;
            sequenceDoneThisBoss = false;
            lastBlockerKey = "";
            if (stage == AutoM5.AutoMid.RunStage.IDLE) {
               previousSlot = -1;
               targetSlot = -1;
               stageTick = Integer.MIN_VALUE;
               stageDeadlineTick = Integer.MIN_VALUE;
               clearTeleportTracking();
            }
         }
      }

      private static void interactBlock(Minecraft minecraft, float yaw, float pitch) {
         float packetPitch = Mth.clamp(pitch, -89.9F, 89.9F);
         AutoM5.enqueueUse(() -> {
            Minecraft client = Minecraft.getInstance();
            ClientLevel patt0$temp = client.level;
            if (patt0$temp instanceof ClientLevel && client.gameMode != null) {
               MultiPlayerGameModeAccessor gameMode = (MultiPlayerGameModeAccessor)client.gameMode;
               gameMode.ashfall$syncCarriedItem();
               gameMode.ashfall$startPrediction(patt0$temp, sequence -> new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, sequence, yaw, packetPitch));
            }
         });
      }

      private static int findAotvHotbarSlot(Player player) {
         for (int slot = 0; slot < 9; slot++) {
            if (AutoM5.isAspectOfTheVoid(player.getInventory().getItem(slot))) {
               return slot;
            }
         }

         return -1;
      }

      private static void swapToSlot(Minecraft minecraft, int slot) {
         if (minecraft.player != null && minecraft.gameMode != null) {
            minecraft.player.getInventory().setSelectedSlot(Math.max(0, Math.min(8, slot)));
            ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem();
         }
      }

      private static void pressSneak(Minecraft minecraft) {
         if (minecraft.player != null && minecraft.options != null) {
            if (!minecraft.options.keyShift.isDown()) {
               minecraft.options.keyShift.setDown(true);
               sneakKeyForcedByFeature = true;
            }

            sneakPressedByFeature = true;
         }
      }

      private static void releaseSneak(Minecraft minecraft) {
         if (sneakPressedByFeature && minecraft != null && minecraft.player != null) {
            if (sneakKeyForcedByFeature && minecraft.options != null) {
               minecraft.options.keyShift.setDown(false);
            }

            sneakKeyForcedByFeature = false;
            sneakPressedByFeature = false;
         }
      }

      private static Vec3 sneakEyePosition(Player player) {
         return new Vec3(player.getX(), player.getY() + 1.54F, player.getZ());
      }

      private static void skipInitialHopIfAlreadyThere(Player player) {
         if (player != null && currentHop == 0 && hasNextHop()) {
            if (isStandingOnTargetTop(player, currentTargetPos())) {
               currentHop++;
               lastBlockerKey = "";
            }
         }
      }

      private static void maintainAimAndSneak(Minecraft minecraft) {
         if (minecraft.player != null) {
            float[] rotation = targetRotation(minecraft.player);
            minecraft.player.setYRot(rotation[0]);
            minecraft.player.setXRot(rotation[1]);
            minecraft.player.setYHeadRot(rotation[0]);
            if (!minecraft.player.isShiftKeyDown()) {
               pressSneak(minecraft);
            }
         }
      }

      private static float[] targetRotation(LocalPlayer player) {
         float[] solved = RotationUtils.look(sneakEyePosition(player), currentTargetHitVec());
         return new float[]{RotationUtils.continuous(player, solved[0]), solved[1]};
      }

      private static boolean hasSentSneak(LocalPlayer player) {
         Input lastSent = player.getLastSentInput();
         return lastSent != null && lastSent.shift();
      }

      private static void beginTeleportTracking(Player player) {
         clickStartPos = player.position();
      }

      private static double movementDistanceSqrAfterClick(Minecraft minecraft) {
         return minecraft.player != null && clickStartPos != null ? minecraft.player.position().distanceToSqr(clickStartPos) : 0.0;
      }

      private static void logSuccessfulTeleportLanding(Minecraft minecraft) {
         double moved = Math.sqrt(movementDistanceSqrAfterClick(minecraft));
         sendSuccess(
            String.format(Locale.ROOT, "Hop %s TP check: landed within +/-0.5 of %s after moving %.2f blocks.", hopLabel(), currentTargetLabel(), moved)
         );
         clearTeleportTracking();
      }

      private static void logFailedTeleportLanding(Minecraft minecraft) {
         double moved = Math.sqrt(movementDistanceSqrAfterClick(minecraft));
         if (moved <= 0.001) {
            sendWarn(String.format(Locale.ROOT, "Hop %s TP check: player stayed at the original position after click.", hopLabel()));
         } else {
            sendWarn(
               String.format(
                  Locale.ROOT,
                  "Hop %s TP check: player moved %.2f blocks, but never reached +/-0.5 of %s within 1 second.",
                  hopLabel(),
                  moved,
                  currentTargetLabel()
               )
            );
         }

         clearTeleportTracking();
      }

      private static void clearTeleportTracking() {
         clickStartPos = null;
      }

      private static BlockPos currentTargetPos() {
         return TARGET_POSITIONS[Math.max(0, Math.min(currentHop, TARGET_POSITIONS.length - 1))];
      }

      private static boolean isStandingOnTargetTop(Player player, BlockPos targetPos) {
         Vec3 current = player.position();
         Vec3 target = targetStandingPos(targetPos);
         return Math.abs(current.x - target.x) <= 0.5 && Math.abs(current.y - target.y) <= 0.5 && Math.abs(current.z - target.z) <= 0.5;
      }

      private static Vec3 targetStandingPos(BlockPos pos) {
         return new Vec3(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
      }

      private static Vec3 currentTargetHitVec() {
         BlockPos pos = currentTargetPos();
         double centerX = pos.getX() + 0.5;
         double centerZ = pos.getZ() + 0.5;
         double hitY = pos.getY() + 1.0 - 0.001;
         LocalPlayer player = Minecraft.getInstance().player;
         if (player == null) {
            return new Vec3(centerX, hitY, centerZ);
         } else {
            Vec3 eye = sneakEyePosition(player);
            double deltaX = centerX - eye.x;
            double deltaZ = centerZ - eye.z;
            double horizontalLength = Math.sqrt(deltaX * deltaX + deltaZ * deltaZ);
            if (horizontalLength < 1.0E-6) {
               return new Vec3(centerX, hitY, centerZ);
            } else {
               double hitX = centerX - deltaX / horizontalLength * 0.06;
               double hitZ = centerZ - deltaZ / horizontalLength * 0.06;
               return new Vec3(Mth.clamp(hitX, pos.getX() + 0.1, pos.getX() + 1.0 - 0.1), hitY, Mth.clamp(hitZ, pos.getZ() + 0.1, pos.getZ() + 1.0 - 0.1));
            }
         }
      }

      private static String currentTargetLabel() {
         return TARGET_LABELS[Math.max(0, Math.min(currentHop, TARGET_LABELS.length - 1))];
      }

      private static String hopLabel() {
         return currentHop + 1 + "/" + TARGET_POSITIONS.length;
      }

      private static boolean hasNextHop() {
         return currentHop < TARGET_POSITIONS.length - 1;
      }

      private static boolean isInDungeons() {
         String area = LocationUtils.areaName();
         if (area != null && !area.isBlank()) {
            String lower = area.toLowerCase(Locale.ROOT);
            return lower.contains("catacombs") || lower.contains("dungeon");
         } else {
            return false;
         }
      }

      private static int currentTick() {
         LocalPlayer player = Minecraft.getInstance().player;
         return player != null ? player.tickCount : Integer.MIN_VALUE;
      }

      private static boolean isAtMid(Player player) {
         return player != null && isStandingOnTargetTop(player, TARGET_POSITIONS[TARGET_POSITIONS.length - 1]);
      }

      private static void restoreAndIdle(Minecraft minecraft) {
         releaseSneak(minecraft);
         if (previousSlot >= 0) {
            swapToSlot(minecraft, previousSlot);
            sendSuccess("Restored previous hotbar slot.");
         }

         previousSlot = -1;
         targetSlot = -1;
         clearTeleportTracking();
         stageTick = Integer.MIN_VALUE;
         stageDeadlineTick = Integer.MIN_VALUE;
         stage = AutoM5.AutoMid.RunStage.IDLE;
      }

      private static void scheduleRetry(int tick) {
         releaseSneak(Minecraft.getInstance());
         AutoM5.clearQueuedUses();
         queuedStart = false;
         startQueuedTick = Integer.MIN_VALUE;
         sneakPressedByFeature = false;
         stageTick = Integer.MIN_VALUE;
         stageDeadlineTick = Integer.MIN_VALUE;
         previousSlot = -1;
         targetSlot = -1;
         currentHop = 0;
         lastBlockerKey = "";
         clearTeleportTracking();
         stage = AutoM5.AutoMid.RunStage.IDLE;
         nextRetryTick = tick + 20;
      }

      private static void sendWarn(String text) {
         sendColored(text);
      }

      private static void sendSuccess(String text) {
         sendColored(text);
      }

      private static void sendColored(String text) {
      }

      private static enum RunStage {
         IDLE,
         WAIT_FOR_SWAP,
         WAIT_FOR_AIM,
         WAIT_FOR_CLICK,
         WAIT_FOR_NEXT_HOP,
         WAIT_FOR_RESTORE;
      }
   }

   private static final class BossFlow {
      private static final long LIVID_TOTAL_WINDOW_MS = 19500L;
      private static final long SWORD_OF_BAD_HEALTH_REMAINING_MS = 4500L;
      private static final long RAGNAROCK_REMAINING_MS = 4000L;
      private static final long PRESPAWN_STOP_REMAINING_MS = 500L;
      private static final int POST_PREP_ACTION_DELAY_TICKS = 2;
      private static boolean bossActive;
      private static boolean prepRequested;
      private static boolean prepComplete;
      private static boolean downwardEtherwarpDone;
      private static boolean powerOrbDone;
      private static boolean tubaDone;
      private static boolean swordDone;
      private static boolean ragnarockDone;
      private static boolean ragnarockWindowActive;
      private static boolean autoKillReleased;
      private static long bossStartAtMs;
      private static long nextPreSpawnClickAtMs;
      private static int nextActionTick = Integer.MIN_VALUE;
      private static final int DOWNWARD_SNEAK_WAIT_TICKS = 20;
      private static int downwardCrouchSince = Integer.MIN_VALUE;
      private static int downwardUsedTick = Integer.MIN_VALUE;

      private static void onChatMessagePlain(String plain) {
         if (plain != null && !plain.isBlank()) {
            if (AutoM5.LIVID_END_REGEX.matcher(plain).matches()) {
               reset();
            } else if (AutoM5Module.on() && AutoM5.LIVID_START_REGEX.matcher(plain).matches()) {
               bossActive = true;
               prepRequested = false;
               prepComplete = false;
               downwardEtherwarpDone = false;
               powerOrbDone = false;
               tubaDone = false;
               swordDone = false;
               ragnarockDone = false;
               ragnarockWindowActive = false;
               autoKillReleased = false;
               bossStartAtMs = System.currentTimeMillis();
               nextPreSpawnClickAtMs = 0L;
               nextActionTick = Integer.MIN_VALUE;
               downwardCrouchSince = Integer.MIN_VALUE;
               downwardUsedTick = Integer.MIN_VALUE;
               AutoM5.Aim.autoKillSuppressedBySequence = true;
            }
         }
      }

      private static void onEndTick(Minecraft minecraft) {
         AutoM5.Aim.autoKillSuppressedBySequence = bossActive && !autoKillReleased;
         if (bossActive) {
            if (minecraft.level != null && minecraft.player != null && minecraft.gameMode != null) {
               if (!AutoM5Module.on()) {
                  reset();
               } else {
                  int tick = minecraft.player.tickCount;
                  if (!prepComplete) {
                     if (AutoM5.AutoMid.isAtMid(minecraft.player)) {
                        if (!AutoM5.AutoBuff.isBusy()) {
                           if (prepRequested) {
                              prepComplete = true;
                              nextActionTick = tick;
                           } else {
                              prepRequested = true;
                              prepComplete = !AutoM5.AutoBuff.beginCoordinatedPrep(
                                 minecraft, AutoM5Module.armorSwap(), AutoM5Module.buff(), AutoM5Module.autoAim() || AutoM5Module.autoKill()
                              );
                              if (prepComplete) {
                                 nextActionTick = tick;
                              }
                           }
                        }
                     }
                  } else {
                     if (downwardUsedTick != Integer.MIN_VALUE && tick > downwardUsedTick) {
                        AutoM5.AutoMid.releaseSneak(minecraft);
                        downwardUsedTick = Integer.MIN_VALUE;
                     }

                     if (minecraft.screen == null) {
                        if (nextActionTick == Integer.MIN_VALUE || tick >= nextActionTick) {
                           if (!downwardEtherwarpDone) {
                              if (etherwarpDownAtMid(minecraft, tick)) {
                                 downwardEtherwarpDone = true;
                                 nextActionTick = tick + 2;
                              }
                           } else if (!powerOrbDone) {
                              powerOrbDone = true;
                              usePreparedItem(minecraft, AutoM5.AutoBuff.BuffItem.POWER_ORB, "Power Orb");
                              nextActionTick = tick + 2;
                           } else if (!tubaDone) {
                              tubaDone = true;
                              usePreparedItem(minecraft, AutoM5.AutoBuff.BuffItem.TUBA, "Tuba");
                              nextActionTick = tick + 2;
                           } else {
                              long remainingMs = remainingMillis();
                              if (!swordDone && remainingMs <= 4500L) {
                                 swordDone = true;
                                 usePreparedItem(minecraft, AutoM5.AutoBuff.BuffItem.SWORD_OF_BAD_HEALTH, "Sword Of Bad Health");
                                 nextActionTick = tick + 2;
                              } else if (!ragnarockDone && remainingMs <= 4000L) {
                                 ragnarockDone = true;
                                 ragnarockWindowActive = usePreparedItem(minecraft, AutoM5.AutoBuff.BuffItem.RAGNAROCK, "Ragnarock");
                                 nextActionTick = tick + 2;
                              } else if (ragnarockWindowActive && remainingMs > 500L && remainingMs <= 4000L) {
                                 runPreSpawnClicks(minecraft);
                              } else if (remainingMs <= 500L && remainingMs > 0L) {
                                 readyLcmWeapon(minecraft);
                              } else {
                                 if (!autoKillReleased && remainingMs <= 0L) {
                                    autoKillReleased = true;
                                    AutoM5.Aim.autoKillSuppressedBySequence = false;
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      private static void reset() {
         bossActive = false;
         prepRequested = false;
         prepComplete = false;
         downwardEtherwarpDone = false;
         powerOrbDone = false;
         tubaDone = false;
         swordDone = false;
         ragnarockDone = false;
         ragnarockWindowActive = false;
         autoKillReleased = false;
         bossStartAtMs = 0L;
         nextPreSpawnClickAtMs = 0L;
         nextActionTick = Integer.MIN_VALUE;
         if (downwardCrouchSince != Integer.MIN_VALUE || downwardUsedTick != Integer.MIN_VALUE) {
            AutoM5.AutoMid.releaseSneak(Minecraft.getInstance());
         }

         downwardCrouchSince = Integer.MIN_VALUE;
         downwardUsedTick = Integer.MIN_VALUE;
         AutoM5.Aim.autoKillSuppressedBySequence = false;
      }

      private static long remainingMillis() {
         return bossStartAtMs <= 0L ? Long.MAX_VALUE : 19500L - (System.currentTimeMillis() - bossStartAtMs);
      }

      private static boolean etherwarpDownAtMid(Minecraft minecraft, int tick) {
         if (minecraft.player == null) {
            return true;
         } else {
            int aotvSlot = AutoM5.AutoMid.findAotvHotbarSlot(minecraft.player);
            if (aotvSlot < 0) {
               AutoM5.AutoBuff.sendWarn("Aspect of the Void is not in the hotbar. Skipping the downward etherwarp.");
               return true;
            } else if (downwardCrouchSince == Integer.MIN_VALUE) {
               AutoM5.AutoMid.swapToSlot(minecraft, aotvSlot);
               AutoM5.AutoMid.pressSneak(minecraft);
               downwardCrouchSince = tick;
               return false;
            } else if (!AutoM5.AutoMid.hasSentSneak(minecraft.player)) {
               if (tick - downwardCrouchSince > 20) {
                  Logger.warn("auto m5 downward etherwarp gave up, the crouch never reached the server");
                  AutoM5.AutoMid.releaseSneak(minecraft);
                  downwardCrouchSince = Integer.MIN_VALUE;
                  return true;
               } else {
                  AutoM5.AutoMid.pressSneak(minecraft);
                  return false;
               }
            } else if (minecraft.player.getInventory().getSelectedSlot() != aotvSlot) {
               AutoM5.AutoMid.swapToSlot(minecraft, aotvSlot);
               return false;
            } else {
               float yaw = minecraft.player.getYRot();
               float pitch = 89.5F;
               minecraft.player.setXRot(pitch);
               minecraft.player.setYHeadRot(yaw);
               AutoM5.AutoMid.interactBlock(minecraft, yaw, pitch);
               downwardCrouchSince = Integer.MIN_VALUE;
               downwardUsedTick = tick;
               return true;
            }
         }
      }

      private static boolean usePreparedItem(Minecraft minecraft, AutoM5.AutoBuff.BuffItem buffItem, String label) {
         if (minecraft.player == null) {
            return false;
         } else {
            int hotbarSlot = AutoM5.AutoBuff.findHotbarSlotForBuff(minecraft.player, buffItem);
            if (hotbarSlot < 0) {
               AutoM5.AutoBuff.sendWarn(label + " is not in the hotbar. Skipping that step.");
               return false;
            } else {
               AutoM5.AutoMid.swapToSlot(minecraft, hotbarSlot);
               AutoM5.AutoMid.interactBlock(minecraft, minecraft.player.getYRot(), minecraft.player.getXRot());
               return true;
            }
         }
      }

      private static void runPreSpawnClicks(Minecraft minecraft) {
         if (minecraft.player != null && minecraft.screen == null) {
            AutoM5.Aim.updateCurrentLivid(minecraft);
            LivingEntity target = AutoM5.Aim.getCurrentTarget(minecraft);
            if (target != null && target.isAlive()) {
               AutoM5.Aim.aimAt(minecraft.player, target);
               long now = System.currentTimeMillis();
               if (now >= nextPreSpawnClickAtMs) {
                  AutoM5.Aim.attackTarget(minecraft, target);
                  nextPreSpawnClickAtMs = now + AutoM5.Aim.nextHumanizedClickDelayMs();
               }
            }
         }
      }

      private static void readyLcmWeapon(Minecraft minecraft) {
         if (minecraft.player != null && AutoM5.Aim.findBestWeapon(minecraft.player) != null) {
            AutoM5.Aim.ensureBestWeaponReady(minecraft);
         }
      }
   }
}
