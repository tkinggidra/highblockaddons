package ollie.highblock.core.highlight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class HighlightTest {
	private static final BlockPos HERE = new BlockPos(-5, 70, 3);

	@Test
	void sidesBetweenTwoBlocksAreLeftOut() {
		assertEquals(6, BlockFace.outside(Set.of(HERE)).size());
		assertEquals(10, BlockFace.outside(Set.of(HERE, HERE.above())).size());
	}

	@Test
	void theSimpleVersionHasNoLinesBetweenBlocks() {
		assertEquals(12, SimpleHighlights.corners(BlockFace.outside(Set.of(HERE))).size());
		// Two on top of each other: 4 lines at the bottom, 4 at the top, and 2 for each of the 4 long corners.
		assertEquals(16, SimpleHighlights.corners(BlockFace.outside(Set.of(HERE, HERE.above()))).size());
	}

	@Test
	void theOutlineGrowsWithTheScreen() {
		HighlightConfig config = new HighlightConfig();
		HighlightColors colors = new HighlightColors(0x40123456);
		float usual = config.style(colors, 1080).width();
		assertEquals(config.width, usual);
		assertEquals(usual * 2, config.style(colors, 2160).width());
		assertEquals(1, config.style(colors, 100).width()); // Never too thin to see.
	}

	@Test
	void theTintIsOpacityTimesStrength() {
		HighlightConfig config = new HighlightConfig();
		HighlightColors colors = new HighlightColors(0x64123456);
		assertEquals(0x64123456, config.style(colors, 1080).fill());
		config.fill = 300;
		assertEquals(0xFF123456, config.style(colors, 1080).fill());
		config.fill = 0;
		assertEquals(0x00123456, config.style(colors, 1080).fill());
	}

	@Test
	void theOutlineFollowsTheColourUnlessItHasItsOwn() {
		HighlightColors colors = new HighlightColors(0x40123456);
		assertEquals(0x123456, colors.outlineColor() & 0xFFFFFF);
		assertTrue(colors.outlineColor() >>> 24 > 200);
		colors.fill = "0:64:255:0:0";
		assertEquals(0xFF0000, colors.outlineColor() & 0xFFFFFF);
		colors.outline = "0:100:0:0:255";
		assertEquals(0xFF0000, colors.outlineColor() & 0xFFFFFF);
		colors.ownOutline = true;
		assertEquals(0x640000FF, colors.outlineColor());
	}

	@Test
	void resetPutsEverythingBack() {
		HighlightColors colors = new HighlightColors(0x40123456);
		colors.fill = "9:9:9:9:9";
		colors.outline = "8:8:8:8:8";
		colors.ownOutline = true;
		colors.reset.run();
		assertEquals(0x40123456, colors.fillColor());
		assertEquals(0x123456, colors.outlineColor() & 0xFFFFFF);
		HighlightConfig config = new HighlightConfig();
		config.fill = 0;
		config.width = 8;
		config.glow = 30;
		config.reset.run();
		assertEquals(100, config.fill);
		assertEquals(3, config.width);
		assertEquals(0, config.glow);
	}

	@Test
	void eachHighlightChoosesWhatShows() {
		HighlightConfig config = new HighlightConfig();
		HighlightColors colors = new HighlightColors(0x40123456);
		assertEquals(new HighlightStyle(0x40123456, 0xF2123456, 3, 0, "", 127, false), config.style(colors, 1080));
		colors.parts = HighlightParts.BORDER;
		colors.ownSize = true;
		colors.width = 5;
		colors.glow = 10;
		assertEquals(new HighlightStyle(0x00123456, 0xF2123456, 10, 20, "", 127, false), config.style(colors, 2160));
		colors.parts = HighlightParts.TINT;
		assertEquals(0, config.style(colors, 1080).width());
		assertTrue(config.style(colors, 1080).isVisible());
		colors.parts = HighlightParts.OFF;
		assertFalse(config.style(colors, 1080).isVisible());
	}

	@Test
	void aBrokenSettingIsRepaired() {
		HighlightConfig config = new HighlightConfig();
		config.fill = -5;
		config.width = 9999;
		config.glow = 9999;
		config.repair();
		assertEquals(0, config.fill);
		assertEquals(8, config.width);
		assertEquals(30, config.glow);
		config.width = Float.NaN;
		config.repair();
		assertEquals(3, config.width);

		for (String bad : new String[] {null, "", "red", "0:0:0:0", "0:0:0:0:256", "0:-1:0:0:0", "0:0:0:0:0:0", "99999999999:0:0:0:0", "#FFFFFF"}) {
			HighlightColors colors = new HighlightColors(0x40123456);
			colors.fill = bad;
			colors.outline = bad;
			colors.repair(() -> 0x40123456);
			assertEquals(0x40123456, colors.fillColor(), bad);
			colors.ownOutline = true;
			assertEquals(0x123456, colors.outlineColor() & 0xFFFFFF, bad);
		}
	}
}
