package com.notmeower.client.api.events;

import com.mojang.blaze3d.systems.RenderSystem;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.hooks.Presence;
import com.notmeower.client.render.FrameProfiler;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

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
public class EventBus {
   private static String dispatching;
   private final List<Object> listeners = new CopyOnWriteArrayList();
   private static final Map<Class<?>, Method[]> declaredHandlers = new ConcurrentHashMap();
   private volatile Map<Class<?>, EventBus.Handler[]> resolved = new ConcurrentHashMap();
   private static final Set<String> reported = ConcurrentHashMap.newKeySet();

   public static String dispatching() {
      return dispatching;
   }

   public void register(Object listener) {
      if (!this.listeners.contains(listener)) {
         this.listeners.add(listener);
         this.resolved = new ConcurrentHashMap();
      }
   }

   public void unregister(Object listener) {
      if (this.listeners.remove(listener)) {
         this.resolved = new ConcurrentHashMap();
      }
   }

   public <T extends Event> T post(T event) {
      if (Presence.inert()) {
         return event;
      } else {
         Map<Class<?>, EventBus.Handler[]> table = this.resolved;
         Class<?> type = event.getClass();
         EventBus.Handler[] handlers = (EventBus.Handler[])table.get(type);
         if (handlers == null) {
            handlers = this.resolve(type);
            table.put(type, handlers);
         }

         boolean onRenderThread = RenderSystem.isOnRenderThread();

         for (EventBus.Handler handler : handlers) {
            try {
               long started = FrameProfiler.cpuBegin();
               if (onRenderThread) {
                  String outer = dispatching;
                  dispatching = handler.label();

                  try {
                     handler.method().invoke(handler.listener(), event);
                  } finally {
                     dispatching = outer;
                  }
               } else {
                  handler.method().invoke(handler.listener(), event);
               }

               FrameProfiler.cpuEnd(handler.label(), started);
            } catch (ReflectiveOperationException var17) {
               Throwable cause = (Throwable)(var17 instanceof InvocationTargetException wrapped && wrapped.getCause() != null ? wrapped.getCause() : var17);
               String listener = handler.listener().getClass().getSimpleName();
               if (reported.add(listener + "." + handler.method().getName() + ":" + cause.getClass().getName())) {
                  Logger.error("event failed, listener=" + listener + ", handler=" + handler.method().getName() + ", error=" + cause + at(cause));
               }
            }
         }

         return event;
      }
   }

   private static String at(Throwable cause) {
      for (StackTraceElement frame : cause.getStackTrace()) {
         if (frame.getClassName().startsWith("com.notmeower.")) {
            return " at "
               + frame.getClassName().substring(frame.getClassName().lastIndexOf(46) + 1)
               + "."
               + frame.getMethodName()
               + "("
               + frame.getFileName()
               + ":"
               + frame.getLineNumber()
               + ")";
         }
      }

      return "";
   }

   private EventBus.Handler[] resolve(Class<?> eventType) {
      List<EventBus.Handler> found = new ArrayList();

      for (Object listener : this.listeners) {
         for (Method method : handlersOf(listener.getClass())) {
            if (method.getParameterTypes()[0].isAssignableFrom(eventType)) {
               found.add(new EventBus.Handler(listener, method, listener.getClass().getSimpleName()));
            }
         }
      }

      return (EventBus.Handler[])found.toArray(new EventBus.Handler[0]);
   }

   private static Method[] handlersOf(Class<?> listenerType) {
      return (Method[])declaredHandlers.computeIfAbsent(
         listenerType,
         type -> {
            List<Method> found = new ArrayList();
            int rewritten = 0;

            for (Method method : type.getDeclaredMethods()) {
               if (method.isAnnotationPresent(EventHandler.class)) {
                  if (method.getParameterCount() != 1) {
                     rewritten++;
                  } else {
                     method.setAccessible(true);
                     found.add(method);
                  }
               }
            }

            if (rewritten > 0) {
               Logger.error(
                  "event bus: "
                     + type.getSimpleName()
                     + " has "
                     + rewritten
                     + " handler(s) the release build rewrote and "
                     + found.size()
                     + " it can call; the rewritten ones never run"
               );
            }

            return (Method[])found.toArray(new Method[0]);
         }
      );
   }

   public static int handlerCount(Class<?> type) {
      return handlersOf(type).length;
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
   private record Handler(Object listener, Method method, String label) {
   }
}
