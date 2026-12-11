package com.notmeower.client.impl.hollows;

import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.hollows.Hollows.CrystalState;
import com.notmeower.client.impl.hollows.TopazQuest.Menu;
import com.notmeower.client.impl.hollows.TopazQuest.Step;
import com.notmeower.client.impl.modules.mining.AutoNucleusModule;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.Pets;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.TickTasks;
import com.notmeower.client.impl.utils.Wardrobe;
import com.notmeower.client.mixin.InvokerMinecraft;
import com.notmeower.client.pathfind.walk.PathAim;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.MagmaCube;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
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
public final class TopazQuest {
   public static final String DEBUG = "topaz";
   private static final String TERMINATOR = "terminator";
   private static final String CLOAK = "wither cloak sword";
   private static final String BAL_PET = "bal";
   private static final int PET_MIN_LEVEL = 1;
   private static final int PET_MAX_LEVEL = 100;
   private static final String ROD = "fishing rod";
   private static final long PETS_DELAY_MS = 350L;
   private static final long ROD_SETTLE_MS = 500L;
   private static final String SPAWN_LINE = "the ground starts to shake and the lava bubbles";
   private static final String DEFEAT_LINE = "the boss looks weak and tired and retreats into the lava";
   private static final String FOUND_LINE = "crystal found";
   private static final double BAL_SEARCH = 48.0;
   private static final int SEARCH = 8;
   private static final int SEARCH_Y = 5;
   private static final long PRESS_INTERVAL_MS = 500L;
   private static final long CLICK_INTERVAL_MS = 150L;
   private static final long CLOSE_DELAY_MS = 800L;
   private static final long EQUIP_DELAY_MS = 400L;
   private static final long SWAP_SETTLE_MS = 500L;
   private static final long CLOAK_CYCLE_MS = 20500L;
   private static final float AIM_BAND = 4.0F;
   private static final double TELEPORT_JUMP = 8.0;
   private static final int GONE_TICKS = 10;
   private static final long WARDROBE_TIMEOUT_MS = 15000L;
   private static final long PETS_TIMEOUT_MS = 15000L;
   private static final long WAIT_TIMEOUT_MS = 180000L;
   private static final long FIGHT_TIMEOUT_MS = 300000L;
   private static final long PRESS_TIMEOUT_MS = 120000L;
   private static Step step;
   private static BlockPos marker;
   private static Integer bowSlot;
   private static String bowName;
   private static long stepSince;
   private static long nextAction;
   private static long lastCloak;
   private static BlockPos barrierPos;
   private static boolean keyHeld;
   private static boolean cloakMissing;
   private static int balId = -1;
   private static int balPeak;
   private static Vec3 balAt;
   private static int balGone;
   private static boolean jumpHeld;
   private static int wardrobeSet;
   private static boolean wardrobeAsked;
   private static boolean wardrobeClicked;
   private static long wardrobeSince;
   private static boolean saidTitle;
   private static boolean saidContents;
   private static boolean petsAsked;
   private static boolean petsClicked;
   private static boolean petsFromStart;
   private static long petsSince;
   private static boolean saidPetTitle;
   private static boolean saidPetContents;
   private static long rodCastAt;
   private static long swapSettledAt;

   private static int minSize() {
      return AutoNucleusModule.balMinSize();
   }

   private TopazQuest() {
   }

   public static boolean running() {
      return step != null;
   }

   public static void start(BlockPos balMarker) {
      marker = balMarker;
      bowSlot = null;
      bowName = null;
      barrierPos = null;
      nextAction = 0L;
      lastCloak = 0L;
      keyHeld = false;
      cloakMissing = false;
      forgetBal();
      jumpHeld = false;
      rodCastAt = 0L;
      if (AutoNucleusModule.balArmorSwapOn()) {
         armWardrobe(AutoNucleusModule.balFightSet());
         step = Step.SWAP_IN;
         Logger.info("topaz errand started, changing into wardrobe set " + AutoNucleusModule.balFightSet());
      } else if (AutoNucleusModule.balPetSwapOn()) {
         armPets(System.currentTimeMillis());
         step = Step.PET_IN;
         Logger.info("topaz errand started, equipping the bal pet");
      } else {
         step = Step.ARM;
         Logger.info("topaz errand started, no pet swap");
      }

      stepSince = System.currentTimeMillis();
      Debug.chat("topaz", "start, marker=" + balMarker.toShortString() + ", armour swap " + (AutoNucleusModule.balArmorSwapOn() ? "on" : "off"));
   }

   public static void stop() {
      if (step != null) {
         Debug.chat("topaz", "stopped at " + step);
      }

      releaseKey();
      releaseJump();
      PathAim.clear();
      step = null;
      marker = null;
      bowSlot = null;
      bowName = null;
      barrierPos = null;
      wardrobeAsked = false;
      wardrobeClicked = false;
      petsAsked = false;
      petsClicked = false;
      rodCastAt = 0L;
   }

   public static void onChat(String raw) {
      if (step != null) {
         String line = strip(raw);
         if (line.contains("lava") || line.contains("boss") || line.contains("crystal")) {
            Debug.chat("topaz", "line: " + raw);
         }

         if (step == Step.PRESS && line.contains("crystal found")) {
            collected();
         } else if (!line.contains("the boss looks weak and tired and retreats into the lava") || step != Step.FIGHT && step != Step.WAIT) {
            if (line.contains("the ground starts to shake and the lava bubbles") && step == Step.WAIT) {
               Debug.chat("topaz", "he is spawning in");
               stepSince = System.currentTimeMillis();
            }
         } else {
            beaten("he said so");
         }
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public static void tick() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (step != null) {
         if (self != null) {
            ClientLevel now = minecraft.level;
            if (now instanceof ClientLevel && minecraft.gameMode != null) {
               long nowx = System.currentTimeMillis();
               if (JaxCall.running()) {
                  releaseKey();
                  return;
               }

               boolean driving = step == Step.SWAP_IN || step == Step.SWAP_OUT || step == Step.PET_IN;
               if (driving || !self.hasContainerOpen() && (minecraft.screen == null || minecraft.screen instanceof ChatScreen)) {
                  switch (step.ordinal()) {
                     case 0:
                        swapIn(minecraft, nowx);
                        break;
                     case 1:
                        petIn(minecraft, nowx);
                        break;
                     case 2:
                        arm(self);
                        break;
                     case 3:
                        awaitBal(self, now, nowx);
                        break;
                     case 4:
                        fight(minecraft, self, now, nowx);
                        break;
                     case 5:
                        press(minecraft, self, now, nowx);
                        break;
                     case 6:
                        swapOut(minecraft, nowx);
                        break;
                     case 7:
                        rod(minecraft, self, nowx);
                  }

                  return;
               }

               releaseKey();
               return;
            }
         }

         stop();
      }
   }

   private static void armWardrobe(int set) {
      wardrobeSet = Math.max(1, Math.min(27, set));
      wardrobeAsked = false;
      wardrobeClicked = false;
      saidTitle = false;
      saidContents = false;
      swapSettledAt = 0L;
      wardrobeSince = System.currentTimeMillis();
      nextAction = 0L;
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static void swapIn(Minecraft minecraft, long now) {
      switch (wardrobe(minecraft, now).ordinal()) {
         case 0:
            Logger.info("topaz wearing set " + wardrobeSet);
            toPetOrArm(now);
         case 1:
         default:
            break;
         case 2:
            Chat.warn("Topaz: couldn't put on wardrobe set " + wardrobeSet + ", fighting in what you are wearing.");
            toPetOrArm(now);
      }
   }

   private static void toPetOrArm(long now) {
      if (AutoNucleusModule.balPetSwapOn()) {
         armPets(now);
         enter(Step.PET_IN);
      } else {
         enter(Step.ARM);
      }
   }

   private static void toRodOrHome() {
      if (AutoNucleusModule.balPetSwapOn()) {
         armRod();
         enter(Step.ROD);
      } else {
         Logger.info("topaz done, no pet to put back, warping to the nucleus");
         stop();
         Hollows.warpToNucleus();
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static void swapOut(Minecraft minecraft, long now) {
      switch (wardrobe(minecraft, now).ordinal()) {
         case 0:
            if (swapSettledAt == 0L) {
               swapSettledAt = now;
               return;
            }

            if (now - swapSettledAt < 500L) {
               return;
            }

            Logger.info("topaz back in set " + wardrobeSet);
            toRodOrHome();
         case 1:
         default:
            break;
         case 2:
            Chat.warn("Topaz: couldn't change back to wardrobe set " + wardrobeSet + ".");
            toRodOrHome();
      }
   }

   private static void armPets(long now) {
      petsAsked = false;
      petsClicked = false;
      petsFromStart = false;
      saidPetTitle = false;
      saidPetContents = false;
      petsSince = now;
      nextAction = now + 350L;
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static void petIn(Minecraft minecraft, long now) {
      switch (pets(minecraft, now).ordinal()) {
         case 0:
            Logger.info("topaz bal pet equipped, looking for a bow");
            enter(Step.ARM);
         case 1:
         default:
            break;
         case 2:
            Chat.warn("Topaz: couldn't equip a Bal pet, fighting with the pet you have.");
            enter(Step.ARM);
      }
   }

   private static Menu pets(Minecraft minecraft, long now) {
      if (now - petsSince > 15000L) {
         Logger.warn("topaz pet list did not answer, waited=15s menu=" + (minecraft.screen == null ? "none ever opened" : "\"" + Pets.title() + "\""));
         return Menu.GAVE_UP;
      } else if (!Pets.open()) {
         if (petsClicked) {
            return now < nextAction ? Menu.GOING : Menu.DONE;
         } else if (now >= nextAction && !petsAsked) {
            if (!Pets.send(minecraft)) {
               Logger.warn("topaz could not send /pets, no connection");
               return Menu.GAVE_UP;
            } else {
               petsAsked = true;
               Debug.chat("topaz", "sent /pets for a bal pet");
               return Menu.GOING;
            }
         } else {
            if (minecraft.screen != null && !saidPetTitle) {
               saidPetTitle = true;
               Debug.chat("topaz", "a menu is open and it is not the pet list — title \"" + Pets.title() + "\"");
            }

            return Menu.GOING;
         }
      } else if (now < nextAction) {
         return Menu.GOING;
      } else if (petsClicked) {
         Pets.close(minecraft);
         return Menu.DONE;
      } else {
         if (!saidPetContents) {
            saidPetContents = true;
            Debug.chat("topaz", "pet list open, title \"" + Pets.title() + "\": " + Pets.contents());
         }

         int slot = Pets.slotOfPet("bal", 1, 100);
         if (slot < 0) {
            int[] page = Pets.page();
            String where = page == null ? "?" : page[0] + "/" + page[1];
            if (page != null && page[0] > 1 && !petsFromStart && Pets.hasPreviousPage()) {
               nextAction = now + 150L;
               Pets.click(Pets.previousPageSlot());
               Debug.chat("topaz", "no bal pet on page " + where + " — back a page to start from the first");
               return Menu.GOING;
            } else {
               petsFromStart = true;
               if (!Pets.hasNextPage()) {
                  Logger.warn("topaz found no bal pet between level 1 and 100 (every page read, ended on " + where + ")");
                  Pets.close(minecraft);
                  return Menu.GAVE_UP;
               } else {
                  nextAction = now + 150L;
                  Pets.click(Pets.nextPageSlot());
                  Debug.chat("topaz", "no bal pet on page " + where + " — next page");
                  return Menu.GOING;
               }
            }
         } else {
            Pets.click(slot);
            petsClicked = true;
            nextAction = now + 800L;
            Debug.chat("topaz", "clicked the bal pet in slot " + slot);
            return Menu.GOING;
         }
      }
   }

   private static void rod(Minecraft minecraft, LocalPlayer self, long now) {
      if (rodCastAt > 0L) {
         if (now - rodCastAt >= 500L) {
            Logger.info("topaz done, warping to the nucleus");
            stop();
            Hollows.warpToNucleus();
         }
      } else {
         Integer slot = Hotbar.slotOf(self, "fishing rod");
         if (slot == null) {
            Chat.warn("Topaz: no Fishing Rod on your hotbar, so your pet stays as it is. Warping to the nucleus.");
            Logger.warn("topaz no fishing rod to cast, pet left on bal");
            stop();
            Hollows.warpToNucleus();
         } else if (self.getInventory().getSelectedSlot() != slot) {
            self.getInventory().setSelectedSlot(slot);
            nextAction = now + 150L;
         } else if (now >= nextAction) {
            minecraft.gameMode.useItem(self, InteractionHand.MAIN_HAND);
            self.swing(InteractionHand.MAIN_HAND);
            rodCastAt = now;
            Logger.info("topaz rod cast, waiting 500ms for the pet swap");
         }
      }
   }

   private static void armRod() {
      rodCastAt = 0L;
      nextAction = 0L;
   }

   private static Menu wardrobe(Minecraft minecraft, long now) {
      if (now - wardrobeSince > 15000L) {
         Logger.warn(
            "topaz wardrobe did not answer, set="
               + wardrobeSet
               + " waited=15s menu="
               + (minecraft.screen == null ? "none ever opened" : "\"" + Wardrobe.title() + "\"")
         );
         return Menu.GAVE_UP;
      } else if (!Wardrobe.open()) {
         if (wardrobeClicked) {
            return now < nextAction ? Menu.GOING : Menu.DONE;
         } else if (now >= nextAction && !wardrobeAsked) {
            if (!Wardrobe.send(minecraft)) {
               Logger.warn("topaz could not send /wardrobe, no connection");
               return Menu.GAVE_UP;
            } else {
               wardrobeAsked = true;
               Debug.chat("topaz", "sent /wardrobe for set " + wardrobeSet);
               return Menu.GOING;
            }
         } else {
            if (minecraft.screen != null && !saidTitle) {
               saidTitle = true;
               Debug.chat("topaz", "a menu is open and it is not the wardrobe — title \"" + Wardrobe.title() + "\"");
            }

            return Menu.GOING;
         }
      } else if (now < nextAction) {
         return Menu.GOING;
      } else if (wardrobeClicked) {
         Wardrobe.close(minecraft);
         return Menu.DONE;
      } else if (!saidContents) {
         saidContents = true;
         Debug.chat("topaz", "wardrobe open, title \"" + Wardrobe.title() + "\": " + Wardrobe.contents());
         Logger.info("topaz wardrobe open for set " + wardrobeSet + ", title=\"" + Wardrobe.title() + "\" items=" + Wardrobe.contents());
         nextAction = now + 400L;
         return Menu.GOING;
      } else {
         int slot = Wardrobe.slotOfSetByName(wardrobeSet);
         if (slot >= 0) {
            if (Wardrobe.locked(slot)) {
               Chat.warn("Topaz: wardrobe set " + wardrobeSet + " is locked. Pick a set you have in Auto Nucleus.");
               Wardrobe.close(minecraft);
               return Menu.GAVE_UP;
            } else {
               nextAction = now + 150L;
               Wardrobe.click(slot);
               wardrobeClicked = true;
               nextAction = now + 800L;
               Debug.chat("topaz", "clicked set " + wardrobeSet + " in slot " + slot);
               return Menu.GOING;
            }
         } else {
            int[] page = Wardrobe.page();
            int wanted = Wardrobe.pageOf(wardrobeSet);
            if (page != null && page[0] != wanted) {
               boolean forward = page[0] < wanted;
               if (forward ? Wardrobe.hasNextPage() : Wardrobe.hasPreviousPage()) {
                  nextAction = now + 400L;
                  Wardrobe.click(forward ? Wardrobe.nextPageSlot() : Wardrobe.previousPageSlot());
                  Debug.chat(
                     "topaz",
                     "set "
                        + wardrobeSet
                        + " is on page "
                        + wanted
                        + ", we are on "
                        + page[0]
                        + "/"
                        + page[1]
                        + " — "
                        + (forward ? "next" : "previous")
                        + " page"
                  );
                  return Menu.GOING;
               } else {
                  Logger.warn(
                     "topaz found no wardrobe set, set="
                        + wardrobeSet
                        + " wanted page="
                        + wanted
                        + " on page="
                        + page[0]
                        + "/"
                        + page[1]
                        + " (there is no "
                        + (forward ? "Next" : "Previous")
                        + " Page arrow to follow)"
                  );
                  Wardrobe.close(minecraft);
                  return Menu.GAVE_UP;
               }
            } else {
               nextAction = now + 150L;
               int guess = Wardrobe.slotOf(wardrobeSet);
               Wardrobe.click(guess);
               wardrobeClicked = true;
               nextAction = now + 800L;
               Debug.chat(
                  "topaz",
                  "no dye named \"Slot "
                     + wardrobeSet
                     + "\" on page "
                     + (page == null ? "(untitled)" : String.valueOf(page[0]))
                     + " — clicking slot "
                     + guess
                     + " by position instead"
               );
               return Menu.GOING;
            }
         }
      }
   }

   private static void arm(LocalPlayer self) {
      Integer terminator = Hotbar.slotOf(self, "terminator");
      Integer shortbow = terminator != null ? null : Hotbar.slotOfShortbow(self);
      bowSlot = terminator != null ? terminator : shortbow;
      bowName = terminator != null ? "Terminator" : (shortbow != null ? self.getInventory().getItem(shortbow).getHoverName().getString() : null);
      if (bowSlot == null) {
         Chat.warn("Topaz: no shortbow on your hotbar. Put one there and run .topaz again.");
         stop();
      } else {
         if (self.getInventory().getSelectedSlot() != bowSlot) {
            self.getInventory().setSelectedSlot(bowSlot);
         }

         Logger.info("topaz holding the bow, waiting for bal, bow=" + bowName);
         enter(Step.WAIT);
      }
   }

   private static void awaitBal(LocalPlayer self, ClientLevel level, long now) {
      Entity bal = bal(self, level);
      if (bal != null) {
         Logger.info("topaz bal is up, shooting, size=" + (bal instanceof MagmaCube cube ? cube.getSize() : "?"));
         lastCloak = 0L;
         nextAction = 0L;
         enter(Step.FIGHT);
      } else {
         if (now - stepSince > 180000L) {
            Chat.warn("Topaz: Bal was not seen for 3 minutes, stopped. If he was there, lower Bal Minimum Size in Auto Nucleus.");
            Logger.warn("topaz bal never turned up, waited=180s minSize=" + minSize());
            stop();
         }
      }
   }

   private static void fight(Minecraft minecraft, LocalPlayer self, ClientLevel level, long now) {
      Entity bal = bal(self, level);
      String dead = deathReason(bal);
      if (dead != null) {
         beaten(dead);
      } else if (bal == null) {
         releaseKey();
         PathAim.clear();
         if (now - stepSince > 300000L) {
            Chat.error("Topaz: lost track of Bal, stopped.");
            stop();
         }
      } else if (now - stepSince > 300000L) {
         Chat.error("Topaz: still fighting Bal after 5 minutes, stopped.");
         stop();
      } else {
         float[] look = RotationUtils.look(self.getEyePosition(), bal.getBoundingBox().getCenter());
         PathAim.aim(look[0], look[1]);
         hop();
         if (cloakDue(now)) {
            releaseKey();
            if (cloak(minecraft, self, now)) {
               return;
            }
         }

         float error = RotationUtils.angleBetween(self.getYRot(), self.getXRot(), look[0], look[1]);
         if (error > 4.0F) {
            releaseKey();
         } else if (bowSlot != null && self.getInventory().getSelectedSlot() != bowSlot) {
            releaseKey();
            self.getInventory().setSelectedSlot(bowSlot);
         } else {
            holdKey(self, bal, error);
         }
      }
   }

   private static String deathReason(Entity bal) {
      if (bal != null) {
         balGone = 0;
         int size = bal instanceof MagmaCube cube ? cube.getSize() : 0;
         if (bal.getId() != balId) {
            balId = bal.getId();
            balPeak = size;
            balAt = bal.position();
            Debug.chat("topaz", "tracking Bal id=" + balId + " size=" + size);
            return null;
         } else {
            if (balAt != null && bal.position().distanceToSqr(balAt) > 64.0) {
               Debug.chat(
                  "topaz",
                  String.format(
                     Locale.ROOT,
                     "Bal jumped %.1f blocks in a tick — the teleport, if the owner's reading is right",
                     Math.sqrt(bal.position().distanceToSqr(balAt))
                  )
               );
            }

            balAt = bal.position();
            if (size > balPeak) {
               balPeak = size;
               return null;
            } else if (size < balPeak) {
               Debug.chat("topaz", "Bal shrank from " + balPeak + " to " + size + " — dead");
               return "he shrank from size " + balPeak + " to " + size;
            } else {
               return null;
            }
         }
      } else {
         return balId != -1 && ++balGone >= 10 ? "he is gone, having peaked at size " + balPeak : null;
      }
   }

   private static void forgetBal() {
      balId = -1;
      balPeak = 0;
      balAt = null;
      balGone = 0;
   }

   private static void beaten(String why) {
      releaseKey();
      releaseJump();
      PathAim.clear();
      forgetBal();
      Logger.info("topaz bal is down, clicking the crystal's barrier, why=" + why);
      toPress(System.currentTimeMillis());
   }

   private static void hop() {
      if (!jumpHeld || !Minecraft.getInstance().options.keyJump.isDown()) {
         Minecraft.getInstance().options.keyJump.setDown(true);
         jumpHeld = true;
      }
   }

   private static void toPress(long now) {
      PathAim.clear();
      barrierPos = null;
      nextAction = 0L;
      enter(Step.PRESS);
   }

   private static boolean cloakDue(long now) {
      return !cloakMissing && (lastCloak == 0L || now - lastCloak >= 20500L);
   }

   private static boolean cloak(Minecraft minecraft, LocalPlayer self, long now) {
      Integer sword = Hotbar.slotOf(self, "wither cloak sword");
      if (sword == null) {
         cloakMissing = true;
         Debug.chat("topaz", "no \"wither cloak sword\" on the hotbar — fighting without it");
         return false;
      } else if (self.getInventory().getSelectedSlot() != sword) {
         self.getInventory().setSelectedSlot(sword);
         return true;
      } else {
         lastCloak = now;
         int held = sword;
         TickTasks.schedule(0, () -> {
            Minecraft client = Minecraft.getInstance();
            LocalPlayer player = client.player;
            if (step == Step.FIGHT && player != null && client.gameMode != null && player.getInventory().getSelectedSlot() == held) {
               client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
               player.swing(InteractionHand.MAIN_HAND);
               Debug.chat("topaz", "wither cloak on");
            }
         });
         return true;
      }
   }

   private static Entity bal(LocalPlayer self, ClientLevel level) {
      if (balId != -1) {
         Entity tracked = level.getEntity(balId);
         if (tracked instanceof MagmaCube && tracked.isAlive()) {
            return tracked;
         }
      }

      int floor = minSize();
      AABB around = self.getBoundingBox().inflate(48.0);
      MagmaCube best = null;
      StringBuilder seen = Debug.on("topaz") ? new StringBuilder() : null;

      for (Entity entity : level.getEntities(self, around)) {
         if (entity instanceof MagmaCube cube) {
            if (seen != null) {
               seen.append(seen.isEmpty() ? "" : ", ").append(cube.getSize());
            }

            if (cube.getSize() >= floor && (best == null || cube.getSize() > best.getSize())) {
               best = cube;
            }
         }
      }

      if (best == null && seen != null) {
         Debug.chat("topaz", "no magma cube of size " + floor + "+ within 48. Sizes in the box: " + (seen.isEmpty() ? "none" : seen.toString()));
      }

      return best;
   }

   private static void press(Minecraft minecraft, LocalPlayer self, ClientLevel level, long now) {
      if (now - stepSince > 120000L) {
         Chat.error("Topaz: the crystal did not drop after two minutes of clicking, stopped.");
         stop();
      } else {
         CrystalState state = Hollows.crystal(Hollows$Crystal.TOPAZ);
         if (state == CrystalState.NOT_PLACED || state == CrystalState.PLACED) {
            collected();
         } else if (now >= nextAction) {
            nextAction = now + 500L;
            BlockPos barrier = barrierPos != null && level.getBlockState(barrierPos).is(Blocks.BARRIER) && CrystalBarrier.inReach(self, barrierPos)
               ? barrierPos
               : CrystalBarrier.find(level, self.blockPosition(), 8, 5, "topaz");
            if (barrier != null && CrystalBarrier.inReach(self, barrier)) {
               barrierPos = barrier;
               CrystalBarrier.punchNextTick(barrier, "topaz", () -> step == Step.PRESS);
            } else {
               Debug.chat("topaz", "no barrier in reach of " + self.blockPosition().toShortString());
            }
         }
      }
   }

   private static void collected() {
      releaseKey();
      PathAim.clear();
      if (!AutoNucleusModule.balArmorSwapOn()) {
         Chat.send(
            AutoNucleusModule.balPetSwapOn()
               ? "Topaz: crystal collected. Putting your pet back, then warping to the nucleus."
               : "Topaz: crystal collected. Warping to the nucleus."
         );
         toRodOrHome();
      } else {
         armWardrobe(AutoNucleusModule.balDefaultSet());
         enter(Step.SWAP_OUT);
         Chat.send("Topaz: crystal collected. Changing back to wardrobe set " + wardrobeSet + " and putting your pet back, then warping to the nucleus.");
      }
   }

   private static void enter(Step next) {
      step = next;
      stepSince = System.currentTimeMillis();
   }

   private static void holdKey(LocalPlayer self, Entity bal, float error) {
      Minecraft minecraft = Minecraft.getInstance();
      if (!keyHeld || !minecraft.options.keyUse.isDown()) {
         minecraft.options.keyUse.setDown(true);
         keyHeld = true;
         Debug.chat("topaz", String.format(Locale.ROOT, "holding right click — Bal %.1f blocks off, aim error %.2f", Math.sqrt(self.distanceToSqr(bal)), error));
      }

      keepFiringThroughChat(minecraft, self);
   }

   private static void keepFiringThroughChat(Minecraft minecraft, LocalPlayer self) {
      if (minecraft.screen instanceof ChatScreen) {
         if (minecraft.options.keyUse.isDown() && !self.isUsingItem()) {
            ((InvokerMinecraft)minecraft).ashfall$startUseItem();
         }
      }
   }

   private static void releaseKey() {
      if (keyHeld) {
         Minecraft.getInstance().options.keyUse.setDown(false);
      }

      keyHeld = false;
   }

   private static void releaseJump() {
      if (jumpHeld) {
         Minecraft.getInstance().options.keyJump.setDown(false);
      }

      jumpHeld = false;
   }

   private static String strip(String text) {
      String plain = ChatFormatting.stripFormatting(text);
      return (plain == null ? text : plain).toLowerCase(Locale.ROOT);
   }
}
