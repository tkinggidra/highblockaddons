package ollie.highblock.core;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** A key that does something once per press. The names shown in Options > Controls are in assets/highblock/lang. */
public class ToggleKey {
	public static final int NONE = InputConstants.UNKNOWN.getValue();
	private static final KeyMapping.Category CATEGORY =
			KeyMapping.Category.register(Identifier.fromNamespaceAndPath("highblock", "main"));

	private static final List<ToggleKey> ALL = new ArrayList<>();

	private final KeyMapping key;
	private final Supplier<String> action;
	private boolean wasDown;

	/** @param action does it, and returns the message to show me, or null for none */
	public ToggleKey(String name, int defaultKey, Supplier<String> action) {
		this.key = KeyMappingHelper.registerKeyMapping(new KeyMapping(name, defaultKey, CATEGORY));
		this.action = action;
		ALL.add(this);
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
	}

	private void tick(Minecraft client) {
		boolean clicked = false;
		while (key.consumeClick()) clicked = true;

		// A held key keeps clicking, which would switch back and forth. Only the first click counts.
		if (clicked && !wasDown && client.player != null) {
			String message = Guard.ask("the key " + key.getName(), null, action);
			if (message != null) client.player.sendOverlayMessage(Component.literal(message));
		}
		wasDown = key.isDown();
	}

	/** All keys that are set, such as "H Toggle Tree Highlight, U Show/Hide Tracker Panel". */
	public static String overview() {
		return ALL.stream().filter(one -> !one.key.isUnbound())
				.map(one -> one.keyName() + " " + Component.translatable(one.key.getName()).getString()).collect(Collectors.joining(", "));
	}

	/** Such as "H". */
	public String keyName() {
		return key.isUnbound() ? "None" : key.getTranslatedKeyMessage().getString();
	}

	/** The same as changing it in Options > Controls, which is also where it is saved. */
	public void change(InputConstants.Key chosen) {
		key.setKey(chosen);
		KeyMapping.resetMapping();
		Minecraft.getInstance().options.save();
	}
}
