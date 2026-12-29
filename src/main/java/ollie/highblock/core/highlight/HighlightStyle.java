package ollie.highblock.core.highlight;

/**
 * How a highlight is drawn.
 *
 * @param fill    the tint, with how strong it is in the alpha
 * @param edge    the outline, likewise
 * @param width   of the outline, in pixels. 0 for none
 * @param glow    how far the outline glows, in pixels
 * @param picture on the blocks: one of my own, "void" or "galaxy". Empty for none
 * @param opacity of the picture, from 0 to 255
 * @param throughWalls whether it also shows where something is in front. Not with a shader pack
 */
public record HighlightStyle(int fill, int edge, float width, float glow, String picture, int opacity, boolean throughWalls) {
	static final HighlightStyle NOTHING = new HighlightStyle(0, 0, 0, 0);

	public HighlightStyle(int fill, int edge, float width, float glow) {
		this(fill, edge, width, glow, "", 0, false);
	}

	/** The same one, but visible through everything. */
	public HighlightStyle seenThroughWalls() {
		return new HighlightStyle(fill, edge, width, glow, picture, opacity, true);
	}

	/** The same one, but fainter. */
	public HighlightStyle faded(float part) {
		return new HighlightStyle(faded(fill, part), faded(edge, part), width, glow, "", 0, throughWalls);
	}

	private static int faded(int color, float part) {
		return Math.round((color >>> 24) * Math.clamp(part, 0, 1)) << 24 | color & 0xFFFFFF;
	}

	/** Whether the outline or the tint shows. */
	boolean isVisible() {
		return fill >>> 24 > 0 || edge >>> 24 > 0 && width > 0;
	}
}
