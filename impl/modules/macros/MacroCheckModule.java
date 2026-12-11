package com.notmeower.client.impl.modules.macros;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.events.MacroCheckEvent;
import com.notmeower.client.impl.macrocheck.core.Records$Kind;
import com.notmeower.client.impl.macrocheck.core.Records.Confidence;
import com.notmeower.client.impl.macrocheck.core.Records.Outcome;
import com.notmeower.client.impl.macrocheck.core.Records.Phase;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

public class MacroCheckModule extends Module {
   static final long GAP_MS = 10000L;
   private final BooleanSetting sound = this.register(new BooleanSetting("Sound", true).describe("Plays a sound with the warning."));
   private int lastId = -1;
   private long lastAlertAt = Long.MIN_VALUE;

   public MacroCheckModule() {
      super("Anti Macro Check", "Warns you while a macro runs if staff seem to be checking on you", Category.MACROS, -1);
      this.tag("staff", "failsafe", "macro check");
   }

   @Override
   public boolean onByDefault() {
      return true;
   }

   @EventHandler
   private void onCheck(MacroCheckEvent event) {
      if (event.phase() == Phase.CONCLUDED && event.confidence() != Confidence.POSSIBLE && event.automating()) {
         long now = System.currentTimeMillis();
         if (event.id() != this.lastId && (this.lastAlertAt == Long.MIN_VALUE || now - this.lastAlertAt >= 10000L)) {
            this.lastId = event.id();
            this.lastAlertAt = now;
            Toasts.warn(this.getName(), message(event));
            if (this.sound.get()) {
               Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 0.7F));
            }
         }
      }
   }

   static String message(MacroCheckEvent event) {
      String what = String.join(" and ", changes(event.kinds()));
      String runner = event.runner().isEmpty() ? "your macro" : event.runner();
      String line = capitalise(what) + " while " + runner + " was running.";
      return event.outcome() == Outcome.REVERTED
         ? line + " It was put straight back, which is how staff test for a reaction. Don't react."
         : line + " Staff may be checking on you.";
   }

   private static List<String> changes(Set<Records$Kind> kinds) {
      List<String> words = new ArrayList();
      if (kinds.contains(Records$Kind.TELEPORT)) {
         words.add("you were moved");
      }

      if (kinds.contains(Records$Kind.ROTATION) || kinds.contains(Records$Kind.LOOK_AT)) {
         words.add("your camera was turned");
      }

      if (kinds.contains(Records$Kind.SLOT)) {
         words.add("your held item was switched");
      }

      if (kinds.contains(Records$Kind.DM)) {
         words.add("you got a private message");
      }

      if (words.isEmpty()) {
         words.add("something changed");
      }

      return words;
   }

   private static String capitalise(String text) {
      return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
   }
}
