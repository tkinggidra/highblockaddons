package ollie.highblock.features.foraging.helpers;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** When my axe ability is ready again. How long it takes is learned from chat: it differs per ability and with my gear. */
class AxeTimers {
	private static final Pattern USED = Pattern.compile("You used your (.+) Axe Ability!");
	private static final Pattern READY = Pattern.compile("(.+) is now available!");
	/** What I had in my old chat logs. Only until I used it once. */
	private static final long USUAL_MS = 118_000;
	/** Anything shorter was a reset. */
	private static final long LEAST_MS = 5_000;

	private final Map<String, Long> learned = new HashMap<>();
	private String ability;
	private long usedAt;
	private boolean ready;

	void onMessage(String line, long now) {
		Matcher used = USED.matcher(line);
		if (used.matches()) {
			ability = used.group(1);
			usedAt = now;
			ready = false;
			return;
		}
		Matcher available = READY.matcher(line);
		if (ability == null || ready || !available.matches() || !available.group(1).equals(ability)) return;
		ready = true;
		if (now - usedAt >= LEAST_MS) learned.put(ability, now - usedAt);
	}

	/** Such as "Axe Toss: 34s", or null if I didn't use one yet. */
	String text(long now) {
		if (ability == null) return null;
		long left = learned.getOrDefault(ability, USUAL_MS) - (now - usedAt);
		if (ready) return ability + ": ready";
		return ability + ": " + (left > 0 ? (left + 999) / 1000 + "s" : "soon");
	}
}
