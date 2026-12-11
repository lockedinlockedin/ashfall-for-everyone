package com.notmeower.client.impl.modules.dungeons.leaps;

import com.notmeower.client.impl.dungeon.api.DungeonTeam$DungeonClass;
import com.notmeower.client.impl.modules.dungeons.leaps.LeapTarget.Named;
import com.notmeower.client.impl.modules.dungeons.leaps.LeapTarget.Player;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;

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
public interface LeapTarget {
   boolean matches(String var1);

   default void clicked(String playerName) {
   }

   String describe();

   default String who() {
      return this.describe();
   }

   static String className(DungeonTeam$DungeonClass clazz) {
      String name = clazz.name();
      return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
   }

   static LeapTarget named(String wanted) {
      return new Named(wanted.trim());
   }

   static LeapTarget player(String name) {
      return new Player(name.trim());
   }
}
