package com.notmeower.client.impl.modules.partygames;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.partygames.MurderMysteryModule.Mark;
import com.notmeower.client.impl.modules.partygames.MurderMysteryModule.Role;
import com.notmeower.client.impl.utils.IdList;
import com.notmeower.client.impl.utils.ScoreboardUtils;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;

public class MurderMysteryModule extends Module {
   public static MurderMysteryModule I;
   public static final String DEBUG = "murdermystery";
   private StringSetting match = this.register(
      new StringSetting("Scoreboard match", "MURDER\\s*MYSTERY").describe("Pattern in the sidebar title that means you're in Murder Mystery.")
   );
   private StringSetting inRound = this.register(
      new StringSetting("In-round match", "(?:Time\\s*Left|Innocents\\s*Left|Role)\\s*:").describe("Pattern in the sidebar that means a round has started.")
   );
   private BooleanSetting remember = this.register(
      new BooleanSetting("Remember roles", true).describe("Remembers each player's role for the rest of the round once it's revealed.")
   );
   private StringSetting extraKnives = this.register(
      new StringSetting("Extra knives", "").describe("Item ids to treat as a knife on top of the built-in list, comma separated.")
   );
   private static final Set<String> KNIFE_ITEMS = Set.of(
      "wooden_sword",
      "stone_sword",
      "iron_sword",
      "golden_sword",
      "diamond_sword",
      "netherite_sword",
      "wooden_shovel",
      "stone_shovel",
      "iron_shovel",
      "golden_shovel",
      "diamond_shovel",
      "wooden_axe",
      "stone_axe",
      "iron_axe",
      "golden_axe",
      "diamond_axe",
      "wooden_pickaxe",
      "iron_pickaxe",
      "golden_pickaxe",
      "wooden_hoe",
      "iron_hoe",
      "golden_hoe",
      "diamond_hoe",
      "stick",
      "blaze_rod",
      "bone",
      "feather",
      "shears",
      "name_tag",
      "carrot_on_a_stick",
      "carrot",
      "golden_carrot",
      "apple",
      "golden_apple",
      "enchanted_golden_apple",
      "cookie",
      "pumpkin_pie",
      "cooked_beef",
      "cooked_chicken",
      "cooked_porkchop",
      "bread",
      "salmon",
      "cooked_salmon",
      "cod",
      "cooked_cod",
      "glistering_melon_slice",
      "quartz",
      "prismarine_shard",
      "nether_brick",
      "brick",
      "flint",
      "book",
      "oak_boat",
      "sponge",
      "dead_bush",
      "rose_bush",
      "cactus",
      "dragon_egg",
      "redstone_torch"
   );
   private static final Set<String> KNIFE_NAMES = Set.of(
      "default iron sword",
      "cheapo sword",
      "shovel",
      "stick",
      "wooden axe",
      "stake",
      "chewed up bush",
      "fragile plant",
      "stick with a hat",
      "blaze rod",
      "only the best",
      "jagged knife",
      "pumpkin pie",
      "gold digger",
      "unfortunately colored jacket",
      "mouse trap",
      "campfire leftovers",
      "somewhat sharp rock",
      "big bone",
      "rudolph's favorite snack",
      "sparkly snack",
      "sweet treat",
      "timber",
      "prickly",
      "ice shard",
      "grilled steak",
      "bloody brick",
      "basted turkey",
      "frisbee",
      "farming implement",
      "10,000 spoons",
      "vip golden sword",
      "mvp diamond sword",
      "the scythe",
      "shears",
      "salmon",
      "rudolph's nose",
      "freshly frozen baguette",
      "easter basket",
      "glistering melon",
      "grimoire",
      "earthen dagger",
      "shred",
      "double death scythe",
      "gold spray painted shovel"
   );
   private static final Pattern LEGACY_CODES = Pattern.compile("(?i)§[0-9A-FK-OR]");
   private RgbSetting detectiveColor = this.register(new RgbSetting("Detective", -12808961).describe("The colour the detective is marked in."));
   private RgbSetting murdererColor = this.register(new RgbSetting("Murderer", -50116).describe("The colour the murderer is marked in."));
   private final Map<UUID, Role> latched = new HashMap();
   private Map<Integer, Role> byId = Map.of();
   private final MurderMysteryModule.Compiled gamemodeGate = new MurderMysteryModule.Compiled(this.match);
   private final MurderMysteryModule.Compiled roundGate = new MurderMysteryModule.Compiled(this.inRound);
   private Set<String> extraIds = Set.of();
   private String extraSource = "";

   public MurderMysteryModule() {
      super("Murder Mystery", "Alerts you who the murderer and detective are", Category.PARTY_GAMES, -1);
      I = this;
   }

   @Override
   protected void onDisable() {
      this.clear();
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.clear();
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      if (level != null && self != null && this.inMurderMystery()) {
         Map<Integer, Role> found = new HashMap();

         for (AbstractClientPlayer player : level.players()) {
            if (player != self) {
               ItemStack hand = player.getMainHandItem();
               if (Debug.on("murdermystery") && !hand.isEmpty()) {
                  Debug.state("murdermystery", "held." + player.getName().getString(), describe(hand));
               }

               Role role = this.resolve(player.getUUID(), this.held(hand));
               if (role != null) {
                  found.put(player.getId(), role);
               }
            }
         }

         this.byId = found;
      } else {
         this.clear();
      }
   }

   public static Mark mark(Player player) {
      MurderMysteryModule module = I;
      if (module != null && module.isEnabled()) {
         Role role = (Role)module.byId.get(player.getId());
         return role == null ? null : new Mark(module.color(role), role.name());
      } else {
         return null;
      }
   }

   private int color(Role role) {
      return role == Role.MURDERER ? this.murdererColor.argb() : this.detectiveColor.argb();
   }

   private void clear() {
      this.latched.clear();
      this.byId = Map.of();
   }

   private Role held(ItemStack stack) {
      if (stack.isEmpty()) {
         return null;
      } else if (stack.getItem() != Items.BOW && stack.getItem() != Items.CROSSBOW) {
         return this.isKnife(stack) ? Role.MURDERER : null;
      } else {
         return Role.DETECTIVE;
      }
   }

   private boolean isKnife(ItemStack stack) {
      Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
      if (id == null || !KNIFE_ITEMS.contains(id.getPath()) && !this.extraIds().contains(id.getPath())) {
         String name = LEGACY_CODES.matcher(stack.getHoverName().getString()).replaceAll("").trim().toLowerCase(Locale.ROOT);
         return KNIFE_NAMES.contains(name) || name.contains("knife");
      } else {
         return true;
      }
   }

   private static double damage(ItemStack stack) {
      return ((ItemAttributeModifiers)stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY))
         .compute(Attributes.ATTACK_DAMAGE, 0.0, EquipmentSlot.MAINHAND);
   }

   private Role resolve(UUID who, Role seen) {
      if (!this.remember.get()) {
         return seen;
      } else {
         Role known = (Role)this.latched.get(who);
         Role role = known != Role.MURDERER && seen != Role.MURDERER ? (seen != null ? seen : known) : Role.MURDERER;
         if (role != null) {
            this.latched.put(who, role);
         }

         return role;
      }
   }

   private boolean inMurderMystery() {
      String sidebar = ScoreboardUtils.plainSidebar();
      return this.gamemodeGate.matches(sidebar) && this.roundGate.matches(sidebar);
   }

   private Set<String> extraIds() {
      String source = this.extraKnives.get();
      if (!source.equals(this.extraSource)) {
         this.extraSource = source;
         this.extraIds = IdList.parse(source);
      }

      return this.extraIds;
   }

   private static String describe(ItemStack stack) {
      Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
      Identifier model = (Identifier)stack.get(DataComponents.ITEM_MODEL);
      return (id == null ? "?" : id.getPath())
         + " name="
         + stack.getHoverName().getString()
         + (model == null ? "" : " model=" + model)
         + " dmg="
         + damage(stack);
   }

   private static final class Compiled {
      private final StringSetting setting;
      private String source = "";
      private Pattern pattern;

      private Compiled(StringSetting setting) {
         this.setting = setting;
      }

      private boolean matches(String text) {
         String now = this.setting.get();
         if (!now.equals(this.source)) {
            this.source = now;

            try {
               this.pattern = Pattern.compile(now, 2);
            } catch (PatternSyntaxException var4) {
               this.pattern = null;
               Logger.error("murder mystery setting is not a regex, setting=" + this.setting.name() + " pattern=" + now);
            }
         }

         return this.pattern != null && this.pattern.matcher(text).find();
      }
   }
}
