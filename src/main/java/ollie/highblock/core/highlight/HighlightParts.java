package ollie.highblock.core.highlight;

/** What a highlight draws. */
public enum HighlightParts {
	BOTH("Border and tint"), BORDER("Only the border"), TINT("Only the tint"), OFF("Off");

	private final String text;

	HighlightParts(String text) {
		this.text = text;
	}

	boolean hasBorder() {
		return this == BOTH || this == BORDER;
	}

	boolean hasTint() {
		return this == BOTH || this == TINT;
	}

	/** Shown on the settings screen. */
	@Override
	public String toString() {
		return text;
	}
}
