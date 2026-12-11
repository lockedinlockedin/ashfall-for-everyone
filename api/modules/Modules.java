package com.notmeower.client.api.modules;

import com.notmeower.client.impl.modules.combat.AimAssistModule;
import com.notmeower.client.impl.modules.combat.AntiFireballModule;
import com.notmeower.client.impl.modules.combat.AutoBandageModule;
import com.notmeower.client.impl.modules.combat.AutoClickerModule;
import com.notmeower.client.impl.modules.combat.BacktrackModule;
import com.notmeower.client.impl.modules.combat.JumpResetModule;
import com.notmeower.client.impl.modules.combat.KeepRangeModule;
import com.notmeower.client.impl.modules.combat.KillAuraModule;
import com.notmeower.client.impl.modules.combat.PvpAuraModule;
import com.notmeower.client.impl.modules.combat.SkyblockAuraModule;
import com.notmeower.client.impl.modules.combat.TickBaseModule;
import com.notmeower.client.impl.modules.combat.WTapModule;
import com.notmeower.client.impl.modules.dungeons.AutoClearModule;
import com.notmeower.client.impl.modules.dungeons.AutoCloseModule;
import com.notmeower.client.impl.modules.dungeons.AutoCroesusModule;
import com.notmeower.client.impl.modules.dungeons.AutoM5Module;
import com.notmeower.client.impl.modules.dungeons.AutoP3Module;
import com.notmeower.client.impl.modules.dungeons.AutoP5Module;
import com.notmeower.client.impl.modules.dungeons.AutoRelicModule;
import com.notmeower.client.impl.modules.dungeons.AutoSecretsModule;
import com.notmeower.client.impl.modules.dungeons.BloodBlinkModule;
import com.notmeower.client.impl.modules.dungeons.BloodCampModule;
import com.notmeower.client.impl.modules.dungeons.BonzoHelperModule;
import com.notmeower.client.impl.modules.dungeons.DeathTickTimerModule;
import com.notmeower.client.impl.modules.dungeons.DojoQolModule;
import com.notmeower.client.impl.modules.dungeons.DungeonBreakerAuraModule;
import com.notmeower.client.impl.modules.dungeons.DungeonMapModule;
import com.notmeower.client.impl.modules.dungeons.DungeonWaypointsModule;
import com.notmeower.client.impl.modules.dungeons.EtherwarpAimbotModule;
import com.notmeower.client.impl.modules.dungeons.FullBlockModule;
import com.notmeower.client.impl.modules.dungeons.LegitAutoRoutesModule;
import com.notmeower.client.impl.modules.dungeons.P3SolversModule;
import com.notmeower.client.impl.modules.dungeons.PuzzleSolversModule;
import com.notmeower.client.impl.modules.dungeons.SecretAuraModule;
import com.notmeower.client.impl.modules.dungeons.SoloClearBotModule;
import com.notmeower.client.impl.modules.dungeons.StormBowModule;
import com.notmeower.client.impl.modules.dungeons.TermAuraModule;
import com.notmeower.client.impl.modules.dungeons.TrueSplitsModule;
import com.notmeower.client.impl.modules.dungeons.WitherAimbotModule;
import com.notmeower.client.impl.modules.dungeons.esp.DungeonEspModule;
import com.notmeower.client.impl.modules.dungeons.leaps.LeapsModule;
import com.notmeower.client.impl.modules.housing.AntiKnockbackModule;
import com.notmeower.client.impl.modules.housing.CheatDetectorModule;
import com.notmeower.client.impl.modules.housing.FlyModule;
import com.notmeower.client.impl.modules.housing.HClipModule;
import com.notmeower.client.impl.modules.housing.ReachModule;
import com.notmeower.client.impl.modules.housing.SpeedModule;
import com.notmeower.client.impl.modules.housing.VClipModule;
import com.notmeower.client.impl.modules.macros.AccessoryBuyerModule;
import com.notmeower.client.impl.modules.macros.AlchemyModule;
import com.notmeower.client.impl.modules.macros.AutoChestModule;
import com.notmeower.client.impl.modules.macros.AutoExperimentModule;
import com.notmeower.client.impl.modules.macros.AutoHarpModule;
import com.notmeower.client.impl.modules.macros.AutoJacobusModule;
import com.notmeower.client.impl.modules.macros.AutoSellModule;
import com.notmeower.client.impl.modules.macros.ChestStealerModule;
import com.notmeower.client.impl.modules.macros.CommandShortcutsModule;
import com.notmeower.client.impl.modules.macros.HealSlotsModule;
import com.notmeower.client.impl.modules.macros.InventoryCleanerModule;
import com.notmeower.client.impl.modules.macros.InventoryMacroModule;
import com.notmeower.client.impl.modules.macros.InventorySorterModule;
import com.notmeower.client.impl.modules.macros.KeybindShortcutsModule;
import com.notmeower.client.impl.modules.macros.MacroCheckModule;
import com.notmeower.client.impl.modules.macros.MinionMakerModule;
import com.notmeower.client.impl.modules.macros.NukerModule;
import com.notmeower.client.impl.modules.macros.SlotLockModule;
import com.notmeower.client.impl.modules.mining.AutoDivanToolsModule;
import com.notmeower.client.impl.modules.mining.AutoNucleusModule;
import com.notmeower.client.impl.modules.mining.AutoPowderChestModule;
import com.notmeower.client.impl.modules.mining.PinglessHardstoneModule;
import com.notmeower.client.impl.modules.misc.AntiBotModule;
import com.notmeower.client.impl.modules.misc.AntiNickerModule;
import com.notmeower.client.impl.modules.misc.AntiSwapModule;
import com.notmeower.client.impl.modules.misc.AutoBedDefendModule;
import com.notmeower.client.impl.modules.misc.AutoBoxInModule;
import com.notmeower.client.impl.modules.misc.AutoDepositModule;
import com.notmeower.client.impl.modules.misc.AutoToolModule;
import com.notmeower.client.impl.modules.misc.BedNukerModule;
import com.notmeower.client.impl.modules.misc.ConfigingBlocksModule;
import com.notmeower.client.impl.modules.misc.CrownValueModule;
import com.notmeower.client.impl.modules.misc.FastPlaceModule;
import com.notmeower.client.impl.modules.misc.FunnyChatModule;
import com.notmeower.client.impl.modules.misc.GhostBlocksModule;
import com.notmeower.client.impl.modules.misc.PrivacyModule;
import com.notmeower.client.impl.modules.misc.PvpAutoplayModule;
import com.notmeower.client.impl.modules.misc.SpeedMineModule;
import com.notmeower.client.impl.modules.misc.VersionBridgeModule;
import com.notmeower.client.impl.modules.movement.AlignModule;
import com.notmeower.client.impl.modules.movement.AotvPathfinderModule;
import com.notmeower.client.impl.modules.movement.AutoRouteModule;
import com.notmeower.client.impl.modules.movement.BunnyhopModule;
import com.notmeower.client.impl.modules.movement.CrowdBoostModule;
import com.notmeower.client.impl.modules.movement.EtherwarpModule;
import com.notmeower.client.impl.modules.movement.FullStopModule;
import com.notmeower.client.impl.modules.movement.InvWalkModule;
import com.notmeower.client.impl.modules.movement.KeepSprintModule;
import com.notmeower.client.impl.modules.movement.MoveFixModule;
import com.notmeower.client.impl.modules.movement.NoPushOutOfBlocksModule;
import com.notmeower.client.impl.modules.movement.PathfinderModule;
import com.notmeower.client.impl.modules.movement.PathfinderPointsModule;
import com.notmeower.client.impl.modules.movement.SafeWalkModule;
import com.notmeower.client.impl.modules.movement.ScaffoldModule;
import com.notmeower.client.impl.modules.movement.StasisModule;
import com.notmeower.client.impl.modules.movement.TickBlinkModule;
import com.notmeower.client.impl.modules.movement.TimerModule;
import com.notmeower.client.impl.modules.movement.VelocityModule;
import com.notmeower.client.impl.modules.partygames.HideAndSeekModule;
import com.notmeower.client.impl.modules.partygames.MurderMysteryModule;
import com.notmeower.client.impl.modules.render.AmbianceModule;
import com.notmeower.client.impl.modules.render.ArrayListModule;
import com.notmeower.client.impl.modules.render.AshImpactModule;
import com.notmeower.client.impl.modules.render.AspectRatioModule;
import com.notmeower.client.impl.modules.render.BlockEspModule;
import com.notmeower.client.impl.modules.render.CameraModule;
import com.notmeower.client.impl.modules.render.ChatInGuiModule;
import com.notmeower.client.impl.modules.render.ChatModule;
import com.notmeower.client.impl.modules.render.ChestEspModule;
import com.notmeower.client.impl.modules.render.ChinaHatModule;
import com.notmeower.client.impl.modules.render.CrystalHollowsMapModule;
import com.notmeower.client.impl.modules.render.CustomCapeModule;
import com.notmeower.client.impl.modules.render.CustomInventoryModule;
import com.notmeower.client.impl.modules.render.CustomSkyModule;
import com.notmeower.client.impl.modules.render.DamageTagsModule;
import com.notmeower.client.impl.modules.render.FairySoulsModule;
import com.notmeower.client.impl.modules.render.FreecamModule;
import com.notmeower.client.impl.modules.render.FreelookModule;
import com.notmeower.client.impl.modules.render.FullbrightModule;
import com.notmeower.client.impl.modules.render.HandModule;
import com.notmeower.client.impl.modules.render.HotbarModule;
import com.notmeower.client.impl.modules.render.InfoModule;
import com.notmeower.client.impl.modules.render.InventoryHudModule;
import com.notmeower.client.impl.modules.render.ItemCompareModule;
import com.notmeower.client.impl.modules.render.ItemEspModule;
import com.notmeower.client.impl.modules.render.ItemRarityModule;
import com.notmeower.client.impl.modules.render.MaskTimerModule;
import com.notmeower.client.impl.modules.render.MobEspModule;
import com.notmeower.client.impl.modules.render.MusicOverlayModule;
import com.notmeower.client.impl.modules.render.PlayerEspModule;
import com.notmeower.client.impl.modules.render.PlayerModelModule;
import com.notmeower.client.impl.modules.render.PostProcessingModule;
import com.notmeower.client.impl.modules.render.QolVisualsModule;
import com.notmeower.client.impl.modules.render.RunStatsModule;
import com.notmeower.client.impl.modules.render.ScoreboardModule;
import com.notmeower.client.impl.modules.render.ShowRotationsModule;
import com.notmeower.client.impl.modules.render.SpeedMeterModule;
import com.notmeower.client.impl.modules.render.TargetHudModule;
import com.notmeower.client.impl.modules.render.TrailModule;
import com.notmeower.client.impl.modules.render.TrajectoryModule;
import com.notmeower.client.impl.modules.render.WorldEspModule;
import com.notmeower.client.impl.modules.render.basefinder.BaseFinderModule;
import com.notmeower.client.impl.modules.render.worldscanner.StructureFinderModule;
import com.notmeower.client.impl.modules.rift.RiftQolModule;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import com.notmeower.client.impl.modules.settings.ConfigProfilesModule;
import com.notmeower.client.impl.modules.settings.KeybindsModule;
import com.notmeower.client.impl.modules.settings.PracticeRoomModule;
import com.notmeower.client.impl.modules.settings.ScreensModule;
import com.notmeower.client.impl.modules.skyblock.AutoDialogueModule;
import com.notmeower.client.impl.modules.skyblock.CustomSoundsModule;
import com.notmeower.client.impl.modules.skyblock.LowballCheckModule;
import com.notmeower.client.impl.modules.skyblock.LowballerModule;
import com.notmeower.client.impl.modules.skyblock.TradeValueModule;
import com.notmeower.client.impl.modules.skyblock.ZeroPingEtherwarpModule;
import com.notmeower.client.impl.modules.slayer.SlayerQolModule;
import com.notmeower.client.impl.modules.utility.AbilityGuardModule;
import com.notmeower.client.impl.modules.utility.AlertsModule;
import com.notmeower.client.impl.modules.utility.SocialModule;
import com.notmeower.client.impl.modules.utility.WebPlayerModule;
import fr.mrrp.Transpile;
import java.util.List;

@Transpile
public final class Modules {
   public static final List<Class<? extends Module>> ALL = List.of(
      AimAssistModule.class,
      AntiFireballModule.class,
      AutoBandageModule.class,
      AutoClickerModule.class,
      KillAuraModule.class,
      SkyblockAuraModule.class,
      PvpAuraModule.class,
      KeepRangeModule.class,
      BacktrackModule.class,
      TickBaseModule.class,
      WTapModule.class,
      JumpResetModule.class,
      AutoP3Module.class,
      BonzoHelperModule.class,
      AutoP5Module.class,
      AutoM5Module.class,
      AutoCloseModule.class,
      AutoCroesusModule.class,
      SecretAuraModule.class,
      EtherwarpAimbotModule.class,
      DungeonWaypointsModule.class,
      LegitAutoRoutesModule.class,
      AutoClearModule.class,
      AutoSecretsModule.class,
      SoloClearBotModule.class,
      DojoQolModule.class,
      DungeonMapModule.class,
      DungeonBreakerAuraModule.class,
      FullBlockModule.class,
      TermAuraModule.class,
      DungeonEspModule.class,
      TrueSplitsModule.class,
      DeathTickTimerModule.class,
      BloodBlinkModule.class,
      BloodCampModule.class,
      WitherAimbotModule.class,
      AutoRelicModule.class,
      StormBowModule.class,
      LeapsModule.class,
      ChestStealerModule.class,
      AutoChestModule.class,
      HealSlotsModule.class,
      InventoryCleanerModule.class,
      InventorySorterModule.class,
      InventoryMacroModule.class,
      SlotLockModule.class,
      NukerModule.class,
      AutoSellModule.class,
      AutoExperimentModule.class,
      AutoJacobusModule.class,
      AutoHarpModule.class,
      AlchemyModule.class,
      AccessoryBuyerModule.class,
      MinionMakerModule.class,
      MacroCheckModule.class,
      CrownValueModule.class,
      AntiBotModule.class,
      AntiSwapModule.class,
      AutoToolModule.class,
      SpeedMineModule.class,
      BedNukerModule.class,
      PvpAutoplayModule.class,
      AutoDepositModule.class,
      AutoBoxInModule.class,
      AutoBedDefendModule.class,
      GhostBlocksModule.class,
      ConfigingBlocksModule.class,
      FastPlaceModule.class,
      MurderMysteryModule.class,
      HideAndSeekModule.class,
      AutoRouteModule.class,
      BunnyhopModule.class,
      EtherwarpModule.class,
      ZeroPingEtherwarpModule.class,
      CustomSoundsModule.class,
      ChestEspModule.class,
      FullStopModule.class,
      InvWalkModule.class,
      KeepSprintModule.class,
      MoveFixModule.class,
      CrowdBoostModule.class,
      ScaffoldModule.class,
      SafeWalkModule.class,
      NoPushOutOfBlocksModule.class,
      TimerModule.class,
      PathfinderModule.class,
      AotvPathfinderModule.class,
      PathfinderPointsModule.class,
      VelocityModule.class,
      AlignModule.class,
      StasisModule.class,
      TickBlinkModule.class,
      FlyModule.class,
      VClipModule.class,
      HClipModule.class,
      AntiKnockbackModule.class,
      ReachModule.class,
      SpeedModule.class,
      CheatDetectorModule.class,
      KeybindShortcutsModule.class,
      CommandShortcutsModule.class,
      SlayerQolModule.class,
      RiftQolModule.class,
      AutoDialogueModule.class,
      LowballerModule.class,
      TradeValueModule.class,
      LowballCheckModule.class,
      AutoPowderChestModule.class,
      PinglessHardstoneModule.class,
      AutoNucleusModule.class,
      AutoDivanToolsModule.class,
      TrailModule.class,
      ArrayListModule.class,
      StructureFinderModule.class,
      CrystalHollowsMapModule.class,
      FairySoulsModule.class,
      ChatModule.class,
      ChatInGuiModule.class,
      CustomSkyModule.class,
      AmbianceModule.class,
      AshImpactModule.class,
      ChinaHatModule.class,
      TrajectoryModule.class,
      AntiNickerModule.class,
      FunnyChatModule.class,
      FullbrightModule.class,
      ShowRotationsModule.class,
      FreecamModule.class,
      FreelookModule.class,
      HandModule.class,
      HotbarModule.class,
      InventoryHudModule.class,
      ItemCompareModule.class,
      ItemRarityModule.class,
      MaskTimerModule.class,
      MusicOverlayModule.class,
      PostProcessingModule.class,
      QolVisualsModule.class,
      RunStatsModule.class,
      ScoreboardModule.class,
      SpeedMeterModule.class,
      InfoModule.class,
      TargetHudModule.class,
      AspectRatioModule.class,
      CameraModule.class,
      CustomCapeModule.class,
      PlayerModelModule.class,
      CustomInventoryModule.class,
      PlayerEspModule.class,
      DamageTagsModule.class,
      ClickGuiModule.class,
      ConfigProfilesModule.class,
      KeybindsModule.class,
      ScreensModule.class,
      PracticeRoomModule.class,
      AbilityGuardModule.class,
      SocialModule.class,
      VersionBridgeModule.class,
      AlertsModule.class,
      WebPlayerModule.class,
      P3SolversModule.class,
      PuzzleSolversModule.class,
      PrivacyModule.class,
      WorldEspModule.class,
      MobEspModule.class,
      ItemEspModule.class,
      BlockEspModule.class,
      BaseFinderModule.class
   );

   private Modules() {
   }
}
