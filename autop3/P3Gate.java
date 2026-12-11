package com.notmeower.client.autop3;

import com.notmeower.client.impl.dungeon.terminal.TerminalType;
import com.notmeower.client.impl.utils.ServerClock;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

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
public record P3Gate(P3Gate.Kind kind, String phrase) {
   private static final Pattern LEGACY = Pattern.compile("(?i)§[0-9A-FK-OR]");
   private static final int MAX_LINES = 64;
   private static List<String> heardNow = new ArrayList();
   private static List<String> heardBefore = new ArrayList();
   private static boolean attackDown;
   private static boolean pressedNow;
   private static boolean clicked;
   private static boolean useDown;
   private static boolean usedNow;
   private static boolean used;
   private static boolean terminalNow;
   private static boolean terminalSeen;
   private static int terminalGone;
   private static boolean endedNow;
   private static boolean terminalEnded;
   private static int lastVelocities;
   private static boolean kickedNow;
   private static boolean kicked;
   private static long nextDeathTick = -1L;
   private static boolean deathTick;
   private static long deathTickServerTick = -1L;

   public P3Gate(P3Gate.Kind kind, String phrase) {
      phrase = phrase == null ? "" : phrase;
      this.kind = kind;
      this.phrase = phrase;
   }

   public static P3Gate of(P3Gate.Kind kind) {
      return new P3Gate(kind, "");
   }

   public boolean open(LocalPlayer player) {
      return switch (this.kind) {
         case CLICK -> clicked;
         case USE -> used;
         case ANY_CLICK -> clicked || used;
         case TERM -> terminalNow;
         case GROUND -> player.onGround();
         case MSG -> heard(this.phrase);
         case DEATH_TICK -> deathTick;
         case TERM_END -> terminalEnded;
         case VELOCITY -> kicked;
      };
   }

   public String describe() {
      return switch (this.kind) {
         case CLICK -> "click";
         case USE -> "rclick";
         case ANY_CLICK -> "anyclick";
         case TERM -> "termstart";
         case GROUND -> "onground";
         case MSG -> "msg \"" + this.phrase + "\"";
         case DEATH_TICK -> "deathtick";
         case TERM_END -> "termend";
         case VELOCITY -> "velo";
      };
   }

   public String asked() {
      return switch (this.kind) {
         case CLICK -> "left click";
         case USE -> "right click";
         case ANY_CLICK -> "click either mouse button";
         case TERM -> "open a terminal";
         case GROUND -> "land";
         case MSG -> "wait for chat to say \"" + this.phrase + "\"";
         case DEATH_TICK -> "wait for Goldor's next death tick (does not run during Maxor)";
         case TERM_END -> "finish a terminal";
         case VELOCITY -> "get knocked back (a lava bounce, an explosion, a hit)";
      };
   }

   public static P3Gate.Kind kindOf(String word) {
      String var1 = word.toLowerCase(Locale.ROOT);

      return switch (var1) {
         case "click", "leftclick", "lclick", "attack" -> P3Gate.Kind.CLICK;
         case "rclick", "rightclick", "use", "useitem" -> P3Gate.Kind.USE;
         case "anyclick", "eitherclick", "clickany" -> P3Gate.Kind.ANY_CLICK;
         case "termstart", "termopen", "term", "terminal" -> P3Gate.Kind.TERM;
         case "termend", "termclose", "termclosed", "termdone" -> P3Gate.Kind.TERM_END;
         case "onground", "ground", "landed" -> P3Gate.Kind.GROUND;
         case "msg", "message" -> P3Gate.Kind.MSG;
         case "deathtick", "death" -> P3Gate.Kind.DEATH_TICK;
         case "velo", "velocity", "kb", "knockback", "bounce" -> P3Gate.Kind.VELOCITY;
         default -> null;
      };
   }

   public static void onTick() {
      Minecraft minecraft = Minecraft.getInstance();
      long serverTick = ServerClock.ticks();
      deathTick = nextDeathTick >= 0L && serverTick >= nextDeathTick && !ServerClock.stalled();
      if (deathTick) {
         deathTickServerTick = serverTick;
         nextDeathTick = nextDeathTick + 60L * (1L + (serverTick - nextDeathTick) / 60L);
      }

      int kicks = P3Freeze.velocities();
      boolean kickNow = kicks != lastVelocities;
      lastVelocities = kicks;
      kicked = kickNow || kickedNow;
      kickedNow = kickNow;
      boolean down = minecraft.options != null && minecraft.options.keyAttack.isDown();
      boolean pressed = down && !attackDown;
      attackDown = down;
      clicked = pressed || pressedNow;
      pressedNow = pressed;
      boolean useNow = minecraft.options != null && minecraft.options.keyUse.isDown();
      boolean usePressed = useNow && !useDown;
      useDown = useNow;
      used = usePressed || usedNow;
      usedNow = usePressed;
      boolean open = terminalOpen();
      boolean ended = false;
      if (open) {
         terminalSeen = true;
         terminalGone = 0;
      } else if (terminalSeen && terminalGone < 2 && ++terminalGone == 2) {
         ended = true;
      }

      terminalNow = open;
      terminalEnded = ended || endedNow;
      endedNow = ended;
      List<String> spent = heardBefore;
      heardBefore = heardNow;
      heardNow = spent;
      heardNow.clear();
   }

   public static void onChat(String raw) {
      if (raw != null) {
         String plain = LEGACY.matcher(raw).replaceAll("");
         if (plain.equals("[BOSS] Goldor: Who dares trespass into my domain?")) {
            nextDeathTick = ServerClock.ticks() + 60L;
         } else if (plain.equals("The Core entrance is opening!")) {
            nextDeathTick = -1L;
         }

         if (heardNow.size() < 64) {
            heardNow.add(plain.toLowerCase(Locale.ROOT));
         }
      }
   }

   public static void reset() {
      heardNow.clear();
      heardBefore.clear();
      attackDown = false;
      pressedNow = false;
      clicked = false;
      useDown = false;
      usedNow = false;
      used = false;
      terminalNow = false;
      terminalSeen = false;
      terminalGone = 0;
      endedNow = false;
      terminalEnded = false;
      deathTick = false;
      deathTickServerTick = -1L;
      kicked = false;
      kickedNow = false;
      lastVelocities = P3Freeze.velocities();
   }

   public static long deathTickServerTick() {
      return deathTickServerTick;
   }

   public static void resetWorld() {
      reset();
      nextDeathTick = -1L;
   }

   private static boolean heard(String phrase) {
      if (phrase.isEmpty()) {
         return false;
      } else {
         String want = phrase.toLowerCase(Locale.ROOT);

         for (String line : heardNow) {
            if (line.contains(want)) {
               return true;
            }
         }

         for (String linex : heardBefore) {
            if (linex.contains(want)) {
               return true;
            }
         }

         return false;
      }
   }

   private static boolean terminalOpen() {
      return TerminalType.onScreen() != null;
   }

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
   public static enum Kind {
      CLICK,
      USE,
      ANY_CLICK,
      TERM,
      GROUND,
      MSG,
      DEATH_TICK,
      TERM_END,
      VELOCITY;

      public boolean terminal() {
         return this == TERM || this == TERM_END;
      }

      public boolean event() {
         return this == CLICK || this == USE || this == ANY_CLICK || this == MSG || this == DEATH_TICK || this == TERM_END || this == VELOCITY;
      }
   }
}
