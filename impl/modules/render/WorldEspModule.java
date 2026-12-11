package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.render.WorldEspModule.1;
import com.notmeower.client.impl.modules.render.WorldEspModule.Target;
import com.notmeower.client.impl.utils.EspStyle;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.TargetKind;
import com.notmeower.client.impl.utils.TargetKind.Scan;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$Bounds;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.Display.ItemDisplay;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class WorldEspModule extends Module {
   private static final float WAYPOINT_LABEL_SIZE = 11.0F;
   private BooleanSetting chests = this.register(new BooleanSetting("Chests", true).describe("Boxes chests."));
   private BooleanSetting enemies = this.register(new BooleanSetting("Enemies", true).describe("Boxes hostile mobs."));
   private BooleanSetting loot = this.register(new BooleanSetting("Loot", false).describe("Boxes loot on the ground."));
   private BooleanSetting deadBodies = this.register(new BooleanSetting("Dead bodies", true).alias("Players").describe("Boxes downed players."));
   private BooleanSetting portals = this.register(new BooleanSetting("Portals", true).describe("Boxes portals."));
   private BooleanSetting shrines = this.register(new BooleanSetting("Revive shrines", true).describe("Boxes revive shrines."));
   private BooleanSetting doors = this.register(new BooleanSetting("Doors", true).describe("Boxes doors."));
   private BooleanSetting midgates = this.register(new BooleanSetting("Midgates (to centre)", true).describe("Draws the gates on the way to the middle."));
   private BooleanSetting centerWaypoint = this.register(
      new BooleanSetting("Centre waypoint", true).describe("Puts a marker at the map's centre. Set it with the coordinates below.")
   );
   private NumberSetting wpX = this.register(new NumberSetting("Centre X", 1.0, -1000.0, 1000.0, 1.0).describe("The middle's X coordinate."));
   private NumberSetting wpY = this.register(new NumberSetting("Centre Y", 67.0, 0.0, 320.0, 1.0).describe("The middle's Y coordinate."));
   private NumberSetting wpZ = this.register(new NumberSetting("Centre Z", 1.0, -1000.0, 1000.0, 1.0).describe("The middle's Z coordinate."));
   private BooleanSetting lineOfSight = this.register(
      new BooleanSetting("Line of sight only", false).describe("Only boxes what you can actually see. The centre marker always shows.")
   );
   private final EspStyle style = new EspStyle("3D", 25.0, 1.5, 14.0).withoutModel();
   private NumberSetting range;
   private RgbSetting chestColor;
   private RgbSetting richChestColor;
   private StringSetting richChestMatch;
   private RgbSetting enemyColor;
   private RgbSetting lootColor;
   private RgbSetting deadBodyColor;
   private RgbSetting portalColor;
   private RgbSetting shrineColor;
   private RgbSetting doorColor;
   private RgbSetting midgateColor;
   private RgbSetting centerColor;
   private List<Target> targets;
   private List<AABB> doorsMerged;
   private List<Boolean> doorsSeen;
   private List<AABB> midgatesMerged;
   private List<Boolean> midgatesSeen;
   private int scannedTick;
   private ClientLevel scannedLevel;
   private double frameRange;

   public WorldEspModule() {
      super("World ESP", "Chests, mobs, loot, portals and doors through walls", Category.RAVENGUARD, -1, "ESP");

      for (Setting<?> row : this.style.settings()) {
         this.register(row);
      }

      this.range = this.register(new NumberSetting("Range", 50.0, 5.0, 120.0, 5.0).describe("How far away something can be and still be boxed."));
      this.chestColor = this.register(new RgbSetting("Chest color", -14276).describe("The box colour for a chest."));
      this.richChestColor = this.register(new RgbSetting("Silver chest color", -1644048).describe("The box colour for a silver chest."));
      this.richChestMatch = this.register(new StringSetting("Silver chest match", "silver").describe("The name text that marks a chest as silver."));
      this.enemyColor = this.register(new RgbSetting("Enemy color", -1950403).describe("The box colour for an enemy."));
      this.lootColor = this.register(new RgbSetting("Loot color", -12721541).describe("The box colour for loot."));
      this.deadBodyColor = this.register(new RgbSetting("Dead body color", -4178689).alias("Player color").describe("The box colour for a downed player."));
      this.portalColor = this.register(new RgbSetting("Portal color", -12787457).describe("The box colour for a portal."));
      this.shrineColor = this.register(new RgbSetting("Shrine color", -11731000).describe("The box colour for a revive shrine."));
      this.doorColor = this.register(new RgbSetting("Door color", -6641998).describe("The box colour for a door."));
      this.midgateColor = this.register(new RgbSetting("Midgate color", -47924).describe("The colour of the midgate markers."));
      this.centerColor = this.register(new RgbSetting("Centre waypoint color", -11716).describe("The colour of the centre marker."));
      this.targets = List.of();
      this.doorsMerged = List.of();
      this.doorsSeen = List.of();
      this.midgatesMerged = List.of();
      this.midgatesSeen = List.of();
      this.scannedTick = Integer.MIN_VALUE;
      this.frameRange = 1.0;
      this.richChestMatch.visibleWhen(this.chests::get).revealedBy(this.chests);
      this.richChestColor.visibleWhen(this.chests::get).revealedBy(this.chests);
      this.wpX.visibleWhen(this.centerWaypoint::get).revealedBy(this.centerWaypoint);
      this.wpY.visibleWhen(this.centerWaypoint::get).revealedBy(this.centerWaypoint);
      this.wpZ.visibleWhen(this.centerWaypoint::get).revealedBy(this.centerWaypoint);
      this.centerColor.visibleWhen(this.centerWaypoint::get).revealedBy(this.centerWaypoint);
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private void refresh(ClientLevel level, LocalPlayer self) {
      if (self.tickCount != this.scannedTick || level != this.scannedLevel) {
         this.scannedTick = self.tickCount;
         this.scannedLevel = level;
         boolean inTown = LocationUtils.inTown();
         boolean sight = this.lineOfSight.get();
         Vec3 eye = self.getEyePosition();
         Scan scan = Scan.of(level, self);
         List<Target> found = new ArrayList();
         List<AABB> doorBoxes = new ArrayList();
         List<AABB> midgateBoxes = new ArrayList();

         for (Interaction interaction : scan.interactions) {
            TargetKind kind = TargetKind.classify(interaction, level, scan);
            if (kind != TargetKind.ENEMY || !inTown) {
               boolean on = switch (1.$SwitchMap$com$notmeower$client$impl$utils$TargetKind[kind.ordinal()]) {
                  case 1 -> this.chests.get();
                  case 2 -> this.enemies.get();
                  case 3 -> this.loot.get();
                  case 4 -> this.portals.get();
                  case 5 -> this.shrines.get();
                  case 6 -> this.doors.get();
                  case 7 -> this.midgates.get();
                  case 8 -> this.deadBodies.get();
                  default -> throw new MatchException(null, null);
               };
               if (on) {
                  AABB box = interaction.getBoundingBox();
                  if (kind == TargetKind.DOOR) {
                     doorBoxes.add(box);
                  } else if (kind == TargetKind.MIDGATE) {
                     midgateBoxes.add(box);
                  } else {
                     boolean rich = kind == TargetKind.CHEST && this.isRichChest(box, scan.itemDisplays);
                     found.add(new Target(interaction, kind, rich, !sight || losClear(level, eye, box, self)));
                  }
               }
            }
         }

         this.targets = found;
         this.doorsMerged = mergeAdjacent(doorBoxes);
         this.doorsSeen = seen(level, eye, self, this.doorsMerged, sight);
         this.midgatesMerged = mergeAdjacent(midgateBoxes);
         this.midgatesSeen = seen(level, eye, self, this.midgatesMerged, sight);
      }
   }

   private static List<Boolean> seen(ClientLevel level, Vec3 eye, Entity self, List<AABB> boxes, boolean sight) {
      List<Boolean> out = new ArrayList(boxes.size());

      for (AABB box : boxes) {
         out.add(!sight || losClear(level, eye, box, self));
      }

      return out;
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      if (level != null && self != null && !minecraft.options.hideGui) {
         if (Screens.worldOverlaysVisible()) {
            WorldRender$View view = WorldRender.camera();
            if (view != null) {
               this.refresh(level, self);
               float partialTick = event.getTickDelta();
               Vec3 eye = self.getPosition(partialTick);
               double maxDist = (int)this.range.get();
               this.frameRange = Math.max(1.0, maxDist);
               float stroke = this.style.lineWidth();
               this.style.ring(view);

               for (Target target : this.targets) {
                  if (target.seen()) {
                     TargetKind kind = target.kind();
                     AABB box = EspStyle.interpolated(target.entity(), partialTick);
                     double dist = eye.distanceTo(box.getCenter());
                     if (!(dist > maxDist) || kind == TargetKind.PORTAL) {
                        boolean rich = target.rich();
                        int var10000;
                        if (rich) {
                           var10000 = this.richChestColor.argb();
                        } else {
                           switch (1.$SwitchMap$com$notmeower$client$impl$utils$TargetKind[kind.ordinal()]) {
                              case 1:
                                 var10000 = this.chestColor.argb();
                                 break;
                              case 2:
                                 var10000 = this.enemyColor.argb();
                                 break;
                              case 3:
                              case 7:
                              default:
                                 var10000 = this.lootColor.argb();
                                 break;
                              case 4:
                                 var10000 = this.portalColor.argb();
                                 break;
                              case 5:
                                 var10000 = this.shrineColor.argb();
                                 break;
                              case 6:
                                 var10000 = this.doorColor.argb();
                                 break;
                              case 8:
                                 var10000 = this.deadBodyColor.argb();
                           }
                        }

                        int color = var10000;
                        String var34;
                        if (rich) {
                           var34 = "Silver Chest";
                        } else {
                           switch (1.$SwitchMap$com$notmeower$client$impl$utils$TargetKind[kind.ordinal()]) {
                              case 1:
                                 var34 = "Chest";
                                 break;
                              case 2:
                                 var34 = "Enemy";
                                 break;
                              case 3:
                              case 7:
                              default:
                                 var34 = "Loot";
                                 break;
                              case 4:
                                 var34 = "Portal";
                                 break;
                              case 5:
                                 var34 = "Revive Shrine";
                                 break;
                              case 6:
                                 var34 = "Door";
                                 break;
                              case 8:
                                 var34 = "Dead Body";
                           }
                        }

                        String name = var34;
                        boolean alwaysLabel = kind == TargetKind.PORTAL || kind == TargetKind.SHRINE;
                        this.drawTarget(view, box, color, stroke, name, dist, alwaysLabel);
                     }
                  }
               }

               int doorArgb = this.doorColor.argb();

               for (int i = 0; i < this.doorsMerged.size(); i++) {
                  AABB door = (AABB)this.doorsMerged.get(i);
                  double dist = eye.distanceTo(door.getCenter());
                  if ((Boolean)this.doorsSeen.get(i) && !(dist > maxDist)) {
                     this.drawTarget(view, door, doorArgb, stroke, "Door", dist, false);
                  }
               }

               AABB nearestMidgate = null;
               double nearestMidDist = Double.MAX_VALUE;

               for (AABB midgate : this.midgatesMerged) {
                  double dist = eye.distanceTo(midgate.getCenter());
                  if (dist <= maxDist && dist < nearestMidDist) {
                     nearestMidDist = dist;
                     nearestMidgate = midgate;
                  }
               }

               int midgateArgb = this.midgateColor.argb();

               for (int ix = 0; ix < this.midgatesMerged.size(); ix++) {
                  AABB midgatex = (AABB)this.midgatesMerged.get(ix);
                  double dist = eye.distanceTo(midgatex.getCenter());
                  if ((Boolean)this.midgatesSeen.get(ix) && !(dist > maxDist)) {
                     boolean quickest = midgatex == nearestMidgate;
                     this.drawTarget(view, midgatex, midgateArgb, quickest ? stroke + 1.5F : stroke, quickest ? "Midgate → Middle" : "Midgate", dist, quickest);
                  }
               }

               if (this.centerWaypoint.get()) {
                  this.drawWaypoint(view, eye);
               }
            }
         }
      }
   }

   private void drawTarget(WorldRender$View view, AABB box, int color, float stroke, String name, double dist, boolean alwaysLabel) {
      double fraction = dist / this.frameRange;
      WorldRender$Bounds bounds = this.style.draw(view, box, color, stroke, fraction);
      if (bounds != null) {
         this.style.tracer(view, box.getCenter(), color, fraction);
         this.style.label(bounds, name, color, dist, alwaysLabel);
      }
   }

   private void drawWaypoint(WorldRender$View view, Vec3 eye) {
      double x = this.wpX.get();
      double y = this.wpY.get();
      double z = this.wpZ.get();
      float[] base = WorldRender.project(view, x, y, z);
      if (base[2] == 1.0F) {
         float[] top = WorldRender.project(view, x, y + 3.0, z);
         int color = this.centerColor.argb();
         if (top[2] == 1.0F) {
            SkijaRenderer.line(base[0], base[1], top[0], top[1], 3.0F, WorldRender.fade(color, 0.9F));
         }

         SkijaRenderer.circle(base[0], base[1], 4.0F, WorldRender.fade(color, 0.95F));
         float labelX = top[2] == 1.0F ? top[0] : base[0];
         float labelY = (top[2] == 1.0F ? top[1] : base[1]) - 4.0F;
         double dist = eye.distanceTo(new Vec3(x, y, z));
         WorldRender.label("Centre  " + (int)dist + "m", labelX, labelY, 11.0F, color);
      }
   }

   private static List<AABB> mergeAdjacent(List<AABB> boxes) {
      List<AABB> out = new ArrayList();

      for (AABB box : boxes) {
         AABB accumulated = box;
         boolean merged = true;

         while (merged) {
            merged = false;

            for (int i = out.size() - 1; i >= 0; i--) {
               if (accumulated.inflate(0.15).intersects((AABB)out.get(i))) {
                  accumulated = accumulated.minmax((AABB)out.remove(i));
                  merged = true;
               }
            }
         }

         out.add(accumulated);
      }

      return out;
   }

   private static boolean losClear(ClientLevel level, Vec3 eye, AABB box, Entity viewer) {
      Vec3 center = box.getCenter();
      Vec3[] samples = new Vec3[]{center, new Vec3(center.x, box.maxY - 0.05, center.z), new Vec3(center.x, box.minY + 0.05, center.z)};

      for (Vec3 sample : samples) {
         BlockHitResult hit = level.clip(new ClipContext(eye, sample, Block.COLLIDER, Fluid.NONE, viewer));
         if (hit.getType() == Type.MISS || eye.distanceToSqr(hit.getLocation()) + 1.0E-4 >= eye.distanceToSqr(sample)) {
            return true;
         }
      }

      return false;
   }

   private boolean isRichChest(AABB box, List<ItemDisplay> itemDisplays) {
      String match = this.richChestMatch.get().trim().toLowerCase(Locale.ROOT);
      if (match.isEmpty()) {
         return false;
      } else {
         for (ItemDisplay display : itemDisplays) {
            if (box.contains(display.getX(), display.getY(), display.getZ()) && itemMatches(TargetKind.displayItem(display), match)) {
               return true;
            }
         }

         return false;
      }
   }

   private static boolean itemMatches(ItemStack stack, String match) {
      if (stack.isEmpty()) {
         return false;
      } else {
         Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
         if (id != null && id.toString().toLowerCase(Locale.ROOT).contains(match)) {
            return true;
         } else {
            Identifier model = (Identifier)stack.get(DataComponents.ITEM_MODEL);
            return model != null && model.toString().toLowerCase(Locale.ROOT).contains(match)
               ? true
               : stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(match);
         }
      }
   }
}
