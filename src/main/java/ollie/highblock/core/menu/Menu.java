package ollie.highblock.core.menu;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * All pages of the settings screen, before anything is drawn.
 *
 * @param moved for older links: a page, and where to look now for what was on it
 */
public record Menu(List<MenuPage> pages, Map<String, List<String>> moved) {
	public Stream<MenuLine> lines() {
		return pages.stream().flatMap(page -> page.lines().stream());
	}

	/** What "Turn off all features" turns off. */
	public List<MenuLine> features() {
		return lines().filter(MenuLine::isFeature).toList();
	}

	/** Null if there is no such page. */
	public MenuPage page(String id) {
		MenuPage found = pages.stream().filter(page -> page.getIdentifier().equals(id)).findFirst().orElse(null);
		return found != null || !moved.containsKey(id) ? found : page(moved.get(id).getFirst());
	}

	/** @param place such as "trees/tags": the page and the field there, or its name on the screen. Null if there is no such line */
	public MenuLine find(String place) {
		String[] parts = place.split("/", 2);
		if (parts.length < 2) return null;
		return Stream.concat(Stream.of(parts[0]), moved.getOrDefault(parts[0], List.of()).stream()).map(page -> findExactly(page, parts[1])).filter(Objects::nonNull)
				.findFirst().orElse(null);
	}

	private MenuLine findExactly(String page, String line) {
		return lines().filter(one -> one.getCategory().getIdentifier().equals(page) && (one.getPath().equals(page + "/" + line) || one.name().equals(line))).findFirst().orElse(null);
	}
}
