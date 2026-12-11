package com.notmeower.client.impl.modules.rift;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix3x2fStack;

public class InfestedAura extends HeldClickAura {
   static final String VACUUM_ID = "TURBOMAX_VACUUM";
   private static final Pattern CAUGHT = Pattern.compile("You vacuumed a (Silverfish|Spider|Fly)!");
   private static final double ESP_RANGE = 48.0;
   private final BooleanSetting silverfish = this.register(new BooleanSetting("Silverfish", true).describe("Catches silverfish and boxes them in silver."));
   private final BooleanSetting flies = this.register(new BooleanSetting("Flies", true).describe("Catches flies and boxes them in brown."));
   private final BooleanSetting spiders = this.register(new BooleanSetting("Spiders", true).describe("Catches spiders and boxes them in dark red."));
   private final BooleanSetting swapOnClick = this.register(
      new BooleanSetting("Swap on Click", false)
         .describe(
            "Goes after one kind of vermin at a time. Left click with the vacuum in hand to switch between silverfish, flies and spiders; the kind being caught is shown under the crosshair."
         )
   );
   private InfestedAura.Vermin selected = InfestedAura.Vermin.SILVERFISH;
   private static boolean hudRegistered;

   public InfestedAura() {
      super("Infested Aura", "TURBOMAX_VACUUM");
      this.toggle()
         .describe(
            "While you hold the Turbomax Vacuum Cleaner, turns to the nearest vermin round the Infested House and keeps vacuuming it until it is caught, one at a time. Also boxes every vermin while the vacuum is in hand."
         );
      this.silverfish.visibleWhen(() -> !this.swapOnClick.get());
      this.flies.visibleWhen(() -> !this.swapOnClick.get());
      this.spiders.visibleWhen(() -> !this.swapOnClick.get());
      if (!hudRegistered) {
         hudRegistered = true;
         HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("ashfall", "infested_aura_kind"), (graphics, deltaTracker) -> {
            InfestedAura aura = armed();
            if (aura != null) {
               aura.drawKind(graphics);
            }
         });
      }
   }

   private static InfestedAura armed() {
      RiftQolModule rift = RiftQolModule.I;
      if (rift != null && rift.isEnabled()) {
         InfestedAura aura = rift.infestedAura;
         return aura.active() && aura.swapOnClick.get() && aura.heldNow() ? aura : null;
      } else {
         return null;
      }
   }

   public static boolean takesAttack() {
      InfestedAura aura = armed();
      if (aura == null) {
         return false;
      } else {
         aura.selected = aura.selected.next();
         aura.release();
         Logger.info("infested aura: swapped to kind=" + aura.selected.name().toLowerCase(Locale.ROOT));
         return true;
      }
   }

   public static boolean swallowsHeldAttack() {
      return armed() != null;
   }

   private void drawKind(GuiGraphicsExtractor graphics) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.screen == null) {
         Component text = Component.literal(this.selected.label);
         int width = minecraft.font.width(text);
         Matrix3x2fStack pose = graphics.pose();
         pose.pushMatrix();
         pose.translate(graphics.guiWidth() / 2.0F, graphics.guiHeight() / 2.0F + 16.0F);
         pose.scale(2.0F, 2.0F);
         graphics.textWithBackdrop(minecraft.font, text, -width / 2, 0, width, ARGB.white(255));
         pose.popMatrix();
      }
   }

   static InfestedAura.Vermin vermin(Entity entity) {
      if (entity instanceof Silverfish fish) {
         return fish.getAttributeBaseValue(Attributes.MAX_HEALTH) == 8.0 ? InfestedAura.Vermin.SILVERFISH : null;
      } else {
         if (entity instanceof ArmorStand stand) {
            String skin = RiftMobs.wornSkin(stand);
            if ("8fdf62d4e03ca594c8cd21dd175327f1cf77c4bc057a0959603d83a68ba27008".equals(skin)) {
               return InfestedAura.Vermin.SPIDER;
            }

            if ("7eefcb90c1030cbaff62790e690158fd18639cca5fe1f72442bd9efd5aaf422a".equals(skin)) {
               return InfestedAura.Vermin.FLY;
            }
         }

         return null;
      }
   }

   private boolean wanted(InfestedAura.Vermin kind) {
      if (kind == null) {
         return false;
      } else if (this.swapOnClick.get()) {
         return kind == this.selected;
      } else {
         return switch (kind) {
            case SILVERFISH -> this.silverfish.get();
            case FLY -> this.flies.get();
            case SPIDER -> this.spiders.get();
         };
      }
   }

   @Override
   boolean isTarget(Entity entity) {
      return this.wanted(vermin(entity));
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      this.tick();
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         Matcher caught = CAUGHT.matcher(event.getMessage().replaceAll("§.", "").strip());
         if (caught.matches()) {
            Logger.info("infested aura: vacuumed kind=" + caught.group(1).toLowerCase(Locale.ROOT) + " locked=" + this.locked().size());
            this.release();
         }
      }
   }

   @EventHandler
   private void onOverlay(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null && this.heldNow() && !minecraft.options.hideGui && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
            AABB search = self.getBoundingBox().inflate(48.0);

            for (Entity entity : minecraft.level.getEntities(self, search, this::isTarget)) {
               InfestedAura.Vermin kind = vermin(entity);
               AABB box = entity instanceof ArmorStand stand
                  ? RiftMobs.wornHead(stand, partialTick)
                  : entity.getBoundingBox().move(entity.getPosition(partialTick).subtract(entity.position()));
               WorldRender.box(view, box, kind.colour, 1.5F, 0.15F);
            }
         }
      }
   }

   static enum Vermin {
      SILVERFISH("Silverfish", -4933184),
      FLY("Flies", -9747421),
      SPIDER("Spiders", -8778740);

      final String label;
      final int colour;

      private Vermin(String label, int colour) {
         this.label = label;
         this.colour = colour;
      }

      InfestedAura.Vermin next() {
         return values()[(this.ordinal() + 1) % values().length];
      }
   }
}
