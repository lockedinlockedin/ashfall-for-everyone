package com.notmeower.client.impl.modules.misc;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.PathSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.dungeon.api.DungeonTeam;
import com.notmeower.client.impl.dungeon.api.DungeonTeam$Member;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.utils.ClientIdentity;
import com.notmeower.client.impl.utils.HypixelParty;
import com.notmeower.client.impl.utils.ScoreboardUtils;
import com.notmeower.client.impl.utils.WindowIcon;
import com.notmeower.client.render.bindings.SkijaRenderer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

public class PrivacyModule extends Module {
   public static PrivacyModule I;
   private static final Pattern SERVER_ID = Pattern.compile("(?i)(?<![a-z0-9])(mega|mini|m)\\d{1,5}[a-z]{1,2}(?![a-z0-9])");
   private static final Pattern DATE = Pattern.compile("(?<![0-9/])\\d{1,2}/\\d{1,2}/\\d{2,4}(?![0-9/])");
   private static final Pattern PURSE = Pattern.compile("(?m)^\\s*((?:Purse|Piggy): )([\\d,]+(?:\\.\\d+)?(?: \\([+-]?[\\d,.]+\\))?)");
   private static final Pattern BITS = Pattern.compile("(?m)^\\s*(Bits: )([\\d,]+(?: \\([+-]?[\\d,.]+\\))?)");
   private static final Pattern PLAIN_AMOUNT = Pattern.compile("[\\d,]{1,24}");
   private final BooleanSetting nick = this.register(
      new BooleanSetting("Nick hider", true).movedFrom("Nick Hider", "enabled").describe("Replaces player names on screen. Handy for screenshots.")
   );
   private final StringSetting nickname = this.register(new StringSetting("Nickname", "hidden").describe("What your own name is replaced with."));
   private final BooleanSetting hideOwn = this.register(new BooleanSetting("Hide Own Name", true).describe("Also hides your own name."));
   private final BooleanSetting hideTeammates = this.register(
      new BooleanSetting("Hide Teammates", true).describe("Also hides the names of the people in your party.")
   );
   private final BooleanSetting scrambleParty = this.register(
      new BooleanSetting("Scramble Party", false).describe("Gives each party member their own random name instead of your nickname.")
   );
   private final StringSetting partyPrefix = this.register(
      new StringSetting("Party Prefix", "").describe("Put in front of every party member's name. Blank adds nothing.")
   );
   private final StringSetting fakeDate = this.register(
      new StringSetting("Scoreboard Date", "").describe("Shown instead of the real date on the scoreboard. Blank keeps the real one.")
   );
   private final BooleanSetting coins = this.register(
      new BooleanSetting("Coin spoofer", false).describe("Shows a different amount of coins in the purse on the scoreboard. Only you see it.")
   );
   private final StringSetting coinAmount = this.register(new StringSetting("Coins", "").describe("The purse amount to show. Blank keeps the real one."));
   private final BooleanSetting bits = this.register(
      new BooleanSetting("Bits spoofer", false).describe("Shows a different amount of bits on the scoreboard. Only you see it.")
   );
   private final StringSetting bitAmount = this.register(new StringSetting("Bits", "").describe("The bits amount to show. Blank keeps the real one."));
   private final BooleanSetting serverId = this.register(
      new BooleanSetting("Server ID hider", true).movedFrom("Server ID Hider", "enabled").describe("Hides the server id from the scoreboard.")
   );
   private final StringSetting mask = this.register(
      new StringSetting("Mask", "").movedFrom("Server ID Hider", "Mask").describe("What the server id is replaced with. Empty blanks it out.")
   );
   private final BooleanSetting brand = this.register(
      new BooleanSetting("Client name", true).movedFrom("OpSec", "enabled").describe("Renames the client everywhere it shows its own name.")
   );
   public final StringSetting opsecName = this.register(
      new StringSetting("OpsecName", "").movedFrom("OpSec", "OpsecName").label("Name").describe("The name to use instead. Blank keeps the real one.")
   );
   public final PathSetting opsecIcon = this.register(
      new PathSetting("OpsecIcon", "", "Image", "png", "jpg", "jpeg", "bmp", "gif", "ico", "tga", "psd", "hdr", "pnm", "ppm", "pgm")
         .movedFrom("OpSec", "OpsecIcon")
         .label("Icon")
         .describe("An image to use as the window icon. Blank puts the normal one back.")
   );
   public final ActionSetting reset = this.register(
      new ActionSetting("Reset to Default", "Reset", this::resetToDefault)
         .armedWhen(() -> !this.opsecName.get().trim().isEmpty() || this.opsecIcon.isSet())
         .describe("Clears both fields and puts the real name and icon back.")
   );
   private String appliedName;
   private String appliedIcon;
   private final Map<String, String> scrambled = new HashMap();
   private static final String CONSONANTS = "bcdfghjklmnprstvwxz";
   private static final String VOWELS = "aeiou";

   public PrivacyModule() {
      super("Privacy", "Hides your actual IGN and server id", Category.MISC, -1, false, true, "Nick Hider", "Server ID Hider", "OpSec");
      I = this;
      this.nickname.visibleWhen(this.nick::get).revealedBy(this.nick);
      this.hideOwn.visibleWhen(this.nick::get).revealedBy(this.nick);
      this.hideTeammates.visibleWhen(this.nick::get).revealedBy(this.nick);
      this.scrambleParty.visibleWhen(() -> this.nick.get() && this.hideTeammates.get()).revealedBy(this.nick);
      this.partyPrefix.visibleWhen(this.nick::get).revealedBy(this.nick);
      this.coinAmount.visibleWhen(this.coins::get).revealedBy(this.coins);
      this.bitAmount.visibleWhen(this.bits::get).revealedBy(this.bits);
      this.mask.visibleWhen(this.serverId::get).revealedBy(this.serverId);
      this.opsecName.visibleWhen(this.brand::get).revealedBy(this.brand);
      this.opsecIcon.visibleWhen(this.brand::get).revealedBy(this.brand);
      this.reset.visibleWhen(this.brand::get).revealedBy(this.brand);
      this.brand.onChange(this::syncBrand);
   }

   @Override
   protected void onEnable() {
      this.appliedName = null;
      this.appliedIcon = null;
      this.syncBrand();
   }

   @Override
   protected void onDisable() {
      this.clearBrand();
   }

   public static boolean hidingServerId() {
      return I != null && I.isEnabled() && I.serverId.get();
   }

   public static boolean wantsParty() {
      return I != null && I.isEnabled() && I.nick.get() && (I.hideTeammates.get() || !I.partyPrefix.get().isEmpty());
   }

   public static void collect(Map<String, String> out) {
      if (I != null && I.isEnabled()) {
         if (I.nick.get()) {
            I.collectNicks(out);
         }

         if (I.serverId.get()) {
            Matcher matcher = SERVER_ID.matcher(ScoreboardUtils.sidebarText());
            if (matcher.find()) {
               out.put(matcher.group(), I.mask.get());
            }
         }

         String date = I.fakeDate.get().trim();
         if (!date.isEmpty()) {
            Matcher matcher = DATE.matcher(ScoreboardUtils.plainSidebar());
            if (matcher.find() && !matcher.group().equals(date)) {
               out.put(matcher.group(), date);
            }
         }

         spoofKeys(out, PURSE, shown(I.coins, I.coinAmount));
         spoofKeys(out, BITS, shown(I.bits, I.bitAmount));
      }
   }

   private static void spoofKeys(Map<String, String> out, Pattern pattern, String shown) {
      if (shown != null) {
         Matcher matcher = pattern.matcher(ScoreboardUtils.plainSidebar());

         while (matcher.find()) {
            if (!matcher.group(2).equals(shown)) {
               out.put(matcher.group(1) + matcher.group(2), matcher.group(1) + shown);
            }
         }
      }
   }

   public static boolean spoofingSidebar() {
      return I != null && I.isEnabled() && (shown(I.coins, I.coinAmount) != null || shown(I.bits, I.bitAmount) != null);
   }

   public static PrivacyModule.SpoofedLine spoofLine(String line) {
      if (I != null && I.isEnabled()) {
         PrivacyModule.SpoofedLine purse = spoofLine(line, PURSE, shown(I.coins, I.coinAmount));
         return purse != null ? purse : spoofLine(line, BITS, shown(I.bits, I.bitAmount));
      } else {
         return null;
      }
   }

   private static PrivacyModule.SpoofedLine spoofLine(String line, Pattern pattern, String shown) {
      if (shown == null) {
         return null;
      } else {
         Matcher matcher = pattern.matcher(line);
         return matcher.lookingAt() ? new PrivacyModule.SpoofedLine(matcher.group(1), shown) : null;
      }
   }

   private static String shown(BooleanSetting on, StringSetting amount) {
      if (!on.get()) {
         return null;
      } else {
         String typed = amount.get().trim();
         if (typed.isEmpty()) {
            return null;
         } else {
            if (PLAIN_AMOUNT.matcher(typed).matches()) {
               String digits = typed.replace(",", "");
               if (!digits.isEmpty() && digits.length() <= 18) {
                  return String.format(Locale.ROOT, "%,d", Long.parseLong(digits));
               }
            }

            return typed;
         }
      }
   }

   public static String serverIdRewrite(String text) {
      return text != null && !text.isEmpty() && hidingServerId() ? SERVER_ID.matcher(text).replaceAll(Matcher.quoteReplacement(I.mask.get())) : text;
   }

   public static String serverIdRemove(String text) {
      return text != null && !text.isEmpty() ? SERVER_ID.matcher(text).replaceAll("") : text;
   }

   private void collectNicks(Map<String, String> out) {
      String replacement = this.nickname.get().trim();
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null) {
         if (this.hideOwn.get() && !replacement.isEmpty()) {
            put(out, minecraft.player, replacement);
         }

         String prefix = this.partyPrefix.get();
         boolean scramble = this.hideTeammates.get() && this.scrambleParty.get();
         boolean hide = this.hideTeammates.get() && (scramble || !replacement.isEmpty());
         if (hide || !prefix.isEmpty()) {
            for (String name : HypixelParty.members()) {
               this.putMember(out, name, prefix, hide, scramble, replacement);
            }

            String self = minecraft.player.getScoreboardName();

            for (DungeonTeam$Member member : DungeonTeam.members()) {
               if (!member.name().equalsIgnoreCase(self)) {
                  this.putMember(out, member.name(), prefix, hide, scramble, replacement);
               }
            }

            for (Player player : minecraft.level.players()) {
               if (player != minecraft.player && teammate(minecraft.player, player)) {
                  this.putMember(out, player.getScoreboardName(), prefix, hide, scramble, replacement);
                  String display = player.getName().getString();
                  if (!display.isEmpty()) {
                     this.putMember(out, display, prefix, hide, scramble, replacement);
                  }
               }
            }
         }
      }
   }

   private void putMember(Map<String, String> out, String name, String prefix, boolean hide, boolean scramble, String replacement) {
      if (!name.isEmpty()) {
         String shown = !hide ? name : (scramble ? this.scrambled(name) : replacement);
         out.put(name, prefix + shown);
      }
   }

   private String scrambled(String name) {
      return (String)this.scrambled.computeIfAbsent(name.toLowerCase(Locale.ROOT), key -> randomName());
   }

   private static String randomName() {
      ThreadLocalRandom random = ThreadLocalRandom.current();
      StringBuilder name = new StringBuilder();
      int syllables = 2 + random.nextInt(3);

      for (int i = 0; i < syllables; i++) {
         name.append("bcdfghjklmnprstvwxz".charAt(random.nextInt("bcdfghjklmnprstvwxz".length())));
         name.append("aeiou".charAt(random.nextInt("aeiou".length())));
      }

      if (random.nextBoolean()) {
         name.append("bcdfghjklmnprstvwxz".charAt(random.nextInt("bcdfghjklmnprstvwxz".length())));
      }

      name.setCharAt(0, Character.toUpperCase(name.charAt(0)));
      if (random.nextInt(3) == 0) {
         name.append(random.nextInt(100));
      }

      return name.toString();
   }

   private static boolean teammate(Player self, Player player) {
      return player.isCurrentlyGlowing() && self.getTeam() != null && self.getTeam() == player.getTeam();
   }

   private static void put(Map<String, String> out, Player player, String replacement) {
      out.put(player.getScoreboardName(), replacement);
      String display = player.getName().getString();
      if (!display.isEmpty()) {
         out.put(display, replacement);
      }

      if (player == Minecraft.getInstance().player) {
         String account = Minecraft.getInstance().getUser().getName();
         if (!account.isEmpty()) {
            out.put(account, replacement);
         }

         String profile = player.getGameProfile().name();
         if (!profile.isEmpty()) {
            out.put(profile, replacement);
         }
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      this.syncBrand();
   }

   private void syncBrand() {
      if (this.isEnabled() && this.brand.get()) {
         String wantedName = this.opsecName.get().trim();
         if (!wantedName.equals(this.appliedName)) {
            ClientIdentity.rename(wantedName);
            this.appliedName = wantedName;
         }

         String wantedIcon = this.opsecIcon.get().trim();
         if (!wantedIcon.equals(this.appliedIcon)) {
            this.applyIcon(wantedIcon);
         }
      } else {
         this.clearBrand();
      }
   }

   private void clearBrand() {
      if (this.appliedName != null) {
         ClientIdentity.resetName();
         this.appliedName = null;
      }

      if (this.appliedIcon != null && !this.appliedIcon.isEmpty()) {
         this.clearIcon();
      }

      this.appliedIcon = null;
   }

   private void resetToDefault() {
      this.opsecName.set("");
      this.opsecIcon.clear();
      this.syncBrand();
      Toasts.info("Privacy", "Client name and icon back to default");
   }

   private void applyIcon(String wanted) {
      if (wanted.isEmpty()) {
         this.clearIcon();
         this.appliedIcon = "";
      } else if (WindowIcon.ready()) {
         SkijaRenderer.forgetImage(wanted);
         String failure = WindowIcon.apply(this.opsecIcon.path());
         if (failure == null) {
            ClientIdentity.setLogo(wanted);
         } else {
            this.clearIcon();
            Toasts.warn("Privacy", "Icon: " + failure);
         }

         this.appliedIcon = wanted;
      }
   }

   private void clearIcon() {
      if (ClientIdentity.logo() != null) {
         ClientIdentity.resetLogo();
         WindowIcon.restore();
      }
   }

   public record SpoofedLine(String label, String amount) {
   }
}
