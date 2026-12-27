package dev.checklistmod;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The mod's button: rounded, see-through and themed. */
final class FlatButton extends AbstractWidget {
	enum Icon { NONE, PLUS, GEAR }

	private final Runnable action;
	private Icon icon = Icon.NONE;
	/** Drawn filled with the accent colour, e.g. the current tab. */
	boolean selected;
	/** If not 0, a colour dot shown before the label. */
	int swatch;

	FlatButton(int x, int y, int width, int height, String label, Runnable action) {
		super(x, y, width, height, Component.literal(label));
		this.action = action;
	}

	FlatButton icon(Icon newIcon) {
		icon = newIcon;
		return this;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		Theme theme = Ui.theme();
		boolean lit = isHovered() || isFocused();
		Ui.round(graphics, getX(), getY(), getWidth(), getHeight(), lit ? theme.hover : theme.surface);

		if (selected) {
			graphics.fill(getX() + 4, getY() + getHeight() - 2, getX() + getWidth() - 4, getY() + getHeight(), theme.accent);
		}

		int centerX = getX() + getWidth() / 2;
		int centerY = getY() + getHeight() / 2;

		if (icon == Icon.PLUS) {
			graphics.fill(centerX - 4, centerY - 1, centerX + 4, centerY + 1, theme.text);
			graphics.fill(centerX - 1, centerY - 4, centerX + 1, centerY + 4, theme.text);
		} else if (icon == Icon.GEAR) {
			graphics.fill(centerX - 3, centerY - 3, centerX + 3, centerY + 3, theme.text);
			graphics.fill(centerX - 1, centerY - 5, centerX + 1, centerY + 5, theme.text);
			graphics.fill(centerX - 5, centerY - 1, centerX + 5, centerY + 1, theme.text);
			graphics.fill(centerX - 1, centerY - 1, centerX + 1, centerY + 1, theme.surface | 0xFF000000);
		} else {
			Font font = Minecraft.getInstance().font;
			int dot = swatch == 0 ? 0 : 10;
			String label = font.plainSubstrByWidth(getMessage().getString(), getWidth() - 4 - dot);
			int start = centerX - (font.width(label) + dot) / 2;
			if (swatch != 0) Ui.round(graphics, start, centerY - 4, 7, 7, swatch);
			Ui.text(graphics, font, label, start + dot, centerY - 4, theme.text);
		}
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		action.run();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!isFocused() || event.key() != InputConstants.KEY_RETURN) return false;

		action.run();
		return true;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
