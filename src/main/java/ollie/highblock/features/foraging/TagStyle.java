package ollie.highblock.features.foraging;

import com.google.gson.annotations.Expose;

import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import net.minecraft.world.phys.Vec3;

/** How a text in the world looks, on the settings screen. Every tag has one of these. */
public class TagStyle {
	private static final int NO_LIMIT = 256;

	@Expose
	@ConfigOption(name = "Size", desc = "In percent")
	@ConfigEditorSlider(minValue = 30, maxValue = 300, minStep = 10)
	public int size = 100;

	@Expose
	@ConfigOption(name = "Background", desc = "How dark it is behind the text, in percent. 0 is none")
	@ConfigEditorSlider(minValue = 0, maxValue = 100, minStep = 5)
	public int background = 55;

	@Expose
	@ConfigOption(name = "Bold", desc = "Thick letters")
	@ConfigEditorBoolean
	public boolean bold = true;

	@Expose
	@ConfigOption(name = "Furthest", desc = "Hidden further away than this, in blocks. 256 is no limit")
	@ConfigEditorSlider(minValue = 8, maxValue = NO_LIMIT, minStep = 8)
	public int distance = NO_LIMIT;

	/** For Gson. */
	private TagStyle() {
	}

	public TagStyle(int size, int background, boolean bold, int distance) {
		this.size = size;
		this.background = background;
		this.bold = bold;
		this.distance = distance;
	}

	/** The usual tag, at this size. */
	public static TagStyle ofSize(int size) {
		return new TagStyle(size, 55, true, NO_LIMIT);
	}

	/** Someone may have edited the file. */
	public void repair() {
		size = Math.clamp(size, 30, 300);
		background = Math.clamp(background, 0, 100);
		distance = Math.clamp(distance, 8, NO_LIMIT);
	}

	boolean reaches(Vec3 at, Vec3 camera) {
		return distance >= NO_LIMIT || at.distanceTo(camera) <= distance;
	}
}
