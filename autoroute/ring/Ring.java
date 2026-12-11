package com.notmeower.client.autoroute.ring;

import com.notmeower.client.autoroute.api.Step;
import com.notmeower.client.autoroute.route.RouteFrames;
import com.notmeower.client.impl.dungeon.rooms.Room;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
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
public record Ring(String room, BlockPos pos, Step action, boolean start) {
   public Ring(String room, BlockPos pos, Step action, boolean start) {
      if (pos == null) {
         throw new IllegalArgumentException("a ring needs a block");
      } else if (action == null) {
         throw new IllegalArgumentException("a ring at " + pos.toShortString() + " has no action");
      } else {
         this.room = room;
         this.pos = pos;
         this.action = action;
         this.start = start;
      }
   }

   public Ring(String room, BlockPos pos, Step action) {
      this(room, pos, action, false);
   }

   public boolean roomRelative() {
      return this.room != null;
   }

   public PlacedRing place(Room here) {
      if (!this.roomRelative()) {
         return new PlacedRing(this.pos, this.action, this);
      } else {
         return here != null && here.located() && here.data().name().equals(this.room)
            ? new PlacedRing(here.toWorld(this.pos), RouteFrames.toWorld(this.action, here), this)
            : null;
      }
   }
}
