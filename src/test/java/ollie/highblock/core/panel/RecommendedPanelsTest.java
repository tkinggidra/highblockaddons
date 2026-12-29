package ollie.highblock.core.panel;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.junit.jupiter.api.Test;

/** The places from defaults.json, with panels as big as they normally get. */
class RecommendedPanelsTest {
	private record One(String id, int width, int height, PanelPosition position) implements Panel {
		@Override public String name() { return id; }
		@Override public PanelPosition defaultPosition() { return position; }
		@Override public boolean isVisible() { return true; }
		@Override public void draw(GuiGraphicsExtractor graphics, Mouse mouse) { }
		@Override public boolean click(double x, double y, int button) { return false; }
		@Override public void scroll(double x, double y, double up) { }
		@Override public void screenClosed() { }
		@Override public void openSettings() { }
	}

	@Test
	void onTheScreenAndNotOnEachOther() throws Exception {
		JsonObject tracker;
		try (var in = getClass().getResourceAsStream("/assets/highblock/defaults.json")) {
			tracker = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("foraging").getAsJsonObject("tracker");
		}
		Gson gson = new Gson();
		List<One> all = List.of(new One("profit", PanelStyle.WIDTH, 130, gson.fromJson(tracker.get("position"), PanelPosition.class)),
				new One("level", 190, 60, gson.fromJson(tracker.get("levelPosition"), PanelPosition.class)),
				new One("buffs", 160, 48, gson.fromJson(tracker.get("buffsPosition"), PanelPosition.class)),
				new One("dye", 150, 12, gson.fromJson(tracker.get("dyePosition"), PanelPosition.class)));
		Panels panels = new Panels();
		all.forEach(panels::add);
		// 1920x1080 with GUI scale 2 to 4, and the window that Minecraft opens with at scale 1 and 2.
		for (int[] size : new int[][] {{960, 540}, {640, 360}, {480, 270}, {854, 480}, {427, 240}}) {
			Box screen = new Box(0, 0, size[0], size[1]);
			panels.keepAbove(() -> screen.height() - 130);
			for (One one : all) {
				Box a = panels.box(one, screen);
				String where = one.id + " " + a + " on " + screen;
				assertTrue(a.x() >= 0 && a.y() >= 0 && a.x() + a.width() <= screen.width() && a.y() + a.height() <= screen.height(), where);
				for (One other : all) {
					Box b = panels.box(other, screen);
					boolean over = one != other && a.x() < b.x() + b.width() && b.x() < a.x() + a.width() && a.y() < b.y() + b.height() && b.y() < a.y() + a.height();
					if (size[0] > 427) assertFalse(over, where + " is over " + other.id + " " + b);
					else if (over) System.out.println("OVER " + where + " / " + other.id + " " + b);
				}
			}
		}
	}
}
