package com.notmeower.client.render.threed;

import com.notmeower.client.commons.Logger;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.Entity;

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
public final class EntityMarks {
   public static volatile float outlineRadius = 2.0F;
   public static volatile int outlineStyle;
   public static volatile int glowColour;
   private static final List<EntityMarks.Source> SOURCES = new CopyOnWriteArrayList();
   private static Entity askedFor;
   private static EntityMarks.Look askedLook;
   private static final Class<?> CULLABLE;
   private static final MethodHandle FORCE_VISIBLE;

   public static float glowRadius() {
      return switch (outlineStyle) {
         case 1 -> 10.0F;
         case 2 -> 28.0F;
         default -> 0.0F;
      };
   }

   private EntityMarks() {
   }

   public static void register(EntityMarks.Source source) {
      SOURCES.add(source);
   }

   public static EntityMarks.Look look(Entity entity) {
      for (EntityMarks.Source source : SOURCES) {
         EntityMarks.Look look = source.look(entity);
         if (look != null) {
            return look;
         }
      }

      return null;
   }

   public static EntityMarks.Look of(Object state) {
      return state instanceof EntityMarks.MarkedState marked ? marked.ashfall$look() : null;
   }

   public static EntityMarks.Look lookBeforeExtract(Entity entity) {
      EntityMarks.Look look = look(entity);
      askedFor = entity;
      askedLook = look;
      return look;
   }

   public static EntityMarks.Look lookForExtract(Entity entity) {
      if (entity == askedFor) {
         EntityMarks.Look look = askedLook;
         askedFor = null;
         askedLook = null;
         return look;
      } else {
         return look(entity);
      }
   }

   public static void keepVisible(Entity entity) {
      if (FORCE_VISIBLE != null && CULLABLE.isInstance(entity)) {
         try {
            FORCE_VISIBLE.invokeExact(entity);
         } catch (Throwable var2) {
         }
      }
   }

   static {
      Class<?> cullable = null;
      MethodHandle forceVisible = null;
      if (FabricLoader.getInstance().isModLoaded("entityculling")) {
         try {
            cullable = Class.forName("dev.tr7zw.entityculling.versionless.access.Cullable");
            forceVisible = MethodHandles.publicLookup()
               .findVirtual(cullable, "setTimeout", MethodType.methodType(void.class))
               .asType(MethodType.methodType(void.class, Object.class));
         } catch (LinkageError | ReflectiveOperationException var3) {
            cullable = null;
            forceVisible = null;
            Logger.error("entity culling found but its visibility hook was not, error=" + var3.getClass().getSimpleName());
         }
      }

      CULLABLE = cullable;
      FORCE_VISIBLE = forceVisible;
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
   public record Look(int argb, boolean highlight, boolean highlightFill, boolean chams, int chamsTint, int material, int colour, int colour2) {
      public Look(int argb, boolean highlight, boolean highlightFill, boolean chams, int chamsTint) {
         this(argb, highlight, highlightFill, chams, chamsTint, 0, 0, 0);
      }

      public int outline() {
         return this.highlight ? 0xFF000000 | this.argb & 16777215 : 0;
      }

      public int fill() {
         return this.highlight && this.highlightFill ? this.argb : 0;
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
   public interface MarkedState {
      EntityMarks.Look ashfall$look();

      void ashfall$setLook(EntityMarks.Look var1);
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
   public interface Source {
      EntityMarks.Look look(Entity var1);
   }
}
