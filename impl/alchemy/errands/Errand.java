package com.notmeower.client.impl.alchemy.errands;

import com.notmeower.client.impl.alchemy.errands.Errand.Status;
import net.minecraft.client.Minecraft;

public interface Errand {
   Status tick(Minecraft var1);

   String failure();

   void cancel(Minecraft var1);

   String status();

   default boolean awayFromHome() {
      return false;
   }

   default boolean expectsTeleport() {
      return false;
   }
}
