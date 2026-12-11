package com.notmeower.client;

import com.notmeower.client.auth.ClientAuth;
import net.fabricmc.api.ClientModInitializer;

public class AshFallClientEntrypoint implements ClientModInitializer {
   public void onInitializeClient() {
      ClientAuth.verifyLaunch();
      AshFallClient.init();
   }
}
