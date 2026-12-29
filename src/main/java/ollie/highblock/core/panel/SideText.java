package ollie.highblock.core.panel;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Lines at the left of a chest menu. They stay beside it, and the panels go away for as long as it is open. */
public final class SideText {
	public record Line(String text, int color) {
	}

	private static final int MENU_WIDTH = 176;
	private static final int EDGE = 6;
	private static final int LINE = 11;
	/** With less room the letters get smaller. */
	private static final float GOOD_WIDTH = 130;
	private static final float LEAST_SCALE = 0.6f;

	private SideText() {
	}

	public static void draw(GuiGraphicsExtractor graphics, Screen screen, List<Line> lines) {
		if (lines.isEmpty()) return;
		PanelHost.makeRoom(screen);
		var font = Minecraft.getInstance().font;
		int room = room(screen.width);
		float scale = scale(room);
		graphics.pose().pushMatrix();
		graphics.pose().translate(EDGE, EDGE);
		graphics.pose().scale(scale, scale);
		int y = 0;
		for (Line line : lines) {
			for (FormattedCharSequence part : font.split(Component.literal(line.text()), Math.max(1, (int) (room / scale)))) {
				graphics.text(font, part, 0, y, line.color());
				y += LINE;
			}
		}
		graphics.pose().popMatrix();
	}

	/** Between the edge of the screen and the menu. */
	static int room(int screenWidth) {
		return Math.max(1, (screenWidth - MENU_WIDTH) / 2 - 2 * EDGE);
	}

	static float scale(int room) {
		return Math.clamp(room / GOOD_WIDTH, LEAST_SCALE, 1);
	}
}
