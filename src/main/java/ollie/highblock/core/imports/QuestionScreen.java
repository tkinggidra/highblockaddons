package ollie.highblock.core.imports;

import java.util.List;

import ollie.highblock.core.panel.Box;
import ollie.highblock.core.panel.Choice;
import ollie.highblock.core.panel.ChoiceLines;
import ollie.highblock.core.panel.Panel;
import ollie.highblock.core.panel.PanelStyle;
import ollie.highblock.core.panel.PanelText;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Asks me something. Each answer is a line I can click; Escape is no answer at all. */
public class QuestionScreen extends Screen {
	private static final int WIDTH = 260;

	private final List<String> text;
	private final List<Choice> answers;
	private final ChoiceLines lines = new ChoiceLines(1);

	/** @param answers made with Choice.action */
	public QuestionScreen(String title, List<String> text, List<Choice> answers) {
		super(Component.literal(title));
		this.text = text;
		this.answers = answers.stream().map(answer -> Choice.action("> " + answer.label(), () -> {
			onClose();
			answer.step(1);
		})).toList();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float time) {
		super.extractRenderState(graphics, mouseX, mouseY, time);
		int x = (width - WIDTH) / 2;
		int y = (height - (text.size() + answers.size() + 3) * PanelStyle.ROW_HEIGHT) / 2;
		PanelText.left(graphics, font, title.getString(), x, y, PanelStyle.TITLE);
		y += 2 * PanelStyle.ROW_HEIGHT;
		for (String paragraph : text) {
			for (String line : PanelText.wrap(paragraph, WIDTH, font::width)) {
				PanelText.left(graphics, font, line, x, y, PanelStyle.LABEL);
				y += PanelStyle.ROW_HEIGHT;
			}
		}
		lines.draw(graphics, font, answers, x, y + PanelStyle.ROW_HEIGHT, WIDTH, new Panel.Mouse(mouseX, mouseY, mouseX, mouseY));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		return lines.click(click.x(), click.y(), click.button());
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Where an answer is, or null. For the game test. */
	public Box find(String answer) {
		return lines.find("> " + answer);
	}
}
