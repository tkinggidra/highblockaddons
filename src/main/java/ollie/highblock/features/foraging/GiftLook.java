package ollie.highblock.features.foraging;

/** The looks a compact Tree Gift can have in chat. Each is a format, the same as I can write myself. See GiftFormat. */
public enum GiftLook {
	STARS_FIRST("Stars first", "{stars} <color:gray>You cut</color> <gradient:percent:white><bold>{percent}</bold></gradient> <color:gray>of a</color>"
			+ " <gradient:tree><bold>{tree} Tree</bold></gradient> <color:gray>for</color> <gradient:coins><bold>{coins}</bold></gradient>"),
	SENTENCE("Sentence", "<gradient:tree><bold>♣ {tree} Tree!</bold></gradient> <color:gray>You cut</color> <color:percent>{percent}</color>"
			+ " <color:gray>for</color> <gradient:coins><bold>{coins}</bold></gradient> {stars}"),
	SHORT("Short", "<gradient:tree>♣ Cut <bold>{percent}</bold> of a <bold>{tree} Tree</bold></gradient> <gradient:coins><bold>+{coins}</bold></gradient> {stars}"),
	HELPED("You helped", "<gradient:tree>♣</gradient> <color:gray>You helped cut</color> <color:percent>{percent}</color> <color:gray>of a</color>"
			+ " <gradient:tree><bold>{tree} Tree!</bold></gradient> <gradient:coins><bold>+{coins}</bold></gradient> {stars}"),
	TWO_LINES("Two lines", "<gradient:tree>♣ You felled <bold>{percent}</bold> of a <bold>{tree} Tree!</bold></gradient>"
			+ "\\n   {stars} <gradient:coins><bold>{coins}</bold></gradient> <color:gray>with {logs} logs and {essence} essence</color>"),
	CUSTOM("Custom", null);

	private final String label;
	private final String format;

	GiftLook(String label, String format) {
		this.label = label;
		this.format = format;
	}

	/** Null for custom. */
	public String format() {
		return format;
	}

	@Override
	public String toString() {
		return label;
	}
}
