package ollie.highblock.core.menu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.notenoughupdates.moulconfig.common.text.StructuredText;
import io.github.notenoughupdates.moulconfig.processor.ProcessedCategory;
import io.github.notenoughupdates.moulconfig.processor.ProcessedOption;

/** One page of the settings screen. */
public final class MenuPage implements ProcessedCategory {
	private final String id;
	private final String name;
	private final String description;
	private final List<MenuLine> top;
	/** The page that this one is below, or null. */
	private String parent;
	/** Every line, also the ones that are folded away, each right after the line it belongs to. */
	private final List<MenuLine> all = new ArrayList<>();
	private final Map<Integer, ProcessedOption> folds = new HashMap<>();

	/** @param id a short word, for links to this page */
	public MenuPage(String id, String name, String description, MenuLine... lines) {
		this.id = id;
		this.name = name;
		this.description = description;
		top = List.of(lines);
		for (MenuLine line : lines) add(line, -1);
	}

	private void add(MenuLine line, int parent) {
		line.page = this;
		line.parentNumber = parent;
		all.add(line);
		if (line.children().isEmpty()) return;
		line.number = folds.size();
		folds.put(line.number, line);
		for (MenuLine child : line.children()) add(child, line.number);
	}

	/** Shows it in the list only while that page or one below it is open. */
	public MenuPage under(String parentId) {
		parent = parentId;
		return this;
	}

	public String name() {
		return name;
	}

	/** The lines you see while everything is folded. */
	public List<MenuLine> top() {
		return top;
	}

	public List<MenuLine> lines() {
		return all;
	}

	@Override
	public String getIdentifier() {
		return id;
	}

	@Override
	public StructuredText getDisplayName() {
		return StructuredText.of(name);
	}

	@Override
	public StructuredText getDescription() {
		return StructuredText.of(description);
	}

	@Override
	public String getParentCategoryId() {
		return parent;
	}

	@Override
	public List<MenuLine> getOptions() {
		return all;
	}

	@Override
	public Map<Integer, ProcessedOption> getAccordionAnchors() {
		return folds;
	}

	@Override
	public String getDebugDeclarationLocation() {
		return id;
	}
}
