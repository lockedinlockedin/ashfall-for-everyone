package com.notmeower.client.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.multiplayer.prediction.PredictiveAction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MultiPlayerGameMode.class)
public interface MultiPlayerGameModeAccessor {
   @Accessor("carriedIndex")
   int getCarriedIndex();

   @Accessor("destroyProgress")
   float ashfall$destroyProgress();

   @Accessor("carriedIndex")
   void setCarriedIndex(int var1);

   @Invoker("startPrediction")
   void ashfall$startPrediction(ClientLevel var1, PredictiveAction var2);

   @Invoker("ensureHasSentCarriedItem")
   void ashfall$syncCarriedItem();
}
