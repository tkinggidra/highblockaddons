package ollie.highblock.features.foraging;

/** How to show Tree Gifts in chat. */
public enum GiftMessages {
	COMPACT("Compact"), FULL("Full"), HIDDEN("Hidden");

	private final String label;

	GiftMessages(String label) {
		this.label = label;
	}

	@Override
	public String toString() {
		return label;
	}
}
