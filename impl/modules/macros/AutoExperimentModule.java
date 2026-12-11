package com.notmeower.client.impl.modules.macros;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.events.ContainerSlotEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.utils.InvActions;
import com.notmeower.client.impl.utils.PingTracker;
import com.notmeower.client.impl.utils.ServerClock;
import com.notmeower.client.impl.utils.SuperpairsSolver;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

public class AutoExperimentModule extends Module {
   public static final String DEBUG = "autoexperiment";
   static final int INSTRUCTION_SLOT = 49;
   static final String REMEMBER_PATTERN = "Remember the pattern!";
   static final String TIMER_PREFIX = "Timer: ";
   static final String CHRONOMATRON_TITLE = "Chronomatron (";
   static final String ULTRASEQUENCER_TITLE = "Ultrasequencer (";
   static final String SUPERPAIRS_TITLE = "Superpairs (";
   static final String METAPHYSICAL = "(Metaphysical)";
   private static final String[] SINGLE_ROW = new String[]{"(High)", "(Grand)", "(Supreme)"};
   private static final int CHRONOMATRON_FIRST_SLOT = 17;
   private static final int CHRONOMATRON_LAST_SLOT = 34;
   private static final int CHRONOMATRON_LAST_SLOT_SHORT = 25;
   private static final int ULTRASEQUENCER_FIRST_SLOT = 9;
   private static final int ULTRASEQUENCER_LAST_SLOT = 44;
   static final int CHRONOMATRON_MAX_REWARD_CHAIN = 15;
   static final int ULTRASEQUENCER_MAX_REWARD_SERIES = 20;
   static final int CHRONOMATRON_BONUS_CHAIN = 9;
   static final int CHRONOMATRON_BONUS_CHAIN_META = 12;
   static final int ULTRASEQUENCER_BONUS_SERIES = 7;
   static final int ULTRASEQUENCER_BONUS_SERIES_META = 9;
   public static AutoExperimentModule I;
   private final BooleanSetting autoChronomatron = this.register(
      new BooleanSetting("Auto Chronomatron", true).describe("Plays the Chronomatron experiment for you.")
   );
   private final BooleanSetting autoUltrasequencer = this.register(
      new BooleanSetting("Auto Ultrasequencer", true).describe("Plays the Ultrasequencer experiment for you.")
   );
   private final BooleanSetting autoSuperpairs = this.register(
      new BooleanSetting("Auto Superpairs", true).describe("Plays the Superpairs matching game for you.")
   );
   private final BooleanSetting stopAtMaxBonus = this.register(
      new BooleanSetting("Stop at max bonus clicks", true).describe("Stops once the bonus rounds are done.")
   );
   private final NumberSetting serums = this.register(
      new NumberSetting("Serums Consumed", 0.0, 0.0, 3.0, 1.0).describe("How many serums you've used. This changes how many rounds there are.")
   );
   private final NumberSetting clickDelay = this.register(
      new NumberSetting("Experiment Click Delay", 150.0, 50.0, 250.0, 1.0, "ms")
         .describe("Minimum time between clicks. Raise it if you have high ping or the server is lagging.")
   );
   private final List<Integer> chronomatronSlots = new ArrayList();
   private final Map<Integer, Integer> ultrasequencerCounts = new LinkedHashMap();
   private final SuperpairsSolver superpairs = new SuperpairsSolver();
   private AutoExperimentModule.State chronomatronState = AutoExperimentModule.State.REMEMBER;
   private AutoExperimentModule.State ultrasequencerState = AutoExperimentModule.State.REMEMBER;
   private int chronomatronChainIndex;
   private int chronomatronCurrentSlot;
   private int chronomatronNextClick;
   private int ultrasequencerNextSlot = -1;
   private long nextClickTime;
   private long lastClickTime;
   private boolean pausedForLag;
   private int lastSyncId = -1;
   private String lastTitle = "";
   private int loggedBoard = -1;

   public AutoExperimentModule() {
      super("Auto Experiment", "Simple macro for enchanting dailies", Category.MACROS, -1);
      I = this;
   }

   @Override
   protected void onEnable() {
      this.reset();
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.screen != null && self.containerMenu instanceof ChestMenu container) {
         String var10 = minecraft.screen.getTitle().getString();
         this.remember(var10, container.containerId);
         double serverTps = ServerClock.tps(2000L);
         double stallThreshold = serverTps > 0.0 ? Math.max(150.0, 2500.0 / serverTps) : 150.0;
         if (ServerClock.pinging() && ServerClock.msSinceTick() > stallThreshold) {
            this.pausedForLag = true;
         } else {
            if (this.pausedForLag) {
               this.nextClickTime = System.currentTimeMillis() + this.adaptiveClickDelay();
               this.pausedForLag = false;
            }

            if (this.autoChronomatron.get() && var10.startsWith("Chronomatron (")) {
               this.tickChronomatron(minecraft, container);
            } else if (this.autoUltrasequencer.get() && var10.startsWith("Ultrasequencer (")) {
               this.tickUltrasequencer(minecraft, container);
            } else if (this.autoSuperpairs.get() && var10.startsWith("Superpairs (")) {
               this.tickSuperpairs(minecraft, container);
            } else {
               this.reset();
            }
         }
      } else {
         this.reset();
      }
   }

   @EventHandler
   private void onSlot(ContainerSlotEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.screen != null && event.menu() == self.containerMenu) {
         onSlotUpdate(event.menu().containerId, minecraft.screen.getTitle().getString(), event.slot(), event.stack());
      }
   }

   static void onSlotUpdate(int containerId, String title, int slotId, ItemStack stack) {
      AutoExperimentModule module = I;
      if (module != null && module.isEnabled() && module.autoChronomatron.get()) {
         if (title.startsWith("Chronomatron (")) {
            module.remember(title, containerId);
            int lastSlot = isSingleRow(title) ? 25 : 34;
            if (slotId >= 17 && slotId <= lastSlot || slotId == 49) {
               if (slotId == 49) {
                  module.onInstruction(stack.getHoverName().getString());
               } else {
                  module.recordSlot(slotId, stack.hasFoil());
               }
            }
         }
      }
   }

   void recordSlot(int slot, boolean foil) {
      if (this.chronomatronState == AutoExperimentModule.State.REMEMBER) {
         if (this.chronomatronCurrentSlot == 0) {
            if (foil) {
               this.rememberChronomatronSlot(slot);
               this.chronomatronCurrentSlot = slot;
            }
         } else if (this.chronomatronCurrentSlot == slot && !foil) {
            this.chronomatronCurrentSlot = 0;
         }
      }
   }

   private void remember(String title, int containerId) {
      if (containerId != this.lastSyncId || !title.equals(this.lastTitle)) {
         this.reset();
         this.lastSyncId = containerId;
         this.lastTitle = title;
      }
   }

   private void tickChronomatron(Minecraft minecraft, ChestMenu container) {
      String instruction = slotName(container, 49);
      switch (this.chronomatronState) {
         case WAIT:
            if (instruction.startsWith("Timer: ")) {
               this.startChronomatronClicking();
            }
            break;
         case SHOW:
            if (instruction.startsWith("Timer: ")) {
               this.clickChronomatron(minecraft, container);
            }
         case STOPPED:
         default:
            break;
         case END:
            this.endOfRound(instruction, this::startNextChronomatronRound, this::resetChronomatron);
      }
   }

   private void onInstruction(String instruction) {
      switch (this.chronomatronState) {
         case WAIT:
            if (instruction.startsWith("Timer: ")) {
               this.startChronomatronClicking();
            }
            break;
         case END:
            this.endOfRound(instruction, this::startNextChronomatronRound, this::resetChronomatron);
      }
   }

   private void endOfRound(String instruction, Runnable next, Runnable giveUp) {
      if (!instruction.startsWith("Timer: ")) {
         if ("Remember the pattern!".equals(instruction)) {
            next.run();
         } else {
            giveUp.run();
         }
      }
   }

   private void rememberChronomatronSlot(int slot) {
      if (this.chronomatronChainIndex < this.chronomatronSlots.size()) {
         if ((Integer)this.chronomatronSlots.get(this.chronomatronChainIndex) == slot) {
            this.chronomatronChainIndex++;
         }
      } else {
         this.chronomatronSlots.add(slot);
         this.chronomatronState = AutoExperimentModule.State.WAIT;
      }
   }

   private void clickChronomatron(Minecraft minecraft, ChestMenu container) {
      if (this.chronomatronNextClick < this.chronomatronSlots.size() && this.readyToClick()) {
         int slot = (Integer)this.chronomatronSlots.get(this.chronomatronNextClick);
         if (!validSlot(container, slot)) {
            this.resetChronomatron();
         } else {
            this.click(minecraft, container, slot);
            this.chronomatronNextClick++;
            if (this.chronomatronNextClick >= this.chronomatronSlots.size()) {
               if (this.chronomatronSlots.size() >= this.chronomatronStopChain(this.lastTitle)) {
                  this.stopExperiment(minecraft);
               } else {
                  this.chronomatronState = AutoExperimentModule.State.END;
               }
            }
         }
      }
   }

   private void startChronomatronClicking() {
      this.chronomatronState = AutoExperimentModule.State.SHOW;
      this.scheduleNextClick();
   }

   private void startNextChronomatronRound() {
      this.chronomatronChainIndex = 0;
      this.chronomatronCurrentSlot = 0;
      this.chronomatronNextClick = 0;
      this.chronomatronState = AutoExperimentModule.State.REMEMBER;
   }

   private void resetChronomatron() {
      this.chronomatronSlots.clear();
      this.chronomatronChainIndex = 0;
      this.chronomatronCurrentSlot = 0;
      this.chronomatronNextClick = 0;
      this.chronomatronState = AutoExperimentModule.State.REMEMBER;
   }

   private void tickUltrasequencer(Minecraft minecraft, ChestMenu container) {
      String instruction = slotName(container, 49);
      switch (this.ultrasequencerState) {
         case REMEMBER:
            if ("Remember the pattern!".equals(instruction)) {
               this.rememberUltrasequencer(container);
            } else if (instruction.startsWith("Timer: ") && this.ultrasequencerNextSlot != -1) {
               this.startUltrasequencerClicking();
            }
         case WAIT:
         case STOPPED:
         default:
            break;
         case SHOW:
            if (instruction.startsWith("Timer: ")) {
               this.clickUltrasequencer(minecraft, container);
            }
            break;
         case END:
            this.endOfRound(instruction, this::resetUltrasequencer, this::reset);
      }
   }

   void rememberUltrasequencer(ChestMenu container) {
      this.ultrasequencerCounts.clear();
      this.ultrasequencerNextSlot = -1;

      for (int slot = 9; slot <= 44; slot++) {
         if (validSlot(container, slot)) {
            ItemStack stack = container.getSlot(slot).getItem();
            String name = stack.getHoverName().getString();
            if (isNumber(name)) {
               this.ultrasequencerCounts.put(slot, stack.getCount());
               if ("1".equals(name)) {
                  this.ultrasequencerNextSlot = slot;
               }
            }
         }
      }

      this.ultrasequencerState = AutoExperimentModule.State.REMEMBER;
   }

   private void clickUltrasequencer(Minecraft minecraft, ChestMenu container) {
      if (this.ultrasequencerNextSlot != -1 && this.readyToClick()) {
         this.click(minecraft, container, this.ultrasequencerNextSlot);
         int wanted = (Integer)this.ultrasequencerCounts.getOrDefault(this.ultrasequencerNextSlot, 0) + 1;
         int completed = this.ultrasequencerCounts.size();
         this.ultrasequencerNextSlot = nextByCount(this.ultrasequencerCounts, wanted);
         if (this.ultrasequencerNextSlot == -1) {
            if (completed >= this.ultrasequencerStopSeries(this.lastTitle)) {
               this.stopExperiment(minecraft);
            } else {
               this.ultrasequencerState = AutoExperimentModule.State.END;
            }
         }
      }
   }

   static int nextByCount(Map<Integer, Integer> counts, int wanted) {
      for (Map$Entry<Integer, Integer> entry : counts.entrySet()) {
         if (entry.getValue() == wanted) {
            return entry.getKey();
         }
      }

      return -1;
   }

   private void startUltrasequencerClicking() {
      this.ultrasequencerState = AutoExperimentModule.State.SHOW;
      this.scheduleNextClick();
   }

   private void resetUltrasequencer() {
      this.ultrasequencerCounts.clear();
      this.ultrasequencerState = AutoExperimentModule.State.REMEMBER;
      this.ultrasequencerNextSlot = -1;
   }

   private void tickSuperpairs(Minecraft minecraft, ChestMenu container) {
      Map<Integer, String> area = this.superpairsArea(container);
      String back = SuperpairsSolver.cardBack(area);
      if (back != null) {
         Set<Integer> faceDown = new LinkedHashSet();

         for (Map$Entry<Integer, String> entry : area.entrySet()) {
            if (back.equals(entry.getValue())) {
               faceDown.add(entry.getKey());
            } else {
               this.superpairs.reveal(entry.getKey(), entry.getValue());
            }
         }

         List<Integer> turn = this.superpairs.turn();
         if (turn.size() >= 2) {
            this.resolveSuperpairsTurn(turn, faceDown);
         } else if (turn.size() != 1 || !faceDown.contains(turn.get(0))) {
            if (this.readyToClick()) {
               int slot = this.superpairs.nextClick(faceDown);
               if (slot != -1) {
                  this.click(minecraft, container, slot);
                  this.superpairs.clicked(slot);
               }
            }
         }
      }
   }

   private void resolveSuperpairsTurn(List<Integer> turn, Set<Integer> faceDown) {
      int first = (Integer)turn.get(0);
      int second = (Integer)turn.get(1);
      boolean firstDown = faceDown.contains(first);
      boolean secondDown = faceDown.contains(second);
      if (firstDown && secondDown) {
         this.superpairs.endTurn();
         Debug.log("autoexperiment", "superpairs miss " + first + " " + second);
      } else if (!firstDown && !secondDown) {
         this.superpairs.markSolved(first, second);
         this.superpairs.endTurn();
         Debug.log("autoexperiment", "superpairs pair " + first + " " + second);
      }
   }

   private Map<Integer, String> superpairsArea(ChestMenu container) {
      Map<Integer, String> area = new LinkedHashMap();
      int interior = Math.min(container.getRowCount() * 9, container.slots.size());
      int last = Math.max(0, interior - 9);

      for (int slot = 0; slot < last; slot++) {
         ItemStack stack = container.getSlot(slot).getItem();
         if (!stack.isEmpty()) {
            area.put(slot, stack.getHoverName().getString());
         }
      }

      if (!area.isEmpty() && this.loggedBoard != container.containerId) {
         this.loggedBoard = container.containerId;
         Debug.log("autoexperiment", "superpairs board " + area.size() + " slots, back=" + SuperpairsSolver.cardBack(area));
      }

      return area;
   }

   private void click(Minecraft minecraft, ChestMenu container, int slot) {
      if (minecraft.gameMode != null) {
         InvActions.clickRaw(container.containerId, slot, ContainerInput.PICKUP);
         this.scheduleNextClick();
         Debug.log("autoexperiment", "clicked slot " + slot);
      }
   }

   private void stopExperiment(Minecraft minecraft) {
      this.chronomatronState = AutoExperimentModule.State.STOPPED;
      this.ultrasequencerState = AutoExperimentModule.State.STOPPED;
      if (minecraft.screen != null) {
         minecraft.screen.onClose();
      }

      Debug.chat("autoexperiment", "stopped at the bonus cap");
   }

   private boolean readyToClick() {
      long now = System.currentTimeMillis();
      return now >= this.nextClickTime && (this.lastClickTime == 0L || now - this.lastClickTime >= this.adaptiveClickDelay());
   }

   private long adaptiveClickDelay() {
      long delay = Math.max(0L, (long)this.clickDelay.get());
      int ping = PingTracker.currentMs();
      if (ping >= 0) {
         delay = Math.max(delay, ping + 50L);
      }

      double tps = ServerClock.tps(2000L);
      if (tps > 0.0) {
         delay = Math.max(delay, (long)Math.ceil(2000.0 / tps));
      }

      return delay;
   }

   private void scheduleNextClick() {
      this.lastClickTime = System.currentTimeMillis();
      this.nextClickTime = this.lastClickTime + this.adaptiveClickDelay();
   }

   void reset() {
      this.resetChronomatron();
      this.resetUltrasequencer();
      this.superpairs.reset();
      this.loggedBoard = -1;
      this.nextClickTime = 0L;
      this.lastClickTime = 0L;
      this.pausedForLag = false;
      this.lastSyncId = -1;
      this.lastTitle = "";
   }

   int chronomatronStopChain(String title) {
      if (!this.stopAtMaxBonus.get()) {
         return 15;
      } else {
         int target = title.endsWith("(Metaphysical)") ? 12 : 9;
         return Math.max(1, target - this.serumReduction());
      }
   }

   int ultrasequencerStopSeries(String title) {
      if (!this.stopAtMaxBonus.get()) {
         return 20;
      } else {
         int target = title.endsWith("(Metaphysical)") ? 9 : 7;
         return Math.max(1, target - this.serumReduction());
      }
   }

   int serumReduction() {
      return Math.max(0, Math.min(3, (int)this.serums.get()));
   }

   static boolean isSingleRow(String title) {
      for (String suffix : SINGLE_ROW) {
         if (title.endsWith(suffix)) {
            return true;
         }
      }

      return false;
   }

   static boolean isNumber(String value) {
      if (value.isEmpty()) {
         return false;
      } else {
         for (int i = 0; i < value.length(); i++) {
            if (!Character.isDigit(value.charAt(i))) {
               return false;
            }
         }

         return true;
      }
   }

   private static boolean validSlot(ChestMenu container, int slot) {
      return slot >= 0 && slot < container.slots.size();
   }

   private static String slotName(ChestMenu container, int slot) {
      return validSlot(container, slot) ? container.getSlot(slot).getItem().getHoverName().getString() : "";
   }

   List<Integer> chain() {
      return List.copyOf(this.chronomatronSlots);
   }

   AutoExperimentModule.State chronomatronState() {
      return this.chronomatronState;
   }

   void feedInstruction(String instruction) {
      this.onInstruction(instruction);
   }

   void feedSlot(int slot, boolean lit) {
      this.recordSlot(slot, lit);
   }

   int replayNext() {
      if (this.chronomatronState == AutoExperimentModule.State.SHOW && this.chronomatronNextClick < this.chronomatronSlots.size()) {
         int slot = (Integer)this.chronomatronSlots.get(this.chronomatronNextClick++);
         if (this.chronomatronNextClick >= this.chronomatronSlots.size()) {
            this.chronomatronState = AutoExperimentModule.State.END;
         }

         return slot;
      } else {
         return -1;
      }
   }

   static enum State {
      REMEMBER,
      WAIT,
      SHOW,
      STOPPED,
      END;
   }
}
