package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import ollie.highblock.core.ChatText;
import ollie.highblock.core.Moment;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** Fills in a gift's values and colours, and makes the lines for drops. */
public final class GiftText {
	public static final int MOST_STARS = 3;
	private static final List<Integer> GOLD = List.of(0xFFF27A, 0xFF9A1F);
	private static final int EMPTY_STAR = 0x555555;
	/** Hotter as the gift gets better, one for each number of stars. */
	private static final List<List<Integer>> COINS = List.of(List.of(0xF7EBC0, 0xE3CD84), List.of(0xFFE05A, 0xFFAA1F), List.of(0xFFC83A, 0xFF7A1F, 0xFF4538));
	private static final Map<String, Integer> COLORS = Map.of("white", 0xFFFFFF, "gray", 0xAAAAAA, "dark_gray", 0x555555, "red", 0xFF5555,
			"gold", 0xFFAA00, "yellow", 0xFFFF55, "green", 0x55FF55, "aqua", 0x55FFFF, "blue", 0x5555FF, "pink", 0xFF55FF);
	/** Rarer drops than this get a star. */
	static final double RARE_PERCENT = 1;
	/** With the name of a drop behind it. */
	private static final String HIDE = "/highblock hide ";

	/**
	 * @param coins  null if there are no prices
	 * @param guess  whether part of it is only what sellers ask, or the tree's size is only the average of that wood
	 * @param logs   how many logs the tree gave, or null if we don't know. Then they aren't in the coins either
	 * @param stars  how good it is, from 1 to 3
	 * @param trees  how many trees I felled in total, with this one
	 */
	public record Worth(Double coins, boolean guess, Double logs, int stars, int trees) {
	}

	private GiftText() {
	}

	public static List<Component> headline(String format, TreeGift gift, Worth worth, Style hypixelsHover) {
		HoverEvent hover = new HoverEvent.ShowText(details(gift, worth, hypixelsHover));
		return GiftFormat.render(format, name -> value(name, gift, worth), name -> color(name, gift, worth)).stream()
				.<Component>map(line -> line.copy().withStyle(style -> style.withHoverEvent(hover))).toList();
	}

	private static List<GiftFormat.Letter> value(String name, TreeGift gift, Worth worth) {
		String text = switch (name) {
			case "tree" -> gift.treeName();
			case "percent" -> percent(gift.cutPercent());
			case "coins" -> worth.coins() == null ? "?" : (worth.guess() ? "~" : "") + TrackerPanel.coins(worth.coins()) + (worth.logs() == null ? " + logs" : "");
			case "logs" -> worth.logs() == null ? "?" : String.format(Locale.ROOT, "%,d", Math.round(worth.logs()));
			case "rewards" -> gift.rewardCount() == null ? "?" : gift.rewardCount().toString();
			case "essence" -> gift.rewards().stream().filter(reward -> reward.name().equals("Forest Essence") && reward.amount() != null)
					.map(TreeGift.Reward::amount).findFirst().orElse("0");
			case "trees" -> String.format(Locale.ROOT, "%,d", worth.trees());
			default -> null;
		};
		if (text != null) return GiftFormat.letters(text, null, false);
		return name.equals("stars") ? stars(worth.stars()) : null;
	}

	private static List<GiftFormat.Letter> stars(int filled) {
		List<GiftFormat.Letter> stars = new ArrayList<>();
		for (int i = 0; i < MOST_STARS; i++) {
			int color = i < filled ? GiftFormat.between(GOLD, i / (MOST_STARS - 1.0)) : EMPTY_STAR;
			stars.add(new GiftFormat.Letter('★', color, false));
		}
		return stars;
	}

	private static List<Integer> color(String name, TreeGift gift, Worth worth) {
		return switch (name) {
			case "tree" -> tree(TreeType.fromName(gift.treeName()));
			case "coins" -> COINS.get(worth.stars() - 1);
			// Red, yellow, green.
			case "percent" -> List.of(GiftFormat.between(List.of(0xFF5555, 0xFFE14D, 0x55FF55), Math.clamp(gift.cutPercent() / 100, 0, 1)));
			case "stars" -> GOLD;
			default -> COLORS.containsKey(name) ? List.of(COLORS.get(name)) : null;
		};
	}

	private static List<Integer> tree(TreeType type) {
		return switch (type) {
			case MANGROVE -> List.of(0xFFA08A, 0xF0505A);
			case HELIX -> List.of(0xFFE3A1, 0xFF9F4A, 0xF0608A);
			case null, default -> List.of(0xC8F07A, 0x45C95A);
		};
	}

	private static Component details(TreeGift gift, Worth worth, Style hypixelsHover) {
		MutableComponent all = gray("Cut " + percent(gift.cutPercent()));
		all.append(gray("\n" + (worth.logs() == null ? "Logs not known yet: that needs a few whole trees of this wood"
				: String.format(Locale.ROOT, "About %,d logs (%.1f enchanted)", Math.round(worth.logs()), worth.logs() / TreeType.LOGS_PER_ENCHANTED))));
		if (worth.guess()) all.append(gray("\n~ is a guess: an asking price, or the usual size of this wood"));
		all.append(gray("\nStars: compared with your last gifts of this wood"));
		if (hypixelsHover.getHoverEvent() instanceof HoverEvent.ShowText popup) {
			all.append(Component.literal("\n\n").append(popup.value()));
		}
		return all;
	}

	private static MutableComponent gray(String text) {
		return Component.literal(text).withStyle(ChatFormatting.GRAY);
	}

	/** Made-up gifts, to see how a look turns out. */
	static List<Component> sample(String format) {
		TreeGift gift = new TreeGift(Moment.now(), "Fig", 100.0, 4, List.of(new TreeGift.Reward("Forest Essence", "12", null)), List.of(), List.of(), List.of());
		List<Component> lines = new ArrayList<>();
		lines.add(gray("Sample gifts, only you see this:"));
		lines.addAll(headline(format, gift, new Worth(38_000.0, false, 1768.0, 2, 27_271), Style.EMPTY));
		Worth withDye = new Worth(32_038_000.0, false, 1768.0, MOST_STARS, 27_272);
		lines.addAll(headline(format, gift, withDye, Style.EMPTY));
		lines.add(extra(Component.literal("Mango Dye").withColor(0xFFAA00).append(Component.literal(" (0.0001%)").withStyle(ChatFormatting.DARK_GRAY)), null));
		return lines;
	}

	static boolean isDye(String name) {
		return name.endsWith(" Dye");
	}

	/** A drop on a line of a gift. */
	record Drop(String name, double amount) {
	}

	/** Empty for a phantom, or a line we don't know. Some drops are there twice, the second time with "- " in front. */
	static Optional<Drop> dropOf(Component line) {
		TreeGift.Reward found = GiftParser.parseReward(ChatText.plain(line).strip().replaceFirst("^- ", ""));
		if (found.chancePercent() == null && GameItem.fromName(found.name()) == null && !isDye(found.name())) return Optional.empty();
		boolean plain = found.amount() != null && found.amount().matches("\\d[\\d,]*");
		return Optional.of(new Drop(found.name(), plain ? GiftParser.toDouble(found.amount()) : 1));
	}

	/**
	 * A bonus drop, a phantom, or a line we don't know. It stands below the sentence, not below the stars.
	 *
	 * @param drop its name, or null if this is no drop. A click then hides that drop from now on
	 */
	public static Component extra(Component line, String drop) {
		MutableComponent shown = Component.empty().withStyle(ChatFormatting.WHITE).append(line);
		if (drop != null && !isDye(drop)) {
			shown.withStyle(style -> style.withClickEvent(new ClickEvent.RunCommand(HIDE + drop)).withHoverEvent(new HoverEvent.ShowText(gray("Click if you don't want to hear about this drop"))));
		}
		return Component.literal("       » ").withStyle(style -> style.withColor(GOLD.getLast())).append(shown);
	}

	private static String percent(double percent) {
		return percent == Math.rint(percent) ? (int) percent + "%" : String.format(Locale.ROOT, "%.1f%%", percent);
	}
}
