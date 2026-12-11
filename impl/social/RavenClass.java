package com.notmeower.client.impl.social;

public enum RavenClass {
   ANY("none", "Any"),
   KNIGHT("Knight", "Knight"),
   HUNTSMAN("Huntsman", "Huntsman"),
   ASSASSIN("Assassin", "Assassin"),
   WARRIOR("Warrior", "Warrior"),
   MAGE("Mage", "Mage"),
   BERSERKER("Berserker", "Berserker"),
   HEALER("Healer", "Healer"),
   ARCHER("Archer", "Archer"),
   TANK("Tank", "Tank");

   private final String wire;
   private final String display;

   private RavenClass(String wire, String display) {
      this.wire = wire;
      this.display = display;
   }

   public String wire() {
      return this.wire;
   }

   public String display() {
      return this.display;
   }

   public boolean isSet() {
      return this != ANY;
   }

   public String toString() {
      return this.display;
   }

   public static RavenClass fromWire(String s) {
      for (RavenClass c : values()) {
         if (c.wire.equalsIgnoreCase(s)) {
            return c;
         }
      }

      return ANY;
   }

   public static RavenClass fromDisplay(String s) {
      for (RavenClass c : values()) {
         if (c.display.equalsIgnoreCase(s)) {
            return c;
         }
      }

      return ANY;
   }

   public static String[] displays() {
      RavenClass[] values = values();
      String[] out = new String[values.length];

      for (int i = 0; i < values.length; i++) {
         out[i] = values[i].display;
      }

      return out;
   }
}
