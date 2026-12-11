package com.notmeower.client.gui;

import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.modules.ModuleManager;
import com.notmeower.client.autop3.P3Action;
import com.notmeower.client.autop3.P3Action$Align;
import com.notmeower.client.autop3.P3Action$Blink;
import com.notmeower.client.autop3.P3Action$Block;
import com.notmeower.client.autop3.P3Action$Bonzo;
import com.notmeower.client.autop3.P3Action$Boom;
import com.notmeower.client.autop3.P3Action$Command;
import com.notmeower.client.autop3.P3Action$Edge;
import com.notmeower.client.autop3.P3Action$Freeze;
import com.notmeower.client.autop3.P3Action$Jump;
import com.notmeower.client.autop3.P3Action$Key;
import com.notmeower.client.autop3.P3Action$Leap;
import com.notmeower.client.autop3.P3Action$Look;
import com.notmeower.client.autop3.P3Action$Say;
import com.notmeower.client.autop3.P3Action$Stop;
import com.notmeower.client.autop3.P3Action$Stopwatch;
import com.notmeower.client.autop3.P3Action$Timer;
import com.notmeower.client.autop3.P3Action$Toggle;
import com.notmeower.client.autop3.P3Action$Walk;
import com.notmeower.client.autop3.P3Blink;
import com.notmeower.client.autop3.P3Gate;
import com.notmeower.client.autop3.P3Gate$Kind;
import com.notmeower.client.autop3.P3Ring;
import com.notmeower.client.gui.P3EditOverlay.1;
import com.notmeower.client.gui.ashfall.AshTheme;
import com.notmeower.client.gui.ashfall.GuiLayout;
import com.notmeower.client.gui.ashfall.GuiPaint;
import com.notmeower.client.impl.modules.dungeons.AutoP3Module;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(types = {ObfuscationTypes.DEBUG_STRIPPING, ObfuscationTypes.METHOD_INLINER})
public final class P3EditOverlay {
   private static final float PANEL_W = 420.0F;
   private static final float PAD = 18.0F;
   private static final float FIELD_H = 30.0F;
   private static final float ROW_GAP = 14.0F;
   private static final float LABEL_H = 16.0F;
   private static final float BLUR_SIGMA = 5.0F;
   private static final String[] SWITCHABLE = new String[]{
      "walk", "stop", "freeze", "jump", "edge", "align", "look", "boom", "bonzo", "keybind", "timer", "stopwatch", "toggle", "leap"
   };
   private static final String UNTIL_NONE = "none";
   private static final P3Gate$Kind[] GATE_KINDS = new P3Gate$Kind[]{
      P3Gate$Kind.CLICK,
      P3Gate$Kind.USE,
      P3Gate$Kind.ANY_CLICK,
      P3Gate$Kind.TERM,
      P3Gate$Kind.TERM_END,
      P3Gate$Kind.GROUND,
      P3Gate$Kind.DEATH_TICK,
      P3Gate$Kind.VELOCITY,
      P3Gate$Kind.MSG
   };
   private static boolean open;
   private static AutoP3Module module;
   private static P3Ring ring;
   private static AshTheme theme = AshTheme.ASH;
   private static final StringBuilder[] text = new StringBuilder[P3EditOverlay.Field.values().length];
   private static P3EditOverlay.Field focused;
   private static int caret;
   private static P3EditOverlay.Field invalid;
   private static P3EditOverlay.Menu menu = P3EditOverlay.Menu.NONE;
   private static final List<String> menuOptions = new ArrayList();
   private static final float[][] fieldRect = new float[P3EditOverlay.Field.values().length][4];
   private static final float[] gatesRect = new float[4];
   private static final float[] untilRect = new float[4];
   private static final float[] typeRect = new float[4];
   private static final float[] menuRect = new float[4];
   private static float menuRowH;
   private static final float[] panelRect = new float[4];
   private static final boolean[] swallowed = new boolean[8];

   private P3EditOverlay() {
   }

   public static boolean isOpen() {
      return open;
   }

   public static P3Ring editing() {
      return open ? ring : null;
   }

   public static void open(AutoP3Module owner, P3Ring target) {
      module = owner;
      ring = target;
      load();
      focused = null;
      invalid = null;
      menu = P3EditOverlay.Menu.NONE;
      if (!open) {
         open = true;
         Minecraft.getInstance().mouseHandler.releaseMouse();
      }

      SkijaRenderer.wake();
   }

   public static void close(boolean grabMouse) {
      if (open) {
         blur();
         open = false;
         ring = null;
         module = null;
         menu = P3EditOverlay.Menu.NONE;
         focused = null;
         Arrays.fill(swallowed, false);
         if (grabMouse) {
            Minecraft.getInstance().mouseHandler.grabMouse();
         }
      }
   }

   public static void screenClosed() {
      if (open) {
         Minecraft.getInstance().mouseHandler.releaseMouse();
      }
   }

   public static void ringRemoved(P3Ring removed) {
      if (open && ring == removed) {
         open = false;
         ring = null;
         module = null;
         menu = P3EditOverlay.Menu.NONE;
         focused = null;
         Minecraft.getInstance().mouseHandler.grabMouse();
      }
   }

   private static void load() {
      Vec3 centre = ring.centre();
      set(P3EditOverlay.Field.X, String.format(Locale.ROOT, "%.2f", centre.x));
      set(P3EditOverlay.Field.Y, String.format(Locale.ROOT, "%.2f", centre.y));
      set(P3EditOverlay.Field.Z, String.format(Locale.ROOT, "%.2f", centre.z));
      float[] heading = heading(ring.action());
      set(P3EditOverlay.Field.YAW, heading == null ? "" : String.format(Locale.ROOT, "%.1f", heading[0]));
      set(P3EditOverlay.Field.PITCH, heading == null ? "" : String.format(Locale.ROOT, "%.1f", heading[1]));
      P3Gate message = ring.gate(P3Gate$Kind.MSG);
      set(P3EditOverlay.Field.PHRASE, message == null ? "" : message.phrase());
      set(P3EditOverlay.Field.RADIUS, String.format(Locale.ROOT, "%.2f", ring.radius()));
      set(P3EditOverlay.Field.HEIGHT, String.format(Locale.ROOT, "%.2f", ring.height()));
      set(P3EditOverlay.Field.HOLD, holds() ? String.valueOf(holdTicks()) : "");
      P3Gate until = until();
      set(P3EditOverlay.Field.UNTIL_PHRASE, until != null && until.kind() == P3Gate$Kind.MSG ? until.phrase() : "");
      set(P3EditOverlay.Field.DETAIL, detailValue());
   }

   private static String detailLabel() {
      if (ring == null) {
         return null;
      } else {
         return switch (ring.action()) {
            case P3Action$Key ignored -> "Key, then tap or hold";
            case P3Action$Timer ignoredx -> "Precharge cap (ticks)";
            case P3Action$Stopwatch ignoredxx -> "Phase (start, stop or stop proper)";
            case P3Action$Align ignoredxxx -> "Mode (instant or normal)";
            case P3Action$Toggle ignoredxxxx -> "Module [on|off]";
            case P3Action$Leap ignoredxxxxx -> "Leap to";
            case P3Action$Say ignoredxxxxxx -> "Line to send";
            case P3Action$Command ignoredxxxxxxx -> "Line to run";
            case P3Action$Block ignoredxxxxxxxx -> "Place against: x y z, face, block";
            default -> null;
         };
      }
   }

   private static String detailValue() {
      if (ring == null) {
         return "";
      } else {
         return switch (ring.action()) {
            case P3Action$Key key -> key.key() + (key.hold() ? " hold" : " tap");
            case P3Action$Timer timer -> String.valueOf(timer.cap());
            case P3Action$Stopwatch stopwatch -> stopwatch.start() ? "start" : (stopwatch.proper() ? "stop proper" : "stop");
            case P3Action$Align align -> align.instant() ? "instant" : "normal";
            case P3Action$Toggle toggle -> toggle.module() + (toggle.on() ? " on" : " off");
            case P3Action$Leap leap -> leap.target();
            case P3Action$Say say -> say.text();
            case P3Action$Command command -> command.line();
            case P3Action$Block block -> block.against().getX()
               + " "
               + block.against().getY()
               + " "
               + block.against().getZ()
               + " "
               + block.face().getName()
               + " "
               + block.item();
            default -> "";
         };
      }
   }

   private static P3Action detailOf(String typed) {
      String text = typed.trim();

      return (P3Action)(switch (ring.action()) {
         case P3Action$Key key -> {
            String[] words = text.split("\\s+");
            if (words.length != 0 && !words[0].isEmpty()) {
               boolean hold = words.length > 1 ? words[1].equalsIgnoreCase("hold") : key.hold();
               yield new P3Action$Key(words[0], hold);
            } else {
               yield null;
            }
         }
         case P3Action$Timer ignored -> {
            Double cap = number(text);
            yield cap != null && !(cap < 0.0) ? new P3Action$Timer(cap.intValue()) : null;
         }
         case P3Action$Stopwatch ignoredx -> text.equalsIgnoreCase("start")
            ? new P3Action$Stopwatch(true)
            : (
               text.equalsIgnoreCase("stop")
                  ? new P3Action$Stopwatch(false)
                  : (text.trim().replaceAll("\\s+", " ").equalsIgnoreCase("stop proper") ? new P3Action$Stopwatch(false, true) : null)
            );
         case P3Action$Align ignoredxx -> text.equalsIgnoreCase("instant")
            ? new P3Action$Align(true)
            : (!text.isEmpty() && !text.equalsIgnoreCase("normal") ? null : new P3Action$Align(false));
         case P3Action$Toggle ignoredxxx -> {
            boolean on = !text.toLowerCase(Locale.ROOT).endsWith(" off");
            String name = text.replaceFirst("(?i)\\s+(on|off)$", "");
            Module module = ModuleManager.byName(name);
            yield module == null ? null : new P3Action$Toggle(module.name(), on);
         }
         case P3Action$Leap ignoredxxxx -> text.isEmpty() ? null : new P3Action$Leap(text);
         case P3Action$Say ignoredxxxxx -> text.isEmpty() ? null : new P3Action$Say(text);
         case P3Action$Command ignoredxxxxxx -> text.isEmpty() ? null : new P3Action$Command(text);
         case P3Action$Block block -> blockOf(text, block);
         default -> null;
      });
   }

   private static P3Action blockOf(String text, P3Action$Block old) {
      String[] words = text.split("\\s+", 5);
      if (words.length < 4) {
         return null;
      } else {
         try {
            BlockPos against = new BlockPos(Integer.parseInt(words[0]), Integer.parseInt(words[1]), Integer.parseInt(words[2]));
            Direction face = Direction.byName(words[3].toLowerCase(Locale.ROOT));
            return face == null ? null : new P3Action$Block(against, face, words.length > 4 ? words[4] : old.item());
         } catch (NumberFormatException var5) {
            return null;
         }
      }
   }

   private static boolean holds() {
      return ring != null && (ring.action() instanceof P3Action$Freeze || ring.action() instanceof P3Action$Stop stop && !stop.release());
   }

   private static P3Gate until() {
      return ring != null && ring.action() instanceof P3Action$Freeze freeze ? freeze.until() : null;
   }

   private static int holdTicks() {
      return ring != null && ring.action() instanceof P3Action$Freeze freeze ? freeze.ticks() : 0;
   }

   private static boolean hasUntilPhrase() {
      P3Gate until = until();
      return until != null && until.kind() == P3Gate$Kind.MSG;
   }

   private static P3Action holdOf(int ticks, P3Gate until) {
      return (P3Action)(ticks <= 0 && until == null ? new P3Action$Stop() : new P3Action$Freeze(ticks, until));
   }

   private static void set(P3EditOverlay.Field field, String value) {
      text[field.ordinal()].setLength(0);
      text[field.ordinal()].append(value);
   }

   private static String get(P3EditOverlay.Field field) {
      return text[field.ordinal()].toString();
   }

   private static float[] heading(P3Action action) {
      return switch (action) {
         case P3Action$Walk walk -> new float[]{walk.yaw(), walk.pitch()};
         case P3Action$Look look -> new float[]{look.yaw(), look.pitch()};
         case P3Action$Boom boom -> new float[]{boom.yaw(), boom.pitch()};
         case P3Action$Bonzo bonzo -> new float[]{bonzo.yaw(), bonzo.pitch()};
         default -> null;
      };
   }

   private static boolean hasHeading() {
      return heading(ring.action()) != null;
   }

   private static boolean hasPhrase() {
      return ring.gate(P3Gate$Kind.MSG) != null;
   }

   private static boolean commit() {
      if (focused != null && ring != null && module != null) {
         P3EditOverlay.Field field = focused;
         String typed = get(field).trim();
         switch (field) {
            case X:
            case Y:
            case Z:
               Double value = number(typed);
               if (value == null) {
                  invalid = field;
                  return false;
               }

               Vec3 centre = ring.centre();

               Vec3 moved = switch (field) {
                  case X -> new Vec3(value, centre.y, centre.z);
                  case Y -> new Vec3(centre.x, value, centre.z);
                  default -> new Vec3(centre.x, centre.y, value);
               };
               if (!moved.equals(centre)) {
                  edit(() -> ring.centre(moved));
               }
               break;
            case YAW:
            case PITCH:
               float[] heading = heading(ring.action());
               if (heading == null) {
                  return true;
               }

               Double valuex = number(typed);
               if (valuex == null) {
                  invalid = field;
                  return false;
               }

               float yaw = field == P3EditOverlay.Field.YAW ? Mth.wrapDegrees(valuex.floatValue()) : heading[0];
               float pitch = field == P3EditOverlay.Field.PITCH ? Mth.clamp(valuex.floatValue(), -90.0F, 90.0F) : heading[1];
               if (yaw != heading[0] || pitch != heading[1]) {
                  edit(() -> ring.action(withHeading(ring.action(), yaw, pitch)));
               }
               break;
            case RADIUS:
            case HEIGHT:
               Double valuexx = number(typed);
               if (valuexx == null || valuexx <= 0.0) {
                  invalid = field;
                  return false;
               }

               double size = valuexx;
               if (field == P3EditOverlay.Field.RADIUS) {
                  if (size != ring.radius()) {
                     edit(() -> ring.radius(size));
                  }
               } else if (size != ring.height()) {
                  edit(() -> ring.height(size));
               }
               break;
            case HOLD:
               if (!holds()) {
                  return true;
               }

               Double valuexxx = number(typed.isEmpty() ? "0" : typed);
               if (valuexxx == null || valuexxx < 0.0 || valuexxx > 1200.0) {
                  invalid = field;
                  return false;
               }

               int ticks = valuexxx.intValue();
               if (ticks != holdTicks()) {
                  P3Gate untilx = until();
                  edit(() -> ring.action(holdOf(ticks, until)));
               }
               break;
            case PHRASE:
               P3Gate message = ring.gate(P3Gate$Kind.MSG);
               if (message != null && !message.phrase().equals(typed)) {
                  edit(() -> ring.gate(new P3Gate(P3Gate$Kind.MSG, typed)));
               }
               break;
            case UNTIL_PHRASE:
               P3Gate until = until();
               if (until != null && until.kind() == P3Gate$Kind.MSG && !until.phrase().equals(typed)) {
                  int ticks = holdTicks();
                  edit(() -> ring.action(holdOf(ticks, new P3Gate(P3Gate$Kind.MSG, typed))));
               }
               break;
            case DETAIL:
               if (detailLabel() == null) {
                  return true;
               }

               P3Action next = detailOf(typed);
               if (next == null) {
                  invalid = field;
                  return false;
               }

               if (!next.equals(ring.action())) {
                  edit(() -> ring.action(next));
               }
         }

         invalid = null;
         load();
         return true;
      } else {
         return true;
      }
   }

   private static void blur() {
      if (!commit()) {
         load();
         invalid = null;
      }

      focused = null;
   }

   private static Double number(String typed) {
      if (typed.isEmpty()) {
         return null;
      } else {
         try {
            double value = Double.parseDouble(typed);
            return Double.isFinite(value) ? value : null;
         } catch (NumberFormatException var3) {
            return null;
         }
      }
   }

   private static void edit(Runnable change) {
      module.book().snapshot();
      change.run();
      ring.rearm();
      module.save();
   }

   private static P3Action withHeading(P3Action action, float yaw, float pitch) {
      return (P3Action)(switch (action) {
         case P3Action$Walk walk -> new P3Action$Walk(yaw, pitch, walk.rotationFix(), walk.strafe());
         case P3Action$Look look -> new P3Action$Look(yaw, pitch, look.server());
         case P3Action$Boom ignored -> new P3Action$Boom(yaw, pitch);
         case P3Action$Bonzo bonzo -> new P3Action$Bonzo(yaw, pitch, bonzo.fix());
         default -> action;
      });
   }

   private static List<String> ringWords(P3Action action) {
      return switch (action) {
         case P3Action$Walk ignored -> List.of("45s", "n45", "rf", "nrf");
         case P3Action$Bonzo ignoredx -> List.of("bf", "nbf");
         case P3Action$Align ignoredxx -> List.of("instant");
         default -> List.of();
      };
   }

   private static boolean ringWordSet(P3Action action, String word) {
      return switch (action) {
         case P3Action$Walk walk -> {
            switch (word) {
               case "45s":
                  yield Boolean.TRUE.equals(walk.strafe());
               case "n45":
                  yield Boolean.FALSE.equals(walk.strafe());
               case "rf":
                  yield Boolean.TRUE.equals(walk.rotationFix());
               case "nrf":
                  yield Boolean.FALSE.equals(walk.rotationFix());
               default:
                  yield false;
            }
         }
         case P3Action$Bonzo bonzo -> "bf".equals(word) ? Boolean.TRUE.equals(bonzo.fix()) : "nbf".equals(word) && Boolean.FALSE.equals(bonzo.fix());
         case P3Action$Align align -> "instant".equals(word) && align.instant();
         default -> false;
      };
   }

   private static P3Action withRingWord(P3Action action, String word) {
      Boolean chosen = ringWordSet(action, word) ? null : word.equals("45s") || word.equals("rf") || word.equals("bf");

      return (P3Action)(switch (action) {
         case P3Action$Walk walk -> !word.equals("45s") && !word.equals("n45")
            ? new P3Action$Walk(walk.yaw(), walk.pitch(), chosen, walk.strafe())
            : new P3Action$Walk(walk.yaw(), walk.pitch(), walk.rotationFix(), chosen);
         case P3Action$Bonzo bonzo -> new P3Action$Bonzo(bonzo.yaw(), bonzo.pitch(), chosen);
         case P3Action$Align align -> new P3Action$Align(!align.instant());
         default -> action;
      });
   }

   private static P3Action ofKind(String kind, P3Action old) {
      float[] heading = heading(old);
      float yaw;
      float pitch;
      if (heading != null) {
         yaw = heading[0];
         pitch = heading[1];
      } else {
         LocalPlayer player = Minecraft.getInstance().player;
         yaw = player == null ? 0.0F : Mth.wrapDegrees(player.getYRot());
         pitch = player == null ? 0.0F : Mth.clamp(player.getXRot(), -90.0F, 90.0F);
      }
      return (P3Action)(switch (kind) {
         case "walk" -> new P3Action$Walk(yaw, pitch);
         case "look" -> new P3Action$Look(yaw, pitch);
         case "boom" -> new P3Action$Boom(yaw, pitch);
         case "bonzo" -> new P3Action$Bonzo(yaw, pitch);
         case "stop" -> new P3Action$Stop();
         case "freeze" -> new P3Action$Freeze(20, null);
         case "keybind" -> new P3Action$Key("space", false);
         case "timer" -> new P3Action$Timer(40);
         case "stopwatch" -> new P3Action$Stopwatch(true);
         case "toggle" -> new P3Action$Toggle("Terminal Aura");
         case "leap" -> new P3Action$Leap("mage");
         case "jump" -> new P3Action$Jump();
         case "edge" -> new P3Action$Edge();
         case "align" -> new P3Action$Align();
         default -> old;
      });
   }

   public static boolean onButton(int button, int action) {
      Minecraft minecraft = Minecraft.getInstance();
      if (!open || minecraft.screen != null || button < 0 || button >= swallowed.length) {
         return false;
      } else if (action == 1) {
         swallowed[button] = true;
         if (minecraft.getWindow() != null && button == 0) {
            MouseHandler mouse = minecraft.mouseHandler;
            click(mouse.getScaledXPos(minecraft.getWindow()), mouse.getScaledYPos(minecraft.getWindow()));
            SkijaRenderer.wake();
         }

         return true;
      } else if (action == 0 && swallowed[button]) {
         swallowed[button] = false;
         return true;
      } else {
         return false;
      }
   }

   private static void click(double mouseX, double mouseY) {
      if (menu != P3EditOverlay.Menu.NONE) {
         if (inside(mouseX, mouseY, menuRect)) {
            int row = (int)((mouseY - menuRect[1]) / menuRowH);
            if (row >= 0 && row < menuOptions.size()) {
               choose((String)menuOptions.get(row));
            }
         }

         if (menu != P3EditOverlay.Menu.GATES || !inside(mouseX, mouseY, menuRect)) {
            menu = P3EditOverlay.Menu.NONE;
         }
      } else {
         for (P3EditOverlay.Field field : P3EditOverlay.Field.values()) {
            if (editable(field) && inside(mouseX, mouseY, fieldRect[field.ordinal()])) {
               if (focused != field) {
                  blur();
                  focused = field;
               }

               caret = get(field).length();
               return;
            }
         }

         blur();
         if (inside(mouseX, mouseY, gatesRect)) {
            openMenu(P3EditOverlay.Menu.GATES);
         } else if (holds() && inside(mouseX, mouseY, untilRect)) {
            openMenu(P3EditOverlay.Menu.UNTIL);
         } else if (inside(mouseX, mouseY, typeRect)) {
            openMenu(P3EditOverlay.Menu.TYPE);
         }
      }
   }

   private static boolean editable(P3EditOverlay.Field field) {
      return switch (field) {
         case YAW, PITCH -> hasHeading();
         default -> true;
         case HOLD -> holds();
         case PHRASE -> hasPhrase();
         case UNTIL_PHRASE -> hasUntilPhrase();
         case DETAIL -> detailLabel() != null;
      };
   }

   private static void openMenu(P3EditOverlay.Menu which) {
      menu = which;
      menuOptions.clear();
      if (which == P3EditOverlay.Menu.GATES) {
         for (P3Gate$Kind kind : GATE_KINDS) {
            menuOptions.add(gateWord(kind));
         }

         menuOptions.addAll(ringWords(ring.action()));
      } else if (which == P3EditOverlay.Menu.UNTIL) {
         menuOptions.add("none");

         for (P3Gate$Kind kind : GATE_KINDS) {
            menuOptions.add(gateWord(kind));
         }
      } else {
         String current = P3Ring.kindWord(ring.action());

         for (String kind : SWITCHABLE) {
            menuOptions.add(kind);
         }

         if (!menuOptions.contains(current)) {
            menuOptions.addFirst(current);
         }
      }
   }

   private static void choose(String option) {
      if (menu == P3EditOverlay.Menu.GATES && ringWords(ring.action()).contains(option)) {
         edit(() -> ring.action(withRingWord(ring.action(), option)));
         load();
      } else if (menu == P3EditOverlay.Menu.GATES) {
         P3Gate$Kind kind = gateKind(option);
         if (ring.gate(kind) != null) {
            edit(() -> ring.ungate(kind));
         } else {
            edit(() -> ring.gate(kind == P3Gate$Kind.MSG ? new P3Gate(kind, "") : P3Gate.of(kind)));
         }

         load();
         if (kind == P3Gate$Kind.MSG && ring.gate(kind) != null) {
            focused = P3EditOverlay.Field.PHRASE;
            caret = 0;
            menu = P3EditOverlay.Menu.NONE;
         }
      } else if (menu == P3EditOverlay.Menu.UNTIL) {
         int ticks = holdTicks();
         P3Gate$Kind kindx = "none".equals(option) ? null : gateKind(option);
         P3Gate until = kindx == null ? null : (kindx == P3Gate$Kind.MSG ? new P3Gate(kindx, untilPhraseTyped()) : P3Gate.of(kindx));
         edit(() -> ring.action(holdOf(ticks, until)));
         load();
         if (kindx == P3Gate$Kind.MSG) {
            focused = P3EditOverlay.Field.UNTIL_PHRASE;
            caret = get(P3EditOverlay.Field.UNTIL_PHRASE).length();
            menu = P3EditOverlay.Menu.NONE;
         }
      } else {
         String current = P3Ring.kindWord(ring.action());
         if (!option.equals(current)) {
            if (ring.action() instanceof P3Action$Blink) {
               if (P3Blink.isRecordingRing(ring)) {
                  P3Blink.stopRecording(true);
               }

               if (P3Blink.isArmedRing(ring)) {
                  P3Blink.cancelArmed();
               }
            }

            edit(() -> ring.action(ofKind(option, ring.action())));
            load();
         }
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static String gateWord(P3Gate$Kind kind) {
      return switch (1.$SwitchMap$com$notmeower$client$autop3$P3Gate$Kind[kind.ordinal()]) {
         case 1 -> "click";
         case 2 -> "rclick";
         case 3 -> "anyclick";
         case 4 -> "termstart";
         case 5 -> "termend";
         case 6 -> "onground";
         case 7 -> "deathtick";
         case 8 -> "velo";
         case 9 -> "msg";
         default -> throw new MatchException(null, null);
      };
   }

   private static String untilPhraseTyped() {
      return get(P3EditOverlay.Field.UNTIL_PHRASE);
   }

   private static P3Gate$Kind gateKind(String word) {
      for (P3Gate$Kind kind : GATE_KINDS) {
         if (gateWord(kind).equals(word)) {
            return kind;
         }
      }

      return P3Gate$Kind.CLICK;
   }

   public static boolean onKey(int key, int action, int modifiers) {
      if (!open || Minecraft.getInstance().screen != null) {
         return false;
      } else if (key == 256) {
         if (action == 1) {
            if (menu != P3EditOverlay.Menu.NONE) {
               menu = P3EditOverlay.Menu.NONE;
            } else if (focused != null) {
               blur();
            } else {
               close(true);
            }

            SkijaRenderer.wake();
         }

         return true;
      } else if (focused == null) {
         return false;
      } else if (action == 0) {
         return false;
      } else {
         StringBuilder value = text[focused.ordinal()];
         switch (key) {
            case 257:
            case 335:
               if (commit()) {
                  focused = null;
               }
               break;
            case 258:
               if (commit()) {
                  focused = next(focused, (modifiers & 1) != 0);
                  caret = get(focused).length();
               }
               break;
            case 259:
               if (caret > 0) {
                  value.deleteCharAt(caret - 1);
                  caret--;
                  invalid = null;
               }
               break;
            case 261:
               if (caret < value.length()) {
                  value.deleteCharAt(caret);
                  invalid = null;
               }
               break;
            case 262:
               caret = Math.min(value.length(), caret + 1);
               break;
            case 263:
               caret = Math.max(0, caret - 1);
               break;
            case 268:
               caret = 0;
               break;
            case 269:
               caret = value.length();
         }

         SkijaRenderer.wake();
         return true;
      }
   }

   private static P3EditOverlay.Field next(P3EditOverlay.Field from, boolean backwards) {
      P3EditOverlay.Field[] all = P3EditOverlay.Field.values();
      int at = from.ordinal();

      for (int step = 1; step <= all.length; step++) {
         P3EditOverlay.Field candidate = all[Math.floorMod(at + (backwards ? -step : step), all.length)];
         if (editable(candidate)) {
            return candidate;
         }
      }

      return from;
   }

   public static boolean onChar(int codepoint) {
      if (!open || focused == null || Minecraft.getInstance().screen != null) {
         return false;
      } else if (codepoint >= 32 && codepoint <= 65535) {
         char c = (char)codepoint;
         if (focused != P3EditOverlay.Field.PHRASE
            && focused != P3EditOverlay.Field.UNTIL_PHRASE
            && focused != P3EditOverlay.Field.DETAIL
            && !Character.isDigit(c)
            && c != '-'
            && c != '.') {
            return true;
         } else {
            StringBuilder value = text[focused.ordinal()];
            if (value.length()
               >= (focused != P3EditOverlay.Field.PHRASE && focused != P3EditOverlay.Field.UNTIL_PHRASE && focused != P3EditOverlay.Field.DETAIL ? 12 : 80)) {
               return true;
            } else {
               value.insert(caret, c);
               caret++;
               invalid = null;
               SkijaRenderer.wake();
               return true;
            }
         }
      } else {
         return true;
      }
   }

   public static void render(float width, float height) {
      if (open) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null && minecraft.getWindow() != null && ring != null && module != null) {
            if (module.book().numberOf(ring) == 0) {
               focused = null;
               close(true);
            } else {
               SkijaRenderer.keepLive("p3 edit");
               if (ClickGuiModule.I != null) {
                  theme = AshTheme.byLabel(ClickGuiModule.I.theme.get());
               }

               GuiLayout layout = GuiLayout.of(width, height, ClickGuiModule.I == null ? 100.0 : ClickGuiModule.I.scale.get());
               MouseHandler mouse = minecraft.mouseHandler;
               double mouseX = mouse.getScaledXPos(minecraft.getWindow());
               double mouseY = mouse.getScaledYPos(minecraft.getWindow());
               boolean heading = hasHeading();
               boolean phrase = hasPhrase();
               boolean holds = holds();
               boolean untilPhrase = hasUntilPhrase();
               float pad = layout.px(18.0F);
               float fieldH = layout.px(30.0F);
               float rowGap = layout.px(14.0F);
               float labelH = layout.px(16.0F);
               float titleSize = layout.drawerTitleSize;
               float labelSize = layout.labelSize;
               float fieldSize = layout.fieldSize;
               float panelW = layout.px(420.0F);
               float panelH = pad
                  + titleSize * 1.4F
                  + labelSize * 1.6F
                  + rowGap
                  + labelH
                  + fieldH
                  + rowGap
                  + labelH
                  + fieldH
                  + rowGap
                  + labelH
                  + fieldH
                  + rowGap
                  + (phrase ? labelH + fieldH + rowGap : 0.0F)
                  + (holds ? labelH + fieldH + rowGap : 0.0F)
                  + (detailLabel() != null ? labelH + fieldH + rowGap : 0.0F)
                  + (untilPhrase ? labelH + fieldH + rowGap : 0.0F)
                  + labelH
                  + fieldH
                  + pad;
               float panelX = Math.round((width - panelW) * 0.5F);
               float panelY = Math.round((height - panelH) * 0.5F);
               float radius = layout.panelRadius;
               rect(panelRect, panelX, panelY, panelW, panelH);
               SkijaRenderer.blurBehind(panelX, panelY, panelW, panelH, radius, 5.0F);
               SkijaRenderer.borderShadow(panelX, panelY, panelW, panelH, layout.px(10.0F), 1.0F, radius);
               GuiPaint.round(panelX, panelY, panelW, panelH, radius, theme.glass());
               GuiPaint.border(panelX, panelY, panelW, panelH, radius, Math.max(1.0F, layout.unit), theme.panelBorder());
               float y = panelY + pad;
               String title = module.book().numberOf(ring) + ". " + ring.label();
               title = GuiPaint.fit(title, panelW - pad * 2.0F, titleSize);
               GuiPaint.text(title, panelX + (panelW - GuiPaint.width(title, titleSize)) * 0.5F, y, titleSize, theme.textBright());
               y += titleSize * 1.4F;
               String hint = focused != null ? "Enter applies · Tab next field · Esc done" : "Click a field to edit · Esc closes";
               GuiPaint.text(hint, panelX + (panelW - GuiPaint.width(hint, labelSize)) * 0.5F, y, labelSize, theme.textMuted());
               y += labelSize * 1.6F;
               GuiPaint.hairline(panelX + pad, y, panelW - pad * 2.0F, theme.hairline());
               y += rowGap;
               float innerX = panelX + pad;
               float innerW = panelW - pad * 2.0F;
               float gap = layout.px(6.0F);
               float split = layout.px(16.0F);
               float coordW = (innerW - split - gap * 3.0F) * 0.6F / 3.0F;
               float angleW = (innerW - split - gap * 3.0F) * 0.4F / 2.0F;
               float anglesX = innerX + coordW * 3.0F + gap * 2.0F + split;
               int named = theme.textMuted();
               int unnamed = heading ? named : theme.textFaint();
               GuiPaint.text("X", innerX, y, labelSize, named);
               GuiPaint.text("Y", innerX + coordW + gap, y, labelSize, named);
               GuiPaint.text("Z", innerX + (coordW + gap) * 2.0F, y, labelSize, named);
               GuiPaint.text("Yaw", anglesX, y, labelSize, unnamed);
               GuiPaint.text("Pitch", anglesX + angleW + gap, y, labelSize, unnamed);
               y += labelH;
               field(layout, P3EditOverlay.Field.X, innerX, y, coordW, fieldH, fieldSize, mouseX, mouseY, true);
               field(layout, P3EditOverlay.Field.Y, innerX + coordW + gap, y, coordW, fieldH, fieldSize, mouseX, mouseY, true);
               field(layout, P3EditOverlay.Field.Z, innerX + (coordW + gap) * 2.0F, y, coordW, fieldH, fieldSize, mouseX, mouseY, true);
               field(layout, P3EditOverlay.Field.YAW, anglesX, y, angleW, fieldH, fieldSize, mouseX, mouseY, heading);
               field(layout, P3EditOverlay.Field.PITCH, anglesX + angleW + gap, y, angleW, fieldH, fieldSize, mouseX, mouseY, heading);
               y += fieldH + rowGap;
               float sizeW = (innerW - gap * 2.0F) / 3.0F;
               GuiPaint.text("Radius", innerX, y, labelSize, named);
               GuiPaint.text("Height", innerX + sizeW + gap, y, labelSize, named);
               GuiPaint.text("Holds for (ticks)", innerX + (sizeW + gap) * 2.0F, y, labelSize, holds ? named : theme.textFaint());
               y += labelH;
               field(layout, P3EditOverlay.Field.RADIUS, innerX, y, sizeW, fieldH, fieldSize, mouseX, mouseY, true);
               field(layout, P3EditOverlay.Field.HEIGHT, innerX + sizeW + gap, y, sizeW, fieldH, fieldSize, mouseX, mouseY, true);
               field(layout, P3EditOverlay.Field.HOLD, innerX + (sizeW + gap) * 2.0F, y, sizeW, fieldH, fieldSize, mouseX, mouseY, holds);
               y += fieldH + rowGap;
               String detail = detailLabel();
               if (detail != null) {
                  GuiPaint.text(detail, innerX, y, labelSize, theme.textMuted());
                  y += labelH;
                  field(layout, P3EditOverlay.Field.DETAIL, innerX, y, innerW, fieldH, fieldSize, mouseX, mouseY, true);
                  y += fieldH + rowGap;
               } else {
                  rect(fieldRect[P3EditOverlay.Field.DETAIL.ordinal()], 0.0F, 0.0F, 0.0F, 0.0F);
               }

               GuiPaint.text("Arguments", innerX, y, labelSize, theme.textMuted());
               y += labelH;
               String gates = gatesSummary();
               dropdown(layout, gatesRect, gates, innerX, y, innerW, fieldH, fieldSize, mouseX, mouseY, menu == P3EditOverlay.Menu.GATES);
               y += fieldH + rowGap;
               if (phrase) {
                  GuiPaint.text("Message to wait for", innerX, y, labelSize, theme.textMuted());
                  y += labelH;
                  field(layout, P3EditOverlay.Field.PHRASE, innerX, y, innerW, fieldH, fieldSize, mouseX, mouseY, true);
                  y += fieldH + rowGap;
               } else {
                  rect(fieldRect[P3EditOverlay.Field.PHRASE.ordinal()], 0.0F, 0.0F, 0.0F, 0.0F);
               }

               if (holds) {
                  GuiPaint.text("Lets go on", innerX, y, labelSize, theme.textMuted());
                  y += labelH;
                  P3Gate until = until();
                  dropdown(
                     layout,
                     untilRect,
                     until == null ? "none" : gateWord(until.kind()),
                     innerX,
                     y,
                     innerW,
                     fieldH,
                     fieldSize,
                     mouseX,
                     mouseY,
                     menu == P3EditOverlay.Menu.UNTIL
                  );
                  y += fieldH + rowGap;
               } else {
                  rect(untilRect, 0.0F, 0.0F, 0.0F, 0.0F);
               }

               if (untilPhrase) {
                  GuiPaint.text("Message that lets it go", innerX, y, labelSize, theme.textMuted());
                  y += labelH;
                  field(layout, P3EditOverlay.Field.UNTIL_PHRASE, innerX, y, innerW, fieldH, fieldSize, mouseX, mouseY, true);
                  y += fieldH + rowGap;
               } else {
                  rect(fieldRect[P3EditOverlay.Field.UNTIL_PHRASE.ordinal()], 0.0F, 0.0F, 0.0F, 0.0F);
               }

               GuiPaint.text("Ring type", innerX, y, labelSize, theme.textMuted());
               y += labelH;
               String kind = P3Ring.kindWord(ring.action());
               dropdown(layout, typeRect, capitalise(kind), innerX, y, innerW, fieldH, fieldSize, mouseX, mouseY, menu == P3EditOverlay.Menu.TYPE);
               if (menu != P3EditOverlay.Menu.NONE) {
                  menu(layout, switch (menu) {
                     case GATES -> gatesRect;
                     case UNTIL -> untilRect;
                     default -> typeRect;
                  }, height, fieldSize, mouseX, mouseY);
               }
            }
         }
      }
   }

   private static String gatesSummary() {
      List<String> words = new ArrayList();

      for (P3Gate gate : ring.gates()) {
         words.add(gateWord(gate.kind()));
      }

      for (String word : ringWords(ring.action())) {
         if (ringWordSet(ring.action(), word)) {
            words.add(word);
         }
      }

      if (ring.delay() > 0) {
         words.add("delay " + ring.delay() + "t");
      }

      return words.isEmpty() ? "none" : String.join(", ", words);
   }

   private static String capitalise(String word) {
      return Character.toUpperCase(word.charAt(0)) + word.substring(1);
   }

   private static void field(
      GuiLayout layout, P3EditOverlay.Field field, float x, float y, float w, float h, float size, double mouseX, double mouseY, boolean enabled
   ) {
      rect(fieldRect[field.ordinal()], x, y, w, h);
      boolean active = focused == field;
      boolean over = enabled && GuiPaint.inside(mouseX, mouseY, x, y, w, h);
      float fieldRadius = layout.fieldRadius;
      GuiPaint.round(x, y, w, h, fieldRadius, !over && !active ? theme.glassField() : theme.glassFieldHover());
      GuiPaint.border(
         x, y, w, h, fieldRadius, Math.max(1.0F, layout.unit), invalid == field ? theme.warn() : (active ? theme.fieldBorderActive() : theme.fieldBorder())
      );
      float inset = layout.px(7.0F);
      float textX = x + inset;
      String value = enabled ? get(field) : "—";
      int colour = !enabled ? theme.textFaint() : (invalid == field ? theme.warn() : (active ? theme.textBright() : theme.textLabel()));
      float room = x + w - inset - textX;
      SkijaRenderer.pushScissorRound(x, y, w, h, fieldRadius);
      float textY = GuiPaint.centredY(y, h, size);
      float shown = GuiPaint.width(value, size);
      float scroll = 0.0F;
      if (active && shown > room) {
         float caretX = GuiPaint.width(value.substring(0, Math.min(caret, value.length())), size);
         scroll = Math.max(0.0F, caretX - room);
      }

      GuiPaint.text(value, textX - scroll, textY, size, colour);
      if (active) {
         float caretX = textX - scroll + GuiPaint.width(value.substring(0, Math.min(caret, value.length())), size);
         if (SkijaRenderer.ticks() / 6L % 2L == 0L) {
            SkijaRenderer.rect(caretX, textY, Math.max(1.0F, layout.unit), size * 1.1F, theme.accent());
         }
      }

      SkijaRenderer.popScissor();
   }

   private static void dropdown(
      GuiLayout layout, float[] into, String value, float x, float y, float w, float h, float size, double mouseX, double mouseY, boolean opened
   ) {
      rect(into, x, y, w, h);
      boolean over = GuiPaint.inside(mouseX, mouseY, x, y, w, h);
      float fieldRadius = layout.fieldRadius;
      GuiPaint.round(x, y, w, h, fieldRadius, !over && !opened ? theme.glassField() : theme.glassFieldHover());
      GuiPaint.border(x, y, w, h, fieldRadius, Math.max(1.0F, layout.unit), opened ? theme.fieldBorderActive() : theme.fieldBorder());
      float inset = layout.px(10.0F);
      GuiPaint.text(GuiPaint.fit(value, w - inset * 2.0F - layout.px(16.0F), size), x + inset, GuiPaint.centredY(y, h, size), size, theme.textLabel());
      GuiPaint.chevron(x + w - layout.px(14.0F), y + h * 0.5F, layout.px(7.0F), opened ? 180.0F : 0.0F, Math.max(1.0F, layout.unit), theme.textMuted());
   }

   private static void menu(GuiLayout layout, float[] anchor, float height, float size, double mouseX, double mouseY) {
      float rowH = layout.px(28.0F);
      float padding = layout.px(5.0F);
      float menuH = menuOptions.size() * rowH + padding * 2.0F;
      float menuX = anchor[0];
      float menuW = anchor[2];
      float below = anchor[1] + anchor[3] + padding;
      float top = below + menuH <= height - padding ? below : anchor[1] - padding - menuH;
      top = Math.max(padding, Math.min(top, height - padding - menuH));
      menuRowH = rowH;
      rect(menuRect, menuX, top + padding, menuW, menuOptions.size() * rowH);
      float menuRadius = layout.menuRadius;
      SkijaRenderer.dropShadow(menuX, top, menuW, menuH, layout.px(13.0F), 1.0F, menuRadius);
      GuiPaint.round(menuX, top, menuW, menuH, menuRadius, theme.menu());
      GuiPaint.border(menuX, top, menuW, menuH, menuRadius, Math.max(1.0F, layout.unit), theme.menuBorder());
      P3Gate until = until();

      String current = switch (menu) {
         case TYPE -> P3Ring.kindWord(ring.action());
         case UNTIL -> until == null ? "none" : gateWord(until.kind());
         default -> null;
      };
      float inset = layout.px(5.0F);

      for (int row = 0; row < menuOptions.size(); row++) {
         String option = (String)menuOptions.get(row);
         float y = top + padding + row * rowH;
         boolean selected = menu != P3EditOverlay.Menu.GATES
            ? option.equals(current)
            : (ringWords(ring.action()).contains(option) ? ringWordSet(ring.action(), option) : ring.gate(gateKind(option)) != null);
         boolean over = GuiPaint.inside(mouseX, mouseY, menuX, y, menuW, rowH);
         if (selected) {
            GuiPaint.round(menuX + inset, y, menuW - inset * 2.0F, rowH, layout.fieldRadius, theme.menuRowSelected());
         } else if (over) {
            GuiPaint.round(menuX + inset, y, menuW - inset * 2.0F, rowH, layout.fieldRadius, theme.menuRowHover());
         }

         String label = menu == P3EditOverlay.Menu.TYPE ? capitalise(option) : option;
         GuiPaint.text(label, menuX + inset + layout.px(9.0F), GuiPaint.centredY(y, rowH, size), size, selected ? theme.textBright() : theme.textLabel());
         if (selected) {
            GuiPaint.check(menuX + menuW - layout.px(19.0F), y + rowH * 0.5F, layout.px(9.0F), Math.max(1.2F, layout.px(1.5F)), theme.textBright());
         }
      }
   }

   public static float[] hitRect(String which) {
      float[] found = switch (which) {
         case "x" -> fieldRect[P3EditOverlay.Field.X.ordinal()];
         case "y" -> fieldRect[P3EditOverlay.Field.Y.ordinal()];
         case "z" -> fieldRect[P3EditOverlay.Field.Z.ordinal()];
         case "yaw" -> fieldRect[P3EditOverlay.Field.YAW.ordinal()];
         case "pitch" -> fieldRect[P3EditOverlay.Field.PITCH.ordinal()];
         case "phrase" -> fieldRect[P3EditOverlay.Field.PHRASE.ordinal()];
         case "radius" -> fieldRect[P3EditOverlay.Field.RADIUS.ordinal()];
         case "height" -> fieldRect[P3EditOverlay.Field.HEIGHT.ordinal()];
         case "hold" -> fieldRect[P3EditOverlay.Field.HOLD.ordinal()];
         case "untilphrase" -> fieldRect[P3EditOverlay.Field.UNTIL_PHRASE.ordinal()];
         case "until" -> untilRect;
         case "detail" -> fieldRect[P3EditOverlay.Field.DETAIL.ordinal()];
         case "gates" -> gatesRect;
         case "type" -> typeRect;
         case "menu" -> menuRect;
         default -> panelRect;
      };
      return (float[])found.clone();
   }

   public static float menuRowHeight() {
      return menuRowH;
   }

   public static List<String> menuRows() {
      return List.copyOf(menuOptions);
   }

   private static void rect(float[] into, float x, float y, float w, float h) {
      into[0] = x;
      into[1] = y;
      into[2] = w;
      into[3] = h;
   }

   private static boolean inside(double mouseX, double mouseY, float[] r) {
      return r[2] > 0.0F && r[3] > 0.0F && GuiPaint.inside(mouseX, mouseY, r[0], r[1], r[2], r[3]);
   }

   static {
      for (int i = 0; i < text.length; i++) {
         text[i] = new StringBuilder();
      }
   }

   @Exclude(
      types = {
            ObfuscationTypes.ACCESS_OBFUSCATION,
            ObfuscationTypes.ARITHMETIC_OBFUSCATION,
            ObfuscationTypes.FLOW_OBFUSCATION,
            ObfuscationTypes.NUMBER_OBFUSCATION,
            ObfuscationTypes.NUMBER_POOLER,
            ObfuscationTypes.REFERENCE_OBFUSCATION,
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.CALL_GRAPH_FLATTENING,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.VIRTUALIZER
      }
   )
   @Include(types = {ObfuscationTypes.DEBUG_STRIPPING, ObfuscationTypes.METHOD_INLINER})
   private static enum Field {
      X,
      Y,
      Z,
      YAW,
      PITCH,
      RADIUS,
      HEIGHT,
      HOLD,
      PHRASE,
      UNTIL_PHRASE,
      DETAIL;
   }

   @Exclude(
      types = {
            ObfuscationTypes.ACCESS_OBFUSCATION,
            ObfuscationTypes.ARITHMETIC_OBFUSCATION,
            ObfuscationTypes.FLOW_OBFUSCATION,
            ObfuscationTypes.NUMBER_OBFUSCATION,
            ObfuscationTypes.NUMBER_POOLER,
            ObfuscationTypes.REFERENCE_OBFUSCATION,
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.CALL_GRAPH_FLATTENING,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.VIRTUALIZER
      }
   )
   @Include(types = {ObfuscationTypes.DEBUG_STRIPPING, ObfuscationTypes.METHOD_INLINER})
   private static enum Menu {
      NONE,
      GATES,
      TYPE,
      UNTIL;
   }
}
