package ollie.highblock.features.foraging;

/** How the Done signal shows that my hits will finish the tree. */
public enum DoneLook {
	TICK("Tick at the crosshair"), PULSE("Short flash of the tree"), TREE("Whole tree until it falls"), SOUND("Only the sound");

	private final String text;

	DoneLook(String text) {
		this.text = text;
	}

	/** Shown on the settings screen. */
	@Override
	public String toString() {
		return text;
	}
}
