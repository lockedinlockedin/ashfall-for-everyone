package com.notmeower.client.hooks;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.render.bindings.SkijaRenderer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.StartTick;

public class AshFallTickHook {
   public static void install() {
      ClientTickEvents.START_CLIENT_TICK.register((StartTick)client -> {
         if (!Presence.inert()) {
            AshFallClient.eventBus.post(new PreClientTickEvent());
            SilentSwap.afterPreTick();
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)client -> {
         if (!Presence.inert()) {
            AshFallClient.eventBus.post(new ClientTickEvent());
            SkijaRenderer.tick();
         }
      });
   }
}
