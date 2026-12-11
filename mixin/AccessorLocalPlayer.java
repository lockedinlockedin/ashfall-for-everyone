package com.notmeower.client.mixin;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LocalPlayer.class)
public interface AccessorLocalPlayer {
   @Accessor("xLast")
   double ashfall$lastSentX();

   @Accessor("yLast")
   double ashfall$lastSentY();

   @Accessor("zLast")
   double ashfall$lastSentZ();

   @Accessor("xLast")
   void ashfall$setLastSentX(double var1);

   @Accessor("yLast")
   void ashfall$setLastSentY(double var1);

   @Accessor("zLast")
   void ashfall$setLastSentZ(double var1);

   @Accessor("yRotLast")
   float ashfall$lastSentYRot();

   @Accessor("xRotLast")
   float ashfall$lastSentXRot();

   @Accessor("yRotLast")
   void ashfall$setLastSentYRot(float var1);

   @Accessor("xRotLast")
   void ashfall$setLastSentXRot(float var1);

   @Accessor("positionReminder")
   int ashfall$positionReminder();

   @Accessor("positionReminder")
   void ashfall$setPositionReminder(int var1);

   @Invoker("sendPosition")
   void ashfall$sendPosition();

   @Accessor("lastSentInput")
   void ashfall$setLastSentInput(Input var1);
}
