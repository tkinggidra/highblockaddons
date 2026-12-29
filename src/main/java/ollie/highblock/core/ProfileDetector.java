package ollie.highblock.core;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.client.Minecraft;

/**
 * Knows which of my SkyBlock profiles I'm on, such as "Papaya". Hypixel says so in chat when I join SkyBlock, and in the
 * tab list. Until then it is null: a guess would put wrong names in the files for good.
 */
public class ProfileDetector {
	private static final int CHECK_EVERY_TICKS = 20;
	private static final Pattern CHAT = Pattern.compile("You are playing on profile: (\\w+).*");
	private static final Pattern TAB = Pattern.compile("Profile: (\\w+).*");

	private String current;
	private int ticks;

	/** The name of the profile, or null if we don't know it. */
	public String current() {
		return current;
	}

	public void onMessage(String message) {
		Matcher chat = CHAT.matcher(message.strip());
		if (chat.matches()) current = chat.group(1);
	}

	public void tick(Minecraft client) {
		if (ticks++ % CHECK_EVERY_TICKS == 0) onTabList(TabList.lines(client));
	}

	void onTabList(List<String> lines) {
		for (String line : lines) {
			Matcher tab = TAB.matcher(line.strip());
			if (tab.matches()) current = tab.group(1);
		}
	}

	/** I left the server. */
	public void forget() {
		current = null;
	}
}
