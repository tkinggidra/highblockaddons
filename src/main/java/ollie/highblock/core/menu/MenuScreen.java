package ollie.highblock.core.menu;

import java.util.LinkedHashMap;

import io.github.notenoughupdates.moulconfig.Config;
import io.github.notenoughupdates.moulconfig.common.IMinecraft;
import io.github.notenoughupdates.moulconfig.gui.GuiOptionEditor;
import io.github.notenoughupdates.moulconfig.gui.MoulConfigEditor;
import io.github.notenoughupdates.moulconfig.processor.MoulConfigProcessor;
import io.github.notenoughupdates.moulconfig.processor.BuiltinMoulConfigGuis;
import io.github.notenoughupdates.moulconfig.processor.ProcessedCategory;

import ollie.highblock.core.KeyEditor;
import ollie.highblock.core.KeySetting;

/** Draws a Menu on MoulConfig's screen. */
public final class MenuScreen<T extends Config> extends MoulConfigEditor<T> {
	/** Makes MoulConfig's sliders, colours and so on, by the annotations of the field. */
	private static final class Editors<T extends Config> extends MoulConfigProcessor<T> {
		private Editors(T config) {
			super(config);
			BuiltinMoulConfigGuis.addProcessors(this);
			registerConfigEditor(KeySetting.class, (option, annotation) -> new KeyEditor(option));
		}

		private GuiOptionEditor of(MenuLine line) {
			GuiOptionEditor editor = createOptionGui(line, line.getField(), null);
			if (editor == null) throw new IllegalStateException("Nothing can draw " + line.getPath());
			return editor;
		}
	}

	/** The part of the screen where the lines of a page scroll. The same sums as in MoulConfig. */
	private record View(int left, int top, int right, int bottom) {
		private static View now(boolean wide) {
			IMinecraft game = IMinecraft.INSTANCE;
			int width = game.getScaledWidth(), height = game.getScaledHeight(), scale = game.getScaleFactor();
			int most = width - 100 / scale;
			int x = Math.min(most, 500);
			if (wide) x = Math.min((int) (x * 1.5f), most);
			int y = Math.min(height - 100 / scale, 400);
			int padding = 20 / Math.max(2, scale);
			int left = (width - x) / 2, top = (height - y) / 2;
			return new View(left + (int) (140 * (wide ? 1.25f : 1)) + 9 + padding, top + 49 + padding, left + x - 5 - padding, top + y - 5 - padding);
		}
	}

	private final Menu menu;

	private MenuScreen(Menu menu, LinkedHashMap<String, ProcessedCategory> pages, T config) {
		super(pages, config);
		this.menu = menu;
		setWide(true);
		setSearchFunction((editor, word) -> ((MenuLine) editor.getOption()).isFoundBy(word));
	}

	/** @param place a page, or a line as in Menu.find, or null for the first page */
	public static <T extends Config> MenuScreen<T> of(Menu menu, T config, String place) {
		Editors<T> editors = new Editors<>(config);
		LinkedHashMap<String, ProcessedCategory> pages = new LinkedHashMap<>();
		for (MenuPage page : menu.pages()) {
			pages.put(page.getIdentifier(), page);
			for (MenuLine line : page.lines()) {
				line.config = config;
				if (line.kind() == MenuLine.Kind.OTHER) line.editor = editors.of(line);
				else line.editor = line.children().isEmpty() ? new LineEditor(line) : new FoldEditor(line);
			}
		}
		MenuScreen<T> screen = new MenuScreen<>(menu, pages, config);
		if (place != null) screen.goTo(place);
		return screen;
	}

	/** At least the right page, if there is no such line. */
	void goTo(String place) {
		MenuLine line = menu.find(place);
		if (line != null) goToOption(line);
		else {
			MenuPage page = menu.page(place.split("/")[0]);
			if (page != null) setSelectedCategory(page);
		}
	}

	/** Whether a click there can be on a line. MoulConfig also asks lines that are scrolled out of sight. */
	boolean isInView(int mouseX, int mouseY) {
		View view = View.now(wide);
		return mouseX >= view.left && mouseX < view.right && mouseY > view.top && mouseY < view.bottom;
	}
}
