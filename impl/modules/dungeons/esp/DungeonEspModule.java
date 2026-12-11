package com.notmeower.client.impl.modules.dungeons.esp;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.render.threed.WorldRender;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.world.phys.AABB;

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
public class DungeonEspModule extends Module {
   public static final String DEBUG = "dungeonesp";
   public static DungeonEspModule I;
   private final BooleanSetting throughWalls = this.register(new BooleanSetting("ESP Through Walls", true).describe("Shows these boxes through walls."));
   private final NumberSetting lineWidth = this.register(new NumberSetting("Outline Weight", 2.0, 0.5, 6.0, 0.5).describe("How thick the outline is."));
   private final NumberSetting fillOpacity = this.register(
      new NumberSetting("Surface Tint", 18.0, 0.0, 100.0, 5.0, "%").describe("How strong the see-through fill is.")
   );
   public final StarredMobEsp starred = this.attach(new StarredMobEsp());
   public final WitherBossEsp wither = this.attach(new WitherBossEsp());
   public final KeyEsp keys = this.attach(new KeyEsp());
   public final MimicEsp mimic = this.attach(new MimicEsp());
   public final DoorEsp doors = this.attach(new DoorEsp());
   public final BatEsp bats = this.attach(new BatEsp());

   public DungeonEspModule() {
      super("Dungeon ESP", "ESP for various things inside of dungeons", Category.DUNGEONS, -1, "ESP", "Key ESP", "Mimic ESP", "Dungeon Doors");
      I = this;
   }

   public boolean throughWalls() {
      return this.throughWalls.get();
   }

   public static float stroke() {
      return I == null ? 2.0F : (float)I.lineWidth.get();
   }

   public static float fill() {
      return I == null ? 0.5F : (float)(I.fillOpacity.get() / 100.0);
   }

   public static boolean visible(AABB box) {
      return I != null && (I.throughWalls.get() || WorldRender.lineOfSight(box));
   }

   public static boolean visible(int entityId, AABB box) {
      return I != null && (I.throughWalls.get() || WorldRender.lineOfSight(entityId, box));
   }

   public static boolean inDungeon() {
      return LocationUtils.isCurrentArea(Island.DUNGEON) && Screens.worldOverlaysVisible();
   }

   public static boolean inClear() {
      return inDungeon() && !LocationUtils.inDungeonBoss();
   }
}
