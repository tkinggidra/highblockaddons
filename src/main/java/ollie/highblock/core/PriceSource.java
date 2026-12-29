package ollie.highblock.core;

/** Which price an item is worth. */
public enum PriceSource {
	/** What the best buy order pays right now. SkyHanni's "BZ Instant Sell" shows this same number. */
	INSTANT_SELL("Instant sell"),
	INSTANT_BUY("Instant buy"),
	NPC_SELL("NPC sell");

	private final String label;

	PriceSource(String label) {
		this.label = label;
	}

	/** Shown on the panels and the settings screen. */
	@Override
	public String toString() {
		return label;
	}
}
