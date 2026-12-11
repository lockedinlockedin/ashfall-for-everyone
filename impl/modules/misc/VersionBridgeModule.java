package com.notmeower.client.impl.modules.misc;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.utils.ViaBridge;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.net.InetSocketAddress;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(
   types = {
         ObfuscationTypes.DEBUG_STRIPPING,
         ObfuscationTypes.METHOD_INLINER,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING
   }
)
public class VersionBridgeModule extends Module {
   public static VersionBridgeModule I;
   public final ModeSetting version = this.register(
      new ModeSetting("Version", (String)ViaBridge.LIVE.getFirst(), (String[])ViaBridge.LIVE.toArray(String[]::new))
         .describe("The game version you join servers as while this is on.")
   );
   private static volatile boolean passThrough;

   public VersionBridgeModule() {
      super("Version Bridge", "Joins newer servers through a local ViaProxy", Category.MISC, -1, false, false);
      I = this;
   }

   public static boolean on() {
      return I != null && I.isEnabled();
   }

   public static String version() {
      return I == null ? (String)ViaBridge.LIVE.getFirst() : I.version.get();
   }

   public static boolean takePassThrough() {
      if (!passThrough) {
         return false;
      } else {
         passThrough = false;
         return true;
      }
   }

   public static void join(Screen parent, Minecraft minecraft, String target, ServerData data, boolean quickPlay) {
      String version = version();
      boolean missing = ViaBridge.viaProxyJar() == null;
      Toasts.info("Newer servers", missing ? "Downloading ViaProxy…" : "Joining as " + version + "…");
      Thread worker = new Thread(() -> {
         if (missing) {
            try {
               ViaBridge.install();
            } catch (Exception var9) {
               Logger.error("via bridge download failed: " + var9.getMessage());
               minecraft.execute(() -> Toasts.error("Newer servers", "Could not download ViaProxy. Check your connection and try again."));
               return;
            }

            minecraft.execute(() -> Toasts.info("Newer servers", "Joining as " + version + "…"));
         }

         try {
            InetSocketAddress local = ViaBridge.prepare(target, version);
            minecraft.execute(() -> {
               passThrough = true;
               ConnectScreen.startConnecting(parent, minecraft, new ServerAddress(local.getHostString(), local.getPort()), data, quickPlay, null);
            });
         } catch (Exception var8) {
            Logger.error("via bridge join failed: " + var8.getMessage());
            minecraft.execute(() -> Toasts.error("Newer servers", "Could not start the version bridge."));
         }
      }, "ashfall-via-bridge-join");
      worker.setDaemon(true);
      worker.start();
   }

   @Override
   protected boolean announcesToggle() {
      return false;
   }

   @Override
   protected void onDisable() {
      ViaBridge.stop();
   }
}
