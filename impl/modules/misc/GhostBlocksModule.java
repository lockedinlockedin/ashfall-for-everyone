package com.notmeower.client.impl.modules.misc;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.events.BlockUpdateEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.utils.GhostBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class GhostBlocksModule extends Module {
   public static final String DEBUG = "ghostblocks";
   private static GhostBlocksModule instance;
   private static final double STEP = 0.2;
   private final KeybindSetting key = this.register(
      new KeybindSetting("Key", 71).describe("Hold to hide the blocks you're looking at. Right click one to bring it back.")
   );
   private final NumberSetting range = this.register(
      new NumberSetting("Range", 4.0, 1.0, 6.0, 1.0, " blocks").describe("How many blocks deep the hiding goes.")
   );

   public GhostBlocksModule() {
      super("Ghost Blocks", "Ghost blocks similar to the 1.8.9 feature", Category.SKYBLOCK_MISC, -1);
      instance = this;
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      if (level != null && self != null && minecraft.screen == null && held(minecraft, this.key.get())) {
         double reach = this.range.get();
         Vec3 eye = self.getEyePosition();
         Vec3 look = self.getViewVector(1.0F);
         MutableBlockPos at = new MutableBlockPos();
         long last = Long.MIN_VALUE;

         for (double along = 0.0; along <= reach; along += 0.2) {
            Vec3 point = eye.add(look.scale(along));
            at.set(point.x, point.y, point.z);
            if (at.asLong() != last) {
               last = at.asLong();
               if (!GhostBlocks.isGhost(at)) {
                  String refusal = GhostBlocks.refusal(level, at);
                  if (refusal != null) {
                     if (!"air".equals(refusal)) {
                        Debug.chat("ghostblocks", "declined " + at.toShortString() + ": " + refusal);
                     }
                  } else if (GhostBlocks.hide(level, at)) {
                     Debug.chat("ghostblocks", "hidden " + at.toShortString() + " total=" + GhostBlocks.count());
                  }
               }
            }
         }
      }
   }

   private static boolean held(Minecraft minecraft, int code) {
      if (code == -1) {
         return false;
      } else {
         long window = minecraft.getWindow().handle();
         return code <= -100 ? GLFW.glfwGetMouseButton(window, -code - 100) == 1 : code >= 32 && GLFW.glfwGetKey(window, code) == 1;
      }
   }

   public static boolean restoreBeside(Minecraft minecraft, BlockPos clicked) {
      GhostBlocksModule self = instance;
      if (self != null && self.isEnabled() && GhostBlocks.any()) {
         ClientLevel level = minecraft.level;
         if (level == null) {
            return false;
         } else {
            int restored = 0;

            for (Direction face : Direction.values()) {
               BlockPos beside = clicked.relative(face);
               if (GhostBlocks.restore(level, beside)) {
                  restored++;
                  Debug.chat("ghostblocks", "restored " + beside.toShortString() + " beside " + clicked.toShortString());
               }
            }

            if (restored > 0) {
               Debug.chat("ghostblocks", "restored " + restored + " beside " + clicked.toShortString() + ", total=" + GhostBlocks.count());
            }

            return restored > 0;
         }
      } else {
         return false;
      }
   }

   @EventHandler
   private void onBlockUpdate(BlockUpdateEvent event) {
      GhostBlocks.confirmed(event.pos());
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      GhostBlocks.forget();
   }

   @Override
   protected void onDisable() {
      GhostBlocks.restoreAll();
   }
}
