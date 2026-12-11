package com.notmeower.client.etherpath.nav;

import com.notmeower.client.etherpath.nav.NavPlanner.Search;
import com.notmeower.client.etherpath.plan.PathStep;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinPool$ForkJoinWorkerThreadFactory;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Predicate;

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
public final class NavPlanner {
   private static final ExecutorService THREAD = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("ashfall-nav").daemon(true).priority(3).factory());
   static final int SEARCH_THREADS = Math.max(2, Math.min(8, Runtime.getRuntime().availableProcessors() / 3));
   private static final ForkJoinPool SEARCH = new ForkJoinPool(
      SEARCH_THREADS, new NavPlanner.SearchThreads(), null, false, 0, SEARCH_THREADS, 1, new NavPlanner.SearchThreads(), 60L, TimeUnit.SECONDS
   );
   private static volatile int ticket;
   private static volatile int arrivedFor = -1;
   private static volatile NavPlanner.Result arrived;
   private static Consumer<NavPlanner.Result> deliver;
   private static volatile int running = -1;

   public static void inPool(Runnable job) {
      SEARCH.submit(job).join();
   }

   private NavPlanner() {
   }

   public static boolean busy() {
      return deliver != null;
   }

   public static int submit(Search search, Consumer<NavPlanner.Result> onDone) {
      int mine = ++ticket;
      deliver = onDone;
      arrived = null;
      THREAD.execute(() -> {
         running = mine;
         NavPlanner.Result result = null;
         Throwable fatal = null;

         try {
            Callable<NavPlanner.Result> job = () -> search.run();
            result = (NavPlanner.Result)SEARCH.submit(job).join();
         } catch (StackOverflowError | RuntimeException var9) {
            result = NavPlanner.Result.failed("the search failed: " + var9);
         } catch (Throwable var10) {
            result = NavPlanner.Result.failed("the search failed: " + var10);
            fatal = var10;
         } finally {
            arrived = result;
            arrivedFor = mine;
            running = -1;
         }

         if (fatal instanceof Error error) {
            throw error;
         }
      });
      return mine;
   }

   public static void cancel(int mine) {
      if (mine == ticket) {
         ticket++;
         deliver = null;
         arrived = null;
      }
   }

   public static void cancel() {
      cancel(ticket);
   }

   public static boolean abandoned() {
      int now = running;
      return now >= 0 && now != ticket;
   }

   public static void tick() {
      Consumer<NavPlanner.Result> waiting = deliver;
      if (waiting != null && arrivedFor == ticket) {
         NavPlanner.Result result = arrived;
         arrived = null;
         deliver = null;
         if (result != null) {
            waiting.accept(result);
         }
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
   public record Result(List<PathStep> steps, String failure) {
      public static NavPlanner.Result of(List<PathStep> steps) {
         return new NavPlanner.Result(steps, null);
      }

      public static NavPlanner.Result failed(String why) {
         return new NavPlanner.Result(List.of(), why);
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
   private static final class SearchThreads implements ForkJoinPool$ForkJoinWorkerThreadFactory, Predicate<ForkJoinPool> {
      @Override
      public ForkJoinWorkerThread newThread(ForkJoinPool pool) {
         ForkJoinWorkerThread thread = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
         thread.setName("ashfall-nav-search-" + thread.getPoolIndex());
         thread.setDaemon(true);
         thread.setPriority(3);
         thread.setContextClassLoader(NavPlanner.class.getClassLoader());
         return thread;
      }

      public boolean test(ForkJoinPool pool) {
         return true;
      }
   }
}
