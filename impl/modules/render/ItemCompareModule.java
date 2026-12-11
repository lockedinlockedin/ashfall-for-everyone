package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.impl.events.Render2DEvent;
import com.notmeower.client.impl.modules.render.ItemCompareModule.Row;
import com.notmeower.client.impl.modules.render.ItemCompareModule.Stat;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.mixin.AccessorAbstractContainerScreen;
import com.notmeower.client.render.bindings.SkijaRenderer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.Equippable;

public class ItemCompareModule extends Module {
   public static ItemCompareModule I;
   private static final Pattern LABEL_COLON = Pattern.compile("^([A-Za-z][A-Za-z '/-]*?)\\s*[:：]\\s*([+-]?\\d[\\d,]*(?:\\.\\d+)?)\\s*(%?)$");
   private static final Pattern LABEL_SPACE = Pattern.compile("^([A-Za-z][A-Za-z '/-]*?)\\s+([+-]?\\d[\\d,]*(?:\\.\\d+)?)\\s*(%?)$");
   private static final Pattern NUM_FIRST = Pattern.compile("^([+-]?\\d[\\d,]*(?:\\.\\d+)?)\\s*(%?)\\s+([A-Za-z][A-Za-z '/-]*)$");
   private static final int CROWN = 128081;
   private static final int EQUIP_FIRST = 9;
   private static final int EQUIP_LAST = 12;
   private static final float TITLE_SIZE = 10.0F;
   private static final float BODY_SIZE = 9.0F;
   private static final float LH_TITLE = 14.0F;
   private static final float LH_ROW = 12.5F;
   private static final float PAD = 8.0F;
   private static final float GAP = 6.0F;
   private static final float COL_GAP = 14.0F;
   private static final float DELTA_GAP = 10.0F;
   private static final float RULE_GAP = 6.0F;
   private static final float RADIUS = 6.0F;
   private BooleanSetting followCursor = this.register(new BooleanSetting("Follow cursor", true).describe("Shows the comparison next to your cursor."));
   private BooleanSetting showUnchanged = this.register(
      new BooleanSetting("Show unchanged stats", true).describe("Lists the stats that are the same as well as the ones that differ.")
   );
   private BooleanSetting showVerdict = this.register(new BooleanSetting("Verdict line", true).describe("A one-line summary saying whether it is an upgrade."));
   private BooleanSetting compareWeapons = this.register(new BooleanSetting("Compare weapons", true).describe("Also compares weapons."));
   private RgbSetting betterColor = this.register(new RgbSetting("Higher", -11870592).describe("The colour for a stat that is better."));
   private RgbSetting worseColor = this.register(new RgbSetting("Lower", -495247).describe("The colour for a stat that is worse."));

   public ItemCompareModule() {
      super("Item Compare", "Hover an item to see it against what you've got", Category.RAVENGUARD, -1);
      I = this;
   }

   public static Map<String, Double> statsOf(ItemStack stack) {
      Map<String, Double> out = new LinkedHashMap();
      if (stack != null && !stack.isEmpty()) {
         ItemLore lore = (ItemLore)stack.get(DataComponents.LORE);
         if (lore == null) {
            return out;
         } else {
            for (Component line : lore.lines()) {
               Stat stat = parseLine(line.getString());
               if (stat != null) {
                  out.merge(stat.key(), stat.value(), Double::sum);
               }
            }

            return out;
         }
      } else {
         return out;
      }
   }

   public static Stat parseLine(String rawLine) {
      if (rawLine != null && rawLine.indexOf(128081) < 0 && !rawLine.contains("Crowns")) {
         String s = stripGlyphs(rawLine);
         if (s.isEmpty()) {
            return null;
         } else {
            Matcher m = LABEL_COLON.matcher(s);
            if (m.matches()) {
               return stat(m.group(1), m.group(2), m.group(3));
            } else {
               m = LABEL_SPACE.matcher(s);
               if (m.matches()) {
                  return stat(m.group(1), m.group(2), m.group(3));
               } else {
                  m = NUM_FIRST.matcher(s);
                  return m.matches() ? stat(m.group(3), m.group(1), m.group(2)) : null;
               }
            }
         }
      } else {
         return null;
      }
   }

   private static Stat stat(String label, String number, String percent) {
      try {
         double value = Double.parseDouble(number.replace(",", ""));
         return new Stat(label.trim() + (percent.isEmpty() ? "" : " %"), value);
      } catch (NumberFormatException var5) {
         return null;
      }
   }

   private static String stripGlyphs(String s) {
      StringBuilder sb = new StringBuilder(s.length());
      int i = 0;

      while (i < s.length()) {
         int cp = s.codePointAt(i);
         if (cp < 57344 || cp > 63743) {
            sb.appendCodePoint(cp);
         }

         i += Character.charCount(cp);
      }

      return sb.toString().trim();
   }

   private static List<ItemStack> equipped(LocalPlayer player) {
      List<ItemStack> out = new ArrayList();

      for (EquipmentSlot slot : EquipmentSlot.VALUES) {
         addUnique(out, player.getItemBySlot(slot));
      }

      Inventory inv = player.getInventory();

      for (int i = 9; i <= 12; i++) {
         addUnique(out, inv.getItem(i));
      }

      return out;
   }

   private static void addUnique(List<ItemStack> list, ItemStack stack) {
      if (stack != null && !stack.isEmpty()) {
         for (ItemStack existing : list) {
            if (existing == stack) {
               return;
            }
         }

         list.add(stack);
      }
   }

   private ItemStack targetFor(ItemStack hovered, Map<String, Double> hoveredStats) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) {
         return null;
      } else {
         List<ItemStack> equipped = equipped(player);

         for (ItemStack e : equipped) {
            if (e == hovered) {
               return null;
            }
         }

         EquipmentSlot slot = equipSlot(hovered);
         if (slot != null) {
            for (ItemStack candidate : equipped) {
               if (slot == equipSlot(candidate)) {
                  return candidate;
               }
            }

            return null;
         } else {
            int type = ItemTags.weaponType(hovered);
            if (type >= 0) {
               if (!this.compareWeapons.get()) {
                  return null;
               } else {
                  List<ItemStack> pool = new ArrayList(equipped);
                  Inventory inv = player.getInventory();

                  for (int i = 0; i < 9; i++) {
                     addUnique(pool, inv.getItem(i));
                  }

                  ItemStack anyWeapon = null;

                  for (ItemStack candidatex : pool) {
                     if (candidatex != hovered) {
                        int candidateType = ItemTags.weaponType(candidatex);
                        if (candidateType >= 0) {
                           if (candidateType == type) {
                              return candidatex;
                           }

                           if (anyWeapon == null) {
                              anyWeapon = candidatex;
                           }
                        }
                     }
                  }

                  return anyWeapon;
               }
            } else {
               ItemStack best = null;
               int bestScore = 0;

               for (ItemStack candidatexx : equipped) {
                  if (candidatexx != hovered) {
                     int score = 0;

                     for (String key : statsOf(candidatexx).keySet()) {
                        if (hoveredStats.containsKey(key)) {
                           score++;
                        }
                     }

                     if (score > bestScore) {
                        bestScore = score;
                        best = candidatexx;
                     }
                  }
               }

               return best;
            }
         }
      }
   }

   private static EquipmentSlot equipSlot(ItemStack stack) {
      Equippable equippable = (Equippable)stack.get(DataComponents.EQUIPPABLE);
      return equippable == null ? null : equippable.slot();
   }

   @EventHandler
   private void onRender2D(Render2DEvent event) {
      if (Minecraft.getInstance().screen instanceof AbstractContainerScreen<?> screen) {
         AccessorAbstractContainerScreen access = (AccessorAbstractContainerScreen)screen;
         Slot hoveredSlot = access.ashfall$getHoveredSlot();
         if (hoveredSlot != null && hoveredSlot.hasItem()) {
            ItemStack hovered = hoveredSlot.getItem();
            Map<String, Double> hoveredStats = statsOf(hovered);
            if (!hoveredStats.isEmpty()) {
               ItemStack target = this.targetFor(hovered, hoveredStats);
               if (target != null) {
                  Map<String, Double> targetStats = statsOf(target);
                  Set<String> keys = new LinkedHashSet(hoveredStats.keySet());
                  keys.addAll(targetStats.keySet());
                  List<Row> rows = new ArrayList();
                  int up = 0;
                  int down = 0;

                  for (String key : keys) {
                     double mine = (Double)hoveredStats.getOrDefault(key, 0.0);
                     double theirs = (Double)targetStats.getOrDefault(key, 0.0);
                     double delta = mine - theirs;
                     if (delta > 0.0) {
                        up++;
                     } else if (delta < 0.0) {
                        down++;
                     } else if (!this.showUnchanged.get()) {
                        continue;
                     }

                     String values = number(theirs) + "  →  " + number(mine);
                     String deltaText = delta == 0.0 ? "" : (delta > 0.0 ? "+" : "") + number(delta);
                     int color = delta > 0.0 ? this.betterColor.argb() : (delta < 0.0 ? this.worseColor.argb() : Theme.MUTED);
                     rows.add(new Row(key, values, deltaText, color));
                  }

                  if (!rows.isEmpty()) {
                     String prefix = "vs ";
                     String title = target.getHoverName().getString();
                     String verdict = this.showVerdict.get() ? verdict(up, down) : null;
                     int verdictColor = up > 0 && down == 0
                        ? this.betterColor.argb()
                        : (down > 0 && up == 0 ? this.worseColor.argb() : (up > 0 ? Theme.PURPLE_LIGHT : Theme.MUTED));
                     float prefixW = SkijaRenderer.textWidthBold(prefix, 10.0F);
                     float labelW = 0.0F;
                     float valueW = 0.0F;
                     float deltaW = 0.0F;

                     for (Row r : rows) {
                        labelW = Math.max(labelW, SkijaRenderer.textWidth(r.label(), 9.0F));
                        valueW = Math.max(valueW, SkijaRenderer.textWidth(r.values(), 9.0F));
                        deltaW = Math.max(deltaW, SkijaRenderer.textWidthBold(r.delta(), 9.0F));
                     }

                     float deltaCol = deltaW > 0.0F ? deltaW + 10.0F : 0.0F;
                     float content = labelW + 14.0F + valueW + deltaCol;
                     content = Math.max(content, prefixW + SkijaRenderer.textWidthBold(title, 10.0F));
                     if (verdict != null) {
                        content = Math.max(content, SkijaRenderer.textWidthBold(verdict, 9.0F));
                     }

                     float width = content + 16.0F;
                     float height = 42.0F + rows.size() * 12.5F + (verdict == null ? 0.0F : 24.5F);
                     float[] pos = this.place(screen, hovered, hoveredSlot, width, height);
                     float x = pos[0];
                     float y = pos[1];
                     SkijaRenderer.dropShadow(x, y, width, height, 10.0F, 0.0F, 6.0F);
                     SkijaRenderer.pushScissorRound(x, y, width, height, 6.0F);
                     SkijaRenderer.gradientRect(x, y, width, height, Theme.alpha(Theme.PANEL_LIGHT, 0.97F), Theme.alpha(Theme.PANEL, 0.97F), true);
                     SkijaRenderer.popScissor();
                     SkijaRenderer.hollowRect(x, y, width, height, 1.0F, Theme.BORDER, 6.0F);
                     float ty = y + 8.0F + 7.0F;
                     textLeftBold(prefix, x + 8.0F, ty, 10.0F, Theme.MUTED);
                     textLeftBold(title, x + 8.0F + prefixW, ty, 10.0F, Theme.PURPLE_LIGHT);
                     float ruleY = y + 8.0F + 14.0F + 6.0F;
                     SkijaRenderer.rect(x + 8.0F, ruleY, width - 16.0F, 1.0F, Theme.BORDER);
                     float valueRight = x + width - 8.0F - deltaCol;
                     float rowY = ruleY + 6.0F + 6.25F;

                     for (Row r : rows) {
                        textLeft(r.label(), x + 8.0F, rowY, 9.0F, Theme.MUTED);
                        textRight(r.values(), valueRight, rowY, 9.0F, Theme.TEXT);
                        if (!r.delta().isEmpty()) {
                           textRightBold(r.delta(), x + width - 8.0F, rowY, 9.0F, r.color());
                        }

                        rowY += 12.5F;
                     }

                     if (verdict != null) {
                        float footY = rowY - 6.25F + 6.0F;
                        SkijaRenderer.rect(x + 8.0F, footY, width - 16.0F, 1.0F, Theme.BORDER);
                        textLeftBold(verdict, x + 8.0F, footY + 6.0F + 6.25F, 9.0F, verdictColor);
                     }
                  }
               }
            }
         }
      }
   }

   private static void textLeft(String s, float x, float centerY, float size, int argb) {
      SkijaRenderer.text(s, x, centerY - size / 2.0F, size, argb);
   }

   private static void textLeftBold(String s, float x, float centerY, float size, int argb) {
      SkijaRenderer.textBold(s, x, centerY - size / 2.0F, size, argb);
   }

   private static void textRight(String s, float right, float centerY, float size, int argb) {
      SkijaRenderer.text(s, right - SkijaRenderer.textWidth(s, size), centerY - size / 2.0F, size, argb);
   }

   private static void textRightBold(String s, float right, float centerY, float size, int argb) {
      SkijaRenderer.textBold(s, right - SkijaRenderer.textWidthBold(s, size), centerY - size / 2.0F, size, argb);
   }

   private static String verdict(int up, int down) {
      if (up == 0 && down == 0) {
         return "Identical";
      } else if (down == 0) {
         return "Upgrade";
      } else {
         return up == 0 ? "Downgrade" : "Mixed — " + up + " up, " + down + " down";
      }
   }

   private float[] place(AbstractContainerScreen<?> screen, ItemStack hovered, Slot hoveredSlot, float width, float height) {
      Minecraft mc = Minecraft.getInstance();
      float screenW = mc.getWindow().getGuiScaledWidth();
      float screenH = mc.getWindow().getGuiScaledHeight();
      AccessorAbstractContainerScreen access = (AccessorAbstractContainerScreen)screen;
      float x;
      float y;
      if (this.followCursor.get()) {
         float mouseX = (float)mc.mouseHandler.getScaledXPos(mc.getWindow());
         float mouseY = (float)mc.mouseHandler.getScaledYPos(mc.getWindow());
         float tipW = tooltipWidth(mc, hovered);
         float tipX = mouseX + 12.0F;
         if (tipX + tipW > screenW) {
            tipX = Math.max(tipX - 24.0F - tipW, 4.0F);
         }

         x = tipX - 3.0F - 6.0F - width;
         if (x < 6.0F) {
            x = tipX + tipW + 3.0F + 6.0F;
         }

         y = mouseY - 12.0F;
      } else {
         float left = access.ashfall$getLeftPos();
         x = left - width - 6.0F;
         if (x < 6.0F) {
            x = left + access.ashfall$getImageWidth() + 6.0F;
         }

         y = access.ashfall$getTopPos() + hoveredSlot.y - 8.0F;
      }

      return new float[]{clamp(x, 6.0F, Math.max(6.0F, screenW - width - 6.0F)), clamp(y, 6.0F, Math.max(6.0F, screenH - height - 6.0F))};
   }

   private static float clamp(float value, float min, float max) {
      return value < min ? min : Math.min(value, max);
   }

   private static float tooltipWidth(Minecraft mc, ItemStack stack) {
      int widest = 0;

      for (Component line : Screen.getTooltipFromItem(mc, stack)) {
         widest = Math.max(widest, mc.font.width(line));
      }

      return widest;
   }

   private static String number(double v) {
      return v == Math.rint(v) ? String.valueOf((long)v) : String.valueOf(Math.round(v * 100.0) / 100.0);
   }
}
