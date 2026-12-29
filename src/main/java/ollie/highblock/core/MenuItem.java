package ollie.highblock.core;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;

/** The text of one item in a menu of Hypixel, without colours. */
public record MenuItem(String name, List<String> lore) {
	/** All items that say something. */
	public static List<MenuItem> in(AbstractContainerScreen<?> menu) {
		List<MenuItem> items = new ArrayList<>();
		for (Slot slot : menu.getMenu().slots) {
			var lore = slot.getItem().get(DataComponents.LORE);
			if (slot.getItem().isEmpty() || lore == null) continue;
			items.add(new MenuItem(ChatText.plain(slot.getItem().getHoverName()).strip(), lore.lines().stream().map(ChatText::plain).map(String::strip).toList()));
		}
		return items;
	}
}
