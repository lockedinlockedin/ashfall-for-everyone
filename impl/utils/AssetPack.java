package com.notmeower.client.impl.utils;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.landing.LandingPack;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.FilePackResources.FileResourcesSupplier;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.server.packs.repository.Pack.Metadata;
import net.minecraft.server.packs.repository.Pack.Position;
import net.minecraft.world.flag.FeatureFlagSet;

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
public final class AssetPack {
   public static final String NAME = LandingPack.id("assets") + ".bin";
   private static final String PACK_ID = "ashfall_assets";
   private static Path openedFile;
   private static long openedSize;
   private static FileTime openedModified;
   private static ZipFile zip;

   private AssetPack() {
   }

   public static InputStream open(String path) {
      String entry = path.startsWith("/") ? path.substring(1) : path;
      InputStream bundled = AssetPack.class.getClassLoader().getResourceAsStream(entry);
      if (bundled != null) {
         return bundled;
      } else {
         byte[] packed = packed(entry);
         return packed == null ? null : new ByteArrayInputStream(packed);
      }
   }

   public static Path file() {
      return LandingPack.saved(NAME);
   }

   public static RepositorySource source() {
      return new RepositorySource() {
         public void loadPacks(Consumer<Pack> packs) {
            Path file = AssetPack.file();
            if (file != null) {
               Component title = Component.literal("AshFall assets");
               packs.accept(
                  new Pack(
                     new PackLocationInfo("ashfall_assets", title, PackSource.BUILT_IN, Optional.empty()),
                     new FileResourcesSupplier(file),
                     new Metadata(title, PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of()),
                     new PackSelectionConfig(true, Position.BOTTOM, false)
                  )
               );
            }
         }
      };
   }

   static synchronized void forget() {
      close();
   }

   private static synchronized byte[] packed(String entry) {
      ZipFile open = zip();
      if (open == null) {
         return null;
      } else {
         ZipEntry found = open.getEntry(entry);
         if (found != null && !found.isDirectory()) {
            try {
               InputStream in = open.getInputStream(found);

               byte[] var4;
               try {
                  var4 = in.readAllBytes();
               } catch (Throwable var7) {
                  if (in != null) {
                     try {
                        in.close();
                     } catch (Throwable var6) {
                        var7.addSuppressed(var6);
                     }
                  }

                  throw var7;
               }

               if (in != null) {
                  in.close();
               }

               return var4;
            } catch (IOException var8) {
               Logger.error("asset pack: could not read " + entry + ": " + var8.getMessage());
               return null;
            }
         } else {
            return null;
         }
      }
   }

   private static ZipFile zip() {
      Path file = file();
      if (file == null) {
         close();
         return null;
      } else {
         long size;
         FileTime modified;
         try {
            size = Files.size(file);
            modified = Files.getLastModifiedTime(file);
         } catch (IOException var6) {
            close();
            return null;
         }

         if (file.equals(openedFile) && size == openedSize && modified.equals(openedModified)) {
            return zip;
         } else {
            close();
            openedFile = file;
            openedSize = size;
            openedModified = modified;

            try {
               zip = new ZipFile(file.toFile());
            } catch (IOException var5) {
               Logger.error("asset pack: " + file.getFileName() + " is not a pack: " + var5.getMessage());
               zip = null;
            }

            return zip;
         }
      }
   }

   private static void close() {
      ZipFile open = zip;
      zip = null;
      openedFile = null;
      if (open != null) {
         try {
            open.close();
         } catch (IOException var2) {
         }
      }
   }
}
