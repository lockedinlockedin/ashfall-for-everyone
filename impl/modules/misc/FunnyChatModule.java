package com.notmeower.client.impl.modules.misc;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.notmeower.client.api.commands.CommandHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.misc.FunnyChatModule.Key;
import com.notmeower.client.impl.utils.ConfigPaths;
import com.notmeower.client.impl.utils.SafeFiles;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.text.Normalizer;
import java.text.Normalizer$Form;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.Util;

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
public class FunnyChatModule extends Module {
   private static FunnyChatModule instance;
   private static final int CHAT_LIMIT = 256;
   private static final Set<String> CHANNELS = Set.of("pc", "ac", "gc", "oc", "cc", "r", "reply", "shout");
   private static final Set<String> WHISPERS = Set.of("msg", "w", "tell", "whisper", "message");
   private static final List<String> EXAMPLES = List.of("y o u r l i f e r e v o l v e s a r o u n d g u n s l o l", "◣ ◢ You awall first Ok lets fun ◣ ◢");
   public final ModeSetting style = this.register(
      new ModeSetting("Style", "Fullwidth", "Normal chat", "Fullwidth", "Leet", "Both")
         .describe(
            "Normal chat leaves what you type alone and only writes your saved copypastas in ｆｕｌｌｗｉｄｔｈ. Fullwidth writes ｌｉｋｅ ｔｈｉｓ, Leet writes l1k3 7h15, Both does the two together."
         )
   );
   public final ActionSetting openList = this.register(
      new ActionSetting("Copypasta list", "Open", this::openList)
         .describe(
            "Opens copypastas.json. Add one copypasta per line in quotes, with a comma between them. Typing the words of one sends the whole copypasta, symbols included."
         )
   );
   private Map<String, String> pastas = Map.of();
   private FileTime loadedAt;

   public FunnyChatModule() {
      super("Funny Chat", "Types your chat in fullwidth or leet, like CS2 copypastas", Category.MISC, -1, "CS2 leet speech generator");
      instance = this;
   }

   public static String chat(String message) {
      return instance != null && instance.isEnabled() && CommandHandler.prefixOf(message) == null ? instance.say("", message, 0) : message;
   }

   public static String command(String command) {
      if (instance != null && instance.isEnabled()) {
         int space = command.indexOf(32);
         if (space < 0) {
            return command;
         } else {
            String root = command.substring(0, space).toLowerCase(Locale.ROOT);
            int start;
            if (CHANNELS.contains(root)) {
               start = space + 1;
            } else {
               if (!WHISPERS.contains(root)) {
                  return command;
               }

               int name = command.indexOf(32, space + 1);
               if (name < 0) {
                  return command;
               }

               start = name + 1;
            }

            return instance.say(command.substring(0, start), command.substring(start), 1);
         }
      } else {
         return command;
      }
   }

   private String say(String head, String text, int extra) {
      String plainStyle = this.style.get();
      String pastaStyle = this.style.is("Normal chat") ? "Fullwidth" : plainStyle;
      this.reloadIfChanged();
      String out = head + swap(text, this.pastas, plainStyle, pastaStyle);
      if (out.length() + extra > 256 && !out.equals(head + restyle(text, plainStyle))) {
         Chat.error("That copypasta is too long for chat (" + (out.length() + extra) + " of 256 characters), so your message was sent as typed.");
         return head + restyle(text, plainStyle);
      } else {
         return out;
      }
   }

   static String swap(String text, Map<String, String> pastas, String plainStyle, String pastaStyle) {
      Key typed = new Key(text);
      StringBuilder out = new StringBuilder();
      int copied = 0;
      int searched = 0;

      while (true) {
         int best = -1;
         String bestKey = null;

         for (String key : pastas.keySet()) {
            int at = typed.find(key, searched);
            if (at >= 0 && (best < 0 || at < best || at == best && key.length() > bestKey.length())) {
               best = at;
               bestKey = key;
            }
         }

         if (best < 0) {
            return out.append(restyle(text.substring(copied), plainStyle)).toString();
         }

         int from = typed.starts[best];
         int to = typed.ends[best + bestKey.length() - 1];
         out.append(restyle(text.substring(copied, from), plainStyle)).append(restyle((String)pastas.get(bestKey), pastaStyle));
         copied = to;
         searched = best + bestKey.length();
      }
   }

   private void reloadIfChanged() {
      Path file = file();

      try {
         if (!Files.exists(file, new LinkOption[0])) {
            Files.createDirectories(file.getParent());
            JsonArray examples = new JsonArray();
            EXAMPLES.forEach(examples::add);
            SafeFiles.write(file, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(examples));
         }

         FileTime modified = Files.getLastModifiedTime(file);
         if (modified.equals(this.loadedAt)) {
            return;
         }

         this.loadedAt = modified;
         Map<String, String> next = new HashMap();

         for (JsonElement entry : JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonArray()) {
            String pasta = Normalizer.normalize(entry.getAsString(), Normalizer$Form.NFKC).strip();
            String key = (new Key(pasta)).key;
            if (!key.isEmpty()) {
               next.put(key, pasta);
            }
         }

         this.pastas = next;
         Logger.info("funny chat: copypastas loaded count=" + next.size());
      } catch (RuntimeException | IOException var8) {
         Logger.warn("funny chat: copypasta list unreadable file=" + file + " error=" + var8.getMessage());
         Chat.error("Your copypasta list couldn't be read. Check copypastas.json is a list of quoted lines separated by commas.");
      }
   }

   private void openList() {
      this.reloadIfChanged();
      Util.getPlatform().openPath(file());
   }

   private static Path file() {
      return ConfigPaths.root().resolve("copypastas.json");
   }

   private static String restyle(String text, String mode) {
      if (mode.equals("Normal chat")) {
         return text;
      } else {
         boolean leet = !mode.equals("Fullwidth");
         boolean wide = !mode.equals("Leet");
         StringBuilder out = new StringBuilder(text.length());

         for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (leet) {
               c = leet(c);
            }

            if (wide && c > ' ' && c <= '~') {
               c += 'ﻠ';
            }

            out.append(c);
         }

         return out.toString();
      }
   }

   private static char leet(char c) {
      return switch (Character.toLowerCase(c)) {
         case 'a' -> '4';
         default -> c;
         case 'e' -> '3';
         case 'i' -> '1';
         case 'o' -> '0';
         case 's' -> '5';
         case 't' -> '7';
      };
   }
}
