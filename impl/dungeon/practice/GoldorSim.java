package com.notmeower.client.impl.dungeon.practice;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.practice.TerminalMenu.Opened;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Display.BillboardConstraints;
import net.minecraft.world.entity.Display.TextDisplay;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;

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
final class GoldorSim {
   static final String TAG = "ashfall_practice_goldor";
   private static final BlockPos[][] TERMINALS = new BlockPos[][]{
      {new BlockPos(110, 113, 73), new BlockPos(110, 119, 79), new BlockPos(90, 112, 92), new BlockPos(90, 122, 101)},
      {new BlockPos(68, 109, 122), new BlockPos(59, 120, 123), new BlockPos(47, 109, 122), new BlockPos(39, 108, 142), new BlockPos(40, 124, 123)},
      {new BlockPos(-2, 109, 112), new BlockPos(-2, 119, 93), new BlockPos(18, 123, 93), new BlockPos(-2, 109, 77)},
      {new BlockPos(41, 109, 30), new BlockPos(44, 121, 30), new BlockPos(67, 109, 30), new BlockPos(72, 115, 47)}
   };
   private static final BlockPos[][] LEVERS = new BlockPos[][]{
      {new BlockPos(106, 124, 113), new BlockPos(94, 124, 113)},
      {new BlockPos(27, 124, 127), new BlockPos(23, 132, 138)},
      {new BlockPos(2, 122, 55), new BlockPos(14, 122, 55)},
      {new BlockPos(84, 121, 34), new BlockPos(86, 128, 46)}
   };
   private static final int[] TOTAL = new int[]{7, 8, 7, 7};
   private static final int[][] GATES = new int[][]{{96, 121, 104, 124}, {16, 128, 19, 136}, {4, 48, 12, 51}};
   private static final int GATE_DELAY = 100;
   private static final int CORE_DELAY = 20;
   private static final int[][] CORRIDORS = new int[][]{{89, 29, 111, 121}, {18, 122, 111, 145}, {-3, 51, 17, 145}, {-3, 29, 89, 49}};
   private static final int LIGHTS_Z = 142;
   private static final int LIGHTS_X0 = 58;
   private static final int LIGHTS_X1 = 62;
   private static final int LIGHTS_Y0 = 133;
   private static final int LIGHTS_Y1 = 136;
   private final PracticeSession session;
   private final Random random = new Random();
   final SimonSaysSim simon = new SimonSaysSim(this);
   final ArrowAlignSim arrows = new ArrowAlignSim(this);
   final SharpShooterSim shooter = new SharpShooterSim(this);
   private int now;
   private boolean started;
   private int section;
   private final int[] counted = new int[4];
   private final boolean[] deviceDone = new boolean[4];
   private final boolean[][] terminalDone = new boolean[4][];
   private final boolean[][] leverDone = new boolean[4][];
   private final TerminalMenu$Type[][] types = new TerminalMenu$Type[4][];
   private final Map<UUID, int[]> stands = new HashMap();
   private final UUID[][] nameStands = new UUID[4][];
   private final UUID[][] labelStands = new UUID[4][];
   private final Map<UUID, Integer> closeAt = new HashMap();
   private boolean lightsDone;
   private ServerPlayer lightsBy;
   private int lightsCheckAt = -1;
   private final UUID[][] leverLabels = new UUID[4][];
   private int gateAt = -1;
   private int coreAt = -1;
   private final boolean[] gateBlown = new boolean[3];
   private final boolean[] gateAnnounced = new boolean[3];
   private final boolean[] gateDown = new boolean[3];
   private final List<MutableComponent> startLines = new ArrayList();
   private int startLinesAt = -1;

   GoldorSim(PracticeSession session) {
      this.session = session;
   }

   ServerLevel level() {
      return this.session.level;
   }

   int now() {
      return this.now;
   }

   private boolean present() {
      return this.session.build.boss() != null;
   }

   void place() {
      this.clearTagged();
      this.stands.clear();
      this.closeAt.clear();
      this.started = false;
      this.section = 0;
      Arrays.fill(this.counted, 0);
      Arrays.fill(this.deviceDone, false);
      this.lightsDone = false;
      this.lightsBy = null;
      this.lightsCheckAt = -1;
      this.gateAt = this.coreAt = -1;
      Arrays.fill(this.gateBlown, false);
      Arrays.fill(this.gateAnnounced, false);
      Arrays.fill(this.gateDown, false);
      this.startLines.clear();
      this.startLinesAt = -1;
      if (this.present()) {
         for (ServerPlayer player : this.level().players()) {
            if (player.containerMenu instanceof TerminalMenu) {
               player.closeContainer();
            }
         }

         for (int s = 0; s < 4; s++) {
            int n = TERMINALS[s].length;
            this.terminalDone[s] = new boolean[n];
            this.leverDone[s] = new boolean[LEVERS[s].length];
            this.leverLabels[s] = new UUID[LEVERS[s].length];

            for (int i = 0; i < LEVERS[s].length; i++) {
               this.leverLabels[s][i] = this.leverLabel(LEVERS[s][i]);
            }

            this.nameStands[s] = new UUID[n];
            this.labelStands[s] = new UUID[n];
            List<TerminalMenu$Type> deck = new ArrayList(List.of(TerminalMenu$Type.values()));
            Collections.shuffle(deck, this.random);
            this.types[s] = (TerminalMenu$Type[])deck.subList(0, n).toArray(TerminalMenu$Type[]::new);

            for (int i = 0; i < n; i++) {
               BlockPos at = TERMINALS[s][i];
               this.nameStands[s][i] = this.stand(
                  at.getX() + 0.5, at.getY(), at.getZ() + 0.5, s, i, Component.literal("Inactive Terminal").withStyle(ChatFormatting.RED)
               );
               this.labelStands[s][i] = this.stand(
                  at.getX() + 0.5,
                  at.getY() - 0.35,
                  at.getZ() + 0.5,
                  s,
                  i,
                  Component.literal("CLICK HERE").withStyle(new ChatFormatting[]{ChatFormatting.YELLOW, ChatFormatting.BOLD})
               );
            }
         }

         this.simon.place();
         this.arrows.place();
         this.shooter.place();
         Logger.info("practice goldor ready, terminals=" + this.stands.size() / 2 + ", types=" + Arrays.deepToString(this.types));
      }
   }

   private UUID stand(double x, double y, double z, int s, int i, Component name) {
      ArmorStand stand = (ArmorStand)EntityType.ARMOR_STAND.create(this.level(), EntitySpawnReason.COMMAND);
      if (stand == null) {
         return null;
      } else {
         stand.snapTo(x, y, z, 0.0F, 0.0F);
         stand.setInvisible(true);
         stand.setInvulnerable(true);
         stand.setNoGravity(true);
         stand.setCustomName(name);
         stand.setCustomNameVisible(true);
         stand.addTag("ashfall_practice_goldor");
         this.level().addFreshEntity(stand);
         this.stands.put(stand.getUUID(), new int[]{s, i});
         return stand.getUUID();
      }
   }

   private UUID leverLabel(BlockPos lever) {
      TextDisplay display = (TextDisplay)EntityType.TEXT_DISPLAY.create(this.level(), EntitySpawnReason.COMMAND);
      if (display == null) {
         return null;
      } else {
         display.snapTo(lever.getX() + 0.5, lever.getY() + 0.625, lever.getZ() + 0.5, 0.0F, 0.0F);
         display.setText(Component.literal("Not Activated").withStyle(ChatFormatting.RED));
         display.setBillboardConstraints(BillboardConstraints.CENTER);
         display.addTag("ashfall_practice_goldor");
         this.level().addFreshEntity(display);
         return display.getUUID();
      }
   }

   private void showLeverActive(int s, int i) {
      if (this.leverLabels[s][i] != null && this.level().getEntity(this.leverLabels[s][i]) instanceof TextDisplay label) {
         label.setText(Component.literal("Activated").withStyle(ChatFormatting.GREEN));
      }
   }

   private void clearTagged() {
      List<Entity> tagged = new ArrayList();

      for (Entity entity : this.level().getAllEntities()) {
         if (entity.entityTags().contains("ashfall_practice_goldor") || entity.entityTags().contains("ashfall_practice_arrow_align")) {
            tagged.add(entity);
         }
      }

      tagged.forEach(Entity::discard);
   }

   void tick() {
      if (this.present()) {
         this.now++;
         if (this.startLinesAt >= 0 && this.now >= this.startLinesAt) {
            this.startLinesAt = -1;
            this.startLines.forEach(this::broadcast);
            this.startLines.clear();
         }

         if (!this.started) {
            for (ServerPlayer player : this.level().players()) {
               if (!player.isSpectator() && inCorridors(player)) {
                  this.start();
                  break;
               }
            }

            if (!this.started) {
               return;
            }
         }

         for (ServerPlayer playerx : this.level().players()) {
            if (playerx.containerMenu instanceof TerminalMenu menu) {
               menu.tick();
            }

            Integer due = (Integer)this.closeAt.get(playerx.getUUID());
            if (due != null && due <= this.now) {
               this.closeAt.remove(playerx.getUUID());
               if (playerx.containerMenu instanceof TerminalMenu menu && menu.done()) {
                  playerx.closeContainer();
               }
            }
         }

         this.simon.tick();
         this.shooter.tick();
         if (this.lightsCheckAt >= 0 && this.now >= this.lightsCheckAt) {
            this.lightsCheckAt = -1;
            if (!this.lightsDone && this.section == 1 && this.lightsBy != null && this.lampsLit()) {
               this.lightsDone = true;
               this.deviceDone(this.lightsBy, 1);
            }
         }

         if (this.gateAt >= 0 && this.now >= this.gateAt) {
            this.gateAt = -1;
            this.openGate(this.section);
         }

         if (this.coreAt >= 0 && this.now >= this.coreAt) {
            this.coreAt = -1;
            this.core(Blocks.AIR);
         }
      }
   }

   private static boolean inCorridors(ServerPlayer player) {
      double y = player.getY();
      if (!(y <= 100.0) && !(y > 155.0)) {
         int x = player.getBlockX();
         int z = player.getBlockZ();

         for (int[] box : CORRIDORS) {
            if (x >= box[0] && x <= box[2] && z >= box[1] && z <= box[3]) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private void start() {
      this.started = true;
      this.broadcast(stormLine());
      this.broadcast(goldorLine());
      Logger.info("practice goldor started");
   }

   private static MutableComponent stormLine() {
      return Component.literal("[BOSS] Storm")
         .withStyle(ChatFormatting.DARK_RED)
         .append(Component.literal(": Pathetic Maxor, just like expected.").withStyle(ChatFormatting.RED));
   }

   private static MutableComponent goldorLine() {
      return Component.literal("[BOSS] Goldor")
         .withStyle(ChatFormatting.DARK_RED)
         .append(Component.literal(": Who dares trespass into my domain?").withStyle(ChatFormatting.RED));
   }

   void startAt(ServerPlayer player, int first) {
      this.place();
      this.started = true;
      this.startLines.add(stormLine());
      this.startLines.add(goldorLine());

      for (int s = 0; s < first; s++) {
         for (int i = 0; i < TERMINALS[s].length; i++) {
            this.terminalDone[s][i] = true;
            this.showActive(s, i);
         }

         for (int i = 0; i < LEVERS[s].length; i++) {
            this.leverDone[s][i] = true;
            this.showLeverActive(s, i);
            BlockState lever = this.level().getBlockState(LEVERS[s][i]);
            if (lever.hasProperty(LeverBlock.POWERED)) {
               this.level().setBlock(LEVERS[s][i], (BlockState)lever.setValue(LeverBlock.POWERED, true), 818);
            }
         }

         this.deviceDone[s] = true;
         switch (s) {
            case 0:
               this.simon.finish();
               break;
            case 1:
               this.finishLights();
               break;
            default:
               this.arrows.finish();
         }

         this.counted[s] = TOTAL[s];
         this.removeGate(s);
         this.gateAnnounced[s] = true;
         this.startLines.add(this.activationLine(player, "activated a terminal!", s));
         this.startLines.add(Component.literal("The gate has been destroyed!").withStyle(ChatFormatting.GREEN));
      }

      this.section = first;
      this.startLinesAt = this.now + 5;
      Logger.info("practice goldor started at s" + (first + 1));
   }

   private void finishLights() {
      this.lightsDone = true;

      for (int x = 58; x <= 62; x++) {
         for (int y = 133; y <= 136; y++) {
            BlockPos pos = new BlockPos(x, y, 142);
            BlockState lever = this.level().getBlockState(pos);
            if (lever.hasProperty(LeverBlock.POWERED)) {
               this.level().setBlock(pos, (BlockState)lever.setValue(LeverBlock.POWERED, true), 3);
            }
         }
      }
   }

   private static boolean lightsLever(BlockPos pos) {
      return pos.getZ() == 142 && pos.getX() >= 58 && pos.getX() <= 62 && pos.getY() >= 133 && pos.getY() <= 136;
   }

   private boolean lampsLit() {
      for (int x = 58; x <= 62; x++) {
         for (int y = 133; y <= 136; y++) {
            BlockState lamp = this.level().getBlockState(new BlockPos(x, y, 143));
            if (!lamp.hasProperty(RedstoneLampBlock.LIT) || !(Boolean)lamp.getValue(RedstoneLampBlock.LIT)) {
               return false;
            }
         }
      }

      return true;
   }

   boolean protects(BlockPos pos) {
      if (!this.present()) {
         return false;
      } else {
         int x = pos.getX();
         int y = pos.getY();
         int z = pos.getZ();
         if (inBox(x, y, z, 110, 119, 91, 111, 124, 96)) {
            return true;
         } else if (inBox(x, y, z, 57, 132, 142, 63, 137, 143)) {
            return true;
         } else if (inBox(x, y, z, -3, 119, 74, -2, 125, 80)) {
            return true;
         } else if (!inBox(x, y, z, 63, 125, 50, 69, 131, 50) && !inBox(x, y, z, 63, 126, 35, 63, 127, 35)) {
            for (BlockPos[] section : TERMINALS) {
               for (BlockPos spot : section) {
                  if (Math.abs(x - spot.getX()) <= 1 && Math.abs(z - spot.getZ()) <= 1 && y >= spot.getY() && y <= spot.getY() + 1) {
                     return true;
                  }
               }
            }

            for (BlockPos[] section : LEVERS) {
               for (BlockPos lever : section) {
                  if (pos.equals(lever) || pos.equals(lever.below())) {
                     return true;
                  }
               }
            }

            return false;
         } else {
            return true;
         }
      }
   }

   private static boolean inBox(int x, int y, int z, int x0, int y0, int z0, int x1, int y1, int z1) {
      return x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1;
   }

   void use(ServerPlayer player, BlockPos pos) {
      if (this.present()) {
         if (lightsLever(pos)) {
            this.lightsBy = player;
            this.lightsCheckAt = this.now + 1;
         } else if (this.started) {
            if (pos.getX() == SimonSaysSim.START.getX()) {
               this.simon.use(player, pos);
            }

            for (int s = 0; s < 4; s++) {
               for (int i = 0; i < LEVERS[s].length; i++) {
                  if (LEVERS[s][i].equals(pos) && s == this.section && !this.leverDone[s][i]) {
                     this.leverDone[s][i] = true;
                     this.showLeverActive(s, i);
                     this.activated(player, "activated a lever!", s);
                  }
               }
            }
         }
      }
   }

   InteractionResult useEntity(ServerPlayer player, Entity entity) {
      if (!this.present()) {
         return null;
      } else {
         InteractionResult frame = this.arrows.use(player, entity);
         if (frame != null) {
            return frame;
         } else {
            int[] terminal = (int[])this.stands.get(entity.getUUID());
            if (terminal == null) {
               return null;
            } else {
               int s = terminal[0];
               int i = terminal[1];
               if (this.started && s == this.section && !this.terminalDone[s][i]) {
                  Opened opened = TerminalMenu.open(this.types[s][i], this.random, by -> this.terminalSolved(by, s, i));
                  player.openMenu(new SimpleMenuProvider(opened.menu(), opened.title()));
                  return InteractionResult.SUCCESS;
               } else {
                  return InteractionResult.SUCCESS;
               }
            }
         }
      }
   }

   private void terminalSolved(ServerPlayer player, int s, int i) {
      this.terminalDone[s][i] = true;
      this.showActive(s, i);
      this.closeAt.put(player.getUUID(), this.now + 1);
      this.activated(player, "activated a terminal!", s);
   }

   private void showActive(int s, int i) {
      if (this.level().getEntity(this.nameStands[s][i]) instanceof ArmorStand name) {
         name.setCustomName(Component.literal("Terminal Active").withStyle(ChatFormatting.GREEN));
      }

      if (this.level().getEntity(this.labelStands[s][i]) instanceof ArmorStand label) {
         label.setCustomNameVisible(false);
      }
   }

   void deviceDone(ServerPlayer player, int s) {
      if (!this.deviceDone[s]) {
         this.deviceDone[s] = true;
         this.activated(player, "completed a device!", s);
      }
   }

   private void activated(ServerPlayer player, String what, int s) {
      this.counted[s]++;
      this.broadcast(this.activationLine(player, what, s));
      if (s == this.section && this.counted[s] >= TOTAL[s]) {
         if (s < 3) {
            if (this.gateBlown[s]) {
               this.openGate(s);
               return;
            }

            this.broadcast(Component.literal("The gate will open in 5 seconds!").withStyle(ChatFormatting.GREEN));
            this.gateAt = this.now + 100;
         } else {
            this.section = 4;
            this.broadcast(Component.literal("The Core entrance is opening!").withStyle(ChatFormatting.GREEN));
            this.core(Blocks.BARRIER);
            this.coreAt = this.now + 20;
         }
      }
   }

   private MutableComponent activationLine(ServerPlayer player, String what, int s) {
      return Component.literal(player.getName().getString())
         .withStyle(ChatFormatting.GOLD)
         .append(Component.literal(" " + what + " (").withStyle(ChatFormatting.GREEN))
         .append(Component.literal(String.valueOf(this.counted[s])).withStyle(ChatFormatting.RED))
         .append(Component.literal("/" + TOTAL[s] + ")").withStyle(ChatFormatting.GREEN));
   }

   boolean blast(BlockPos hit) {
      if (this.present() && this.started) {
         for (int s = 0; s < 3; s++) {
            int[] box = GATES[s];
            if (hit.getX() >= box[0] - 1
               && hit.getX() <= box[2] + 1
               && hit.getZ() >= box[1] - 1
               && hit.getZ() <= box[3] + 1
               && hit.getY() >= 114
               && hit.getY() <= 136) {
               if (this.gateDown[s]) {
                  return true;
               }

               if (this.counted[s] >= TOTAL[s]) {
                  this.gateAt = -1;
                  this.openGate(s);
                  return true;
               }

               this.gateBlown[s] = true;
               this.announceGate(s);
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private void openGate(int s) {
      this.removeGate(s);
      this.announceGate(s);
      this.section = s + 1;
   }

   private void removeGate(int s) {
      this.gateDown[s] = true;
      int[] box = GATES[s];
      this.session.breaker.forget(box[0], 115, box[1], box[2], 135, box[3]);
      MutableBlockPos pos = new MutableBlockPos();

      for (int x = box[0]; x <= box[2]; x++) {
         for (int z = box[1]; z <= box[3]; z++) {
            for (int y = 115; y <= 135; y++) {
               pos.set(x, y, z);
               if (!this.level().getBlockState(pos).isAir()) {
                  this.level().setBlock(pos, Blocks.AIR.defaultBlockState(), 818);
               }
            }
         }
      }
   }

   private void announceGate(int s) {
      if (!this.gateAnnounced[s]) {
         this.gateAnnounced[s] = true;
         this.broadcast(Component.literal("The gate has been destroyed!").withStyle(ChatFormatting.GREEN));
      }
   }

   private void core(Block block) {
      this.session.breaker.forget(52, 115, 54, 56, 121, 54);

      for (int x = 52; x <= 56; x++) {
         for (int y = 115; y <= 121; y++) {
            this.level().setBlock(new BlockPos(x, y, 54), block.defaultBlockState(), 818);
         }
      }
   }

   private void broadcast(MutableComponent line) {
      for (ServerPlayer player : this.level().players()) {
         player.sendSystemMessage(line);
      }
   }
}
