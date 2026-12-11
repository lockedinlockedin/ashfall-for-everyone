package com.notmeower.client.impl.dungeon.puzzles;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.AssetPack;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import net.minecraft.core.BlockPos;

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
public final class QuizSolver {
   public static final String DEBUG = "quiz";
   private static final String PATH = "/assets/ashfall/puzzles/quizAnswers.json";
   public static final String ROOM = "Quiz";
   public static final List<BlockPos> OPTIONS = List.of(new BlockPos(20, 70, 6), new BlockPos(15, 70, 9), new BlockPos(10, 70, 6));
   private static final char[] MARKERS = new char[]{'ⓐ', 'ⓑ', 'ⓒ'};
   public static final int START_TICKS = 220;
   public static final int QUESTION_TICKS = 100;
   private static final String QUESTION_HEADER = "Question #";
   private static final String YEAR_QUESTION = "What SkyBlock year is it?";
   private static final long YEAR_ONE_EPOCH_SECONDS = 1560276000L;
   private static final long YEAR_SECONDS = 446400L;
   private static Map<String, List<String>> answers;

   private QuizSolver() {
   }

   public static List<String> answersFor(String message) {
      if (message != null && !message.isEmpty() && loaded()) {
         String plain = message.trim();
         if (plain.contains("What SkyBlock year is it?")) {
            return List.of("Year " + skyblockYear());
         } else {
            for (Map$Entry<String, List<String>> entry : answers.entrySet()) {
               if (plain.contains((CharSequence)entry.getKey())) {
                  return entry.getValue();
               }
            }

            return null;
         }
      } else {
         return null;
      }
   }

   public static boolean isQuestionHeader(String message) {
      return message != null && message.trim().startsWith("Question #");
   }

   public static int markerOf(String message) {
      if (message == null) {
         return -1;
      } else {
         String plain = message.trim();
         if (plain.isEmpty()) {
            return -1;
         } else {
            for (int i = 0; i < MARKERS.length; i++) {
               if (plain.charAt(0) == MARKERS[i]) {
                  return i;
               }
            }

            return -1;
         }
      }
   }

   public static int optionOf(String message, List<String> currentAnswers) {
      if (currentAnswers != null && !currentAnswers.isEmpty()) {
         int option = markerOf(message);
         if (option < 0) {
            return -1;
         } else {
            String plain = message.trim();

            for (String answer : currentAnswers) {
               if (plain.endsWith(answer)) {
                  return option;
               }
            }

            return -1;
         }
      } else {
         return -1;
      }
   }

   public static long skyblockYear() {
      long now = System.currentTimeMillis() / 1000L;
      return (now - 1560276000L) / 446400L + 1L;
   }

   public static int questionCount() {
      return loaded() ? answers.size() : 0;
   }

   public static synchronized boolean loaded() {
      if (answers == null) {
         load();
      }

      return !answers.isEmpty();
   }

   private static void load() {
      Map<String, List<String>> parsed = new LinkedHashMap();

      try {
         label65: {
            InputStream in = AssetPack.open("/assets/ashfall/puzzles/quizAnswers.json");

            label58: {
               try {
                  if (in == null) {
                     Logger.error("quiz answers missing from the jar at /assets/ashfall/puzzles/quizAnswers.json");
                     answers = Map.of();
                     break label58;
                  }

                  JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();

                  for (Map$Entry<String, JsonElement> entry : json.entrySet()) {
                     List<String> options = new ArrayList();

                     for (JsonElement option : entry.getValue().getAsJsonArray()) {
                        options.add(option.getAsString());
                     }

                     parsed.put(entry.getKey(), List.copyOf(options));
                  }
               } catch (Throwable var9) {
                  if (in != null) {
                     try {
                        in.close();
                     } catch (Throwable var8) {
                        var9.addSuppressed(var8);
                     }
                  }

                  throw var9;
               }

               if (in != null) {
                  in.close();
               }
               break label65;
            }

            if (in != null) {
               in.close();
            }

            return;
         }
      } catch (Exception var10) {
         Logger.error("quiz answers failed to load: " + var10);
      }

      answers = Map.copyOf(parsed);
   }
}
