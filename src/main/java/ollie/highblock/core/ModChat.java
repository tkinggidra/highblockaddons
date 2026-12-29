package ollie.highblock.core;

import java.net.URI;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/** Messages from the mod itself, which only I see. */
public final class ModChat {
	private ModChat() {
	}

	public static void show(Component message) {
		Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(message);
	}

	/** With the mod's name in front, so it is clear who says it. */
	public static Component line(String text) {
		return Component.literal("[HighBlock] ").withStyle(ChatFormatting.GOLD).append(Component.literal(text).withStyle(ChatFormatting.GRAY));
	}

	/** Runs the command at a click. */
	public static MutableComponent button(String text, String command, String hover) {
		return Component.literal("[" + text + "]").withStyle(style -> style.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand(command))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
	}

	/** The game asks before it opens a link. */
	public static MutableComponent link(String text, String address) {
		return Component.literal("[" + text + "]").withStyle(style -> style.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.OpenUrl(URI.create(address)))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(address))));
	}

	/** @param place a line on the settings screen, as in Menu.find */
	public static MutableComponent settings(String place) {
		return button("settings", "/highblock settings " + place, "Opens its settings");
	}

	/** A command and what it does. Clicking it puts the command in the chat box. */
	public static Component command(String command, String what) {
		MutableComponent name = Component.literal(command).withStyle(style -> style.withColor(ChatFormatting.YELLOW)
				.withClickEvent(new ClickEvent.SuggestCommand(command))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to type it"))));
		return Component.literal("  ").append(name).append(Component.literal("  " + what).withStyle(ChatFormatting.GRAY));
	}
}
