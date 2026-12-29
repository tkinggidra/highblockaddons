package ollie.highblock.features.foraging;

import java.util.regex.Pattern;

import ollie.highblock.core.Moment;

/**
 * Finds out which gift a "KARMA! Your Tree Gift contained double loot!" message is about. In my chat log it always
 * came right before the gift. If no gift follows, it must be about the one that just ended.
 */
public class Karma {
	/** The messages arrive together, and trees take seconds, so this can't reach a neighbouring tree's gift. */
	private static final long TOGETHER_MS = 200;

	// The wiki says "doubled", the game says "double".
	private static final Pattern MESSAGE = Pattern.compile("KARMA! Your Tree Gift contained doubled? loot!.*");

	/** When the message came, or null once a gift has claimed it. */
	private Moment seen;

	public void accept(String line, Moment now) {
		if (MESSAGE.matcher(line.strip()).matches()) seen = now;
	}

	/** Does the message belong to this gift, which came after it? */
	public boolean claimForNext(Moment giftAt) {
		if (seen == null) return false;
		long ms = giftAt.msSince(seen);
		return claimIf(ms >= 0 && ms <= TOGETHER_MS);
	}

	/** Does the message belong to this gift, which came before it? Only true once no other gift can follow. */
	public boolean claimForPrevious(Moment giftAt, Moment now) {
		if (seen == null || now.msSince(seen) <= TOGETHER_MS) return false;
		long ms = seen.msSince(giftAt);
		return claimIf(ms >= 0 && ms <= TOGETHER_MS);
	}

	private boolean claimIf(boolean belongs) {
		if (belongs) seen = null;
		return belongs;
	}
}
