package dev.phantom.client.util;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;

/** Bewertet Rüstung und Werkzeuge: Was ist besser? */
public final class Gear {
	private static final String[] TOOLS = {"_sword", "_axe", "_pickaxe", "_shovel", "_hoe"};

	private Gear() {
	}

	public static int level(ItemStack stack, ResourceKey<Enchantment> enchantment) {
		for (Holder<Enchantment> holder : stack.getEnchantments().keySet()) {
			if (holder.is(enchantment)) {
				return stack.getEnchantments().getLevel(holder);
			}
		}
		return 0;
	}

	private static String path(ItemStack stack) {
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
	}

	private static double tier(String path) {
		int end = path.indexOf('_');
		return switch (end < 0 ? "" : path.substring(0, end)) {
			case "netherite" -> 6;
			case "diamond" -> 5;
			case "iron" -> 4;
			case "chainmail" -> 3;
			case "stone" -> 2.5;
			case "golden" -> 2;
			case "copper" -> 1.8;
			case "leather", "wooden" -> 1;
			default -> 0;
		};
	}

	/**
	 * Wert eines Rüstungsteils, 0 = keine richtige Rüstung (leer, Elytra, Kürbis ...). Schutz zählt so viel, dass z. B.
	 * Diamant mit Schutz IV vor Netherit ohne Verzauberung kommt.
	 */
	public static double armorScore(ItemStack stack) {
		if (stack.isEmpty()) {
			return 0;
		}
		String path = path(stack);
		double tier = path.equals("turtle_helmet") ? 3.5
			: path.matches(".+_(helmet|chestplate|leggings|boots)") ? tier(path) : 0;
		if (tier == 0) {
			return 0;
		}
		double special = level(stack, Enchantments.FIRE_PROTECTION) + level(stack, Enchantments.BLAST_PROTECTION)
			+ level(stack, Enchantments.PROJECTILE_PROTECTION);
		return tier + level(stack, Enchantments.PROTECTION) * 0.35 + special * 0.1 + (stack.isEnchanted() ? 0.05 : 0);
	}

	/** Endung wie "_sword" oder null, wenn es kein Werkzeug und keine Waffe ist. */
	public static String toolType(ItemStack stack) {
		String path = path(stack);
		for (String type : TOOLS) {
			if (path.endsWith(type)) {
				return type;
			}
		}
		return null;
	}

	public static double toolScore(ItemStack stack) {
		double enchantments = level(stack, Enchantments.SHARPNESS) + level(stack, Enchantments.EFFICIENCY);
		return tier(path(stack)) + enchantments * 0.3 + (stack.isEnchanted() ? 0.2 : 0);
	}

	/** Abbautempo mit Effizienz. {@code getDestroySpeed} allein kennt nur das Material. */
	public static float miningSpeed(ItemStack stack, BlockState state) {
		float speed = stack.getDestroySpeed(state);
		int efficiency = level(stack, Enchantments.EFFICIENCY);
		return speed > 1f && efficiency > 0 ? speed + efficiency * efficiency + 1 : speed;
	}

	/** Passt das Item zur Einstellung "Nur mit" von KillAura und AutoClicker? */
	public static boolean matches(String weapon, ItemStack stack) {
		return switch (weapon) {
			case "Schwert" -> stack.is(ItemTags.SWORDS);
			case "Axt" -> stack.is(ItemTags.AXES);
			case "Mace" -> Smash.isMace(stack);
			case "Schwert/Axt/Mace" -> stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || Smash.isMace(stack);
			default -> true;
		};
	}
}
