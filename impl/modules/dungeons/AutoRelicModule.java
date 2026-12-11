package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.HandleKeybindsEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.modules.movement.TickBlinkModule;
import com.notmeower.client.impl.utils.AssetPack;
import com.notmeower.client.impl.utils.HandTurn;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.KeyState;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.PacketBlink;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.impl.utils.SkullTexture;
import com.notmeower.client.impl.utils.SmoothView;
import com.notmeower.client.impl.utils.TickBlink;
import com.notmeower.client.impl.utils.HandTurn.Style;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.mixin.AccessorMinecraft;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Optional;
import java.util.Properties;
import java.util.Random;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PlayerHeadItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class AutoRelicModule extends Module {
   public static final String DEBUG = "autorelic";
   private static final long COOLDOWN_MS = 200L;
   private static final double TBOT_REACH = 4.5;
   private static final double INTERACT_REACH = 4.0;
   private static final int RELIC_SLOT = 8;
   private static final double PICKUP_MAX_Y = 10.0;
   private static final double PICKUP_MIN_Z = 53.0;
   private static final Map<AutoRelicModule.Relic, Vec3> CAULDRONS = new EnumMap(AutoRelicModule.Relic.class);
   private static Map<AutoRelicModule.Relic, String> textures;
   public static AutoRelicModule I;
   private final BooleanSetting tbot = this.register(new BooleanSetting("Trigger Bot", false).describe("Picks a relic up the moment your crosshair is on it."));
   private final BooleanSetting aura = this.register(
      new BooleanSetting("Relic Aura", false).describe("Grabs and places relics near you without you aiming at them.")
   );
   private final NumberSetting placeRange = this.register(
      new NumberSetting("Relic Place Range", 5.5, 4.5, 6.0, 0.1).describe("How far from a cauldron you can be and still drop its relic in.")
   );
   private final NumberSetting pickupRange = this.register(
      new NumberSetting("Relic Pickup Range", 4.5, 3.0, 5.0, 0.1).describe("How far away a relic can be and still be picked up.")
   );
   private final BooleanSetting look = this.register(
      new BooleanSetting("Relic Look", false).describe("After you pick up the red or orange relic, turns you to its cauldron and walks you there.")
   );
   private final ModeSetting lookStyle = this.register(
      new ModeSetting("Look Style", "Snap", "Snap", "Legit")
         .describe("Snap turns you in one go. Legit turns you fast like a quick mouse flick, aiming at a slightly different spot on the cauldron every time.")
   );
   private final BooleanSetting blink = this.register(
      new BooleanSetting("Blink on Pickup", false)
         .describe("Banks a blink while you wait in the arena and lets it go toward the cauldron the moment you pick up the red or orange relic.")
   );
   private long lastInteract;
   private boolean ownsForward;
   private long walkingSince;
   private static final long PICKUP_CONFIRM_MS = 1500L;
   private static final long WALK_TIMEOUT_MS = 8000L;
   private ServerboundInteractPacket lookedFor;
   private boolean releaseBlinkAtTickEnd;
   private static final String BORROWER = "Auto Relic";
   private String saidRefused = "";
   private int fireBlinkInKeybinds = -1;
   private static final float WALK_WITHIN = 45.0F;
   private static final float TURN_DONE = 1.0F;
   private static final long TURN_TIMEOUT_MS = 1000L;
   private static final long VIEW_LINGER_MS = 300L;
   private static final double OFFSET_XZ = 0.42;
   private static final double OFFSET_Y_MIN = -0.3;
   private static final double OFFSET_Y_MAX = 0.45;
   private static final float OVERSHOOT_CHANCE = 0.5F;
   private static final float OVERSHOOT_OVER = 25.0F;
   private static final float OVERSHOOT_SHARE_MIN = 0.03F;
   private static final float OVERSHOOT_SHARE_MAX = 0.08F;
   private static final float OVERSHOOT_MAX = 7.0F;
   private static final float OVERSHOOT_SIDE = 0.35F;
   private static final float OVERSHOOT_REACHED = 1.5F;
   private static final float FIRST_SHARE_MIN = 0.35F;
   private static final float FIRST_SHARE_MAX = 0.55F;
   private static final float FOLLOW_SLACK = 0.7F;
   private final HandTurn hand = new HandTurn();
   private final Random random = new Random();
   private Vec3 turnTarget;
   private AutoRelicModule.Relic turnRelic;
   private long turnSince;
   private boolean settled;
   private boolean firstStep;
   private float pastYaw;
   private float pastPitch;
   private boolean overshooting;
   private float lastOvershoot;
   private boolean ownsView;
   private long viewUntil;
   private static Boolean benchArena;
   private static final Map<UUID, AutoRelicModule.Relic> benchRelics = new HashMap();
   private static AutoRelicModule.Relic benchHeld;

   private static boolean blinkTwo() {
      TickBlinkModule module = TickBlinkModule.I;
      return module != null && module.blinkTwo();
   }

   private static int spendableBank() {
      boolean ours = "Auto Relic".equals(TickBlink.borrower());
      boolean theirs = TickBlink.enabled() && !TickBlink.borrowed() && !TickBlink.funding() && !TickBlink.npcMode();
      return !ours && !theirs ? 0 : TickBlink.charge();
   }

   private void tendBlink() {
      boolean want = this.blink.get() && inArena() && !this.ownsForward;
      boolean two = blinkTwo();
      if (want && two) {
         PacketBlink.hold(this);
      } else if (!this.releaseBlinkAtTickEnd) {
         PacketBlink.release(this);
      }

      if (want && !two) {
         if (TickBlink.borrow("Auto Relic")) {
            this.saidRefused = "";
         } else if (!this.saidRefused.equals(TickBlink.borrowRefusal())) {
            this.saidRefused = TickBlink.borrowRefusal();
            Logger.info("auto relic has nothing to bank with: " + this.saidRefused);
         }
      } else if (this.fireBlinkInKeybinds < 0 && "Auto Relic".equals(TickBlink.borrower())) {
         TickBlink.handBack("Auto Relic", "nothing to bank for");
      }
   }

   private void dropBlink() {
      this.releaseBlinkAtTickEnd = false;
      this.fireBlinkInKeybinds = -1;
      PacketBlink.release(this);
      if ("Auto Relic".equals(TickBlink.borrower())) {
         TickBlink.handBack("Auto Relic", "the module let go");
      }
   }

   public AutoRelicModule() {
      super("Auto Relic", "P5 relic features, aura and blink on pickup or normal triggerbot and relic look", Category.DUNGEONS, -1);
      I = this;
      this.placeRange.visibleWhen(this.aura::get).revealedBy(this.aura);
      this.pickupRange.visibleWhen(this.aura::get).revealedBy(this.aura);
      this.lookStyle.visibleWhen(this.look::get).revealedBy(this.look);
   }

   @Override
   protected void onEnable() {
      this.lastInteract = 0L;
      this.releaseBlinkAtTickEnd = false;
      this.fireBlinkInKeybinds = -1;
      this.saidRefused = "";
   }

   @Override
   protected void onDisable() {
      stopWalking(Minecraft.getInstance());
      this.releaseView();
      this.dropBlink();
   }

   @EventHandler
   private void onWorld(WorldEvent$Load event) {
      stopWalking(Minecraft.getInstance());
      this.releaseView();
      this.dropBlink();
   }

   private static boolean inArena() {
      if (benchArena != null) {
         return benchArena;
      } else {
         String floor = LocationUtils.dungeonFloor();
         return LocationUtils.isCurrentArea(Island.DUNGEON)
            && LocationUtils.inDungeonBoss()
            && LocationUtils.isFloor(7)
            && floor != null
            && floor.startsWith("M");
      }
   }

   public static AutoRelicModule.Relic relicOf(Entity entity) {
      if (!benchRelics.isEmpty()) {
         AutoRelicModule.Relic marked = (AutoRelicModule.Relic)benchRelics.get(entity.getUUID());
         if (marked != null) {
            return marked;
         }
      }

      return byTexture(SkullTexture.of(entity));
   }

   static AutoRelicModule.Relic relicOf(ItemStack stack) {
      return byTexture(SkullTexture.of(stack));
   }

   private static AutoRelicModule.Relic byTexture(String signature) {
      if (signature.isEmpty()) {
         return null;
      } else {
         for (Map$Entry<AutoRelicModule.Relic, String> entry : textures().entrySet()) {
            if (entry.getValue().equals(signature)) {
               return entry.getKey();
            }
         }

         return null;
      }
   }

   public static Vec3 cauldronOf(AutoRelicModule.Relic relic) {
      return (Vec3)CAULDRONS.get(relic);
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      this.stepTurn();
      this.boundWalk();
      this.tendBlink();
      if (inArena() && (this.tbot.get() || this.aura.get())) {
         if (System.currentTimeMillis() - this.lastInteract >= 200L) {
            Minecraft minecraft = Minecraft.getInstance();
            HitResult hitResult = minecraft.hitResult;
            MultiPlayerGameMode gameMode = minecraft.gameMode;
            LocalPlayer self = minecraft.player;
            if (gameMode != null && self != null) {
               ItemStack relicSlot = self.getInventory().getItem(8);
               if (relicSlot.getItem() instanceof PlayerHeadItem || benchHeld != null) {
                  AutoRelicModule.Relic held = benchHeld != null ? benchHeld : relicOf(relicSlot);
                  if (held != null) {
                     if (hitResult instanceof BlockHitResult target) {
                        this.place(minecraft, self, held, target);
                     }
                  }
               } else if (this.aura.get()) {
                  this.pickUp(minecraft, gameMode, self);
               } else {
                  if (this.tbot.get()) {
                     if (!(hitResult instanceof EntityHitResult target) || relicOf(target.getEntity()) == null) {
                        return;
                     }

                     ((AccessorMinecraft)minecraft).ashfall$startUseItem();
                     this.lastInteract = System.currentTimeMillis();
                     Debug.chat("autorelic", "trigger-bot picked up " + relicOf(target.getEntity()));
                     benchPickedUp(target.getEntity());
                  }
               }
            }
         }
      }
   }

   private void boundWalk() {
      if (this.ownsForward) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         long walked = System.currentTimeMillis() - this.walkingSince;
         boolean holding = benchHeld != null || self != null && self.getInventory().getItem(8).getItem() instanceof PlayerHeadItem;
         if (self == null || !inArena() || !holding && walked > 1500L || walked > 8000L) {
            stopWalking(minecraft);
            Debug.log("autorelic", "let go of the walk after " + walked + " ms, holding a relic: " + holding);
         }
      }
   }

   private void place(Minecraft minecraft, LocalPlayer self, AutoRelicModule.Relic held, BlockHitResult target) {
      Vec3 cauldron = (Vec3)CAULDRONS.get(held);
      double distance = self.getEyePosition().distanceTo(cauldron);
      BlockPos pos = new BlockPos((int)cauldron.x, (int)cauldron.y, (int)cauldron.z);
      if (this.aura.get() && distance < this.placeRange.get()) {
         BlockHitResult found = HitVectors.hitVectorToCentre(pos, null);
         if (found != null) {
            BlockHitResult hit = new BlockHitResult(found.getLocation(), found.getDirection(), pos, false);
            if (!this.refusedWhileBusy(minecraft)) {
               SilentSwap.useSlot(8, "auto relic place", () -> {
                  MultiPlayerGameMode mode = minecraft.gameMode;
                  if (mode != null) {
                     mode.useItemOn(self, InteractionHand.MAIN_HAND, hit);
                  }

                  ClientPacketListener connection = minecraft.getConnection();
                  if (connection != null) {
                     connection.send(new ServerboundSwingPacket(InteractionHand.MAIN_HAND));
                  }
               });
               stopWalking(minecraft);
               this.lastInteract = System.currentTimeMillis();
               Debug.chat("autorelic", "placed " + held + " by aura at " + pos.toShortString());
               benchPlaced(held);
            }
         }
      } else {
         if (this.tbot.get() && distance < 4.5 && target.getBlockPos().getX() == pos.getX() && target.getBlockPos().getZ() == pos.getZ()) {
            if (this.refusedWhileBusy(minecraft)) {
               return;
            }

            SilentSwap.useSlot(8, "auto relic place", () -> ((AccessorMinecraft)minecraft).ashfall$startUseItem());
            stopWalking(minecraft);
            this.lastInteract = System.currentTimeMillis();
            Debug.chat("autorelic", "placed " + held + " by trigger bot");
            benchPlaced(held);
         }
      }
   }

   private boolean refusedWhileBusy(Minecraft minecraft) {
      if (SilentSwap.free()) {
         return false;
      } else {
         stopWalking(minecraft);
         this.lastInteract = System.currentTimeMillis();
         return true;
      }
   }

   private void pickUp(Minecraft minecraft, MultiPlayerGameMode gameMode, LocalPlayer self) {
      ClientLevel level = minecraft.level;
      if (level != null) {
         Vec3 eye = sentEye(self);
         Entity nearest = null;
         double nearestDistance = Double.MAX_VALUE;

         for (Entity entity : level.entitiesForRendering()) {
            if ((entity instanceof ArmorStand || benchRelics.containsKey(entity.getUUID())) && relicOf(entity) != null) {
               double distance = distanceTo(entity, eye);
               if (distance < this.pickupRange.get() && distance < nearestDistance) {
                  nearest = entity;
                  nearestDistance = distance;
               }
            }
         }

         if (nearest != null) {
            if (!(nearest.getY() > 10.0) && !(nearest.getZ() < 53.0)) {
               if (nearestDistance >= 4.0) {
                  this.lastInteract = System.currentTimeMillis();
               } else {
                  AABB box = nearest.getBoundingBox();
                  Optional<Vec3> hitVec = box.clip(self.getEyePosition(), box.getCenter());
                  if (hitVec.isEmpty()) {
                     this.lastInteract = System.currentTimeMillis();
                  } else {
                     gameMode.interact(self, nearest, new EntityHitResult(nearest, (Vec3)hitVec.get()), InteractionHand.MAIN_HAND);
                     this.lastInteract = System.currentTimeMillis();
                     Debug.chat("autorelic", "picked up " + relicOf(nearest));
                     benchPickedUp(nearest);
                  }
               }
            }
         }
      }
   }

   private static void benchPickedUp(Entity entity) {
      if (!benchRelics.isEmpty()) {
         AutoRelicModule.Relic marked = (AutoRelicModule.Relic)benchRelics.remove(entity.getUUID());
         if (marked != null) {
            benchHeld = marked;
            Chat.send("relic bench: " + marked + " is now the held relic, its cauldron is " + describe((Vec3)CAULDRONS.get(marked)));
         }
      }
   }

   private static void benchPlaced(AutoRelicModule.Relic held) {
      if (benchHeld == held) {
         benchHeld = null;
         Chat.send("relic bench: " + held + " placed, slot nine is empty again");
      }
   }

   public static void benchArena(Boolean forced) {
      benchArena = forced;
   }

   public static void benchMark(Entity entity, AutoRelicModule.Relic relic) {
      benchRelics.put(entity.getUUID(), relic);
   }

   public static void benchHeld(AutoRelicModule.Relic relic) {
      benchHeld = relic;
   }

   public static List<String> benchSet(AutoRelicModule.Relic relic) {
      List<String> lines = new ArrayList();
      benchHeld = relic;
      if (!inArena()) {
         benchArena = Boolean.TRUE;
         lines.add("this room does not read as the M7 boss — arena gate forced open for the bench");
      }

      lines.add("slot nine is taken to hold " + relic + "; its cauldron is " + describe((Vec3)CAULDRONS.get(relic)) + distanceLine((Vec3)CAULDRONS.get(relic)));
      if (I == null || !I.isEnabled()) {
         lines.add("Auto Relic is OFF — turn it on or nothing will place it");
      } else if (!I.aura.get() && !I.tbot.get()) {
         lines.add("neither Relic Aura nor Trigger Bot is on — turn one on, or nothing will ever place it and the walk from ,relic go will not stop");
      }

      lines.add("now: ,relic go");
      return lines;
   }

   public static List<String> benchGo() {
      List<String> lines = new ArrayList();
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (benchHeld == null) {
         lines.add("nothing set — ,relic set <colour> first");
         return lines;
      } else if (self != null && I != null) {
         if (I.isEnabled() && (I.aura.get() || I.tbot.get())) {
            if (!inArena()) {
               benchArena = Boolean.TRUE;
               lines.add("arena gate forced open for the bench");
            }

            if (!I.look.get()) {
               lines.add("note: Relic Look is off — on Hypixel this look-and-walk would not happen");
            }

            if (benchHeld != AutoRelicModule.Relic.RED && benchHeld != AutoRelicModule.Relic.ORANGE) {
               lines.add("note: on Hypixel only red and orange get the look-and-walk; " + benchHeld + " would be placed from wherever you happened to be");
            }

            if (!I.blink.get()) {
               lines.add("blink: Blink on Pickup is off — nothing to release");
            } else if (blinkTwo()) {
               int held = PacketBlink.holding(I) ? PacketBlink.charge() : 0;
               lines.add(
                  held <= 0
                     ? "blink: Blink 2 is holding nothing yet — stay in the arena a few ticks, then ,relic go"
                     : "blink: Blink 2 holding " + held + " tick(s) — released at the end of this tick"
               );
            } else {
               int banked = spendableBank();
               lines.add(
                  banked <= 0
                     ? "blink: Blink 1 has nothing banked — stand still a moment, then ,relic go" + (I.saidRefused.isEmpty() ? "" : " (" + I.saidRefused + ")")
                     : "blink: Blink 1 banked " + banked + " tick(s) — spent forward two keybind passes from now, once the forward key is your own"
               );
            }

            I.lookAndWalk(minecraft, self, benchHeld);
            lines.add(
               "looking at the "
                  + benchHeld
                  + " cauldron "
                  + describe((Vec3)CAULDRONS.get(benchHeld))
                  + distanceLine((Vec3)CAULDRONS.get(benchHeld))
                  + " and walking; it places at "
                  + String.format(Locale.ROOT, "%.1f", I.placeRange.get())
                  + "b"
            );
            return lines;
         } else {
            lines.add("refused: Auto Relic with Relic Aura or Trigger Bot has to be on, or the walk never ends — nothing else releases the forward key");
            return lines;
         }
      } else {
         lines.add("no player");
         return lines;
      }
   }

   public static void benchClear() {
      benchArena = null;
      benchRelics.clear();
      benchHeld = null;
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.options != null) {
         stopWalking(minecraft);
      }

      if (I != null) {
         I.releaseBlinkAtTickEnd = false;
         I.fireBlinkInKeybinds = -1;
      }
   }

   private static boolean benchActive() {
      return benchHeld != null || benchArena != null || !benchRelics.isEmpty();
   }

   private static String distanceLine(Vec3 at) {
      LocalPlayer self = Minecraft.getInstance().player;
      return self == null ? "" : String.format(Locale.ROOT, " (%.1fb away)", self.getEyePosition().distanceTo(at));
   }

   public static Vec3 cauldron(AutoRelicModule.Relic relic) {
      return (Vec3)CAULDRONS.get(relic);
   }

   public static List<String> benchStatus() {
      List<String> lines = new ArrayList();
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      String floor = LocationUtils.dungeonFloor();
      lines.add(
         "module "
            + (I != null && I.isEnabled() ? "ON" : "off")
            + ", aura "
            + (I != null && I.aura.get() ? "on" : "off")
            + ", trigger bot "
            + (I != null && I.tbot.get() ? "on" : "off")
            + ", look "
            + (I != null && I.look.get() ? "on" : "off")
            + ", blink "
            + (I != null && I.blink.get() ? "on" : "off")
      );
      lines.add(
         "blink: Blink on Pickup "
            + (I != null && I.blink.get() ? "on" : "off")
            + ", engine "
            + (
               blinkTwo()
                  ? "Blink 2, holding " + (I != null && PacketBlink.holding(I) ? "yes" : "no")
                  : "Blink 1, engine " + (TickBlink.borrowed() ? "borrowed by " + TickBlink.borrower() : (TickBlink.enabled() ? "armed by Blink" : "idle"))
            )
            + ", banked "
            + (blinkTwo() ? (I != null && PacketBlink.holding(I) ? PacketBlink.charge() : 0) : spendableBank())
            + " tick(s)"
      );
      lines.add(
         "arena: "
            + (inArena() ? "YES" : "no")
            + (benchArena != null ? " (FORCED by the bench)" : "")
            + " — dungeon="
            + LocationUtils.isCurrentArea(Island.DUNGEON)
            + " boss="
            + LocationUtils.inDungeonBoss()
            + " floor7="
            + LocationUtils.isFloor(7)
            + " floor="
            + floor
            + " master="
            + (floor != null && floor.startsWith("M"))
      );
      if (self != null) {
         ItemStack slot = self.getInventory().getItem(8);
         lines.add(
            "slot nine: "
               + (slot.isEmpty() ? "empty" : slot.getHoverName().getString())
               + (slot.getItem() instanceof PlayerHeadItem ? " (a head, reads as " + relicOf(slot) + ")" : "")
               + (benchHeld != null ? " — TAKEN AS " + benchHeld + " by the bench" : "")
         );
         Vec3 eye = self.getEyePosition();
         StringBuilder cauldrons = new StringBuilder("cauldrons:");

         for (AutoRelicModule.Relic relic : AutoRelicModule.Relic.values()) {
            cauldrons.append(' ')
               .append(relic.name().toLowerCase(Locale.ROOT))
               .append('=')
               .append(String.format(Locale.ROOT, "%.1f", eye.distanceTo((Vec3)CAULDRONS.get(relic))))
               .append('b');
         }

         lines.add(cauldrons.toString());
         ClientLevel level = minecraft.level;
         if (level != null) {
            Vec3 sent = sentEye(self);
            int seen = 0;

            for (Entity entity : level.entitiesForRendering()) {
               AutoRelicModule.Relic relic = !(entity instanceof ArmorStand) && !benchRelics.containsKey(entity.getUUID()) ? null : relicOf(entity);
               if (relic != null) {
                  seen++;
                  double distance = distanceTo(entity, sent);
                  String gate = entity.getY() > 10.0
                     ? "too high for the aura (y>10)"
                     : (
                        entity.getZ() < 53.0
                           ? "on the cauldron side (z<53)"
                           : (
                              distance >= 4.0
                                 ? "out of interact reach (4.0)"
                                 : (I != null && distance >= I.pickupRange.get() ? "outside Relic Pickup Range" : "pickable")
                           )
                     );
                  lines.add(
                     "relic "
                        + relic
                        + (benchRelics.containsKey(entity.getUUID()) ? " (bench)" : "")
                        + " "
                        + entity.getType().toShortString()
                        + " at "
                        + entity.blockPosition().toShortString()
                        + " "
                        + String.format(Locale.ROOT, "%.1f", distance)
                        + "b — "
                        + gate
                  );
               }
            }

            if (seen == 0) {
               lines.add("no relics in sight" + (benchRelics.isEmpty() ? " (none marked)" : ""));
            }
         }
      }

      return lines;
   }

   private static String describe(Vec3 at) {
      return String.format(Locale.ROOT, "%.1f, %.1f, %.1f", at.x, at.y, at.z);
   }

   @EventHandler
   private void onInteract(PacketSendEvent event) {
      if (this.look.get() && event.getPacket() instanceof ServerboundInteractPacket interact && inArena()) {
         if (this.aura.get() || this.tbot.get()) {
            if (interact != this.lookedFor) {
               this.lookedFor = interact;
               Minecraft minecraft = Minecraft.getInstance();
               ClientLevel level = minecraft.level;
               LocalPlayer self = minecraft.player;
               if (level != null && self != null) {
                  Entity hit = level.getEntity(interact.entityId());
                  AutoRelicModule.Relic relic = hit == null ? null : relicOf(hit);
                  if (relic == AutoRelicModule.Relic.RED || relic == AutoRelicModule.Relic.ORANGE) {
                     this.lookAndWalk(minecraft, self, relic);
                  }
               }
            }
         }
      }
   }

   private void lookAndWalk(Minecraft minecraft, LocalPlayer self, AutoRelicModule.Relic relic) {
      if (this.lookStyle.is("Legit")) {
         this.startTurn(relic);
      } else {
         this.lastOvershoot = 0.0F;
         Vec3 cauldron = (Vec3)CAULDRONS.get(relic);
         float[] rotation = RotationUtils.look(self.getEyePosition(), cauldron);
         float yaw = rotation[0];
         float pitch = rotation[1];
         if (!Float.isNaN(yaw)) {
            RotationUtils.faceYaw(self, yaw);
         }

         if (!Float.isNaN(pitch) && pitch <= 90.0F && pitch >= -90.0F) {
            self.setXRot(pitch);
         }

         this.startWalk(minecraft, relic);
      }
   }

   private void startWalk(Minecraft minecraft, AutoRelicModule.Relic relic) {
      minecraft.options.keyUp.setDown(true);
      this.ownsForward = true;
      this.walkingSince = System.currentTimeMillis();
      if (this.blink.get()) {
         if (blinkTwo()) {
            if (PacketBlink.holding(this)) {
               this.releaseBlinkAtTickEnd = true;
            }
         } else if (spendableBank() > 0) {
            this.fireBlinkInKeybinds = 2;
         }
      }

      Debug.chat("autorelic", "looked at the " + relic + " cauldron and started walking");
   }

   private void startTurn(AutoRelicModule.Relic relic) {
      Vec3 cauldron = (Vec3)CAULDRONS.get(relic);
      double dx = (this.random.nextDouble() * 2.0 - 1.0) * 0.42;
      double dz = (this.random.nextDouble() * 2.0 - 1.0) * 0.42;
      double dy = -0.3 + this.random.nextDouble() * 0.75;
      this.turnTarget = cauldron.add(dx, dy, dz);
      this.turnRelic = relic;
      this.turnSince = System.currentTimeMillis();
      this.settled = false;
      this.firstStep = true;
      this.overshooting = false;
      this.lastOvershoot = 0.0F;
      this.hand.reset();
      if (!SmoothView.on()) {
         SmoothView.set(true);
         this.ownsView = true;
      }

      Debug.log("autorelic", String.format(Locale.ROOT, "legit look at the %s cauldron, offset %.2f %.2f %.2f", relic, dx, dy, dz));
   }

   private void stepTurn() {
      if (this.turnTarget == null) {
         if (this.ownsView && System.currentTimeMillis() > this.viewUntil) {
            this.releaseView();
         }
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         if (self != null && inArena() && (this.settled || System.currentTimeMillis() - this.turnSince <= 1000L)) {
            float[] want = RotationUtils.look(self.getEyePosition(), this.turnTarget);
            if (!Float.isNaN(want[0]) && !Float.isNaN(want[1])) {
               float off = RotationUtils.angleBetween(self.getYRot(), self.getXRot(), want[0], want[1]);
               if (this.firstStep) {
                  this.planOvershoot(self, want, off);
               }

               float aimYaw = want[0];
               float aimPitch = want[1];
               if (this.overshooting) {
                  aimYaw += this.pastYaw;
                  aimPitch = Math.clamp(aimPitch + this.pastPitch, -90.0F, 90.0F);
                  if (RotationUtils.angleBetween(self.getYRot(), self.getXRot(), aimYaw, aimPitch) < 1.5F) {
                     this.overshooting = false;
                     aimYaw = want[0];
                     aimPitch = want[1];
                  }
               }

               if (this.firstStep) {
                  this.firstStep = false;
                  float share = 0.35F + this.random.nextFloat() * 0.20000002F;
                  float yaw = self.getYRot() + RotationUtils.wrapDegrees(aimYaw - self.getYRot()) * share;
                  float pitch = self.getXRot() + (aimPitch - self.getXRot()) * share;
                  this.hand.step(self, yaw, pitch, Style.FLICK);
               } else if (this.overshooting || !this.settled || off > 0.7F) {
                  this.hand.step(self, aimYaw, aimPitch, Style.FLICK);
               }

               float left = RotationUtils.angleBetween(self.getYRot(), self.getXRot(), want[0], want[1]);
               if (!this.ownsForward && left < 45.0F) {
                  this.startWalk(minecraft, this.turnRelic);
               }

               if (!this.settled && !this.overshooting && left < 1.0F) {
                  this.settled = true;
                  Debug.log("autorelic", "legit look settled after " + (System.currentTimeMillis() - this.turnSince) + " ms");
               }
            } else {
               this.endTurn();
            }
         } else {
            this.endTurn();
         }
      }
   }

   private void planOvershoot(LocalPlayer self, float[] want, float distance) {
      if (!(distance <= 25.0F) && !(this.random.nextFloat() >= 0.5F)) {
         float past = Math.min(7.0F, distance * (0.03F + this.random.nextFloat() * 0.049999997F));
         float dyaw = RotationUtils.wrapDegrees(want[0] - self.getYRot()) / distance;
         float dpitch = (want[1] - self.getXRot()) / distance;
         float side = (this.random.nextFloat() * 2.0F - 1.0F) * 0.35F;
         this.pastYaw = (dyaw - dpitch * side) * past;
         this.pastPitch = (dpitch + dyaw * side) * past;
         this.overshooting = true;
         this.lastOvershoot = past;
         Debug.log("autorelic", String.format(Locale.ROOT, "legit look overshoots by %.1f deg", past));
      }
   }

   public float lastOvershoot() {
      return this.lastOvershoot;
   }

   private void endTurn() {
      this.turnTarget = null;
      this.turnRelic = null;
      this.settled = false;
      this.overshooting = false;
      this.viewUntil = System.currentTimeMillis() + 300L;
   }

   private void releaseView() {
      this.turnTarget = null;
      this.turnRelic = null;
      this.settled = false;
      if (this.ownsView) {
         SmoothView.set(false);
         this.ownsView = false;
      }
   }

   public boolean turning() {
      return this.turnTarget != null && !this.settled;
   }

   public Vec3 turnTarget() {
      return this.turnTarget;
   }

   @EventHandler
   private void onTickEnd(ClientTickEvent event) {
      if (this.releaseBlinkAtTickEnd) {
         this.releaseBlinkAtTickEnd = false;
         if (PacketBlink.holding(this)) {
            int banked = PacketBlink.charge();
            PacketBlink.release(this);
            if (PacketBlink.holding()) {
               PacketBlink.blink();
            }

            blinkReleased("Blink 2 let go, " + banked + " held tick(s) went out");
         }
      }
   }

   @EventHandler
   private void onKeybinds(HandleKeybindsEvent event) {
      if (this.fireBlinkInKeybinds >= 0) {
         if (--this.fireBlinkInKeybinds <= 0) {
            this.fireBlinkInKeybinds = -1;
            int banked = spendableBank();
            if (banked > 0) {
               int spent = TickBlink.releaseForward();
               if ("Auto Relic".equals(TickBlink.borrower())) {
                  TickBlink.handBack("Auto Relic", "the pickup dash went out");
               }

               blinkReleased("Blink 1 fired, " + spent + " of " + banked + " banked tick(s) spent forward");
            }
         }
      }
   }

   private static void blinkReleased(String how) {
      if (benchActive()) {
         Chat.send("relic bench: released the blink, " + how);
      } else {
         Debug.chat("autorelic", "released the blink — " + how);
      }
   }

   private static void stopWalking(Minecraft minecraft) {
      if (I != null && I.turnTarget != null) {
         I.endTurn();
      }

      if (I != null && I.ownsForward && minecraft.options != null) {
         KeyState.restore(minecraft, minecraft.options.keyUp, false);
         I.ownsForward = false;
      }
   }

   private static Vec3 sentEye(LocalPlayer self) {
      AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
      return new Vec3(sent.ashfall$lastSentX(), sent.ashfall$lastSentY() + self.getEyeHeight(), sent.ashfall$lastSentZ());
   }

   private static double distanceTo(Entity entity, Vec3 eye) {
      AABB box = entity.getBoundingBox().inflate(entity.getBbWidth());
      return box.contains(eye) ? 0.0 : RotationUtils.closestPoint(box, eye).distanceTo(eye);
   }

   public static Map<AutoRelicModule.Relic, String> textures() {
      if (textures != null) {
         return textures;
      } else {
         Map<AutoRelicModule.Relic, String> loaded = new EnumMap(AutoRelicModule.Relic.class);
         String path = "assets/ashfall/dungeon/relic_textures.properties";

         try {
            InputStream stream = AssetPack.open(path);

            try {
               if (stream == null) {
                  Logger.error("relic textures missing, auto relic will find nothing, path=" + path);
               } else {
                  Properties properties = new Properties();
                  properties.load(stream);

                  for (AutoRelicModule.Relic relic : AutoRelicModule.Relic.values()) {
                     String value = properties.getProperty(relic.key());
                     if (value != null && !value.isBlank()) {
                        loaded.put(relic, value.trim());
                     }
                  }
               }
            } catch (Throwable var10) {
               if (stream != null) {
                  try {
                     stream.close();
                  } catch (Throwable var9) {
                     var10.addSuppressed(var9);
                  }
               }

               throw var10;
            }

            if (stream != null) {
               stream.close();
            }
         } catch (Exception var11) {
            Logger.error("relic textures could not be read: " + var11);
         }

         textures = loaded;
         return textures;
      }
   }

   static {
      CAULDRONS.put(AutoRelicModule.Relic.RED, new Vec3(51.5, 7.5, 42.5));
      CAULDRONS.put(AutoRelicModule.Relic.ORANGE, new Vec3(57.5, 7.5, 42.5));
      CAULDRONS.put(AutoRelicModule.Relic.BLUE, new Vec3(59.5, 7.5, 44.5));
      CAULDRONS.put(AutoRelicModule.Relic.GREEN, new Vec3(49.5, 7.5, 44.5));
      CAULDRONS.put(AutoRelicModule.Relic.PURPLE, new Vec3(54.5, 7.5, 41.5));
   }

   public static enum Relic {
      RED("relic.red"),
      ORANGE("relic.orange"),
      BLUE("relic.blue"),
      GREEN("relic.green"),
      PURPLE("relic.purple");

      private final String key;

      private Relic(String key) {
         this.key = key;
      }

      public String key() {
         return this.key;
      }
   }
}
