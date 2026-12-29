package ollie.highblock.features.foraging;

import com.google.gson.annotations.Expose;

import io.github.notenoughupdates.moulconfig.annotations.Accordion;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import ollie.highblock.core.highlight.HighlightColors;

/** The settings page of the border around the logs that my next hit takes. */
public class SweepAreaConfig {
	/** Only a border, so no opacity. */
	private static final int COLOR = 0x0055E0FF;

	@Expose
	@ConfigOption(name = "Sweep border", desc = "Outlines the logs your next hit takes, from your Sweep")
	@ConfigEditorBoolean
	public boolean show = false;

	@Expose
	@ConfigOption(name = "Sweep border", desc = "More opacity also tints the logs")
	@Accordion
	public HighlightColors color = new HighlightColors(COLOR);

	/** In 0.0.26 these were here. Null once they are taken over: now they belong to every highlight. */
	@Expose
	public Float width;
	@Expose
	public Integer glow;
	@Expose
	public String picture;
	@Expose
	public Integer pictureOpacity;

	/** Someone may have edited the file. */
	void repair() {
		if (color == null) color = new HighlightColors(COLOR);
		color.repair(() -> COLOR);
		if (width != null && glow != null && (width != 3 || glow != 0)) {
			color.ownSize = true;
			color.width = width;
			color.glow = glow;
		}
		if (picture != null) color.picture = picture;
		if (pictureOpacity != null) color.pictureOpacity = pictureOpacity;
		width = null;
		glow = null;
		picture = null;
		pictureOpacity = null;
		color.repair(() -> COLOR);
	}
}
