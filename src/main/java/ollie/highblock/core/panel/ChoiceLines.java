package ollie.highblock.core.panel;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Draws choices in one or more columns, and handles the mouse on them. The tracker and the layout editor both use it. */
public class ChoiceLines {
	/** Longer lists don't get a popup, since it would cover too much. */
	private static final int MAX_POPUP = 10;

	/** Where a choice was drawn. */
	private record Line(Box box, Choice choice) {
	}

	private final int columns;
	private final List<Line> lines = new ArrayList<>();

	public ChoiceLines(int columns) {
		this.columns = columns;
	}

	public void clear() {
		lines.clear();
	}

	public int height(int choices) {
		return Math.ceilDiv(choices, columns) * PanelStyle.ROW_HEIGHT;
	}

	public void draw(GuiGraphicsExtractor graphics, Font font, List<Choice> choices, int x, int y, int width, Panel.Mouse mouse) {
		draw(graphics, font, choices, x, y, width, mouse, false);
	}

	/** Fills the columns row by row: the first choices are next to each other. */
	public void draw(GuiGraphicsExtractor graphics, Font font, List<Choice> choices, int x, int y, int width, Panel.Mouse mouse, boolean bold) {
		lines.clear();
		int columnWidth = width / columns;
		for (int column = 0; column < columns; column++) {
			int labels = 0;
			for (int i = column; i < choices.size(); i += columns) {
				if (!choices.get(i).options().isEmpty()) labels = Math.max(labels, PanelText.width(font, choices.get(i).label(), bold));
			}
			for (int i = column; i < choices.size(); i += columns) {
				Box box = new Box(x + column * columnWidth, y - 2 + i / columns * PanelStyle.ROW_HEIGHT, columnWidth, PanelStyle.ROW_HEIGHT);
				lines.add(new Line(box, choices.get(i)));
				drawLine(graphics, font, choices.get(i), box, labels + PanelStyle.VALUE_GAP, mouse, bold);
			}
		}
	}

	private static void drawLine(GuiGraphicsExtractor graphics, Font font, Choice choice, Box box, int valueAt, Panel.Mouse mouse,
			boolean bold) {
		boolean hovered = mouse != null && box.contains(mouse.x(), mouse.y());
		PanelText.left(graphics, font, choice.label(), box.x(), box.y() + 2, hovered ? PanelStyle.TITLE : PanelStyle.LABEL, bold);
		if (choice.options().isEmpty()) return;
		PanelText.left(graphics, font, "[" + choice.options().get(choice.chosen()) + "]", box.x() + valueAt, box.y() + 2, PanelStyle.CHOSEN, bold);
		if (hovered && choice.options().size() <= MAX_POPUP) drawPopup(graphics, font, choice, mouse);
	}

	/** Shows all options of the line under the mouse. */
	private static void drawPopup(GuiGraphicsExtractor graphics, Font font, Choice choice, Panel.Mouse mouse) {
		List<Component> popup = new ArrayList<>();
		for (int i = 0; i < choice.options().size(); i++) {
			boolean chosen = i == choice.chosen();
			popup.add(PanelText.styled((chosen ? "> " : "  ") + choice.options().get(i), chosen ? PanelStyle.CHOSEN : PanelStyle.LABEL, false));
		}
		graphics.setComponentTooltipForNextFrame(font, popup, mouse.screenX(), mouse.screenY());
	}

	private Choice at(double x, double y) {
		return lines.stream().filter(line -> line.box.contains(x, y)).map(Line::choice).findFirst().orElse(null);
	}

	/** Left goes to the next option, right to the one before. Returns whether there was a line there. */
	public boolean click(double x, double y, int button) {
		Choice choice = at(x, y);
		if (choice == null) return false;
		if (button == InputConstants.MOUSE_BUTTON_LEFT) choice.step(1);
		if (button == InputConstants.MOUSE_BUTTON_RIGHT && !choice.options().isEmpty()) choice.step(-1);
		return true;
	}

	/** Returns whether there was a line there. */
	public boolean scroll(double x, double y, double up) {
		Choice choice = at(x, y);
		if (choice == null) return false;
		if (!choice.options().isEmpty()) choice.step(up > 0 ? -1 : 1);
		return true;
	}

	/** Where the line with this label is, or null. For the game test. */
	public Box find(String label) {
		return lines.stream().filter(line -> line.choice.label().equals(label)).map(Line::box).findFirst().orElse(null);
	}
}
