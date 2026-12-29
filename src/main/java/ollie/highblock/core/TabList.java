package ollie.highblock.core;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

/** Reads the tab list. Hypixel fills it with fake players whose display names are the lines of text. */
public final class TabList {
	private TabList() {
	}

	public static List<String> lines(Minecraft client) {
		List<String> lines = new ArrayList<>();
		if (client.getConnection() == null) return lines;
		for (PlayerInfo entry : client.getConnection().getOnlinePlayers()) {
			Component name = entry.getTabListDisplayName();
			if (name != null) lines.add(ChatText.plain(name));
		}
		return lines;
	}
}
