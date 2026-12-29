package ollie.highblock.features.foraging.helpers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ollie.highblock.core.panel.PanelStyle;
import ollie.highblock.features.foraging.PanelLine;

/**
 * The contest that runs now, as the sidebar tells it.
 *
 * @param left    such as "17m10s"
 * @param points  such as "194" or "1.2k", or null if I have none yet
 * @param bracket such as "COMMON", or null
 * @param next    such as "Uncommon", or null if there is nothing above it
 * @param missing points until the next one, such as "56", or null
 */
record Contest(String left, String points, String bracket, String next, String missing) {
	private static final Pattern TITLE = Pattern.compile("(Agatha|Miria)'s Contest ((?:\\d+m ?)?(?:\\d+s)?)");
	private static final Pattern POINTS = Pattern.compile("([A-Z]+) with ([\\d.,]+[kM]?)");
	private static final Pattern NEXT = Pattern.compile("(\\w+) requires \\+([\\d.,]+[kM]?)");
	/** From DIVINE on it says how far I am above that, and not what comes next. */
	private static final Pattern OVER = Pattern.compile("\\+([\\d.,]+)(k?) over (\\w+)");

	private static final int MYTHIC = 0xFF7AF5, DIVINE = 0x6FF0FF;

	/** Null if the sidebar says nothing about one. */
	static Contest read(List<String> sidebar) {
		String sister = null, left = null, points = null, bracket = null, next = null, missing = null;
		for (String line : sidebar) {
			Matcher title = TITLE.matcher(line.strip()), mine = POINTS.matcher(line.strip()), needs = NEXT.matcher(line.strip()), over = OVER.matcher(line.strip());
			if (title.matches() && !title.group(2).isBlank()) {
				sister = title.group(1);
				left = title.group(2).strip();
			}
			else if (left != null && mine.matches()) {
				bracket = mine.group(1);
				points = mine.group(2);
			} else if (left != null && needs.matches()) {
				next = needs.group(1);
				missing = needs.group(2);
			} else if (left != null && over.matches()) {
				Contests.Next above = Contests.above(sister, over.group(3), (int) Math.round(Double.parseDouble(over.group(1).replace(",", "")) * (over.group(2).isEmpty() ? 1 : 1000)));
				next = above == null ? null : above.name();
				missing = above == null ? null : String.format(Locale.ROOT, "%s%,d", over.group(2).isEmpty() ? "" : "~", above.missing());
			}
		}
		return left == null ? null : new Contest(left, points, bracket, next, missing);
	}

	/** The colour of a rarity, as on the profit panel. */
	private static int color(String bracket) {
		return switch (bracket.toUpperCase(Locale.ROOT)) {
			case "UNCOMMON" -> PanelStyle.UNCOMMON.first();
			case "RARE" -> PanelStyle.RARE.first();
			case "EPIC" -> PanelStyle.EPIC.first();
			case "LEGENDARY" -> PanelStyle.LEGENDARY.first();
			case "MYTHIC" -> MYTHIC;
			case "DIVINE" -> DIVINE;
			case "SPECIAL" -> PanelStyle.SPECIAL.first();
			default -> PanelLine.USUAL;
		};
	}

	/** Only once I have points: a contest that I don't take part in is no news. */
	List<PanelLine> lines() {
		List<PanelLine> lines = new ArrayList<>();
		if (points == null) return lines;
		lines.add(new PanelLine("Contest " + left, points + " " + bracket, color(bracket)));
		if (next != null) lines.add(new PanelLine("To " + next, "+" + missing, color(next)));
		return lines;
	}
}
