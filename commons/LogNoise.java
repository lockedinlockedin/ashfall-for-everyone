package com.notmeower.client.commons;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Map$Entry;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.Filter.Result;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.filter.AbstractFilter;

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
public final class LogNoise {
   private static final String[] DROP = new String[]{
      "Requested creation of existing team",
      "Received packet for unknown team",
      "Failed to verify signature on property",
      "Malformed signature encoding on property",
      "Profile contained invalid signature for textures property"
   };
   private static boolean installed;

   private LogNoise() {
   }

   public static void install() {
      if (!installed) {
         installed = true;

         try {
            if (!(LogManager.getContext(false) instanceof LoggerContext context)) {
               Logger.warn("log noise: the logger is not log4j-core, so nothing is filtered");
               return;
            }

            Configuration configuration = context.getConfiguration();
            LogNoise.Filter filter = new LogNoise.Filter();
            configuration.getRootLogger().addFilter(filter);

            for (Map$Entry<String, LoggerConfig> entry : configuration.getLoggers().entrySet()) {
               entry.getValue().addFilter(filter);
            }
         } catch (LinkageError | RuntimeException var5) {
            Logger.error("log noise: filter not installed: " + var5);
         }
      }
   }

   static boolean drops(String format) {
      if (format == null) {
         return false;
      } else {
         for (String prefix : DROP) {
            if (format.startsWith(prefix)) {
               return true;
            }
         }

         return false;
      }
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
   private static final class Filter extends AbstractFilter {
      Filter() {
         super(Result.DENY, Result.NEUTRAL);
      }

      public Result filter(LogEvent event) {
         return event.getMessage() != null && LogNoise.drops(event.getMessage().getFormat()) ? this.onMatch : this.onMismatch;
      }
   }
}
