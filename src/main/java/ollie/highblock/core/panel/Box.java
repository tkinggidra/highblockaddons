package ollie.highblock.core.panel;

/** A rectangle, in GUI pixels. */
public record Box(int x, int y, int width, int height) {
	public boolean contains(double pointX, double pointY) {
		return pointX >= x && pointX < x + width && pointY >= y && pointY < y + height;
	}

	/** Moved as little as possible to fit on the screen. If it is too big, its top left corner is what you see. */
	public Box inside(Box screen) {
		return new Box(Math.clamp(x, 0, Math.max(0, screen.width - width)),
				Math.clamp(y, 0, Math.max(0, screen.height - height)), width, height);
	}
}
