package ollie.highblock.features.foraging;

/** How to show sweep details in chat. */
public enum SweepMessages {
	FULL("Full"), COMPACT("Compact"), HIDDEN("Hidden");

	private final String label;

	SweepMessages(String label) {
		this.label = label;
	}

	public SweepMessages next() {
		return values()[(ordinal() + 1) % values().length];
	}

	@Override
	public String toString() {
		return label;
	}
}
