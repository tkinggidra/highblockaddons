package ollie.highblock.core.panel;

/** Every colour, size and distance of the panel. To change how it looks, start here. Distances are in GUI pixels. */
public final class PanelStyle {
	/** A line of text. */
	public static final int ROW_HEIGHT = 12;
	/** A line of the item list. A long name takes two. */
	public static final int LIST_LINE = 13;
	public static final int NAME_LINES = 2;
	public static final int ICON_SIZE = 13;
	/** From the icon to the name. */
	public static final int ICON_GAP = 4;
	/** Between the name, amount and coins columns. */
	public static final int COLUMN_GAP = 6;
	/** Above the rows, the profit and the settings. */
	public static final int SECTION_GAP = 5;
	/** The number of trees is this many times bigger than the other text. */
	public static final int TREES_SCALE = 2;
	// The columns always have these widths, so nothing moves while scrolling. A longer name goes on on a second line.
	public static final int NAME_WIDTH = 132;
	public static final int AMOUNT_WIDTH = 56;
	public static final int COINS_WIDTH = 50;
	public static final int WIDTH = ICON_SIZE + ICON_GAP + NAME_WIDTH + COLUMN_GAP + AMOUNT_WIDTH + COLUMN_GAP + COINS_WIDTH;
	/** From the longest label to its [value]. */
	public static final int VALUE_GAP = 6;

	// Rows with the same colour under each other step from the first shade towards the second, and then back.
	public static final Shades COMMON = new Shades(0xFFFFFF, 0xF5E3C4); // white to cream
	public static final Shades UNCOMMON = new Shades(0x5DFF6A, 0x5DFFC8); // green to teal
	public static final Shades RARE = new Shades(0x7A9BFF, 0x6FC3FF); // blue to sky, lighter than SkyBlock's own to stay readable
	public static final Shades EPIC = new Shades(0xD46BFF, 0xF07AE6); // purple to pink
	public static final Shades LEGENDARY = new Shades(0xFFB04A, 0xFF9166); // orange to coral
	public static final Shades SPECIAL = new Shades(0xFF6B6B, 0xFF8A7A); // red
	public static final Shades AMOUNT = new Shades(0xE9ECF3, 0xE9ECF3); // soft grey-white
	public static final Shades COINS = new Shades(0xFFD24A, 0xFFB648); // gold to orange
	public static final int TITLE = 0xFFFFFF;
	public static final int LABEL = 0xE0E4EE;
	/** One accent for each kind of number on the small panels. */
	public static final int FORTUNE = 0xFFB04A;
	public static final int LEVEL = 0x7FE0FF;
	public static final int WEIGHT = 0xFFE07A;
	public static final int CHOSEN = 0xFFE07A;
	/** How many steps it takes to get to the second shade. */
	private static final int STEPS = 4;

	/** The shadow is the text's own colour, turned this far around the colour wheel... */
	private static final float SHADOW_HUE_DEGREES = -24;
	/** ...and this much of its lightness. */
	private static final float SHADOW_LIGHTNESS = 0.17f;

	private PanelStyle() {
	}

	public record Shades(int first, int second) {
		/** @param repeat how many rows above this one have the same colour */
		public int at(int repeat) {
			int step = repeat % (2 * STEPS);
			if (step > STEPS) step = 2 * STEPS - step;
			return mix(first, second, step / (float) STEPS);
		}
	}

	static int mix(int from, int to, float part) {
		int color = 0;
		for (int shift = 16; shift >= 0; shift -= 8) {
			int a = from >> shift & 255;
			int b = to >> shift & 255;
			color |= Math.round(a + (b - a) * part) << shift;
		}
		return color;
	}

	/** With alpha, since that is how the game wants shadow colours. */
	public static int shadowOf(int rgb) {
		float r = (rgb >> 16 & 255) / 255f;
		float g = (rgb >> 8 & 255) / 255f;
		float b = (rgb & 255) / 255f;

		// To hue, saturation and lightness.
		float max = Math.max(r, Math.max(g, b));
		float min = Math.min(r, Math.min(g, b));
		float range = max - min;
		float lightness = (max + min) / 2;
		float saturation = range == 0 ? 0 : range / (1 - Math.abs(2 * lightness - 1));
		float hue = 0;
		if (range != 0) {
			if (max == r) hue = 60 * ((g - b) / range);
			else if (max == g) hue = 60 * ((b - r) / range + 2);
			else hue = 60 * ((r - g) / range + 4);
		}

		hue = (hue + SHADOW_HUE_DEGREES + 360) % 360;
		lightness *= SHADOW_LIGHTNESS;

		// And back.
		float strength = saturation * Math.min(lightness, 1 - lightness);
		return 0xFF000000 | channel(0, hue, lightness, strength) << 16
				| channel(8, hue, lightness, strength) << 8 | channel(4, hue, lightness, strength);
	}

	private static int channel(int offset, float hue, float lightness, float strength) {
		float k = (offset + hue / 30) % 12;
		return Math.round(255 * (lightness - strength * Math.max(-1, Math.min(1, Math.min(k - 3, 9 - k)))));
	}
}
