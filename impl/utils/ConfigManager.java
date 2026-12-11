package com.notmeower.client.impl.utils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ColorSetting;
import com.notmeower.client.api.settings.GradientSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Logger;
import fr.mrrp.Transpile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map$Entry;
import java.util.Set;
import java.util.stream.Stream;

@Transpile
public class ConfigManager {
   private Gson gson = new GsonBuilder().setPrettyPrinting().create();
   private final Path root;
   private final Path path;
   private final Path profiles;
   private boolean loading;
   private boolean ready;
   private final JsonObject unclaimed = new JsonObject();

   public ConfigManager() {
      this(configRoot().resolve("client"));
      ConfigPaths.migrateLegacyLayout();
   }

   ConfigManager(Path root) {
      this.root = root;
      this.path = root.resolve("config.json");
      this.profiles = root.resolve("Profiles");
   }

   private static Path configRoot() {
      return ConfigPaths.root();
   }

   public void load() {
      this.loading = true;

      try {
         if (!Files.exists(this.path, new LinkOption[0])) {
            for (Module module : AshFallClient.modules.getModules()) {
               startIfDefault(module);
            }

            this.loading = false;
            this.ready = true;
            Welcome.arm();
            this.save();
            return;
         }

         String text;
         try {
            text = Files.readString(this.path);
         } catch (IOException var6) {
            Logger.error("config could not be read, not saving over it this session: " + var6.getMessage());
            this.loading = false;
            return;
         }

         JsonObject root;
         try {
            root = JsonParser.parseString(text).getAsJsonObject();
         } catch (RuntimeException var7) {
            Logger.error("config could not be parsed: " + var7.getMessage());
            if (!SafeFiles.keepAside(this.path)) {
               this.loading = false;
               return;
            }

            Welcome.armUnreadable();

            for (Module module : AshFallClient.modules.getModules()) {
               startIfDefault(module);
            }

            root = null;
         }

         if (root != null) {
            this.apply(root);
            Logger.info("config loaded, path=" + this.path);
         }
      } catch (RuntimeException var8) {
         Logger.error("config load failed part way: " + var8.getMessage());
         if (!SafeFiles.keepAside(this.path)) {
            this.loading = false;
            return;
         }
      }

      this.loading = false;
      this.ready = true;
      this.save();
   }

   public void save() {
      if (!this.loading && this.ready) {
         try {
            SafeFiles.write(this.path, this.gson.toJson(this.snapshot()));
         } catch (IOException var2) {
            Logger.error("config save failed: " + var2.getMessage());
         }
      }
   }

   public List<String> profiles() {
      List<String> names = new ArrayList();
      if (!Files.isDirectory(this.profiles, new LinkOption[0])) {
         return names;
      } else {
         try {
            Stream<Path> files = Files.list(this.profiles);

            try {
               files.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(p -> {
                  String file = p.getFileName().toString();
                  names.add(file.substring(0, file.length() - 5));
               });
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
         } catch (IOException var7) {
            Logger.error("profile list failed: " + var7.getMessage());
         }

         names.sort(String::compareToIgnoreCase);
         return names;
      }
   }

   public boolean saveProfile(String name) {
      String id = sanitise(name);
      if (id.isEmpty()) {
         return false;
      } else {
         try {
            SafeFiles.write(this.profiles.resolve(id + ".json"), this.gson.toJson(this.snapshot()));
            Logger.info("profile saved, name=" + id);
            return true;
         } catch (IOException var4) {
            Logger.error("profile save failed, name=" + id + ", error=" + var4.getMessage());
            return false;
         }
      }
   }

   public boolean loadProfile(String name) {
      String id = sanitise(name);
      Path file = this.profiles.resolve(id + ".json");
      if (!id.isEmpty() && Files.exists(file, new LinkOption[0])) {
         this.loading = true;

         try {
            this.apply(JsonParser.parseString(Files.readString(file)).getAsJsonObject());
            Logger.info("profile loaded, name=" + id);
         } catch (IOException | RuntimeException var5) {
            Logger.error("profile load failed, name=" + id + ", error=" + var5.getMessage());
            this.loading = false;
            return false;
         }

         this.loading = false;
         this.save();
         return true;
      } else {
         return false;
      }
   }

   public boolean deleteProfile(String name) {
      String id = sanitise(name);
      if (id.isEmpty()) {
         return false;
      } else {
         try {
            boolean removed = Files.deleteIfExists(this.profiles.resolve(id + ".json"));
            if (removed) {
               Logger.info("profile deleted, name=" + id);
            }

            return removed;
         } catch (IOException var4) {
            Logger.error("profile delete failed, name=" + id + ", error=" + var4.getMessage());
            return false;
         }
      }
   }

   public boolean hasProfile(String name) {
      String id = sanitise(name);
      return !id.isEmpty() && Files.exists(this.profiles.resolve(id + ".json"), new LinkOption[0]);
   }

   public boolean isLoading() {
      return this.loading;
   }

   public void bulk(Runnable body) {
      boolean was = this.loading;
      this.loading = true;

      try {
         body.run();
      } finally {
         this.loading = was;
      }

      this.save();
   }

   public String profileId(String name) {
      return sanitise(name);
   }

   private static String sanitise(String name) {
      return name == null ? "" : name.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "-");
   }

   private void apply(JsonObject root) {
      JsonObject modules = root.has("modules") && root.get("modules").isJsonObject() ? root.getAsJsonObject("modules") : new JsonObject();
      Set<String> claimed = new HashSet();

      for (Module module : AshFallClient.modules.getModules()) {
         claimed.add(module.getName());
         Collections.addAll(claimed, module.legacyNames());

         try {
            this.applyOne(module, modules);
         } catch (Throwable var7) {
            Logger.error("config: '" + module.getName() + "' could not be restored, the rest of the config still loaded: " + var7);
         }
      }

      for (Map$Entry<String, JsonElement> entry : modules.entrySet()) {
         if (!claimed.contains(entry.getKey())) {
            this.unclaimed.add(entry.getKey(), entry.getValue().deepCopy());
         }
      }
   }

   private void applyOne(Module module, JsonObject modules) {
      JsonObject own = stored(modules, module.getName());
      JsonObject data = own;

      for (int i = 0; data == null && i < module.legacyNames().length; i++) {
         data = stored(modules, module.legacyNames()[i]);
      }

      if (data != null && data.has("key") && data.get("key").isJsonPrimitive()) {
         try {
            module.setKey(data.get("key").getAsInt());
         } catch (NumberFormatException var14) {
            Logger.error("config: '" + module.getName() + "' has an unreadable key bind, left unbound: " + data.get("key"));
         }
      }

      JsonObject settings = data != null && data.has("settings") && data.get("settings").isJsonObject() ? data.getAsJsonObject("settings") : new JsonObject();
      Set<Setting<?>> done = Collections.newSetFromMap(new IdentityHashMap());

      while (true) {
         List<Setting<?>> pending = new ArrayList();

         for (Setting<?> setting : module.getSettings()) {
            if (done.add(setting)) {
               pending.add(setting);
            }
         }

         if (pending.isEmpty()) {
            Boolean enabled = flag(own);

            for (String legacy : module.legacyNames()) {
               Boolean was = flag(stored(modules, legacy));
               if (was != null) {
                  enabled = enabled == null ? was : enabled || was;
               }
            }

            if (enabled != null) {
               module.setEnabled(enabled);
            } else {
               startIfDefault(module);
            }

            return;
         }

         for (Setting<?> settingx : pending) {
            try {
               applySetting(settingx, settings, modules);
            } catch (RuntimeException var13) {
               Logger.error("config: '" + module.getName() + "' setting '" + settingx.getName() + "' has an unreadable value, left at its default: " + var13);
            }
         }
      }
   }

   private static void startIfDefault(Module module) {
      if (module.onByDefault() && !module.isEnabled()) {
         try {
            module.setEnabled(true);
         } catch (Throwable var2) {
            Logger.error("config: '" + module.getName() + "' could not start by default: " + var2);
         }
      }
   }

   private static void applySetting(Setting<?> setting, JsonObject settings, JsonObject modules) {
      JsonElement value = settings.get(setting.getName());
      if (value == null && setting.legacyName() != null) {
         value = settings.get(setting.legacyName());
      }

      if (value == null) {
         value = moved(modules, setting);
      }

      if (value != null && value.isJsonPrimitive()) {
         if (setting instanceof BooleanSetting bool) {
            bool.setValue(value.getAsBoolean());
         } else if (setting instanceof ColorSetting color) {
            color.setValue(value.getAsInt());
         } else if (setting instanceof RgbSetting rgb) {
            rgb.setValue(value.getAsInt());
         } else if (setting instanceof NumberSetting number) {
            number.setValue(value.getAsDouble());
         } else if (setting instanceof ModeSetting mode) {
            mode.setValue(value.getAsString());
         } else if (setting instanceof KeybindSetting keybind) {
            keybind.setValue(value.getAsInt());
         } else if (setting instanceof GradientSetting gradient) {
            gradient.setValue(value.getAsString());
         } else if (setting instanceof StringSetting string) {
            string.setValue(value.getAsString());
         }
      }
   }

   private static JsonObject stored(JsonObject modules, String name) {
      return modules.has(name) && modules.get(name).isJsonObject() ? modules.getAsJsonObject(name) : null;
   }

   private static Boolean flag(JsonObject data) {
      return data != null && data.has("enabled") && data.get("enabled").isJsonPrimitive() ? data.get("enabled").getAsBoolean() : null;
   }

   private static JsonElement moved(JsonObject modules, Setting<?> setting) {
      if (setting.movedFromModule() == null) {
         return null;
      } else {
         JsonObject old = stored(modules, setting.movedFromModule());
         if (old == null) {
            return null;
         } else if ("enabled".equals(setting.movedFromSetting())) {
            return old.get("enabled");
         } else {
            return old.has("settings") && old.get("settings").isJsonObject() ? old.getAsJsonObject("settings").get(setting.movedFromSetting()) : null;
         }
      }
   }

   private JsonObject snapshot() {
      JsonObject root = new JsonObject();
      JsonObject modules = new JsonObject();

      for (Module module : AshFallClient.modules.getModules()) {
         JsonObject data = new JsonObject();
         JsonObject settings = new JsonObject();
         data.addProperty("enabled", module.isEnabled());
         data.addProperty("key", module.getKey());

         for (Setting<?> setting : module.getSettings()) {
            Object value = setting.getValue();
            if (value instanceof Boolean bool) {
               settings.addProperty(setting.getName(), bool);
            } else if (value instanceof Number number) {
               settings.addProperty(setting.getName(), number);
            } else if (value instanceof String string) {
               settings.addProperty(setting.getName(), string);
            }
         }

         data.add("settings", settings);
         modules.add(module.getName(), data);
      }

      for (Map$Entry<String, JsonElement> entry : this.unclaimed.entrySet()) {
         if (!modules.has(entry.getKey())) {
            modules.add(entry.getKey(), entry.getValue());
         }
      }

      root.add("modules", modules);
      return root;
   }
}
