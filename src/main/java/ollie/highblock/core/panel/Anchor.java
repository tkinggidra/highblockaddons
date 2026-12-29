package ollie.highblock.core.panel;

/** Nine points of a box. x and y say how far along it they are: 0 is left or top, 1 is right or bottom. */
public enum Anchor {
	TOP_LEFT("Top left", 0, 0), TOP("Top", 0.5, 0), TOP_RIGHT("Top right", 1, 0),
	LEFT("Left", 0, 0.5), CENTRE("Centre", 0.5, 0.5), RIGHT("Right", 1, 0.5),
	BOTTOM_LEFT("Bottom left", 0, 1), BOTTOM("Bottom", 0.5, 1), BOTTOM_RIGHT("Bottom right", 1, 1);

	private final String label;
	private final double x;
	private final double y;

	Anchor(String label, double x, double y) {
		this.label = label;
		this.x = x;
		this.y = y;
	}

	public String label() {
		return label;
	}

	public int xOn(Box box) {
		return box.x() + (int) Math.round(box.width() * x);
	}

	public int yOn(Box box) {
		return box.y() + (int) Math.round(box.height() * y);
	}

	/** The point for a box, by which third of the screen its middle is in. A big box gets an edge, unless it is centred. */
	public static Anchor nearest(Box box, Box screen) {
		int column = third(box.x(), box.width(), screen.width());
		int row = third(box.y(), box.height(), screen.height());
		return values()[row * 3 + column];
	}

	private static int third(int start, int size, int length) {
		double middle = start + size / 2.0;
		// Hanging from the centre, a panel that gets longer would also grow at the top. That looks odd on a long list.
		boolean centred = Math.abs(middle - length / 2.0) <= 1;
		if (size > length / 3 && !centred) return middle < length / 2.0 ? 0 : 2;
		return Math.clamp((int) (middle * 3 / Math.max(1, length)), 0, 2);
	}
}
