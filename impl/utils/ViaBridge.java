package com.notmeower.client.impl.utils;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.landing.LandingPack;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpClient$Redirect;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse$BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;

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
public final class ViaBridge {
   public static final List<String> VERSIONS = List.of("26.2", "26.3", "1.21.11", "1.21.4", "1.20.4", "1.8.9");
   public static final List<String> LIVE = List.of("26.2", "1.8.9");
   private static final Pattern VIAPROXY_JAR = Pattern.compile("(?i)viaproxy.*\\.jar");
   private static final String PLUGIN_RESOURCE = "/assets/ashfall/viaproxy/AshFallBridge.jar";
   private static final long START_TIMEOUT_MS = 45000L;
   private static final String VIAPROXY_VERSION = "3.4.13";
   private static final URI VIAPROXY_URL = URI.create("https://github.com/ViaVersion/ViaProxy/releases/download/v3.4.13/ViaProxy-3.4.13.jar");
   private static final String VIAPROXY_SHA256 = "4bbb6a6b9d3dd6a2028773ed44b97a98751e4a48e416aaad4bf6d9c860083be9";
   private static final Duration DOWNLOAD_TIMEOUT = Duration.ofMinutes(5L);
   private static final Object INSTALL = new Object();
   private static final Object LOCK = new Object();
   private static volatile Process process;
   private static volatile OutputStream console;
   private static volatile int port;
   private static volatile boolean ready;

   public static boolean live(String version) {
      return LIVE.contains(version);
   }

   private ViaBridge() {
   }

   public static Path viaProxyJar() {
      for (Path folder : List.of(LandingPack.directory(), ConfigPaths.internal("ViaProxy"))) {
         if (Files.isDirectory(folder, new LinkOption[0])) {
            try {
               Stream<Path> files = Files.list(folder);

               Path var4;
               label50: {
                  try {
                     Path found = (Path)files.filter(file -> VIAPROXY_JAR.matcher(file.getFileName().toString()).matches())
                        .filter(x$0 -> Files.isRegularFile(x$0, new LinkOption[0]))
                        .max(Comparator.comparing(file -> file.getFileName().toString()))
                        .orElse(null);
                     if (found != null) {
                        var4 = found;
                        break label50;
                     }
                  } catch (Throwable var6) {
                     if (files != null) {
                        try {
                           files.close();
                        } catch (Throwable var5) {
                           var6.addSuppressed(var5);
                        }
                     }

                     throw var6;
                  }

                  if (files != null) {
                     files.close();
                  }
                  continue;
               }

               if (files != null) {
                  files.close();
               }

               return var4;
            } catch (IOException var7) {
               Logger.error("via bridge could not list " + folder + ": " + var7.getMessage());
            }
         }
      }

      return null;
   }

   public static Path install() throws IOException {
      synchronized (INSTALL) {
         Path found = viaProxyJar();
         if (found != null) {
            return found;
         } else {
            Path folder = ConfigPaths.internal("ViaProxy");
            Files.createDirectories(folder);
            Path jar = folder.resolve("ViaProxy-3.4.13.jar");
            Path part = folder.resolve(jar.getFileName() + ".part");
            Logger.info("via bridge downloading viaproxy, version=3.4.13");

            try {
               download(part);
               String hash = sha256(part);
               if (!"4bbb6a6b9d3dd6a2028773ed44b97a98751e4a48e416aaad4bf6d9c860083be9".equals(hash)) {
                  throw new IOException("the ViaProxy download did not match its hash, got " + hash);
               }

               Files.move(part, jar, StandardCopyOption.REPLACE_EXISTING);
            } finally {
               try {
                  Files.deleteIfExists(part);
               } catch (IOException var13) {
               }
            }

            Logger.info("via bridge installed viaproxy, path=" + jar);
            return jar;
         }
      }
   }

   private static void download(Path to) throws IOException {
      HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15L)).followRedirects(HttpClient$Redirect.NORMAL).build();
      HttpRequest request = HttpRequest.newBuilder(VIAPROXY_URL).GET().build();
      CompletableFuture<HttpResponse<Path>> pending = client.sendAsync(request, HttpResponse$BodyHandlers.ofFile(to));

      HttpResponse<Path> response;
      try {
         response = (HttpResponse<Path>)pending.get(DOWNLOAD_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
      } catch (TimeoutException var6) {
         pending.cancel(true);
         throw new IOException("the ViaProxy download took longer than " + DOWNLOAD_TIMEOUT.toMinutes() + " minutes");
      } catch (InterruptedException var7) {
         pending.cancel(true);
         Thread.currentThread().interrupt();
         throw new IOException("the ViaProxy download was interrupted");
      } catch (ExecutionException var8) {
         throw new IOException("the ViaProxy download failed: " + var8.getCause(), var8.getCause());
      }

      if (response.statusCode() != 200) {
         throw new IOException("the ViaProxy download answered " + response.statusCode());
      }
   }

   private static String sha256(Path file) throws IOException {
      MessageDigest digest;
      try {
         digest = MessageDigest.getInstance("SHA-256");
      } catch (NoSuchAlgorithmException var6) {
         throw new IOException("no SHA-256 in this Java", var6);
      }

      InputStream in = Files.newInputStream(file);

      try {
         byte[] buffer = new byte[65536];

         int read;
         while ((read = in.read(buffer)) > 0) {
            digest.update(buffer, 0, read);
         }
      } catch (Throwable var7) {
         if (in != null) {
            try {
               in.close();
            } catch (Throwable var5) {
               var7.addSuppressed(var5);
            }
         }

         throw var7;
      }

      if (in != null) {
         in.close();
      }

      return HexFormat.of().formatHex(digest.digest());
   }

   public static boolean running() {
      Process current = process;
      return current != null && current.isAlive();
   }

   public static void start() throws IOException {
      install();
      if (!running()) {
         reapOrphan();
      }

      Process mine;
      int minePort;
      synchronized (LOCK) {
         if (running()) {
            if (ready) {
               return;
            }

            mine = process;
            minePort = port;
         } else {
            mine = spawn();
            minePort = port;
         }
      }

      long deadline = System.currentTimeMillis() + 45000L;

      while (System.currentTimeMillis() < deadline) {
         if (process != mine) {
            throw new IOException("the version bridge was switched off while it was starting");
         }

         if (!mine.isAlive()) {
            throw new IOException("ViaProxy exited while starting (code " + mine.exitValue() + ")");
         }

         try {
            Socket probe = new Socket();

            try {
               probe.connect(new InetSocketAddress("127.0.0.1", minePort), 250);
               synchronized (LOCK) {
                  if (process == mine) {
                     ready = true;
                  }
               }

               Logger.info("via bridge ready, port=" + minePort);
            } catch (Throwable var10) {
               try {
                  probe.close();
               } catch (Throwable var7) {
                  var10.addSuppressed(var7);
               }

               throw var10;
            }

            probe.close();
            return;
         } catch (IOException var11) {
            sleep(250L);
         }
      }

      if (process == mine) {
         stop();
      }

      throw new IOException("ViaProxy did not start in time");
   }

   private static Process spawn() throws IOException {
      Path jar = viaProxyJar();
      if (jar == null) {
         throw new IOException("ViaProxy is not installed");
      } else {
         Path home = ConfigPaths.internal("ViaProxy").resolve("runtime");
         Path plugins = home.resolve("plugins");
         Files.createDirectories(plugins);
         installPlugin(plugins.resolve("AshFallBridge.jar"));
         port = freePort();
         String java = (String)ProcessHandle.current().info().command().orElse(Path.of(System.getProperty("java.home"), "bin", "java").toString());
         ProcessBuilder builder = new ProcessBuilder(
            new String[]{
               java,
               "-Xmx768m",
               "-jar",
               jar.toAbsolutePath().toString(),
               "cli",
               "--bind-address",
               "127.0.0.1:" + port,
               "--target-address",
               "127.0.0.1:25565",
               "--auth-method",
               "NONE",
               "--log-ips",
               "false",
               "--rewrite-handshake-packet",
               "true",
               "--rewrite-transfer-packets",
               "true"
            }
         );
         builder.directory(home.toFile());
         builder.redirectErrorStream(true);
         builder.redirectOutput(ProcessBuilder$Redirect.DISCARD);
         Process started = builder.start();
         process = started;
         console = started.getOutputStream();
         ready = false;
         remember(started);
         Logger.info("via bridge starting, pid=" + started.pid() + ", port=" + port);
         return started;
      }
   }

   public static InetSocketAddress prepare(String target, String version) throws IOException {
      start();
      User user = Minecraft.getInstance().getUser();
      String line = String.join(" ", "ashfall-arm", user.getProfileId().toString(), user.getAccessToken(), target, version) + System.lineSeparator();
      synchronized (LOCK) {
         if (console != null && ready) {
            console.write(line.getBytes(StandardCharsets.UTF_8));
            console.flush();
            return new InetSocketAddress("127.0.0.1", port);
         } else {
            throw new IOException("the version bridge was switched off while it was starting");
         }
      }
   }

   public static void stop() {
      Process running = detach();
      if (running != null) {
         running.destroy();
         Thread reaper = new Thread(() -> reap(running), "ashfall-via-bridge-stop");
         reaper.setDaemon(true);
         reaper.start();
         Logger.info("via bridge stopped");
      }
   }

   private static Process detach() {
      synchronized (LOCK) {
         Process running = process;
         process = null;
         console = null;
         ready = false;
         if (running != null) {
            forget();
         }

         return running;
      }
   }

   private static Path pidFile() {
      return ConfigPaths.internal("ViaProxy").resolve("runtime").resolve("viaproxy.pid");
   }

   private static void remember(Process started) {
      long since = (Long)started.info().startInstant().map(Instant::toEpochMilli).orElse(-1L);

      try {
         Files.createDirectories(pidFile().getParent());
         Files.writeString(pidFile(), started.pid() + " " + since);
      } catch (IOException var4) {
         Logger.error("via bridge could not note its pid: " + var4.getMessage());
      }
   }

   private static void forget() {
      try {
         Files.deleteIfExists(pidFile());
      } catch (IOException var1) {
         Logger.warn("via bridge could not clear its pid: " + var1.getMessage());
      }
   }

   static void reapOrphan() {
      Path file = pidFile();
      if (Files.isRegularFile(file, new LinkOption[0])) {
         long pid;
         long since;
         try {
            String[] noted = Files.readString(file).trim().split(" ");
            pid = Long.parseLong(noted[0]);
            since = Long.parseLong(noted[1]);
         } catch (RuntimeException | IOException var6) {
            forget();
            return;
         }

         Process current = process;
         if (current == null || current.pid() != pid) {
            forget();
            if (since >= 0L) {
               ProcessHandle.of(pid).ifPresent(left -> {
                  long started = (Long)left.info().startInstant().map(Instant::toEpochMilli).orElse(-2L);
                  if (started == since) {
                     left.destroy();

                     try {
                        left.onExit().get(3L, TimeUnit.SECONDS);
                     } catch (InterruptedException var8) {
                        Thread.currentThread().interrupt();
                        left.destroyForcibly();
                     } catch (TimeoutException | ExecutionException var9) {
                        left.destroyForcibly();
                     }

                     Logger.info("via bridge ended a viaproxy the last game left running, pid=" + pid);
                  }
               });
            }
         }
      }
   }

   private static void reap(Process running) {
      try {
         if (!running.waitFor(3L, TimeUnit.SECONDS)) {
            running.destroyForcibly();
         }
      } catch (InterruptedException var2) {
         running.destroyForcibly();
         Thread.currentThread().interrupt();
      }
   }

   public static boolean bypasses(String host) {
      String lower = host.toLowerCase(Locale.ROOT);
      return lower.equals("hypixel.net") || lower.endsWith(".hypixel.net");
   }

   private static void installPlugin(Path target) throws IOException {
      InputStream in = AssetPack.open("/assets/ashfall/viaproxy/AshFallBridge.jar");

      byte[] bundled;
      try {
         if (in == null) {
            throw new IOException("the bridge plugin is missing from the client");
         }

         bundled = in.readAllBytes();
      } catch (Throwable var6) {
         if (in != null) {
            try {
               in.close();
            } catch (Throwable var5) {
               var6.addSuppressed(var5);
            }
         }

         throw var6;
      }

      if (in != null) {
         in.close();
      }

      if (!Files.isRegularFile(target, new LinkOption[0]) || !Arrays.equals(Files.readAllBytes(target), bundled)) {
         Path temp = target.resolveSibling(target.getFileName() + ".tmp");
         Files.write(temp, bundled, new OpenOption[0]);
         Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
      }
   }

   private static int freePort() throws IOException {
      ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());

      int var1;
      try {
         var1 = socket.getLocalPort();
      } catch (Throwable var4) {
         try {
            socket.close();
         } catch (Throwable var3) {
            var4.addSuppressed(var3);
         }

         throw var4;
      }

      socket.close();
      return var1;
   }

   private static void sleep(long ms) {
      try {
         Thread.sleep(ms);
      } catch (InterruptedException var3) {
         Thread.currentThread().interrupt();
      }
   }

   static {
      Thread orphans = new Thread("ashfall-via-bridge-orphans") {
         public void run() {
            ViaBridge.reapOrphan();
         }
      };
      orphans.setDaemon(true);
      orphans.start();
      Runtime.getRuntime().addShutdownHook(new Thread("ashfall-via-bridge-exit") {
         public void run() {
            Process running = ViaBridge.detach();
            if (running != null) {
               running.destroy();
               ViaBridge.reap(running);
            }
         }
      });
   }
}
