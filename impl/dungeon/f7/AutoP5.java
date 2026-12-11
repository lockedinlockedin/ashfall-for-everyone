package com.notmeower.client.impl.dungeon.f7;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.HandleKeybindsEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.dungeons.AutoP5Module;
import com.notmeower.client.mixin.AccessorMinecraft;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;

public final class AutoP5 {
   private static final Pattern SPAWNING_LINE = Pattern.compile("(?i)^\\S+\\s+is\\s+spawning.*");
   private static final String NECRON_P5_LINE = "[BOSS] Necron: All this, for nothing...";
   private static final String[] DRAG_DEATH_MESSAGES = new String[]{
      "[BOSS] Wither King: Oh, this one hurts!",
      "[BOSS] Wither King: My soul is disposable.",
      "[BOSS] Wither King: I have more of those.",
      "[BOSS] Wither King: Futile.",
      "[BOSS] Wither King: You just made a terrible mistake!",
      "[BOSS] Wither King: I am not impressed.",
      "[BOSS] Wither King: Your skills have faded humans."
   };
   private static final double[][] DRAGON_MARKERS = new double[][]{{56.0, 126.0}, {26.0, 59.0}, {86.0, 56.0}, {26.0, 94.0}, {85.0, 94.0}};
   private static final String[] DRAGON_MARKER_NAMES = new String[]{"Purple", "Red", "Orange", "Green", "Blue"};
   private static final Map<String, List<AutoP5.DragonWaypoint>> DRAGON_LOCATIONS = Map.of(
      "Red",
      List.of(debuffStand(28.0, 6.0, 56.0)),
      "Orange",
      List.of(debuffStand(82.5, 6.0, 57.5)),
      "Blue",
      List.of(debuffStand(82.5, 6.0, 97.5)),
      "Purple",
      List.of(debuffStand(56.5, 8.0, 123.5)),
      "Green",
      List.of(debuffStand(27.0, 6.0, 91.5)),
      "Middle",
      List.of(middleStand(54.5, 5.0, 76.5))
   );
   private static final Map<String, AutoP5.DragonPrio> DRAGON_INFO = Map.of(
      "Purple",
      new AutoP5.DragonPrio("Purple", 0, 4, "§d"),
      "Blue",
      new AutoP5.DragonPrio("Blue", 1, 0, "§b"),
      "Red",
      new AutoP5.DragonPrio("Red", 2, 1, "§c"),
      "Green",
      new AutoP5.DragonPrio("Green", 3, 2, "§a"),
      "Orange",
      new AutoP5.DragonPrio("Orange", 4, 3, "§6")
   );
   private static final Pattern TAB_CLASS = Pattern.compile("\\((Archer|Berserk(?:er)?|Healer|Mage|Tank)\\b");
   private static final AutoP5 LISTENER = new AutoP5();
   private static volatile boolean inP5;
   private static boolean redSpawning;
   private static boolean orangeSpawning;
   private static boolean blueSpawning;
   private static boolean purpleSpawning;
   private static boolean greenSpawning;
   private static AutoP5.DragonPrio[] drags = new AutoP5.DragonPrio[2];
   private static boolean iceSprayCounterActive;
   private static int iceSprayTicksRemaining;
   private static boolean waitingIceSprayRightClick;
   private static int waitingIceSprayTicks;
   private static boolean lastBreathCharged;
   private static int lastBreathCharge;
   private static final List<AutoP5.Pending> SCHEDULED = new ArrayList();
   private static boolean stopKeyWasDown;
   private static boolean useTapPending;
   private static int useTapTick;

   private static AutoP5.DragonWaypoint debuffStand(double x, double y, double z) {
      return new AutoP5.DragonWaypoint(x, y, z, true, true, false, 0.0F, 0.0F, true);
   }

   private static AutoP5.DragonWaypoint middleStand(double x, double y, double z) {
      return new AutoP5.DragonWaypoint(x, y, z, true, true, true, 0.0F, 0.0F, false);
   }

   private AutoP5() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static void forceStopPathfinding() {
      if (AutoP5Pathfinder.isActive()) {
         AutoP5Pathfinder.cancelPath();
         Toasts.warn("Auto P5", "Pathfinding stopped");
      }
   }

   private static void pollStopKey(Minecraft minecraft) {
      boolean down = minecraft.screen == null && AutoP5Module.stopPathKeyDown(minecraft);
      if (down && !stopKeyWasDown) {
         forceStopPathfinding();
      }

      stopKeyWasDown = down;
   }

   public static void stop() {
      boolean phase = inP5;
      reset();
      inP5 = phase;
   }

   public static void reset() {
      boolean holdingKeys = lastBreathCharged || waitingIceSprayRightClick || !SCHEDULED.isEmpty();
      inP5 = false;
      greenSpawning = false;
      purpleSpawning = false;
      blueSpawning = false;
      orangeSpawning = false;
      redSpawning = false;
      drags = new AutoP5.DragonPrio[2];
      iceSprayCounterActive = false;
      iceSprayTicksRemaining = 0;
      waitingIceSprayRightClick = false;
      waitingIceSprayTicks = 0;
      useTapPending = false;
      lastBreathCharged = false;
      SCHEDULED.clear();
      if (AutoP5Pathfinder.isActive()) {
         AutoP5Pathfinder.cancelPath();
      }

      if (holdingKeys) {
         Minecraft minecraft = Minecraft.getInstance();
         pressUseKey(minecraft, false);
         if (minecraft.options != null) {
            minecraft.options.keyJump.setDown(false);
         }
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      reset();
   }

   @EventHandler
   private void onTickWhileOff(ClientTickEvent event) {
      if (!AutoP5Module.on()) {
         pollStopKey(Minecraft.getInstance());
         if (AutoP5Pathfinder.isActive()) {
            AutoP5Pathfinder.onTick();
         }

         tickScheduled();
      }
   }

   public static void onChatMessagePlain(String plain) {
      if (plain != null && !plain.isBlank()) {
         if (plain.equals("[BOSS] Necron: All this, for nothing...")) {
            inP5 = true;
         }

         if (AutoP5Module.on()) {
            for (String death : DRAG_DEATH_MESSAGES) {
               if (plain.contains(death)) {
                  addPathForDragon("middle");
                  break;
               }
            }

            if (SPAWNING_LINE.matcher(plain).matches()) {
               addPathForDragon(plain.split("\\s+")[0].toLowerCase(Locale.ROOT));
            }
         }
      }
   }

   public static void addPathCommand(String dragonName) {
      if (dragonName != null && !dragonName.isBlank()) {
         addPathForDragon(dragonName.trim().toLowerCase(Locale.ROOT));
      }
   }

   private static void addPathForDragon(String dragLower) {
      String valid = null;

      for (String key : DRAGON_LOCATIONS.keySet()) {
         if (key.equalsIgnoreCase(dragLower)) {
            valid = key;
            break;
         }
      }

      if (valid != null) {
         swapToLastBreathOrDebugBow(Minecraft.getInstance());
         List<AutoP5.DragonWaypoint> waypoints = (List<AutoP5.DragonWaypoint>)DRAGON_LOCATIONS.get(valid);

         for (int i = 0; i < waypoints.size(); i++) {
            AutoP5.DragonWaypoint waypoint = (AutoP5.DragonWaypoint)waypoints.get(i);
            AutoP5Pathfinder.addPath(
               waypoint.x(),
               waypoint.y(),
               waypoint.z(),
               waypoint.shouldJump(),
               waypoint.cancelPath(),
               waypoint.shouldSnapEnd(),
               waypoint.snapYawDeg(),
               waypoint.snapPitchDeg(),
               waypoint.lookStraightUpEnd(),
               i == 0,
               i == 0 ? pathRouteLabel(valid) : null
            );
         }
      }
   }

   private static String pathRouteLabel(String validDragonKey) {
      return "Middle".equalsIgnoreCase(validDragonKey) ? "Middle stand" : validDragonKey + " debuff";
   }

   @EventHandler
   private void onPacketReceived(PacketReceivedEvent event) {
      Packet<?> packet = event.getPacket();
      if (packet instanceof ClientboundLevelParticlesPacket particles) {
         onParticlesArrived(particles);
      } else if (packet instanceof ClientboundBundlePacket bundle) {
         for (Packet<?> inner : bundle.subPackets()) {
            if (inner instanceof ClientboundLevelParticlesPacket particles) {
               onParticlesArrived(particles);
            }
         }
      } else if (packet instanceof ClientboundSystemChatPacket chat) {
         String plain = ChatFormatting.stripFormatting(chat.content().getString());
         if (plain != null && !plain.isBlank()) {
            Minecraft.getInstance().execute(() -> onChatMessagePlain(plain.trim()));
         }
      }
   }

   private static void onParticlesArrived(ClientboundLevelParticlesPacket particles) {
      if (AutoP5Module.on() && inP5 && isEnchantGlyphParticle(particles.getParticle())) {
         Minecraft minecraft = Minecraft.getInstance();
         minecraft.execute(() -> onLevelParticlesPacket(minecraft, particles));
      }
   }

   public static void onLevelParticlesPacket(Minecraft minecraft, ClientboundLevelParticlesPacket packet) {
      if (AutoP5Module.on() && inP5 && minecraft.level != null) {
         if (isEnchantGlyphParticle(packet.getParticle())) {
            handleParticles((int)Math.floor(packet.getX()), (int)Math.floor(packet.getY()), (int)Math.floor(packet.getZ()));
         }
      }
   }

   private static boolean isEnchantGlyphParticle(ParticleOptions particle) {
      return particle.getType() == ParticleTypes.ENCHANT;
   }

   private static void handleParticles(int x, int y, int z) {
      if (y >= 14 && y <= 19) {
         if (x >= 27 && x <= 32) {
            if (z == 59 && !redSpawning) {
               assignColor((AutoP5.DragonPrio)DRAGON_INFO.get("Red"));
               redSpawning = true;
               startIceSprayWindow();
               scheduleReset(() -> redSpawning = false, 8000);
            } else if (z == 94 && !greenSpawning) {
               assignColor((AutoP5.DragonPrio)DRAGON_INFO.get("Green"));
               greenSpawning = true;
               startIceSprayWindow();
               scheduleReset(() -> greenSpawning = false, 8000);
            }
         } else if (x >= 79 && x <= 85) {
            if (z == 94 && !blueSpawning) {
               assignColor((AutoP5.DragonPrio)DRAGON_INFO.get("Blue"));
               blueSpawning = true;
               startIceSprayWindow();
               scheduleReset(() -> blueSpawning = false, 8000);
            } else if (z == 56 && !orangeSpawning) {
               assignColor((AutoP5.DragonPrio)DRAGON_INFO.get("Orange"));
               orangeSpawning = true;
               startIceSprayWindow();
               scheduleReset(() -> orangeSpawning = false, 8000);
            }
         } else if (x == 56 && !purpleSpawning) {
            assignColor((AutoP5.DragonPrio)DRAGON_INFO.get("Purple"));
            purpleSpawning = true;
            startIceSprayWindow();
            scheduleReset(() -> purpleSpawning = false, 8000);
         }
      }
   }

   private static void scheduleReset(Runnable action, int millis) {
      schedule(action, Math.max(1, millis / 50));
   }

   private static void startIceSprayWindow() {
      iceSprayCounterActive = true;
      iceSprayTicksRemaining = 100;
   }

   private static void assignColor(AutoP5.DragonPrio drag) {
      if (drag != null) {
         if (drags[0] == null) {
            drags[0] = drag;
         } else if (drags[1] == null && !drag.name().equals(drags[0].name())) {
            drags[1] = drag;
            determinePrio();
         } else {
            addPathForDragon(drag.name().toLowerCase(Locale.ROOT));
         }
      }
   }

   private static void determinePrio() {
      AutoP5.DragonPrio a = drags[0];
      AutoP5.DragonPrio b = drags[1];
      if (a != null && b != null) {
         String dungeonClass = readDungeonClass();
         if (dungeonClass == null) {
            dungeonClass = "";
         }

         if ("Archer".equals(dungeonClass) || "Tank".equals(dungeonClass)) {
            announceSpawning(a.p0() < b.p0() ? a : b);
         } else if (!"Berserk".equals(dungeonClass)
            && !"Berserker".equals(dungeonClass)
            && !"Mage".equals(dungeonClass)
            && (!"Healer".equals(dungeonClass) || AutoP5Module.healerTeam() != 1)) {
            if ("Healer".equals(dungeonClass) && AutoP5Module.healerTeam() == 0) {
               announceSpawning(a.p1() < b.p1() ? a : b);
            } else {
               announceSpawning(a.p0() > b.p0() ? a : b);
            }
         } else {
            announceSpawning(a.p0() > b.p0() ? a : b);
         }
      }
   }

   private static void announceSpawning(AutoP5.DragonPrio drag) {
      addPathForDragon(drag.name().toLowerCase(Locale.ROOT));
      if (AutoP5Module.on() && AutoP5Module.debug()) {
         Chat.send("AutoP5: prioritized " + drag.name());
      }
   }

   private static String readDungeonClass() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.getConnection() != null) {
         PlayerInfo info = minecraft.getConnection().getPlayerInfo(minecraft.player.getUUID());
         if (info == null) {
            return null;
         } else {
            Component tab = (Component)(info.getTabListDisplayName() != null ? info.getTabListDisplayName() : Component.literal(info.getProfile().name()));
            String line = ChatFormatting.stripFormatting(tab.getString());
            if (line == null) {
               return null;
            } else {
               Matcher matcher = TAB_CLASS.matcher(line);
               if (!matcher.find()) {
                  return null;
               } else {
                  String found = matcher.group(1);
                  return found != null && found.startsWith("Berserk") ? "Berserk" : found;
               }
            }
         }
      } else {
         return null;
      }
   }

   public static void onTick() {
      Minecraft minecraft = Minecraft.getInstance();
      pollStopKey(minecraft);
      AutoP5Pathfinder.onTick();
      tickScheduled();
      tickIceSprayCounter(minecraft);
      tickLastBreath(minecraft);
      tickIceSprayFractionRightClick(minecraft);
   }

   private static void tickScheduled() {
      if (!SCHEDULED.isEmpty()) {
         for (AutoP5.Pending pending : SCHEDULED) {
            pending.ticksLeft--;
         }

         List<Runnable> due = new ArrayList();
         SCHEDULED.removeIf(pendingx -> {
            if (pendingx.ticksLeft <= 0) {
               due.add(pendingx.action);
               return true;
            } else {
               return false;
            }
         });

         for (Runnable action : due) {
            try {
               action.run();
            } catch (Exception var4) {
            }
         }
      }
   }

   public static void schedule(Runnable action, int ticks) {
      SCHEDULED.add(new AutoP5.Pending(action, Math.max(1, ticks)));
   }

   private static void tickIceSprayCounter(Minecraft minecraft) {
      if (iceSprayCounterActive) {
         iceSprayTicksRemaining--;
         if (AutoP5Module.autoIceSpray() && iceSprayTicksRemaining == AutoP5Module.iceSprayTick()) {
            waitingIceSprayRightClick = true;
            waitingIceSprayTicks = 0;
            swapHotbarContainsWithToast(minecraft, "ice spray", "Ice Spray");
            doJump(minecraft);
            if (AutoP5Module.autoSoulWhip()) {
               schedule(() -> swapToSoulWhipOrDebugRod(minecraft), 3);
               schedule(() -> pressUseKey(minecraft, true), 4);
               schedule(() -> pressUseKey(minecraft, false), Math.max(5, AutoP5Module.soulWhipTick()));
            }
         }

         if (iceSprayTicksRemaining <= 0) {
            iceSprayCounterActive = false;
         }
      }
   }

   private static void tickIceSprayFractionRightClick(Minecraft minecraft) {
      if (waitingIceSprayRightClick && minecraft.player != null && minecraft.options != null) {
         waitingIceSprayTicks++;
         double fractionY = minecraft.player.getY() - Math.floor(minecraft.player.getY());
         boolean inJumpWindow = fractionY >= 0.08 && fractionY <= 0.42;
         if (inJumpWindow || waitingIceSprayTicks >= 6) {
            if (AutoP5Module.on() && AutoP5Module.debug()) {
               Chat.send(String.format(Locale.ROOT, "AutoP5: ice spray use at y=%.4f", minecraft.player.getY()));
            }

            triggerUseTap(minecraft);
            waitingIceSprayRightClick = false;
            waitingIceSprayTicks = 0;
         }
      }
   }

   private static void tickLastBreath(Minecraft minecraft) {
      if (minecraft.player != null && minecraft.options != null) {
         boolean holding = holdingLastBreathWeapon(minecraft.player);
         boolean lookingUp = minecraft.player.getXRot() < -70.0F;
         if (holding && lookingUp) {
            if (AutoP5Module.autoLastBreath() && !(minecraft.player.getY() > 31.0)) {
               if (!lastBreathCharged) {
                  lastBreathCharged = true;
                  int charge = ++lastBreathCharge;
                  pressUseKey(minecraft, true);
                  schedule(() -> {
                     if (charge == lastBreathCharge) {
                        pressUseKey(minecraft, false);
                        schedule(() -> {
                           if (charge == lastBreathCharge) {
                              lastBreathCharged = false;
                           }
                        }, 1);
                     }
                  }, lastBreathDelayTicks(closestDragonColorName()));
               }
            }
         } else {
            if (lastBreathCharged) {
               lastBreathCharged = false;
               lastBreathCharge++;
               pressUseKey(minecraft, false);
            }
         }
      }
   }

   private static int lastBreathDelayTicks(String color) {
      return AutoP5Module.lastBreathDelay(color);
   }

   private static String closestDragonColorName() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) {
         return "Purple";
      } else {
         int px = Mth.floor(player.getX());
         int pz = Mth.floor(player.getZ());
         double best = Double.POSITIVE_INFINITY;
         String name = "Purple";

         for (int i = 0; i < DRAGON_MARKERS.length; i++) {
            double dx = DRAGON_MARKERS[i][0] - px;
            double dz = DRAGON_MARKERS[i][1] - pz;
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance < best) {
               best = distance;
               name = DRAGON_MARKER_NAMES[i];
            }
         }

         return name;
      }
   }

   private static void doJump(Minecraft minecraft) {
      if (minecraft.player != null && minecraft.options != null && minecraft.player.onGround()) {
         minecraft.options.keyJump.setDown(true);
         schedule(() -> {
            if (minecraft.options != null) {
               minecraft.options.keyJump.setDown(false);
            }
         }, 2);
      }
   }

   private static void swapToLastBreathOrDebugBow(Minecraft minecraft) {
      if (AutoP5Module.debug()) {
         if (trySwapHotbarMatch(minecraft, stack -> stack.getItem() instanceof BowItem)) {
            Toasts.info("Auto P5 item", "Bow (debug)");
         } else {
            Chat.send("AutoP5: not in hotbar: bow");
         }
      } else {
         swapHotbarContainsWithToast(minecraft, "last breath", "Last Breath");
      }
   }

   private static void swapToSoulWhipOrDebugRod(Minecraft minecraft) {
      if (AutoP5Module.debug()) {
         if (trySwapHotbarMatch(minecraft, stack -> stack.getItem() instanceof FishingRodItem)) {
            Toasts.info("Auto P5 item", "Fishing rod (debug)");
         } else {
            Chat.send("AutoP5: not in hotbar: fishing rod");
         }
      } else {
         swapHotbarContainsWithToast(minecraft, "soul whip", "Soul Whip");
      }
   }

   private static boolean trySwapHotbarMatch(Minecraft minecraft, Predicate<ItemStack> match) {
      if (minecraft.player == null) {
         return false;
      } else {
         for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = minecraft.player.getInventory().getItem(slot);
            if (!stack.isEmpty() && match.test(stack)) {
               minecraft.player.getInventory().setSelectedSlot(slot);
               return true;
            }
         }

         return false;
      }
   }

   private static boolean trySwapHotbarContains(Minecraft minecraft, String needle) {
      if (minecraft.player == null) {
         return false;
      } else {
         String wanted = needle.toLowerCase(Locale.ROOT);

         for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = minecraft.player.getInventory().getItem(slot);
            if (!stack.isEmpty()) {
               String hover = ChatFormatting.stripFormatting(stack.getHoverName().getString());
               if (hover != null && hover.toLowerCase(Locale.ROOT).contains(wanted)) {
                  minecraft.player.getInventory().setSelectedSlot(slot);
                  return true;
               }
            }
         }

         return false;
      }
   }

   private static void swapHotbarContainsWithToast(Minecraft minecraft, String needle, String toastLabel) {
      if (trySwapHotbarContains(minecraft, needle)) {
         Logger.info("auto p5 swapped item, item=" + toastLabel);
      } else {
         Chat.warn("Auto P5 needs " + toastLabel + " in your hotbar.");
      }
   }

   public static void swapHotbarContains(Minecraft minecraft, String needle) {
      if (!trySwapHotbarContains(minecraft, needle)) {
         Chat.warn("Auto P5 needs " + needle + " in your hotbar.");
      }
   }

   private static boolean holdingLastBreathWeapon(LocalPlayer player) {
      if (!AutoP5Module.debug()) {
         return holdingMainContains(player, "last breath");
      } else {
         ItemStack held = player.getMainHandItem();
         return !held.isEmpty() && held.getItem() instanceof BowItem;
      }
   }

   private static boolean holdingMainContains(LocalPlayer player, String needle) {
      ItemStack held = player.getMainHandItem();
      if (held.isEmpty()) {
         return false;
      } else {
         String hover = ChatFormatting.stripFormatting(held.getHoverName().getString());
         return hover != null && hover.toLowerCase(Locale.ROOT).contains(needle.toLowerCase(Locale.ROOT));
      }
   }

   private static void pressUseKey(Minecraft minecraft, boolean down) {
      if (minecraft != null && minecraft.options != null) {
         minecraft.options.keyUse.setDown(down);
      }
   }

   private static void triggerUseTap(Minecraft minecraft) {
      if (minecraft.player != null && minecraft.options != null) {
         useTapPending = true;
         useTapTick = minecraft.player.tickCount;
      }
   }

   @EventHandler
   private void onKeybinds(HandleKeybindsEvent event) {
      if (useTapPending) {
         useTapPending = false;
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player != null && minecraft.player.tickCount == useTapTick) {
            if (AutoP5Module.on() && minecraft.gameMode != null) {
               ((AccessorMinecraft)minecraft).ashfall$startUseItem();
            }
         } else {
            Logger.info("auto p5 dropped a stale ice spray tap");
         }
      }
   }

   private record DragonPrio(String name, int p0, int p1, String colorCode) {
   }

   private record DragonWaypoint(
      double x,
      double y,
      double z,
      boolean shouldJump,
      boolean cancelPath,
      boolean shouldSnapEnd,
      float snapYawDeg,
      float snapPitchDeg,
      boolean lookStraightUpEnd
   ) {
   }

   private static final class Pending {
      private final Runnable action;
      private int ticksLeft;

      private Pending(Runnable action, int ticksLeft) {
         this.action = action;
         this.ticksLeft = ticksLeft;
      }
   }
}
