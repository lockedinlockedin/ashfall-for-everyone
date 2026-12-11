package com.notmeower.client.impl.modules.dungeons.esp;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.EspStyle;
import com.notmeower.client.impl.utils.StarredTracker;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.Map;
import java.util.Map$Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

public class StarredMobEsp extends SubModule {
   private static final String FEL = "Fel";
   private final RgbSetting mobColor = this.register(new RgbSetting("Mobs Color", argb(178, 255, 255, 128)).describe("The box colour for starred mobs."));
   private final RgbSetting felColor = this.register(new RgbSetting("Fels Color", argb(136, 8, 8, 128)).describe("The box colour for fels."));
   private final BooleanSetting hideOtherTags = this.register(
      new BooleanSetting("Hide Other Nametags", false).describe("Hides the names of mobs that aren't starred. Players and terminals keep theirs.")
   );
   private volatile boolean hiding;

   public StarredMobEsp() {
      super("Render Starred Mobs", true);
   }

   @Override
   protected void onDisable() {
      this.hiding = false;
   }

   @EventHandler
   private void onWorld(WorldEvent$Load event) {
      StarredTracker.clear();
   }

   public static boolean hidesTag(int entityId) {
      DungeonEspModule module = DungeonEspModule.I;
      return module != null && module.starred.hiding && StarredTracker.healthTag(entityId);
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      StarredTracker.update();
      this.hiding = this.hideOtherTags.get() && DungeonEspModule.inDungeon();
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      Map<Integer, String> starred = StarredTracker.starred();
      if (!starred.isEmpty() && DungeonEspModule.inDungeon()) {
         Minecraft minecraft = Minecraft.getInstance();
         ClientLevel level = minecraft.level;
         WorldRender$View view = WorldRender.camera();
         if (level != null && view != null) {
            float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);

            for (Map$Entry<Integer, String> found : starred.entrySet()) {
               Entity entity = level.getEntity(found.getKey());
               if (entity != null) {
                  AABB box = EspStyle.interpolated(entity, partialTick);
                  if (DungeonEspModule.visible(entity.getId(), box)) {
                     WorldRender.box(view, box, this.argbFor(found.getValue()), DungeonEspModule.stroke(), DungeonEspModule.fill());
                  }
               }
            }
         }
      }
   }

   public Map<Integer, String> tracked() {
      return Map.copyOf(StarredTracker.starred());
   }

   public int argbFor(String standName) {
      return containsIgnoreCase(standName, "Fel") ? this.felColor.argb() : this.mobColor.argb();
   }

   private static boolean containsIgnoreCase(String haystack, String needle) {
      int last = haystack.length() - needle.length();

      for (int at = 0; at <= last; at++) {
         if (haystack.regionMatches(true, at, needle, 0, needle.length())) {
            return true;
         }
      }

      return false;
   }

   static String plain(Component name) {
      return StarredTracker.plain(name);
   }

   static int argb(int red, int green, int blue, int alpha) {
      return (alpha & 0xFF) << 24 | (red & 0xFF) << 16 | (green & 0xFF) << 8 | blue & 0xFF;
   }
}
