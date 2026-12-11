package com.notmeower.client.impl.dungeon.practice;

import com.notmeower.client.impl.dungeon.practice.PracticeSession.Placed;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.minecraft.world.scores.criteria.ObjectiveCriteria.RenderType;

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
final class PracticeSidebar {
   private static final String OBJECTIVE = "ashfall_practice";
   private static final String TEAM = "ashfall_line_";
   private static final int ROOM_LINE = 1;
   private static final int SECRETS_LINE = 3;
   private static final int KEYS_LINE = 4;
   private final PracticeSession session;
   private final List<PlayerTeam> lines = new ArrayList();
   private String shownSecrets;

   PracticeSidebar(PracticeSession session) {
      this.session = session;
   }

   void show() {
      ServerScoreboard board = this.session.server.getScoreboard();
      Objective old = board.getObjective("ashfall_practice");
      if (old != null) {
         board.removeObjective(old);
      }

      Objective objective = board.addObjective(
         "ashfall_practice",
         ObjectiveCriteria.DUMMY,
         Component.literal("SKYBLOCK").withStyle(new ChatFormatting[]{ChatFormatting.YELLOW, ChatFormatting.BOLD}),
         RenderType.INTEGER,
         true,
         BlankFormat.INSTANCE
      );
      board.setDisplayObjective(DisplaySlot.SIDEBAR, objective);
      String room = this.session.rooms.isEmpty() ? this.session.build.name() : ((Placed)this.session.rooms.getFirst()).name();
      boolean dungeon = this.session.build.layout() != null;
      String floor = this.session.build.boss() != null ? "The Catacombs (M7)" : "";
      List<String> text = dungeon
         ? List.of("", "Room: " + room, "", "Secrets: 0", keysLine(false, 0), floor, "Practice Dungeon")
         : List.of("", "Room: " + room, "", "Secrets: 0", floor, "Practice Room");
      this.lines.clear();

      for (int i = 0; i < text.size(); i++) {
         PlayerTeam team = board.getPlayerTeam("ashfall_line_" + i);
         if (team == null) {
            team = board.addPlayerTeam("ashfall_line_" + i);
         }

         team.setPlayerPrefix(Component.literal((String)text.get(i)));
         String holder = "§" + Integer.toHexString(i);
         board.addPlayerToTeam(holder, team);
         board.getOrCreatePlayerScore(ScoreHolder.forNameOnly(holder), objective).set(text.size() - i);
         this.lines.add(team);
      }

      this.shownSecrets = null;
   }

   void room(String name) {
      if (this.lines.size() > 1) {
         ((PlayerTeam)this.lines.get(1)).setPlayerPrefix(Component.literal("Room: " + name));
      }
   }

   void keys(boolean blood, int wither) {
      if (this.session.build.layout() != null && this.lines.size() > 4) {
         ((PlayerTeam)this.lines.get(4)).setPlayerPrefix(Component.literal(keysLine(blood, wither)));
      }
   }

   private static String keysLine(boolean blood, int wither) {
      return "Keys: ■ " + (blood ? "✓" : "✗") + " ■ " + wither + "x";
   }

   void secrets(int found, int total) {
      String line = "Secrets: " + found + (total > 0 ? "/" + total : "");
      if (!line.equals(this.shownSecrets) && this.lines.size() > 3) {
         this.shownSecrets = line;
         ((PlayerTeam)this.lines.get(3)).setPlayerPrefix(Component.literal(line));
      }
   }
}
