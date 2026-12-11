package com.notmeower.client.impl.social;

public record PartyMember(String ign, String display, String clazz, int level, boolean host) {
   public boolean hasClass() {
      return this.clazz != null && !this.clazz.isEmpty() && !"none".equals(this.clazz);
   }

   public boolean hasLevel() {
      return this.level > 0;
   }

   public String detail() {
      if (this.hasClass() && this.hasLevel()) {
         return this.clazz + " · Lv " + this.level;
      } else if (this.hasClass()) {
         return this.clazz;
      } else {
         return this.hasLevel() ? "Lv " + this.level : "";
      }
   }
}
