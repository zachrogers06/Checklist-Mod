package dev.ticklist;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The two movable boxes: the "reminder complete" pop-up and the pinned countdowns. */
final class Overlay {
	static final int POPUP_WIDTH = 200;
	static final int POPUP_HEIGHT = 46;
	static final int PINS_WIDTH = 150;
	private static final int LINE = 11;
	private static final int MAX_PINS = 8;

	// Where the pop-up was last drawn, in screen pixels, for click detection.
	private static double popupLeft, popupTop, popupRight, popupBottom;
	private static Model.Reminder shown;

	static List<Model.Reminder> pinned() {
		return TickListClient.data.reminders.stream().filter(reminder -> reminder.pinned).limit(MAX_PINS).toList();
	}

	static int pinsHeight(int rows) {
		return rows * LINE + 6;
	}

	private static Model.Reminder ringing() {
		for (Model.Reminder reminder : TickListClient.data.reminders) {
			if (reminder.ringing) return reminder;
		}

		return null;
	}

	private static void begin(GuiGraphicsExtractor graphics, Model.Box box, int width, int height) {
		graphics.nextStratum();
		graphics.pose().pushMatrix();
		graphics.pose().translate((float) box.left(graphics.guiWidth(), width), (float) box.top(graphics.guiHeight(), height));
		graphics.pose().scale(box.scale);
	}

	static void drawPins(GuiGraphicsExtractor graphics) {
		List<Model.Reminder> pins = pinned();
		if (pins.isEmpty()) return;

		Font font = Minecraft.getInstance().font;
		begin(graphics, TickListClient.data.pins, PINS_WIDTH, pinsHeight(pins.size()));
		graphics.fill(0, 0, PINS_WIDTH, pinsHeight(pins.size()), 0x90000000);

		for (int i = 0; i < pins.size(); i++) {
			Model.Reminder reminder = pins.get(i);
			String time = reminder.finished ? "Done" : Model.formatRemaining(reminder.dueAt - System.currentTimeMillis());
			int timeWidth = font.width(time);
			graphics.text(font, font.plainSubstrByWidth(reminder.title, PINS_WIDTH - timeWidth - 14), 4, 4 + i * LINE, reminder.color);
			graphics.text(font, time, PINS_WIDTH - timeWidth - 4, 4 + i * LINE, 0xFFFFFFFF);
		}

		graphics.pose().popMatrix();
	}

	static void drawPopup(GuiGraphicsExtractor graphics, boolean clickable) {
		shown = ringing();
		if (shown == null) return;

		String hint = clickable ? "Click to dismiss"
				: "Press " + TickListClient.openKey.getTranslatedKeyMessage().getString() + " to respond";
		drawPopupBox(graphics, shown.title, shown.color, hint);

		Model.Box box = TickListClient.data.popup;
		popupLeft = box.left(graphics.guiWidth(), POPUP_WIDTH);
		popupTop = box.top(graphics.guiHeight(), POPUP_HEIGHT);
		popupRight = popupLeft + POPUP_WIDTH * box.scale;
		popupBottom = popupTop + POPUP_HEIGHT * box.scale;
	}

	static void drawPopupBox(GuiGraphicsExtractor graphics, String title, int color, String hint) {
		Font font = Minecraft.getInstance().font;
		begin(graphics, TickListClient.data.popup, POPUP_WIDTH, POPUP_HEIGHT);
		graphics.fill(0, 0, POPUP_WIDTH, POPUP_HEIGHT, color | 0xFF000000);
		graphics.fill(1, 1, POPUP_WIDTH - 1, POPUP_HEIGHT - 1, 0xF0101010);
		graphics.centeredText(font, "Reminder complete!", POPUP_WIDTH / 2, 6, 0xFFFFD54A);
		graphics.centeredText(font, font.plainSubstrByWidth(title, POPUP_WIDTH - 12), POPUP_WIDTH / 2, 19, 0xFFFFFFFF);
		graphics.centeredText(font, hint, POPUP_WIDTH / 2, 32, 0xFFA0A0A0);
		graphics.pose().popMatrix();
	}

	/** Returns true if the click landed on the pop-up and was used up. */
	static boolean click(double x, double y) {
		if (shown == null || !shown.ringing || x < popupLeft || x > popupRight || y < popupTop || y > popupBottom) return false;

		shown.ringing = false;
		shown = null;
		Store.save(TickListClient.data);
		return true;
	}

	private Overlay() { }
}
