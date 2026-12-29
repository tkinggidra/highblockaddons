package ollie.highblock.features.foraging.helpers;

import java.util.regex.Pattern;

/** Messages of Hypixel that say nothing new. */
class ChatNoise {
	private static final Pattern TOO_TOUGH = Pattern.compile("The toughness of this tree is way too high!");
	static final String REGROWING = "You cannot damage a tree while it is regenerating!";
	private static final Pattern BUFF = Pattern.compile("New day! Your (?:Lottery|Beekeeper) buff changed!|New buff: .+");
	private static final long AGAIN_MS = 60_000;

	private Long toughAt;
	/** "New buff" could also be about something else, unless it comes right after the line that says whose it is. */
	private boolean buffNext;

	/** @return whether to hide this message */
	boolean hides(String message, HelpersConfig config, boolean foraging, long now) {
		String line = message.strip();
		if (TOO_TOUGH.matcher(line).matches()) {
			boolean again = toughAt != null && now - toughAt < AGAIN_MS;
			if (!again) toughAt = now;
			return again && config.hideTooTough;
		}
		if (line.equals(REGROWING)) return config.hideRegrowing;
		if (!BUFF.matcher(line).matches()) return false;
		boolean first = line.startsWith("New day!");
		boolean ours = first || buffNext;
		buffNext = first;
		return ours && config.hideBuffsElsewhere && !foraging;
	}
}
