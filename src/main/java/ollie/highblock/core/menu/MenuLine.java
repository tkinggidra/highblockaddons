package ollie.highblock.core.menu;

import java.lang.reflect.Field;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

import io.github.notenoughupdates.moulconfig.Config;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorButton;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;
import io.github.notenoughupdates.moulconfig.annotations.SearchTag;
import io.github.notenoughupdates.moulconfig.common.text.StructuredText;
import io.github.notenoughupdates.moulconfig.gui.GuiOptionEditor;
import io.github.notenoughupdates.moulconfig.processor.ProcessedCategory;
import io.github.notenoughupdates.moulconfig.processor.ProcessedOption;

/**
 * One line of the settings screen. Usually it changes one field of our settings, and takes its name, text and kind from
 * the annotations there. Lines can have more lines folded away below them.
 */
public final class MenuLine implements ProcessedOption, ProcessedOption.HasField {
	/** SWITCH, BUTTON and TEXT are drawn by us, on a low line. OTHER is a slider, colour and so on, drawn by MoulConfig. */
	enum Kind { SWITCH, BUTTON, TEXT, OTHER }

	/** @param shown whether it makes sense now */
	record Button(String text, Runnable action, BooleanSupplier shown) {
	}

	private final Kind kind;
	private final Object owner;
	private final Field field;
	private String name;
	private String description;
	/** Instead of the description, if it changes. */
	private Supplier<String> live;
	private String words = "";
	/** From right to left. */
	private final List<Button> buttons = new ArrayList<>();
	/** The big text of a banner. Null for a usual line. */
	private Supplier<String> big;
	/** For a switch that is not one field. */
	private BooleanSupplier isOn;
	private Consumer<Boolean> turn;
	/** For a switch that turns several others. */
	private List<MenuLine> group = List.of();
	private List<Object> before = List.of();
	private final List<MenuLine> children = new ArrayList<>();
	/** What it is when the feature does nothing. Null if this is no feature. */
	private Object off;
	/** On the first page: the line with the same setting on its own page. */
	private String shortcut;
	/** What links to this line call it, if not the name of its own field. */
	private String place;

	MenuPage page;
	Config config;
	int number = -1;
	int parentNumber = -1;
	GuiOptionEditor editor;

	private MenuLine(Kind kind, Object owner, Field field, String name, String description) {
		this.kind = kind;
		this.owner = owner;
		this.field = field;
		this.name = name;
		this.description = description;
	}

	/** @param field the name of a field of owner with "@ConfigOption" */
	public static MenuLine of(Object owner, String field) {
		Field found = field(owner, field);
		ConfigOption option = found.getAnnotation(ConfigOption.class);
		if (option == null) throw new IllegalArgumentException(found + " has no name and description");
		ConfigEditorButton button = found.getAnnotation(ConfigEditorButton.class);
		Kind kind = button != null ? Kind.BUTTON : found.isAnnotationPresent(ConfigEditorBoolean.class) ? Kind.SWITCH : Kind.OTHER;
		MenuLine line = new MenuLine(kind, owner, found, option.name(), option.desc());
		if (button != null) line.also(button.buttonText(), () -> ((Runnable) line.get()).run());
		return line;
	}

	/** Something the mod does, with its switch. "Turn off all features" turns it off. */
	public static MenuLine feature(Object owner, String field) {
		return of(owner, field).offIs(false);
	}

	/** Everything that one of our objects has, such as a colour with its border and glow, folded away. */
	public static MenuLine foldAll(Object owner, String field) {
		ConfigOption option = field(owner, field).getAnnotation(ConfigOption.class);
		MenuLine line = fold(option.name(), option.desc(), all(value(owner, field)));
		line.place = field;
		return line;
	}

	/** An object with a switch called "on": the switch is on the line itself, and the rest is folded away. */
	public static MenuLine featureWithAll(Object owner, String field) {
		ConfigOption option = field(owner, field).getAnnotation(ConfigOption.class);
		Object inside = value(owner, field);
		MenuLine line = feature(inside, "on").called(option.name(), option.desc());
		line.place = field;
		for (MenuLine one : all(inside)) if (!one.field.equals(line.field)) line.with(one);
		return line;
	}

	public static MenuLine fold(String name, String description, MenuLine... lines) {
		return text(name, description).with(lines);
	}

	public static MenuLine text(String name, String description) {
		return new MenuLine(Kind.TEXT, null, null, name, description);
	}

	public static MenuLine button(String name, String description, String buttonText, Runnable action) {
		return new MenuLine(Kind.BUTTON, null, null, name, description).also(buttonText, action);
	}

	/** Big text, such as the version on the first page. It can have colours with § */
	public static MenuLine banner(String name, Supplier<String> big, Supplier<String> description) {
		MenuLine line = text(name, "").describedBy(description);
		line.big = big;
		return line;
	}

	/** A switch for something that is not a field of its own. */
	public static MenuLine toggle(String name, String description, BooleanSupplier isOn, Consumer<Boolean> turn) {
		MenuLine line = new MenuLine(Kind.SWITCH, null, null, name, description);
		line.isOn = isOn;
		line.turn = turn;
		return line;
	}

	/** One switch for several. On if any of them is. Turning it on again brings back the ones that were on. */
	public static MenuLine group(String name, String description, MenuLine... switches) {
		MenuLine line = new MenuLine(Kind.SWITCH, null, null, name, description);
		line.group = List.of(switches);
		return line;
	}

	private static MenuLine[] all(Object inside) {
		return Stream.of(inside.getClass().getFields()).filter(one -> one.isAnnotationPresent(ConfigOption.class)).map(one -> of(inside, one.getName())).toArray(MenuLine[]::new);
	}

	private static Field field(Object owner, String name) {
		try {
			return owner.getClass().getField(name);
		} catch (NoSuchFieldException e) {
			throw new IllegalArgumentException("No setting " + name + " in " + owner.getClass(), e);
		}
	}

	private static Object value(Object owner, String name) {
		try {
			return field(owner, name).get(owner);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	public MenuLine with(MenuLine... lines) {
		children.addAll(List.of(lines));
		return this;
	}

	/** One more button, left of the ones it has. */
	public MenuLine also(String buttonText, Runnable action) {
		return also(buttonText, action, () -> true);
	}

	/** @param shown whether the button makes sense now */
	public MenuLine also(String buttonText, Runnable action, BooleanSupplier shown) {
		buttons.add(new Button(buttonText, action, shown));
		return this;
	}

	/** Other words that find it with the search. */
	public MenuLine words(String more) {
		words = more;
		return this;
	}

	public MenuLine called(String otherName, String otherDescription) {
		name = otherName;
		description = otherDescription;
		return this;
	}

	public MenuLine describedBy(Supplier<String> text) {
		live = text;
		return this;
	}

	public MenuLine offIs(Object value) {
		off = value;
		return this;
	}

	/** @param place see Menu.find. A click on the name goes there */
	public MenuLine leadsTo(String place) {
		shortcut = place;
		return this;
	}

	Kind kind() {
		return kind;
	}

	String shortcut() {
		return shortcut;
	}

	List<Button> buttons() {
		return buttons;
	}

	boolean isBanner() {
		return big != null;
	}

	String bigText() {
		return big.get();
	}

	public String name() {
		return name;
	}

	public String description() {
		return live == null ? description : live.get();
	}

	public List<MenuLine> children() {
		return children;
	}

	public boolean isFeature() {
		return off != null;
	}

	public boolean isSwitch() {
		return kind == Kind.SWITCH;
	}

	/** The object of our settings that the field is in. */
	public Object owner() {
		return owner;
	}

	public void turnOff() {
		set(off);
	}

	public boolean isOff() {
		return off.equals(get());
	}

	boolean isOn() {
		return Boolean.TRUE.equals(get());
	}

	/** @param word in small letters. The first page is left out, since the same settings are on other pages too */
	public boolean isFoundBy(String word) {
		return shortcut == null && (name + " " + description + " " + words).toLowerCase(Locale.ROOT).contains(word);
	}

	// --- What MoulConfig asks ---

	@Override
	public Object get() {
		if (isOn != null) return isOn.getAsBoolean();
		if (!group.isEmpty()) return group.stream().anyMatch(MenuLine::isOn);
		if (field == null) return null;
		try {
			return field.get(owner);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	@Override
	public boolean set(Object value) {
		if (turn != null) {
			turn.accept(Boolean.TRUE.equals(value));
			return true;
		}
		if (!group.isEmpty()) {
			boolean on = Boolean.TRUE.equals(value);
			List<Object> old = before;
			if (!on) before = group.stream().map(MenuLine::get).toList();
			for (int i = 0; i < group.size(); i++) group.get(i).set(on && (old.isEmpty() || Boolean.TRUE.equals(old.get(i))));
			return true;
		}
		try {
			// A slider says 5.0 where we want 5.
			field.set(owner, field.getType() == int.class && value instanceof Number number ? (Object) number.intValue() : value);
			return true;
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	@Override
	public Type getType() {
		return field == null ? boolean.class : field.getGenericType();
	}

	@Override
	public Field getField() {
		return field;
	}

	@Override
	public SearchTag[] getSearchTags() {
		return new SearchTag[0]; // We search ourselves, see MenuScreen.
	}

	@Override
	public int getAccordionId() {
		return parentNumber;
	}

	@Override
	public GuiOptionEditor getEditor() {
		return editor;
	}

	@Override
	public ProcessedCategory getCategory() {
		return page;
	}

	@Override
	public StructuredText getName() {
		return StructuredText.of(name);
	}

	@Override
	public StructuredText getDescription() {
		return StructuredText.of(description());
	}

	@Override
	public String getPath() {
		return page.getIdentifier() + "/" + (place != null ? place : field == null ? name : field.getName());
	}

	@Override
	public Config getConfig() {
		return config;
	}

	@Override
	public void explicitNotifyChange() {
	}

	@Override
	public String getDebugDeclarationLocation() {
		return getPath();
	}
}
