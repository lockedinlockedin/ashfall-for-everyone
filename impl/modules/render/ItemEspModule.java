package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.render.ItemEspModule.Group;
import com.notmeower.client.impl.modules.render.ItemEspModule.Known;
import com.notmeower.client.impl.utils.EspList;
import com.notmeower.client.impl.utils.EspStyle;
import com.notmeower.client.render.threed.EntityMarks;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$Bounds;
import com.notmeower.client.render.threed.WorldRender$View;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class ItemEspModule extends Module {
   public static ItemEspModule I;
   private static final int MAX_DRAWN = 256;
   private static final double REACH = 1.0;
   private final ModeSetting show = this.register(
      new ModeSetting("Show", "All items", "All items", "Listed items").describe("Box every dropped item, or only the ones on the list.")
   );
   private final RgbSetting itemColour = this.register(new RgbSetting("Item colour", -1).describe("The colour of items that are not on the list."));
   private final EspList items = new EspList(this, "Items", "gold_ingot");
   private final ActionSetting addHeld;
   private final ActionSetting clearList;
   private final BooleanSetting matchNames;
   private final BooleanSetting group;
   private final EspStyle style;
   private final BooleanSetting throughWalls;
   private final NumberSetting range;
   private Map<Integer, Known> known;
   private List<Group> drawn;
   private Map<Integer, Integer> marked;
   private String listSource;
   private String[] listKeys;
   private String[] listWords;

   public ItemEspModule() {
      super("Item ESP", "Customizable on ground item ESP", Category.RENDER, -1);
      this.register(this.items.setting());
      this.addHeld = this.register(
         new ActionSetting("Add held item", "Add", this::addHeld)
            .armedWhen(() -> held() != null)
            .describe("Adds whatever you are holding to the list of items to box.")
      );
      this.clearList = this.register(
         new ActionSetting("Clear list", "Clear", this.items::clear).armedWhen(() -> !this.items.ids().isEmpty()).describe("Empties that list.")
      );
      this.matchNames = this.register(new BooleanSetting("Match names", true).describe("Matches items by name, so renamed items still count."));
      this.group = this.register(
         new BooleanSetting("Group stacks", true).describe("Draws a pile of the same item as one box with the total count, instead of a box per drop.")
      );
      this.style = new EspStyle("3D", 25.0, 1.5, 14.0).withoutChams();

      for (Setting<?> row : this.style.settings()) {
         this.register(row);
      }

      this.throughWalls = this.register(new BooleanSetting("Through walls", true).describe("Draws the boxes through walls."));
      this.range = this.register(new NumberSetting("Range", 64.0, 8.0, 128.0, 4.0, "m").describe("How far away a dropped item can be and still be boxed."));
      this.known = new HashMap();
      this.drawn = List.of();
      this.marked = Map.of();
      this.listSource = null;
      this.listKeys = new String[0];
      this.listWords = new String[0];
      I = this;
      this.items.attach();
      this.itemColour.visibleWhen(() -> this.show.is("All items"));
      EntityMarks.register(entity -> {
         if (!this.isEnabled()) {
            return null;
         } else {
            Integer argb = (Integer)this.marked.get(entity.getId());
            return argb == null ? null : this.style.look(argb, 0);
         }
      });
   }

   public EspList items() {
      return this.items;
   }

   public static String held() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) {
         return null;
      } else {
         ItemStack stack = player.getMainHandItem();
         if (stack.isEmpty()) {
            return null;
         } else {
            Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            return id == null ? null : id.getPath();
         }
      }
   }

   private void addHeld() {
      this.items.add(held());
   }

   @Override
   protected void onDisable() {
      this.clear();
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.clear();
   }

   private void clear() {
      this.known = new HashMap();
      this.drawn = List.of();
      this.marked = Map.of();
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      if (level != null && self != null) {
         String source = this.items.setting().get();
         boolean byName = this.matchNames.get();
         if (!source.equals(this.listSource)) {
            this.listSource = source;
            this.listKeys = (String[])this.items.ids().toArray(new String[0]);
            this.listWords = new String[this.listKeys.length];

            for (int i = 0; i < this.listKeys.length; i++) {
               this.listWords[i] = this.listKeys[i].replace('_', ' ');
            }

            this.known = new HashMap();
         }

         boolean all = this.show.is("All items");
         boolean grouping = this.group.get();
         Vec3 at = self.position();
         double maxSq = this.range.get() * this.range.get();
         Map<Integer, Known> nextKnown = new HashMap();
         Map<String, Long2ObjectOpenHashMap<Group>> byKey = new HashMap();
         Map<Integer, Group> owners = new HashMap();
         List<Group> groups = new ArrayList();

         for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof ItemEntity item) {
               ItemStack stack = item.getItem();
               if (!stack.isEmpty()) {
                  double distSq = item.distanceToSqr(at);
                  if (!(distSq > maxSq)) {
                     Known what = (Known)this.known.get(item.getId());
                     if (what == null || what.stack() != stack) {
                        what = this.know(stack, byName);
                     }

                     nextKnown.put(item.getId(), what);
                     if (!what.entry().isEmpty() || all) {
                        Long2ObjectOpenHashMap<Group> cells = null;
                        Group into = null;
                        if (grouping) {
                           cells = (Long2ObjectOpenHashMap<Group>)byKey.computeIfAbsent(what.groupKey(), key -> new Long2ObjectOpenHashMap());
                           into = nearby(cells, item);
                        }

                        if (into == null) {
                           int argb = what.entry().isEmpty() ? this.itemColour.argb() : this.items.colourOf(what.entry());
                           into = new Group(item, argb | 0xFF000000, what.name());
                           into.distSq = distSq;
                           groups.add(into);
                        }

                        if (cells != null) {
                           cells.putIfAbsent(cellOf(item.getX(), item.getY(), item.getZ()), into);
                        }

                        into.add(item, stack.getCount());
                        into.distSq = Math.min(into.distSq, distSq);
                        owners.put(item.getId(), into);
                     }
                  }
               }
            }
         }

         this.known = nextKnown;
         groups.removeIf(gx -> gx.parent != null);
         groups.sort((a, b) -> Double.compare(a.distSq, b.distSq));
         if (groups.size() > 256) {
            groups = new ArrayList(groups.subList(0, 256));
         }

         for (Group g : groups) {
            g.label = g.count > 1 ? g.name + " x" + g.count : g.name;
         }

         Map<Integer, Integer> nextMarked = new HashMap();

         for (Map$Entry<Integer, Group> owner : owners.entrySet()) {
            Group g = owner.getValue().root();
            if (g.label != null) {
               nextMarked.put(owner.getKey(), g.argb);
            }
         }

         this.drawn = groups;
         this.marked = nextMarked;
      } else {
         this.clear();
      }
   }

   private static Group nearby(Long2ObjectOpenHashMap<Group> cells, ItemEntity item) {
      double x = item.getX();
      double y = item.getY();
      double z = item.getZ();
      int cx = (int)Math.floor(x);
      int cy = (int)Math.floor(y);
      int cz = (int)Math.floor(z);
      Group into = null;

      for (int dx = -1; dx <= 1; dx++) {
         for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -1; dz <= 1; dz++) {
               Group cell = (Group)cells.get(BlockPos.asLong(cx + dx, cy + dy, cz + dz));
               if (cell != null) {
                  Group g = cell.root();
                  if (g != into
                     && !(x < g.minX - 1.0)
                     && !(x > g.maxX + 1.0)
                     && !(y < g.minY - 1.0)
                     && !(y > g.maxY + 1.0)
                     && !(z < g.minZ - 1.0)
                     && !(z > g.maxZ + 1.0)) {
                     if (into == null) {
                        into = g;
                     } else {
                        into.absorb(g);
                     }
                  }
               }
            }
         }
      }

      return into;
   }

   private static long cellOf(double x, double y, double z) {
      return BlockPos.asLong((int)Math.floor(x), (int)Math.floor(y), (int)Math.floor(z));
   }

   private Known know(ItemStack stack, boolean byName) {
      Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
      String path = id == null ? "" : id.getPath();
      String name = stack.getHoverName().getString();
      String entry = "";

      for (String key : this.listKeys) {
         if (key.equals(path)) {
            entry = key;
            break;
         }
      }

      if (entry.isEmpty() && byName) {
         String lower = name.toLowerCase(Locale.ROOT);

         for (int i = 0; i < this.listKeys.length; i++) {
            if (lower.contains(this.listWords[i])) {
               entry = this.listKeys[i];
               break;
            }
         }
      }

      return new Known(stack, name, entry, path + "|" + name);
   }

   @EventHandler
   private void onOverlay(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      List<Group> groups = this.drawn;
      if (self != null && !groups.isEmpty() && Screens.worldOverlaysVisible() && !minecraft.options.hideGui) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
            Vec3 eye = self.getPosition(partialTick);
            double maxDist = this.range.get();
            boolean walls = this.throughWalls.get();
            boolean labels = this.style.labelsOn();
            this.style.ring(view);

            for (Group g : groups) {
               AABB box = g.members == 1 ? EspStyle.interpolated(g.first, partialTick) : new AABB(g.minX, g.minY, g.minZ, g.maxX, g.maxY, g.maxZ);
               Vec3 centre = box.getCenter();
               double dist = eye.distanceTo(centre);
               if (!(dist > maxDist) && (walls || WorldRender.lineOfSight(g.first.getId(), box))) {
                  double fraction = dist / Math.max(1.0, maxDist);
                  WorldRender$Bounds bounds = this.style.draw(view, box, g.argb, this.style.lineWidth(), fraction);
                  if (bounds != null) {
                     this.style.tracer(view, centre, g.argb, fraction);
                     if (labels) {
                        this.style.label(bounds, g.label, g.argb, dist);
                     }
                  }
               }
            }
         }
      }
   }
}
