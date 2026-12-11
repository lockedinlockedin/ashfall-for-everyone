package com.notmeower.client.impl.modules.utility;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.social.RavenClass;
import com.notmeower.client.impl.social.RavenNames;
import com.notmeower.client.impl.social.RavenSocial;
import java.util.UUID;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.Game;
import net.minecraft.client.Minecraft;

public class SocialModule extends Module {
   public static SocialModule I;
   private static final long SETTLE_MS = 700L;
   private static boolean listening;
   private BooleanSetting showCustomNames = this.register(
      new BooleanSetting("Show Custom Names", true).describe("Shows the names other people on this client have chosen.")
   );
   private BooleanSetting hideRealName = this.register(
      new BooleanSetting("Hide My Real Name", false)
         .describe("Other users see your custom name instead of your Minecraft name, or \"AshFall User\" if you haven't set one.")
   );
   private ModeSetting myClass = this.register(
      new ModeSetting("My Class", RavenClass.ANY.display(), RavenClass.displays()).describe("Which class you play, shown to others.")
   );
   private NumberSetting myLevel = this.register(new NumberSetting("My Level", 0.0, 0.0, 999.0, 1.0).describe("Your level, shown to others."));
   private StringSetting customName = this.register(
      new StringSetting("My Custom Name", "")
         .describe(
            "The name other users see instead of yours. Supports &c colours, &#FF8800 hex and <gradient:#FF0000:#0000FF>Name</gradient>. Up to 16 letters, not counting codes."
         )
   );
   private boolean pushedHideName;
   private String pushedClass = RavenClass.ANY.wire();
   private int pushedLevel;
   private String pushedCustomName = "";
   private String pendingName = "";
   private long nameSettledAt;
   private UUID lastIdentity;

   public SocialModule() {
      super("Social", "badge and custom names for other client users", Category.UTILITY, -1);
      I = this;
      if (!listening) {
         listening = true;
         ClientReceiveMessageEvents.GAME.register((Game)(message, overlay) -> {
            if (I != null && I.isEnabled()) {
               RavenSocial.onGameMessage(message.getString());
            }
         });
      }
   }

   private void seedAll() {
      this.pushedCustomName = value(this.customName.get());
      this.pushedHideName = this.hideRealName.get();
      this.pushedClass = RavenClass.fromDisplay(this.myClass.get()).wire();
      this.pushedLevel = (int)this.myLevel.get();
      this.pendingName = this.pushedCustomName;
      this.nameSettledAt = 0L;
      RavenSocial.seedCustomName(this.pushedCustomName);
      RavenSocial.seedHideName(this.pushedHideName);
      RavenSocial.seedProfile(this.pushedClass, this.pushedLevel);
   }

   @Override
   protected void onEnable() {
      this.seedAll();
      this.lastIdentity = null;
      RavenSocial.connect();
   }

   @Override
   protected void onDisable() {
      RavenSocial.disconnect();
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      RavenSocial.tick();
      this.syncSettings();
   }

   public void syncSettings() {
      boolean wantHide = this.hideRealName.get();
      if (wantHide != this.pushedHideName) {
         this.pushedHideName = wantHide;
         RavenSocial.setHideName(wantHide);
      }

      String wantClass = RavenClass.fromDisplay(this.myClass.get()).wire();
      int wantLevel = (int)this.myLevel.get();
      if (!wantClass.equals(this.pushedClass) || wantLevel != this.pushedLevel) {
         this.pushedClass = wantClass;
         this.pushedLevel = wantLevel;
         RavenSocial.setProfile(wantClass, wantLevel);
      }

      this.syncCustomName();
      this.syncIdentity();
   }

   private void syncCustomName() {
      String want = value(this.customName.get());
      if (want.equals(this.pushedCustomName)) {
         this.nameSettledAt = 0L;
      } else if (!want.equals(this.pendingName)) {
         this.pendingName = want;
         this.nameSettledAt = System.currentTimeMillis();
      } else if (System.currentTimeMillis() - this.nameSettledAt >= 700L) {
         String rejection = reject(want);
         if (rejection != null) {
            this.customName.set(this.pushedCustomName);
            this.pendingName = this.pushedCustomName;
            Toasts.error("Social", rejection);
         } else {
            this.pushedCustomName = want;
            RavenSocial.setCustomName(want);
         }
      }
   }

   private void syncIdentity() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.getUser() != null) {
         UUID id = minecraft.getUser().getProfileId();
         if (id != null && !id.equals(this.lastIdentity)) {
            boolean first = this.lastIdentity == null;
            this.lastIdentity = id;
            if (!first) {
               RavenSocial.onIdentityChanged();
            }
         }
      }
   }

   private static String reject(String value) {
      int visible = RavenNames.strip(value).length();
      if (visible > 16) {
         return "Too long: " + visible + " letters, max 16. Colour codes do not count.";
      } else {
         return value.length() > 512 ? "Too many colour codes." : null;
      }
   }

   private static String value(String raw) {
      return raw == null ? "" : raw;
   }

   @Override
   public boolean onByDefault() {
      return true;
   }

   public boolean showCustomNames() {
      return this.showCustomNames.get();
   }

   public String customName() {
      return this.customName.get();
   }

   public RavenClass myClass() {
      return RavenClass.fromDisplay(this.myClass.get());
   }

   public int myLevel() {
      return (int)this.myLevel.get();
   }

   public String applyCustomName(String raw) {
      String candidate = value(raw).trim();
      String rejection = reject(candidate);
      if (rejection != null) {
         return rejection;
      } else {
         this.customName.set(candidate);
         this.pushedCustomName = candidate;
         this.pendingName = candidate;
         RavenSocial.setCustomName(candidate);
         return null;
      }
   }
}
