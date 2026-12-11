package com.notmeower.client.impl.dungeon.puzzles;

import com.notmeower.client.impl.dungeon.puzzles.ThreeWeirdosSolver.Spoken;
import com.notmeower.client.impl.dungeon.puzzles.ThreeWeirdosSolver.Verdict;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
import java.util.regex.Pattern;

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
public final class ThreeWeirdosSolver {
   public static final String DEBUG = "weirdos";
   public static final String ROOM = "Three Weirdos";
   private static final String END = "[.!]?";
   private static final List<Pattern> CORRECT = List.of(
      Pattern.compile("The reward is not in my chest[.!]?"),
      Pattern.compile("At least one of them is lying, and the reward is not in .+'s chest[.!]?"),
      Pattern.compile("My chest doesn't have the reward\\. We are all telling the truth[.!]?"),
      Pattern.compile("My chest has the reward and I'm telling the truth[.!]?"),
      Pattern.compile("The reward isn't in any of our chests[.!]?"),
      Pattern.compile("Both of them are telling the truth\\. Also, .+ has the reward in their chest[.!]?")
   );
   private static final List<Pattern> WRONG = List.of(
      Pattern.compile("One of us is telling the truth[.!]?"),
      Pattern.compile("They are both telling the truth\\. The reward isn't in .+'s chest[.!]?"),
      Pattern.compile("We are all telling the truth[.!]?"),
      Pattern.compile(".+ is telling the truth and the reward is in his chest[.!]?"),
      Pattern.compile("My chest doesn't have the reward\\. At least one of the others is telling the truth[.!]?"),
      Pattern.compile("One of the others is lying[.!]?"),
      Pattern.compile("They are both telling the truth, the reward is in .+'s chest[.!]?"),
      Pattern.compile("They are both lying, the reward is in my chest[.!]?"),
      Pattern.compile("The reward is in my chest[.!]?"),
      Pattern.compile("The reward is not in my chest\\. They are both lying[.!]?"),
      Pattern.compile(".+ is telling the truth[.!]?"),
      Pattern.compile("My chest has the reward[.!]?")
   );
   private static final String NPC_PREFIX = "[NPC]";

   private ThreeWeirdosSolver() {
   }

   public static Verdict verdictFor(String line) {
      if (line != null && !line.isEmpty()) {
         String plain = line.trim();

         for (Pattern pattern : CORRECT) {
            if (pattern.matcher(plain).matches()) {
               return Verdict.CORRECT;
            }
         }

         for (Pattern patternx : WRONG) {
            if (patternx.matcher(plain).matches()) {
               return Verdict.WRONG;
            }
         }

         return Verdict.UNKNOWN;
      } else {
         return Verdict.UNKNOWN;
      }
   }

   public static Spoken parse(String chatLine) {
      if (chatLine == null) {
         return null;
      } else {
         String plain = chatLine.trim();
         int prefix = plain.indexOf("[NPC]");
         if (prefix < 0) {
            return null;
         } else {
            String rest = plain.substring(prefix + "[NPC]".length());
            int colon = rest.indexOf(58);
            return colon <= 0 ? null : new Spoken(rest.substring(0, colon).trim(), rest.substring(colon + 1).trim());
         }
      }
   }
}
