package ollie.highblock.features.foraging;

/** Says once that Hypixel's Sweep Details are off, since the Done signal needs them. */
class SweepHint {
	static final String TEXT = "Turn on \"Sweep Details\" in /treegifts, so I can tell you when a tree is done. I can keep those messages short.";
	/** Trees without a single message. One could still be a tree that someone else cut. */
	private static final int TREES = 3;

	private final ForagingConfig.ChatPage config;
	private final Runnable save;
	private boolean seen;
	private int trees;

	SweepHint(ForagingConfig.ChatPage config, Runnable save) {
		this.config = config;
		this.save = save;
	}

	void onSweep() {
		seen = true;
	}

	/** @return whether to say it now. Then the setting goes off, so it is never said again */
	boolean onGift(TreeType type) {
		if (seen || !config.sweepHint || type == null || !type.givesGifts() || ++trees < TREES) return false;
		config.sweepHint = false;
		save.run();
		return true;
	}
}
