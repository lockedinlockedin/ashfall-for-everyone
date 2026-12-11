package com.notmeower.client.gui;

import com.notmeower.client.autoroute.WithoutBlocks;
import com.notmeower.client.autoroute.api.Step;
import com.notmeower.client.autoroute.ring.PlacedRing;
import com.notmeower.client.autoroute.steps.BreakAction$Boom;
import com.notmeower.client.autoroute.steps.BreakAction$Destroy;
import com.notmeower.client.autoroute.steps.EtherwarpAction;
import com.notmeower.client.autoroute.steps.WaitSecrets;
import com.notmeower.client.autoroute.steps.WaitTicks;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.gui.RouteEditScreen.Health;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.modules.movement.AutoRouteModule;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.ui.AshFallListScreen;
import com.notmeower.client.render.ui.AshFallListScreen.Footer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(types = {ObfuscationTypes.DEBUG_STRIPPING, ObfuscationTypes.METHOD_INLINER})
public final class RouteEditScreen extends AshFallListScreen {
   private final String config;
   private final Room room;
   private List<PlacedRing> rows = List.of();
   private final Map<PlacedRing, Health> healthCache = new IdentityHashMap();
   private int healthVersion = -1;
   private long healthSecond = Long.MIN_VALUE;

   public RouteEditScreen(String config, Room room) {
      super("Route", null);
      this.config = config;
      this.room = room;
   }

   private static AutoRouteModule module() {
      return AutoRouteModule.I;
   }

   private Health health(PlacedRing ring) {
      Minecraft minecraft = Minecraft.getInstance();
      AutoRouteModule module = module();
      if (module != null && minecraft.level != null) {
         int version = module.book().version();
         long second = minecraft.level.getGameTime() / 20L;
         if (version != this.healthVersion || second != this.healthSecond) {
            this.healthVersion = version;
            this.healthSecond = second;
            this.healthCache.clear();
         }
      }

      return (Health)this.healthCache.computeIfAbsent(ring, RouteEditScreen::judge);
   }

   private static Health judge(PlacedRing ring) {
      Minecraft minecraft = Minecraft.getInstance();
      AutoRouteModule module = module();
      if (!(minecraft.level != null && module != null && ring.action() instanceof EtherwarpAction warp)) {
         return Health.UNKNOWN;
      } else if (minecraft.level.isLoaded(warp.target()) && minecraft.level.isLoaded(ring.pos())) {
         BlockGetter view = WithoutBlocks.of(minecraft.level, module.book().brokenBefore(ring));
         Vec3 feet = new Vec3(ring.pos().getX() + 0.5, ring.pos().getY(), ring.pos().getZ() + 0.5);
         if (Etherwarps.lands(view, feet, warp.target(), warp.aim())) {
            return Health.FINE;
         } else {
            return Etherwarps.aimAtVisible(view, feet, warp.target()) == null ? Health.BROKEN : Health.RESCUED;
         }
      } else {
         return Health.UNKNOWN;
      }
   }

   @Override
   protected String kicker() {
      return "AUTO ROUTE";
   }

   @Override
   protected String title() {
      Room here = this.room == null ? DungeonScanner.current() : this.room;
      return here == null ? "Rings here" : here.data().name();
   }

   @Override
   protected String subtitle() {
      int hops = 0;
      int trouble = 0;

      for (PlacedRing ring : this.rows) {
         if (ring.action() instanceof EtherwarpAction) {
            hops++;
            Health state = this.health(ring);
            if (state == Health.RESCUED || state == Health.BROKEN) {
               trouble++;
            }
         }
      }

      return "config '"
         + this.config
         + "'  ·  "
         + this.rows.size()
         + " ring(s), "
         + hops
         + " teleport(s)"
         + (trouble == 0 ? "  ·  all of them still reach" : "  ·  " + trouble + " need looking at");
   }

   @Override
   protected int rowCount() {
      AutoRouteModule module = module();
      this.rows = module == null ? List.of() : module.book().placed();
      return this.rows.size();
   }

   @Override
   protected String emptyMessage() {
      return "no rings in this room yet, stand somewhere and .ar add warp";
   }

   @Override
   protected void onActivate(int index) {
   }

   @Override
   protected void drawRow(int index, float x, float y, float width, float height, boolean hovered, boolean isSelected) {
      if (index < this.rows.size()) {
         PlacedRing ring = (PlacedRing)this.rows.get(index);
         Health state = this.health(ring);
         SkijaRenderer.rect(x, y, width, height, isSelected ? -14801865 : (hovered ? -14999760 : -15460570), 10.0F);
         SkijaRenderer.hollowRect(x, y, width, height, 0.7F, state == Health.BROKEN ? -2526357 : -14473415, 10.0F);
         SkijaRenderer.textBold(ring.pos().toShortString(), x + 12.0F, y + 10.0F, 8.5F, -788994);
         SkijaRenderer.text(ring.action().describe(), x + 12.0F, y + 27.0F, 7.5F, -7630944);
         if (ring.action() instanceof EtherwarpAction warp) {
            SkijaRenderer.text("→  " + warp.landing().toShortString(), x + 120.0F, y + 11.0F, 7.5F, -7630944);
            if (!state.label.isEmpty()) {
               SkijaRenderer.text(state.label, x + 120.0F, y + 27.0F, 7.0F, state.colour);
            } else {
               SkijaRenderer.text(
                  String.format(Locale.ROOT, "%.0f blocks", Math.sqrt(warp.landing().distSqr(ring.pos()))), x + 120.0F, y + 27.0F, 7.0F, -11907751
               );
            }
         } else {
            String detail = detail(ring.action());
            if (detail != null) {
               SkijaRenderer.text(detail, x + 120.0F, y + 11.0F, 7.5F, -7630944);
            }
         }

         float right = x + width - 10.0F;
         right = this.control(right, y, height, "×", () -> this.remove(ring));
         right = this.control(right, y, height, "▼", () -> this.move(ring, 1));
         right = this.control(right, y, height, "▲", () -> this.move(ring, -1));
         if (ring.action() instanceof WaitSecrets wait) {
            right = this.control(right, y, height, "+", () -> this.replace(ring, new WaitSecrets(wait.count() + 1)));
            this.control(right, y, height, "−", () -> this.replace(ring, new WaitSecrets(Math.max(1, wait.count() - 1))));
         } else if (ring.action() instanceof WaitTicks wait) {
            right = this.control(right, y, height, "+", () -> this.replace(ring, new WaitTicks(wait.ticks() + 5)));
            this.control(right, y, height, "−", () -> this.replace(ring, new WaitTicks(Math.max(1, wait.ticks() - 5))));
         }
      }
   }

   private float control(float right, float rowY, float rowHeight, String glyph, Runnable action) {
      float size = 22.0F;
      float x = right - size;
      float y = rowY + (rowHeight - size) * 0.5F;
      SkijaRenderer.rect(x, y, size, size, -15723744, 6.0F);
      SkijaRenderer.hollowRect(x, y, size, size, 0.7F, -14473415, 6.0F);
      SkijaRenderer.textBold(glyph, x + (size - SkijaRenderer.textWidthBold(glyph, 8.0F)) * 0.5F, y + 7.0F, 8.0F, -7630944);
      this.rowButton(x, y, size, size, action);
      return x - 4.0F;
   }

   private static String detail(Step step) {
      if (step instanceof BreakAction$Destroy destroy) {
         return destroy.positions().size() + " block(s), .ar edit to pick them";
      } else if (step instanceof BreakAction$Boom boom) {
         return boom.positions().size() + " block(s)";
      } else if (step instanceof WaitSecrets wait) {
         return "waits for " + wait.count() + " more secret(s)";
      } else {
         return step instanceof WaitTicks wait ? "waits " + wait.ticks() + " tick(s)" : null;
      }
   }

   private void remove(PlacedRing ring) {
      AutoRouteModule module = module();
      if (module != null) {
         module.book().snapshot();
         module.book().drop(ring.source());
         module.rearm();
      }
   }

   private void move(PlacedRing ring, int by) {
      AutoRouteModule module = module();
      if (module != null) {
         module.book().snapshot();
         module.book().reorder(this.config, ring.source(), by);
         module.rearm();
      }
   }

   private void replace(PlacedRing ring, Step action) {
      AutoRouteModule module = module();
      if (module != null) {
         module.book().snapshot();
         module.book().reaim(this.config, ring.source(), DungeonScanner.current(), action);
         module.rearm();
      }
   }

   @Override
   protected List<Footer> footer() {
      List<Footer> out = new ArrayList();
      out.add(new Footer("UNDO", false, module() != null, () -> {
         AutoRouteModule module = module();
         if (module != null && module.book().undo()) {
            module.rearm();
         }
      }));
      out.add(new Footer("DONE", true, true, () -> this.onClose()));
      return out;
   }
}
