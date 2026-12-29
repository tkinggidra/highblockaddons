package ollie.highblock.core;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Finds what to draw for an item, by name. The looks are in a file inside the mod. Most of them
 * only name one of Hypixel's models, so a texture pack that replaces that model also changes the panel.
 */
public class ItemIcons {
	private static final int CHECK_MODELS_EVERY_TICKS = 100;

	private final JsonObject looks;
	private final Map<String, Item> standIns;
	private final Map<String, ItemStack> found = new HashMap<>();
	private int ticks;

	/**
	 * @param file     inside the mod, such as "/assets/highblock/icons.json"
	 * @param standIns a Minecraft item that looks a bit like it, by name. Used when Hypixel's model is missing
	 */
	public ItemIcons(String file, Map<String, Item> standIns) {
		this.looks = read(file);
		this.standIns = standIns;
	}

	public void tick() {
		// I may have switched texture packs, so look again now and then.
		if (++ticks % CHECK_MODELS_EVERY_TICKS == 0) found.clear();
	}

	public ItemStack get(Minecraft client, String name) {
		// On the title screen, when someone opens the layout editor from there. Reading an item needs the lists a world comes with.
		if (client.level == null) return new ItemStack(standIns.getOrDefault(name, Items.PAPER));
		return found.computeIfAbsent(name, key -> find(client, key));
	}

	private ItemStack find(Minecraft client, String name) {
		JsonElement look = looks.get(name);
		if (look == null) return new ItemStack(Items.PAPER);

		var ops = client.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
		ItemStack stack = ItemStack.CODEC.parse(ops, look).resultOrPartial().orElseGet(() -> new ItemStack(Items.PAPER));
		return hasModel(client, stack) ? stack : new ItemStack(standIns.getOrDefault(name, Items.PAPER));
	}

	/** Without Hypixel's own texture pack its models are missing, and would show as a purple and black block. */
	private static boolean hasModel(Minecraft client, ItemStack stack) {
		Identifier model = stack.get(DataComponents.ITEM_MODEL);
		return model == null || client.getResourceManager().getResource(model.withPath(path -> "items/" + path + ".json")).isPresent();
	}

	private static JsonObject read(String file) {
		try (Reader reader = new InputStreamReader(ItemIcons.class.getResourceAsStream(file), StandardCharsets.UTF_8)) {
			return JsonParser.parseReader(reader).getAsJsonObject();
		} catch (IOException e) {
			throw new IllegalStateException("The mod's own file is broken: " + file, e);
		}
	}
}
