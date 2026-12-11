package com.notmeower.client.impl.modules.misc;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.HeaderSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.impl.utils.AntiBot;
import com.notmeower.client.impl.utils.Teams;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import it.unimi.dsi.fastutil.ints.Int2ByteOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;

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
public class AntiBotModule extends Module {
   public static AntiBotModule I;
   private BooleanSetting tabList = this.register(
      new BooleanSetting("Tab List", true).describe("Treats anyone missing from the tab list as fake. Turn it off in modes that hide players from tab.")
   );
   private BooleanSetting names = this.register(
      new BooleanSetting("Names", true).describe("Treats names a real account can't have, like ones with spaces, as fake.")
   );
   private final BooleanSetting bait = this.register(
      new BooleanSetting("Bait", false)
         .describe(
            "Treats a red-named player with no team who is holding an item as fake. Some servers plant one of those to see who swings at it. Can hide a real red-ranked player, so check with Show players before trusting it."
         )
   );
   private final ActionSetting showPlayers = this.register(
      new ActionSetting("Show players", "Show", this::showPlayers)
         .describe("Lists the players near you in chat, with whether each counts as fake or as a teammate, and why.")
   );
   private final HeaderSetting teams = this.register(new HeaderSetting("Teams", true));
   private final BooleanSetting scoreboardTeam = this.register(
      new BooleanSetting("Same team", true).describe("Players the server puts on your team count as teammates.")
   );
   private final BooleanSetting nameColour = this.register(
      new BooleanSetting("Name colour", true).describe("Players whose name is the same colour as yours count as teammates.")
   );
   private final BooleanSetting armourColour = this.register(
      new BooleanSetting("Armour colour", true)
         .describe("Players whose dyed armour is the same colour as yours count as teammates, like team armour in Bed Wars.")
   );
   private static final Int2ByteOpenHashMap verdicts = new Int2ByteOpenHashMap();
   private static long verdictTick = -1L;

   public AntiBotModule() {
      super("Anti Bot", "Makes ESP and auras ignore NPCs and your teammates", Category.MISC, -1, false, true);
      I = this;
      this.tag("bed wars", "sky wars");
      this.scoreboardTeam.revealedBy(this.teams);
      this.nameColour.revealedBy(this.teams);
      this.armourColour.revealedBy(this.teams);
   }

   public static boolean isBot(Player player) {
      if (I != null && I.isEnabled() && player != null) {
         long tick = SkijaRenderer.ticks();
         if (tick != verdictTick) {
            verdicts.clear();
            verdictTick = tick;
         }

         byte known = verdicts.get(player.getId());
         if (known >= 0) {
            return known == 1;
         } else {
            boolean bot = AntiBot.isBot(player, I.tabList.get(), I.names.get(), I.bait.get());
            verdicts.put(player.getId(), (byte)(bot ? 1 : 0));
            return bot;
         }
      } else {
         return false;
      }
   }

   public static boolean isTeammate(Player player) {
      return Teams.isTeammate(player, I != null && I.isEnabled() ? I.signals() : 0);
   }

   private int signals() {
      return (this.scoreboardTeam.get() ? 1 : 0) | (this.nameColour.get() ? 2 : 0) | (this.armourColour.get() ? 4 : 0);
   }

   private void showPlayers() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      ClientLevel level = minecraft.level;
      if (self != null && level != null) {
         if (!this.isEnabled()) {
            Chat.send("Anti Bot is off, so nothing is filtered and only glowing players count as teammates.");
         }

         Chat.debug("you: " + Teams.read(self));
         int found = 0;

         for (AbstractClientPlayer player : level.players()) {
            if (player != self && !(self.distanceToSqr(player) > 4096.0)) {
               found++;
               String fake = this.isEnabled() ? AntiBot.reason(player, this.tabList.get(), this.names.get(), this.bait.get()) : null;
               String verdict = fake != null ? "fake (" + fake + ")" : (isTeammate(player) ? "teammate" : "player");
               Chat.send(player.getGameProfile().name() + ": " + verdict + (Dev.on() ? " (" + Teams.read(player) + ")" : ""));
            }
         }

         if (found == 0) {
            Chat.send("Nobody near you.");
         }
      }
   }

   static {
      verdicts.defaultReturnValue((byte)-1);
   }
}
