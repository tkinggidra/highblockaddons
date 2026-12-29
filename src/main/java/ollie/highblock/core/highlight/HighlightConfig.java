package ollie.highblock.core.highlight;

import com.google.gson.annotations.Expose;

import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorButton;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import net.minecraft.util.ARGB;

/** What all block highlights share, whatever their colours are. */
public class HighlightConfig {
	private static final int FILL = 100;
	static final float WIDTH = 3;
	private static final int SMOOTH = 6;

	@Expose
	@ConfigOption(name = "Colour strength", desc = "In percent. 0 leaves only the outlines")
	@ConfigEditorSlider(minValue = 0, maxValue = 300, minStep = 10)
	public int fill = FILL;

	@Expose
	@ConfigOption(name = "Outline width", desc = "In pixels on a screen of 1080 high")
	@ConfigEditorSlider(minValue = 1, maxValue = 8, minStep = 0.5f)
	public float width = WIDTH;

	@Expose
	@ConfigOption(name = "Glow", desc = "How far the outlines glow, in the same pixels. 0 is off")
	@ConfigEditorSlider(minValue = 0, maxValue = 30, minStep = 1)
	public int glow = 0;

	/**
	 * Holes between leaves smaller than about this many pixels don't get an outline. Not on the settings screen: lower gets
	 * messy behind leaves, and higher follows what is in front less exactly.
	 */
	@Expose
	public int smooth = SMOOTH;

	@ConfigOption(name = "Reset", desc = "Puts these back")
	@ConfigEditorButton(buttonText = "Reset")
	public transient Runnable reset = () -> {
		fill = FILL;
		width = WIDTH;
		glow = 0;
		smooth = SMOOTH;
	};

	/** Someone may have edited the file. */
	public void repair() {
		fill = Math.clamp(fill, 0, 300);
		width = Float.isNaN(width) ? WIDTH : Math.clamp(width, 1, 8);
		glow = Math.clamp(glow, 0, 30);
		smooth = Math.clamp(smooth, 1, 16);
	}

	/** In pixels of this screen. Not less on a small one: the lines around the block I look at don't get thinner there either. */
	int smoothReach(int screenHeight) {
		return Math.round(smooth * Math.max(1, screenHeight / 1080f));
	}

	public HighlightStyle style(HighlightColors colors, int screenHeight) {
		if (colors.parts == HighlightParts.OFF) return HighlightStyle.NOTHING;
		int tint = colors.fillColor();
		int opacity = Math.min(255, Math.round(ARGB.alpha(tint) * fill / 100f));
		float pixel = screenHeight / 1080f;
		boolean border = colors.parts.hasBorder();
		return new HighlightStyle(colors.parts.hasTint() ? ARGB.color(opacity, tint) : ARGB.color(0, tint), colors.outlineColor(),
				border ? Math.max(1, (colors.ownSize ? colors.width : width) * pixel) : 0, border ? (colors.ownSize ? colors.glow : glow) * pixel : 0,
				colors.picture, colors.pictureOpacity * 255 / 100, false);
	}
}
