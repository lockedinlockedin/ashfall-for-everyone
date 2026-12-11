package com.notmeower.client.impl.utils;

import com.notmeower.client.commons.Logger;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;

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
public final class ConfigPaths {
   private ConfigPaths() {
   }

   public static Path root() {
      try {
         return FabricLoader.getInstance().getConfigDir().resolve("ashfall");
      } catch (LinkageError | RuntimeException var1) {
         return Path.of("build", "test-config", "ashfall");
      }
   }

   public static Path client() {
      return root().resolve("client");
   }

   public static Path accounts(String feature) {
      return root().resolve("accounts").resolve(feature);
   }

   public static Path dungeons(String feature) {
      return root().resolve("dungeons").resolve(feature);
   }

   public static Path macros(String feature) {
      return root().resolve("macros").resolve(feature);
   }

   public static Path movement(String feature) {
      return root().resolve("movement").resolve(feature);
   }

   public static Path mining(String feature) {
      return root().resolve("mining").resolve(feature);
   }

   public static Path skyblock(String feature) {
      return root().resolve("skyblock").resolve(feature);
   }

   public static Path render(String feature) {
      return root().resolve("render").resolve(feature);
   }

   public static Path cache(String feature) {
      return root().resolve("cache").resolve(feature);
   }

   public static Path internal(String feature) {
      return root().resolve("internal").resolve(feature);
   }

   public static Path diagnostics(String feature) {
      return root().resolve("diagnostics").resolve(feature);
   }

   public static void createLayout() {
      for (Path folder : List.of(
         client().resolve("Profiles"),
         accounts("AltManager").resolve("Imports"),
         cache("NEU"),
         cache("Skins"),
         dungeons("AutoP3"),
         dungeons("AutoRoutes"),
         dungeons("croesus"),
         dungeons("DbAura"),
         dungeons("Landings"),
         dungeons("Layouts"),
         dungeons("LegitAutoRoutes"),
         dungeons("NavPoints"),
         dungeons("Practice"),
         dungeons("PracticeMarks"),
         dungeons("Rooms"),
         dungeons("SecretWaypoints"),
         internal("Burst"),
         internal("ViaProxy"),
         macros("InventoryMacros"),
         mining("JadeQuest"),
         render("RunStats"),
         skyblock("FairySouls")
      )) {
         try {
            Files.createDirectories(folder);
         } catch (IOException var4) {
            Logger.error("could not create config folder, path=" + folder + ", error=" + var4.getMessage());
         }
      }
   }

   public static void migrateLegacyLayout() {
      Path old = root();
      migrateFile(old.resolve("config.json"), client().resolve("config.json"));
      migrateDirectory(old.resolve("profiles"), client().resolve("Profiles"));
      Path alts = accounts("AltManager");
      migrateFile(old.resolve("alts.json"), alts.resolve("alts.json"));
      migrateFile(old.resolve("alts.key"), alts.resolve("alts.key"));
      migrateDirectory(old.resolve("alt-imports"), alts.resolve("Imports"));
      migrateDirectory(old.resolve("waypoints"), dungeons("DbAura"));
      migrateFile(old.resolve("navpoints.json"), dungeons("NavPoints").resolve("navpoints.json"));
      migrateDirectory(old.resolve("landings"), dungeons("Landings"));
      migrateFile(old.resolve("routes-legacy.json"), dungeons("AutoRoutes").resolve("Legacy").resolve("routes.json"));
      migrateDirectory(old.resolve("routes-legacy"), dungeons("AutoRoutes").resolve("Legacy").resolve("Routes"));
      migrateFile(old.resolve("inventory-macros.json"), macros("InventoryMacros").resolve("config.json"));
      migrateFile(old.resolve("fairysouls.json"), skyblock("FairySouls").resolve("collected.json"));
      migrateFile(old.resolve("jade-keepers.json"), mining("JadeQuest").resolve("keepers.json"));
      migrateFile(old.resolve("stats.json"), render("RunStats").resolve("stats.json"));
      migrateFile(old.resolve("burst-answers.json"), internal("Burst").resolve("answers.json"));
      migrateFile(old.resolve("mixins-off.txt"), internal("Mixins").resolve("disabled.txt"));
      migrateDirectory(old.resolve("neu"), cache("NEU"));
      migrateDirectory(old.resolve("skins"), cache("Skins"));
      migrateDirectory(old.resolve("packetlog"), diagnostics("PacketLog"));
      migrateFile(old.resolve("pathdebug.log"), diagnostics("Pathfinding").resolve("pathdebug.log"));
      migrateFile(old.resolve("tick-audit.log"), diagnostics("TickAudit").resolve("tick-audit.log"));

      try {
         Files.deleteIfExists(old.resolve("skyblock-items.txt"));
      } catch (IOException var3) {
         Logger.warn("config migration could not remove obsolete skyblock-items.txt: " + var3.getMessage());
      }
   }

   public static boolean migrateFile(Path old, Path current) {
      if (Files.isRegularFile(old, new LinkOption[0]) && !Files.exists(current, new LinkOption[0])) {
         try {
            Files.createDirectories(current.getParent());
            Files.move(old, current, StandardCopyOption.ATOMIC_MOVE);
            return true;
         } catch (IOException var5) {
            try {
               Files.move(old, current);
               return true;
            } catch (IOException var4) {
               Logger.error("config migration failed, from=" + old + ", to=" + current + ", error=" + var4.getMessage());
               return false;
            }
         }
      } else {
         return false;
      }
   }

   public static boolean migrateDirectory(Path old, Path current) {
      if (!Files.isDirectory(old, new LinkOption[0])) {
         return false;
      } else {
         try {
            if (!Files.exists(current, new LinkOption[0])) {
               Files.createDirectories(current.getParent());

               try {
                  Files.move(old, current, StandardCopyOption.ATOMIC_MOVE);
               } catch (IOException var11) {
                  Files.move(old, current);
               }

               return true;
            } else {
               Stream<Path> paths = Files.walk(old);

               try {
                  for (Path source : paths.sorted().toList()) {
                     Path relative = old.relativize(source);
                     Path target = current.resolve(relative);
                     if (Files.isDirectory(source, new LinkOption[0])) {
                        Files.createDirectories(target);
                     } else if (!Files.exists(target, new LinkOption[0])) {
                        Files.move(source, target);
                     }
                  }
               } catch (Throwable var14) {
                  if (paths != null) {
                     try {
                        paths.close();
                     } catch (Throwable var10) {
                        var14.addSuppressed(var10);
                     }
                  }

                  throw var14;
               }

               if (paths != null) {
                  paths.close();
               }

               paths = Files.walk(old);

               try {
                  for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                     if (Files.isDirectory(path, new LinkOption[0])) {
                        Stream<Path> entries = Files.list(path);

                        try {
                           if (entries.findAny().isEmpty()) {
                              Files.deleteIfExists(path);
                           }
                        } catch (Throwable var12) {
                           if (entries != null) {
                              try {
                                 entries.close();
                              } catch (Throwable var9) {
                                 var12.addSuppressed(var9);
                              }
                           }

                           throw var12;
                        }

                        if (entries != null) {
                           entries.close();
                        }
                     }
                  }
               } catch (Throwable var13) {
                  if (paths != null) {
                     try {
                        paths.close();
                     } catch (Throwable var8) {
                        var13.addSuppressed(var8);
                     }
                  }

                  throw var13;
               }

               if (paths != null) {
                  paths.close();
               }

               return true;
            }
         } catch (IOException var15) {
            Logger.error("config migration failed, from=" + old + ", to=" + current + ", error=" + var15.getMessage());
            return false;
         }
      }
   }
}
