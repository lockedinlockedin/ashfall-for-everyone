package com.notmeower.client.impl.macrocheck;

import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.Logger;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.zip.GZIPOutputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

public final class BlackBox {
   public static final boolean ON = Dev.on();
   static final long KEEP_MS = 60000L;
   static final long AFTER_MS = 30000L;
   static final int LINES = 16384;
   private static final String[] TEXT = new String[16384];
   private static final long[] AT = new long[16384];
   private static int head;
   private static int count;
   private static long dumpAt = Long.MIN_VALUE;
   private static String reason = "";
   private static final byte[] SALT = new byte[16];

   private BlackBox() {
   }

   public static synchronized void line(long at, String json) {
      if (ON) {
         TEXT[head] = json;
         AT[head] = at;
         head = (head + 1) % 16384;
         count = Math.min(count + 1, 16384);
      }
   }

   public static synchronized void trigger(String why, long at) {
      if (ON && dumpAt == Long.MIN_VALUE) {
         dumpAt = at + 30000L;
         reason = why;
      }
   }

   public static synchronized void disconnected(long at) {
      if (ON && count != 0) {
         if (dumpAt == Long.MIN_VALUE) {
            reason = "disconnect";
         }

         dumpAt = at;
         write(at);
      }
   }

   public static synchronized void tick(long now) {
      if (ON && dumpAt != Long.MIN_VALUE && now >= dumpAt) {
         write(now);
      }
   }

   public static String name(String player) {
      long hash = 1125899906842597L;

      for (byte b : SALT) {
         hash = 31L * hash + b;
      }

      for (int i = 0; i < player.length(); i++) {
         hash = 31L * hash + Character.toLowerCase(player.charAt(i));
      }

      return HexFormat.of().toHexDigits(hash).substring(0, 10);
   }

   public static String quote(String text) {
      StringBuilder out = new StringBuilder(text.length() + 2).append('"');

      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         switch (c) {
            case '\n':
               out.append("\\n");
               break;
            case '"':
               out.append("\\\"");
               break;
            case '\\':
               out.append("\\\\");
               break;
            default:
               if (c < ' ') {
                  out.append(String.format(Locale.ROOT, "\\u%04x", Integer.valueOf(c)));
               } else {
                  out.append(c);
               }
         }
      }

      return out.append('"').toString();
   }

   private static void write(long now) {
      List<String> lines = new ArrayList(count + 1);
      lines.add("{\"k\":\"hdr\",\"v\":1,\"server\":" + quote(server()) + ",\"reason\":" + quote(reason) + "}");
      long from = now - 30000L - 60000L;

      for (int k = count - 1; k >= 0; k--) {
         int i = Math.floorMod(head - 1 - k, 16384);
         if (AT[i] >= from) {
            lines.add(TEXT[i]);
         }
      }

      dumpAt = Long.MIN_VALUE;
      reason = "";
      Path file = Minecraft.getInstance()
         .gameDirectory
         .toPath()
         .resolve("ashfall")
         .resolve("macrocheck")
         .resolve("blackbox-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HH-mm-ss")) + ".jsonl.gz");
      Thread.ofVirtual().name("ashfall-blackbox").start(() -> save(file, lines));
   }

   private static void save(Path file, List<String> lines) {
      try {
         Files.createDirectories(file.getParent());
         OutputStream raw = Files.newOutputStream(file);

         try {
            Writer out = new OutputStreamWriter(new GZIPOutputStream(raw), StandardCharsets.UTF_8);

            try {
               for (String line : lines) {
                  out.write(line);
                  out.write(10);
               }
            } catch (Throwable var8) {
               try {
                  out.close();
               } catch (Throwable var7) {
                  var8.addSuppressed(var7);
               }

               throw var8;
            }

            out.close();
         } catch (Throwable var9) {
            if (raw != null) {
               try {
                  raw.close();
               } catch (Throwable var6) {
                  var9.addSuppressed(var6);
               }
            }

            throw var9;
         }

         if (raw != null) {
            raw.close();
         }

         Logger.info("macro check black box written, file=" + file.getFileName() + ", lines=" + lines.size());
      } catch (IOException var10) {
         Logger.error("macro check black box not written, file=" + file + ", error=" + var10);
      }
   }

   private static String server() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.hasSingleplayerServer()) {
         return "sp";
      } else {
         ServerData data = minecraft.getCurrentServer();
         String ip = data == null ? "" : data.ip.toLowerCase(Locale.ROOT);
         if (ip.contains("alpha.hypixel.net")) {
            return "alpha";
         } else if (ip.contains("hypixel.net")) {
            return "hypixel";
         } else {
            return !ip.startsWith("localhost") && !ip.startsWith("127.0.0.1") ? "other" : "bench";
         }
      }
   }

   static {
      new SecureRandom().nextBytes(SALT);
   }
}
