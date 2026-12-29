package ollie.highblock.core.menu;

import io.github.notenoughupdates.moulconfig.gui.GuiComponent;
import io.github.notenoughupdates.moulconfig.gui.editors.GuiOptionEditorAccordion;

/** A line with more lines folded away below it. */
final class FoldEditor extends GuiOptionEditorAccordion {
	private final LineComponent line;

	FoldEditor(MenuLine line) {
		super(line, line.number);
		this.line = new LineComponent(line, () -> (MenuScreen<?>) activeConfigGUI, this);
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
