package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.puzzles.QuizSolver;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.AimedInteract;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class QuizPuzzle extends SubModule {
   public static final String DEBUG = "quiz";
   private static final Pattern FORMATTING = Pattern.compile("§.");
   private static final Pattern NEWLINE = Pattern.compile("\\R");
   private static final int PRESS_INTERVAL_TICKS = 10;
   private static final String ANSWERED = "answered Question #";
   private static final String ANSWERED_FINAL = "answered the final question";
   private static final int OPTION_WAIT_TICKS = 60;
   private static final int BUTTON_SEARCH = 2;
   private final BooleanSetting beam = this.register(new BooleanSetting("Quiz Beam", true).describe("Draws a tall marker on the right answer."));
   private final BooleanSetting autoAnswer = this.register(
      new BooleanSetting("Quiz Auto Answer", false).describe("Presses the right button for you once the whole question is on screen.")
   );
   private final NumberSetting range = this.register(
      new NumberSetting("Quiz Range", 6.0, 3.0, 8.0, 0.1, "b").describe("How far away the button can be and still be pressed.")
   );
   private List<String> answers;
   private int correct = -1;
   private final boolean[] optionPosted = new boolean[QuizSolver.OPTIONS.size()];
   private int lastPressTick = -1;
   private int answerKnownTick = -1;
   private static final String ORUO = "Oruo the Omniscient";
   private int heardTick = -1;
   private boolean over;

   boolean automatic() {
      return this.driven() || this.autoAnswer.get();
   }

   public QuizPuzzle() {
      super("Quiz", true);
      this.show(this.range, this.autoAnswer::get);
      this.range.revealedBy(this.autoAnswer);
   }

   @Override
   protected void onEnable() {
      this.clear();
   }

   private void clear() {
      this.answers = null;
      this.forgetQuestion();
   }

   private void forgetQuestion() {
      this.correct = -1;
      Arrays.fill(this.optionPosted, false);
      this.lastPressTick = -1;
      this.answerKnownTick = -1;
   }

   public int resolvedOption() {
      return this.correct;
   }

   public List<String> resolvedAnswers() {
      return this.answers;
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.clear();
      this.heardTick = -1;
      this.over = false;
   }

   boolean waiting() {
      return this.heardTick >= 0 && !this.over && this.correct < 0;
   }

   boolean answering() {
      return this.correct >= 0;
   }

   int quietFor() {
      LocalPlayer self = Minecraft.getInstance().player;
      return this.heardTick >= 0 && self != null ? self.tickCount - this.heardTick : -1;
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         try {
            for (String line : NEWLINE.split(FORMATTING.matcher(event.getMessage()).replaceAll(""))) {
               this.read(line);
            }
         } catch (RuntimeException var6) {
            this.clear();
            PuzzleSolversModule.reportOnce("quiz", var6);
         }
      }
   }

   private void read(String line) {
      if (line.contains("Oruo the Omniscient") || QuizSolver.isQuestionHeader(line) || QuizSolver.markerOf(line) >= 0) {
         LocalPlayer self = Minecraft.getInstance().player;
         this.heardTick = self == null ? this.heardTick : self.tickCount;
      }

      if (QuizSolver.isQuestionHeader(line)) {
         this.answers = null;
         this.forgetQuestion();
         Debug.log("quiz", line.trim() + " — everything from the last one dropped");
      } else if (line.contains("answered Question #")) {
         if (this.correct >= 0) {
            Debug.log("quiz", "answered — no more presses until the next question");
         }

         this.forgetQuestion();
      } else if (line.contains("answered the final question")) {
         if (this.correct >= 0) {
            Debug.log("quiz", "final question answered — done with this room");
         }

         this.clear();
         this.over = true;
      } else {
         int marker = QuizSolver.markerOf(line);
         if (marker >= 0) {
            this.optionPosted[marker] = true;
         }

         if (this.answers != null) {
            int option = QuizSolver.optionOf(line, this.answers);
            if (option >= 0) {
               this.correct = option;
               LocalPlayer self = Minecraft.getInstance().player;
               this.answerKnownTick = self == null ? -1 : self.tickCount;
               Debug.log("quiz", "answer is option " + (char)(65 + option) + " — " + line.trim());
               Debug.chat("quiz", "answer is " + (char)(65 + option) + ", auto answer is " + (this.automatic() ? "on" : "OFF") + " — " + this.column());
               return;
            }
         }

         List<String> found = QuizSolver.answersFor(line);
         if (found != null) {
            this.answers = found;
            Debug.log("quiz", "question seen, answers=" + found);
         }
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      if (this.automatic() && this.correct >= 0 && this.correct < QuizSolver.OPTIONS.size()) {
         Minecraft minecraft = Minecraft.getInstance();
         ClientLevel level = minecraft.level;
         LocalPlayer self = minecraft.player;
         MultiPlayerGameMode gameMode = minecraft.gameMode;
         Room room = DungeonScanner.current();
         if (level != null && self != null && gameMode != null && room != null && "Quiz".equals(room.data().name())) {
            if (PuzzleStarts.ready(room)) {
               if (!self.hasContainerOpen() && (minecraft.screen == null || minecraft.screen instanceof ChatScreen)) {
                  int shown = this.optionsShown(level);
                  boolean waitedLongEnough = this.answerKnownTick >= 0 && self.tickCount - this.answerKnownTick >= 60;
                  if ((!this.allOptionsPosted() || shown < this.optionPosted.length) && !waitedLongEnough) {
                     Debug.state(
                        "quiz",
                        "posted",
                        this.optionsPosted()
                           + " of "
                           + this.optionPosted.length
                           + " in chat and "
                           + shown
                           + " of "
                           + this.optionPosted.length
                           + " showing in the room; holding the press"
                     );
                  } else if (this.lastPressTick < 0 || self.tickCount - this.lastPressTick >= 10) {
                     Vec3 eye = SilentAim.sentEye(self);
                     BlockPos button = this.buttonFor(level, room, this.correct, eye);
                     double distance = eye.distanceTo(new Vec3(button));
                     if (distance > this.range.get()) {
                        Debug.state(
                           "quiz",
                           "range",
                           String.format("%.1f", distance)
                              + "b to option "
                              + (char)(65 + this.correct)
                              + " at "
                              + button.toShortString()
                              + ", over the "
                              + this.range.get()
                              + "b range — walk closer"
                        );
                     } else {
                        BlockHitResult hit = AimedInteract.aim(self, eye, button, this.range.get(), this);
                        if (hit == null) {
                           hit = HitVectors.hitVector(button, eye);
                        }

                        if (hit == null) {
                           Debug.state("quiz", "range", "no hit vector for " + button.toShortString());
                        } else {
                           gameMode.useItemOn(self, InteractionHand.MAIN_HAND, hit);
                           if (self.connection != null) {
                              self.connection.send(new ServerboundSwingPacket(InteractionHand.MAIN_HAND));
                           }

                           this.lastPressTick = self.tickCount;
                           Debug.chat(
                              "quiz",
                              "pressed "
                                 + (char)(65 + this.correct)
                                 + " at "
                                 + button.toShortString()
                                 + " ("
                                 + level.getBlockState(button).getBlock().getName().getString()
                                 + ") from "
                                 + String.format("%.1f", distance)
                                 + "b"
                           );
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private BlockPos buttonFor(ClientLevel level, Room room, int option, Vec3 eye) {
      BlockPos recorded = room.toWorld((BlockPos)QuizSolver.OPTIONS.get(option));
      BlockPos best = null;
      double bestDistance = Double.MAX_VALUE;

      for (BlockPos pos : BlockPos.betweenClosed(recorded.offset(-2, -2, -2), recorded.offset(2, 2, 2))) {
         if (level.getBlockState(pos).getBlock() instanceof ButtonBlock) {
            double distance = eye.distanceToSqr(Vec3.atCenterOf(pos));
            if (distance < bestDistance) {
               bestDistance = distance;
               best = pos.immutable();
            }
         }
      }

      return best == null ? recorded : best;
   }

   private int optionsShown(ClientLevel level) {
      boolean[] shown = new boolean[this.optionPosted.length];
      int found = 0;

      for (Entity entity : level.entitiesForRendering()) {
         if (entity instanceof ArmorStand stand && stand.hasCustomName()) {
            int marker = QuizSolver.markerOf(FORMATTING.matcher(stand.getName().getString()).replaceAll(""));
            if (marker >= 0 && marker < shown.length && !shown[marker]) {
               shown[marker] = true;
               found++;
            }
         }
      }

      return found;
   }

   private String column() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      Room room = DungeonScanner.current();
      if (level != null && room != null && this.correct >= 0) {
         LocalPlayer self = minecraft.player;
         if (self == null) {
            return "the room is not readable from here";
         } else {
            BlockPos at = room.toWorld((BlockPos)QuizSolver.OPTIONS.get(this.correct));
            BlockPos button = this.buttonFor(level, room, this.correct, SilentAim.sentEye(self));
            return "recorded "
               + at.toShortString()
               + " is "
               + level.getBlockState(at).getBlock().getName().getString()
               + ", pressing "
               + button.toShortString()
               + " which is "
               + level.getBlockState(button).getBlock().getName().getString();
         }
      } else {
         return "the room is not readable from here";
      }
   }

   private int optionsPosted() {
      int seen = 0;

      for (boolean posted : this.optionPosted) {
         seen += posted ? 1 : 0;
      }

      return seen;
   }

   private boolean allOptionsPosted() {
      return this.optionsPosted() == this.optionPosted.length;
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (this.correct >= 0 && this.correct < QuizSolver.OPTIONS.size() && Screens.worldOverlaysVisible()) {
         Room room = DungeonScanner.current();
         if (room != null && "Quiz".equals(room.data().name())) {
            WorldRender$View view = WorldRender.camera();
            if (view != null) {
               BlockPos at = room.toWorld((BlockPos)QuizSolver.OPTIONS.get(this.correct)).below();
               WorldRender.blocks(view, List.of(at), -11141291, 2.5F, 0.35F);
               WorldRender.label(view, "answer", Vec3.atCenterOf(at).add(0.0, 1.2, 0.0), 1.0F, -11141291);
               if (this.beam.get()) {
                  WorldRender.line(view, Vec3.atCenterOf(at), Vec3.atCenterOf(at).add(0.0, 12.0, 0.0), -11141291, 3.0F);
               }
            }
         }
      }
   }
}
