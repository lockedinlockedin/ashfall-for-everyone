package com.notmeower.client.command;

import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Collection;
import java.util.List;

public final class BlockCoordinateArgument implements ArgumentType<String> {
   public static final BlockCoordinateArgument INSTANCE = new BlockCoordinateArgument();
   private static final SimpleCommandExceptionType NOT_A_COORDINATE = new SimpleCommandExceptionType(new LiteralMessage("Expected a whole number or ~"));
   private static final List<String> EXAMPLES = List.of("0", "-12", "~", "~5");

   private BlockCoordinateArgument() {
   }

   public String parse(StringReader reader) throws CommandSyntaxException {
      int start = reader.getCursor();
      String token = reader.readUnquotedString();
      if (!valid(token)) {
         reader.setCursor(start);
         throw NOT_A_COORDINATE.createWithContext(reader);
      } else {
         return token;
      }
   }

   static boolean valid(String token) {
      String number = token.startsWith("~") ? token.substring(1) : token;
      if (number.isEmpty()) {
         return token.equals("~");
      } else {
         try {
            Integer.parseInt(number);
            return true;
         } catch (NumberFormatException var3) {
            return false;
         }
      }
   }

   public Collection<String> getExamples() {
      return EXAMPLES;
   }
}
