package com.notmeower.client.auth;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.mrrp.Transpile;
import fr.mrrp.VMProtect;
import fr.mrrp.VMProtect.Type;
import java.io.IOException;
import java.net.http.WebSocket;
import java.net.http.WebSocket$Listener;
import java.nio.ByteBuffer;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;

@Transpile
final class AuthSocket implements WebSocket$Listener {
   private final ArrayBlockingQueue<Object> messages = new ArrayBlockingQueue(3);
   private final StringBuilder pending = new StringBuilder();

   @Override
   public void onOpen(WebSocket socket) {
      socket.request(1L);
   }

   @VMProtect(Type.VIRTUALIZATION)
   @Override
   public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
      if (this.pending.length() + data.length() > 8192) {
         this.messages.offer(new IOException("oversized auth response"));
         socket.abort();
         return null;
      } else {
         this.pending.append(data);
         if (last) {
            if (!this.messages.offer(this.pending.toString())) {
               socket.abort();
            }

            this.pending.setLength(0);
         }

         socket.request(1L);
         return null;
      }
   }

   @VMProtect(Type.VIRTUALIZATION)
   @Override
   public CompletionStage<?> onBinary(WebSocket socket, ByteBuffer data, boolean last) {
      this.messages.offer(new IOException("unexpected binary auth response"));
      socket.abort();
      return null;
   }

   @VMProtect(Type.VIRTUALIZATION)
   @Override
   public CompletionStage<?> onClose(WebSocket socket, int status, String reason) {
      this.messages.offer(new IOException("auth connection closed"));
      return null;
   }

   @Override
   public void onError(WebSocket socket, Throwable failure) {
      this.messages.offer(failure);
   }

   JsonObject receive() throws Exception {
      if (this.messages.poll(12L, TimeUnit.SECONDS) instanceof String text) {
         return JsonParser.parseString(text).getAsJsonObject();
      } else {
         throw new IOException("auth response unavailable");
      }
   }
}
