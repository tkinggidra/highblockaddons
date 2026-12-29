package ollie.highblock.core.mods;

import ollie.highblock.core.ModLog;

/**
 * Another mod that is running next to ours, with its settings. We only change a switch in its running settings, and then that mod saves
 * them itself. We never touch its files.
 */
public final class OtherMod {
	/** How this mod does it. Each may fail in any way: then we leave the mod alone. */
	public interface Access {
		/** What the paths start from. */
		Object settings() throws ReflectiveOperationException;

		/** Changes the settings and lets the mod save them. */
		void change(Change how) throws ReflectiveOperationException;

		/** Opens its settings screen, on this word if it can. */
		void show(String search) throws ReflectiveOperationException;
	}

	public interface Change {
		void on(Object settings) throws ReflectiveOperationException;
	}

	private final String name;
	private final String version;
	private final String known;
	private final Access access;

	/**
	 * @param version the one that runs now
	 * @param known   the start of the versions whose settings we know, such as "9.7"
	 */
	public OtherMod(String name, String version, String known, Access access) {
		this.name = name;
		this.version = version;
		this.known = known;
		this.access = access;
	}

	public String name() {
		return name;
	}

	/** In another version a switch may mean something else, so then I have to do it there myself. */
	public boolean canChange() {
		return version.equals(known) || version.startsWith(known + ".");
	}

	/** Null if there is no such switch. */
	public Boolean isOn(String path) {
		try {
			return Reach.readSwitch(access.settings(), path);
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			return null;
		}
	}

	/** @return whether it worked, also after looking again */
	public boolean set(String path, boolean on) {
		if (!canChange() || isOn(path) == null) return false;
		try {
			access.change(settings -> Reach.writeSwitch(settings, path, on));
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			ModLog.LOGGER.warn("Could not change {} in {} {}", path, name, version, e);
		}
		return Boolean.valueOf(on).equals(isOn(path));
	}

	/** @return whether its settings opened */
	public boolean show(String search) {
		try {
			access.show(search);
			return true;
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			ModLog.LOGGER.warn("Could not open the settings of {} {}", name, version, e);
			return false;
		}
	}
}
