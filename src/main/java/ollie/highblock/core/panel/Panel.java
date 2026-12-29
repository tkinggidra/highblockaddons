package ollie.highblock.core.panel;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Something on my screen. PanelHost shows it and passes the mouse on; the layout editor moves it. */
public interface Panel {
	/** Used in the settings file, so it must never change. */
	String id();

	/** Shown in the editor. */
	String name();

	PanelPosition position();

	/** Where it starts, and goes back to with Reset. */
	PanelPosition defaultPosition();

	/** Whether to show it now. The layout editor shows it anyway. */
	boolean isVisible();

	/** Before scaling. */
	int width();

	/** Before scaling. */
	int height();

	/**
	 * Draws it with its corner at 0,0 and without scaling.
	 *
	 * @param mouse where the mouse is on it, or null when it can't be used
	 */
	void draw(GuiGraphicsExtractor graphics, Mouse mouse);

	/** Returns false if there was nothing to click, so that the click can drag the panel instead. */
	boolean click(double x, double y, int button);

	void scroll(double x, double y, double up);

	/** The screen on which the mouse worked was closed. */
	void screenClosed();

	void openSettings();

	/** x and y are on the panel, before scaling. The others are on the screen, for popups. */
	record Mouse(double x, double y, int screenX, int screenY) {
	}
}
