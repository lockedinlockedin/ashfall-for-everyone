package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.PreMotionEvent;
import com.notmeower.client.impl.events.WorldEvent$Unload;
import com.notmeower.client.impl.utils.InvWalk;
import com.notmeower.client.impl.utils.RotationUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.world.entity.player.Input;

public class InvWalkModule extends Module {
   public static InvWalkModule I;
   public static final String DEBUG = "invwalk";
   private final BooleanSetting jolt = this.register(
      new BooleanSetting("Jolt", true).describe("Keeps the menu open longer than it normally stays. Off, it shuts after about half a second.")
   );
   private final NumberSetting joltStrength = this.register(
      new NumberSetting("Jolt strength", 0.2, 0.02, 1.0, 0.01).describe("How strong Jolt is. Higher keeps the menu open longer.")
   );
   private final BooleanSetting steer = this.register(
      new BooleanSetting("Steer", true)
         .describe("Lets the movement keys change direction while the menu is open. Off, you carry on the way you were already going.")
   );
   private volatile boolean correctionLanded;
   private boolean chainStarted;
   private int jolts;
   private boolean wasOpen;
   private float baseYaw;

   public InvWalkModule() {
      super("Inventory Walk", "Allows you to move while inside an inventory", Category.MOVEMENT, -1);
      I = this;
   }

   @EventHandler
   private void onPreMotion(PreMotionEvent event) {
      if (InvWalk.inContainer()) {
         this.holdSprint();
         if (this.jolt.get()) {
            if (!this.chainStarted || this.correctionLanded) {
               this.correctionLanded = false;
               this.chainStarted = true;
               this.jolts++;
               LocalPlayer player = Minecraft.getInstance().player;
               if (player != null) {
                  double yaw = Math.toRadians(player.getYRot());
                  double reach = this.joltStrength.get();
                  player.setPos(player.getX() + Math.sin(yaw) * reach, player.getY(), player.getZ() - Math.cos(yaw) * reach);
               }
            }
         }
      }
   }

   private void holdSprint() {
      Input frozen = InvWalk.latched();
      if (frozen != null && frozen.sprint()) {
         LocalPlayer player = Minecraft.getInstance().player;
         if (player != null && !player.isSprinting()) {
            player.setSprinting(true);
         }
      }
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundPlayerPositionPacket) {
         this.correctionLanded = true;
      }
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      boolean open = InvWalk.inContainer();
      LocalPlayer player = Minecraft.getInstance().player;
      if (open && !this.wasOpen) {
         this.jolts = 0;
         this.chainStarted = false;
         this.correctionLanded = false;
         this.baseYaw = player == null ? 0.0F : player.getYRot();
         Debug.log("invwalk", "menu open — latched " + InvWalk.latched() + (this.jolt.get() ? ", jolting" : ", quiet"));
      } else if (!open && this.wasOpen) {
         InvWalk.unlatch();
         this.chainStarted = false;
         Debug.log("invwalk", "menu closed after " + this.jolts + " jolt(s)");
      }

      this.wasOpen = open;
      if (open && player != null) {
         if (this.steer.get()) {
            float want = InvWalk.steerYaw(this.baseYaw);
            if (!Float.isNaN(want)) {
               RotationUtils.faceYaw(player, want);
               player.setYHeadRot(player.getYRot());
            }
         }
      }
   }

   public int jolts() {
      return this.jolts;
   }

   @Override
   protected void onEnable() {
      InvWalk.resetKeys();
   }

   @Override
   protected void onDisable() {
      InvWalk.resetKeys();
      this.chainStarted = false;
      this.correctionLanded = false;
      this.wasOpen = false;
      this.jolts = 0;
   }

   @EventHandler
   private void onWorld(WorldEvent$Unload event) {
      InvWalk.unlatch();
      this.chainStarted = false;
      this.correctionLanded = false;
      this.wasOpen = false;
   }
}
