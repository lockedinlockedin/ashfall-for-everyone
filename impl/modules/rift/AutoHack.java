package com.notmeower.client.impl.modules.rift;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ContainerContentsEvent;
import com.notmeower.client.impl.events.ContainerSlotEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.InvActions;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.AABB;

public class AutoHack extends SubModule {
   static final String HACK_TITLE = "Hacking";
   static final String PICKER_TITLE = "Hacked Terminal Color Picker";
   private static final int RECLICK_TICKS = 10;
   private static final double TERMINAL_RANGE = 10.0;
   private static final Pattern COLOUR_CODE = Pattern.compile("§.");
   static final String VISOR_ID = "RETRO_ENCABULATING_VISOR";
   private static final Pattern COLOUR_SET = Pattern.compile("You've set the color of this terminal to (\\w+)!");
   private static final int DONE = -11141291;
   private static final List<AutoHack.Terminal> TERMINALS = List.of(
      new AutoHack.Terminal(-68.5, 65.0, -62.5, "RED", -43691),
      new AutoHack.Terminal(-43.5, 71.0, -61.5, "ORANGE", -22016),
      new AutoHack.Terminal(-38.5, 71.0, -94.5, "YELLOW", -171),
      new AutoHack.Terminal(-61.5, 71.0, -82.5, "GREEN", -11141291),
      new AutoHack.Terminal(-32.5, 70.0, -134.0, "AQUA", -16733526),
      new AutoHack.Terminal(-66.0, 70.2, -118.5, "BLUE", -11184641),
      new AutoHack.Terminal(-88.5, 73.0, -114.5, "PURPLE", -5635926),
      new AutoHack.Terminal(-109.5, 73.0, -106.5, "PINK", -43521)
   );
   private long tick;
   private int menuId = Integer.MIN_VALUE;
   private final Object[] firstLook = new Object[5];
   private final long[] clickedAt = new long[5];
   private int pickedFor = Integer.MIN_VALUE;
   private final Set<String> done = new HashSet();

   public AutoHack() {
      super("Auto Hack", false);
      this.toggle()
         .describe(
            "In the Rift, solves the terminal hacking menu by clicking each row as its number lines up under the one above it, then sets the terminal to the colour Unhinged Kloon's rainbow needs. With the visor on, boxes each terminal in its colour and marks the ones already done."
         );
      this.reset();
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      this.tick++;
      ChestMenu menu = menu("Hacking");
      if (menu != null) {
         this.solve(menu);
      } else {
         ChestMenu picker = menu("Hacked Terminal Color Picker");
         if (picker != null) {
            this.pick(picker);
         }
      }
   }

   @EventHandler
   private void onSlot(ContainerSlotEvent event) {
      ChestMenu menu = menu("Hacking");
      if (menu != null && menu == event.menu()) {
         this.solve(menu);
      }
   }

   @EventHandler
   private void onContents(ContainerContentsEvent event) {
      ChestMenu menu = menu("Hacking");
      if (menu != null && menu == event.menu()) {
         this.solve(menu);
      } else {
         ChestMenu picker = menu("Hacked Terminal Color Picker");
         if (picker != null && picker == event.menu()) {
            this.pick(picker);
         }
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer() && Minecraft.getInstance().player != null) {
         Matcher set = COLOUR_SET.matcher(COLOUR_CODE.matcher(event.getMessage()).replaceAll("").strip());
         if (set.matches()) {
            AutoHack.Terminal here = nearest();
            if (here != null) {
               String colour = set.group(1).toUpperCase(Locale.ROOT);
               boolean right = colour.equals(here.colour());
               if (right) {
                  this.done.add(here.colour());
               } else {
                  this.done.remove(here.colour());
               }

               Logger.info("auto hack: " + here.colour() + " terminal set to " + colour + (right ? ", done" : ", not its colour"));
            }
         }
      }
   }

   @EventHandler
   private void onOverlay(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null
         && !minecraft.options.hideGui
         && Screens.worldOverlaysVisible()
         && LocationUtils.isCurrentArea(Island.RIFT)
         && "RETRO_ENCABULATING_VISOR".equals(ItemTags.skyblockId(minecraft.player.getItemBySlot(EquipmentSlot.HEAD)))) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            double[] eye = view.basis();

            for (AutoHack.Terminal terminal : TERMINALS) {
               AABB box = new AABB(terminal.x() - 0.5, terminal.y(), terminal.z() - 0.5, terminal.x() + 0.5, terminal.y() + 1.0, terminal.z() + 0.5);
               if (WorldRender.inView(view, box, 0.5)) {
                  boolean finished = this.done.contains(terminal.colour());
                  WorldRender.box(view, box, finished ? -11141291 : terminal.argb(), 2.0F, 0.2F);
                  if (finished) {
                     float[] at = WorldRender.project(view, terminal.x(), terminal.y() + 1.35, terminal.z());
                     if (at[2] == 1.0F) {
                        double distance = Math.sqrt(box.getCenter().distanceToSqr(eye[0], eye[1], eye[2]));
                        float size = (float)Math.max(8.0, Math.min(28.0, 60.0 / Math.max(distance, 0.1)));
                        drawCheck(at[0], at[1], size);
                        float text = size * 0.8F;
                        WorldRender.label("done", at[0] + size * 0.75F + SkijaRenderer.textWidth("done", text) / 2.0F, at[1] + text / 2.0F, text, -11141291);
                     }
                  }
               }
            }
         }
      }
   }

   private static void drawCheck(float x, float y, float size) {
      float thickness = Math.max(1.5F, size / 7.0F);
      float left = x - size / 2.0F;
      WorldRender.strokeOne(left, y, left + size * 0.35F, y + size * 0.35F, thickness, -11141291);
      WorldRender.strokeOne(left + size * 0.35F, y + size * 0.35F, x + size / 2.0F, y - size * 0.4F, thickness, -11141291);
   }

   private static AutoHack.Terminal nearest() {
      LocalPlayer self = Minecraft.getInstance().player;
      AutoHack.Terminal best = null;
      double bestSq = 100.0;

      for (AutoHack.Terminal terminal : TERMINALS) {
         double distSq = self.distanceToSqr(terminal.x(), terminal.y(), terminal.z());
         if (distSq <= bestSq) {
            best = terminal;
            bestSq = distSq;
         }
      }

      return best;
   }

   private void solve(ChestMenu menu) {
      if (menu.containerId != this.menuId) {
         this.menuId = menu.containerId;
         Arrays.fill(this.firstLook, null);
         Arrays.fill(this.clickedAt, -4611686018427387904L);
      }

      if (menu.slots.size() >= 90) {
         for (int row = 0; row < 5; row++) {
            ItemStack target = menu.getSlot(2 + row).getItem();
            if (!target.isEmpty()) {
               Object look = look(target);
               if (this.firstLook[row] == null) {
                  this.firstLook[row] = look;
               }

               if (this.firstLook[row].equals(look) && this.tick - this.clickedAt[row] >= 10L) {
                  int slot = alignedSlot(row);
                  int want = number(target);
                  if (want >= 0 && want == number(menu.getSlot(slot).getItem())) {
                     InvActions.click(menu.containerId, slot, 0, ContainerInput.PICKUP);
                     this.clickedAt[row] = this.tick;
                     Logger.info("auto hack: row " + row + " at " + want + ", clicked slot " + slot);
                  }
               }
            }
         }
      }
   }

   private void pick(ChestMenu menu) {
      if (menu.containerId != this.pickedFor) {
         String colour = colourHere();
         if (colour == null) {
            this.pickedFor = menu.containerId;
            Logger.info("auto hack: no terminal within 10.0 blocks, colour left to the player");
         } else {
            int container = menu.slots.size() - 36;

            for (int slot = 0; slot < container; slot++) {
               if (says(menu.getSlot(slot).getItem(), "color: " + colour.toLowerCase(Locale.ROOT))) {
                  InvActions.click(menu.containerId, slot, 0, ContainerInput.PICKUP);
                  this.pickedFor = menu.containerId;
                  Logger.info("auto hack: set the terminal to " + colour + ", slot " + slot);
                  return;
               }
            }
         }
      }
   }

   static int alignedSlot(int row) {
      return (row + 1) * 9 + 2 + row;
   }

   static int number(ItemStack stack) {
      if (stack.isEmpty()) {
         return -1;
      } else {
         String digits = COLOUR_CODE.matcher(stack.getHoverName().getString()).replaceAll("").replaceAll("\\D", "");
         return !digits.isEmpty() && digits.length() <= 3 ? Integer.parseInt(digits) : stack.getCount();
      }
   }

   static Object look(ItemStack stack) {
      return Arrays.asList(
         stack.getItem(), stack.get(DataComponents.PROFILE), stack.get(DataComponents.ITEM_MODEL), stack.get(DataComponents.CUSTOM_MODEL_DATA)
      );
   }

   private static boolean says(ItemStack stack, String text) {
      ItemLore lore = (ItemLore)stack.get(DataComponents.LORE);
      if (lore == null) {
         return false;
      } else {
         for (Component line : lore.lines()) {
            if (COLOUR_CODE.matcher(line.getString()).replaceAll("").toLowerCase(Locale.ROOT).contains(text)) {
               return true;
            }
         }

         return false;
      }
   }

   private static String colourHere() {
      AutoHack.Terminal here = nearest();
      return here == null ? null : here.colour();
   }

   private static ChestMenu menu(String title) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null
         && minecraft.gameMode != null
         && minecraft.screen != null
         && player.containerMenu instanceof ChestMenu menu
         && LocationUtils.isCurrentArea(Island.RIFT)) {
         String shown = COLOUR_CODE.matcher(minecraft.screen.getTitle().getString()).replaceAll("").strip();
         return shown.equals(title) ? menu : null;
      } else {
         return null;
      }
   }

   private void reset() {
      this.menuId = Integer.MIN_VALUE;
      this.pickedFor = Integer.MIN_VALUE;
      Arrays.fill(this.firstLook, null);
      Arrays.fill(this.clickedAt, -4611686018427387904L);
   }

   public boolean done(String colour) {
      return this.done.contains(colour);
   }

   @Override
   protected void onDisable() {
      this.reset();
   }

   private record Terminal(double x, double y, double z, String colour, int argb) {
   }
}
