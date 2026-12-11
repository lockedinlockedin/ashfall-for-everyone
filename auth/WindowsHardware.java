package com.notmeower.client.auth;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.NativeLibrary;
import fr.mrrp.Transpile;
import fr.mrrp.VMProtect;
import fr.mrrp.VMProtect.Type;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

@Transpile
public final class WindowsHardware {
   private static final int RAW_SMBIOS = 1381190978;
   private static final int MAX_TABLE_BYTES = 1048576;

   private WindowsHardware() {
   }

   public static String fingerprint() throws Exception {
      Function firmware = NativeLibrary.getInstance("kernel32").getFunction("GetSystemFirmwareTable", 63);
      int size = firmware.invokeInt(new Object[]{1381190978, 0, null, 0});
      if (size >= 8 && size <= 1048576) {
         Memory memory = new Memory(size);

         String var4;
         try {
            int received = firmware.invokeInt(new Object[]{1381190978, 0, memory, size});
            if (received < 8 || received > size) {
               throw new SecurityException("invalid firmware response");
            }

            var4 = fingerprint(memory.getByteArray(0L, received));
         } catch (Throwable var6) {
            try {
               memory.close();
            } catch (Throwable var5) {
               var6.addSuppressed(var5);
            }

            throw var6;
         }

         memory.close();
         return var4;
      } else {
         throw new SecurityException("hardware identity unavailable");
      }
   }

   @VMProtect(Type.VIRTUALIZATION)
   static String fingerprint(byte[] raw) throws Exception {
      if (raw.length >= 8 && raw.length <= 1048576) {
         long length = Integer.toUnsignedLong(ByteBuffer.wrap(raw, 4, 4).order(ByteOrder.LITTLE_ENDIAN).getInt());
         if (length >= 4L && length == raw.length - 8) {
            int limit = raw.length;
            Set<String> identities = new TreeSet();
            int offset = 8;

            while (offset < limit) {
               if (offset + 4 > limit) {
                  throw new SecurityException("truncated firmware record");
               }

               int type = raw[offset] & 255;
               int size = raw[offset + 1] & 255;
               if (size < 4 || size > limit - offset) {
                  throw new SecurityException("invalid firmware record");
               }

               int strings = offset + size;
               int end = strings;

               while (end + 1 < limit && (raw[end] != 0 || raw[end + 1] != 0)) {
                  end++;
               }

               if (end + 1 >= limit) {
                  throw new SecurityException("unterminated firmware strings");
               }

               if (type == 1 && size >= 24) {
                  byte[] uuid = Arrays.copyOfRange(raw, offset + 8, offset + 24);
                  boolean zero = true;
                  boolean ones = true;

                  for (byte value : uuid) {
                     zero &= value == 0;
                     ones &= (value & 255) == 255;
                  }

                  if (!zero && !ones) {
                     identities.add("uuid=" + HexFormat.of().formatHex(uuid));
                  }
               }

               if ((type == 1 || type == 2 || type == 3) && size >= 8) {
                  int index = raw[offset + 7] & 255;
                  String serial = serial(raw, strings, end, index);
                  if (serial != null) {
                     String label = type == 1 ? "system=" : (type == 2 ? "board=" : "chassis=");
                     identities.add(label + HexFormat.of().formatHex(serial.getBytes(StandardCharsets.UTF_8)));
                  }
               }

               offset = end + 2;
               if (type == 127) {
                  break;
               }
            }

            if (identities.isEmpty()) {
               throw new SecurityException("no usable firmware hardware identity");
            } else {
               byte[] canonical = ("ashfall-smbios-v1\n" + String.join("\n", identities)).getBytes(StandardCharsets.UTF_8);
               return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical));
            }
         } else {
            throw new SecurityException("truncated firmware table");
         }
      } else {
         throw new SecurityException("invalid firmware size");
      }
   }

   @VMProtect(Type.VIRTUALIZATION)
   private static String serial(byte[] data, int start, int end, int index) {
      if (index == 0) {
         return null;
      } else {
         int current = 1;
         int position = start;

         while (position < end) {
            int next = position;

            while (next < end && data[next] != 0) {
               next++;
            }

            if (current == index) {
               String value = new String(data, position, next - position, StandardCharsets.ISO_8859_1).trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
               String compact = value.replaceAll("[^A-Z0-9]", "");
               if (compact.length() >= 4
                  && !compact.matches("0+|F+|X+")
                  && !Set.of(
                        "TOBEFILLEDBYOEM",
                        "DEFAULTSTRING",
                        "SYSTEMSERIALNUMBER",
                        "SERIALNUMBER",
                        "BASEBOARDSERIALNUMBER",
                        "CHASSISSERIALNUMBER",
                        "UNKNOWN",
                        "NONE",
                        "NOTSPECIFIED",
                        "NOTAPPLICABLE",
                        "NOTAVAILABLE",
                        "INVALID",
                        "123456789",
                        "0123456789"
                     )
                     .contains(compact)) {
                  return value;
               }

               return null;
            }

            current++;
            position = next + 1;
         }

         return null;
      }
   }
}
