package com.notmeower.client.impl.modules.housing;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.events.PreClientTickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;

public class ReachModule extends Module {
   public static ReachModule I;
   private static final Identifier ENTITY_ID = Identifier.fromNamespaceAndPath("ashfall", "reach_entity");
   private static final Identifier BLOCK_ID = Identifier.fromNamespaceAndPath("ashfall", "reach_block");
   private static final double VANILLA_ENTITY = 3.0;
   private static final double VANILLA_BLOCK = 4.5;
   private final NumberSetting entityReach = this.register(
      new NumberSetting("Entity reach", 4.5, 3.0, 12.0, 0.1, "b").describe("Your total hit range in blocks. Normal is 3.")
   );
   private final NumberSetting blockReach = this.register(
      new NumberSetting("Block reach", 6.0, 4.5, 16.0, 0.1, "b").describe("How far you can place and break, in blocks. Normal is 4.5.")
   );

   public ReachModule() {
      super("Reach", "Hit and place from further away", Category.HOUSING, -1);
      I = this;
   }

   @Override
   protected void onDisable() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         remove(player, Attributes.ENTITY_INTERACTION_RANGE, ENTITY_ID);
         remove(player, Attributes.BLOCK_INTERACTION_RANGE, BLOCK_ID);
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         apply(player, Attributes.ENTITY_INTERACTION_RANGE, ENTITY_ID, this.entityReach.get() - 3.0);
         apply(player, Attributes.BLOCK_INTERACTION_RANGE, BLOCK_ID, this.blockReach.get() - 4.5);
      }
   }

   private static void apply(LocalPlayer player, Holder<Attribute> attribute, Identifier id, double bonus) {
      AttributeInstance instance = player.getAttribute(attribute);
      if (instance != null) {
         instance.addOrUpdateTransientModifier(new AttributeModifier(id, bonus, Operation.ADD_VALUE));
      }
   }

   private static void remove(LocalPlayer player, Holder<Attribute> attribute, Identifier id) {
      AttributeInstance instance = player.getAttribute(attribute);
      if (instance != null) {
         instance.removeModifier(id);
      }
   }
}
