package com.notmeower.client.impl.events;

import com.notmeower.client.api.events.Event;
import com.notmeower.client.impl.macrocheck.core.Records$Kind;
import com.notmeower.client.impl.macrocheck.core.Records$LagState;
import com.notmeower.client.impl.macrocheck.core.Records.Confidence;
import com.notmeower.client.impl.macrocheck.core.Records.Outcome;
import com.notmeower.client.impl.macrocheck.core.Records.Phase;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Set;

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
public class MacroCheckEvent extends Event {
   private final int id;
   private final Phase phase;
   private final Confidence confidence;
   private final Set<Records$Kind> kinds;
   private final Outcome outcome;
   private final boolean reacted;
   private final boolean automating;
   private final String runner;
   private final Records$LagState lag;
   private final String summary;
   private final long openedAtMillis;

   public MacroCheckEvent(
      int id,
      Phase phase,
      Confidence confidence,
      Set<Records$Kind> kinds,
      Outcome outcome,
      boolean reacted,
      boolean automating,
      String runner,
      Records$LagState lag,
      String summary,
      long openedAtMillis
   ) {
      this.id = id;
      this.phase = phase;
      this.confidence = confidence;
      this.kinds = Set.copyOf(kinds);
      this.outcome = outcome;
      this.reacted = reacted;
      this.automating = automating;
      this.runner = runner;
      this.lag = lag;
      this.summary = summary;
      this.openedAtMillis = openedAtMillis;
   }

   public int id() {
      return this.id;
   }

   public Phase phase() {
      return this.phase;
   }

   public Confidence confidence() {
      return this.confidence;
   }

   public Set<Records$Kind> kinds() {
      return this.kinds;
   }

   public Outcome outcome() {
      return this.outcome;
   }

   public boolean reacted() {
      return this.reacted;
   }

   public boolean automating() {
      return this.automating;
   }

   public String runner() {
      return this.runner;
   }

   public Records$LagState lag() {
      return this.lag;
   }

   public String summary() {
      return this.summary;
   }

   public long openedAtMillis() {
      return this.openedAtMillis;
   }
}
