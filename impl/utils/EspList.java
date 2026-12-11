package com.notmeower.client.impl.utils;

import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.api.settings.StringSetting;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;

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
public final class EspList {
   private final Module owner;
   private final StringSetting list;
   private final Map<String, RgbSetting> colours = new LinkedHashMap();
   private int minted;

   public EspList(Module owner, String name, String defaults) {
      this.owner = owner;
      this.list = new StringSetting(name, defaults);
      this.list.onChange(this::sync);
   }

   public StringSetting setting() {
      return this.list;
   }

   public void attach() {
      this.sync();
   }

   public Set<String> ids() {
      return this.colours.keySet();
   }

   public int colourOf(String id) {
      RgbSetting row = (RgbSetting)this.colours.get(id);
      return row == null ? -1 : row.argb();
   }

   public boolean add(String id) {
      String wanted = one(id);
      if (wanted != null && !this.colours.containsKey(wanted)) {
         String text = this.list.get().trim();
         this.list.set(text.isEmpty() ? wanted : text + "," + wanted);
         return true;
      } else {
         return false;
      }
   }

   public boolean remove(String id) {
      String wanted = one(id);
      if (wanted != null && this.colours.containsKey(wanted)) {
         Set<String> kept = IdList.parse(this.list.get());
         kept.remove(wanted);
         this.list.set(String.join(",", kept));
         return true;
      } else {
         return false;
      }
   }

   public void clear() {
      this.list.set("");
   }

   private static String one(String id) {
      if (id == null) {
         return null;
      } else {
         Set<String> parsed = IdList.parse(id);
         return parsed.isEmpty() ? null : (String)parsed.iterator().next();
      }
   }

   private void sync() {
      Set<String> wanted = IdList.parse(this.list.get());
      List<Setting<?>> settings = this.owner.getSettings();
      Iterator<Map$Entry<String, RgbSetting>> it = this.colours.entrySet().iterator();

      while (it.hasNext()) {
         Map$Entry<String, RgbSetting> entry = (Map$Entry<String, RgbSetting>)it.next();
         if (!wanted.contains(entry.getKey())) {
            settings.remove(entry.getValue());
            it.remove();
         }
      }

      int at = settings.indexOf(this.list) + 1 + this.colours.size();

      for (String id : wanted) {
         if (!this.colours.containsKey(id)) {
            RgbSetting row = new RgbSetting(this.list.getName() + ": " + id, distinct(this.minted++)).label(id);
            this.colours.put(id, row);
            settings.add(at++, row);
         }
      }
   }

   private static int distinct(int index) {
      float hue = (0.11F + index * 0.618034F) % 1.0F;
      return 0xFF000000 | RgbSetting.hsvToRgb(hue, 0.72F, 1.0F);
   }
}
