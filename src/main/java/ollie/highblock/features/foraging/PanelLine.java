package ollie.highblock.features.foraging;

/**
 * One line of text on a panel.
 *
 * @param color of the right side. Labels on the left all have the same colour
 */
public record PanelLine(String left, String right, int color) {
	/** The panel's own colour. */
	public static final int USUAL = -1;

	public PanelLine(String left, String right) {
		this(left, right, USUAL);
	}
}
