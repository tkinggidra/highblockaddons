package ollie.highblock.core.panel;

/** Which text on the panels is bold. */
public enum BoldText {
	NUMBERS("Numbers"), EVERYTHING("Everything"), OFF("Off");

	private final String label;

	BoldText(String label) {
		this.label = label;
	}

	/** For the numbers that matter most: trees, coins and profit. */
	public boolean numbers() {
		return this != OFF;
	}

	/** For everything else. */
	public boolean rest() {
		return this == EVERYTHING;
	}

	@Override
	public String toString() {
		return label;
	}
}
