package ollie.highblock.features.foraging.helpers;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which part of the tree to cut first, once per tree. If Swoop told us, before the first hit. If not, when Hypixel says in
 * chat that a hit counted for half.
 */
class StyleTip {
	private static final Pattern WRONG = Pattern.compile("Wrong Style: -\\d+% Sweep [\\d.,]+ Logs (.+?)!*");
	private static final long SHOW_MS = 2_000;

	private String tip;
	private long saidAt;
	private boolean said;

	/** I hit another tree than before. */
	void onNewTree() {
		said = false;
	}

	/**
	 * I look at a tree that I didn't hit yet.
	 *
	 * @param order such as "Trunk \u2192 Branches"
	 */
	void onAim(String order, long now) {
		tip = order;
		saidAt = now;
	}

	void onMessage(String line, long now) {
		Matcher wrong = WRONG.matcher(line);
		if (said || !wrong.matches()) return;
		said = true;
		tip = wrong.group(1);
		saidAt = now;
	}

	/** Such as "Cut the trunk first", or null. */
	String text(long now) {
		return tip == null || now - saidAt >= SHOW_MS ? null : tip;
	}
}
