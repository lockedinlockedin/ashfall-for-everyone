package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.events.ScreenEvent;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;

public class AutoCloseModule extends Module {
   public static final String DEBUG = "autoclose";
   private StringSetting titles = this.register(
      new StringSetting("Titles", "Chest, Large Chest").describe("The menu titles to close on sight, comma separated.")
   );
   private BooleanSetting dungeonsOnly = this.register(new BooleanSetting("Dungeons only", true).describe("Only closes these menus inside a dungeon."));

   public AutoCloseModule() {
      super("Auto Close", "Stops dungeon chests from opening a gui", Category.DUNGEONS, -1);
   }

   @EventHandler
   private void onScreen(ScreenEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && event.getScreen() instanceof AbstractContainerScreen<?> container) {
         if (!this.dungeonsOnly.get() || LocationUtils.isCurrentArea(Island.DUNGEON)) {
            String title = container.getTitle().getString();
            if (!this.matches(title)) {
               Debug.log("autoclose", "left \"" + title + "\" alone");
            } else {
               event.cancel();
               int containerId = container.getMenu().containerId;
               if (self.connection != null) {
                  self.connection.send(new ServerboundContainerClosePacket(containerId));
               }

               self.containerMenu = self.inventoryMenu;
               Debug.chat("autoclose", "refused \"" + title + "\" (container " + containerId + ")");
            }
         }
      }
   }

   private boolean matches(String title) {
      String subject = title.trim().toLowerCase(Locale.ROOT);

      for (String wanted : this.titles.get().split(",")) {
         if (subject.equals(wanted.trim().toLowerCase(Locale.ROOT))) {
            return true;
         }
      }

      return false;
   }
}
