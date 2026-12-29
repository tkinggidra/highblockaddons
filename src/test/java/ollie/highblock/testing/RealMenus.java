package ollie.highblock.testing;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import com.google.gson.Gson;

import ollie.highblock.core.MenuItem;

/** Hypixel's own menus, as our menu dump helper wrote them on 29 December 2026. My co-op's names are left out, and I am "Me". */
public final class RealMenus {
	private record Menu(String title, List<MenuItem> items) {
	}

	/** @param tab_list only the part with text, not the players */
	public record Screen(List<String> sidebar, List<String> tab_list) {
	}

	private record All(List<Menu> menus, List<Screen> screens) {
	}

	private static final All ALL = new Gson().fromJson(new InputStreamReader(RealMenus.class.getResourceAsStream("/real-menus.json"), StandardCharsets.UTF_8), All.class);

	private RealMenus() {
	}

	public static List<MenuItem> items(String title) {
		return items(title, 0);
	}

	/** @param which if there are more with this title */
	public static List<MenuItem> items(String title, int which) {
		return ALL.menus().stream().filter(menu -> menu.title().equals(title)).skip(which).findFirst().orElseThrow().items().stream()
				.map(item -> new MenuItem(item.name().strip(), item.lore().stream().map(String::strip).toList())).toList();
	}

	public static MenuItem item(String title, String name) {
		return items(title).stream().filter(item -> item.name().equals(name)).findFirst().orElseThrow();
	}

	/** In the middle of a contest, and near the end of one. */
	public static Screen screen(int which) {
		return ALL.screens().get(which);
	}
}
