package ollie.highblock.core.highlight;

import java.lang.reflect.Method;

import ollie.highblock.core.ModLog;

import net.fabricmc.loader.api.FabricLoader;

/** Asks Iris whether a shader pack is on. By name, so that the mod also works without Iris. */
public class ShaderPacks {
	private static Object iris;
	private static Method isOn;

	static {
		if (FabricLoader.getInstance().isModLoaded("iris")) {
			try {
				// Iris made this class for other mods and keeps it the same.
				Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
				iris = api.getMethod("getInstance").invoke(null);
				isOn = api.getMethod("isShaderPackInUse");
			} catch (ReflectiveOperationException e) {
				ModLog.LOGGER.warn("Could not ask Iris about shader packs", e);
			}
		}
	}

	private ShaderPacks() {
	}

	public static boolean isOn() {
		if (isOn == null) return false;
		try {
			return (boolean) isOn.invoke(iris);
		} catch (ReflectiveOperationException e) {
			return false;
		}
	}
}
