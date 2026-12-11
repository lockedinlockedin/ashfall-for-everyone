package com.notmeower.client.mixin;

import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChatScreen.class)
public interface InvokerChatScreen {
   @Invoker("handleComponentClicked")
   boolean ashfall$handleComponentClicked(Style var1, boolean var2);

   @Accessor("input")
   EditBox ashfall$getInput();

   @Accessor("commandSuggestions")
   CommandSuggestions ashfall$getSuggestions();
}
