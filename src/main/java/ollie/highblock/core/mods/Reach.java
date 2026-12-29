package ollie.highblock.core.mods;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;

/**
 * Reads and changes something in another mod by name, so we don't need that mod to build or run. Anything that isn't exactly as
 * expected throws a ReflectiveOperationException, and then nothing has changed.
 */
final class Reach {
	private Reach() {
	}

	/** @param path such as "foraging.tracker.enabled" */
	static Object read(Object from, String path) throws ReflectiveOperationException {
		Object at = from;
		for (String name : path.split("\\.")) at = step(at, name);
		return at;
	}

	/** Only a real yes or no. */
	static boolean readSwitch(Object from, String path) throws ReflectiveOperationException {
		if (read(from, path) instanceof Boolean on) return on;
		throw new NoSuchFieldException(path + " is no switch");
	}

	static void writeSwitch(Object from, String path, boolean on) throws ReflectiveOperationException {
		readSwitch(from, path);
		int dot = path.lastIndexOf('.');
		Object owner = dot < 0 ? from : read(from, path.substring(0, dot));
		String name = path.substring(dot + 1);
		Method setter = method(owner.getClass(), "set" + capital(name), boolean.class);
		if (setter != null) {
			call(setter, owner, on);
			return;
		}
		Field field = field(owner.getClass(), name);
		if (field.getType() != boolean.class) throw new NoSuchFieldException(path + " is no simple switch");
		field.setBoolean(owner, on);
	}

	private static Object step(Object at, String name) throws ReflectiveOperationException {
		if (at == null) throw new NoSuchFieldException("nothing has " + name);
		if (at instanceof Map<?, ?> map) return map.get(name);
		Method getter = method(at.getClass(), "get" + capital(name));
		return getter != null ? call(getter, at) : field(at.getClass(), name).get(at);
	}

	static Object field(Class<?> in, String name, Object owner) throws ReflectiveOperationException {
		return field(in, name).get(owner);
	}

	/** @param owner null for a static one */
	static Object call(Class<?> in, String name, Object owner, Class<?>[] types, Object... with) throws ReflectiveOperationException {
		Method method = method(in, name, types);
		if (method == null) throw new NoSuchMethodException(in + " has no " + name);
		return call(method, owner, with);
	}

	private static Object call(Method method, Object owner, Object... with) throws ReflectiveOperationException {
		try {
			return method.invoke(owner, with);
		} catch (InvocationTargetException e) {
			throw new ReflectiveOperationException(method + " failed", e.getCause());
		}
	}

	private static Field field(Class<?> in, String name) throws NoSuchFieldException {
		for (Class<?> at = in; at != null; at = at.getSuperclass()) {
			for (Field field : at.getDeclaredFields()) {
				if (!field.getName().equals(name)) continue;
				field.setAccessible(true);
				return field;
			}
		}
		throw new NoSuchFieldException(in + " has no " + name);
	}

	private static Method method(Class<?> in, String name, Class<?>... types) {
		for (Class<?> at = in; at != null; at = at.getSuperclass()) {
			try {
				Method method = at.getDeclaredMethod(name, types);
				method.setAccessible(true);
				return method;
			} catch (NoSuchMethodException e) {
				// Then maybe the class it extends.
			}
		}
		return null;
	}

	private static String capital(String name) {
		return Character.toUpperCase(name.charAt(0)) + name.substring(1);
	}
}
