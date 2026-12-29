package ollie.highblock.features.foraging.levels;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/** Looks like Hypixel's own message for a skill level, which stops at 57. Where that lists rewards, this says how the level went. */
final class LevelUpMessage {
	/**
	 * How a level went.
	 *
	 * @param whole  false if we only counted a part of it, as the mod was installed halfway
	 * @param weight my weight now, or null if we don't know it
	 * @param gained how much weight this level gave, or null
	 * @param toNext the XP for the level after it
	 */
	record Stats(int trees, long chopMs, boolean whole, Double weight, Double gained, long toNext) {
	}

	private static final String BAR = "\u25AC".repeat(64);
	private static final int[] VALUES = {100, 90, 50, 40, 10, 9, 5, 4, 1};
	private static final String[] LETTERS = {"C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};

	private LevelUpMessage() {
	}

	static List<Component> lines(int level, Stats stats) {
		List<Component> lines = new ArrayList<>();
		lines.add(bar());
		lines.add(Component.literal("  ").append(part("SKILL LEVEL UP ", ChatFormatting.AQUA, ChatFormatting.BOLD)).append(part("Foraging ", ChatFormatting.DARK_AQUA))
				.append(part(roman(level - 1) + "\u279C", ChatFormatting.DARK_GRAY)).append(part(roman(level), ChatFormatting.DARK_AQUA)));
		lines.add(Component.empty());
		lines.add(Component.literal("  ").append(part("THIS LEVEL", ChatFormatting.GREEN, ChatFormatting.BOLD)));
		if (stats.weight() != null) {
			String gained = stats.gained() == null || stats.gained() < 0.005 ? "" : String.format(Locale.ROOT, " (+%.2f)", stats.gained());
			lines.add(line(String.format(Locale.ROOT, "%,.2f", stats.weight()) + gained, ChatFormatting.GOLD, "Foraging Weight"));
		}
		String atLeast = stats.whole() ? "" : "at least ";
		lines.add(line(atLeast + String.format(Locale.ROOT, "%,d", stats.trees()), ChatFormatting.GREEN, stats.trees() == 1 ? "tree" : "trees"));
		lines.add(line(atLeast + time(stats.chopMs()), ChatFormatting.AQUA, "of chopping"));
		lines.add(line(Levels.shorten(stats.toNext()), ChatFormatting.DARK_AQUA, "XP to Foraging " + roman(level + 1)));
		lines.add(bar());
		return lines;
	}

	/** Says whose message it is, if I ever wonder. */
	private static Component bar() {
		return part(BAR, ChatFormatting.DARK_AQUA, ChatFormatting.BOLD)
				.withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(Component.literal("From HighBlock Addons. Only you see this."))));
	}

	private static Component line(String value, ChatFormatting color, String what) {
		return Component.literal("   ").append(part("+", ChatFormatting.DARK_GRAY)).append(part(value, color)).append(part(" " + what, ChatFormatting.GRAY));
	}

	private static MutableComponent part(String text, ChatFormatting... styles) {
		return Component.literal(text).withStyle(styles);
	}

	private static String time(long ms) {
		long minutes = ms / 60_000;
		return minutes >= 60 ? minutes / 60 + "h " + minutes % 60 + "m" : minutes + "m";
	}

	/** Hypixel writes levels like this. */
	static String roman(int number) {
		StringBuilder roman = new StringBuilder();
		for (int i = 0; i < VALUES.length; i++) {
			for (; number >= VALUES[i]; number -= VALUES[i]) roman.append(LETTERS[i]);
		}
		return roman.toString();
	}
}
