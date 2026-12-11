package com.notmeower.client.impl.modules.macros;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.command.RouteDispatch;
import com.notmeower.client.commons.Chat;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents.AllowCommand;
import net.fabricmc.fabric.impl.command.client.ClientCommandInternals;
import net.minecraft.client.Minecraft;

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
public class CommandShortcutsModule extends Module {
   private static final int ROWS = 20;
   private static CommandShortcutsModule instance;
   private final StringSetting[] aliases = new StringSetting[20];
   private final StringSetting[] commands = new StringSetting[20];
   private final BooleanSetting[] active = new BooleanSetting[20];
   private final boolean[] added = new boolean[20];

   public CommandShortcutsModule() {
      super("Command Shortcuts", "Give commands shorter names", Category.MACROS, -1);
      instance = this;
      ClientSendMessageEvents.ALLOW_COMMAND.register((AllowCommand)command -> !handle("/" + command));

      for (int i = 0; i < 20; i++) {
         int index = i;
         this.aliases[i] = this.register(
            new StringSetting("Alias " + (i + 1), "").onChange(() -> this.invalidate(index)).describe("The short name to type, such as /f7.")
         );
         this.aliases[i].visibleWhen(() -> this.shown(index));
         this.commands[i] = this.register(
            new StringSetting("Command " + (i + 1), "")
               .onChange(() -> this.invalidate(index))
               .describe("The full command to run, such as /joininstance catacombs_floor_seven.")
         );
         this.commands[i].visibleWhen(() -> this.shown(index));
         this.active[i] = this.register(new BooleanSetting("Shortcut active " + (i + 1), false));
         this.active[i].visibleWhen(() -> false);
         this.register(
            new ActionSetting("Apply shortcut " + (i + 1), "Apply", () -> this.apply(index))
               .visibleWhen(() -> this.shown(index))
               .describe("Checks the name for conflicts, then makes this shortcut available.")
         );
         this.register(new ActionSetting("Remove shortcut " + (i + 1), "Remove", () -> this.remove(index)).visibleWhen(() -> this.shown(index)));
      }

      this.register(new ActionSetting("Add a shortcut", "+", this::add).describe("Adds another command shortcut below."));
   }

   private boolean shown(int index) {
      return this.added[index] || !this.aliases[index].get().isBlank() || !this.commands[index].get().isBlank();
   }

   private void invalidate(int index) {
      if (this.active[index] != null && this.active[index].get()) {
         this.active[index].set(false);
      }
   }

   private void add() {
      for (int i = 0; i < 20; i++) {
         if (!this.shown(i)) {
            this.added[i] = true;
            return;
         }
      }

      Chat.warn("all 20 command shortcuts are in use");
   }

   private void remove(int index) {
      this.active[index].set(false);
      this.aliases[index].set("");
      this.commands[index].set("");
      this.added[index] = false;
   }

   private void apply(int index) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.player.connection != null) {
         String alias = this.aliases[index].get().strip();
         String command = this.commands[index].get().strip();
         if (alias.startsWith("/")) {
            alias = alias.substring(1);
         }

         alias = alias.toLowerCase(Locale.ROOT);
         if (!alias.matches("[a-z0-9_:-]+")) {
            Chat.warn("enter one command name, such as /f7");
         } else if (command.length() >= 2 && (command.startsWith("/") || command.startsWith(",") || command.startsWith(RouteDispatch.prefix()))) {
            for (int i = 0; i < 20; i++) {
               if (i != index && this.active[i].get() && alias.equals(root(this.aliases[i].get()))) {
                  Chat.warn("/" + alias + " is already used by another shortcut");
                  return;
               }
            }

            if (occupied(alias)) {
               Chat.warn("/" + alias + " is already a command, pick another name");
            } else {
               String targetRoot = command.startsWith("/") ? root(command) : "";
               if (alias.equals(targetRoot)) {
                  Chat.warn("a shortcut cannot run itself");
               } else {
                  for (int ix = 0; ix < 20; ix++) {
                     if (ix != index && this.active[ix].get() && targetRoot.equals(root(this.aliases[ix].get()))) {
                        Chat.warn("shortcuts cannot run other shortcuts");
                        return;
                     }

                     if (ix != index && this.active[ix].get() && this.commands[ix].get().strip().startsWith("/") && alias.equals(root(this.commands[ix].get()))
                        )
                      {
                        Chat.warn("another shortcut already points to /" + alias + ", shortcuts can't be chained");
                        return;
                     }
                  }

                  this.aliases[index].set("/" + alias);
                  this.commands[index].set(command);
                  this.active[index].set(true);
                  Chat.success("/" + alias + " saved" + (this.isEnabled() ? " and ready" : ", turn on Command Shortcuts to use it"));
               }
            }
         } else {
            Chat.warn("enter a full command starting with /, , or " + RouteDispatch.prefix());
         }
      } else {
         Chat.warn("join a world before applying a shortcut so its command names can be checked");
      }
   }

   private static String root(String text) {
      String value = text.strip();
      if (value.startsWith("/")) {
         value = value.substring(1);
      }

      int space = value.indexOf(32);
      return (space < 0 ? value : value.substring(0, space)).toLowerCase(Locale.ROOT);
   }

   private static boolean occupied(String alias) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.player.connection != null) {
         CommandDispatcher<?> server = minecraft.player.connection.getCommands();
         if (rootOccupied(server, alias)) {
            return true;
         } else {
            CommandDispatcher<?> client = ClientCommandInternals.getActiveDispatcher();
            return rootOccupied(client, alias);
         }
      } else {
         return true;
      }
   }

   private static boolean rootOccupied(CommandDispatcher<?> dispatcher, String alias) {
      if (dispatcher == null) {
         return false;
      } else {
         for (CommandNode<?> root : dispatcher.getRoot().getChildren()) {
            if (root.getName().equalsIgnoreCase(alias)) {
               return true;
            }
         }

         return false;
      }
   }

   public static boolean handle(String text) {
      CommandShortcutsModule module = instance;
      if (module != null && module.isEnabled() && text != null && text.startsWith("/")) {
         String alias = root(text);

         for (int i = 0; i < 20; i++) {
            if (module.active[i].get() && alias.equals(root(module.aliases[i].get()))) {
               if (occupied(alias)) {
                  Chat.warn("/" + alias + " is a server or client command now, skipped that shortcut");
                  return false;
               }

               String command = module.commands[i].get().strip();
               if (command.startsWith("/")) {
                  String targetRoot = root(command);

                  for (int other = 0; other < 20; other++) {
                     if (module.active[other].get() && targetRoot.equals(root(module.aliases[other].get()))) {
                        Chat.warn("shortcuts cannot run other shortcuts");
                        return true;
                     }
                  }
               }

               int end = text.indexOf(32);
               if (end >= 0 && !text.substring(end).isBlank()) {
                  command = command + text.substring(end);
               }

               if (!RouteDispatch.runAsTyped(command)) {
                  Chat.warn("the command for /" + alias + " doesn't work anymore, edit it and apply it again");
               }

               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }
}
