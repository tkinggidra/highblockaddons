package ollie.highblock.features.foraging.levels;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * My foraging XP on one profile. The game tells the exact number now and then, above the hotbar. Between those we add
 * what the Tree Gifts say.
 */
class XpCounter {
	private static final Pattern BAR = Pattern.compile("\\+([\\d,.]+) Foraging \\(([\\d,.]+)/([\\d,.]+)([kKmM]?)\\)");
	/** Before this many trees, their average jumps around too much. */
	private static final int LEAST_TREES = 3;

	/** Null until something told us. */
	private Long total;
	/** Gifts since the last exact number. */
	private long fromGifts;
	private long gained;
	/** Whether the exact number we have is from this session, so that a new one shows what I really gained since. */
	private boolean exact;
	private int trees;

	/** @param known what we saved, or null */
	XpCounter(Long known) {
		total = known;
	}

	/** @return whether this was the line above the hotbar with my foraging XP */
	boolean onBar(String text) {
		Matcher bar = BAR.matcher(text);
		if (!bar.find()) return false;
		double size = switch (bar.group(4).toLowerCase(java.util.Locale.ROOT)) {
			case "k" -> 1e3;
			case "m" -> 1e6;
			default -> 1;
		};
		long now = ForagingLevels.totalOf((long) number(bar.group(2)), Math.round(number(bar.group(3)) * size));
		if (now < 0) return false;
		exactly(now, Math.round(number(bar.group(1))));
		return true;
	}

	/** @return whether that is more than we knew. The menu can be older than the last line above the hotbar */
	boolean onMenu(long now) {
		if (total != null && now <= total) return false;
		exactly(now, 0);
		return true;
	}

	/** @param sure the XP I gained just now, whatever we knew before */
	private void exactly(long now, long sure) {
		if (total != null && exact) gained += now - total;
		// The first one may include XP from when the mod wasn't there. Only this gain is new for sure.
		else if (fromGifts == 0) gained += sure;
		total = now;
		exact = true;
		fromGifts = 0;
	}

	void onGift(long xp) {
		trees++;
		gained += xp;
		if (total == null) return;
		total += xp;
		fromGifts += xp;
	}

	/** Only if we know nothing better. */
	void seed(long xp) {
		if (total == null) total = xp;
	}

	Long total() {
		return total;
	}

	/** This session. */
	long gained() {
		return gained;
	}

	/** This session, or 0 if we can't say yet. Most of it comes from the logs: the gift at the end is only a small part. */
	double perTree() {
		return trees < LEAST_TREES ? 0 : (double) gained / trees;
	}

	private static double number(String text) {
		return Double.parseDouble(text.replace(",", ""));
	}
}
