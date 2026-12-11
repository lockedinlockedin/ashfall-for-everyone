package com.notmeower.client.impl.modules.mining;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.etherpath.WorldWarps;
import com.notmeower.client.etherpath.WorldWarps.Plan;
import com.notmeower.client.etherpath.nav.NavPlanner;
import com.notmeower.client.etherpath.plan.PathStep;
import com.notmeower.client.etherpath.plan.PathStep.Action;
import com.notmeower.client.gui.HudEditorScreen;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.hollows.AmberQuest;
import com.notmeower.client.impl.hollows.AmethystQuest;
import com.notmeower.client.impl.hollows.CrystalKit;
import com.notmeower.client.impl.hollows.CrystalMacro;
import com.notmeower.client.impl.hollows.CrystalPlacer;
import com.notmeower.client.impl.hollows.DivanStash;
import com.notmeower.client.impl.hollows.Hollows;
import com.notmeower.client.impl.hollows.Hollows$Crystal;
import com.notmeower.client.impl.hollows.JadeQuest;
import com.notmeower.client.impl.hollows.JaxCall;
import com.notmeower.client.impl.hollows.NpcAim;
import com.notmeower.client.impl.hollows.PetEquip;
import com.notmeower.client.impl.hollows.RunProfit;
import com.notmeower.client.impl.hollows.SapphireQuest;
import com.notmeower.client.impl.hollows.TempleSkip;
import com.notmeower.client.impl.hollows.TopazQuest;
import com.notmeower.client.impl.hollows.CrystalKit.Result;
import com.notmeower.client.impl.hollows.Hollows.CrystalState;
import com.notmeower.client.impl.modules.mining.AutoNucleusModule.1;
import com.notmeower.client.impl.modules.mining.AutoNucleusModule.Attempt;
import com.notmeower.client.impl.modules.render.worldscanner.Structure;
import com.notmeower.client.impl.modules.render.worldscanner.StructureGroup;
import com.notmeower.client.impl.modules.render.worldscanner.StructureScanner;
import com.notmeower.client.impl.modules.render.worldscanner.StructureScanner.Anchor;
import com.notmeower.client.impl.utils.ChunkCache;
import com.notmeower.client.impl.utils.SkinHeads;
import com.notmeower.client.pathfind.Autopilot;
import com.notmeower.client.render.bindings.Image;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class AutoNucleusModule extends HudElementModule {
   public static AutoNucleusModule I;
   private final BooleanSetting remember = this.register(
      new BooleanSetting("Remember Terrain", true)
         .describe(
            "Remembers ground you have already been near, so routes can be planned across parts of the Hollows the server is no longer sending. Forgotten when you leave."
         )
   );
   private static final String REMEMBERING = "hollows";
   private final BooleanSetting slabWarp = this.register(
      new BooleanSetting("0T Warp Over Slabs", true)
         .describe("Lets trips etherwarp across half slabs by sending the warps over each slab in one tick. Off, routes never land on a half slab partway.")
   );
   private boolean slabsPushed = true;
   private final StringSetting divanPages = this.register(new StringSetting("Divan Tool Pages", ""));
   private final ActionSetting pickStorage = this.register(
      new ActionSetting("Divan Tool Storage", "Choose", DivanStash::survey)
         .describe(
            "Pick the ender chest pages and backpacks to take Mines of Divan tools from before the Jade run. With none left, it digs them up in the Mines of Divan instead."
         )
   );
   private final NumberSetting balMinSize = this.register(
      new NumberSetting("Bal Minimum Size", 8.0, 1.0, 30.0, 1.0).describe("How big Bal has to grow before the Topaz errand starts shooting him.")
   );
   private final BooleanSetting balArmorSwap = this.register(
      new BooleanSetting("Bal Armor Swap", false).describe("Puts on a chosen wardrobe set before fighting Bal and puts your usual one back afterwards.")
   );
   private final BooleanSetting balPetSwap = this.register(
      new BooleanSetting("Swap to Bal Pet For Topaz Crystal", true)
         .describe("Equips your Bal pet for the Topaz fight and casts a fishing rod afterwards to put your own pet back.")
   );
   private final BooleanSetting depositLoot = this.register(
      new BooleanSetting("Deposit Loot", false)
         .describe(
            "After picking up a run's loot, puts it in the ender chest pages and backpacks picked under Divan Tool Storage. Items the runs need stay with you."
         )
   );
   private final BooleanSetting autoMolePet = this.register(
      new BooleanSetting("Auto Mole Pet", false)
         .describe("Equips your highest level Mole pet right before placing the crystals, and your Endermite pet again once the loot is picked up.")
   );
   private final BooleanSetting autoCallJax = this.register(
      new BooleanSetting("Auto Call Jax", false)
         .describe("When your quiver runs out, calls Jax on your Abiphone, buys a stack of Flint Arrows and carries on.")
   );
   private final NumberSetting defaultSet = this.register(
      new NumberSetting("Default Set", 1.0, 1.0, 27.0, 1.0).describe("The wardrobe set to put back on after collecting the Topaz crystal.")
   );
   private final NumberSetting swapSet = this.register(
      new NumberSetting("Armor swap", 2.0, 1.0, 27.0, 1.0).describe("The wardrobe set to put on when you arrive at the Topaz crystal.")
   );
   private final ModeSetting templeMethod = this.register(
      new ModeSetting("Temple Method", "No Skip", "No Skip", "Armadillo Skip").describe("How the Amethyst run gets from the Temple's door to the crystal.")
   );
   private final BooleanSetting macro = this.register(
      new BooleanSetting("Macro", false).describe("Lets a key run all five crystals one after another and put them in for you.")
   );
   private final KeybindSetting macroKey = this.register(
      new KeybindSetting("Macro Key", -1)
         .describe("Starts a run: Amber, Sapphire, Jade, Amethyst, Topaz, then puts all five in. Press it again to stop early.")
   );
   private boolean macroKeyDown;
   private static final int SCAN_TICKS = 20;
   private static final int ARRIVED = 12;
   private static final double NEAR_ENOUGH = 24.0;
   private static final int MAX_LEGS = 12;
   private static final double RESUME_RADIUS = 96.0;
   private static final int RETRY_TICKS = 10;
   private static final int MAX_WAITS = 20;
   private static final int MAX_STALLS = 3;
   private static final long FAST_FAILURE_MS = 2000L;
   private final Map<Hollows$Crystal, CrystalState> lastState = new EnumMap(Hollows$Crystal.class);
   private final Map<Hollows$Crystal, Boolean> lastFound = new EnumMap(Hollows$Crystal.class);
   private int sinceScan;
   private Supplier<BlockPos> goalAt;
   private String goalName;
   private BlockPos legTarget;
   private BlockPos legFrom;
   private int stalls;
   private int legs;
   private boolean legOut;
   private boolean triedLaunch;
   private String said;
   private int waitTicks;
   private int waits;
   private boolean retryPending;
   private long legStarted;
   private boolean retriedLeg;
   private BlockPos tripStart;
   private int flown;
   private Runnable onArrive;
   private static final Map<BlockPos, Map<BlockPos, Plan>> ROUTES = new HashMap();
   private static final Map<BlockPos, BlockPos> LAUNCH = new HashMap();
   private static final Set<Attempt> NO_DIRECT = new HashSet();
   private static final Set<Attempt> RETRIED = new HashSet();
   private static final int CELL = 4;
   private boolean claimLatch;
   private static final String FOUND_LINE = "crystal found";
   private static final int STOCK_SETTLE_TICKS = 4;
   private static WeakReference<ClientLevel> cacheWorld = new WeakReference(null);
   private static final float HUD_PAD = 6.0F;
   private static final float HUD_ROW = 13.0F;
   private static final float HUD_HEAD = 10.0F;
   private static final float HUD_TEXT = 8.5F;
   private static final float HUD_MARK = 6.5F;
   private static final int HUD_YELLOW = -11205;
   private static final int LANDING_FILL = -7679489;
   private static final float LANDING_ALPHA = 0.35F;
   private static final int SKIP_WALK_FILL = -5088768;
   private static final int AT_NUCLEUS = 48;
   private static final int MAX_STITCHED_LEGS = 10;
   private Hollows$Crystal tripCrystal;

   public AutoNucleusModule() {
      super("Auto Nucleus", "Pathfinds and completes the needed tasks for completing a nucleus run", Category.MINING, -1, 6, 160);
      I = this;
      this.divanPages.visibleWhen(() -> false);
      DivanStash.install();
      this.macroKey.visibleWhen(this.macro::get).revealedBy(this.macro);
      this.defaultSet.visibleWhen(this.balArmorSwap::get).revealedBy(this.balArmorSwap);
      this.swapSet.visibleWhen(this.balArmorSwap::get).revealedBy(this.balArmorSwap);
   }

   public static String divanPages() {
      return I == null ? "" : I.divanPages.get();
   }

   public static void setDivanPages(String pages) {
      if (I != null) {
         I.divanPages.set(pages);
      }
   }

   public static boolean balArmorSwapOn() {
      return I != null && I.balArmorSwap.get();
   }

   public static boolean balPetSwapOn() {
      return I == null || I.balPetSwap.get();
   }

   public static boolean autoMolePetOn() {
      return I != null && I.autoMolePet.get();
   }

   public static boolean autoCallJaxOn() {
      return I != null && I.autoCallJax.get();
   }

   public static boolean depositLootOn() {
      return I != null && I.depositLoot.get();
   }

   public static int balFightSet() {
      return I == null ? 1 : (int)I.swapSet.get();
   }

   public static int balDefaultSet() {
      return I == null ? 1 : (int)I.defaultSet.get();
   }

   public static int balMinSize() {
      return I == null ? 8 : (int)I.balMinSize.get();
   }

   public static boolean templeArmadilloSkip() {
      return I != null && I.templeMethod.is("Armadillo Skip");
   }

   private void applySlabRule() {
      boolean slabs = this.slabWarp.get();
      WorldWarps.slabLandings = slabs;
      if (slabs != this.slabsPushed) {
         this.slabsPushed = slabs;
         clearRoutes();
      }
   }

   private void rememberTerrain() {
      ChunkCache.planning("hollows", this.remember.get());
      if (this.remember.get()) {
         ChunkCache.pump();
      }
   }

   public static String travelTo(Hollows$Crystal crystal) {
      String name = nameOf(crystal);
      LocalPlayer asker = Minecraft.getInstance().player;
      if (crystal == Hollows$Crystal.JADE
         && asker != null
         && I != null
         && I.isEnabled()
         && Hollows.inHollows()
         && !collected(crystal)
         && !DivanStash.running()
         && !WorldWarps.running()
         && DivanStash.worthFetching(asker)) {
         DivanStash.startFetch(() -> {
            String refusedx = travelTo(crystal);
            if (refusedx != null) {
               Chat.send("Auto Nucleus: " + name + ": " + refusedx);
            }
         });
         say("getting Scavenged tools from your storage first.");
         return null;
      } else if (marker(crystal) == null && I != null && I.isEnabled() && Hollows.inHollows()) {
         return "not found yet. Keep flying around and it will show up.";
      } else {
         CrystalState state = Hollows.crystal(crystal);
         Structure begins = collected(crystal) ? null : errandStart(crystal);
         Logger.info(
            "auto nucleus: "
               + name
               + " reads "
               + state
               + ", errand "
               + (collected(crystal) ? "skipped" : "on")
               + (Hollows.crystalsKnown() ? "" : " (the player list's crystal widget is off)")
         );
         if (begins != null && anchorOf(begins) == null) {
            Chat.warn("Auto Nucleus: the " + begins.displayName() + " has not been found yet, so the " + name.toLowerCase(Locale.ROOT) + " errand can't run.");
            begins = null;
         }

         Structure from = begins;
         Supplier<BlockPos> goal = from == null ? () -> landing(crystal) : () -> {
            Anchor anchor = anchorOf(from);
            if (anchor == null) {
               return null;
            } else {
               BlockPos landing = anchor.structure().landing(anchor.column());
               return landing == null ? anchor.marker() : landing;
            }
         };
         int stocking = 0;
         if (from != null) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player != null) {
               Result kit = CrystalKit.stock(player, crystal, "nucleus");
               if (!kit.ok()) {
                  return kit.describe();
               }

               if (!kit.skipped().isEmpty()) {
                  Chat.warn("Macro: stopped. " + name + ": " + String.join(", ", kit.skipped()) + " could not be found in inventory! (continuing anyway)");
               }

               stocking = kit.queued();
            }
         }

         String refused = begin(goal, name, from == null ? null : errandFor(crystal), stocking);
         if (refused == null && I != null) {
            I.tripCrystal = crystal;
         }

         if (refused == null) {
            if (from != null) {
               say("going for the " + name + " crystal.");
            } else if (I != null && I.going()) {
               say("heading to " + name + ".");
            }
         }

         if (refused == null && stocking > 0) {
            Logger.info("auto nucleus: putting the " + name.toLowerCase(Locale.ROOT) + " gear on the hotbar first, swaps=" + stocking);
         }

         return refused;
      }
   }

   public static String clearRoutes() {
      int routes = 0;

      for (Map<BlockPos, Plan> legs : ROUTES.values()) {
         routes += legs.size();
      }

      int lessons = NO_DIRECT.size();
      ROUTES.clear();
      LAUNCH.clear();
      NO_DIRECT.clear();
      RETRIED.clear();
      Minecraft minecraft = Minecraft.getInstance();
      cacheWorld = new WeakReference(minecraft.level);
      Logger.info("auto nucleus: route cache cleared, legs=" + routes + ", lessons=" + lessons);
      return routes == 0 && lessons == 0 ? "there were no saved routes to clear." : "saved routes cleared. The terrain it remembers is kept.";
   }

   public static String travelToNucleus() {
      String refused = begin(() -> Hollows.NUCLEUS_CENTRE, "the nucleus", null);
      if (refused == null && I != null && I.going()) {
         say("heading to the nucleus.");
      }

      return refused;
   }

   public static String travelToBlock(BlockPos where, String name, Runnable arrived) {
      return begin(() -> where, name, arrived);
   }

   private static String begin(Supplier<BlockPos> goal, String name, Runnable arrived) {
      return begin(goal, name, arrived, 0);
   }

   private static String begin(Supplier<BlockPos> goal, String name, Runnable arrived, int stocking) {
      AutoNucleusModule module = I;
      if (module != null && module.isEnabled()) {
         module.applySlabRule();
         if (!Hollows.inHollows()) {
            return "not in the Crystal Hollows";
         } else if (WorldWarps.running()) {
            return "already going somewhere — ,ew stop first";
         } else {
            module.claimLatch = false;
            module.goalAt = goal;
            module.goalName = name;
            module.onArrive = arrived;
            module.legs = 0;
            module.legOut = false;
            module.triedLaunch = false;
            module.legTarget = null;
            module.legFrom = null;
            module.stalls = 0;
            module.waitTicks = 0;
            module.waits = 0;
            module.retryPending = false;
            module.retriedLeg = false;
            module.flown = 0;
            LocalPlayer self = Minecraft.getInstance().player;
            module.tripStart = self == null ? null : self.blockPosition().below();
            if (stocking > 0) {
               module.waitTicks = stocking + 4;
               module.retryPending = true;
               return null;
            } else {
               return module.advance();
            }
         }
      } else {
         return "Auto Nucleus is off";
      }
   }

   public static String halt() {
      AutoNucleusModule module = I;
      if (module == null) {
         return "not going anywhere";
      } else {
         boolean macroWasRunning = CrystalMacro.running();
         CrystalMacro.stop();
         if (!macroWasRunning
            && !module.going()
            && !SapphireQuest.running()
            && !AmberQuest.running()
            && !JadeQuest.running()
            && !AmethystQuest.running()
            && !TopazQuest.running()
            && !CrystalPlacer.running()
            && !DivanStash.running()
            && !PetEquip.running()
            && !JaxCall.running()) {
            return "not going anywhere";
         } else {
            module.goalAt = null;
            module.onArrive = null;
            module.legOut = false;
            SapphireQuest.stop();
            AmberQuest.stop();
            JadeQuest.stop();
            AmethystQuest.stop();
            TopazQuest.stop();
            CrystalPlacer.stop();
            DivanStash.stop();
            PetEquip.stop();
            JaxCall.stop();
            return WorldWarps.running() ? WorldWarps.stop() : "stopped";
         }
      }
   }

   public static String stopTrip() {
      AutoNucleusModule module = I;
      if (module != null && module.going()) {
         module.stand();
         return WorldWarps.running() ? WorldWarps.stop() : "stopped";
      } else {
         return "not going anywhere";
      }
   }

   private boolean going() {
      return this.goalAt != null;
   }

   public static boolean travelling() {
      return I != null && I.going();
   }

   private BlockPos destination() {
      return this.goalAt == null ? null : (BlockPos)this.goalAt.get();
   }

   public static BlockPos marker(Hollows$Crystal crystal) {
      Anchor anchor = anchorFor(crystal);
      return anchor == null ? null : anchor.marker();
   }

   public static BlockPos landing(Hollows$Crystal crystal) {
      Anchor anchor = anchorFor(crystal);
      if (anchor == null) {
         return null;
      } else {
         BlockPos landing = anchor.structure().landing(anchor.column());
         return landing == null ? anchor.marker() : landing;
      }
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (Screens.worldOverlaysVisible() && Hollows.inHollows()) {
         WorldRender$View view = null;

         for (Anchor anchor : StructureScanner.anchors()) {
            BlockPos landing = anchor.structure().landing(anchor.column());
            if (landing != null) {
               if (view == null) {
                  view = WorldRender.camera();
                  if (view == null) {
                     return;
                  }
               }

               WorldRender.box(view, new AABB(landing.below()), -7679489, 0.0F, 0.35F);
               if (anchor.structure() == Structure.TEMPLE && templeArmadilloSkip()) {
                  BlockPos learned = TempleSkip.learnedLedge();

                  for (BlockPos ledge : TempleSkip.ledgeSpots(anchor.column())) {
                     if (learned == null || ledge.equals(learned)) {
                        WorldRender.box(view, new AABB(ledge.below()), -7679489, 0.0F, 0.35F);
                     }
                  }

                  BlockPos flown = TempleSkip.learnedWarp();

                  for (BlockPos spot : TempleSkip.etherwarpSpots(anchor.column())) {
                     if (flown == null || spot.equals(flown)) {
                        WorldRender.box(view, new AABB(spot.below()), -7679489, 0.0F, 0.35F);
                     }
                  }

                  WorldRender.box(view, new AABB(TempleSkip.walkSpot(anchor.column()).below()), -5088768, 0.0F, 0.35F);
               }
            }
         }
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static String headUrl(Hollows$Crystal crystal) {
      return "https://textures.minecraft.net/texture/" + switch (1.$SwitchMap$com$notmeower$client$impl$hollows$Hollows$Crystal[crystal.ordinal()]) {
         case 1 -> "8b1eac429000eb2c418be46ea06acdefed4b7053a00e3e7f11272830068f21";
         case 2 -> "ef7835fc9e6daf632160e9b7ff378788a408064cc75ebf9f5158e615bdd59603";
         case 3 -> "c4fc62cf4777abf3565a709852778e248aaae936fd5157c31db2a3c2470a665c";
         case 4 -> "150649626c4101352c5995c53b48bff60a938212b7ce902415feb76ea273b35f";
         case 5 -> "449a6d330465bc94d573716428dc662cc16acd3b80535b52028c665f4daf682e";
         default -> throw new MatchException(null, null);
      };
   }

   @Override
   public boolean drawsWhileOff() {
      return CrystalMacro.sessionActive();
   }

   @Override
   protected void drawLocal(float[] outSize) {
      boolean preview = Minecraft.getInstance().screen instanceof HudEditorScreen;
      boolean live = CrystalMacro.sessionActive();
      if (!preview && !live) {
         outSize[0] = 0.0F;
         outSize[1] = 0.0F;
      } else {
         List<Hollows$Crystal> order = CrystalMacro.order();
         Hollows$Crystal current = live ? CrystalMacro.current() : (Hollows$Crystal)order.get(2);
         String timer = clock(live ? CrystalMacro.sessionMillis() : 7199000L);
         boolean paused = live && CrystalMacro.paused();
         String status = live ? CrystalMacro.status() : "Going To " + nameOf(current);
         double profit = live ? RunProfit.total() : 1250000.0;
         String profitText = coins(profit);
         float nameW = 0.0F;

         for (Hollows$Crystal crystal : order) {
            nameW = Math.max(nameW, SkijaRenderer.textWidth(nameOf(crystal), 8.5F));
         }

         float arrowW = SkijaRenderer.textWidth("->", 8.5F);
         float statusW = SkijaRenderer.textWidth("Status: ", 8.5F);
         float profitW = SkijaRenderer.textWidth("Profit: ", 8.5F);
         float rowW = 15.0F + nameW + 6.0F + arrowW + 6.0F + 6.5F;
         float contentW = Math.max(
            Math.max(rowW, SkijaRenderer.textWidthBold(timer, 8.5F)),
            Math.max(statusW + SkijaRenderer.textWidth(status, 8.5F), profitW + SkijaRenderer.textWidth(profitText, 8.5F))
         );
         float width = 12.0F + contentW;
         float statusY = 17.5F;
         float rowsY = statusY + 8.5F + 5.0F;
         float profitY = rowsY + 13.0F * order.size() - 3.0F + 5.0F;
         float height = profitY + 8.5F + 6.0F;
         outSize[0] = width;
         outSize[1] = height;
         SkijaRenderer.rect(0.0F, 0.0F, width, height, -804254446);
         if (!paused || System.currentTimeMillis() / 500L % 2L == 0L) {
            SkijaRenderer.textBold(timer, 6.0F, 5.0F, 8.5F, paused ? Theme.RED : Theme.TEXT);
         }

         SkijaRenderer.text("Status: ", 6.0F, statusY, 8.5F, Theme.MUTED);
         SkijaRenderer.text(status, 6.0F + statusW, statusY, 8.5F, Theme.TEXT);
         float y = rowsY;

         for (int i = 0; i < order.size(); i++) {
            Hollows$Crystal crystal = (Hollows$Crystal)order.get(i);
            boolean have = preview ? i < 2 : collected(crystal);
            int colour = have ? Theme.GREEN : (crystal == current ? -11205 : Theme.RED);
            float x = 6.0F;
            head(crystal, x, y);
            x += 15.0F;
            SkijaRenderer.text(nameOf(crystal), x, y, 8.5F, Theme.TEXT);
            x += nameW + 6.0F;
            SkijaRenderer.text("->", x, y, 8.5F, Theme.MUTED);
            x += arrowW + 6.0F;
            mark(have ? 0 : (crystal == current ? 1 : 2), x, y + 1.75F, colour);
            y += 13.0F;
         }

         SkijaRenderer.text("Profit: ", 6.0F, profitY, 8.5F, Theme.MUTED);
         SkijaRenderer.text(profitText, 6.0F + profitW, profitY, 8.5F, profit > 0.0 ? Theme.GREEN : (profit < 0.0 ? Theme.RED : Theme.TEXT));
      }
   }

   static String coins(double value) {
      double size = Math.abs(value);
      String sign = value > 0.0 ? "+" : (value < 0.0 ? "-" : "");
      if (size >= 1.0E9) {
         return sign + String.format(Locale.ROOT, "%.2fB", size / 1.0E9);
      } else if (size >= 1000000.0) {
         return sign + String.format(Locale.ROOT, "%.2fM", size / 1000000.0);
      } else {
         return size >= 1000.0 ? sign + String.format(Locale.ROOT, "%.1fk", size / 1000.0) : sign + Math.round(size);
      }
   }

   private static void head(Hollows$Crystal crystal, float x, float y) {
      Image skin = SkinHeads.head("nucleuscrystal" + crystal.name().toLowerCase(Locale.ROOT), headUrl(crystal));
      if (skin == null) {
         SkijaRenderer.rect(x, y, 10.0F, 10.0F, groupOf(crystal).colour(), 2.0F);
      } else {
         SkijaRenderer.imageRect(skin, 8.0F, 8.0F, 8.0F, 8.0F, x, y, 10.0F, 10.0F, 1.5F);
         SkijaRenderer.imageRect(skin, 40.0F, 8.0F, 8.0F, 8.0F, x, y, 10.0F, 10.0F, 1.5F);
      }
   }

   private static void mark(int kind, float x, float y, int colour) {
      float s = 6.5F;
      switch (kind) {
         case 0:
            SkijaRenderer.polyline(new float[]{x, y + s * 0.55F, x + s * 0.38F, y + s * 0.9F, x + s, y + s * 0.12F}, 1.6F, colour, false);
            break;
         case 1:
            SkijaRenderer.line(x, y + s * 0.5F, x + s, y + s * 0.5F, 1.8F, colour);
            break;
         default:
            SkijaRenderer.line(x, y, x + s, y + s, 1.6F, colour);
            SkijaRenderer.line(x + s, y, x, y + s, 1.6F, colour);
      }
   }

   static String clock(long millis) {
      long seconds = Math.max(0L, millis / 1000L);
      return seconds / 3600L + "h " + seconds / 60L % 60L + "m " + seconds % 60L + "s";
   }

   public static Anchor anchorFor(Hollows$Crystal crystal) {
      StructureGroup group = groupOf(crystal);
      return nearest(anchor -> anchor.structure().group() == group);
   }

   public static Anchor anchorOf(Structure structure) {
      return nearest(anchor -> anchor.structure() == structure);
   }

   private static Anchor nearest(Predicate<Anchor> want) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self == null) {
         return null;
      } else {
         Anchor best = null;
         double bestDist = Double.MAX_VALUE;

         for (Anchor anchor : StructureScanner.anchors()) {
            if (want.test(anchor)) {
               BlockPos at = anchor.marker();
               double dist = self.distanceToSqr(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5);
               if (dist < bestDist) {
                  bestDist = dist;
                  best = anchor;
               }
            }
         }

         return best;
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public static Structure errandStart(Hollows$Crystal crystal) {
      return switch (1.$SwitchMap$com$notmeower$client$impl$hollows$Hollows$Crystal[crystal.ordinal()]) {
         case 1 -> Structure.DIVAN;
         case 2 -> Structure.KING;
         case 3 -> Structure.TEMPLE;
         case 4 -> Structure.CITY;
         case 5 -> Structure.BAL;
         default -> throw new MatchException(null, null);
      };
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static Runnable errandFor(Hollows$Crystal crystal) {
      return switch (1.$SwitchMap$com$notmeower$client$impl$hollows$Hollows$Crystal[crystal.ordinal()]) {
         case 1 -> () -> {
            Runnable errand = () -> {
               Anchor anchor = anchorOf(Structure.DIVAN);
               if (anchor != null) {
                  JadeQuest.start(anchor.column(), anchor.marker());
               }
            };
            LocalPlayer self = Minecraft.getInstance().player;
            if (self != null && !AutoDivanToolsModule.hasAllTools(self)) {
               DivanStash.startDig(errand);
            } else {
               errand.run();
            }
         };
         case 2 -> AmberQuest::start;
         case 3 -> () -> {
            Anchor anchor = anchorOf(Structure.TEMPLE);
            if (anchor != null) {
               AmethystQuest.start(anchor.column(), anchor.marker());
            }
         };
         case 4 -> () -> {
            Anchor anchor = anchorOf(Structure.CITY);
            if (anchor != null) {
               SapphireQuest.start(anchor.column());
            }
         };
         case 5 -> () -> {
            Anchor anchor = anchorOf(Structure.BAL);
            if (anchor != null) {
               TopazQuest.start(anchor.marker());
            }
         };
         default -> throw new MatchException(null, null);
      };
   }

   public static boolean collected(Hollows$Crystal crystal) {
      CrystalState state = Hollows.crystal(crystal);
      return state == CrystalState.NOT_PLACED || state == CrystalState.PLACED;
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public static StructureGroup groupOf(Hollows$Crystal crystal) {
      return switch (1.$SwitchMap$com$notmeower$client$impl$hollows$Hollows$Crystal[crystal.ordinal()]) {
         case 1 -> StructureGroup.JADE;
         case 2 -> StructureGroup.AMBER;
         case 3 -> StructureGroup.AMETHYST;
         case 4 -> StructureGroup.SAPPHIRE;
         case 5 -> StructureGroup.TOPAZ;
         default -> throw new MatchException(null, null);
      };
   }

   public static String nameOf(Hollows$Crystal crystal) {
      return groupOf(crystal).shortName();
   }

   private String advance() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && this.going()) {
         String name = this.goalName;
         BlockPos want = this.destination();
         if (want == null) {
            this.stand();
            return name + " is no longer found";
         } else {
            BlockPos standing = self.blockPosition().below();
            if (standing.distManhattan(want) <= 12) {
               boolean retry = false;
               if (this.flown > 1 && this.tripStart != null && sameWorld()) {
                  Attempt pair = new Attempt(want, cell(this.tripStart));
                  retry = RETRIED.add(pair);
                  if (retry) {
                     NO_DIRECT.remove(pair);
                  }
               }

               if (retry) {
                  Logger.info("auto nucleus: next trip to " + name + " will try to plan it in one go");
               }

               this.arrive(name, "");
               return null;
            } else if (this.legs >= 12) {
               this.stand();
               Logger.warn("auto nucleus: gave up on " + name + ", legs=12");
               return "couldn't get to " + name + ", stopped.";
            } else {
               Vec3 from = self.position();
               Vec3 to = Vec3.atCenterOf(want);
               double whole = from.distanceTo(to);
               Plan known = knownRun(want, standing);
               if (known != null) {
                  this.legs++;
                  this.legTarget = known.landing();
                  this.legFrom = standing;
                  this.legOut = true;
                  this.legStarted = System.currentTimeMillis();
                  String refusedReplay = WorldWarps.replay(known);
                  if (refusedReplay == null && WorldWarps.running()) {
                     this.announce("flying the way it already knows to " + known.landing().toShortString() + " — " + name);
                     return null;
                  }

                  this.legs--;
                  this.legOut = false;
                  if (refusedReplay == null) {
                     forgetLeg(want, standing);
                  }
               }

               BlockPos launch = resumeFrom(want, standing);
               boolean canDetour = launch != null && !this.triedLaunch && !standing.equals(launch);
               boolean resumable = launch != null && knownLeg(want, launch) != null;
               boolean skipDirect = canDetour && failedDirect(want, standing);
               if (resumable && canDetour) {
                  skipDirect = true;
               }

               String how;
               BlockPos leg;
               if (!skipDirect) {
                  leg = want;
                  how = "finding a way to " + name + " at " + want.toShortString();
               } else {
                  if (!canDetour) {
                     this.stand();
                     return "no way to " + name + " from here. Walk a little, or mine out, and try again.";
                  }

                  this.triedLaunch = true;
                  leg = launch;
                  how = (
                        resumable
                           ? "rejoining the way it knows to " + name + " — hopping to "
                           : (skipDirect ? "no route to " + name + " from here — going to " : "cannot plan " + name + " from here — going to ")
                     )
                     + launch.toShortString()
                     + (resumable ? "" : ", which worked last time");
               }

               this.legs++;
               this.legTarget = leg;
               this.legFrom = standing;
               this.legOut = true;
               this.legStarted = System.currentTimeMillis();
               BlockPos headedFor = leg;
               Plan onward = skipDirect && resumable ? knownRun(want, leg) : null;
               String refused = WorldWarps.start(leg, plan -> learn(headedFor, plan), onward);
               if (refused == null) {
                  this.announce(how);
                  return null;
               } else {
                  this.legs--;
                  this.legOut = false;
                  if (!NavPlanner.busy() && !WorldWarps.running()) {
                     this.waits = 0;
                     this.stand();
                     return refused;
                  } else if (++this.waits <= 20) {
                     this.waitTicks = 10;
                     this.retryPending = true;
                     return null;
                  } else {
                     this.stand();
                     return "gave up waiting for the pathfinder to be free — try " + name + " again";
                  }
               }
            }
         }
      } else {
         return "not in a world";
      }
   }

   private void arrive(String name, String note) {
      Runnable errand = this.onArrive;
      this.stand();
      Logger.info("auto nucleus: arrived at " + name + note);
      if (errand == null) {
         say("arrived at " + name + note + ".");
      }

      if (errand != null) {
         errand.run();
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      this.applySlabRule();
      NpcAim.onTick();
      this.pollMacroKey();
      if (!Hollows.inHollows()) {
         ChunkCache.planning("hollows", false);
         if (DivanStash.fetching() || DivanStash.digging()) {
            DivanStash.stop();
         }

         this.forget();
      } else {
         this.rememberTerrain();
         SapphireQuest.tick();
         AmberQuest.tick();
         JadeQuest.tick();
         AmethystQuest.tick();
         TopazQuest.tick();
         PetEquip.tick();
         JaxCall.tick();
         CrystalPlacer.tick();
         this.armPlacer(this.lastState.isEmpty());
         CrystalMacro.tick();
         if (this.claimLatch) {
            if (--this.sinceScan <= 0) {
               this.sinceScan = 20;
               this.scanCrystals();
            }
         } else if (this.retryPending && this.going()) {
            if (--this.waitTicks <= 0) {
               this.retryPending = false;
               String refused = this.advance();
               if (refused != null) {
                  Chat.error("Auto Nucleus: " + refused);
               }
            }
         } else {
            if (this.legOut && this.going() && !WorldWarps.running()) {
               this.legOut = false;
               LocalPlayer self = Minecraft.getInstance().player;
               BlockPos standing = self == null ? null : self.blockPosition().below();
               if (standing != null && this.legFrom != null && standing.equals(this.legFrom)) {
                  this.legs--;
                  if (!this.retriedLeg && System.currentTimeMillis() - this.legStarted < 2000L) {
                     this.retriedLeg = true;
                     this.waitTicks = 10;
                     this.retryPending = true;
                     return;
                  }

                  this.retriedLeg = false;
                  BlockPos want = this.destination();
                  if (this.legTarget != null && this.legTarget.equals(want) && sameWorld()) {
                     NO_DIRECT.add(new Attempt(want, cell(this.legFrom)));
                  }

                  if (++this.stalls >= 3) {
                     String name = this.goalName;
                     double gap = want == null ? Double.MAX_VALUE : self.position().distanceTo(Vec3.atCenterOf(want));
                     if (gap <= 24.0) {
                        Logger.info(String.format(Locale.ROOT, "auto nucleus: stopped short of %s, gap=%.0f", name, gap));
                        this.arrive(name, ", as close as it can get");
                     } else {
                        this.stand();
                        Chat.error("Auto Nucleus: couldn't get any closer to " + name + ", stopped.");
                        Logger.warn(
                           "auto nucleus: gave up on "
                              + name
                              + ", stalls=3 from="
                              + standing.toShortString()
                              + (gap == Double.MAX_VALUE ? "" : String.format(Locale.ROOT, " gap=%.0f", gap))
                        );
                     }

                     return;
                  }
               } else {
                  this.flown++;
                  this.retriedLeg = false;
                  this.waits = 0;
                  this.stalls = 0;
               }

               String refused = this.advance();
               if (refused != null) {
                  Chat.error("Auto Nucleus: " + refused);
               }
            }

            if (--this.sinceScan <= 0) {
               this.sinceScan = 20;
               this.scanCrystals();
            }
         }
      }
   }

   private void scanCrystals() {
      boolean first = this.lastState.isEmpty();

      for (Hollows$Crystal crystal : Hollows$Crystal.values()) {
         CrystalState state = Hollows.crystal(crystal);
         BlockPos at = marker(crystal);
         CrystalState was = (CrystalState)this.lastState.put(crystal, state);
         boolean wasFound = Boolean.TRUE.equals(this.lastFound.put(crystal, at != null));
         if (!first) {
            if (at != null && !wasFound) {
               Logger.info("auto nucleus: " + nameOf(crystal) + " found at " + at.toShortString());
            }

            if (state == CrystalState.NOT_PLACED && state != was && was != CrystalState.UNKNOWN && crystal == this.tripCrystal) {
               this.claimed();
            }

            if (state != was && was != CrystalState.UNKNOWN) {
               Logger.info("auto nucleus: " + nameOf(crystal) + " is " + describe(state));
            } else if (state != was) {
               Logger.info("auto nucleus: " + nameOf(crystal) + " reads " + state + " (first read)");
            }
         }
      }
   }

   private void armPlacer(boolean first) {
      if (!first && CrystalMacro.running() && !CrystalPlacer.running() && !this.going() && !WorldWarps.running()) {
         if (!SapphireQuest.running()
            && !AmberQuest.running()
            && !JadeQuest.running()
            && !AmethystQuest.running()
            && !TopazQuest.running()
            && !DivanStash.running()) {
            if (atNucleus()) {
               if (CrystalPlacer.ready()) {
                  CrystalPlacer.start();
               }
            }
         }
      }
   }

   private void pollMacroKey() {
      Minecraft minecraft = Minecraft.getInstance();
      boolean down = held(minecraft, this.macroKey.get());
      boolean pressed = down && !this.macroKeyDown;
      this.macroKeyDown = down;
      if (pressed && this.macro.get() && minecraft.screen == null && minecraft.player != null) {
         CrystalMacro.toggle();
      }
   }

   private static boolean held(Minecraft minecraft, int code) {
      if (code != -1 && minecraft.getWindow() != null) {
         long window = minecraft.getWindow().handle();
         return code <= -100 ? GLFW.glfwGetMouseButton(window, -code - 100) == 1 : code >= 32 && GLFW.glfwGetKey(window, code) == 1;
      } else {
         return false;
      }
   }

   public static boolean atNucleus() {
      LocalPlayer self = Minecraft.getInstance().player;
      return self != null && self.blockPosition().distManhattan(Hollows.NUCLEUS_CENTRE) <= 48;
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static String describe(CrystalState state) {
      return switch (1.$SwitchMap$com$notmeower$client$impl$hollows$Hollows$CrystalState[state.ordinal()]) {
         case 1 -> "not found";
         case 2 -> "in your inventory";
         case 3 -> "placed in the nucleus";
         case 4 -> "unknown — switch on the player list crystal widget";
         default -> throw new MatchException(null, null);
      };
   }

   private static void learn(BlockPos target, Plan plan) {
      if (sameWorld()) {
         BlockPos from = plan.from();
         ((Map)ROUTES.computeIfAbsent(target, key -> new HashMap())).put(from, plan);
         if (plan.landing().distManhattan(target) <= 12) {
            LAUNCH.put(target, from);
            NO_DIRECT.remove(new Attempt(target, cell(from)));
         }
      }
   }

   private static boolean failedDirect(BlockPos target, BlockPos from) {
      return sameWorld() && NO_DIRECT.contains(new Attempt(target, cell(from)));
   }

   private static BlockPos cell(BlockPos at) {
      return new BlockPos(Math.floorDiv(at.getX(), 4), Math.floorDiv(at.getY(), 4), Math.floorDiv(at.getZ(), 4));
   }

   private static Plan knownRun(BlockPos target, BlockPos standing) {
      Plan leg = knownLeg(target, standing);
      if (leg == null) {
         return null;
      } else {
         List<Plan> run = new ArrayList();
         Set<BlockPos> stood = new HashSet();
         stood.add(standing);

         while (leg != null && run.size() < 10) {
            run.add(leg);
            BlockPos end = leg.landing();
            leg = stood.add(end) ? knownLeg(target, end) : null;
         }

         return stitch(run);
      }
   }

   static Plan stitch(List<Plan> run) {
      if (run.isEmpty()) {
         return null;
      } else if (run.size() == 1) {
         return (Plan)run.get(0);
      } else {
         List<PathStep> steps = new ArrayList();

         for (Plan leg : run) {
            List<PathStep> own = leg.steps();

            for (int i = 0; i < own.size(); i++) {
               PathStep step = (PathStep)own.get(i);
               if (i != own.size() - 1 || step.action() != Action.ARRIVE) {
                  steps.add(step);
               }
            }
         }

         if (steps.isEmpty()) {
            return null;
         } else {
            Plan last = (Plan)run.get(run.size() - 1);
            steps.add(PathStep.arrive(last.landing()));
            return new Plan(((Plan)run.get(0)).from(), last.landing(), List.copyOf(steps));
         }
      }
   }

   private static Plan knownLeg(BlockPos target, BlockPos from) {
      if (!sameWorld()) {
         return null;
      } else {
         Map<BlockPos, Plan> legs = (Map<BlockPos, Plan>)ROUTES.get(target);
         return legs == null ? null : (Plan)legs.get(from);
      }
   }

   private static void forgetLeg(BlockPos target, BlockPos from) {
      Map<BlockPos, Plan> legs = (Map<BlockPos, Plan>)ROUTES.get(target);
      if (legs != null) {
         legs.remove(from);
      }
   }

   private static BlockPos resumeFrom(BlockPos target, BlockPos standing) {
      if (!sameWorld()) {
         return null;
      } else {
         BlockPos best = (BlockPos)LAUNCH.get(target);
         double nearest = best == null ? Double.MAX_VALUE : standing.distSqr(best);
         Map<BlockPos, Plan> legs = (Map<BlockPos, Plan>)ROUTES.get(target);
         if (legs != null) {
            for (BlockPos from : legs.keySet()) {
               double distance = standing.distSqr(from);
               if (distance < nearest) {
                  nearest = distance;
                  best = from;
               }
            }
         }

         return nearest > 9216.0 ? null : best;
      }
   }

   private static boolean sameWorld() {
      ClientLevel level = Minecraft.getInstance().level;
      if (level == null) {
         return false;
      } else {
         if (cacheWorld.get() != level) {
            ROUTES.clear();
            LAUNCH.clear();
            NO_DIRECT.clear();
            RETRIED.clear();
            cacheWorld = new WeakReference(level);
         }

         return true;
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         SapphireQuest.onChat(event.getMessage());
         AmberQuest.onChat(event.getMessage());
         JadeQuest.onChat(event.getMessage());
         AmethystQuest.onChat(event.getMessage());
         TopazQuest.onChat(event.getMessage());
         CrystalPlacer.onChat(event.getMessage());
         String said = ChatFormatting.stripFormatting(event.getMessage());
         if (this.autoCallJax.get()
            && Hollows.inHollows()
            && (said == null ? event.getMessage() : said).toLowerCase(Locale.ROOT).contains("your quiver is now completely empty!")) {
            JaxCall.start();
         }

         String plain = ChatFormatting.stripFormatting(event.getMessage());
         if ((plain == null ? event.getMessage() : plain).toLowerCase(Locale.ROOT).contains("crystal found")) {
            if (this.tripCrystal != null && !collected(this.tripCrystal)) {
               Logger.info(
                  "auto nucleus: a crystal was found but "
                     + nameOf(this.tripCrystal)
                     + " still reads "
                     + describe(Hollows.crystal(this.tripCrystal))
                     + " — the trip carries on"
               );
            } else {
               this.claimed();
            }
         }
      }
   }

   private void claimed() {
      if (!CrystalPlacer.running()) {
         boolean travelling = this.going() || WorldWarps.running() || Autopilot.active();
         this.claimLatch = true;
         this.stand();
         if (WorldWarps.running()) {
            WorldWarps.stop();
         }

         if (Autopilot.active()) {
            Autopilot.stop();
         }

         if (travelling) {
            say("crystal collected, so the trip stopped. Run the command again to start over.");
         }

         Logger.info("auto nucleus: crystal collected, travel stood down" + (travelling ? "" : " (nothing was travelling)"));
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      CrystalMacro.stop();
      DivanStash.stop();
      SapphireQuest.stop();
      AmberQuest.stop();
      JadeQuest.stop();
      AmethystQuest.stop();
      TopazQuest.stop();
      CrystalPlacer.stop();
      this.forget();
      ChunkCache.planning("hollows", false);
      ROUTES.clear();
      LAUNCH.clear();
      NO_DIRECT.clear();
      RETRIED.clear();
      cacheWorld = new WeakReference(null);
   }

   @Override
   protected void onEnable() {
      StructureScanner.arm(this);
   }

   @Override
   protected void onDisable() {
      StructureScanner.disarm(this);
      WorldWarps.slabLandings = true;
      DivanStash.stop();
      ChunkCache.planning("hollows", false);
      boolean ours = this.going()
         || SapphireQuest.running()
         || AmberQuest.running()
         || JadeQuest.running()
         || AmethystQuest.running()
         || TopazQuest.running()
         || CrystalPlacer.running()
         || DivanStash.running();
      this.forget();
      CrystalMacro.stop();
      SapphireQuest.stop();
      AmberQuest.stop();
      JadeQuest.stop();
      AmethystQuest.stop();
      TopazQuest.stop();
      CrystalPlacer.stop();
      if (ours && WorldWarps.running()) {
         WorldWarps.stop();
      }
   }

   private void standAndUnlatch() {
      this.claimLatch = false;
      this.stand();
   }

   private void stand() {
      this.tripCrystal = null;
      this.goalAt = null;
      this.onArrive = null;
      this.legTarget = null;
      this.legFrom = null;
      this.legOut = false;
      this.legs = 0;
      this.triedLaunch = false;
      this.said = null;
      this.stalls = 0;
      this.waitTicks = 0;
      this.waits = 0;
      this.retryPending = false;
      this.retriedLeg = false;
      this.tripStart = null;
      this.flown = 0;
   }

   private void forget() {
      this.lastState.clear();
      this.lastFound.clear();
      this.sinceScan = 0;
      this.standAndUnlatch();
   }

   private static void say(String message) {
      Chat.send("Auto Nucleus: " + message);
   }

   private void announce(String message) {
      if (message.equals(this.said)) {
         Logger.info("auto nucleus: (again) " + message);
      } else {
         this.said = message;
         Logger.info("auto nucleus: " + message);
      }
   }
}
