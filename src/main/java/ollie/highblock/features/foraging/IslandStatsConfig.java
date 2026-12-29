package ollie.highblock.features.foraging;

import com.google.gson.annotations.Expose;

import io.github.notenoughupdates.moulconfig.annotations.Accordion;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorButton;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorText;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import net.minecraft.world.phys.Vec3;

/** The settings page of the texts next to Agatha and in Torrhus Canyon. */
public class IslandStatsConfig {
	private static final String FIG = "-650.5 / 90 / -2.5", MANGROVE = "-646.5 / 90 / -4.5", HELIX = "-652.5 / 99 / 218.5";

	@Expose
	@ConfigOption(name = "Island stats", desc = "Text next to Agatha and in Torrhus Canyon: what each wood gave you. With a ~: also trees from before this mod")
	@ConfigEditorBoolean
	public boolean show = true;

	@Expose
	@ConfigOption(name = "Island stats", desc = "What each wood gave you")
	@Accordion
	public TagStyle tag = look();

	@Expose
	@ConfigOption(name = "Place of the fig text", desc = "x / y / z of the ground below it. Empty for none")
	@ConfigEditorText
	public String fig = FIG;

	@ConfigOption(name = "Fig text here", desc = "Puts it where you stand now")
	@ConfigEditorButton(buttonText = "Here")
	public transient Runnable figHere = () -> { };

	@Expose
	@ConfigOption(name = "Place of the mangrove text", desc = "In Moonglade Marsh")
	@ConfigEditorText
	public String mangrove = MANGROVE;

	@ConfigOption(name = "Mangrove text here", desc = "Puts it where you stand now")
	@ConfigEditorButton(buttonText = "Here")
	public transient Runnable mangroveHere = () -> { };

	@Expose
	@ConfigOption(name = "Place of the helix text", desc = "In Torrhus Canyon")
	@ConfigEditorText
	public String helix = HELIX;

	@ConfigOption(name = "Helix text here", desc = "Puts it where you stand now")
	@ConfigEditorButton(buttonText = "Here")
	public transient Runnable helixHere = () -> { };

	@ConfigOption(name = "Reset places", desc = "Back to Agatha and the middle of the canyon")
	@ConfigEditorButton(buttonText = "Reset")
	public transient Runnable reset = () -> {
		fig = FIG;
		mangrove = MANGROVE;
		helix = HELIX;
	};

	/** Like Hypixel's own texts: thin letters, and only when you are near. */
	private static TagStyle look() {
		return new TagStyle(100, 25, false, 32);
	}

	/** Someone may have edited the file. */
	void repair() {
		if (tag == null) tag = look();
		tag.repair();
		if (fig == null) fig = FIG;
		if (mangrove == null) mangrove = MANGROVE;
		if (helix == null) helix = HELIX;
	}

	/** Null if this wood has none, or if what I typed is no place. */
	Vec3 place(TreeType type) {
		String text = switch (type) {
			case FIG -> fig;
			case MANGROVE -> mangrove;
			case HELIX -> helix;
			default -> "";
		};
		String[] parts = text.strip().split("[\\s/,]+");
		if (parts.length != 3) return null;
		try {
			return new Vec3(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]), Double.parseDouble(parts[2]));
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
