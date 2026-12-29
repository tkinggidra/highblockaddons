package ollie.highblock.features.foraging.levels;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ollie.highblock.features.foraging.TreeType;

/** Reads how many logs I collected, from the items in Hypixel's collection menus. */
final class CollectionReader {
	/**
	 * @param mine  false if it is the total of my whole co-op
	 * @param exact false if it is rounded, such as 55.2M
	 */
	record Collected(TreeType type, long logs, boolean mine, boolean exact) {
	}

	private static final Pattern NAME = Pattern.compile("(\\w+(?: \\w+)? Log)(?: [IVXLC]+)?");
	private static final Pattern TOTAL = Pattern.compile("Total [Cc]ollected: ([\\d,]+)");
	private static final String MEMBERS = "Co-op Contributions:";
	private static final Pattern MEMBER = Pattern.compile("(?:\\[[^]]+] )?(\\w+): ([\\d,.]+)([kMB]?)");

	private CollectionReader() {
	}

	/**
	 * In a co-op the menu gives the exact total of us all, and rounds what each of us did. The total without the others
	 * is much closer than my own rounded number: they usually have far less.
	 *
	 * @param me my name
	 */
	static Collected read(String itemName, List<String> lore, String me) {
		Matcher name = NAME.matcher(itemName.strip());
		TreeType type = name.matches() ? TreeType.fromName(name.group(1).substring(0, name.group(1).length() - " Log".length())) : null;
		if (type == null) return null;
		Long total = null;
		Double mine = null;
		double others = 0, rounding = 0;
		boolean members = false;
		for (String text : lore) {
			String line = text.strip();
			Matcher all = TOTAL.matcher(line), member = MEMBER.matcher(line);
			if (all.matches()) total = Long.parseLong(all.group(1).replace(",", ""));
			else if (line.equals(MEMBERS)) members = true;
			else if (members && member.matches()) {
				double size = size(member.group(3)), logs = Double.parseDouble(member.group(2).replace(",", "")) * size;
				if (member.group(1).equals(me)) {
					mine = logs;
					rounding = size == 1 ? 0 : size / 10;
				} else others += logs;
			}
		}
		if (mine == null) return total == null ? null : new Collected(type, total, !members, true);
		if (total == null || rounding == 0) return new Collected(type, Math.round(mine), true, rounding == 0);
		// Someone who left may still be in the total. Then my own number is the better one.
		return new Collected(type, Math.round(Math.clamp(total - others, mine - rounding, mine + rounding)), true, true);
	}

	private static double size(String letter) {
		return switch (letter) {
			case "k" -> 1e3;
			case "M" -> 1e6;
			case "B" -> 1e9;
			default -> 1;
		};
	}
}
