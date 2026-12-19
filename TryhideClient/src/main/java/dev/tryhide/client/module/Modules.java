package dev.tryhide.client.module;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import dev.tryhide.client.modules.client.ClickGuiModule;
import dev.tryhide.client.modules.client.NotificationsModule;
import dev.tryhide.client.modules.combat.AimAssist;
import dev.tryhide.client.modules.combat.AntiBot;
import dev.tryhide.client.modules.combat.AutoShieldBreak;
import dev.tryhide.client.modules.combat.BackTrack;
import dev.tryhide.client.modules.combat.HitBoxes;
import dev.tryhide.client.modules.combat.HitSelect;
import dev.tryhide.client.modules.combat.SilentAura;
import dev.tryhide.client.modules.combat.TriggerBot;
import dev.tryhide.client.modules.combat.WTap;
import dev.tryhide.client.modules.movement.Blink;
import dev.tryhide.client.modules.player.ArmorSwitch;
import dev.tryhide.client.modules.player.AutoArmor;
import dev.tryhide.client.modules.player.AutoGapple;
import dev.tryhide.client.modules.player.AutoHeal;
import dev.tryhide.client.modules.player.AutoPearl;
import dev.tryhide.client.modules.player.AutoPot;
import dev.tryhide.client.modules.player.AutoSoup;
import dev.tryhide.client.modules.player.AutoSwap;
import dev.tryhide.client.modules.player.Refill;
import dev.tryhide.client.modules.player.ThrowPot;
import dev.tryhide.client.modules.render.NameTags;
import dev.tryhide.client.modules.render.SkeletonESP;
import dev.tryhide.client.modules.render.Trajectories;
import dev.tryhide.client.modules.utility.AutoLogout;
import dev.tryhide.client.modules.utility.GameTimer;
import dev.tryhide.client.modules.combat.AutoClicker;
import dev.tryhide.client.modules.combat.AutoTotem;
import dev.tryhide.client.modules.combat.Criticals;
import dev.tryhide.client.modules.combat.FastAnchor;
import dev.tryhide.client.modules.combat.FastCrystal;
import dev.tryhide.client.modules.combat.KillAura;
import dev.tryhide.client.modules.combat.NoCooldown;
import dev.tryhide.client.modules.combat.Reach;
import dev.tryhide.client.modules.combat.Velocity;
import dev.tryhide.client.modules.hud.ArmorHud;
import dev.tryhide.client.modules.hud.ComboCounter;
import dev.tryhide.client.modules.hud.Hitmarker;
import dev.tryhide.client.modules.hud.ReachDisplay;
import dev.tryhide.client.modules.hud.SeedDisplay;
import dev.tryhide.client.modules.hud.TargetHud;
import dev.tryhide.client.modules.hud.TotemHud;
import dev.tryhide.client.modules.hud.ArrayListHud;
import dev.tryhide.client.modules.hud.InfoHud;
import dev.tryhide.client.modules.hud.Keystrokes;
import dev.tryhide.client.modules.hud.PotionHud;
import dev.tryhide.client.modules.hud.Watermark;
import dev.tryhide.client.modules.movement.AntiVoid;
import dev.tryhide.client.modules.movement.BoatFly;
import dev.tryhide.client.modules.movement.ElytraFly;
import dev.tryhide.client.modules.movement.EntitySpeed;
import dev.tryhide.client.modules.movement.FastLadder;
import dev.tryhide.client.modules.movement.Fly;
import dev.tryhide.client.modules.movement.Jesus;
import dev.tryhide.client.modules.movement.NoFall;
import dev.tryhide.client.modules.movement.Speed;
import dev.tryhide.client.modules.movement.Spider;
import dev.tryhide.client.modules.movement.Sprint;
import dev.tryhide.client.modules.movement.Step;
import dev.tryhide.client.modules.player.AutoEat;
import dev.tryhide.client.modules.player.AutoTool;
import dev.tryhide.client.modules.player.ChestStealer;
import dev.tryhide.client.modules.player.Dupe;
import dev.tryhide.client.modules.player.FastPlace;
import dev.tryhide.client.modules.render.BlockSearch;
import dev.tryhide.client.modules.render.Breadcrumbs;
import dev.tryhide.client.modules.render.ESP;
import dev.tryhide.client.modules.render.Freecam;
import dev.tryhide.client.modules.render.Fullbright;
import dev.tryhide.client.modules.render.NoRender;
import dev.tryhide.client.modules.render.ShulkerPreview;
import dev.tryhide.client.modules.render.StorageESP;
import dev.tryhide.client.modules.render.StructureFinder;
import dev.tryhide.client.modules.render.Tracers;
import dev.tryhide.client.modules.render.Waypoints;
import dev.tryhide.client.modules.render.Xray;
import dev.tryhide.client.modules.render.Zoom;
import dev.tryhide.client.modules.hud.DirectionHud;
import dev.tryhide.client.modules.hud.Radar;
import dev.tryhide.client.modules.hud.SessionInfo;
import dev.tryhide.client.modules.movement.InventoryMove;
import dev.tryhide.client.modules.movement.LongJump;
import dev.tryhide.client.modules.movement.NoSlow;
import dev.tryhide.client.modules.movement.SafeWalk;
import dev.tryhide.client.modules.movement.Strafe;
import dev.tryhide.client.modules.player.AutoBuild;
import dev.tryhide.client.modules.player.Scaffold;
import dev.tryhide.client.modules.player.AutoFarm;
import dev.tryhide.client.modules.player.AutoMine;
import dev.tryhide.client.modules.player.AutoSort;
import dev.tryhide.client.modules.player.AutoRefill;
import dev.tryhide.client.modules.player.FastBreak;
import dev.tryhide.client.modules.player.InventoryCleaner;
import dev.tryhide.client.modules.render.FreeLook;
import dev.tryhide.client.modules.render.HandView;
import dev.tryhide.client.modules.render.NoFog;
import dev.tryhide.client.modules.render.Particles;
import dev.tryhide.client.modules.render.HoleESP;
import dev.tryhide.client.modules.utility.AntiAFK;
import dev.tryhide.client.modules.utility.DeathPoint;
import dev.tryhide.client.modules.utility.DurabilityWarning;
import dev.tryhide.client.modules.utility.EffectWarning;
import dev.tryhide.client.modules.utility.AutoRespawn;
import dev.tryhide.client.modules.utility.Macros;
import dev.tryhide.client.modules.utility.MLG;
import dev.tryhide.client.modules.utility.Panic;
import dev.tryhide.client.modules.utility.PopCounter;
import dev.tryhide.client.modules.utility.AutoFish;
import dev.tryhide.client.modules.utility.AutoReconnect;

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
		register(new AutoTotem());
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

		ENTITY_ESP = register(new ESP());
		STORAGE_ESP = register(new StorageESP());
		register(new BlockSearch());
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
		register(new NoFall());
		SAFE_WALK = register(new SafeWalk());
		register(new InventoryMove());
		NO_SLOW = register(new NoSlow());
		register(new LongJump());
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
		register(new InventoryCleaner());
		register(new FastBreak());
		register(new AutoMine());
		register(new AutoSort());
		register(new AutoBuild());
		register(new Scaffold());
		register(new AutoFarm());
		register(new AutoArmor());
		register(new ArmorSwitch());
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

		register(new Watermark());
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
