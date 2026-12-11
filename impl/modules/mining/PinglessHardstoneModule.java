package com.notmeower.client.impl.modules.mining;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.BlockUpdateEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.hollows.Hollows;
import com.notmeower.client.impl.utils.PendingBreaks;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public class PinglessHardstoneModule extends Module {
   private static PinglessHardstoneModule instance;
   public static final String DEBUG = "pingless";
   private final BooleanSetting ores = this.register(new BooleanSetting("Ores", false));
   private final BooleanSetting goldBlocks = this.register(
      new BooleanSetting("Gold Blocks", false).describe("Also breaks blocks of gold instantly on your screen. Gold ore is under Ores.")
   );
   private final BooleanSetting groundOnly = this.register(
      new BooleanSetting("Not While In Air", false).describe("Only breaks blocks early while you are standing on the ground, not while jumping or falling.")
   );
   private final NumberSetting delay = this.register(new NumberSetting("Break Delay", 80.0, 0.0, 500.0, 5.0, "ms"));
   private final NumberSetting timeout = this.register(new NumberSetting("Restore After", 1500.0, 200.0, 5000.0, 50.0, "ms"));
   private final BooleanSetting trail = this.register(new BooleanSetting("Trail", true));
   private final NumberSetting thickness = this.register(new NumberSetting("Trail Width", 1.5, 0.5, 4.0, 0.5));
   private final NumberSetting fill = this.register(new NumberSetting("Trail Fill", 0.15, 0.0, 1.0, 0.05));
   private final RgbSetting colour = this.register(new RgbSetting("Trail Colour", -11141121));
   private long lastHidden;

   public PinglessHardstoneModule() {
      super("Pingless Hardstone", "Makes certain blocks in the crystal hollows pingless", Category.MINING, -1);
      instance = this;
      this.thickness.visibleWhen(this.trail::get).revealedBy(this.trail);
      this.fill.visibleWhen(this.trail::get).revealedBy(this.trail);
      this.colour.visibleWhen(this.trail::get).revealedBy(this.trail);
   }

   public static void digSent(BlockPos pos) {
      PinglessHardstoneModule module = instance;
      if (module != null && module.isEnabled()) {
         ClientLevel level = Minecraft.getInstance().level;
         LocalPlayer self = Minecraft.getInstance().player;
         if (level != null && self != null) {
            BlockState state = level.getBlockState(pos);
            String id = Debug.on("pingless") ? BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString() : "";
            if (!Hollows.inHollows()) {
               Debug.chat("pingless", "declined: not in the crystal hollows, block=" + id);
            } else {
               ItemStack held = self.getMainHandItem();
               if (!mining(held)) {
                  Debug.chat("pingless", "declined: not holding a drill or a pickaxe, held=" + held.getHoverName().getString());
               } else if (!module.allows(state)) {
                  Debug.chat(
                     "pingless",
                     "declined: not stone" + (module.ores.get() ? " or an ore" : "") + (module.goldBlocks.get() ? " or a gold block" : "") + ", block=" + id
                  );
               } else if (module.groundOnly.get() && !self.onGround()) {
                  Debug.chat("pingless", "declined: in the air, block=" + id);
               } else {
                  long now = System.currentTimeMillis();
                  long wait = (long)module.delay.get();
                  if (now - module.lastHidden < wait) {
                     Debug.chat("pingless", "declined: inside break delay, " + (now - module.lastHidden) + "ms of " + wait + "ms, block=" + id);
                  } else {
                     if (PendingBreaks.hide(level, pos)) {
                        module.lastHidden = now;
                        Debug.chat("pingless", "hidden block=" + id + " at " + pos.toShortString());
                     } else {
                        Debug.chat("pingless", "declined: already hidden, or air, block=" + id);
                     }
                  }
               }
            }
         }
      }
   }

   private boolean allows(BlockState state) {
      return allows(state, this.ores.get(), this.goldBlocks.get());
   }

   static boolean allows(BlockState state, boolean ores, boolean goldBlocks) {
      return state.is(Blocks.STONE) || ores && ore(state) || goldBlocks && state.is(Blocks.GOLD_BLOCK);
   }

   private static boolean ore(BlockState state) {
      Identifier key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
      return key != null && key.getPath().endsWith("_ore");
   }

   public static boolean mining(ItemStack held) {
      return held.isEmpty() ? false : held.is(ItemTags.PICKAXES) || held.getHoverName().getString().toLowerCase(Locale.ROOT).contains("drill");
   }

   @EventHandler
   private void onBlockUpdate(BlockUpdateEvent event) {
      PendingBreaks.confirmed(event.pos());
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      PendingBreaks.expire((long)this.timeout.get());
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      PendingBreaks.restoreAll();
   }

   @Override
   protected void onDisable() {
      PendingBreaks.restoreAll();
      this.lastHidden = 0L;
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (this.trail.get() && Screens.worldOverlaysVisible() && PendingBreaks.any()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            WorldRender.blocks(view, PendingBreaks.positions(), this.colour.argb(), (float)this.thickness.get(), (float)this.fill.get());
         }
      }
   }
}
