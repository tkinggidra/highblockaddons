package ollie.highblock.core.panel;

import java.util.Objects;

import com.google.gson.annotations.Expose;

/**
 * Where a panel is: one of its own points (own) hangs from a point (on) of the screen or of another panel, x and y
 * pixels away from it. So a panel that hangs from the right edge stays there when the window or the panel changes size.
 */
public class PanelPosition {
	public static final int MIN_SCALE = 50;
	public static final int MAX_SCALE = 200;
	public static final int SCALE_STEP = 10;

	/** The id of the panel it hangs from, or null for the screen. */
	@Expose
	String parent;
	@Expose
	Anchor on = Anchor.TOP_LEFT;
	@Expose
	Anchor own = Anchor.TOP_LEFT;
	@Expose
	int x;
	@Expose
	int y;
	/** In percent. */
	@Expose
	int scale = 100;
	/** Pick the nearest point of the screen whenever I move it. */
	@Expose
	boolean autoAnchor = true;

	/** For Gson. */
	PanelPosition() {
	}

	/** From the top left corner of the screen. */
	public PanelPosition(int x, int y) {
		this.x = x;
		this.y = y;
	}

	/** Right below another panel. */
	public static PanelPosition below(String parent) {
		PanelPosition position = new PanelPosition(0, Panels.GAP_WHEN_ATTACHED);
		position.parent = parent;
		position.on = Anchor.BOTTOM_LEFT;
		return position;
	}

	void copyFrom(PanelPosition other) {
		parent = other.parent;
		on = other.on;
		own = other.own;
		x = other.x;
		y = other.y;
		scale = other.scale;
		autoAnchor = other.autoAnchor;
	}

	boolean equalTo(PanelPosition other) {
		return Objects.equals(parent, other.parent) && on == other.on && own == other.own && x == other.x && y == other.y && scale == other.scale;
	}

	/** Someone may have edited the file, and Gson turns a name it doesn't know into null. */
	void repair() {
		if (on == null) on = Anchor.TOP_LEFT;
		if (own == null) own = Anchor.TOP_LEFT;
		scale = Math.clamp(scale, MIN_SCALE, MAX_SCALE);
	}

	public int scale() {
		return scale;
	}
}
