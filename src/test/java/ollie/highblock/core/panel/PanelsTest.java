package ollie.highblock.core.panel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.junit.jupiter.api.Test;

/** Where panels end up. */
class PanelsTest {
	private static final Box SCREEN = new Box(0, 0, 900, 600);

	private static class TestPanel implements Panel {
		private final String id;
		private final PanelPosition position = new PanelPosition(6, 6);
		private int height = 60;
		private boolean visible = true;

		TestPanel(String id) {
			this.id = id;
		}

		@Override public String id() { return id; }
		@Override public String name() { return id; }
		@Override public PanelPosition position() { return position; }
		@Override public PanelPosition defaultPosition() { return new PanelPosition(6, 6); }
		@Override public boolean isVisible() { return visible; }
		@Override public int width() { return 100; }
		@Override public int height() { return height; }
		@Override public void draw(GuiGraphicsExtractor graphics, Mouse mouse) { }
		@Override public boolean click(double x, double y, int button) { return false; }
		@Override public void scroll(double x, double y, double up) { }
		@Override public void screenClosed() { }
		@Override public void openSettings() { }
	}

	private final Panels panels = new Panels();
	private final TestPanel a = add("a");
	private final TestPanel b = add("b");

	private TestPanel add(String id) {
		TestPanel panel = new TestPanel(id);
		panels.add(panel);
		return panel;
	}

	@Test
	void movesUpWhenThePanelAboveIsHidden() {
		b.position.copyFrom(PanelPosition.below("a"));
		assertEquals(new Box(6, 70, 100, 60), panels.box(b, SCREEN));
		assertEquals(64, panels.heightBelow(a));
		assertEquals(0, panels.heightBelow(b));
		a.visible = false;
		assertEquals(new Box(6, 10, 100, 60), panels.box(b, SCREEN));
	}

	@Test
	void hangsFromTheNearestPointAndStaysThereWhenTheWindowChanges() {
		panels.moveTo(a, 794, 534, SCREEN); // 6 from the right and the bottom.
		assertEquals(Anchor.BOTTOM_RIGHT, a.position.on);
		assertEquals(new Box(594, 334, 100, 60), panels.box(a, new Box(0, 0, 700, 400)));
		a.height = 100; // Grows upwards.
		assertEquals(new Box(794, 494, 100, 100), panels.box(a, SCREEN));

		panels.moveTo(a, 400, 250, SCREEN);
		assertEquals(Anchor.CENTRE, a.position.on);
		assertEquals(new Box(300, 150, 100, 100), panels.box(a, new Box(0, 0, 700, 400)));
	}

	@Test
	void aLongPanelHangsFromTheTopOrBottom() {
		a.height = 300;
		panels.moveTo(a, 6, 100, SCREEN);
		assertEquals(Anchor.TOP_LEFT, a.position.on);
		panels.moveTo(a, 6, 280, SCREEN);
		assertEquals(Anchor.BOTTOM_LEFT, a.position.on);
		panels.moveTo(a, 6, 150, SCREEN);
		assertEquals(Anchor.LEFT, a.position.on);
	}

	@Test
	void neverLeavesTheScreen() {
		panels.moveTo(a, -50, 9000, SCREEN);
		assertEquals(new Box(0, 540, 100, 60), panels.box(a, SCREEN));
		assertEquals(new Box(0, 0, 100, 60), panels.box(a, new Box(0, 0, 20, 20)));
	}

	/** GUI scales 2, 3 and 4 of a full HD screen, the smallest window, and one that is smaller than a panel. */
	@Test
	void staysOnEveryScreen() {
		for (Box screen : List.of(new Box(0, 0, 960, 540), new Box(0, 0, 640, 360), new Box(0, 0, 480, 270), new Box(0, 0, 320, 240), new Box(0, 0, 90, 40))) {
			for (Anchor anchor : Anchor.values()) {
				for (int far : new int[] {-2000, 0, 2000}) {
					a.position.on = a.position.own = anchor;
					a.position.x = a.position.y = far;
					b.position.copyFrom(PanelPosition.below("a"));
					for (TestPanel panel : List.of(a, b)) {
						Box box = panels.box(panel, screen);
						assertTrue(box.x() >= 0 && box.y() >= 0, "past the top left: " + box);
						assertTrue(box.width() > screen.width() || box.x() + box.width() <= screen.width(), box + " on " + screen);
						assertTrue(box.height() > screen.height() || box.y() + box.height() <= screen.height(), box + " on " + screen);
					}
				}
			}
		}
	}

	@Test
	void choosingAnAnchorDoesNotMoveIt() {
		panels.moveTo(a, 333, 222, SCREEN);
		for (Anchor anchor : Anchor.values()) {
			panels.setAnchor(a, anchor, SCREEN);
			assertEquals(new Box(333, 222, 100, 60), panels.box(a, SCREEN), anchor.label());
			assertFalse(a.position.autoAnchor);
		}
		panels.moveTo(a, 0, 0, SCREEN);
		assertEquals(Anchor.BOTTOM_RIGHT, a.position.on, "it changed an anchor I chose myself");
		panels.setAutoAnchor(a, true, SCREEN);
		assertEquals(Anchor.TOP_LEFT, a.position.on);
	}

	@Test
	void scalesAroundTheMouse() {
		panels.moveTo(a, 300, 300, SCREEN);
		panels.setScale(a, 200, 350, 330, SCREEN);
		assertEquals(new Box(250, 270, 200, 120), panels.box(a, SCREEN));
		panels.setScale(a, 999, 350, 330, SCREEN);
		assertEquals(200, a.position.scale());
		panels.setScale(a, 1, 350, 330, SCREEN);
		assertEquals(50, a.position.scale());
	}

	@Test
	void attachedPanelsMoveTogether() {
		panels.attach(b, a, SCREEN);
		assertEquals(new Box(6, 70, 100, 60), panels.box(b, SCREEN));
		panels.moveTo(a, 100, 100, SCREEN);
		assertEquals(new Box(100, 164, 100, 60), panels.box(b, SCREEN));
		a.height = 80;
		assertEquals(184, panels.box(b, SCREEN).y());
		assertEquals(List.of(), panels.possibleParents(a), "they would hang from each other");

		Box before = panels.box(b, SCREEN);
		panels.attach(b, null, SCREEN);
		assertEquals(before, panels.box(b, SCREEN));
	}

	@Test
	void aDamagedFileDoesNotHangTheGame() {
		a.position.parent = "b";
		b.position.parent = "a";
		assertNotNull(panels.box(a, SCREEN));
		a.position.parent = "gone";
		a.position.on = null;
		a.position.repair();
		assertEquals(new Box(6, 6, 100, 60), panels.box(a, SCREEN));
	}

	@Test
	void snapsCloseToTheEdgesAndTheMiddle() {
		assertEquals(6, LayoutEditor.snap(2, 100, 900));
		assertEquals(400, LayoutEditor.snap(397, 100, 900));
		assertEquals(794, LayoutEditor.snap(798, 100, 900));
		assertEquals(200, LayoutEditor.snap(200, 100, 900));
	}

	@Test
	void choicesGoRound() {
		List<Integer> chosen = new ArrayList<>();
		Choice last = new Choice("x", List.of("a", "b", "c"), 2, chosen::add);
		last.step(1);
		last.step(-1);
		new Choice("x", List.of("a", "b", "c"), 0, chosen::add).step(-1);
		assertEquals(List.of(0, 1, 2), chosen);
	}

	@Test
	void longNamesWrapByPixelsAndNotByLetters() {
		assertEquals(List.of("Fig Log"), PanelText.wrap("Fig Log", 118, text -> text.length() * 6));
		assertEquals(List.of("Common Foraging", "Wisdom Booster"), PanelText.wrap("Common Foraging Wisdom Booster", 118, text -> text.length() * 6));
		assertEquals(List.of("Common Foraging Wisdom Booster"), PanelText.wrap("Common Foraging Wisdom Booster", 118, text -> text.length() * 3));
		assertEquals(List.of("a", "Supercalifragilistic"), PanelText.wrap("a Supercalifragilistic", 50, text -> text.length() * 6));

		assertEquals(List.of("Fig Log"), PanelText.fit("Fig Log", 118, 2, text -> text.length() * 6));
		assertEquals(List.of("one two", "three..."), PanelText.fit("one two three four five", 48, 2, text -> text.length() * 6));
		assertEquals(List.of("Superc..."), PanelText.fit("Supercalifragilistic", 54, 2, text -> text.length() * 6));
		// Bold is wider, so it can need the second line sooner.
		assertEquals(2, PanelText.fit("Enchanted Fig Log", 110, 2, text -> text.length() * 7).size());
		assertEquals(1, PanelText.fit("Enchanted Fig Log", 110, 2, text -> text.length() * 6).size());
	}

	@Test
	void iconsAreAlwaysWholePixels() {
		assertEquals(16, ItemPicture.sizeAt(16, 1));
		assertEquals(12, ItemPicture.sizeAt(16, 0.75f));
		assertEquals(18, ItemPicture.sizeAt(16, 1.1f));
		assertEquals(24, ItemPicture.sizeAt(16, 1.5f));
	}

	@Test
	void aListScrollsOneLineAtATimeToItsVeryEnd() {
		List<Integer> linesOf = List.of(1, 2, 1, 2, 2, 1, 1, 2); // 12 lines
		assertEquals(List.of(new ScrolledList.Line(0, 0), new ScrolledList.Line(1, 0), new ScrolledList.Line(1, 1), new ScrolledList.Line(2, 0)),
				new ScrolledList(linesOf, 3, 99, 0).visible());
		Set<Integer> seen = new HashSet<>();
		for (int scrolled = 0; scrolled <= 20; scrolled++) {
			ScrolledList list = new ScrolledList(linesOf, 3, 99, scrolled);
			assertEquals(4, list.visible().size());
			assertEquals(Math.min(scrolled, 8), list.first());
			if (scrolled > 0 && scrolled <= 8) {
				assertEquals(new ScrolledList(linesOf, 3, 99, scrolled - 1).visible().subList(1, 4), list.visible().subList(0, 3));
			}
			list.visible().forEach(line -> seen.add(line.item()));
		}
		assertEquals(8, seen.size());
		assertEquals("5 more below", new ScrolledList(linesOf, 3, 99, 0).hint());
		assertEquals("2 above, 3 below", new ScrolledList(linesOf, 3, 99, 3).hint());
		assertEquals("5 more above", new ScrolledList(linesOf, 3, 99, 99).hint());

		ScrolledList all = new ScrolledList(List.of(1, 2), 10, 99, 5);
		assertEquals(3, all.height());
		assertEquals(0, all.first());
		assertNull(all.hint());
		assertEquals(2, new ScrolledList(List.of(1, 1, 2, 1), 10, 3, 0).itemsShown());
		assertEquals(1, new ScrolledList(List.of(2, 1), 10, -4, 0).itemsShown());
		assertEquals(0, new ScrolledList(List.of(), 10, 9, 0).height());
	}

}
