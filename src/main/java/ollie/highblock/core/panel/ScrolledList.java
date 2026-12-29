package ollie.highblock.core.panel;

import java.util.ArrayList;
import java.util.List;

/**
 * Works out which lines of a list to show. An item can have more than one line, when its name is long. It scrolls by
 * line and not by item, so everything always moves by the same distance, and the list is always equally high.
 */
public class ScrolledList {
	/** @param part 0 for the first line of an item */
	public record Line(int item, int part) {
	}

	private final List<Line> lines = new ArrayList<>();
	private final int items;
	private final int itemsShown;
	private final int height;
	private final int first;

	/**
	 * @param linesOf  how many lines each item has
	 * @param maxItems to show before scrolling
	 * @param maxLines that fit on the screen. At least one item is always shown
	 * @param scrolled how many lines I scrolled down
	 */
	public ScrolledList(List<Integer> linesOf, int maxItems, int maxLines, int scrolled) {
		items = linesOf.size();
		int shown = 0;
		int high = 0;
		for (int item = 0; item < items; item++) {
			for (int part = 0; part < linesOf.get(item); part++) lines.add(new Line(item, part));
			if (shown == item && item < maxItems && (item == 0 || lines.size() <= maxLines)) {
				shown++;
				high = lines.size();
			}
		}
		itemsShown = shown;
		height = high;
		first = Math.clamp(scrolled, 0, lines.size() - height);
	}

	public List<Line> visible() {
		return lines.subList(first, first + height);
	}

	/** In lines. The same wherever I scroll. */
	public int height() {
		return height;
	}

	/** How many lines I scrolled down, but never past the end. */
	public int first() {
		return first;
	}

	/** How many items fit before I scroll. */
	public int itemsShown() {
		return itemsShown;
	}

	/** What there is to scroll to, such as "4 above, 8 below". Null if everything fits. */
	public String hint() {
		if (height == lines.size()) return null;
		int above = visible().getFirst().item();
		int below = items - 1 - visible().getLast().item();
		if (above == 0) return below == 0 ? "" : below + " more below";
		return below == 0 ? above + " more above" : above + " above, " + below + " below";
	}
}
