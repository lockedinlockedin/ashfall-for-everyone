package com.notmeower.client.impl.dungeon.practice;

import com.notmeower.client.autoroute.legit.LegitJournal;
import com.notmeower.client.impl.modules.dungeons.LegitAutoRoutesModule;
import com.notmeower.client.impl.modules.settings.PracticeRoomModule;
import com.notmeower.client.impl.utils.PingSimulator;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AfterDeath;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AllowDamage;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.EndTick;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.After;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.Before;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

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
public final class PracticeHooks {
   public static final String PASS_THROUGH = "ashfall_practice_pass_through";

   private PracticeHooks() {
   }

   public static void install() {
      ServerLifecycleEvents.SERVER_STOPPING.register(PracticeSession::stop);
      ServerTickEvents.END_SERVER_TICK.register((EndTick)server -> {
         PracticeSession session = PracticeSession.of(server);
         if (session != null && !LegitJournal.replaying()) {
            session.tick();
         }
      });
      CommandRegistrationCallback.EVENT.register((CommandRegistrationCallback)(dispatcher, context, selection) -> PracticeCommands.register(dispatcher));
      ClientTickEvents.END_CLIENT_TICK
         .register(
            (net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick)client -> PingSimulator.tick(PracticeRoomModule.simulatedPingMs())
         );
      UseItemCallback.EVENT.register((UseItemCallback)(player, level, hand) -> {
         ItemStack stack = player.getItemInHand(hand);
         if (!level.isClientSide()) {
            PracticeSession session = level instanceof ServerLevel server ? PracticeSession.of(server.getServer()) : null;
            if (session != null && player instanceof ServerPlayer serverPlayer) {
               session.used(serverPlayer);
               return ItemAbilities.use(session, serverPlayer, stack);
            } else {
               return InteractionResult.PASS;
            }
         } else {
            return (InteractionResult)(practiceOnClient() && ItemAbilities.handledOnClient(stack) ? InteractionResult.SUCCESS : InteractionResult.PASS);
         }
      });
      UseBlockCallback.EVENT.register((UseBlockCallback)(player, level, hand, hit) -> {
         if (!level.isClientSide() && hand == InteractionHand.MAIN_HAND) {
            PracticeSession session = level instanceof ServerLevel server ? PracticeSession.of(server.getServer()) : null;
            if (session != null && player instanceof ServerPlayer serverPlayer) {
               session.used(serverPlayer);
               if (PracticeItems.is(player.getMainHandItem(), "SUPERBOOM_TNT")) {
                  session.superboom.blast(serverPlayer, hit.getBlockPos());
                  return InteractionResult.SUCCESS;
               } else if (session.openDoor(serverPlayer, hit.getBlockPos())) {
                  return InteractionResult.SUCCESS;
               } else {
                  session.goldor.use(serverPlayer, hit.getBlockPos());
                  InteractionResult puzzle = session.puzzles.use(serverPlayer, hit.getBlockPos());
                  return puzzle != null ? puzzle : session.secrets.use(serverPlayer, hit.getBlockPos());
               }
            } else {
               return InteractionResult.PASS;
            }
         } else {
            return InteractionResult.PASS;
         }
      });
      UseEntityCallback.EVENT.register((UseEntityCallback)(player, level, hand, entity, hit) -> {
         if (!level.isClientSide() && hand == InteractionHand.MAIN_HAND) {
            PracticeSession session = level instanceof ServerLevel server ? PracticeSession.of(server.getServer()) : null;
            if (session != null && player instanceof ServerPlayer serverPlayer) {
               session.used(serverPlayer);
               InteractionResult terminal = session.goldor.useEntity(serverPlayer, entity);
               if (terminal != null) {
                  return terminal;
               } else {
                  InteractionResult puzzle = session.puzzles.useEntity(serverPlayer, entity);
                  return (InteractionResult)(puzzle == null ? InteractionResult.PASS : puzzle);
               }
            } else {
               return InteractionResult.PASS;
            }
         } else {
            return InteractionResult.PASS;
         }
      });
      ServerLivingEntityEvents.ALLOW_DAMAGE
         .register(
            (AllowDamage)(entity, source, amount) -> {
               PracticeSession session = entity.level() instanceof ServerLevel server ? PracticeSession.of(server.getServer()) : null;
               return session != null
                     && entity instanceof ServerPlayer
                     && source.getEntity() != null
                     && source.getEntity().entityTags().contains("ashfall_practice_mob")
                  ? false
                  : session == null || session.puzzles.damaged(entity, source, amount);
            }
         );
      ServerLivingEntityEvents.AFTER_DEATH.register((AfterDeath)(entity, source) -> {
         PracticeSession session = entity.level() instanceof ServerLevel server ? PracticeSession.of(server.getServer()) : null;
         if (session != null) {
            session.puzzles.died(entity);
            session.superboom.died(entity);
         }
      });
      AttackBlockCallback.EVENT.register((AttackBlockCallback)(player, level, hand, pos, direction) -> {
         if (!PracticeItems.is(player.getItemInHand(hand), "SUPERBOOM_TNT")) {
            return InteractionResult.PASS;
         } else if (level.isClientSide()) {
            return (InteractionResult)(practiceOnClient() ? InteractionResult.SUCCESS : InteractionResult.PASS);
         } else {
            PracticeSession session = level instanceof ServerLevel server ? PracticeSession.of(server.getServer()) : null;
            if (session != null && player instanceof ServerPlayer serverPlayer) {
               session.superboom.blast(serverPlayer, pos);
               return InteractionResult.SUCCESS;
            } else {
               return InteractionResult.PASS;
            }
         }
      });
      AttackBlockCallback.EVENT
         .register(
            (AttackBlockCallback)(player, level, hand, pos, direction) -> {
               if (!BreakerRules.chest(level.getBlockState(pos))) {
                  return InteractionResult.PASS;
               } else {
                  boolean practice = level.isClientSide()
                     ? practiceOnClient()
                     : level instanceof ServerLevel server && PracticeSession.of(server.getServer()) != null;
                  return (InteractionResult)(practice ? InteractionResult.FAIL : InteractionResult.PASS);
               }
            }
         );
      PlayerBlockBreakEvents.BEFORE.register((Before)(level, player, pos, state, entity) -> {
         PracticeSession session = level instanceof ServerLevel server ? PracticeSession.of(server.getServer()) : null;
         return session == null || session.breaker.mayBreak(player, pos, state);
      });
      PlayerBlockBreakEvents.AFTER.register((After)(level, player, pos, state, entity) -> {
         PracticeSession session = level instanceof ServerLevel server ? PracticeSession.of(server.getServer()) : null;
         if (session != null) {
            session.breaker.broke(player, pos, state, entity);
         }
      });
   }

   public static boolean stillFluid(ServerLevel level, BlockPos pos) {
      PracticeSession session = PracticeSession.of(level.getServer());
      return session != null && session.level == level && !session.flows(pos);
   }

   public static boolean stillBlocks(ServerLevel level) {
      PracticeSession session = PracticeSession.of(level.getServer());
      return session != null && session.level == level;
   }

   public static void swung(ServerPlayer player, InteractionHand hand) {
      PracticeSession session = PracticeSession.of(player.level().getServer());
      if (session != null && player.level() == session.level) {
         session.swung(player, hand);
      }
   }

   public static void secretRestored(ServerLevel level, Entity entity) {
      PracticeSession session = PracticeSession.of(level.getServer());
      if (session != null && session.level == level) {
         session.secrets.restored(entity);
      }
   }

   public static String resetRoom(MinecraftServer server, String room) {
      PracticeSession session = PracticeSession.of(server);
      if (session == null) {
         return null;
      } else {
         String said = session.resetRoom(room);
         session.breaker.refill();
         LegitAutoRoutesModule.practiceReset();
         return said;
      }
   }

   public static boolean isPractice(MinecraftServer server) {
      return server != null && PracticeSession.of(server) != null;
   }

   public static boolean practiceOnClient() {
      IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
      return server != null && PracticeSession.of(server) != null;
   }

   public static boolean auraBreak(BlockPos pos) {
      Minecraft minecraft = Minecraft.getInstance();
      IntegratedServer server = minecraft.getSingleplayerServer();
      PracticeSession session = server == null ? null : PracticeSession.of(server);
      if (session != null
         && minecraft.player != null
         && minecraft.level != null
         && !BreakerRules.chest(minecraft.level.getBlockState(pos))
         && session.breaker.reserve()) {
         UUID id = minecraft.player.getUUID();
         BlockPos at = pos.immutable();
         server.execute(() -> {
            if (PracticeSession.of(server) == session) {
               session.breaker.breakReserved(server.getPlayerList().getPlayer(id), at);
            }
         });
         return true;
      } else {
         return false;
      }
   }
}
