package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.impl.dungeon.terminal.TerminalBoard;
import com.notmeower.client.impl.dungeon.terminal.TerminalSolve;
import com.notmeower.client.impl.dungeon.terminal.TerminalSolve$Click;
import com.notmeower.client.impl.dungeon.terminal.TerminalType;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.WorldEvent$Unload;
import com.notmeower.client.impl.modules.dungeons.AutoTerminal.1;
import com.notmeower.client.impl.modules.movement.InvWalkModule;
import com.notmeower.client.impl.utils.InvActions;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.ServerClock;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class AutoTerminal extends SubModule {
   public static AutoTerminal I;
   public static final String DEBUG = "autoterm";
   private static final long REOPEN_GRACE_MS = 400L;
   private static final long BOARD_GRACE_MS = 600L;
   private static final int OPEN_SERVER_TICKS = 4;
   private final ModeSetting mode = this.register(
      new ModeSetting("Terminal Mode", "Burst", "Burst", "Single", "Adaptive", "Hybrid")
         .movedFrom("Auto Terminal", "Mode")
         .label("Mode")
         .describe(
            "Burst sends a handful of clicks at once. Single sends one at a time with a varied gap. Adaptive bursts a short terminal and clicks a long one one at a time. Hybrid clicks one at a time, then sends the last few together."
         )
   );
   private final BooleanSetting dungeonsOnly = this.register(
      new BooleanSetting("Terminal Dungeons only", false)
         .movedFrom("Auto Terminal", "Dungeons only")
         .label("Dungeons only")
         .describe("Only solves terminals inside a dungeon.")
   );
   private final NumberSetting firstClickDelay = this.register(
      new NumberSetting("Terminal First click delay", 400.0, 400.0, 1000.0, 10.0)
         .movedFrom("Auto Terminal", "First click delay")
         .label("First click delay")
         .describe("How long to wait after a terminal opens before the first click.")
   );
   private final NumberSetting resyncDelay = this.register(
      new NumberSetting("Terminal resync delay", 650.0, 100.0, 2000.0, 25.0, "ms")
         .label("Resync delay")
         .describe("How long to wait for a clicked slot to change before trying it again.")
   );
   private final NumberSetting burstAmount = this.register(
      new NumberSetting("Terminal Burst amount", 5.0, 1.0, 30.0, 1.0)
         .movedFrom("Auto Terminal", "Burst amount")
         .label("Burst amount")
         .describe("How many clicks go out together in each burst.")
   );
   private final BooleanSetting learnBurst = this.register(
      new BooleanSetting("Terminal Learn burst delay", true).label("Learn burst delay").describe("Sets the gap between bursts automatically.")
   );
   private final NumberSetting burstDelay = this.register(
      new NumberSetting("Terminal Burst delay", 600.0, 0.0, 1500.0, 25.0)
         .movedFrom("Auto Terminal", "Burst delay")
         .label("Burst delay")
         .describe("How long to wait between one burst and the next.")
   );
   private final NumberSetting clickDelay = this.register(
      new NumberSetting("Terminal Click delay", 250.0, 0.0, 1000.0, 10.0)
         .movedFrom("Auto Terminal", "Click delay")
         .label("Click delay")
         .describe("How long to wait between one click and the next.")
   );
   private final NumberSetting randomization = this.register(
      new NumberSetting("Terminal Randomization", 100.0, 0.0, 300.0, 10.0)
         .movedFrom("Auto Terminal", "Randomization")
         .label("Randomization")
         .describe("How much the gap between clicks varies.")
   );
   private final NumberSetting adaptiveFirstClickDelay = this.register(
      new NumberSetting("Terminal Adaptive first click delay", 400.0, 0.0, 500.0, 10.0, "ms")
         .label("First click delay")
         .describe("How long to wait after a terminal opens before the first click.")
   );
   private final NumberSetting adaptiveClickDelay = this.register(
      new NumberSetting("Terminal Adaptive click delay", 100.0, 0.0, 500.0, 10.0, "ms")
         .label("Click delay")
         .describe("On a terminal too long to burst, how long to wait between one click and the next.")
   );
   private final NumberSetting adaptiveBurstAmount = this.register(
      new NumberSetting("Terminal Adaptive burst amount", 5.0, 0.0, 10.0, 1.0)
         .label("Burst amount")
         .describe("A terminal with this many clicks or fewer is done all at once; a longer one is clicked one at a time. 0 never bursts.")
   );
   private static final long ADAPTIVE_BURST_GAP_MS = 1000L;
   private final BooleanSetting numbers = this.register(
      new BooleanSetting("Terminal Click in order", true)
         .movedFrom("Auto Terminal", "Click in order")
         .label("Click in order")
         .describe("Solves the numbers-in-order terminal.")
   );
   private final BooleanSetting panes = this.register(
      new BooleanSetting("Terminal Correct panes", true)
         .movedFrom("Auto Terminal", "Correct panes")
         .label("Correct panes")
         .describe("Solves the correct-all-the-panes terminal.")
   );
   private final BooleanSetting rubix = this.register(
      new BooleanSetting("Terminal Same colour", true)
         .movedFrom("Auto Terminal", "Same colour")
         .label("Same colour")
         .describe("Solves the make-everything-the-same-colour terminal.")
   );
   private final BooleanSetting startsWith = this.register(
      new BooleanSetting("Terminal Starts with", true)
         .movedFrom("Auto Terminal", "Starts with")
         .label("Starts with")
         .describe("Solves the click-items-starting-with terminal.")
   );
   private final BooleanSetting selectAll = this.register(
      new BooleanSetting("Terminal Select all", true)
         .movedFrom("Auto Terminal", "Select all")
         .label("Select all")
         .describe("Solves the select-all-colours terminal.")
   );
   private final BooleanSetting melody = this.register(
      new BooleanSetting("Terminal Melody", true).movedFrom("Auto Terminal", "Melody").label("Melody").describe("Plays the melody terminal for you.")
   );
   private final BooleanSetting melodySkipEdges = this.register(
      new BooleanSetting("Terminal Melody skip edges", true)
         .movedFrom("Auto Terminal", "Melody skip edges")
         .label("Melody skip edges")
         .describe("Presses the current row's button and every row below it at once.")
   );
   private final NumberSetting melodyFirstClickDelay = this.register(
      new NumberSetting("Terminal Melody first click delay", 400.0, 0.0, 1000.0, 1.0, "ms")
         .label("Melody 1st click delay")
         .describe("How long to wait after the melody terminal opens before its first press.")
   );
   private final NumberSetting adaptiveMelodyFirstClickDelay = this.register(
      new NumberSetting("Terminal Adaptive melody first click delay", 400.0, 0.0, 500.0, 1.0, "ms")
         .label("Melody 1st click delay")
         .describe("How long to wait after the melody terminal opens before its first press.")
   );
   private final BooleanSetting highlight = this.register(
      new BooleanSetting("Terminal Highlight slots", true)
         .movedFrom("Auto Terminal", "Highlight slots")
         .label("Highlight slots")
         .describe("Draws a box on the slot it is about to click.")
   );
   private final RgbSetting highlightColor = this.register(
      new RgbSetting("Terminal Highlight colour", Theme.GREEN)
         .movedFrom("Auto Terminal", "Highlight colour")
         .label("Highlight colour")
         .describe("The colour of that box.")
   );
   private final BooleanSetting blockManual = this.register(
      new BooleanSetting("Terminal Block manual clicks", true)
         .movedFrom("Auto Terminal", "Block manual clicks")
         .label("Block manual clicks")
         .describe("Ignores your own clicks while it's solving a terminal.")
   );
   private final Set<Integer> highlighted = ConcurrentHashMap.newKeySet();
   private int lastMelodySlot = -1;
   private long lastMelodyAt;
   private static final long STALL_MS = 2500L;
   private int sessionDroppedAt;
   private boolean warnedAboutInvWalk;
   private boolean warnedAboutBurstDelay;
   private long burstJitter;
   private long sessionStartTicks;
   private int sessionRubixTarget = -1;
   private long learnedDelay = 400L;
   private int servedBursts;
   private int burstAcked = -1;
   private int burstDropped = -1;
   private static final long LEARN_START_MS = 400L;
   private static final long LEARN_MIN_MS = 200L;
   private static final long LEARN_MAX_MS = 900L;
   private static final long LEARN_STEP_UP_MS = 75L;
   private static final long LEARN_STEP_DOWN_MS = 25L;
   private static final int SERVED_BEFORE_FASTER = 3;
   private int clicksSent;
   private double tokens;
   private long drainedAt;
   private long lastClickAt;
   private long clickJitter;
   private long firstClickJitter;
   private long sessionStartAt;
   private TerminalType lastSessionType;
   private boolean reopenRegime;
   private boolean adaptiveBursting;
   private long firstClickAt;
   private boolean summarised;
   private long lastTerminalOpenedAt;
   private static final long MEASURED_BURST_DELAY_MS = 300L;

   public AutoTerminal() {
      super("Auto Terminal", true);
      this.toggle().movedFrom("Auto Terminal", "enabled");
      I = this;
      this.show(this.burstAmount, () -> this.mode.is("Burst") || this.mode.is("Hybrid"));
      this.show(this.burstDelay, () -> this.mode.is("Burst") || this.mode.is("Hybrid"));
      this.show(this.clickDelay, () -> this.mode.is("Single") || this.mode.is("Hybrid"));
      this.show(this.randomization, () -> this.mode.is("Single") || this.mode.is("Hybrid"));
      this.show(this.firstClickDelay, () -> !this.mode.is("Adaptive"));
      this.show(this.adaptiveFirstClickDelay, () -> this.mode.is("Adaptive"));
      this.show(this.adaptiveClickDelay, () -> this.mode.is("Adaptive"));
      this.show(this.adaptiveBurstAmount, () -> this.mode.is("Adaptive"));
      this.show(this.melodySkipEdges, this.melody::get);
      this.melodySkipEdges.revealedBy(this.melody);
      this.show(this.melodyFirstClickDelay, () -> this.melody.get() && !this.mode.is("Adaptive"));
      this.melodyFirstClickDelay.revealedBy(this.melody);
      this.show(this.adaptiveMelodyFirstClickDelay, () -> this.melody.get() && this.mode.is("Adaptive"));
      this.adaptiveMelodyFirstClickDelay.revealedBy(this.melody);
      this.show(this.highlightColor, this.highlight::get);
      this.highlightColor.revealedBy(this.highlight);
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      TerminalBoard.onPacket(event.getPacket());
   }

   @EventHandler
   private void onSend(PacketSendEvent event) {
      if (event.getPacket() instanceof ServerboundContainerClosePacket close && TerminalBoard.open() && close.getContainerId() == TerminalBoard.containerId()) {
         TerminalBoard.reset();
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player == null || !TerminalBoard.open()) {
         this.highlighted.clear();
         this.lastMelodySlot = -1;
      } else if (!this.dungeonsOnly.get() || LocationUtils.isCurrentArea(Island.DUNGEON)) {
         int containerId = TerminalBoard.containerId();
         if (player.containerMenu != null && player.containerMenu.containerId == containerId) {
            TerminalType type = TerminalBoard.type();
            if (type != null && this.enabledFor(type)) {
               this.warnAboutInvWalk();
               this.warnAboutBurstDelay();
               long openedAt = TerminalBoard.openedAt();
               if (openedAt != this.lastTerminalOpenedAt) {
                  long now = System.currentTimeMillis();
                  boolean continuation = this.lastClickAt != 0L && now - this.lastClickAt <= 400L && type == this.lastSessionType;
                  this.lastTerminalOpenedAt = openedAt;
                  this.tokens = this.burstSize();
                  this.drainedAt = 0L;
                  if (continuation) {
                     this.reopenRegime = true;
                     if (type == TerminalType.RUBIX && this.sessionRubixTarget >= 0) {
                        TerminalBoard.rubixTarget(this.sessionRubixTarget);
                     }
                  } else {
                     this.sessionStartAt = openedAt;
                     this.sessionStartTicks = ServerClock.ticks();
                     this.sessionRubixTarget = -1;
                     this.sessionDroppedAt = TerminalBoard.droppedTotal();
                     this.clicksSent = 0;
                     this.lastClickAt = 0L;
                     this.clickJitter = 0L;
                     this.firstClickJitter = this.randomMs();
                     this.firstClickAt = 0L;
                     this.summarised = false;
                     this.reopenRegime = false;
                     this.adaptiveBursting = false;
                  }
               }

               this.lastSessionType = type;
               if (type == TerminalType.MELODY) {
                  this.solveMelody(player, containerId);
               } else {
                  this.lastMelodySlot = -1;
                  this.learnFromTheLastBurst();
                  TerminalBoard.resync((long)this.resyncDelay.get());
                  ItemStack[] board = TerminalBoard.board();
                  if (type == TerminalType.RUBIX && TerminalBoard.rubixTarget() < 0) {
                     TerminalBoard.rubixTarget(TerminalSolve.rubixTarget(board));
                  }

                  if (type == TerminalType.RUBIX) {
                     this.sessionRubixTarget = TerminalBoard.rubixTarget();
                  }

                  List<TerminalSolve$Click> solution = TerminalSolve.solve(
                     type, board, TerminalBoard.capture(), TerminalBoard.pending(), TerminalBoard.rubixTarget()
                  );
                  this.highlighted.clear();

                  for (TerminalSolve$Click click : solution) {
                     this.highlighted.add(click.slot());
                  }

                  if (solution.isEmpty()) {
                     if (this.clicksSent > 0 && !this.summarised) {
                        this.summarised = true;
                        Debug.chat(
                           "autoterm",
                           "["
                              + this.mode.get()
                              + "] solved "
                              + this.clicksSent
                              + " clicks in "
                              + (System.currentTimeMillis() - this.firstClickAt)
                              + "ms, "
                              + (TerminalBoard.droppedTotal() - this.sessionDroppedAt)
                              + " refused and re-sent"
                        );
                     }
                  } else if (this.firstClickReady()) {
                     if (this.clicksSent > 0 && System.currentTimeMillis() - this.lastClickAt > 2500L) {
                        this.unstick(solution.size());
                     } else {
                        if (Debug.on("autoterm")) {
                           Debug.log(
                              "autoterm",
                              "+"
                                 + (System.currentTimeMillis() - TerminalBoard.openedAt())
                                 + "ms SOLVE type="
                                 + type
                                 + " want="
                                 + solution.size()
                                 + " pending="
                                 + TerminalBoard.pending().size()
                                 + " slots="
                                 + solution.stream().map(c -> String.valueOf(c.slot())).toList()
                           );
                        }

                        if (this.mode.is("Adaptive")) {
                           if (this.clicksSent == 0) {
                              this.adaptiveBursting = solution.size() <= (int)this.adaptiveBurstAmount.get();
                           }

                           if (this.adaptiveBursting) {
                              this.paceBurst(player, containerId, solution);
                           } else {
                              this.paceSingle(player, containerId, solution);
                           }
                        } else if (this.mode.is("Hybrid")) {
                           this.paceHybrid(player, containerId, solution);
                        } else if (this.mode.is("Single")) {
                           this.paceSingle(player, containerId, solution);
                        } else {
                           this.paceBurst(player, containerId, solution);
                        }
                     }
                  }
               }
            } else {
               this.highlighted.clear();
            }
         }
      }
   }

   private void paceBurst(LocalPlayer player, int containerId, List<TerminalSolve$Click> solution) {
      int allowance = this.spendable();
      if (allowance > 0) {
         int cap = this.reopenRegime ? 1 : allowance;
         int sent = 0;

         for (TerminalSolve$Click click : solution) {
            if (sent >= cap) {
               break;
            }

            this.send(player, containerId, click);
            sent++;
         }

         this.tokens -= sent;
         boolean adaptive = this.mode.is("Adaptive");
         if (this.tokens <= 0.0) {
            this.drainedAt = System.currentTimeMillis();
            if (this.mode.is("Burst")) {
               this.burstAcked = TerminalBoard.ackedTotal();
               this.burstDropped = TerminalBoard.droppedTotal();
            }
         }

         this.clicksSent += sent;
         InvActions.mark(adaptive ? 1000 : (int)this.burstDelay.get(), this.randomizationMs());
         Debug.log(
            "autoterm",
            "+" + (System.currentTimeMillis() - TerminalBoard.openedAt()) + "ms BATCH sent=" + sent + "/" + solution.size() + " total=" + this.clicksSent
         );
      }
   }

   private void paceSingle(LocalPlayer player, int containerId, List<TerminalSolve$Click> solution) {
      long now = System.currentTimeMillis();
      int delay = (int)(this.mode.is("Adaptive") ? this.adaptiveClickDelay : this.clickDelay).get();
      if (now - this.lastClickAt >= delay + this.clickJitter) {
         this.send(player, containerId, (TerminalSolve$Click)solution.get(0));
         this.clickJitter = this.randomMs();
         this.clicksSent++;
         InvActions.mark(delay, this.randomizationMs());
         Debug.log(
            "autoterm",
            "+" + (now - TerminalBoard.openedAt()) + "ms SINGLE slot=" + ((TerminalSolve$Click)solution.get(0)).slot() + " total=" + this.clicksSent
         );
      }
   }

   private void paceHybrid(LocalPlayer player, int containerId, List<TerminalSolve$Click> solution) {
      if (solution.size() > (int)this.burstAmount.get()) {
         this.paceSingle(player, containerId, solution);
      } else if (System.currentTimeMillis() - this.lastClickAt >= (long)this.clickDelay.get() + this.clickJitter) {
         this.paceBurst(player, containerId, solution);
      }
   }

   private void unstick(int left) {
      TerminalBoard.resync(0L);
      this.tokens = this.burstSize();
      this.drainedAt = 0L;
      this.burstJitter = 0L;
      this.clickJitter = 0L;
      this.lastClickAt = 0L;
      this.reopenRegime = false;
      this.burstAcked = -1;
      this.burstDropped = -1;
      Logger.warn("auto terminal stalled, restarting its clicks type=" + TerminalBoard.type() + " left=" + left + " sent=" + this.clicksSent);
   }

   private long randomMs() {
      int max = this.randomizationMs();
      return max <= 0 ? 0L : ThreadLocalRandom.current().nextLong(max + 1);
   }

   private int randomizationMs() {
      return this.mode.is("Adaptive") ? 0 : (int)this.randomization.get();
   }

   private int burstSize() {
      return (int)(this.mode.is("Adaptive") ? this.adaptiveBurstAmount : this.burstAmount).get();
   }

   private int spendable() {
      long now = System.currentTimeMillis();
      if (this.tokens <= 0.0 && now - this.drainedAt >= this.burstGap() + this.burstJitter) {
         this.tokens = this.burstSize();
         this.burstJitter = this.randomMs();
      }

      return (int)this.tokens;
   }

   private long burstGap() {
      if (this.mode.is("Adaptive")) {
         return 1000L;
      } else {
         return this.learnBurst.get() ? this.learnedDelay : (long)this.burstDelay.get();
      }
   }

   private void learnFromTheLastBurst() {
      if (this.burstAcked >= 0 && this.learnBurst.get()) {
         int acked = TerminalBoard.ackedTotal() - this.burstAcked;
         int dropped = TerminalBoard.droppedTotal() - this.burstDropped;
         if (acked != 0 || dropped != 0) {
            this.burstAcked = -1;
            this.burstDropped = -1;
            long was = this.learnedDelay;
            if (dropped > 0) {
               this.servedBursts = 0;
               this.learnedDelay = nextBurstDelay(this.learnedDelay, false, 0);
            } else if (++this.servedBursts >= 3) {
               this.servedBursts = 0;
               this.learnedDelay = nextBurstDelay(this.learnedDelay, true, 3);
            }

            if (this.learnedDelay != was) {
               Debug.log("autoterm", "burst gap " + was + " -> " + this.learnedDelay + "ms (" + acked + " acked, " + dropped + " dropped)");
            }
         }
      }
   }

   static long nextBurstDelay(long delay, boolean served, int servedBursts) {
      if (!served) {
         return Math.min(delay + 75L, 900L);
      } else {
         return servedBursts < 3 ? delay : Math.max(delay - 25L, 200L);
      }
   }

   private void warnAboutBurstDelay() {
      if (!this.warnedAboutBurstDelay && "Burst".equals(this.mode.get()) && !this.learnBurst.get() && !(this.burstDelay.get() >= 300.0)) {
         this.warnedAboutBurstDelay = true;
         Chat.warn("Auto Terminal: a Burst delay under 300 ms actually makes terminals slower. Turn on Learn burst delay and it'll find the right one for you.");
      }
   }

   private boolean firstClickReady() {
      return this.firstClickReady((long)(this.mode.is("Adaptive") ? this.adaptiveFirstClickDelay : this.firstClickDelay).get());
   }

   private boolean firstClickReady(long openingDelay) {
      if (this.clicksSent > 0) {
         return true;
      } else {
         long waited = System.currentTimeMillis() - this.sessionStartAt;
         long delay = openingDelay + this.firstClickJitter;
         if (waited < delay) {
            return false;
         } else {
            return !TerminalBoard.loaded() && waited < delay + 600L
               ? false
               : !ServerClock.healthy() || ServerClock.ticks() - this.sessionStartTicks >= openServerTicks(openingDelay);
         }
      }
   }

   static int openServerTicks(long openingDelayMs) {
      return (int)Math.min(4L, Math.max(0L, openingDelayMs) / 50L);
   }

   private void solveMelody(LocalPlayer player, int containerId) {
      NumberSetting opening = this.mode.is("Adaptive") ? this.adaptiveMelodyFirstClickDelay : this.melodyFirstClickDelay;
      if (this.firstClickReady((long)opening.get())) {
         int[] press = TerminalSolve.melody(TerminalBoard.board(), this.melodySkipEdges.get());
         this.highlighted.clear();

         for (int slot : press) {
            this.highlighted.add(slot);
         }

         long now = System.currentTimeMillis();
         if (press.length != 0 && (press[0] != this.lastMelodySlot || now - this.lastMelodyAt >= (long)this.resyncDelay.get())) {
            if (press[0] == this.lastMelodySlot) {
               Debug.log("autoterm", "melody re-pressing slot " + press[0] + ", the last press was not taken");
            }

            for (int slot : press) {
               this.send(player, containerId, TerminalSolve$Click.forward(slot));
            }

            this.lastMelodySlot = press[0];
            this.lastMelodyAt = now;
            Debug.log("autoterm", "melody pressed " + press.length + " button(s) at slot " + press[0]);
         }
      }
   }

   private void warnAboutInvWalk() {
      if (!this.warnedAboutInvWalk && InvWalkModule.I != null && InvWalkModule.I.isEnabled()) {
         this.warnedAboutInvWalk = true;
         Chat.warn("Auto Terminal: with Inventory Walk on, clicks might not go through while you're moving. Stand still while a terminal solves.");
      }
   }

   private void send(LocalPlayer player, int containerId, TerminalSolve$Click click) {
      if (this.firstClickAt == 0L) {
         this.firstClickAt = System.currentTimeMillis();
      }

      InvActions.click(containerId, click.slot(), click.button(), click.input());
      this.lastClickAt = System.currentTimeMillis();
      TerminalBoard.clicked(click.slot());
      if (click.input() == ContainerInput.PICKUP) {
         player.containerMenu.setCarried(ItemStack.EMPTY);
      }

      Debug.log(
         "autoterm",
         "+" + (System.currentTimeMillis() - TerminalBoard.openedAt()) + "ms SEND slot=" + click.slot() + " " + click.input() + " button=" + click.button()
      );
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private boolean enabledFor(TerminalType type) {
      return switch (1.$SwitchMap$com$notmeower$client$impl$dungeon$terminal$TerminalType[type.ordinal()]) {
         case 1 -> this.numbers.get();
         case 2 -> this.panes.get();
         case 3 -> this.rubix.get();
         case 4 -> this.startsWith.get();
         case 5 -> this.selectAll.get();
         case 6 -> this.melody.get();
         default -> throw new MatchException(null, null);
      };
   }

   public void paintSlot(GuiGraphicsExtractor graphics, Slot slot) {
      if (this.active() && this.highlight.get() && !this.highlighted.isEmpty()) {
         if (this.highlighted.contains(slot.index)) {
            graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, this.highlightColor.argb());
         }
      }
   }

   public boolean blocksManualClick(AbstractContainerScreen<?> screen) {
      return this.active()
         && this.blockManual.get()
         && TerminalBoard.open()
         && TerminalBoard.type() != null
         && this.enabledFor(TerminalBoard.type())
         && screen.getMenu().containerId == TerminalBoard.containerId();
   }

   @Override
   protected void onEnable() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.screen instanceof AbstractContainerScreen<?> container) {
         TerminalBoard.adopt(container.getTitle().getString(), container.getMenu().containerId, container.getMenu().getItems());
      }
   }

   @EventHandler
   private void onWorldUnload(WorldEvent$Unload event) {
      this.reset();
   }

   @Override
   protected void onDisable() {
      this.reset();
   }

   private void reset() {
      TerminalBoard.reset();
      this.highlighted.clear();
      this.lastMelodySlot = -1;
      this.lastMelodyAt = 0L;
      this.warnedAboutInvWalk = false;
      this.clicksSent = 0;
      this.tokens = 0.0;
      this.drainedAt = 0L;
      this.lastClickAt = 0L;
      this.clickJitter = 0L;
      this.firstClickJitter = 0L;
      this.firstClickAt = 0L;
      this.summarised = false;
      this.sessionStartAt = 0L;
      this.lastSessionType = null;
      this.reopenRegime = false;
      this.adaptiveBursting = false;
      this.lastTerminalOpenedAt = 0L;
      this.warnedAboutBurstDelay = false;
      this.burstJitter = 0L;
      this.sessionStartTicks = 0L;
      this.sessionRubixTarget = -1;
      this.burstAcked = -1;
      this.burstDropped = -1;
      this.servedBursts = 0;
      this.learnedDelay = 400L;
   }
}
