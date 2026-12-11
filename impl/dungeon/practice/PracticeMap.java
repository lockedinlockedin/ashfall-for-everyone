package com.notmeower.client.impl.dungeon.practice;

import com.notmeower.client.impl.dungeon.api.DungeonLayout;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$State;
import com.notmeower.client.impl.dungeon.practice.PracticeSession.Placed;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.rooms.RoomType;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.HashMap;
import java.util.Map;
import java.util.Map$Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;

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
public final class PracticeMap {
   private final PracticeSession session;
   private final Map<Placed, DungeonLayout$State> painted = new HashMap();

   PracticeMap(PracticeSession session) {
      this.session = session;
   }

   public static boolean live() {
      return PracticeHooks.practiceOnClient();
   }

   void tick() {
      for (ServerPlayer player : this.session.server.getPlayerList().getPlayers()) {
         Placed here = this.session.roomAt(player.blockPosition());
         if (here != null && here.room() != null) {
            this.paint(here, DungeonLayout$State.DISCOVERED);
            RoomType type = here.room().data().type();
            if (byMobs(type) && !this.session.mobs.anyIn(here.name())) {
               this.paint(here, DungeonLayout$State.CLEARED);
            } else if (type == RoomType.TRAP && this.allSecrets(here) && !this.session.mobs.anyIn(here.name())) {
               this.paint(here, DungeonLayout$State.CLEARED);
            }
         }
      }

      if (this.session.server.getTickCount() % 10 == 0) {
         for (Map$Entry<Placed, DungeonLayout$State> room : Map.copyOf(this.painted).entrySet()) {
            if (room.getValue() == DungeonLayout$State.CLEARED && this.allSecrets(room.getKey())) {
               this.paint(room.getKey(), DungeonLayout$State.COMPLETED);
            }
         }
      }
   }

   void lastMobDied(String name) {
      for (Placed room : this.session.rooms) {
         if (room.room() != null && room.name().equals(name) && byMobs(room.room().data().type())) {
            this.paint(room, DungeonLayout$State.DISCOVERED);
            this.paint(room, DungeonLayout$State.CLEARED);
         }
      }
   }

   void puzzle(Placed room, boolean solved) {
      if (room != null && room.room() != null) {
         this.paint(room, solved ? DungeonLayout$State.CLEARED : DungeonLayout$State.FAILED);
      }
   }

   private static boolean byMobs(RoomType type) {
      return type == RoomType.NORMAL || type == RoomType.RARE || type == RoomType.CHAMPION;
   }

   private boolean allSecrets(Placed room) {
      int total = room.room() == null ? 0 : room.room().data().secrets();
      return total > 0 && this.session.secrets.found(room) >= total;
   }

   private void paint(Placed room, DungeonLayout$State state) {
      DungeonLayout$State was = (DungeonLayout$State)this.painted.get(room);
      boolean fails = state == DungeonLayout$State.FAILED && room.room().data().type() == RoomType.PUZZLE;
      if (was != state && (was == null || fails || state.ordinal() >= was.ordinal())) {
         this.painted.put(room, state);
         Room target = room.room();
         Minecraft.getInstance().execute(() -> DungeonLayout.paint(target, state));
      }
   }
}
