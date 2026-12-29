package dev.vanta.client.module;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import dev.vanta.client.modules.client.CleanHud;
import dev.vanta.client.modules.client.ClickGuiModule;
import dev.vanta.client.modules.client.NotificationsModule;
import dev.vanta.client.modules.client.Performance;
import dev.vanta.client.modules.combat.AimAssist;
import dev.vanta.client.modules.combat.AntiBot;
import dev.vanta.client.modules.combat.AutoDoubleHand;
import dev.vanta.client.modules.ghost.FastBridge;
import dev.vanta.client.modules.ghost.JumpReset;
import dev.vanta.client.modules.ghost.KnockbackDelay;
import dev.vanta.client.modules.render.LowFire;
import dev.vanta.client.modules.render.LowShield;
import dev.vanta.client.modules.combat.AutoShieldBreak;
import dev.vanta.client.modules.combat.BackTrack;
import dev.vanta.client.modules.combat.BowAimbot;
import dev.vanta.client.modules.combat.BowSpam;
import dev.vanta.client.modules.combat.HitBoxes;
import dev.vanta.client.modules.combat.HitSelect;
import dev.vanta.client.modules.combat.HitThroughWebs;
import dev.vanta.client.modules.combat.SilentAura;
import dev.vanta.client.modules.combat.TriggerBot;
import dev.vanta.client.modules.combat.WTap;
import dev.vanta.client.modules.movement.Blink;
import dev.vanta.client.modules.player.ArmorSwitch;
import dev.vanta.client.modules.player.AirPlace;
import dev.vanta.client.modules.player.AutoArmor;
import dev.vanta.client.modules.player.AutoGapple;
import dev.vanta.client.modules.player.AutoHeal;
import dev.vanta.client.modules.player.AutoPearl;
import dev.vanta.client.modules.player.AutoPot;
import dev.vanta.client.modules.player.AutoSoup;
import dev.vanta.client.modules.player.AutoSwap;
import dev.vanta.client.modules.player.Refill;
import dev.vanta.client.modules.player.ThrowPot;
import dev.vanta.client.modules.player.VeinMiner;
import dev.vanta.client.modules.render.NameTags;
import dev.vanta.client.modules.render.SkeletonESP;
import dev.vanta.client.modules.render.Trajectories;
import dev.vanta.client.modules.utility.AutoLogout;
import dev.vanta.client.modules.utility.GameTimer;
import dev.vanta.client.modules.combat.AutoClicker;
import dev.vanta.client.modules.combat.AutoTotem;
import dev.vanta.client.modules.combat.Criticals;
import dev.vanta.client.modules.combat.FastAnchor;
import dev.vanta.client.modules.combat.FastCrystal;
import dev.vanta.client.modules.combat.KillAura;
import dev.vanta.client.modules.combat.Mace;
import dev.vanta.client.modules.combat.NoCooldown;
import dev.vanta.client.modules.combat.Offhand;
import dev.vanta.client.modules.combat.Reach;
import dev.vanta.client.modules.combat.Velocity;
import dev.vanta.client.modules.hud.ArmorHud;
import dev.vanta.client.modules.hud.ClockHud;
import dev.vanta.client.modules.hud.CoordsHud;
import dev.vanta.client.modules.hud.CpsHud;
import dev.vanta.client.modules.hud.FpsHud;
import dev.vanta.client.modules.hud.PingHud;
import dev.vanta.client.modules.hud.SpeedHud;
import dev.vanta.client.modules.utility.SetWaypoint;
import dev.vanta.client.modules.hud.ComboCounter;
import dev.vanta.client.modules.hud.Hitmarker;
import dev.vanta.client.modules.hud.ReachDisplay;
import dev.vanta.client.modules.hud.SeedDisplay;
import dev.vanta.client.modules.hud.TargetHud;
import dev.vanta.client.modules.hud.TotemHud;
import dev.vanta.client.modules.hud.ArrayListHud;
import dev.vanta.client.modules.hud.InfoHud;
import dev.vanta.client.modules.hud.Keystrokes;
import dev.vanta.client.modules.hud.PotionHud;
import dev.vanta.client.modules.hud.Watermark;
import dev.vanta.client.modules.movement.AntiVoid;
import dev.vanta.client.modules.movement.BoatFly;
import dev.vanta.client.modules.movement.ElytraFly;
import dev.vanta.client.modules.movement.EntitySpeed;
import dev.vanta.client.modules.movement.FastLadder;
import dev.vanta.client.modules.movement.Fly;
import dev.vanta.client.modules.movement.HighJump;
import dev.vanta.client.modules.movement.Jesus;
import dev.vanta.client.modules.movement.NoFall;
import dev.vanta.client.modules.movement.Speed;
import dev.vanta.client.modules.movement.Spider;
import dev.vanta.client.modules.movement.Sprint;
import dev.vanta.client.modules.movement.Step;
import dev.vanta.client.modules.player.AutoEat;
import dev.vanta.client.modules.player.AutoTool;
import dev.vanta.client.modules.player.ChestStealer;
import dev.vanta.client.modules.player.Clutch;
import dev.vanta.client.modules.player.Dupe;
import dev.vanta.client.modules.player.FastPlace;
import dev.vanta.client.modules.render.BlockSearch;
import dev.vanta.client.modules.render.Breadcrumbs;
import dev.vanta.client.modules.render.ESP;
import dev.vanta.client.modules.render.Freecam;
import dev.vanta.client.modules.render.LogoutSpots;
import dev.vanta.client.modules.render.Fullbright;
import dev.vanta.client.modules.render.NoRender;
import dev.vanta.client.modules.render.ShulkerPreview;
import dev.vanta.client.modules.render.SpawnerFinder;
import dev.vanta.client.modules.render.StorageESP;
import dev.vanta.client.modules.render.StructureFinder;
import dev.vanta.client.modules.render.Tracers;
import dev.vanta.client.modules.render.Wallhack;
import dev.vanta.client.modules.render.Waypoints;
import dev.vanta.client.modules.render.Xray;
import dev.vanta.client.modules.render.Zoom;
import dev.vanta.client.modules.hud.DirectionHud;
import dev.vanta.client.modules.hud.Radar;
import dev.vanta.client.modules.hud.SessionInfo;
import dev.vanta.client.modules.movement.InventoryMove;
import dev.vanta.client.modules.movement.LongJump;
import dev.vanta.client.modules.movement.NoSlow;
import dev.vanta.client.modules.movement.SafeWalk;
import dev.vanta.client.modules.movement.Strafe;
import dev.vanta.client.modules.movement.TridentBoost;
import dev.vanta.client.modules.player.AutoBuild;
import dev.vanta.client.modules.player.Scaffold;
import dev.vanta.client.modules.player.AutoFarm;
import dev.vanta.client.modules.player.AutoMine;
import dev.vanta.client.modules.player.AutoMend;
import dev.vanta.client.modules.player.AutoSort;
import dev.vanta.client.modules.player.AutoRefill;
import dev.vanta.client.modules.player.FastBreak;
import dev.vanta.client.modules.player.InventoryCleaner;
import dev.vanta.client.modules.render.FreeLook;
import dev.vanta.client.modules.render.HandView;
import dev.vanta.client.modules.render.NoFog;
import dev.vanta.client.modules.render.Particles;
import dev.vanta.client.modules.render.HoleESP;
import dev.vanta.client.modules.utility.AntiAFK;
import dev.vanta.client.modules.utility.DeathPoint;
import dev.vanta.client.modules.utility.DurabilityWarning;
import dev.vanta.client.modules.utility.EffectWarning;
import dev.vanta.client.modules.utility.AutoRespawn;
import dev.vanta.client.modules.utility.Macros;
import dev.vanta.client.modules.utility.MLG;
import dev.vanta.client.modules.utility.Panic;
import dev.vanta.client.modules.utility.PopCounter;
import dev.vanta.client.modules.utility.AutoFish;
import dev.vanta.client.modules.utility.AutoReconnect;

/**
 * Alle Module des Clients. Wird beim Start einmal mit {@link #init()} befüllt.
 */
public final class Modules {
	private Modules() {
	}

	private static final List<Module> ALL = new ArrayList<>();

	public static ClickGuiModule CLICK_GUI;
	public static Performance PERFORMANCE;
	public static NotificationsModule NOTIFICATIONS;
	public static ESP ENTITY_ESP;
	public static StorageESP STORAGE_ESP;
	public static SpawnerFinder SPAWNER_FINDER;
	public static AutoTotem AUTO_TOTEM;
	public static Mace MACE;
	public static NoFall NO_FALL;
	public static InventoryCleaner INVENTORY_CLEANER;
	public static Fullbright FULLBRIGHT;
	public static Freecam FREECAM;
	public static Zoom ZOOM;
	public static Xray XRAY;
	public static NoRender NO_RENDER;
	public static Fly FLY;
	public static Sprint SPRINT;
	public static Step STEP;
	public static Jesus JESUS;
	public static ShulkerPreview SHULKER_PREVIEW;
	public static SafeWalk SAFE_WALK;
	public static Scaffold SCAFFOLD;
	public static HitThroughWebs HIT_THROUGH_WEBS;
	public static BowAimbot BOW_AIMBOT;
	public static Wallhack WALLHACK;
	public static HighJump HIGH_JUMP;
	public static AutoMend AUTO_MEND;
	public static NoSlow NO_SLOW;
	public static FreeLook FREE_LOOK;
	public static PopCounter POP_COUNTER;
	public static Macros MACROS;
	public static Particles PARTICLES;
	public static HandView HAND_VIEW;
	public static NoFog NO_FOG;
	public static Criticals CRITICALS;
	public static Velocity VELOCITY;
	public static Reach REACH;
	public static AntiBot ANTI_BOT;
	public static AutoShieldBreak AUTO_SHIELD_BREAK;
	public static BackTrack BACK_TRACK;
	public static HitBoxes HIT_BOXES;
	public static HitSelect HIT_SELECT;
	public static NoCooldown NO_COOLDOWN;
	public static WTap WTAP;
	public static AutoSwap AUTO_SWAP;
	public static Blink BLINK;
	public static NameTags NAME_TAGS;
	public static GameTimer TIMER;
	public static Watermark WATERMARK;
	public static ArrayListHud ARRAY_LIST;
	public static CleanHud CLEAN_HUD;
	public static BlockSearch BLOCK_SEARCH;
	public static FastBridge FAST_BRIDGE;
	public static KnockbackDelay KNOCKBACK_DELAY;
	public static JumpReset JUMP_RESET;
	public static TridentBoost TRIDENT_BOOST;
	public static AutoDoubleHand AUTO_DOUBLE_HAND;
	public static LowFire LOW_FIRE;
	public static LowShield LOW_SHIELD;

	public static void init() {
		if (!ALL.isEmpty()) {
			return;
		}
		register(new KillAura());
		register(new SilentAura());
		register(new TriggerBot());
		register(new AimAssist());
		CRITICALS = register(new Criticals());
		register(new AutoClicker());
		AUTO_TOTEM = register(new AutoTotem());
		MACE = register(new Mace());
		register(new Offhand());
		register(new FastCrystal());
		register(new FastAnchor());
		VELOCITY = register(new Velocity());
		REACH = register(new Reach());
		HIT_BOXES = register(new HitBoxes());
		WTAP = register(new WTap());
		BACK_TRACK = register(new BackTrack());
		HIT_SELECT = register(new HitSelect());
		NO_COOLDOWN = register(new NoCooldown());
		AUTO_SHIELD_BREAK = register(new AutoShieldBreak());
		ANTI_BOT = register(new AntiBot());
		HIT_THROUGH_WEBS = register(new HitThroughWebs());
		BOW_AIMBOT = register(new BowAimbot());
		register(new BowSpam());
		AUTO_DOUBLE_HAND = register(new AutoDoubleHand());

		FAST_BRIDGE = register(new FastBridge());
		KNOCKBACK_DELAY = register(new KnockbackDelay());
		JUMP_RESET = register(new JumpReset());

		ENTITY_ESP = register(new ESP());
		WALLHACK = register(new Wallhack());
		STORAGE_ESP = register(new StorageESP());
		SPAWNER_FINDER = register(new SpawnerFinder());
		BLOCK_SEARCH = register(new BlockSearch());
		register(new StructureFinder());
		register(new Tracers());
		FULLBRIGHT = register(new Fullbright());
		FREECAM = register(new Freecam());
		ZOOM = register(new Zoom());
		XRAY = register(new Xray());
		NO_RENDER = register(new NoRender());
		register(new Breadcrumbs());
		register(new Waypoints());
		SHULKER_PREVIEW = register(new ShulkerPreview());
		FREE_LOOK = register(new FreeLook());
		register(new HoleESP());
		NAME_TAGS = register(new NameTags());
		register(new LogoutSpots());
		register(new Trajectories());
		register(new SkeletonESP());
		PARTICLES = register(new Particles());
		HAND_VIEW = register(new HandView());
		NO_FOG = register(new NoFog());
		LOW_FIRE = register(new LowFire());
		LOW_SHIELD = register(new LowShield());

		FLY = register(new Fly());
		SPRINT = register(new Sprint());
		register(new Speed());
		STEP = register(new Step());
		JESUS = register(new Jesus());
		register(new Spider());
		NO_FALL = register(new NoFall());
		SAFE_WALK = register(new SafeWalk());
		register(new InventoryMove());
		NO_SLOW = register(new NoSlow());
		register(new LongJump());
		HIGH_JUMP = register(new HighJump());
		register(new Strafe());
		register(new ElytraFly());
		TRIDENT_BOOST = register(new TridentBoost());
		register(new AntiVoid());
		register(new FastLadder());
		register(new EntitySpeed());
		register(new BoatFly());
		BLINK = register(new Blink());

		register(new AutoTool());
		register(new AutoEat());
		register(new FastPlace());
		register(new ChestStealer());
		register(new Dupe());
		register(new AutoRefill());
		INVENTORY_CLEANER = register(new InventoryCleaner());
		register(new FastBreak());
		register(new AutoMine());
		register(new AutoSort());
		register(new AutoBuild());
		SCAFFOLD = register(new Scaffold());
		register(new Clutch());
		register(new AirPlace());
		register(new VeinMiner());
		register(new AutoFarm());
		register(new AutoArmor());
		register(new ArmorSwitch());
		AUTO_MEND = register(new AutoMend());
		register(new AutoHeal());
		register(new AutoSoup());
		register(new AutoPot());
		register(new ThrowPot());
		register(new AutoGapple());
		register(new AutoPearl());
		AUTO_SWAP = register(new AutoSwap());
		register(new Refill());

		register(new AutoFish());
		register(new AutoReconnect());
		register(new MLG());
		register(new AutoRespawn());
		register(new AntiAFK());
		register(new DeathPoint());
		register(new SetWaypoint());
		register(new DurabilityWarning());
		register(new EffectWarning());
		POP_COUNTER = register(new PopCounter());
		MACROS = register(new Macros());
		register(new Panic());
		TIMER = register(new GameTimer());
		register(new AutoLogout());

		WATERMARK = register(new Watermark());
		ARRAY_LIST = register(new ArrayListHud());
		register(new InfoHud());
		register(new Keystrokes());
		register(new ArmorHud());
		register(new PotionHud());
		register(new TargetHud());
		register(new ReachDisplay());
		register(new ComboCounter());
		register(new TotemHud());
		register(new Hitmarker());
		register(new SeedDisplay());
		register(new Radar());
		register(new DirectionHud());
		register(new SessionInfo());
		register(new FpsHud());
		register(new CpsHud());
		register(new PingHud());
		register(new CoordsHud());
		register(new SpeedHud());
		register(new ClockHud());

		CLICK_GUI = register(new ClickGuiModule());
		PERFORMANCE = register(new Performance());
		NOTIFICATIONS = register(new NotificationsModule());
		CLEAN_HUD = register(new CleanHud());
	}

	private static <M extends Module> M register(M module) {
		ALL.add(module);
		return module;
	}

	public static List<Module> all() {
		return Collections.unmodifiableList(ALL);
	}

	public static List<Module> byCategory(Category category) {
		List<Module> list = new ArrayList<>();
		for (Module m : ALL) {
			if (m.getCategory() == category) {
				list.add(m);
			}
		}
		return list;
	}

	public static List<Module> favorites() {
		List<Module> list = new ArrayList<>();
		for (Module m : ALL) {
			if (m.isFavorite()) {
				list.add(m);
			}
		}
		return list;
	}

	public static Module byName(String name) {
		for (Module m : ALL) {
			if (m.getName().equalsIgnoreCase(name)) {
				return m;
			}
		}
		return null;
	}

	public static boolean isReady() {
		return CLICK_GUI != null;
	}

	/** Tastendruck im Spiel (kein Screen offen). */
	public static void onKey(int key, boolean pressed) {
		if (key < 0) {
			return;
		}
		for (Module m : ALL) {
			if (m.getKey() != key) {
				continue;
			}
			if (m.isHoldKey()) {
				m.setEnabled(pressed);
			} else if (pressed) {
				m.toggle();
			}
		}
	}

	/** Gehaltene Module beim Öffnen eines Screens loslassen. */
	public static void releaseHoldKeys() {
		for (Module m : ALL) {
			if (m.isHoldKey() && m.isEnabled()) {
				m.setEnabled(false);
			}
		}
	}
}
