package com.notmeower.client.impl.social;

import java.util.UUID;

public record RavenUser(UUID uuid, String name, String customName) {
   public boolean hasCustomName() {
      return this.customName != null && !this.customName.isBlank();
   }

   public boolean hasRealName() {
      return this.name != null && !this.name.isEmpty();
   }

   public String display() {
      if (this.hasCustomName()) {
         return RavenNames.strip(this.customName);
      } else {
         return this.hasRealName() ? this.name : "AshFall User";
      }
   }
}
