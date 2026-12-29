package ollie.highblock.features.foraging;

/** Which numbers to show. */
public enum Period {
	TOTAL("Total"), SESSION("Session");

	private final String label;

	Period(String label) {
		this.label = label;
	}

	@Override
	public String toString() {
		return label;
	}
}
