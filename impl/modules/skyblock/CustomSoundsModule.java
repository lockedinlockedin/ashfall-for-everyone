package com.notmeower.client.impl.modules.skyblock;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.HeaderSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.SoundSetting;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSentEvent;
import com.notmeower.client.impl.modules.movement.EtherwarpModule;
import com.notmeower.client.impl.utils.Secrets;
import com.notmeower.client.impl.utils.SoundTrace;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public class CustomSoundsModule extends Module {
   public static CustomSoundsModule I;
   private final HeaderSetting warpSection = this.register(new HeaderSetting("Etherwarp"));
   private final SoundSetting warpSound = this.register(
      new SoundSetting("Etherwarp Sound", "")
         .movedFrom("Etherwarp", "Etherwarp Sound")
         .describe("Plays when an etherwarp lands, in place of the normal sound.")
   );
   private final NumberSetting warpPitch = this.register(
      new NumberSetting("Etherwarp Pitch", 1.0, 0.5, 2.0, 0.05, "x")
         .movedFrom("Etherwarp", "Pitch")
         .describe("How high the etherwarp sound plays. 1 is normal.")
   );
   private final SoundSetting teleportSound = this.register(
      new SoundSetting("Teleport Sound", "")
         .movedFrom("Etherwarp", "Teleport Sound")
         .describe("Plays when the Aspect of the Void teleports you without sneaking, in place of the normal sound.")
   );
   private final NumberSetting teleportPitch = this.register(
      new NumberSetting("Teleport Pitch", 1.0, 0.5, 2.0, 0.05, "x")
         .movedFrom("Etherwarp", "Teleport Pitch")
         .describe("How high the teleport sound plays. 1 is normal.")
   );
   private final HeaderSetting itemSection = this.register(new HeaderSetting("Items"));
   private final SoundSetting bladeSound = this.register(
      new SoundSetting("Wither Blade Sound", "")
         .movedFrom("Etherwarp", "Wither Blade Sound")
         .describe("Plays when a Hyperion, Astraea, Valkyrie or Scylla uses its ability, in place of the explosion.")
   );
   private final NumberSetting bladePitch = this.register(
      new NumberSetting("Wither Blade Pitch", 1.0, 0.5, 2.0, 0.05, "x")
         .movedFrom("Etherwarp", "Wither Blade Pitch")
         .describe("How high the wither blade sound plays. 1 is normal.")
   );
   private final SoundSetting boomSound = this.register(
      new SoundSetting("Superboom Sound", "").describe("Plays when a Superboom or Infinityboom TNT blows a wall, in place of the explosion.")
   );
   private final NumberSetting boomPitch = this.register(
      new NumberSetting("Superboom Pitch", 1.0, 0.5, 2.0, 0.05, "x").describe("How high the superboom sound plays. 1 is normal.")
   );
   private final HeaderSetting dungeonSection = this.register(new HeaderSetting("Dungeons"));
   private final SoundSetting secretSound = this.register(
      new SoundSetting("Secret Aura Sound", "")
         .movedFrom("Secret Aura", "Click Sound")
         .describe("Plays each time Secret Aura clicks a secret, a door or a crystal. On a secret it replaces the secret's own sound.")
   );
   private final NumberSetting secretPitch = this.register(
      new NumberSetting("Secret Aura Pitch", 1.0, 0.5, 2.0, 0.05, "x")
         .movedFrom("Secret Aura", "Click Pitch")
         .describe("How high the secret aura sound plays. 1 is normal.")
   );
   private final SoundSetting batSound = this.register(new SoundSetting("Bat Death Sound", "").describe("Plays when a bat dies, in place of the normal sound."));
   private final NumberSetting batPitch = this.register(
      new NumberSetting("Bat Death Pitch", 1.0, 0.5, 2.0, 0.05, "x").describe("How high the bat death sound plays. 1 is normal.")
   );
   private static final float WARP_SOUND_MAX_PITCH = 0.75F;
   private static final long USE_MS = 1000L;
   private static final long EXPLOSION_MS = 1500L;
   private static final double RANGE = 16.0;
   private static final long SECRET_MUTE_MS = 3000L;
   private static final double SECRET_MUTE_RANGE = 1.5;
   private static final Identifier DRAGON_HURT = SoundEvents.ENDER_DRAGON_HURT.location();
   private static final Identifier ENDERMAN_TELEPORT = SoundEvents.ENDERMAN_TELEPORT.location();
   private static final Identifier EXPLODE = ((SoundEvent)SoundEvents.GENERIC_EXPLODE.value()).location();
   private static final Identifier BAT_DEATH = SoundEvents.BAT_DEATH.location();
   private static volatile long wandUsedAt;
   private static volatile long bladeUsedAt;
   private static volatile long boomUsedAt;
   private static volatile boolean explosionSounded = true;
   private final ConcurrentLinkedDeque<long[]> clickedSecrets = new ConcurrentLinkedDeque();

   public CustomSoundsModule() {
      super("Custom Sounds", "Your own sounds for etherwarps, item abilities, Secret Aura and bats", Category.SKYBLOCK_MISC, -1, true, false);
      I = this;
      pair(this.warpSound, this.warpPitch, this.warpSection);
      pair(this.teleportSound, this.teleportPitch, this.warpSection);
      pair(this.bladeSound, this.bladePitch, this.itemSection);
      pair(this.boomSound, this.boomPitch, this.itemSection);
      pair(this.secretSound, this.secretPitch, this.dungeonSection);
      pair(this.batSound, this.batPitch, this.dungeonSection);
   }

   private static void pair(SoundSetting sound, NumberSetting pitch, HeaderSetting section) {
      sound.pitchFrom(pitch::get);
      sound.revealedBy(section);
      pitch.revealedBy(section);
   }

   @Override
   public boolean onByDefault() {
      return true;
   }

   private static CustomSoundsModule on() {
      CustomSoundsModule module = I;
      return module != null && module.isEnabled() ? module : null;
   }

   public static void landed(LocalPlayer self) {
      CustomSoundsModule module = on();
      if (module != null) {
         boolean wand = EtherwarpHandler.isWand(self.getMainHandItem());
         if (!EtherwarpModule.routedWarp() && (!wand || !self.isShiftKeyDown())) {
            if (wand && System.currentTimeMillis() - wandUsedAt < 1000L) {
               module.teleportSound.play((float)module.teleportPitch.get());
            }
         } else {
            module.warpSound.play((float)module.warpPitch.get());
         }
      }
   }

   public static boolean replacesLanding(boolean transmission) {
      CustomSoundsModule module = on();
      return module != null && (transmission ? module.teleportSound.isSet() : module.warpSound.isSet());
   }

   public static void secretAuraClicked(BlockPos target, BlockState state) {
      CustomSoundsModule module = on();
      if (module != null) {
         module.secretSound.play((float)module.secretPitch.get());
         if (Secrets.isAuraTarget(state)) {
            module.clickedSecrets.add(new long[]{target.asLong(), System.currentTimeMillis()});
         }
      }
   }

   public static boolean replacesSecretAuraPling() {
      CustomSoundsModule module = on();
      return module != null && module.secretSound.isSet();
   }

   public static boolean secretAuraCrystal() {
      CustomSoundsModule module = on();
      if (module != null && module.secretSound.isSet()) {
         module.secretSound.play((float)module.secretPitch.get());
         return true;
      } else {
         return false;
      }
   }

   @EventHandler
   private void onSent(PacketSentEvent event) {
      boolean use = event.getPacket() instanceof ServerboundUseItemPacket;
      boolean hit = event.getPacket() instanceof ServerboundUseItemOnPacket
         || event.getPacket() instanceof ServerboundPlayerActionPacket action && action.getAction() == Action.START_DESTROY_BLOCK;
      if (use || hit) {
         LocalPlayer self = Minecraft.getInstance().player;
         if (self != null) {
            ItemStack held = self.getMainHandItem();
            long now = System.currentTimeMillis();
            if (use && EtherwarpHandler.isWand(held)) {
               wandUsedAt = now;
            } else if (use && isWitherBlade(held)) {
               bladeUsedAt = now;
               explosionSounded = false;
            } else if (isBoom(held)) {
               boomUsedAt = now;
               explosionSounded = false;
            }
         }
      }
   }

   private static String name(ItemStack stack) {
      return stack.getHoverName().getString().toLowerCase(Locale.ROOT);
   }

   private static boolean isWitherBlade(ItemStack stack) {
      String name = name(stack);
      return name.contains("hyperion") || name.contains("astraea") || name.contains("valkyrie") || name.contains("scylla");
   }

   private static boolean isBoom(ItemStack stack) {
      String name = name(stack);
      return name.contains("superboom") || name.contains("infinityboom") || name.contains("infiniboom");
   }

   @EventHandler
   private void onReceived(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundSoundPacket played) {
         this.serverSound(event, played);
      } else if (event.getPacket() instanceof ClientboundSoundEntityPacket played) {
         if (this.batSound.isSet() && ((SoundEvent)played.getSound().value()).location().equals(BAT_DEATH)) {
            event.cancel();
         }
      } else if (event.getPacket() instanceof ClientboundEntityEventPacket death && death.getEventId() == 3 && this.batSound.isSet()) {
         Minecraft minecraft = Minecraft.getInstance();
         minecraft.execute(() -> {
            if (minecraft.level != null && death.getEntity(minecraft.level) instanceof Bat) {
               this.batSound.play((float)this.batPitch.get());
            }
         });
      }
   }

   private void serverSound(PacketReceivedEvent event, ClientboundSoundPacket played) {
      Identifier id = ((SoundEvent)played.getSound().value()).location();
      long now = System.currentTimeMillis();
      if (this.warpSound.isSet() && id.equals(DRAGON_HURT) && played.getPitch() < 0.75F) {
         event.cancel();
      } else if (this.teleportSound.isSet() && id.equals(ENDERMAN_TELEPORT) && now - wandUsedAt < 1000L && near(played) && !shifting()) {
         event.cancel();
      } else if (this.bladeSound.isSet() && id.equals(ENDERMAN_TELEPORT) && now - bladeUsedAt < 1500L && near(played)) {
         event.cancel();
         explosionSound(this.bladeSound, this.bladePitch);
      } else if (id.equals(EXPLODE) && near(played)) {
         boolean blade = now - bladeUsedAt < 1500L;
         boolean boom = now - boomUsedAt < 1500L;
         boolean bladeLatest = blade && (!boom || bladeUsedAt >= boomUsedAt);
         SoundSetting sound = bladeLatest ? this.bladeSound : (boom ? this.boomSound : null);
         if (sound != null && sound.isSet()) {
            event.cancel();
            explosionSound(sound, bladeLatest ? this.bladePitch : this.boomPitch);
         }
      } else if (this.batSound.isSet() && id.equals(BAT_DEATH)) {
         event.cancel();
      }

      if (!event.isCancelled()) {
         this.secretSound(event, played, now);
      }
   }

   private static void explosionSound(SoundSetting sound, NumberSetting pitch) {
      if (!explosionSounded) {
         explosionSounded = true;
         sound.play((float)pitch.get());
      }
   }

   private void secretSound(PacketReceivedEvent event, ClientboundSoundPacket played, long now) {
      this.clickedSecrets.removeIf(entryx -> now - entryx[1] > 3000L);
      double nearest = Double.MAX_VALUE;

      for (long[] entry : this.clickedSecrets) {
         BlockPos pos = BlockPos.of(entry[0]);
         nearest = Math.min(nearest, Math.sqrt(pos.getCenter().distanceToSqr(played.getX(), played.getY(), played.getZ())));
      }

      if (nearest != Double.MAX_VALUE) {
         boolean mute = this.secretSound.isSet() && nearest <= 1.5;
         if (mute) {
            event.cancel();
         }

         if (Dev.on()) {
            SoundTrace.heard(
               "custom sounds",
               played.getSound(),
               played.getPitch(),
               played.getVolume(),
               played.getX(),
               played.getY(),
               played.getZ(),
               String.format(Locale.ROOT, "secret_dist=%.1f", nearest),
               mute
            );
         }
      }
   }

   private static boolean near(ClientboundSoundPacket played) {
      LocalPlayer self = Minecraft.getInstance().player;
      return self != null && self.distanceToSqr(played.getX(), played.getY(), played.getZ()) <= 256.0;
   }

   private static boolean shifting() {
      LocalPlayer self = Minecraft.getInstance().player;
      return self != null && self.isShiftKeyDown();
   }
}
