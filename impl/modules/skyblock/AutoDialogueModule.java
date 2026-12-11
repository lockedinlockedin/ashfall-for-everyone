package com.notmeower.client.impl.modules.skyblock;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.modules.skyblock.AutoDialogueModule.Option;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.ClickEvent.Custom;
import net.minecraft.network.chat.ClickEvent.RunCommand;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.util.StringDecomposer;

public class AutoDialogueModule extends Module {
   private static final List<String> PROMPTS = List.of("Select an option:", "Select the appropriate Barry rhetoric:");
   static final List<AutoDialogueModule.Answer> ANSWERS = List.of(
      AutoDialogueModule.Answer.has("progressive"),
      AutoDialogueModule.Answer.is("5", "3", "4"),
      AutoDialogueModule.Answer.has("20k", "40k", "70k", "100k"),
      AutoDialogueModule.Answer.has("10%", "20%", "30%", "40%", "50%"),
      AutoDialogueModule.Answer.is("32,000", "26,000", "55,000"),
      AutoDialogueModule.Answer.has("give 300 motes"),
      AutoDialogueModule.Answer.has("patience comes to those who wait"),
      AutoDialogueModule.Answer.has("bad proxy"),
      AutoDialogueModule.Answer.has("rift herald", "paid for"),
      AutoDialogueModule.Answer.has("his name is barry"),
      AutoDialogueModule.Answer.has("10 years"),
      AutoDialogueModule.Answer.has("caramel"),
      AutoDialogueModule.Answer.has("increases the odds")
   );
   static final String GEMS = "❤⸕✧☘✎❈";
   private ClickEvent lastSent;
   private long lastSentAt;
   private static final long REPEAT_MS = 2000L;

   public AutoDialogueModule() {
      super("Auto Dialogue", "Automatically clicks the right dialogue options in chat", Category.SKYBLOCK_MISC, -1);
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         Component component = event.getComponent();
         if (component != null) {
            String plain = component.getString();
            if (!PROMPTS.stream().noneMatch(plain::contains)) {
               List<Option> options = options(component);
               if (!isGemGame(options)) {
                  if (options.isEmpty()) {
                     Logger.warn(
                        "auto dialogue: prompt with no answerable option, clicks=" + clicks(component) + " text=\"" + component.getString().trim() + "\""
                     );
                  } else {
                     long now = System.currentTimeMillis();
                     Option chosen = choose(options);
                     Minecraft minecraft = Minecraft.getInstance();
                     if (chosen != null && minecraft.getConnection() != null) {
                        if (!chosen.click().equals(this.lastSent) || now - this.lastSentAt >= 2000L) {
                           this.lastSent = chosen.click();
                           this.lastSentAt = now;
                           click(minecraft, chosen.click());
                           Logger.info("auto dialogue: picked \"" + chosen.text() + "\" of " + options.size() + " click=" + chosen.click());
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static void click(Minecraft minecraft, ClickEvent click) {
      if (click instanceof RunCommand run) {
         minecraft.getConnection().sendCommand(stripSlash(run.command()));
      } else if (click instanceof Custom custom) {
         minecraft.getConnection().send(new ServerboundCustomClickActionPacket(custom.id(), custom.payload()));
      }
   }

   static List<Option> options(Component component) {
      Map<ClickEvent, StringBuilder> texts = new LinkedHashMap();
      Map<ClickEvent, Integer> colours = new LinkedHashMap();
      StringDecomposer.iterateFormatted(component, Style.EMPTY, (index, style, codePoint) -> {
         ClickEvent click = style.getClickEvent();
         if (!answers(click)) {
            return true;
         } else {
            ((StringBuilder)texts.computeIfAbsent(click, key -> new StringBuilder())).appendCodePoint(codePoint);
            if (!colours.containsKey(click) && Character.isLetterOrDigit(codePoint)) {
               TextColor colour = style.getColor();
               colours.put(click, colour == null ? -1 : colour.getValue());
            }

            return true;
         }
      });
      List<Option> out = new ArrayList(texts.size());

      for (Map$Entry<ClickEvent, StringBuilder> entry : texts.entrySet()) {
         out.add(new Option(entry.getKey(), entry.getValue().toString().trim(), (Integer)colours.getOrDefault(entry.getKey(), -1)));
      }

      return out;
   }

   private static boolean answers(ClickEvent click) {
      return click instanceof RunCommand run ? !stripSlash(run.command()).isBlank() : click instanceof Custom;
   }

   private static String stripSlash(String command) {
      return command.startsWith("/") ? command.substring(1) : command;
   }

   private static String clicks(Component component) {
      Set<String> found = new LinkedHashSet();
      StringDecomposer.iterateFormatted(component, Style.EMPTY, (index, style, codePoint) -> {
         if (style.getClickEvent() != null) {
            found.add(style.getClickEvent().toString());
         }

         return true;
      });
      return found.isEmpty() ? "none" : String.join(" | ", found);
   }

   static Option choose(List<Option> options) {
      if (options.isEmpty()) {
         return null;
      } else if (options.size() == 1) {
         return (Option)options.getFirst();
      } else {
         Option known = known(options);
         if (known != null) {
            return known;
         } else {
            for (Option option : options) {
               if (is(option, ChatFormatting.GREEN) || is(option, ChatFormatting.DARK_GREEN)) {
                  return option;
               }
            }

            for (Option optionx : options) {
               if (!is(optionx, ChatFormatting.RED) && !is(optionx, ChatFormatting.DARK_RED)) {
                  return optionx;
               }
            }

            return (Option)options.getFirst();
         }
      }
   }

   static Option known(List<Option> options) {
      for (AutoDialogueModule.Answer answer : ANSWERS) {
         Option hit = null;

         for (Option option : options) {
            if (answer.matches(norm(option.text()))) {
               hit = option;
            }
         }

         if (hit != null && answer.with().stream().allMatch(other -> options.stream().anyMatch(o -> norm(o.text()).equals(norm(other))))) {
            return hit;
         }
      }

      return null;
   }

   static boolean isGemGame(List<Option> options) {
      return options.size() > 1 && options.stream().allMatch(o -> bare(o).length() == 1 && "❤⸕✧☘✎❈".indexOf(bare(o).charAt(0)) >= 0);
   }

   static String norm(String text) {
      return text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9%]+", " ").trim();
   }

   static String bare(Option option) {
      String text = option.text().replaceAll("[\\u2460-\\u2473]", "").replaceAll("\\s+", " ").trim();
      if (text.startsWith("[")) {
         text = text.substring(1);
      }

      if (text.endsWith("]")) {
         text = text.substring(0, text.length() - 1);
      }

      return text.trim();
   }

   private static boolean is(Option option, ChatFormatting formatting) {
      Integer value = formatting.getColor();
      return value != null && option.colour() == value;
   }

   record Answer(List<String> words, List<String> with) {
      static AutoDialogueModule.Answer has(String... words) {
         return new AutoDialogueModule.Answer(List.of(words), List.of());
      }

      static AutoDialogueModule.Answer is(String text, String... with) {
         return new AutoDialogueModule.Answer(List.of(text), List.of(with));
      }

      boolean matches(String option) {
         if (!this.with.isEmpty()) {
            return option.equals(AutoDialogueModule.norm((String)this.words.getFirst()));
         } else {
            String padded = " " + option + " ";
            return this.words.stream().allMatch(word -> padded.contains(" " + AutoDialogueModule.norm(word) + " "));
         }
      }
   }
}
