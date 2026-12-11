package com.notmeower.client.impl.utils;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.yggdrasil.TextureUrlChecker;
import com.mojang.blaze3d.platform.NativeImage;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.SkinHeads.Retired;
import com.notmeower.client.render.bindings.Image;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse$BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import net.minecraft.util.ARGB;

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
public final class SkinHeads {
   private static final String PROFILE_URL = "https://sessionserver.mojang.com/session/minecraft/profile/";
   private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5L)).build();
   private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10L);
   private static final ExecutorService LOOKUPS = Executors.newFixedThreadPool(4, Thread.ofPlatform().name("ashfall-skins").daemon(true).factory());
   private static final int MAX_SKIN_BYTES = 262144;
   private static final int MAX_ATTEMPTS = 4;
   private static final long RETRY_BASE_MS = 5000L;
   private static final Map<String, Long> retryAt = new ConcurrentHashMap();
   private static final Map<String, Integer> attempts = new ConcurrentHashMap();
   public static final int FACE_X = 8;
   public static final int FACE_Y = 8;
   public static final int FACE_SIZE = 8;
   public static final int HAT_X = 40;
   public static final int HAT_Y = 8;
   private static final Map<String, byte[]> pending = new ConcurrentHashMap();
   private static final Map<String, Boolean> slim = new ConcurrentHashMap();
   private static final Set<String> inFlight = ConcurrentHashMap.newKeySet();
   private static final Set<String> failed = ConcurrentHashMap.newKeySet();
   private static final LinkedHashMap<String, Image> images = new LinkedHashMap<String, Image>(16, 0.75F, true) {
      protected boolean removeEldestEntry(Entry<String, Image> eldest) {
         if (this.size() <= 256) {
            return false;
         } else {
            SkinHeads.retire((Image)eldest.getValue());
            return true;
         }
      }
   };
   private static final int MAX_IMAGES = 256;
   private static final List<Retired> retired = new ArrayList();
   private static final int URLS_KEPT = 512;
   private static final Map<String, String> urls = new LinkedHashMap<String, String>(64, 0.75F, true) {
      protected boolean removeEldestEntry(Entry<String, String> eldest) {
         return this.size() > 512;
      }
   };

   private static void retire(Image image) {
      if (image != null && !image.isClosed()) {
         retired.add(new Retired(image, SkijaRenderer.overlayFrameCount()));
      }
   }

   private static void freeRetired() {
      if (!retired.isEmpty()) {
         long now = SkijaRenderer.overlayFrameCount();
         retired.removeIf(entry -> {
            if (now - entry.frame() < 2L) {
               return false;
            } else {
               if (!entry.image().isClosed()) {
                  entry.image().close();
               }

               return true;
            }
         });
      }
   }

   private SkinHeads() {
   }

   public static Image skin(String uuid) {
      return head(uuid);
   }

   public static boolean isSlim(String uuid) {
      return uuid != null && !uuid.isEmpty() ? Boolean.TRUE.equals(slim.get(normalise(uuid))) : false;
   }

   public static void forget(String uuid) {
      if (uuid != null && !uuid.isEmpty()) {
         String key = normalise(uuid);
         retire((Image)images.remove(key));
         pending.remove(key);
         failed.remove(key);
         retryAt.remove(key);
         attempts.remove(key);
         slim.remove(key);

         try {
            Files.deleteIfExists(cacheFile(key));
            Files.deleteIfExists(slimMarker(key));
         } catch (IOException var3) {
         }
      }
   }

   public static Image head(String uuid) {
      return head(uuid, null);
   }

   public static Image head(String uuid, String skinUrl) {
      if (uuid != null && !uuid.isEmpty()) {
         String key = normalise(uuid);
         freeRetired();
         Image ready = (Image)images.get(key);
         if (ready != null) {
            return ready;
         } else {
            byte[] png = (byte[])pending.remove(key);
            if (png != null) {
               Image decoded = decodeSkin(png);
               if (decoded == null) {
                  failed.add(key);
                  return null;
               } else {
                  images.put(key, decoded);
                  return decoded;
               }
            } else {
               if (!failed.contains(key) && retryDue(key) && inFlight.add(key)) {
                  try {
                     LOOKUPS.execute(() -> resolve(key, skinUrl));
                  } catch (RejectedExecutionException var6) {
                     inFlight.remove(key);
                  }
               }

               return null;
            }
         }
      } else {
         return null;
      }
   }

   private static Image decodeSkin(byte[] png) {
      NativeImage read;
      try {
         read = NativeImage.read(png);
      } catch (RuntimeException | IOException var8) {
         return SkijaRenderer.decode(png);
      }

      NativeImage sheet = read;

      Image var4;
      try {
         boolean legacy = read.getWidth() == 64 && read.getHeight() == 32;
         if (legacy) {
            sheet = modernised(read);
         } else if (read.getWidth() != 64 || read.getHeight() != 64) {
            return Image.fromNative(read);
         }

         setNoAlpha(sheet, 0, 0, 32, 16);
         if (legacy) {
            notchTransparencyHack(sheet, 32, 0, 64, 32);
         }

         setNoAlpha(sheet, 0, 16, 64, 32);
         setNoAlpha(sheet, 16, 48, 48, 64);
         var4 = Image.fromNative(sheet);
      } finally {
         sheet.close();
         if (sheet != read) {
            read.close();
         }
      }

      return var4;
   }

   private static NativeImage modernised(NativeImage legacy) {
      NativeImage grown = new NativeImage(64, 64, true);
      grown.copyFrom(legacy);
      grown.fillRect(0, 32, 64, 32, 0);
      grown.copyRect(4, 16, 16, 32, 4, 4, true, false);
      grown.copyRect(8, 16, 16, 32, 4, 4, true, false);
      grown.copyRect(0, 20, 24, 32, 4, 12, true, false);
      grown.copyRect(4, 20, 16, 32, 4, 12, true, false);
      grown.copyRect(8, 20, 8, 32, 4, 12, true, false);
      grown.copyRect(12, 20, 16, 32, 4, 12, true, false);
      grown.copyRect(44, 16, -8, 32, 4, 4, true, false);
      grown.copyRect(48, 16, -8, 32, 4, 4, true, false);
      grown.copyRect(40, 20, 0, 32, 4, 12, true, false);
      grown.copyRect(44, 20, -8, 32, 4, 12, true, false);
      grown.copyRect(48, 20, -16, 32, 4, 12, true, false);
      grown.copyRect(52, 20, -8, 32, 4, 12, true, false);
      return grown;
   }

   private static void notchTransparencyHack(NativeImage image, int x0, int y0, int x1, int y1) {
      for (int x = x0; x < x1; x++) {
         for (int y = y0; y < y1; y++) {
            if (ARGB.alpha(image.getPixel(x, y)) < 128) {
               return;
            }
         }
      }

      for (int x = x0; x < x1; x++) {
         for (int yx = y0; yx < y1; yx++) {
            image.setPixel(x, yx, image.getPixel(x, yx) & 16777215);
         }
      }
   }

   private static void setNoAlpha(NativeImage image, int x0, int y0, int x1, int y1) {
      for (int x = x0; x < x1; x++) {
         for (int y = y0; y < y1; y++) {
            image.setPixel(x, y, ARGB.opaque(image.getPixel(x, y)));
         }
      }
   }

   public static void marker(float centreX, float centreY, float size, String uuid, int fallback, int border, float rotation) {
      marker(centreX, centreY, size, uuid, null, fallback, border, rotation);
   }

   public static void marker(float centreX, float centreY, float size, String uuid, String skinUrl, int fallback, int border, float rotation) {
      Image skin = uuid == null ? null : head(uuid, skinUrl);
      if (skin == null) {
         SkijaRenderer.circle(centreX, centreY, size * 0.5F, fallback);
      } else {
         float left = -size * 0.5F;
         float top = -size * 0.5F;
         float radius = size * 0.2F;
         SkijaRenderer.save();
         SkijaRenderer.translate(centreX, centreY);
         SkijaRenderer.rotate(rotation);
         SkijaRenderer.imageRect(skin, 8.0F, 8.0F, 8.0F, 8.0F, left, top, size, size, radius);
         SkijaRenderer.imageRect(skin, 40.0F, 8.0F, 8.0F, 8.0F, left, top, size, size, radius);
         SkijaRenderer.hollowRect(left, top, size, size, Math.max(1.0F, size * 0.12F), border, radius);
         SkijaRenderer.restore();
      }
   }

   private static boolean retryDue(String key) {
      Long at = (Long)retryAt.get(key);
      return at == null || System.currentTimeMillis() >= at;
   }

   private static void resolve(String key, String known) {
      try {
         Path cached = cacheFile(key);
         if (Files.exists(cached, new LinkOption[0])) {
            slim.put(key, Files.exists(slimMarker(key), new LinkOption[0]));
            pending.put(key, Files.readAllBytes(cached));
            return;
         }

         String skinUrl = known != null ? known : skinUrl(key);
         if (skinUrl != null) {
            byte[] png = get(skinUrl);
            Files.createDirectories(cached.getParent());
            Files.write(cached, png, new OpenOption[0]);
            if (Boolean.TRUE.equals(slim.get(key))) {
               Files.write(slimMarker(key), new byte[0], new OpenOption[0]);
            } else {
               Files.deleteIfExists(slimMarker(key));
            }

            pending.put(key, png);
            return;
         }

         failed.add(key);
      } catch (Exception var8) {
         boolean transientFailure = var8 instanceof IOException && !(var8 instanceof SkinHeads.Permanent) || var8 instanceof InterruptedException;
         int tries = (Integer)attempts.merge(key, 1, Integer::sum);
         if (transientFailure && tries < 4) {
            retryAt.put(key, System.currentTimeMillis() + (5000L << tries - 1));
         } else {
            failed.add(key);
            retryAt.remove(key);
         }

         Logger.info("skin lookup failed, uuid=" + key + ", reason=" + var8.getMessage() + ", retry=" + (transientFailure && tries < 4));
         return;
      } finally {
         inFlight.remove(key);
      }
   }

   public static String urlFrom(GameProfile profile) {
      if (profile == null) {
         return null;
      } else {
         for (Property property : profile.properties().get("textures")) {
            String url;
            synchronized (urls) {
               url = (String)urls.get(property.value());
            }

            if (url == null) {
               url = decodeUrl(property.value());
               synchronized (urls) {
                  urls.put(property.value(), url);
               }
            }

            if (!url.isEmpty()) {
               return url;
            }
         }

         return null;
      }
   }

   private static String decodeUrl(String value) {
      try {
         String decoded = new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
         JsonObject textures = JsonParser.parseString(decoded).getAsJsonObject().getAsJsonObject("textures");
         if (textures != null && textures.has("SKIN")) {
            return textures.getAsJsonObject("SKIN").get("url").getAsString();
         }
      } catch (RuntimeException var3) {
      }

      return "";
   }

   private static String skinUrl(String key) throws IOException, InterruptedException {
      HttpRequest request = HttpRequest.newBuilder(URI.create("https://sessionserver.mojang.com/session/minecraft/profile/" + key))
         .header("Accept", "application/json")
         .timeout(REQUEST_TIMEOUT)
         .GET()
         .build();
      HttpResponse<String> response = CLIENT.send(request, HttpResponse$BodyHandlers.ofString());
      if (response.statusCode() != 429 && response.statusCode() < 500) {
         String body = (String)response.body();
         if (response.statusCode() == 200 && body != null && body.stripLeading().startsWith("{")) {
            JsonObject profile = JsonParser.parseString(body).getAsJsonObject();
            JsonArray properties = profile.getAsJsonArray("properties");
            if (properties == null) {
               return null;
            } else {
               for (int i = 0; i < properties.size(); i++) {
                  JsonObject property = properties.get(i).getAsJsonObject();
                  if ("textures".equals(property.get("name").getAsString())) {
                     String decoded = new String(Base64.getDecoder().decode(property.get("value").getAsString()), StandardCharsets.UTF_8);
                     JsonObject textures = JsonParser.parseString(decoded).getAsJsonObject().getAsJsonObject("textures");
                     if (textures != null && textures.has("SKIN")) {
                        JsonObject skinNode = textures.getAsJsonObject("SKIN");
                        JsonObject metadata = skinNode.getAsJsonObject("metadata");
                        slim.put(key, metadata != null && metadata.has("model") && "slim".equalsIgnoreCase(metadata.get("model").getAsString()));
                        return skinNode.get("url").getAsString();
                     }

                     return null;
                  }
               }

               return null;
            }
         } else {
            return null;
         }
      } else {
         throw new IOException("profile lookup returned HTTP " + response.statusCode());
      }
   }

   private static byte[] get(String url) throws IOException, InterruptedException {
      if (!TextureUrlChecker.isAllowedTextureDomain(url)) {
         throw new SkinHeads.Permanent("not a Mojang texture address: " + url);
      } else {
         HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(REQUEST_TIMEOUT).GET().build();
         HttpResponse<InputStream> response = CLIENT.send(request, HttpResponse$BodyHandlers.ofInputStream());
         InputStream body = (InputStream)response.body();

         byte[] var10;
         try {
            int status = response.statusCode();
            if (status == 429 || status >= 500) {
               throw new IOException("skin download returned HTTP " + status);
            }

            if (status != 200) {
               throw new SkinHeads.Permanent("skin download returned HTTP " + status);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];

            while ((read = body.read(buffer)) > 0) {
               out.write(buffer, 0, read);
               if (out.size() > 262144) {
                  throw new SkinHeads.Permanent("skin download is larger than 262144 bytes");
               }
            }

            var10 = out.toByteArray();
         } catch (Throwable var9) {
            if (body != null) {
               try {
                  body.close();
               } catch (Throwable var8) {
                  var9.addSuppressed(var8);
               }
            }

            throw var9;
         }

         if (body != null) {
            body.close();
         }

         return var10;
      }
   }

   private static Path cacheFile(String key) {
      return ConfigPaths.cache("Skins").resolve(key + ".png");
   }

   private static Path slimMarker(String key) {
      return cacheFile(key).resolveSibling(key + ".slim");
   }

   private static String normalise(String uuid) {
      return uuid.replace("-", "").toLowerCase(Locale.ROOT);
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
   private static final class Permanent extends IOException {
      Permanent(String message) {
         super(message);
      }
   }
}
