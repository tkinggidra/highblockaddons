package ollie.highblock.core.panel;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A small panel of text lines. It only draws: what the lines say comes from somewhere else. No lines, no panel. */
public class TextPanel implements Panel {
	/** @param color of the right side */
	public record Line(String left, String right, int color) {
	}

	private static final int LEAST_WIDTH = 100;
	private static final int GAP = 12;

	private final String id;
	private final String name;
	private final PanelPosition position;
	private final PanelPosition start;
	private final BooleanSupplier shown;
	private final Supplier<List<Line>> source;
	private final Supplier<BoldText> bold;
	private final Runnable openSettings;
	private List<Line> lines = List.of();

	/**
	 * @param position where it is, from the settings
	 * @param start    where it goes back to with Reset
	 * @param shown    whether it may show now
	 */
	public TextPanel(String id, String name, PanelPosition position, PanelPosition start, BooleanSupplier shown, Supplier<List<Line>> source, Supplier<BoldText> bold, Runnable openSettings) {
		this.id = id;
		this.name = name;
		this.position = position;
		this.start = start;
		this.shown = shown;
		this.source = source;
		this.bold = bold;
		this.openSettings = openSettings;
	}

	/** Call every tick. The text is made here, and not for every frame. */
	public void tick() {
		lines = shown.getAsBoolean() || LayoutEditor.isOpen() ? source.get() : List.of();
	}

	/** In the layout editor an empty panel shows its name, so there is something to move. */
	private List<Line> lines() {
		return lines.isEmpty() ? List.of(new Line(name, "", PanelStyle.TITLE)) : lines;
	}

	@Override
	public String id() {
		return id;
	}

	@Override
	public String name() {
		return name;
	}

	@Override
	public PanelPosition position() {
		return position;
	}

	@Override
	public PanelPosition defaultPosition() {
		return start;
	}

	@Override
	public boolean isVisible() {
		return shown.getAsBoolean() && !lines.isEmpty();
	}

	@Override
	public int width() {
		Font font = Minecraft.getInstance().font;
		int widest = LEAST_WIDTH;
		for (Line line : lines()) {
			int right = line.right().isEmpty() ? 0 : GAP + PanelText.width(font, line.right(), bold.get().numbers());
			widest = Math.max(widest, PanelText.width(font, line.left(), bold.get().rest()) + right);
		}
		return widest;
	}

	@Override
	public int height() {
		return lines().size() * PanelStyle.ROW_HEIGHT;
	}

	@Override
	public void draw(GuiGraphicsExtractor graphics, Mouse mouse) {
		Font font = Minecraft.getInstance().font;
		int width = width(), y = 0;
		for (Line line : lines()) {
			PanelText.left(graphics, font, line.left(), 0, y, PanelStyle.LABEL, bold.get().rest());
			PanelText.right(graphics, font, line.right(), width, y, line.color(), bold.get().numbers());
			y += PanelStyle.ROW_HEIGHT;
		}
	}

	@Override
	public boolean click(double x, double y, int button) {
		return false;
	}

	@Override
	public void scroll(double x, double y, double up) {
	}

	@Override
	public void screenClosed() {
	}

	@Override
	public void openSettings() {
		openSettings.run();
	}
}
