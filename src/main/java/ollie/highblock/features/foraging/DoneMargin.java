package ollie.highblock.features.foraging;

import java.util.List;
import java.util.function.Consumer;

import com.google.gson.JsonObject;

/**
 * How much more than just enough my hits should take before a tree counts as done. It learns from how each green tree
 * ended: every miss makes it later, every proven hit a tiny bit earlier. The steps are so that it settles where
 * about 1 in 100 is wrong.
 */
class DoneMargin {
	enum Ending {
		/** It fell in time, and no later hit of mine helped. */
		RIGHT,
		/** It fell in time, but I kept hitting it. That proves nothing. */
		HELPED,
		/** It didn't fall in time. */
		WRONG
	}

	private static final double START = 1.25;
	private static final double LEAST = 1.1;
	private static final double MOST = 3;
	private static final double LATER = 0.25;
	private static final double EARLIER = LATER / 99;
	private static final int LOGS = 2;

	private final Consumer<JsonObject> save;
	private double times = START;

	/** @param lines how it went before */
	DoneMargin(List<JsonObject> lines, Consumer<JsonObject> save) {
		this.save = save;
		for (JsonObject line : lines) {
			if (!line.has("ending") || !line.get("ending").isJsonPrimitive()) continue;
			String ending = line.get("ending").getAsString();
			for (Ending known : Ending.values()) {
				if (known.name().toLowerCase().equals(ending)) learn(known);
			}
		}
	}

	private void learn(Ending ending) {
		times = switch (ending) {
			case RIGHT -> Math.max(LEAST, times - EARLIER);
			case HELPED -> times;
			case WRONG -> Math.min(MOST, times + LATER);
		};
	}

	/** @param msSinceDone how long after the green it fell, or how long we waited */
	void add(Ending ending, TreeWatcher.Watched tree, long msSinceDone, long epochMs) {
		JsonObject line = new JsonObject();
		line.addProperty("at_ms", epochMs);
		line.addProperty("tree_type", tree.tree().type().key());
		line.addProperty("tree_size", tree.size());
		line.addProperty("left", tree.left());
		line.addProperty("ms_since_done", msSinceDone);
		line.addProperty("margin", Math.round(times * 1000) / 1000.0);
		line.addProperty("ending", ending.name().toLowerCase());
		save.accept(line);
		learn(ending);
	}

	/** @param needed how many logs still have to go */
	boolean isEnough(int expected, double needed) {
		return expected >= needed * times + LOGS;
	}

	double times() {
		return times;
	}
}
