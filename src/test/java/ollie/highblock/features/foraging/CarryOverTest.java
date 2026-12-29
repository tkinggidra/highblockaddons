package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

class CarryOverTest {
	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static final Gson GSON = new GsonBuilder().excludeFieldsWithoutExposeAnnotation().create();

	private static ForagingConfig load(JsonObject json) {
		ForagingConfig config = GSON.fromJson(json, ForagingConfig.class);
		config.repair();
		return config;
	}

	@Test
	void settingsOfVersion21StayAsTheyWere() {
		ForagingConfig config = load(JsonParser.parseString("""
				{"tracker":{"show":true,"rows":7,"dyeMeter":false,"position":{"on":"TOP_RIGHT","own":"TOP_RIGHT","x":-9,"y":40,"scale":80,"autoAnchor":true}},
				"helpers":{"muteTrees":true,"mutePhantoms":false,"muteFusion":true,"seaLumies":false},"sessions":{"daily":true,"wasted":true,"goal":"COINS","trees":750,"coins":50,"level":80,"sound":{"on":true,"volume":60}}}""").getAsJsonObject());
		assertEquals(7, config.tracker.rows);
		assertFalse(config.tracker.dyeMeter);
		assertEquals(80, config.tracker.position.scale());
		assertTrue(config.tracker.levelPanel);
		assertTrue(config.helpers.mute);
		assertFalse(config.helpers.seaLumies);
		assertFalse(config.sessions.dailyTrees);
		assertTrue(config.sessions.wasted);
	}

	/** With a copy of real settings: everything that was there is still there after loading and saving, but for what we moved. */
	@Test
	@EnabledIfEnvironmentVariable(named = "HIGHBLOCK_OLD_SETTINGS", matches = ".+")
	void realSettingsStay() throws Exception {
		JsonObject old = JsonParser.parseString(Files.readString(Path.of(System.getenv("HIGHBLOCK_OLD_SETTINGS")))).getAsJsonObject().getAsJsonObject("foraging");
		JsonObject now = GSON.toJsonTree(load(old.deepCopy())).getAsJsonObject();
		for (String gone : new String[] {"daily", "goal", "trees", "coins", "level", "sound"}) old.getAsJsonObject("sessions").remove(gone);
		for (String mute : new String[] {"muteTrees", "mutePhantoms", "muteFusion"}) old.getAsJsonObject("helpers").remove(mute);
		check("", old, now);
	}

	private static void check(String path, JsonObject old, JsonObject now) {
		old.asMap().forEach((name, value) -> {
			assertTrue(now.has(name), "lost " + path + name);
			if (value.isJsonObject()) check(path + name + ".", value.getAsJsonObject(), now.getAsJsonObject(name));
			else assertEquals(value, now.get(name), path + name);
		});
	}
}
