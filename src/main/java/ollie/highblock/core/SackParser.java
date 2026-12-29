package ollie.highblock.core;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the items in a "[Sacks] +13,856 items, -13,760 items. (Last 30s.)" message. The amounts are in its popups:
 * <pre>
 * Added items:                                           Removed items:
 *  +86 Enchanted Fig Log (Enchanted Foraging Sack)        -13,760 Fig Log (Foraging Sack)
 *  +13,747 Fig Log (Foraging Sack)
 *  +22 Tender Wood (Foraging Sack)
 * </pre>
 * Here 13,760 logs were pressed into 86 enchanted ones, which is why the removed ones matter too.
 */
public final class SackParser {
	private static final Pattern ENTRY = Pattern.compile("([+-])(\\d[\\d,]*) (.+) \\([^()]*Sacks?\\)");

	private static final Pattern WINDOW = Pattern.compile("\\(Last (\\d+)s\\.?\\)");

	private SackParser() {
	}

	public static boolean isSackMessage(String message) {
		return message.strip().startsWith("[Sacks]");
	}

	/** How many seconds the message is about, or null if it doesn't say. */
	public static Integer seconds(String message) {
		Matcher window = WINDOW.matcher(message);
		return window.find() ? Integer.valueOf(window.group(1)) : null;
	}

	/** How many of one item were removed. */
	public static long removed(List<String> hoverLines, String item) {
		long removed = 0;
		for (String line : hoverLines) {
			Matcher entry = ENTRY.matcher(line.strip());
			if (entry.matches() && entry.group(1).equals("-") && entry.group(3).equals(item)) {
				removed += Long.parseLong(entry.group(2).replace(",", ""));
			}
		}
		return removed;
	}

	/** Every item in the popups, with how many were added minus how many were removed. Skips lines it doesn't know. */
	public static Map<String, Long> read(List<String> hoverLines) {
		Map<String, Long> changes = new HashMap<>();
		for (String line : hoverLines) {
			Matcher entry = ENTRY.matcher(line.strip());
			if (!entry.matches()) continue;
			long amount = Long.parseLong(entry.group(2).replace(",", ""));
			changes.merge(entry.group(3), entry.group(1).equals("-") ? -amount : amount, Long::sum);
		}
		return changes;
	}
}
