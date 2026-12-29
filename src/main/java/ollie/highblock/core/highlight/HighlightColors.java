package ollie.highblock.core.highlight;

import java.util.function.IntSupplier;
import java.util.regex.Pattern;

import com.google.gson.annotations.Expose;

import io.github.notenoughupdates.moulconfig.ChromaColour;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorButton;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorColour;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorText;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;

/** How one highlight looks, on the settings screen. Every highlight has one of these. A colour is saved the way MoulConfig does it: "rainbow speed:opacity:red:green:blue". */
public class HighlightColors {
	private static final int OUTLINE_OPACITY = 242;
	private static final int PICTURE = 50;
	private static final int DISTANCE = 128;
	private static final String NUMBER = "(25[0-5]|2[0-4]\\d|1?\\d?\\d)";
	private static final Pattern VALID = Pattern.compile(NUMBER + (":" + NUMBER).repeat(4));

	@Expose
	@ConfigOption(name = "Colour", desc = "The bar next to the wheel is brightness, the next one opacity. The last one makes it a moving rainbow")
	@ConfigEditorColour
	public String fill;

	@Expose
	@ConfigOption(name = "What shows", desc = "The border, the tint on the blocks, both, or nothing")
	@ConfigEditorDropdown
	public HighlightParts parts = HighlightParts.BOTH;

	@Expose
	@ConfigOption(name = "Own outline colour", desc = "Off: the outline has the same colour as the rest")
	@ConfigEditorBoolean
	public boolean ownOutline;

	@Expose
	@ConfigOption(name = "Outline colour", desc = "Needs the switch above")
	@ConfigEditorColour
	public String outline;

	@Expose
	@ConfigOption(name = "Own border size", desc = "Off: the same as all others")
	@ConfigEditorBoolean
	public boolean ownSize;

	@Expose
	@ConfigOption(name = "Border width", desc = "In pixels on a screen of 1080 high. Needs the switch above")
	@ConfigEditorSlider(minValue = 1, maxValue = 12, minStep = 0.5f)
	public float width = HighlightConfig.WIDTH;

	@Expose
	@ConfigOption(name = "Glow", desc = "How far the border glows, 0 is off. Needs the switch above")
	@ConfigEditorSlider(minValue = 0, maxValue = 30, minStep = 1)
	public int glow = 0;

	@Expose
	@ConfigOption(name = "Picture", desc = "Your own picture, void or galaxy on the blocks. Empty for none. The folder is under Looks > Log looks")
	@ConfigEditorText
	public String picture = "";

	@Expose
	@ConfigOption(name = "Picture opacity", desc = "In percent. Only for your own pictures")
	@ConfigEditorSlider(minValue = 5, maxValue = 100, minStep = 5)
	public int pictureOpacity = PICTURE;

	@Expose
	@ConfigOption(name = "Furthest", desc = "Hidden when you are further away than this, in blocks")
	@ConfigEditorSlider(minValue = 8, maxValue = 256, minStep = 8)
	public int distance = DISTANCE;

	@ConfigOption(name = "Reset", desc = "Back to how it came")
	@ConfigEditorButton(buttonText = "Reset")
	public transient Runnable reset = () -> { };

	/** For Gson. repair() fills in the rest. */
	private HighlightColors() {
	}

	/** @param argb the colour, with its opacity */
	public HighlightColors(int argb) {
		repair(() -> argb);
	}

	/**
	 * Someone may have edited the file, and MoulConfig can't handle a colour that isn't one.
	 *
	 * @param start what Reset goes back to
	 */
	public void repair(IntSupplier start) {
		int startArgb = start.getAsInt();
		if (fill == null || !VALID.matcher(fill).matches()) fill = text(startArgb);
		if (outline == null || !VALID.matcher(outline).matches()) outline = text(ARGB.color(OUTLINE_OPACITY, startArgb));
		if (parts == null) parts = HighlightParts.BOTH;
		width = Float.isNaN(width) ? HighlightConfig.WIDTH : Math.clamp(width, 1, 12);
		glow = Math.clamp(glow, 0, 30);
		if (picture == null) picture = "";
		pictureOpacity = Math.clamp(pictureOpacity, 5, 100);
		distance = Math.clamp(distance, 8, 256);
		reset = () -> {
			set(start.getAsInt());
			parts = HighlightParts.BOTH;
			ownSize = false;
			width = HighlightConfig.WIDTH;
			glow = 0;
			picture = "";
			pictureOpacity = PICTURE;
			distance = DISTANCE;
		};
	}

	/** Whether something there is close enough to show. */
	public boolean reaches(Vec3 at, Vec3 camera) {
		return at.distanceToSqr(camera) <= (double) distance * distance;
	}

	/** Only the colours. */
	public void set(int argb) {
		fill = text(argb);
		ownOutline = false;
		outline = text(ARGB.color(OUTLINE_OPACITY, argb));
	}

	private static String text(int argb) {
		return ChromaColour.special(0, ARGB.alpha(argb), argb);
	}

	/** Asked again every frame, as a rainbow keeps changing. */
	public int fillColor() {
		return ChromaColour.specialToChromaRGB(fill);
	}

	public int outlineColor() {
		return ownOutline ? ChromaColour.specialToChromaRGB(outline) : ARGB.color(OUTLINE_OPACITY, fillColor());
	}

	/** Without the opacity, for text. */
	public int textColor() {
		return fillColor() & 0xFFFFFF;
	}
}
