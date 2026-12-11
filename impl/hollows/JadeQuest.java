package com.notmeower.client.impl.hollows;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.WorldWarps;
import com.notmeower.client.impl.hollows.Hollows.CrystalState;
import com.notmeower.client.impl.hollows.JadeQuest.Step;
import com.notmeower.client.impl.utils.AntiBot;
import com.notmeower.client.impl.utils.ConfigPaths;
import com.notmeower.client.impl.utils.ItemTags;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.ClientAsset.Texture;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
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
public final class JadeQuest {
   public static final String DEBUG = "jade";
   private static final String FOUND_LINE = "crystal found";
   private static final String NOT_EARNED_LINE = "earned this crystal";
   private static final String RESTORED_LINE = "already restored this";
   private static final double NPC_REACH = 4.0;
   private static final long GIVE_INTERVAL_MS = 500L;
   private static final long PRESS_INTERVAL_MS = 500L;
   private static final int GIVE_ATTEMPTS = 20;
   private static final int NEAR = 6;
   private static final int NEAR_Y = 4;
   private static final long PRESS_TIMEOUT_MS = 120000L;
   private static final long WARP_TIMEOUT_MS = 20000L;
   private static final long SCAN_TIMEOUT_MS = 30000L;
   private static final long IDENTIFY_MS = 4000L;
   private static final int HORIZON = 70;
   private static final int HORIZON_Y = 8;
   private static final Map<String, JadeQuest.Keeper> SKINS = new HashMap();
   private static boolean skinsLoaded;
   private static Step step;
   private static BlockPos column;
   private static BlockPos crystalSpot;
   private static final List<JadeQuest.Keeper> pending = new ArrayList();
   private static final Map<UUID, JadeQuest.Keeper> known = new HashMap();
   private static final EnumMap<JadeQuest.Keeper, BlockPos> spots = new EnumMap(JadeQuest.Keeper.class);
   private static final Set<UUID> notWanted = new HashSet();
   private static long scanningSince;
   private static UUID visiting;
   private static long visitingSince;
   private static JadeQuest.Keeper current;
   private static BlockPos barrierPos;
   private static long nextAction;
   private static long pressingSince;
   private static long warpAskedAt;
   private static int gives;
   private static int handed;
   private static final EnumSet<JadeQuest.Keeper> settled = EnumSet.noneOf(JadeQuest.Keeper.class);
   private static boolean rechecked;
   private static int toolsAtStart;
   private static boolean warpAsked;
   private static boolean lookAsked;
   private static boolean wasWarping;
   private static int warps;
   private static BlockPos warpTarget;
   private static String pausedBy;

   private JadeQuest() {
   }

   public static boolean running() {
      return step != null;
   }

   public static void start(BlockPos divanColumn, BlockPos marker) {
      column = divanColumn;
      crystalSpot = marker;
      pending.clear();
      LocalPlayer self = Minecraft.getInstance().player;
      List<String> missing = new ArrayList();
      StringBuilder found = new StringBuilder();

      for (JadeQuest.Keeper keeper : JadeQuest.Keeper.values()) {
         Integer slot = self == null ? null : inventorySlotOf(self, keeper);
         if (slot != null) {
            pending.add(keeper);
            ItemStack stack = (ItemStack)self.getInventory().getNonEquipmentItems().get(slot);
            found.append(found.isEmpty() ? "" : ", ").append(keeper.ore).append(": ").append(ItemTags.skyblockId(stack)).append(" in slot ").append(slot);
         } else {
            missing.add(keeper.shown());
         }
      }

      if (self != null && Debug.on("jade")) {
         StringBuilder scavenged = new StringBuilder();

         for (ItemStack stack : self.getInventory().getNonEquipmentItems()) {
            if (!stack.isEmpty() && strip(stack.getHoverName().getString()).contains("scavenged")) {
               scavenged.append(scavenged.isEmpty() ? "" : ", ").append(stack.getHoverName().getString()).append(" = ").append(ItemTags.skyblockId(stack));
            }
         }

         Debug.chat("jade", "scavenged items: " + (scavenged.isEmpty() ? "none" : scavenged));
      }

      if (!found.isEmpty()) {
         Logger.info("jade tools found, " + found);
      }

      current = null;
      barrierPos = null;
      spots.clear();
      known.clear();
      notWanted.clear();
      visiting = null;
      scanningSince = 0L;
      wasWarping = false;
      warpTarget = null;
      warps = 0;
      loadSkins();
      nextAction = 0L;
      gives = 0;
      handed = 0;
      settled.clear();
      rechecked = false;
      warpAsked = false;
      if (!missing.isEmpty()) {
         Logger.info("jade skipping keepers with no tool, keepers=" + String.join(", ", missing));
      }

      if (pending.isEmpty()) {
         Logger.info("jade has no scavenged tools at all, going for the crystal anyway");
         step = Step.RETURN;
      } else {
         Logger.info("jade handing tools to the keepers, tools=" + pending.size());
         step = Step.GO;
      }

      ClientLevel var13 = Minecraft.getInstance().level;
      if (var13 instanceof ClientLevel) {
         identify(var13);
         Debug.chat("jade", npcs(var13).size() + " NPC model(s) in sight, " + known.size() + " already named");
      }

      Debug.chat(
         "jade",
         "start, column=" + divanColumn.toShortString() + ", crystal spot=" + marker.toShortString() + ", keepers=" + pending + ", named=" + spots.keySet()
      );
   }

   public static void stop() {
      if (step != null) {
         Debug.chat("jade", "stopped at " + step);
      }

      NpcAim.release(JadeQuest.class);
      step = null;
      column = null;
      crystalSpot = null;
      pending.clear();
      spots.clear();
      known.clear();
      notWanted.clear();
      visiting = null;
      current = null;
      barrierPos = null;
      warpAsked = false;
   }

   public static void onChat(String raw) {
      if (step != null) {
         String line = strip(raw);
         if (line.contains("keeper") || line.contains("crystal") || line.contains("scavenged")) {
            Debug.chat("jade", "line: " + raw);
         }

         if (step == Step.PRESS && line.contains("crystal found")) {
            collected();
         } else if (step == Step.GIVE && current != null && line.contains("already restored this")) {
            Logger.info("jade keeper already has his tool, keeper=" + current.shown());
            settled.add(current);
            done(current);
         } else {
            if (step == Step.PRESS && line.contains("earned this crystal")) {
               if (recheckOwed()) {
                  return;
               }

               List<String> unsettled = new ArrayList();

               for (JadeQuest.Keeper keeper : JadeQuest.Keeper.values()) {
                  if (!settled.contains(keeper)) {
                     unsettled.add(keeper.shown());
                  }
               }

               Chat.warn(
                  "Jade: the crystal is not earned yet."
                     + (unsettled.isEmpty() ? " A Keeper still needs his tool." : " Not handed a tool this run: " + String.join(", ", unsettled) + ".")
                     + " Find the missing tool with the Metal Detector and run .jade again."
               );
               stop();
            }
         }
      }
   }

   private static boolean recheckOwed() {
      LocalPlayer self = Minecraft.getInstance().player;
      if (!rechecked && self != null) {
         List<JadeQuest.Keeper> owed = new ArrayList();

         for (JadeQuest.Keeper keeper : JadeQuest.Keeper.values()) {
            if (!settled.contains(keeper) && inventorySlotOf(self, keeper) != null) {
               owed.add(keeper);
            }
         }

         if (owed.isEmpty()) {
            return false;
         } else {
            rechecked = true;
            Logger.info("jade crystal refused, going back to keepers still holding a tool in the bag, keepers=" + owed);
            pending.clear();
            pending.addAll(owed);
            notWanted.clear();
            visiting = null;
            scanningSince = 0L;
            current = null;
            barrierPos = null;
            warps = 0;
            warpTarget = null;
            warpAsked = false;
            step = Step.GO;
            ClientLevel var6 = Minecraft.getInstance().level;
            if (var6 instanceof ClientLevel) {
               identify(var6);
            }

            return true;
         }
      } else {
         return false;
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
               if (self.hasContainerOpen() || minecraft.screen != null && !(minecraft.screen instanceof ChatScreen)) {
                  String screen = minecraft.screen == null ? "a container" : minecraft.screen.getClass().getSimpleName();
                  if (!screen.equals(pausedBy)) {
                     pausedBy = screen;
                     Chat.warn("Jade: paused while a menu is open. Close it to carry on.");
                     Logger.info("jade paused behind a screen, screen=" + screen);
                  }

                  return;
               }

               pausedBy = null;
               long nowx = System.currentTimeMillis();
               switch (step.ordinal()) {
                  case 0:
                     go(self, nowx);
                     break;
                  case 1:
                     give(minecraft, self, now, nowx);
                     break;
                  case 2:
                     back(self, nowx);
                     break;
                  case 3:
                     press(minecraft, self, now, nowx);
               }

               return;
            }
         }

         stop();
      }
   }

   private static void go(LocalPlayer self, long now) {
      if (WorldWarps.running()) {
         wasWarping = true;
      } else {
         if (wasWarping) {
            wasWarping = false;
            warpAsked = false;
         }

         Minecraft minecraft = Minecraft.getInstance();
         ClientLevel from = minecraft.level;
         if (from instanceof ClientLevel) {
            identify(from);
            if (pending.isEmpty()) {
               Logger.info("jade keepers done, back to the crystal, handed=" + handed);
               step = Step.RETURN;
               warpAsked = false;
            } else {
               Vec3 fromx = self.position();
               if (visiting != null) {
                  JadeQuest.Keeper who = (JadeQuest.Keeper)known.get(visiting);
                  if (who != null) {
                     visiting = null;
                     if (pending.contains(who)) {
                        current = who;
                        gives = 0;
                        toolsAtStart = inventoryCountOf(self, who);
                        Logger.info("jade keeper identified, handing over his tool, keeper=" + who.shown());
                        step = Step.GIVE;
                        nextAction = 0L;
                     }

                     return;
                  }

                  if (now - visitingSince < 4000L) {
                     return;
                  }

                  Logger.info("jade npc has no keeper nametag, at=" + self.blockPosition().toShortString());
                  notWanted.add(visiting);
                  visiting = null;
               }

               JadeQuest.Keeper nearest = null;
               double best = Double.MAX_VALUE;

               for (JadeQuest.Keeper keeper : pending) {
                  BlockPos spot = (BlockPos)spots.get(keeper);
                  if (spot != null) {
                     double dist = fromx.distanceToSqr(Vec3.atCenterOf(spot));
                     if (dist < best) {
                        best = dist;
                        nearest = keeper;
                     }
                  }
               }

               if (nearest != null) {
                  scanningSince = 0L;
                  BlockPos spot = (BlockPos)spots.get(nearest);
                  if (self.blockPosition().distManhattan(spot) <= 2) {
                     current = nearest;
                     gives = 0;
                     toolsAtStart = inventoryCountOf(self, nearest);
                     Logger.info("jade at the keeper, handing over his tool, keeper=" + nearest.shown());
                     step = Step.GIVE;
                     nextAction = 0L;
                  } else {
                     JadeQuest.Keeper going = nearest;
                     travel(spot, "the " + going.shown(), now, () -> {
                        pending.remove(going);
                        spots.remove(going);
                     });
                  }
               } else {
                  Player unknown = null;
                  best = Double.MAX_VALUE;

                  for (Player npc : npcs(from)) {
                     if (!known.containsKey(npc.getUUID()) && !notWanted.contains(npc.getUUID())) {
                        double dist = fromx.distanceToSqr(npc.position());
                        if (dist < best) {
                           best = dist;
                           unknown = npc;
                        }
                     }
                  }

                  if (unknown != null) {
                     scanningSince = 0L;
                     BlockPos spot = BlockPos.containing(unknown.position());
                     if (self.blockPosition().distManhattan(spot) <= 2) {
                        visiting = unknown.getUUID();
                        visitingSince = now;
                        Debug.chat("jade", "standing in the NPC \"" + strip(unknown.getGameProfile().name()) + "\" — waiting for a nametag");
                     } else {
                        UUID id = unknown.getUUID();
                        travel(spot, "an NPC at " + spot.toShortString(), now, () -> notWanted.add(id));
                     }
                  } else {
                     if (scanningSince == 0L) {
                        scanningSince = now;
                        lookAsked = false;
                        Logger.info("jade no npc in sight, looking from the crystal, keepers=" + pending);
                     }

                     if (!lookAsked && self.blockPosition().distManhattan(crystalSpot) > 4) {
                        lookAsked = true;
                        String refused = WorldWarps.start(crystalSpot);
                        if (refused != null) {
                           Debug.chat("jade", "could not go and look from the crystal: " + refused);
                        }
                     }

                     if (now - scanningSince > 30000L) {
                        Logger.info("jade no npc seen, skipping, keepers=" + pending + " waited=30s");
                        pending.clear();
                     }
                  }
               }
            }
         }
      }
   }

   private static void travel(BlockPos spot, String name, long now, Runnable giveUp) {
      if (warpAsked) {
         if (now - warpAskedAt > 20000L) {
            Logger.info("jade could not get to the target, skipping, target=" + name);
            warpAsked = false;
            giveUp.run();
         }
      } else {
         if (!spot.equals(warpTarget)) {
            warpTarget = spot;
            warps = 0;
         }

         if (++warps > 3) {
            Logger.info("jade three warps without arriving, skipping, target=" + name);
            warpAsked = false;
            warpTarget = null;
            giveUp.run();
         } else {
            warpAsked = true;
            warpAskedAt = now;
            Logger.info("jade warping, target=" + name + " attempt=" + warps);
            String refused = WorldWarps.start(spot);
            if (refused != null) {
               Logger.info("jade warp refused, skipping, target=" + name + " reason=" + refused);
               warpAsked = false;
               giveUp.run();
            }
         }
      }
   }

   private static List<Player> npcs(ClientLevel level) {
      List<Player> found = new ArrayList();

      for (Player player : level.players()) {
         if (AntiBot.isBot(player, true, true)
            && !(Math.abs(player.getX() - column.getX()) > 70.0)
            && !(Math.abs(player.getZ() - column.getZ()) > 70.0)
            && !(Math.abs(player.getY() - column.getY()) > 8.0)) {
            found.add(player);
         }
      }

      return found;
   }

   private static void identify(ClientLevel level) {
      for (Player npc : npcs(level)) {
         UUID id = npc.getUUID();
         if (known.containsKey(id)) {
            spots.put((JadeQuest.Keeper)known.get(id), BlockPos.containing(npc.position()));
         } else {
            JadeQuest.Keeper who = null;
            String skin = skinOf(npc);
            if (skin != null && SKINS.containsKey(skin)) {
               who = (JadeQuest.Keeper)SKINS.get(skin);
               Debug.chat("jade", "NPC at " + npc.blockPosition().toShortString() + " is the " + who.shown() + " by skin");
            } else {
               who = named(level, npc);
               if (who != null) {
                  Debug.chat("jade", "NPC at " + npc.blockPosition().toShortString() + " is the " + who.shown() + " by nametag");
                  if (skin != null && SKINS.put(skin, who) != who) {
                     saveSkins();
                  }
               }
            }

            if (who != null) {
               known.put(id, who);
               spots.put(who, BlockPos.containing(npc.position()));
            }
         }
      }
   }

   private static JadeQuest.Keeper named(ClientLevel level, Player npc) {
      JadeQuest.Keeper who = keeperIn(strip(npc.getGameProfile().name()));
      if (who == null && npc.getDisplayName() != null) {
         who = keeperIn(strip(npc.getDisplayName().getString()));
      }

      if (who != null) {
         return who;
      } else {
         AABB over = npc.getBoundingBox().inflate(1.5, 0.0, 1.5).expandTowards(0.0, 3.0, 0.0);

         for (Entity entity : level.getEntities(npc, over)) {
            if (entity instanceof ArmorStand stand) {
               who = keeperIn(strip(stand.getName().getString()));
               if (who == null && stand.getCustomName() != null) {
                  who = keeperIn(strip(stand.getCustomName().getString()));
               }

               if (who != null) {
                  return who;
               }
            }
         }

         return null;
      }
   }

   private static JadeQuest.Keeper keeperIn(String text) {
      for (JadeQuest.Keeper keeper : JadeQuest.Keeper.values()) {
         if (text.contains(keeper.npc)) {
            return keeper;
         }
      }

      return null;
   }

   private static String skinOf(Player npc) {
      if (npc instanceof AbstractClientPlayer client) {
         try {
            Texture body = client.getSkin().body();
            return body == null ? null : body.texturePath().toString();
         } catch (RuntimeException var3) {
            return null;
         }
      } else {
         return null;
      }
   }

   private static Path skinsFile() {
      return ConfigPaths.mining("JadeQuest").resolve("keepers.json");
   }

   private static void loadSkins() {
      if (!skinsLoaded) {
         skinsLoaded = true;

         try {
            Path file = skinsFile();
            if (!Files.exists(file, new LinkOption[0])) {
               return;
            }

            JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();

            for (String key : json.keySet()) {
               try {
                  SKINS.put(key, JadeQuest.Keeper.valueOf(json.get(key).getAsString()));
               } catch (IllegalArgumentException var5) {
               }
            }

            Debug.chat("jade", SKINS.size() + " Keeper skin(s) known from earlier runs");
         } catch (Exception var6) {
            Debug.chat("jade", "could not read the Keeper skins: " + var6.getMessage());
         }
      }
   }

   private static void saveSkins() {
      try {
         Path file = skinsFile();
         Files.createDirectories(file.getParent());
         JsonObject json = new JsonObject();

         for (Map$Entry<String, JadeQuest.Keeper> entry : SKINS.entrySet()) {
            json.addProperty(entry.getKey(), entry.getValue().name());
         }

         Gson gson = new GsonBuilder().setPrettyPrinting().create();
         Files.writeString(file, gson.toJson(json));
      } catch (Exception var4) {
         Debug.chat("jade", "could not save the Keeper skins: " + var4.getMessage());
      }
   }

   private static void give(Minecraft minecraft, LocalPlayer self, ClientLevel level, long now) {
      int have = inventoryCountOf(self, current);
      if (have == 0 || have < toolsAtStart) {
         handed++;
         settled.add(current);
         Logger.info("jade tool handed, keeper=" + current.shown() + " handed=" + handed + " of=" + (handed + pending.size() - 1));
         done(current);
      } else if (now < nextAction) {
         NpcAim.keep(JadeQuest.class, self);
      } else {
         Entity npc = keeperEntity(self, level, current);
         if (npc == null || insideOf(self, npc) || NpcAim.ready(JadeQuest.class, self, npc.getBoundingBox().getCenter(), "jade")) {
            if (++gives > 20) {
               Logger.info(
                  "jade skipping keeper, keeper=" + current.shown() + " reason=" + (npc == null ? "not within 4 blocks" : "never took his tool in 20 clicks")
               );
               done(current);
            } else {
               nextAction = now + 500L;
               if (npc == null) {
                  Debug.chat("jade", "no " + current.npc + " in reach yet, attempt " + gives);
               } else if (npc.isAlive()) {
                  boolean rightClick = gives > 10;
                  Vec3 at = npc.getBoundingBox().getCenter();
                  if (rightClick) {
                     minecraft.gameMode.interact(self, npc, new EntityHitResult(npc, at), InteractionHand.MAIN_HAND);
                  } else {
                     minecraft.gameMode.attack(self, npc);
                  }

                  self.swing(InteractionHand.MAIN_HAND);
                  Debug.chat(
                     "jade",
                     (rightClick ? "right" : "left")
                        + " clicked the "
                        + current.shown()
                        + (insideOf(self, npc) ? " from inside him" : " from outside him")
                        + ", attempt "
                        + gives
                  );
               }
            }
         }
      }
   }

   private static boolean insideOf(LocalPlayer self, Entity npc) {
      return npc.getBoundingBox().inflate(npc.getPickRadius()).contains(self.getEyePosition());
   }

   private static void done(JadeQuest.Keeper keeper) {
      pending.remove(keeper);
      spots.remove(keeper);
      current = null;
      step = Step.GO;
   }

   private static int inventoryCountOf(LocalPlayer self, JadeQuest.Keeper keeper) {
      int count = 0;

      for (ItemStack stack : self.getInventory().getNonEquipmentItems()) {
         if (keeper.owns(stack)) {
            count++;
         }
      }

      return count;
   }

   private static Integer inventorySlotOf(LocalPlayer self, JadeQuest.Keeper keeper) {
      List<ItemStack> items = self.getInventory().getNonEquipmentItems();

      for (int slot = 0; slot < items.size(); slot++) {
         if (keeper.owns((ItemStack)items.get(slot))) {
            return slot;
         }
      }

      return null;
   }

   private static Entity keeperEntity(LocalPlayer self, ClientLevel level, JadeQuest.Keeper keeper) {
      for (Map$Entry<UUID, JadeQuest.Keeper> entry : known.entrySet()) {
         if (entry.getValue() == keeper) {
            for (Player npc : level.players()) {
               if (npc.getUUID().equals(entry.getKey()) && self.distanceTo(npc) <= 5.0) {
                  return npc;
               }
            }
         }
      }

      return nearestNpc(self, level, keeper.npc);
   }

   private static Entity nearestNpc(LocalPlayer self, ClientLevel level, String wanted) {
      AABB around = self.getBoundingBox().inflate(4.0);
      Entity best = null;
      double bestDist = Double.MAX_VALUE;
      StringBuilder seen = Debug.on("jade") ? new StringBuilder() : null;

      for (Entity entity : level.getEntities(self, around)) {
         String name = strip(entity.getName().getString());
         String shown = entity.getDisplayName() == null ? name : strip(entity.getDisplayName().getString());
         if (seen != null) {
            seen.append(seen.isEmpty() ? "" : ", ").append(name).append(shown.equals(name) ? "" : " (" + shown + ")");
         }

         if (name.contains(wanted) || shown.contains(wanted)) {
            double dist = self.distanceToSqr(entity);
            if (dist < bestDist) {
               bestDist = dist;
               best = entity;
            }
         }
      }

      if (best == null && seen != null) {
         Debug.chat("jade", "no \"" + wanted + "\" in reach. Entities within 4: " + (seen.isEmpty() ? "none" : seen.toString()));
      }

      if (best instanceof ArmorStand stand) {
         Entity body = null;
         double bodyDist = Double.MAX_VALUE;

         for (Entity entity : level.getEntities(stand, stand.getBoundingBox().inflate(1.5, 3.0, 1.5))) {
            if (entity != self && !(entity instanceof ArmorStand)) {
               double dist = stand.distanceToSqr(entity);
               if (dist < bodyDist) {
                  bodyDist = dist;
                  body = entity;
               }
            }
         }

         if (body != null) {
            Debug.chat("jade", "nametag is a stand; clicking the " + body.getClass().getSimpleName() + " under it");
            return body;
         }
      }

      return best;
   }

   private static void back(LocalPlayer self, long now) {
      if (WorldWarps.running()) {
         wasWarping = true;
      } else {
         if (wasWarping) {
            wasWarping = false;
            warpAsked = false;
         }

         if (self.blockPosition().distManhattan(crystalSpot) <= 2) {
            Logger.info("jade on the crystal, clicking the barrier");
            step = Step.PRESS;
            pressingSince = now;
            nextAction = 0L;
            barrierPos = null;
         } else if (warpAsked) {
            if (now - warpAskedAt > 20000L) {
               Chat.warn("Jade: couldn't get back onto the crystal. Stand on it and run .jade again.");
               Logger.warn("jade could not get back onto the crystal, spot=" + crystalSpot.toShortString() + " reason=warp never landed");
               stop();
            }
         } else {
            if (!crystalSpot.equals(warpTarget)) {
               warpTarget = crystalSpot;
               warps = 0;
            }

            if (++warps > 3) {
               Chat.warn("Jade: couldn't get back onto the crystal. Stand on it and run .jade again.");
               Logger.warn("jade could not get back onto the crystal, spot=" + crystalSpot.toShortString() + " reason=three warps without arriving");
               stop();
            } else {
               warpAsked = true;
               warpAskedAt = now;
               String refused = WorldWarps.start(crystalSpot);
               if (refused != null) {
                  Chat.warn("Jade: " + refused + ". Stand on the crystal and run .jade again.");
                  stop();
               }
            }
         }
      }
   }

   private static void press(Minecraft minecraft, LocalPlayer self, ClientLevel level, long now) {
      if (now - pressingSince > 120000L) {
         Chat.error("Jade: the crystal did not drop after two minutes of clicking, stopped. A Keeper may still need his tool.");
         stop();
      } else {
         CrystalState state = Hollows.crystal(Hollows$Crystal.JADE);
         if (state == CrystalState.NOT_PLACED || state == CrystalState.PLACED) {
            collected();
         } else if (now >= nextAction) {
            nextAction = now + 500L;
            BlockPos under = self.blockPosition().below();
            BlockPos barrier = barrierPos != null && level.getBlockState(barrierPos).is(Blocks.BARRIER) && CrystalBarrier.inReach(self, barrierPos)
               ? barrierPos
               : (level.getBlockState(under).is(Blocks.BARRIER) ? under : CrystalBarrier.find(level, self.blockPosition(), 6, 4, "jade"));
            if (barrier != null && CrystalBarrier.inReach(self, barrier)) {
               barrierPos = barrier;
               CrystalBarrier.punchNextTick(barrier, "jade", () -> step == Step.PRESS);
            } else {
               Debug.chat("jade", "no barrier in reach of " + self.blockPosition().toShortString());
            }
         }
      }
   }

   private static void collected() {
      Chat.send("Jade: crystal collected. Warping to the nucleus.");
      stop();
      Hollows.warpToNucleus();
   }

   private static String strip(String text) {
      String plain = ChatFormatting.stripFormatting(text);
      return (plain == null ? text : plain).toLowerCase(Locale.ROOT);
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
   private static enum Keeper {
      GOLD("keeper of gold", "DWARVEN_GOLD_HAMMER", "gold"),
      DIAMOND("keeper of diamond", "DWARVEN_DIAMOND_AXE", "diamond"),
      EMERALD("keeper of emerald", "DWARVEN_EMERALD_HAMMER", "emerald"),
      LAPIS("keeper of lapis", "DWARVEN_LAPIS_SWORD", "lapis");

      final String npc;
      final String tool;
      final String ore;

      private Keeper(String npc, String tool, String ore) {
         this.npc = npc;
         this.tool = tool;
         this.ore = ore;
      }

      boolean owns(ItemStack stack) {
         if (stack != null && !stack.isEmpty()) {
            String id = ItemTags.skyblockId(stack).toUpperCase(Locale.ROOT);
            if (!id.equals(this.tool) && (!id.startsWith("DWARVEN_") || !id.contains(this.ore.toUpperCase(Locale.ROOT)))) {
               String name = JadeQuest.strip(stack.getHoverName().getString());
               return name.contains("scavenged") && name.contains(this.ore);
            } else {
               return true;
            }
         } else {
            return false;
         }
      }

      String shown() {
         return "Keeper of " + this.name().charAt(0) + this.name().substring(1).toLowerCase(Locale.ROOT);
      }
   }
}
