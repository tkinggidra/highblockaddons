package ollie.highblock.core.panel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.stream.Stream;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The panels as they start: under each other, above the chat, and not over the crosshair. */
class PanelRoomTest {
	private static final class TestPanel implements Panel {
		private final String id;
		private final int width;
		private final PanelPosition start;
		private final PanelPosition position = new PanelPosition(0, 0);
		private int height = 30;
		private boolean visible = true;

		TestPanel(String id, int width, PanelPosition start) {
			this.id = id;
			this.width = width;
			this.start = start;
			position.copyFrom(start);
		}

		@Override public String id() { return id; }
		@Override public String name() { return id; }
		@Override public PanelPosition position() { return position; }
		@Override public PanelPosition defaultPosition() { return start; }
		@Override public boolean isVisible() { return visible; }
		@Override public int width() { return width; }
		@Override public int height() { return height; }
		@Override public void draw(GuiGraphicsExtractor graphics, Mouse mouse) { }
		@Override public boolean click(double x, double y, int button) { return false; }
		@Override public void scroll(double x, double y, double up) { }
		@Override public void screenClosed() { }
		@Override public void openSettings() { }
	}

	private final Panels panels = new Panels();
	private final TestPanel profit = new TestPanel("profit", PanelStyle.WIDTH, new PanelPosition(6, 6));
	private final TestPanel level = new TestPanel("level", 200, PanelPosition.below("profit"));
	private final TestPanel buffs = new TestPanel("buffs", 160, PanelPosition.below("level"));
	private final TestPanel dye = new TestPanel("dye", 150, PanelPosition.below("buffs"));
	private final List<TestPanel> all = List.of(profit, level, buffs, dye);

	@BeforeEach
	void add() {
		all.forEach(panels::add);
	}

	/** A 1920x1080 window. The chat is 90 high and starts 40 above the bottom. */
	private static Box screen(int guiScale) {
		return new Box(0, 0, 1920 / guiScale, 1080 / guiScale);
	}

	private void chatOn(Box screen) {
		panels.keepAbove(() -> screen.height() - 130);
	}

	@Test
	void neverOverEachOtherTheChatOrTheCrosshair() {
		for (int guiScale = 2; guiScale <= 4; guiScale++) {
			Box screen = screen(guiScale);
			chatOn(screen);
			// Few and many lines on each panel. The list of the first one has its own limit.
			for (int[] heights : new int[][]{{70, 24, 12, 12}, {100, 48, 84, 12}, {130, 48, 40, 12}}) {
				for (int i = 0; i < 4; i++) all.get(i).height = heights[i];
				String when = "GUI scale " + guiScale + ", " + heights[2];
				List<Box> boxes = all.stream().map(panel -> panels.box(panel, screen)).toList();
				for (int i = 1; i < 4; i++) assertTrue(boxes.get(i).y() >= boxes.get(i - 1).y() + boxes.get(i - 1).height(), when);
				assertTrue(boxes.getLast().y() + boxes.getLast().height() <= screen.height() - 130, when + " " + boxes);
				assertTrue(boxes.stream().allMatch(box -> box.x() + box.width() < screen.width() / 2), when);
			}
		}
	}

	@Test
	void isAsBigAsUsualWhenThereIsRoom() {
		chatOn(screen(2));
		assertTrue(all.stream().allMatch(panel -> panels.scale(panel, screen(2)) == 1));
		chatOn(screen(4));
		profit.height = 100;
		assertTrue(panels.scale(profit, screen(4)) < 1);
		Stream.of(level, buffs, dye).forEach(panel -> panel.visible = false);
		assertTrue(panels.scale(profit, screen(4)) > 0.8, "only what shows counts");
	}

	@Test
	void staysWhereIPutItAndAsBigAsItWas() {
		Box screen = screen(4);
		chatOn(screen);
		profit.height = 200;
		level.position.copyFrom(new PanelPosition(100, 200));
		assertEquals(new Box(100, 200, 200, 30), panels.box(level, screen));
		assertEquals(1, panels.scale(buffs, screen), "this one hangs from it");
		assertTrue(panels.box(profit, screen).height() <= 140 - 6, "nobody moved this one, so it still makes room for the chat");
		profit.position.copyFrom(new PanelPosition(20, 6));
		assertEquals(new Box(20, 6, PanelStyle.WIDTH, 200), panels.box(profit, screen));
	}

	@Test
	void keepsItsSizeWhenIStartToMoveIt() {
		Box screen = screen(4);
		chatOn(screen);
		profit.height = 150;
		Box before = panels.box(profit, screen), beforeLevel = panels.box(level, screen);
		panels.moveTo(profit, before.x() + 3, before.y(), screen);
		assertEquals(before.width(), panels.box(profit, screen).width(), 3);
		assertEquals(beforeLevel.height(), panels.box(level, screen).height(), 1);
		panels.reset(profit);
		all.forEach(panels::reset);
		assertEquals(before, panels.box(profit, screen));
	}

	@Test
	void textBesideAMenuNeverReachesIt() {
		for (int guiScale = 2; guiScale <= 4; guiScale++) {
			int width = screen(guiScale).width();
			assertTrue(6 + SideText.room(width) < (width - 176) / 2);
		}
		assertEquals(1, SideText.scale(SideText.room(screen(4).width())));
		assertTrue(SideText.scale(SideText.room(320)) < 1);
	}
}
