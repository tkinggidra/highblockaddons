package ollie.highblock;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import ollie.highblock.core.ModChat;
import ollie.highblock.core.UndoFile;
import ollie.highblock.core.mods.OtherMod;
import ollie.highblock.features.foraging.ForagingConfig;
import ollie.highblock.features.foraging.insights.Overlap;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Features that another mod and ours both do. I can turn off theirs from here, but only with a click, and only while ours is on. What was
 * changed goes into a file first, so Undo also works after a restart.
 */
final class OtherMods {
	static final String PLACE = "foraging/Other mods";
	private static final String COMMAND = "/" + HighBlock.COMMAND + " mods";

	private final Map<String, OtherMod> mods;
	private final ForagingConfig config;
	private final UndoFile undos;
	private final Consumer<Component> chat;
	/** What the last list in chat said, since the button below it must do exactly that. */
	private List<Overlap.Same> listed = List.of();

	OtherMods(Map<String, OtherMod> mods, ForagingConfig config, UndoFile undos, Consumer<Component> chat) {
		this.mods = mods;
		this.config = config;
		this.undos = undos;
		this.chat = chat;
	}

	/** What both do now. */
	List<Overlap.Same> twice() {
		return Overlap.all().stream().filter(same -> same.isTwice(mods, config)).toList();
	}

	boolean isTwice(Overlap.Same same) {
		return same.isTwice(mods, config);
	}

	private OtherMod mod(Overlap.Same same) {
		return mods.get(same.mod());
	}

	/** Such as "SkyHanni: Beacon solver". */
	String name(Overlap.Same same) {
		return mod(same).name() + ": " + same.name();
	}

	String modName(Overlap.Same same) {
		return mod(same).name();
	}

	boolean canTurnOff(Overlap.Same same) {
		return mod(same).canChange();
	}

	/** For the line on the settings screen, which asks every frame. */
	String state(Overlap.Same same) {
		if (!same.isTwice(mods, config)) return "Off now, so only ours does it";
		if (!canTurnOff(same)) return "I don't know this version of it, so turn it off there yourself";
		return same.more() ? "Also for other skills, so \"Turn off all\" leaves it on" : "Both do it now";
	}

	void show(Overlap.Same same) {
		if (!mod(same).show(same.name().replaceFirst(".*: ", ""))) say("I could not open its settings. Look for \"" + same.name() + "\" in the settings of " + mod(same).name() + ".");
	}

	void turnOff(Overlap.Same same) {
		turnOff(List.of(same));
	}

	/** The settings screen covers the chat, so it closes. */
	void askAllFromMenu() {
		Minecraft client = Minecraft.getInstance();
		client.schedule(() -> client.gui.setScreen(null));
		askAll();
	}

	/** Lists what would change. Nothing has changed until I click the button below it. */
	void askAll() {
		listed = twice().stream().filter(same -> canTurnOff(same) && !same.more()).toList();
		List<Overlap.Same> others = twice().stream().filter(same -> !listed.contains(same)).toList();
		if (listed.isEmpty() && others.isEmpty()) {
			say("Your other mods do nothing that we do too.");
			return;
		}
		if (!listed.isEmpty()) {
			say("This turns off, and nothing else:");
			listed.forEach(same -> line(name(same)));
			chat.accept(Component.literal("  ").append(ModChat.button("Turn off these " + listed.size(), COMMAND + " off", "You can undo it")));
		}
		if (!others.isEmpty()) {
			say("These stay on. Turn them off one by one if you like:");
			others.forEach(same -> line(name(same)));
		}
		chat.accept(Component.literal("  ").append(ModChat.settings(PLACE)));
	}

	private void line(String text) {
		chat.accept(Component.literal("  - " + text).withStyle(ChatFormatting.WHITE));
	}

	/** The button below the list. */
	void turnOffListed() {
		if (listed.isEmpty()) {
			askAll();
			return;
		}
		List<Overlap.Same> now = listed;
		listed = List.of();
		turnOff(now);
	}

	private void turnOff(List<Overlap.Same> which) {
		List<Overlap.Same> now = which.stream().filter(same -> same.isTwice(mods, config) && canTurnOff(same)).toList();
		if (now.isEmpty()) return;
		JsonArray before = new JsonArray();
		for (Overlap.Same same : now) {
			JsonObject one = new JsonObject();
			one.addProperty("mod", same.mod());
			one.addProperty("path", same.path());
			before.add(one);
		}
		JsonObject undo = new JsonObject();
		undo.add("wasOn", before);
		if (!undos.add(undo)) {
			say("I could not save how it is now, so I changed nothing.");
			return;
		}
		List<String> done = new ArrayList<>(), failed = new ArrayList<>();
		for (Overlap.Same same : now) (mod(same).set(same.path(), false) ? done : failed).add(name(same));
		if (done.isEmpty()) undos.removeLast();
		else chat.accept(ModChat.line("Turned off " + String.join(", ", done) + ". ").copy().append(ModChat.button("Undo", COMMAND + " undo", "Turns them on again")));
		if (!failed.isEmpty()) say("This did not work, so please do it there: " + String.join(", ", failed));
	}

	void undo() {
		JsonObject last = undos.last();
		if (last == null) {
			say("There is nothing to undo in your other mods.");
			return;
		}
		List<String> done = new ArrayList<>(), failed = new ArrayList<>();
		for (JsonElement one : last.getAsJsonArray("wasOn")) {
			String id = one.getAsJsonObject().get("mod").getAsString(), path = one.getAsJsonObject().get("path").getAsString();
			Overlap.Same same = Overlap.all().stream().filter(known -> known.mod().equals(id) && known.path().equals(path)).findFirst().orElse(null);
			if (same == null || mod(same) == null) failed.add(id + ": " + path);
			else (mod(same).set(path, true) ? done : failed).add(name(same));
		}
		undos.removeLast();
		if (!done.isEmpty()) say("On again: " + String.join(", ", done));
		if (!failed.isEmpty()) say("Please turn these on yourself: " + String.join(", ", failed));
	}

	String undoText() {
		JsonObject last = undos.last();
		if (last == null) return "Nothing to undo";
		int many = last.getAsJsonArray("wasOn").size();
		return "Turns on the last " + (many == 1 ? "one" : many) + " I turned off";
	}

	private void say(String text) {
		chat.accept(ModChat.line(text));
	}
}
