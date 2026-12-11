package com.notmeower.client.gui;

import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.etherpath.dungeon.RoomQueue;
import com.notmeower.client.etherpath.dungeon.RoomQueue.Entry;
import com.notmeower.client.etherpath.dungeon.RoomQueue.Phase;
import com.notmeower.client.impl.dungeon.api.DungeonLayout;
import com.notmeower.client.impl.dungeon.api.MapDecoder;
import com.notmeower.client.impl.dungeon.api.DungeonLayout.Blob;
import com.notmeower.client.impl.modules.dungeons.DungeonMapModule;
import com.notmeower.client.impl.modules.movement.PathfinderPointsModule;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.dungeon.MapDraw;
import com.notmeower.client.render.dungeon.MapDraw$Style;
import com.notmeower.client.render.dungeon.MapDraw.Hit;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(types = {ObfuscationTypes.DEBUG_STRIPPING, ObfuscationTypes.METHOD_INLINER})
public final class DungeonMapOverlay {
   private static final float FILL = 0.43F;
   private static final float FOOTER = 30.0F;
   private static final float CARD_PAD = 6.0F;
   private static boolean open;
   private static final boolean[] swallowed = new boolean[8];
   private static final boolean[] onRoom = new boolean[8];
   private static List<Hit> hits = List.of();
   private static float originX;
   private static float originY;
   private static float zoom = 1.0F;
   private static final float QUEUE_TEXT = 16.0F;
   private static final float QUEUE_ROW = 21.0F;

   private DungeonMapOverlay() {
   }

   public static boolean isOpen() {
      return open;
   }

   public static boolean pressedOnRoom(int button) {
      return button >= 0 && button < onRoom.length && onRoom[button];
   }

   public static void open() {
      if (!open) {
         open = true;
         hits = List.of();
         Minecraft.getInstance().mouseHandler.releaseMouse();
      }
   }

   public static void close(boolean grabMouse) {
      if (open) {
         open = false;
         hits = List.of();
         Arrays.fill(swallowed, false);
         if (grabMouse) {
            Minecraft.getInstance().mouseHandler.grabMouse();
         }
      }
   }

   public static void toggle() {
      if (open) {
         RoomQueue.cancelWaiting();
         close(true);
      } else {
         open();
      }
   }

   public static void screenClosed() {
      if (open) {
         Minecraft.getInstance().mouseHandler.releaseMouse();
      }
   }

   public static boolean onButton(int button, int action) {
      Minecraft minecraft = Minecraft.getInstance();
      if (!open || minecraft.screen != null || button < 0 || button >= swallowed.length) {
         return false;
      } else if (action == 1) {
         swallowed[button] = true;
         MouseHandler mouse = minecraft.mouseHandler;
         if (minecraft.getWindow() != null && button >= 0 && button <= 2) {
            Hit hit = hitAt(mouse.getScaledXPos(minecraft.getWindow()), mouse.getScaledYPos(minecraft.getWindow()));
            onRoom[button] = hit != null;
            if (hit != null) {
               clickRoom(hit, button);
            }
         } else {
            onRoom[button] = false;
         }

         return true;
      } else if (action == 0 && swallowed[button]) {
         swallowed[button] = false;
         return true;
      } else {
         return false;
      }
   }

   public static boolean onKey(int key, int action) {
      if (open && Minecraft.getInstance().screen == null && key == 256) {
         if (action == 1) {
            RoomQueue.cancelWaiting();
            close(true);
         }

         return true;
      } else {
         return false;
      }
   }

   public static void render(float width, float height) {
      if (open) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null && minecraft.getWindow() != null) {
            MouseHandler mouse = minecraft.mouseHandler;
            double mouseX = mouse.getScaledXPos(minecraft.getWindow());
            double mouseY = mouse.getScaledYPos(minecraft.getWindow());
            SkijaRenderer.keepLive("dungeon map");
            SkijaRenderer.rect(0.0F, 0.0F, width, height, -1945827829);
            DungeonMapModule module = DungeonMapModule.I;
            if (module != null && DungeonLayout.ready()) {
               MapDraw$Style style = module.style();
               float[] size = MapDraw.size(style);
               if (!(size[0] <= 0.0F) && !(size[1] <= 0.0F)) {
                  float pad = (float)module.padding.get();
                  float radius = (float)module.panelRadius.get();
                  float room = Math.max(1.0F, height - 30.0F);
                  zoom = Math.min(width * 0.43F / (size[0] + pad * 2.0F), room * 0.43F / (size[1] + pad * 2.0F));
                  originX = (width - size[0] * zoom) * 0.5F;
                  originY = (room - size[1] * zoom) * 0.5F;
                  SkijaRenderer.save();
                  SkijaRenderer.translate(originX, originY);
                  SkijaRenderer.scale(zoom, zoom);
                  SkijaRenderer.rect(-pad, -pad, size[0] + pad * 2.0F, size[1] + pad * 2.0F, module.background.argb(), radius);
                  SkijaRenderer.pushScissorRound(-pad, -pad, size[0] + pad * 2.0F, size[1] + pad * 2.0F, radius);

                  try {
                     MapDraw.drawUnder(0.0F, 0.0F, style);
                     hits = SkijaRenderer.retained(
                        "dungeon-map-big", List.of(DungeonLayout.revision(), style), size[0], size[1], () -> MapDraw.drawRooms(0.0F, 0.0F, style)
                     );
                     MapDraw.drawOver(0.0F, 0.0F, style);
                  } finally {
                     SkijaRenderer.popScissor();
                  }

                  SkijaRenderer.hollowRect(-pad, -pad, size[0] + pad * 2.0F, size[1] + pad * 2.0F, 1.0F / zoom, module.borderColour.argb(), radius);
                  SkijaRenderer.restore();
                  queue(originX + (size[0] + pad) * zoom + 10.0F, originY - pad * zoom, width);
                  Hit under = hitAt(mouseX, mouseY);
                  if (under != null) {
                     highlight(under, style);
                     card(under, mouseX, mouseY, width, height);
                  }

                  String hint = under == null
                     ? "Hover a room · ESC to close"
                     : "Left click to warp there · right click for its start · middle click to queue · ESC to close";
                  SkijaRenderer.text(hint, (width - SkijaRenderer.textWidth(hint, 8.0F)) * 0.5F, height - 18.0F, 8.0F, -1325400065);
                  if (Debug.on("dungeonmap")) {
                     String read = "map item: " + MapDecoder.describe();
                     SkijaRenderer.text(read, (width - SkijaRenderer.textWidth(read, 7.0F)) * 0.5F, height - 8.0F, 7.0F, 1895825407);
                  }
               } else {
                  centred(width, height, "Nothing mapped yet.", 9.0F);
               }
            } else {
               centred(width, height, "Nothing mapped yet, walk into the dungeon and it will fill in.", 9.0F);
            }
         }
      }
   }

   private static void queue(float x, float y, float width) {
      List<Entry> entries = RoomQueue.entries();
      if (!entries.isEmpty()) {
         long now = System.currentTimeMillis();
         float maxWidth = Math.max(40.0F, width - x - 6.0F);
         int row = 0;

         for (Entry entry : entries) {
            float dt = entry.drawnAt == 0L ? 0.0F : Math.min(0.1F, (float)(now - entry.drawnAt) / 1000.0F);
            entry.drawnAt = now;
            float ease = 1.0F - (float)Math.exp(-dt * 9.0F);
            float target = entry.phase() == Phase.DONE ? 1.0F : entry.progress();
            entry.shownProgress = entry.shownProgress + (target - entry.shownProgress) * ease;
            if (entry.shownRow < 0.0F) {
               entry.shownRow = row;
            }

            entry.shownRow = entry.shownRow + (row - entry.shownRow) * ease;
            float alpha = 1.0F;
            if (entry.phase() == Phase.DONE) {
               long since = now - entry.doneAt() - 350L;
               alpha = since <= 0L ? 1.0F : Math.max(0.0F, 1.0F - (float)since / 450.0F);
            } else if (entry.phase() == Phase.GONE) {
               alpha = 0.0F;
            }

            int base = entry.phase() == Phase.WAITING ? 176 : 255;
            int a = Math.round(base * alpha);
            if (a > 0) {
               String line = entry.room + ": " + Math.round(entry.shownProgress * 100.0F) + "%";
               if (SkijaRenderer.textWidth(line, 16.0F) > maxWidth) {
                  line = entry.room + " " + Math.round(entry.shownProgress * 100.0F) + "%";
               }

               SkijaRenderer.text(line, x, y + entry.shownRow * 21.0F, 16.0F, a << 24 | 16777215);
            }

            if (entry.phase() != Phase.GONE) {
               row++;
            }
         }
      }
   }

   private static void centred(float width, float height, String message, float size) {
      SkijaRenderer.text(message, (width - SkijaRenderer.textWidth(message, size)) * 0.5F, height * 0.5F, size, -1);
   }

   private static Hit hitAt(double mouseX, double mouseY) {
      if (zoom <= 0.0F) {
         return null;
      } else {
         double localX = (mouseX - originX) / zoom;
         double localY = (mouseY - originY) / zoom;

         for (Hit hit : hits) {
            if (hit.contains(localX, localY)) {
               return hit;
            }
         }

         return null;
      }
   }

   private static void highlight(Hit hit, MapDraw$Style style) {
      SkijaRenderer.save();
      SkijaRenderer.translate(originX, originY);
      SkijaRenderer.scale(zoom, zoom);
      MapDraw.outline(0.0F, 0.0F, style, hit.room(), Math.max(1.0F, style.roomSize() * 0.08F), -1862270977);
      SkijaRenderer.restore();
   }

   private static void card(Hit hit, double mouseX, double mouseY, float width, float height) {
      Blob room = hit.room();
      String name = room.named() ? room.name() : "Unnamed room";
      String detail = room.type().name().toLowerCase(Locale.ROOT)
         + " · "
         + room.secrets()
         + " secret"
         + (room.secrets() == 1 ? "" : "s")
         + " · "
         + room.state().name().toLowerCase(Locale.ROOT);
      float nameWidth = SkijaRenderer.textWidth(name, 9.0F);
      float detailWidth = SkijaRenderer.textWidth(detail, 7.5F);
      float boxWidth = Math.max(nameWidth, detailWidth) + 12.0F;
      float boxHeight = 30.5F;
      float boxX = Math.min((float)mouseX + 12.0F, width - boxWidth - 4.0F);
      float boxY = Math.min((float)mouseY + 12.0F, height - boxHeight - 4.0F);
      SkijaRenderer.borderShadow(boxX, boxY, boxWidth, boxHeight, 6.0F, 1.0F, 5.0F, 2097152000);
      SkijaRenderer.rect(boxX, boxY, boxWidth, boxHeight, -401600492, 5.0F);
      SkijaRenderer.hollowRect(boxX, boxY, boxWidth, boxHeight, 1.0F, 822083583, 5.0F);
      float nameTop = boxY + 6.0F;
      float detailTop = nameTop + 9.0F + 2.0F;
      SkijaRenderer.text(name, boxX + (boxWidth - nameWidth) * 0.5F, nameTop, 9.0F, -1);
      SkijaRenderer.text(detail, boxX + (boxWidth - detailWidth) * 0.5F, detailTop, 7.5F, -1593835521);
   }

   public static void clickRoom(Hit hit, int button) {
      if (!hit.room().named()) {
         Chat.send("Nav: don't know that room yet, get closer to it first");
      } else if (button == 2) {
         Chat.send("Nav: " + RoomQueue.add(hit.room().name()));
      } else if (button == 0 && hit.room().sameAs(DungeonLayout.here())) {
         Chat.send("Nav: already in " + hit.room().name());
      } else {
         PathfinderPointsModule module = PathfinderPointsModule.I;
         if (module == null) {
            Chat.send("Nav: Pathfinder Points isn't loaded");
         } else {
            Chat.send("Nav: " + module.clickRoom(hit.room().name(), button == 1));
         }
      }
   }
}
