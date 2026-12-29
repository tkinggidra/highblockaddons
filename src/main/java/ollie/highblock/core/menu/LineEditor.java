package ollie.highblock.core.menu;

import io.github.notenoughupdates.moulconfig.gui.GuiComponent;
import io.github.notenoughupdates.moulconfig.gui.editors.ComponentEditor;

/** A line that is only a switch, a button or a text. */
final class LineEditor extends ComponentEditor {
	private final LineComponent line;

	LineEditor(MenuLine line) {
		super(line);
		this.line = new LineComponent(line, () -> (MenuScreen<?>) activeConfigGUI, null);
	}

	@Override
	public GuiComponent getDelegate() {
		return line;
	}

	@Override
	public int getHeight() {
		return line.getHeight();
	}
}
