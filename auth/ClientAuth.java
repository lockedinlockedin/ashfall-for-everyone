package com.notmeower.client.auth;

import com.google.gson.JsonObject;
import com.notmeower.client.commons.Logger;
import fr.mrrp.Transpile;
import fr.mrrp.VMProtect;
import fr.mrrp.VMProtect.Type;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.net.InetAddress;
import java.net.JarURLConnection;
import java.net.NetworkInterface;
import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpClient$Redirect;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.AlgorithmParameters;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.Base64$Decoder;
import java.util.Base64$Encoder;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.fabricmc.loader.api.metadata.ModOrigin.Kind;

@Transpile
public final class ClientAuth {
   private static final String SERVER_KEY = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAExb1NbgAyrTVqg3i8tiSwb0nVB0EBlZXnAQKo2cKY4gXsBBUfPy4NQLpQyYjZg8AFyiPJcrbtdXutm9kk38FJ0Q==";
   private static final Path KEY_DIRECTORY = Path.of(System.getProperty("user.home"), ".tinfoil");
   private static final Base64$Decoder DECODER = Base64.getUrlDecoder();
   private static final Base64$Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
   private static final String OS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
   private static boolean authenticated;

   private ClientAuth() {
   }

   @VMProtect(Type.VIRTUALIZATION)
   public static synchronized void verifyLaunch() {
      if (!authenticated) {
         if (runFromBuildFolders()) {
            authenticated = true;
         } else {
            Path flagPath = KEY_DIRECTORY.resolve("launch-" + ProcessHandle.current().pid() + ".flag");
            String stage = "launch-file";

            try {
               String flag = new String(readBounded(flagPath, 4096), StandardCharsets.US_ASCII);
               stage = "launch-signature";
               String[] claims = verifySigned(flag).split("\n", -1);
               if (claims.length != 6 || !"ashfall-launch-v1".equals(claims[0]) || !claims[1].matches("[A-Za-z0-9_-]{43}")) {
                  throw new SecurityException("invalid launch file");
               }

               stage = "launch-expiry";
               long expiry = Long.parseLong(claims[2]);
               if (expiry <= System.currentTimeMillis() || expiry > System.currentTimeMillis() + 960000L) {
                  throw new SecurityException("launch file expired");
               }

               stage = "hardware-identity";
               String hwid = OS.startsWith("windows")
                  ? WindowsHardware.fingerprint()
                  : sha256((machineId() + macAddresses() + hostname() + cpuInfo()).getBytes(StandardCharsets.UTF_8));
               stage = "loader-discovery";
               String loaderHash = loaderHash();
               String flagHash = sha256(flag.getBytes(StandardCharsets.US_ASCII));
               stage = "hardware-binding";
               if (!hwid.equals(claims[3])) {
                  throw new SecurityException("launch device mismatch");
               }

               stage = "loader-binding";
               if (!loaderHash.equals(claims[4])) {
                  throw new SecurityException("launch loader mismatch");
               }

               stage = "auth-endpoint";
               URI endpoint = URI.create(claims[5]);
               if (!"wss".equals(endpoint.getScheme())
                  || endpoint.getHost() == null
                  || endpoint.getUserInfo() != null
                  || endpoint.getFragment() != null
                  || endpoint.getQuery() != null
                  || !"/runandhide".equals(endpoint.getPath())) {
                  throw new SecurityException("invalid client auth endpoint");
               }

               stage = "websocket-connect";
               HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10L)).followRedirects(HttpClient$Redirect.NEVER).build();

               try {
                  AuthSocket listener = new AuthSocket();
                  WebSocket socket = (WebSocket)client.newWebSocketBuilder()
                     .connectTimeout(Duration.ofSeconds(10L))
                     .buildAsync(endpoint, listener)
                     .get(12L, TimeUnit.SECONDS);

                  try {
                     label388: {
                        stage = "backend-challenge";
                        JsonObject challenge = listener.receive();
                        String nonce = challenge.get("nonce").getAsString();
                        if ("challenge".equals(challenge.get("type").getAsString()) && nonce.matches("[A-Za-z0-9_-]{43}")) {
                           stage = "device-proof";
                           Signature proof = Signature.getInstance("SHA256withECDSA");
                           proof.initSign(deviceKey());
                           proof.update(
                              ("ashfall-client-auth-v1\n" + nonce + "\n" + flagHash + "\n" + hwid + "\n" + loaderHash).getBytes(StandardCharsets.UTF_8)
                           );
                           JsonObject request = new JsonObject();
                           request.addProperty("type", "authenticate");
                           request.addProperty("flag", flag);
                           request.addProperty("flag_hash", flagHash);
                           request.addProperty("hwid", hwid);
                           request.addProperty("loader_hash", loaderHash);
                           request.addProperty("proof", ENCODER.encodeToString(proof.sign()));
                           stage = "backend-authentication";
                           socket.sendText(request.toString(), true).get(10L, TimeUnit.SECONDS);
                           JsonObject response = listener.receive();
                           if (!"authenticated".equals(response.get("type").getAsString())) {
                              throw new SecurityException("backend rejected client launch");
                           }

                           stage = "backend-receipt";
                           String[] receipt = verifySigned(response.get("receipt").getAsString()).split("\n", -1);
                           if (receipt.length == 4
                              && "ashfall-client-ok-v1".equals(receipt[0])
                              && nonce.equals(receipt[1])
                              && flagHash.equals(receipt[2])
                              && Long.parseLong(receipt[3]) > System.currentTimeMillis()
                              && Long.parseLong(receipt[3]) <= System.currentTimeMillis() + 120000L) {
                              authenticated = true;
                              break label388;
                           }

                           throw new SecurityException("invalid backend launch receipt");
                        }

                        throw new SecurityException("invalid authentication challenge");
                     }
                  } finally {
                     socket.abort();
                  }
               } catch (Throwable var53) {
                  if (client != null) {
                     try {
                        client.close();
                     } catch (Throwable var51) {
                        var53.addSuppressed(var51);
                     }
                  }

                  throw var53;
               }

               if (client != null) {
                  client.close();
               }
            } catch (Throwable var54) {
               Throwable failure = var54;

               try {
                  try {
                     Files.deleteIfExists(flagPath);
                  } catch (Throwable var49) {
                  }

                  Logger.error(
                     "client authentication failed; stage="
                        + stage
                        + ", cause="
                        + failure.getClass().getSimpleName()
                        + "; launch with a current licensed loader"
                  );
               } finally {
                  Runtime.getRuntime().halt(1);
               }

               throw new SecurityException("Client authentication failed", var54);
            } finally {
               try {
                  Files.deleteIfExists(flagPath);
               } catch (IOException var48) {
               }
            }
         }
      }
   }

   private static boolean runFromBuildFolders() {
      return (Boolean)FabricLoader.getInstance()
         .getModContainer("ashfall")
         .map(
            mod -> mod.getOrigin().getKind() == Kind.PATH
               && !mod.getOrigin().getPaths().isEmpty()
               && mod.getOrigin().getPaths().stream().allMatch(x$0 -> Files.isDirectory(x$0, new LinkOption[0]))
         )
         .orElse(false);
   }

   @VMProtect(Type.VIRTUALIZATION)
   private static String verifySigned(String envelope) throws Exception {
      if (envelope.length() > 4096) {
         throw new SecurityException("oversized signed message");
      } else {
         String[] parts = envelope.split("\\.", -1);
         if (parts.length != 2) {
            throw new SecurityException("invalid signed message");
         } else {
            PublicKey key = KeyFactory.getInstance("EC")
               .generatePublic(
                  new X509EncodedKeySpec(
                     Base64.getDecoder()
                        .decode("MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAExb1NbgAyrTVqg3i8tiSwb0nVB0EBlZXnAQKo2cKY4gXsBBUfPy4NQLpQyYjZg8AFyiPJcrbtdXutm9kk38FJ0Q==")
                  )
               );
            byte[] payload = DECODER.decode(parts[0]);
            Signature verifier = Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(key);
            verifier.update(payload);
            if (!verifier.verify(DECODER.decode(parts[1]))) {
               throw new SecurityException("invalid backend signature");
            } else {
               return new String(payload, StandardCharsets.UTF_8);
            }
         }
      }
   }

   private static PrivateKey deviceKey() throws Exception {
      byte[] stored = readBounded(KEY_DIRECTORY.resolve("device.key"), 16384);
      byte[] raw = null;

      PrivateKey var15;
      try {
         if (OS.startsWith("windows")) {
            Class<?> dpapi = Class.forName("com.sun.jna.platform.win32.Crypt32Util");
            raw = (byte[])dpapi.getMethod("cryptUnprotectData", byte[].class, int.class).invoke(null, stored, 1);
         } else {
            if (stored.length <= 28) {
               throw new SecurityException("invalid device key");
            }

            String machine = Files.readString(Path.of("/etc/machine-id")).trim();
            if (machine.isEmpty()) {
               throw new SecurityException("device binding unavailable");
            }

            byte[] binding = MessageDigest.getInstance("SHA-256").digest((machine + "tinfoil-device-key-v1").getBytes(StandardCharsets.UTF_8));

            try {
               Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
               cipher.init(2, new SecretKeySpec(binding, "AES"), new GCMParameterSpec(128, Arrays.copyOfRange(stored, 0, 12)));
               raw = cipher.doFinal(stored, 12, stored.length - 12);
            } finally {
               Arrays.fill(binding, (byte)0);
            }
         }

         if (raw.length != 32) {
            throw new SecurityException("invalid device key");
         }

         AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
         parameters.init(new ECGenParameterSpec("secp256r1"));
         var15 = KeyFactory.getInstance("EC")
            .generatePrivate(new ECPrivateKeySpec(new BigInteger(1, raw), (ECParameterSpec)parameters.getParameterSpec(ECParameterSpec.class)));
      } finally {
         Arrays.fill(stored, (byte)0);
         if (raw != null) {
            Arrays.fill(raw, (byte)0);
         }
      }

      return var15;
   }

   private static String loaderHash() throws Exception {
      Class<?> loader = Class.forName("rip.ashfall.loader.a", false, ClientAuth.class.getClassLoader());
      String resource = "rip/ashfall/loader/a.class";
      Set<Path> candidates = new LinkedHashSet();

      for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
         ModOrigin modOrigin = mod.getOrigin();
         if (modOrigin.getKind() == Kind.PATH) {
            for (Path origin : modOrigin.getPaths()) {
               if (Files.isRegularFile(origin, new LinkOption[0])) {
                  JarFile jar = new JarFile(origin.toFile());

                  try {
                     if (jar.getJarEntry(resource) != null) {
                        candidates.add(origin.toRealPath());
                     }
                  } catch (Throwable var16) {
                     try {
                        jar.close();
                     } catch (Throwable var13) {
                        var16.addSuppressed(var13);
                     }

                     throw var16;
                  }

                  jar.close();
               }
            }
         }
      }

      URL source = loader.getProtectionDomain().getCodeSource() == null ? null : loader.getProtectionDomain().getCodeSource().getLocation();
      if (source != null && "file".equals(source.getProtocol())) {
         Path path = Path.of(source.toURI());
         if (Files.isRegularFile(path, new LinkOption[0])) {
            candidates.add(path.toRealPath());
         }
      }

      if (candidates.isEmpty()) {
         URL entry = loader.getResource("/" + resource);
         if (entry != null && "jar".equals(entry.getProtocol())) {
            JarURLConnection connection = (JarURLConnection)entry.openConnection();
            connection.setUseCaches(false);
            if ("file".equals(connection.getJarFileURL().getProtocol())) {
               candidates.add(Path.of(connection.getJarFileURL().toURI()).toRealPath());
            }
         }
      }

      if (candidates.size() != 1) {
         throw new SecurityException("missing or ambiguous loader jar");
      } else {
         Path path = (Path)candidates.iterator().next();
         JarFile jar = new JarFile(path.toFile());

         try {
            if (jar.getJarEntry(resource) == null) {
               throw new SecurityException("invalid loader jar");
            }
         } catch (Throwable var15) {
            try {
               jar.close();
            } catch (Throwable var12) {
               var15.addSuppressed(var12);
            }

            throw var15;
         }

         jar.close();
         MessageDigest var23 = MessageDigest.getInstance("SHA-256");
         InputStream var24 = Files.newInputStream(path);

         try {
            byte[] buffer = new byte[8192];

            int count;
            while ((count = var24.read(buffer)) != -1) {
               var23.update(buffer, 0, count);
            }
         } catch (Throwable var14) {
            if (var24 != null) {
               try {
                  var24.close();
               } catch (Throwable var11) {
                  var14.addSuppressed(var11);
               }
            }

            throw var14;
         }

         if (var24 != null) {
            var24.close();
         }

         return HexFormat.of().formatHex(var23.digest());
      }
   }

   private static String machineId() throws IOException {
      if (OS.startsWith("linux")) {
         try {
            return Files.readString(Path.of("/etc/machine-id")).trim();
         } catch (IOException var2) {
            try {
               return Files.readString(Path.of("/var/lib/dbus/machine-id")).trim();
            } catch (IOException var1) {
            }
         }
      }

      return "unknown";
   }

   private static String macAddresses() throws Exception {
      StringBuilder result = new StringBuilder();
      Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();

      while (interfaces.hasMoreElements()) {
         byte[] mac = ((NetworkInterface)interfaces.nextElement()).getHardwareAddress();
         if (mac != null) {
            result.append(HexFormat.of().formatHex(mac));
         }
      }

      return result.toString();
   }

   private static String hostname() {
      try {
         return OS.startsWith("linux") ? Files.readString(Path.of("/etc/hostname")).trim() : InetAddress.getLocalHost().getHostName();
      } catch (Exception var1) {
         return "unknown";
      }
   }

   private static String cpuInfo() throws IOException {
      if (OS.startsWith("linux")) {
         try {
            Stream<String> lines = Files.lines(Path.of("/proc/cpuinfo"));

            String var1;
            try {
               var1 = (String)lines.filter(line -> line.startsWith("model name") || line.startsWith("cpu cores")).limit(2L).collect(Collectors.joining(";"));
            } catch (Throwable var4) {
               if (lines != null) {
                  try {
                     lines.close();
                  } catch (Throwable var3) {
                     var4.addSuppressed(var3);
                  }
               }

               throw var4;
            }

            if (lines != null) {
               lines.close();
            }

            return var1;
         } catch (IOException var5) {
         }
      }

      return System.getProperty("os.arch", "unknown");
   }

   private static byte[] readBounded(Path path, int limit) throws IOException {
      if (!Files.isRegularFile(path, new LinkOption[]{LinkOption.NOFOLLOW_LINKS})) {
         throw new IOException("launch credentials unavailable");
      } else {
         InputStream input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS);

         byte[] var4;
         try {
            byte[] bytes = input.readNBytes(limit + 1);
            if (bytes.length > limit || bytes.length == 0) {
               throw new IOException("invalid launch credentials");
            }

            var4 = bytes;
         } catch (Throwable var6) {
            if (input != null) {
               try {
                  input.close();
               } catch (Throwable var5) {
                  var6.addSuppressed(var5);
               }
            }

            throw var6;
         }

         if (input != null) {
            input.close();
         }

         return var4;
      }
   }

   private static String sha256(byte[] bytes) throws Exception {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
   }
}
