package dev.phantom.client.module;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import dev.phantom.client.modules.client.ClickGuiModule;
import dev.phantom.client.modules.client.NotificationsModule;
import dev.phantom.client.modules.combat.AimAssist;
import dev.phantom.client.modules.combat.AntiBot;
import dev.phantom.client.modules.combat.AutoShieldBreak;
import dev.phantom.client.modules.combat.BackTrack;
import dev.phantom.client.modules.combat.BowAimbot;
import dev.phantom.client.modules.combat.BowSpam;
import dev.phantom.client.modules.combat.HitBoxes;
import dev.phantom.client.modules.combat.HitSelect;
import dev.phantom.client.modules.combat.HitThroughWebs;
import dev.phantom.client.modules.combat.SilentAura;
import dev.phantom.client.modules.combat.TriggerBot;
import dev.phantom.client.modules.combat.WTap;
import dev.phantom.client.modules.movement.Blink;
import dev.phantom.client.modules.player.ArmorSwitch;
import dev.phantom.client.modules.player.AirPlace;
import dev.phantom.client.modules.player.AutoArmor;
import dev.phantom.client.modules.player.AutoGapple;
import dev.phantom.client.modules.player.AutoHeal;
import dev.phantom.client.modules.player.AutoPearl;
import dev.phantom.client.modules.player.AutoPot;
import dev.phantom.client.modules.player.AutoSoup;
import dev.phantom.client.modules.player.AutoSwap;
import dev.phantom.client.modules.player.Refill;
import dev.phantom.client.modules.player.ThrowPot;
import dev.phantom.client.modules.player.VeinMiner;
import dev.phantom.client.modules.render.NameTags;
import dev.phantom.client.modules.render.SkeletonESP;
import dev.phantom.client.modules.render.Trajectories;
import dev.phantom.client.modules.utility.AutoLogout;
import dev.phantom.client.modules.utility.GameTimer;
import dev.phantom.client.modules.combat.AutoClicker;
import dev.phantom.client.modules.combat.AutoTotem;
import dev.phantom.client.modules.combat.Criticals;
import dev.phantom.client.modules.combat.FastAnchor;
import dev.phantom.client.modules.combat.FastCrystal;
import dev.phantom.client.modules.combat.KillAura;
import dev.phantom.client.modules.combat.Mace;
import dev.phantom.client.modules.combat.NoCooldown;
import dev.phantom.client.modules.combat.Offhand;
import dev.phantom.client.modules.combat.Reach;
import dev.phantom.client.modules.combat.Velocity;
import dev.phantom.client.modules.hud.ArmorHud;
import dev.phantom.client.modules.hud.ComboCounter;
import dev.phantom.client.modules.hud.Hitmarker;
import dev.phantom.client.modules.hud.ReachDisplay;
import dev.phantom.client.modules.hud.SeedDisplay;
import dev.phantom.client.modules.hud.TargetHud;
import dev.phantom.client.modules.hud.TotemHud;
import dev.phantom.client.modules.hud.ArrayListHud;
import dev.phantom.client.modules.hud.InfoHud;
import dev.phantom.client.modules.hud.Keystrokes;
import dev.phantom.client.modules.hud.PotionHud;
import dev.phantom.client.modules.hud.Watermark;
import dev.phantom.client.modules.movement.AntiVoid;
import dev.phantom.client.modules.movement.BoatFly;
import dev.phantom.client.modules.movement.ElytraFly;
import dev.phantom.client.modules.movement.EntitySpeed;
import dev.phantom.client.modules.movement.FastLadder;
import dev.phantom.client.modules.movement.Fly;
import dev.phantom.client.modules.movement.HighJump;
import dev.phantom.client.modules.movement.Jesus;
import dev.phantom.client.modules.movement.NoFall;
import dev.phantom.client.modules.movement.Speed;
import dev.phantom.client.modules.movement.Spider;
import dev.phantom.client.modules.movement.Sprint;
import dev.phantom.client.modules.movement.Step;
import dev.phantom.client.modules.player.AutoEat;
import dev.phantom.client.modules.player.AutoTool;
import dev.phantom.client.modules.player.ChestStealer;
import dev.phantom.client.modules.player.Clutch;
import dev.phantom.client.modules.player.Dupe;
import dev.phantom.client.modules.player.FastPlace;
import dev.phantom.client.modules.render.BlockSearch;
import dev.phantom.client.modules.render.Breadcrumbs;
import dev.phantom.client.modules.render.ESP;
import dev.phantom.client.modules.render.Freecam;
import dev.phantom.client.modules.render.LogoutSpots;
import dev.phantom.client.modules.render.Fullbright;
import dev.phantom.client.modules.render.NoRender;
import dev.phantom.client.modules.render.ShulkerPreview;
import dev.phantom.client.modules.render.SpawnerFinder;
import dev.phantom.client.modules.render.StorageESP;
import dev.phantom.client.modules.render.StructureFinder;
import dev.phantom.client.modules.render.Tracers;
import dev.phantom.client.modules.render.Wallhack;
import dev.phantom.client.modules.render.Waypoints;
import dev.phantom.client.modules.render.Xray;
import dev.phantom.client.modules.render.Zoom;
import dev.phantom.client.modules.hud.DirectionHud;
import dev.phantom.client.modules.hud.Radar;
import dev.phantom.client.modules.hud.SessionInfo;
import dev.phantom.client.modules.movement.InventoryMove;
import dev.phantom.client.modules.movement.LongJump;
import dev.phantom.client.modules.movement.NoSlow;
import dev.phantom.client.modules.movement.SafeWalk;
import dev.phantom.client.modules.movement.Strafe;
import dev.phantom.client.modules.player.AutoBuild;
import dev.phantom.client.modules.player.Scaffold;
import dev.phantom.client.modules.player.AutoFarm;
import dev.phantom.client.modules.player.AutoMine;
import dev.phantom.client.modules.player.AutoMend;
import dev.phantom.client.modules.player.AutoSort;
import dev.phantom.client.modules.player.AutoRefill;
import dev.phantom.client.modules.player.FastBreak;
import dev.phantom.client.modules.player.InventoryCleaner;
import dev.phantom.client.modules.render.FreeLook;
import dev.phantom.client.modules.render.HandView;
import dev.phantom.client.modules.render.NoFog;
import dev.phantom.client.modules.render.Particles;
import dev.phantom.client.modules.render.HoleESP;
import dev.phantom.client.modules.utility.AntiAFK;
import dev.phantom.client.modules.utility.DeathPoint;
import dev.phantom.client.modules.utility.DurabilityWarning;
import dev.phantom.client.modules.utility.EffectWarning;
import dev.phantom.client.modules.utility.AutoRespawn;
import dev.phantom.client.modules.utility.Macros;
import dev.phantom.client.modules.utility.MLG;
import dev.phantom.client.modules.utility.Panic;
import dev.phantom.client.modules.utility.PopCounter;
import dev.phantom.client.modules.utility.AutoFish;
import dev.phantom.client.modules.utility.AutoReconnect;

/**
 * Alle Module des Clients. Wird beim Start einmal mit {@link #init()} befüllt.
 */
public final class Modules {
	private Modules() {
	}

	private static final List<Module> ALL = new ArrayList<>();

	public static ClickGuiModule CLICK_GUI;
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
	public static BlockSearch BLOCK_SEARCH;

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
		register(new DurabilityWarning());
		register(new EffectWarning());
		POP_COUNTER = register(new PopCounter());
		MACROS = register(new Macros());
		register(new Panic());
		TIMER = register(new GameTimer());
		register(new AutoLogout());

		WATERMARK = register(new Watermark());
		register(new ArrayListHud());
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

		CLICK_GUI = register(new ClickGuiModule());
		NOTIFICATIONS = register(new NotificationsModule());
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
	/** Ruft {@link Module#onInteract} für alle eingeschalteten Module auf. */
	public static void onInteract() {
		for (Module m : all()) {
			if (m.isEnabled()) {
				try {
					m.onInteract();
				} catch (RuntimeException e) {
					dev.phantom.client.PhantomClient.LOGGER.error("Fehler beim Klicken von {}", m.getName(), e);
				}
			}
		}
	}

	public static void releaseHoldKeys() {
		for (Module m : ALL) {
			if (m.isHoldKey() && m.isEnabled()) {
				m.setEnabled(false);
			}
		}
	}
}
