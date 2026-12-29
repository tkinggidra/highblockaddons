package ollie.highblock.core;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.annotations.Expose;

/**
 * Settings as text, and back into the settings we already have. The features hold on to the objects that their settings are in,
 * so those have to stay and only the values in them may change.
 */
public final class SettingsJson {
	/** Also writes what is null: without that, putting it back would skip it. */
	private static final Gson GSON = new GsonBuilder().excludeFieldsWithoutExposeAnnotation().serializeNulls().setPrettyPrinting().create();

	private SettingsJson() {
	}

	public static JsonObject read(Object settings) {
		return GSON.toJsonTree(settings).getAsJsonObject();
	}

	public static String text(JsonObject json) {
		return GSON.toJson(json);
	}

	/** Changes only what is in the json. */
	public static void write(JsonObject json, Object settings) {
		for (Field field : fields(settings)) {
			JsonElement value = json.get(field.getName());
			if (value == null || value.isJsonNull() && field.getType().isPrimitive()) continue;
			Object now = get(field, settings);
			if (isGroup(field) && now != null && value.isJsonObject()) {
				write(value.getAsJsonObject(), now);
				continue;
			}
			try {
				field.set(settings, GSON.fromJson(value, field.getGenericType()));
			} catch (IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
		}
	}

	/** Where each object of the settings is in the json, such as "foraging", "trees". */
	public static Map<Object, List<String>> paths(Object settings) {
		Map<Object, List<String>> paths = new IdentityHashMap<>();
		collect(settings, List.of(), paths);
		return paths;
	}

	private static void collect(Object settings, List<String> path, Map<Object, List<String>> paths) {
		paths.put(settings, path);
		for (Field field : fields(settings)) {
			Object inside = isGroup(field) ? get(field, settings) : null;
			if (inside != null) collect(inside, Stream.concat(path.stream(), Stream.of(field.getName())).toList(), paths);
		}
	}

	/** Null if it isn't there. */
	public static JsonElement find(JsonObject json, List<String> path, String name) {
		JsonObject at = json;
		for (String part : path) {
			if (!(at.get(part) instanceof JsonObject next)) return null;
			at = next;
		}
		return at.get(name);
	}

	/** One of our own classes with settings in it, and not a value such as a number or a choice. */
	private static boolean isGroup(Field field) {
		return field.getType().getName().startsWith("ollie.highblock.") && !field.getType().isEnum();
	}

	private static List<Field> fields(Object settings) {
		return Stream.of(settings.getClass().getDeclaredFields()).filter(field -> field.isAnnotationPresent(Expose.class)).peek(field -> field.setAccessible(true)).toList();
	}

	private static Object get(Field field, Object from) {
		try {
			return field.get(from);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}
}
