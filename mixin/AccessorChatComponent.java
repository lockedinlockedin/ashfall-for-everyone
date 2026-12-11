package com.notmeower.client.mixin;

import java.util.List;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChatComponent.class)
public interface AccessorChatComponent {
   @Accessor("allMessages")
   List<GuiMessage> ashfall$getAllMessages();

   @Accessor("chatScrollbarPos")
   int ashfall$getScrollPos();

   @Accessor("chatScrollbarPos")
   void ashfall$setScrollPos(int var1);
}
