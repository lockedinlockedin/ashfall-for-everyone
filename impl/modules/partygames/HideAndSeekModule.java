package com.notmeower.client.impl.modules.partygames;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.Render2DEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.partygames.HideAndSeekTracker;
import com.notmeower.client.impl.utils.EspStyle;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$Bounds;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class HideAndSeekModule extends Module {
   public static HideAndSeekModule I;
   private static final double PAIR_GAP_SQ = 0.8464;
   private static final double PAIR_DY = 1.15;
   private final RgbSetting color = this.register(new RgbSetting("Colour", -7811841).describe("The box colour drawn on a prop that has moved."));
   private final NumberSetting maxRange = this.register(
      new NumberSetting("Max range", 64.0, 16.0, 128.0, 4.0, "m").describe("How far away a prop can be and still be boxed.")
   );
   private final EspStyle style = new EspStyle("3D corners", 28.0, 2.0, 18.0);

   public HideAndSeekModule() {
      super("Hide and Seek", "Draws an ESP box over the actual players that are hiding", Category.PARTY_GAMES, -1);

      for (Setting<?> row : this.style.settings()) {
         this.register(row);
      }

      I = this;
   }

   public static boolean on() {
      return I != null && I.isEnabled();
   }

   public static double maxRange() {
      return I == null ? 64.0 : I.maxRange.get();
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         String plain = ChatFormatting.stripFormatting(event.getMessage());
         HideAndSeekTracker.onChatMessagePlain(plain == null ? null : plain.trim());
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      HideAndSeekTracker.onTick();
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      HideAndSeekTracker.reset();
   }

   @Override
   protected void onDisable() {
      HideAndSeekTracker.reset();
   }

   @EventHandler
   private void onRender(Render2DEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      if (level != null && self != null && Screens.worldOverlaysVisible()) {
         if (HideAndSeekTracker.inHideAndSeek()) {
            List<ArmorStand> targets = this.collect(minecraft, level, self);
            if (!targets.isEmpty()) {
               WorldRender$View view = WorldRender.camera();
               if (view != null) {
                  float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
                  float stroke = this.style.lineWidth();
                  int argb = this.color.argb();
                  double range = maxRange();
                  Vec3 eye = self.getEyePosition(partialTick);
                  this.style.ring(view);

                  for (ArmorStand stand : targets) {
                     AABB box = EspStyle.interpolated(stand, partialTick).inflate(0.02);
                     double fraction = eye.distanceTo(box.getCenter()) / Math.max(1.0, range);
                     WorldRender$Bounds bounds = this.style.draw(view, box, argb, stroke, fraction);
                     if (bounds != null) {
                        this.style.tracer(view, box.getCenter(), argb, fraction);
                     }
                  }
               }
            }
         }
      }
   }

   private List<ArmorStand> collect(Minecraft minecraft, ClientLevel level, LocalPlayer self) {
      double range = maxRange();
      double maxSq = range * range;
      Vec3 origin = self.getEyePosition(1.0F);
      AABB query = self.getBoundingBox().inflate(range + 2.0);
      List<ArmorStand> found = new ArrayList();

      for (ArmorStand stand : level.getEntitiesOfClass(ArmorStand.class, query)) {
         if (stand.isAlive() && HideAndSeekTracker.isTrackedHider(stand.getUUID()) && !(origin.distanceToSqr(stand.getX(), stand.getY(), stand.getZ()) > maxSq)
            )
          {
            found.add(stand);
         }
      }

      if (found.size() > 1) {
         resolveAdjacentPairs(found);
      }

      return found;
   }

   private static void resolveAdjacentPairs(List<ArmorStand> list) {
      int count = list.size();
      boolean[] visited = new boolean[count];
      Set<Integer> remove = new HashSet();

      for (int start = 0; start < count; start++) {
         if (!visited[start]) {
            List<Integer> cluster = new ArrayList();
            ArrayDeque<Integer> queue = new ArrayDeque();
            queue.add(start);
            visited[start] = true;

            while (!queue.isEmpty()) {
               int current = (Integer)queue.poll();
               cluster.add(current);
               ArmorStand stand = (ArmorStand)list.get(current);

               for (int other = 0; other < count; other++) {
                  if (!visited[other] && adjacent(stand, (ArmorStand)list.get(other))) {
                     visited[other] = true;
                     queue.add(other);
                  }
               }
            }

            if (cluster.size() > 1) {
               int winner = pickClusterWinner(cluster, list);

               for (int index : cluster) {
                  if (winner < 0 || index != winner) {
                     remove.add(index);
                  }
               }
            }
         }
      }

      if (!remove.isEmpty()) {
         List<Integer> order = new ArrayList(remove);
         order.sort((a, b) -> Integer.compare(b, a));

         for (int indexx : order) {
            list.remove(indexx);
         }
      }
   }

   private static boolean adjacent(ArmorStand a, ArmorStand b) {
      double dx = a.getX() - b.getX();
      double dy = a.getY() - b.getY();
      double dz = a.getZ() - b.getZ();
      return dx * dx + dz * dz <= 0.8464 && Math.abs(dy) <= 1.15;
   }

   private static int pickClusterWinner(List<Integer> cluster, List<ArmorStand> list) {
      int best = -1;
      int bestScore = -1;
      boolean bestHead = false;

      for (int index : cluster) {
         ArmorStand stand = (ArmorStand)list.get(index);
         int score = HideAndSeekTracker.disguiseItemScore(stand);
         boolean head = !stand.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
         if (best < 0 || score > bestScore) {
            best = index;
            bestScore = score;
            bestHead = head;
         } else if (score == bestScore && score > 0) {
            if (head && !bestHead) {
               best = index;
               bestHead = true;
            } else if (head == bestHead && stand.getY() > ((ArmorStand)list.get(best)).getY()) {
               best = index;
            }
         }
      }

      return bestScore <= 0 ? -1 : best;
   }
}
