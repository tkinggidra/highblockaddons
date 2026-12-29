package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ollie.highblock.testing.RealMenus;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

class SweepTableTest {
	private static final Pattern FIRST = Pattern.compile("(\\d+) Sweep needed to cut 1 Log"), MORE = Pattern.compile("\\+(\\d+) Sweep per log until (\\d+) Logs.*");

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** Every number in our table against what Swoop's menus say. */
	@Test
	void sameAsSwoopsMenus() {
		for (TreeType type : List.of(TreeType.FIG, TreeType.MANGROVE, TreeType.HELIX)) {
			String wood = type.displayName() + " Tree ";
			int needed = 0, logs = 1;
			for (String text : RealMenus.item(wood + "Milestones", wood + "Sweep Breakdown").lore()) {
				String line = text.replaceAll("[^\\x20-\\x7e]", "").replaceAll(" +", " ").strip();
				Matcher first = FIRST.matcher(line), more = MORE.matcher(line);
				if (first.matches()) check(type, needed = Integer.parseInt(first.group(1)), 1);
				else if (more.matches()) for (; logs < Integer.parseInt(more.group(2)); ) check(type, needed += Integer.parseInt(more.group(1)), ++logs);
			}
			assertEquals(20, logs, wood);
		}
	}

	private static void check(TreeType type, int sweep, int logs) {
		assertEquals(logs, SweepTable.logs(type, sweep, SweepTable.toughness(type)), type + " with " + sweep);
		assertEquals(logs - 1, SweepTable.logs(type, sweep - 0.1, SweepTable.toughness(type)), type + " just below " + sweep);
	}

	/** Hits of mine where the falling toughness makes the difference. */
	@Test
	void aCutTreeIsLessTough() {
		assertEquals(20, SweepTable.logs(TreeType.MANGROVE, 1_034.24, 25));
		assertEquals(19, SweepTable.logs(TreeType.MANGROVE, 1_021.92, 18));
		assertEquals(14, SweepTable.logs(TreeType.HELIX, 1_039.74, 148));
		assertEquals(20, SweepTable.logs(TreeType.HELIX, 99_999, 0), "never more");
	}

	@Test
	void readsMySweepInTheTabList() {
		assertEquals(862, SweepTable.inTabList(RealMenus.screen(1).tab_list()));
		assertNull(SweepTable.inTabList(List.of("Foraging Fortune: 12")));
	}
}
