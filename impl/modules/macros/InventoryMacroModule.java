package com.notmeower.client.impl.modules.macros;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.gui.InvMacroScreen;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.inventory.InvMacroManager;
import com.notmeower.client.impl.inventory.InvMacroStore.Group;
import com.notmeower.client.impl.inventory.InvMacroStore.Profile;
import com.notmeower.client.mixin.AccessorAbstractContainerScreen;
import com.notmeower.client.render.ui.ContainerSkin;
import com.notmeower.client.render.ui.ContainerSkin$GhostButton;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterInit;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;

public class InventoryMacroModule extends Module {
   public static InventoryMacroModule I;
   private static boolean hookInstalled;
   private static final int PROFILES_SHOWN = 8;
   private final ActionSetting openMaker = this.register(
      new ActionSetting("Macro maker", "Open", InvMacroScreen::open).describe("Opens the layout list, where you make and edit them.")
   );
   private final BooleanSetting showButtons = this.register(
      new BooleanSetting("Inventory buttons", true).describe("Puts this module's buttons on the normal inventory screen.")
   );

   public InventoryMacroModule() {
      super("Inventory Macro", "Instantly sorts your player inventory on a previously made inventory layout", Category.MACROS, -1);
      I = this;
      installScreenHook();
   }

   public static boolean on() {
      return I != null && I.isEnabled();
   }

   @Override
   protected void onDisable() {
      InvMacroManager.reset();
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      InvMacroManager.onTick();
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         String plain = ChatFormatting.stripFormatting(event.getMessage());
         InvMacroManager.onChatMessagePlain(plain == null ? null : plain.trim());
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      InvMacroManager.reset();
   }

   private static void installScreenHook() {
      if (!hookInstalled) {
         hookInstalled = true;
         ScreenEvents.AFTER_INIT
            .register(
               (AfterInit)(client, screen, scaledWidth, scaledHeight) -> {
                  if (screen instanceof InventoryScreen inventory && on() && I.showButtons.get()) {
                     int buttonWidth = 72;
                     int pad = ContainerSkin.skins(screen) ? Math.round(ContainerSkin.padding()) : 0;
                     int left = ((AccessorAbstractContainerScreen)inventory).ashfall$getLeftPos() - buttonWidth - 4 - pad;
                     int top = ((AccessorAbstractContainerScreen)inventory).ashfall$getTopPos() + 4;
                     Screens.getWidgets(screen).add(button(screen, left, top, buttonWidth, "Macro", false, () -> client.setScreen(new InvMacroScreen(screen))));
                     InvMacroManager.ensureActiveProfile();
                     List<Profile> profiles = InvMacroManager.shownProfiles();
                     String activeId = InvMacroManager.activeProfileId();
                     int y = top + 22;
                     List<Group> groups = InvMacroManager.groups();
                     if (!groups.isEmpty()) {
                        Group showing = InvMacroManager.activeGroup();
                        String name = showing == null ? "All" : showing.name();
                        String label = "< " + (name.length() > 7 ? name.substring(0, 7) : name) + " >";
                        Screens.getWidgets(screen).add(button(screen, left, y, buttonWidth, label, false, () -> {
                           int at = showing == null ? -1 : groups.indexOf(showing);
                           InvMacroManager.setActiveGroup(at + 1 < groups.size() ? ((Group)groups.get(at + 1)).id() : "");
                           client.setScreen(screen);
                        }));
                        y += 22;
                     }

                     for (int i = 0; i < Math.min(8, profiles.size()); i++) {
                        Profile profile = (Profile)profiles.get(i);
                        String name = profile.name().length() > 11 ? profile.name().substring(0, 11) : profile.name();
                        boolean active = profile.id().equals(activeId);
                        Screens.getWidgets(screen).add(button(screen, left, y, buttonWidth, name, active, () -> {
                           InvMacroManager.setActiveProfile(profile.id());
                           InvMacroManager.arm();
                           client.setScreen(screen);
                        }));
                        y += 20;
                     }

                     if (profiles.size() > 8) {
                        Screens.getWidgets(screen)
                           .add(
                              button(
                                 screen, left, y, buttonWidth, "+" + (profiles.size() - 8) + " more", false, () -> client.setScreen(new InvMacroScreen(screen))
                              )
                           );
                     }
                  }
               }
            );
      }
   }

   private static AbstractWidget button(Screen screen, int x, int y, int width, String label, boolean active, Runnable action) {
      return (AbstractWidget)(ContainerSkin.skins(screen)
         ? new ContainerSkin$GhostButton(x, y, width, 18, label, active, action)
         : Button.builder(Component.literal(active ? ChatFormatting.GREEN + label : label), b -> action.run()).pos(x, y).size(width, 18).build());
   }
}
