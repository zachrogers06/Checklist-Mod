package dev.checklistmod;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Drawing helpers for the flat, rounded look. */
final class Ui {
	static Theme theme() {
		return ChecklistModClient.data.theme;
	}

	/** A rectangle with softened corners. Rows never overlap, so transparent colours stay even. */
	static void round(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
		graphics.fill(x + 2, y, x + width - 2, y + 1, color);
		graphics.fill(x + 1, y + 1, x + width - 1, y + 2, color);
		graphics.fill(x, y + 2, x + width, y + height - 2, color);
		graphics.fill(x + 1, y + height - 2, x + width - 1, y + height - 1, color);
		graphics.fill(x + 2, y + height - 1, x + width - 2, y + height, color);
	}

	static void text(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color) {
		graphics.text(font, text, x, y, color, false);
	}

	static void centered(GuiGraphicsExtractor graphics, Font font, String text, int centerX, int y, int color) {
		text(graphics, font, text, centerX - font.width(text) / 2, y, color);
	}

	private Ui() { }
}
