package ollie.highblock.features.foraging;

import com.google.gson.annotations.Expose;

import io.github.notenoughupdates.moulconfig.annotations.Accordion;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import ollie.highblock.core.highlight.HighlightColors;
import ollie.highblock.core.highlight.HighlightConfig;

import net.minecraft.util.ARGB;

/** The colours of everything we highlight, on the settings screen. */
public class ColorsPage {
	/** From 0 to 255. */
	/** It only shows for a moment, so I have to see it from the corner of my eye. */
	private static final int DONE_OPACITY = 150;
	/** A whole tree is big, and I only have to find it. */
	private static final int NEXT_OPACITY = 24;
	private static final int TREE_OPACITY = 128;

	/** The core draws every highlight with these, so they are saved outside of foraging. */
	public transient HighlightConfig style = new HighlightConfig();

	@Expose
	@ConfigOption(name = "Colour set", desc = "Ready-made colours. Choosing one replaces the colours of trees, Done and Next")
	@ConfigEditorDropdown
	public ColorSet set = ColorSet.CLASSIC;

	/** The set that the colours below come from. */
	private transient ColorSet used = set;

	@Expose
	@ConfigOption(name = "Done tree", desc = "You can leave it. Also its tag")
	@Accordion
	public HighlightColors done = new HighlightColors(doneColor(ColorSet.CLASSIC));

	@Expose
	@ConfigOption(name = "Not done tree", desc = "It was done but did not fall")
	@Accordion
	public HighlightColors notDone = new HighlightColors(notDoneColor(ColorSet.CLASSIC));

	@Expose
	@ConfigOption(name = "Best next tree", desc = "Also its tag")
	@Accordion
	public HighlightColors next = new HighlightColors(nextColor(ColorSet.CLASSIC));

	@Expose
	@ConfigOption(name = "Big figs", desc = "Also for all figs if Colour by size is off")
	@Accordion
	public HighlightColors bigFig = new HighlightColors(tree(ColorSet.CLASSIC, TreeColor.BIG_FIG));

	@Expose
	@ConfigOption(name = "Medium figs", desc = "Known medium trees")
	@Accordion
	public HighlightColors mediumFig = new HighlightColors(tree(ColorSet.CLASSIC, TreeColor.MEDIUM_FIG));

	@Expose
	@ConfigOption(name = "Small figs", desc = "Known small trees")
	@Accordion
	public HighlightColors smallFig = new HighlightColors(tree(ColorSet.CLASSIC, TreeColor.SMALL_FIG));

	@Expose
	@ConfigOption(name = "Mangroves", desc = "In Moonglade Marsh")
	@Accordion
	public HighlightColors mangrove = new HighlightColors(tree(ColorSet.CLASSIC, TreeColor.MANGROVE));

	@Expose
	@ConfigOption(name = "Helix trees", desc = "In Torrhus Canyon")
	@Accordion
	public HighlightColors helix = new HighlightColors(tree(ColorSet.CLASSIC, TreeColor.HELIX));

	@Expose
	@ConfigOption(name = "Trees of The Park", desc = "Known trees there")
	@Accordion
	public HighlightColors park = new HighlightColors(tree(ColorSet.CLASSIC, TreeColor.PARK));

	@Expose
	@ConfigOption(name = "Log looks", desc = "Makes the logs of your trees look like another block or your own picture")
	@Accordion
	public ForagingConfig.LooksPage looks = new ForagingConfig.LooksPage();

	private static int doneColor(ColorSet set) {
		return ARGB.color(DONE_OPACITY, set.done());
	}

	private static int notDoneColor(ColorSet set) {
		return ARGB.color(DONE_OPACITY, set.notDone());
	}

	private static int nextColor(ColorSet set) {
		return ARGB.color(NEXT_OPACITY, set.next());
	}

	private static int tree(ColorSet set, TreeColor color) {
		return ARGB.color(TREE_OPACITY, set.tree(color));
	}

	public HighlightColors of(TreeColor color) {
		return switch (color) {
			case BIG_FIG -> bigFig;
			case MEDIUM_FIG -> mediumFig;
			case SMALL_FIG -> smallFig;
			case MANGROVE -> mangrove;
			case HELIX -> helix;
			case PARK -> park;
		};
	}

	/** Call every tick. The settings screen only changes the field, so this is how we notice that I chose another set. */
	public void tick() {
		if (set == used) return;
		used = set;
		done.set(doneColor(set));
		notDone.set(notDoneColor(set));
		next.set(nextColor(set));
		for (TreeColor color : TreeColor.values()) of(color).set(tree(set, color));
	}

	/** Someone may have edited the file, and Gson doesn't fill in what is missing in a colour. */
	void repair() {
		if (set == null) set = ColorSet.CLASSIC;
		used = set;
		if (done == null) done = new HighlightColors(doneColor(set));
		if (notDone == null) notDone = new HighlightColors(notDoneColor(set));
		if (next == null) next = new HighlightColors(nextColor(set));
		if (bigFig == null) bigFig = new HighlightColors(tree(set, TreeColor.BIG_FIG));
		if (mediumFig == null) mediumFig = new HighlightColors(tree(set, TreeColor.MEDIUM_FIG));
		if (smallFig == null) smallFig = new HighlightColors(tree(set, TreeColor.SMALL_FIG));
		if (mangrove == null) mangrove = new HighlightColors(tree(set, TreeColor.MANGROVE));
		if (helix == null) helix = new HighlightColors(tree(set, TreeColor.HELIX));
		if (park == null) park = new HighlightColors(tree(set, TreeColor.PARK));
		done.repair(() -> doneColor(set));
		notDone.repair(() -> notDoneColor(set));
		next.repair(() -> nextColor(set));
		for (TreeColor color : TreeColor.values()) of(color).repair(() -> tree(set, color));
		if (looks == null) looks = new ForagingConfig.LooksPage();
		looks.repair();
	}
}
