package ollie.highblock.features.foraging;

/** Colours for all highlights that go well together. After choosing one, every colour can still be changed. No set may have a Done colour like one of its others. */
public enum ColorSet {
	CLASSIC("Classic", 0xD63DFF, 0xFF4A1C, 0xFFAA1F, 0x55FF55, 0xFFFF55, 0xAAAAAA, 0xFF5555, 0x55FFFF, 0xC79A5B),
	ICE("Ice", 0x8CFF2E, 0xFF7A5C, 0xFFFFFF, 0x3C8CFF, 0x6FC3FF, 0xC4DCEB, 0x9A8CFF, 0x5FFFE1, 0xE0C9A0),
	PASTEL("Pastel", 0xA87BFF, 0xFF8F8F, 0xFFC9A3, 0xA8E6A1, 0xFFF0A3, 0xD5D5DD, 0xFFB0B8, 0xAEE3F5, 0xDCC29A),
	NEON("Neon", 0xFF3DF2, 0xFF1744, 0xFF8A00, 0x39FF14, 0xF6FF00, 0x8C9BFF, 0xFF2358, 0x00F0FF, 0xFFC46B),
	/** The colours of Okabe and Ito, which stay apart with the usual kinds of colour blindness. Done is a stronger blue than theirs, to stay further from grey. */
	COLOUR_BLIND("Colour-blind friendly", 0x2F6BFF, 0xD55E00, 0xE69F00, 0x009E73, 0xF0E442, 0xAAAAAA, 0xD55E00, 0xCC79A7, 0xB08D57);

	private final String text;
	private final int done;
	private final int notDone;
	private final int next;
	private final int[] trees;

	/** @param trees one for each TreeColor */
	ColorSet(String text, int done, int notDone, int next, int... trees) {
		this.text = text;
		this.done = done;
		this.notDone = notDone;
		this.next = next;
		this.trees = trees;
	}

	public int done() {
		return done;
	}

	public int notDone() {
		return notDone;
	}

	public int next() {
		return next;
	}

	public int tree(TreeColor color) {
		return trees[color.ordinal()];
	}

	/** The name on the settings screen. */
	@Override
	public String toString() {
		return text;
	}
}
