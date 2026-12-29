package ollie.highblock.core.mods;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Where each mod keeps its running settings, how it saves them, and how its settings screen opens. */
public final class KnownMods {
	public static final String SKYHANNI = "skyhanni", SKYBLOCKER = "skyblocker", SCT = "skyblockcollectiontracker", SKYOCEAN = "skyocean", SKYSOFT = "skysoft";
	private static final Class<?>[] NOTHING = {};

	private KnownMods() {
	}

	/** Those that are installed, by id. */
	public static Map<String, OtherMod> installed() {
		Map<String, OtherMod> mods = new LinkedHashMap<>();
		add(mods, SKYHANNI, "SkyHanni", "9.7", new SkyHanni());
		add(mods, SKYBLOCKER, "Skyblocker", "6.12", new Skyblocker());
		add(mods, SCT, "SkyblockCollectionTracker", "2.8", new Sct());
		add(mods, SKYOCEAN, "SkyOcean", "1.18", new SkyOcean());
		add(mods, SKYSOFT, "Skysoft", "0.1", new Skysoft());
		return mods;
	}

	private static void add(Map<String, OtherMod> mods, String id, String name, String known, OtherMod.Access access) {
		FabricLoader.getInstance().getModContainer(id).ifPresent(mod -> mods.put(id, new OtherMod(name, mod.getMetadata().getVersion().getFriendlyString(), known, access)));
	}

	private static Object instance(String name) throws ReflectiveOperationException {
		return Reach.field(Class.forName(name), "INSTANCE", null);
	}

	/** Their own command, but only if it is there: otherwise the server would get it. */
	private static void command(String command) throws ReflectiveOperationException {
		var commands = ClientCommands.getActiveDispatcher();
		var player = Minecraft.getInstance().player;
		if (player == null || commands == null || commands.getRoot().getChild(command) == null) throw new NoSuchMethodException("no command " + command);
		player.connection.sendCommand(command);
	}

	/** Settings made with MoulConfig know how to save themselves. */
	private abstract static class SavesItself implements OtherMod.Access {
		@Override
		public void change(OtherMod.Change how) throws ReflectiveOperationException {
			Object settings = settings();
			how.on(settings);
			Reach.call(settings.getClass(), "saveNow", settings, NOTHING);
		}
	}

	private static final class SkyHanni extends SavesItself {
		@Override
		public Object settings() throws ReflectiveOperationException {
			return Reach.field(Class.forName("at.hannibal2.skyhanni.SkyHanniMod"), "feature", null);
		}

		@Override
		public void show(String search) throws ReflectiveOperationException {
			Object menu = instance("at.hannibal2.skyhanni.config.ConfigGuiManager");
			Reach.call(menu.getClass(), "openConfigGui", menu, new Class<?>[]{String.class}, search);
		}
	}

	private static final class Skyblocker implements OtherMod.Access {
		private static Class<?> manager() throws ClassNotFoundException {
			return Class.forName("de.hysky.skyblocker.config.SkyblockerConfigManager");
		}

		/** Not "get": that one can have switches off that I have on. */
		@Override
		public Object settings() throws ReflectiveOperationException {
			return Reach.call(manager(), "getUnpatched", null, NOTHING);
		}

		@Override
		public void change(OtherMod.Change how) throws ReflectiveOperationException {
			ReflectiveOperationException[] wrong = new ReflectiveOperationException[1];
			Consumer<Object> inside = settings -> {
				try {
					how.on(settings);
				} catch (ReflectiveOperationException e) {
					wrong[0] = e;
				}
			};
			Reach.call(manager(), "update", null, new Class<?>[]{Consumer.class}, inside);
			if (wrong[0] != null) throw wrong[0];
		}

		@Override
		public void show(String search) throws ReflectiveOperationException {
			Minecraft client = Minecraft.getInstance();
			client.gui.setScreen((Screen) Reach.call(manager(), "createGUI", null, new Class<?>[]{Screen.class, String.class}, client.gui.screen(), search));
		}
	}

	private static final class Sct extends SavesItself {
		@Override
		public Object settings() throws ReflectiveOperationException {
			return Reach.read(Reach.field(Class.forName("io.github.chindeaone.collectiontracker.SkyblockCollectionTracker"), "configManager", null), "config");
		}

		@Override
		public void show(String search) throws ReflectiveOperationException {
			Object menu = instance("io.github.chindeaone.collectiontracker.gui.GuiManager");
			Reach.call(menu.getClass(), "openConfigGui", menu, new Class<?>[]{String.class}, search);
		}
	}

	private static final class SkyOcean implements OtherMod.Access {
		@Override
		public Object settings() throws ReflectiveOperationException {
			String in = "me.owdding.skyocean.config.features.foraging.";
			return Map.of("galatea", instance(in + "GalateaConfig"), "foraging", instance(in + "ForagingConfig"));
		}

		@Override
		public void change(OtherMod.Change how) throws ReflectiveOperationException {
			how.on(settings());
			Object config = instance("me.owdding.skyocean.config.Config");
			Reach.call(config.getClass(), "save", config, NOTHING);
		}

		@Override
		public void show(String search) throws ReflectiveOperationException {
			command("skyocean");
		}
	}

	private static final class Skysoft extends SavesItself {
		private static Object menu() throws ReflectiveOperationException {
			return instance("com.skysoft.config.SkysoftConfigGui");
		}

		@Override
		public Object settings() throws ReflectiveOperationException {
			Object menu = menu();
			return Reach.call(menu.getClass(), "config", menu, NOTHING);
		}

		@Override
		public void change(OtherMod.Change how) throws ReflectiveOperationException {
			if (Reach.read(settings(), "saveDisabledReason") != null) throw new IllegalStateException("Skysoft can't save now");
			super.change(how);
		}

		@Override
		public void show(String search) throws ReflectiveOperationException {
			Object menu = menu();
			Reach.call(menu.getClass(), "open", menu, new Class<?>[]{String.class}, search);
		}
	}
}
