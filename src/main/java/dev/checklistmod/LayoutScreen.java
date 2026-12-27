package dev.checklistmod;

import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Opened by /checklist: drag a box to move it, scroll over it to resize it. */
final class LayoutScreen extends Screen {
	private static final int SAMPLE_ROWS = 2;

	private Model.Box dragging;
	private double grabX, grabY;

	LayoutScreen() {
		super(Component.literal("Checklist Mod layout"));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void init() {
		addRenderableWidget(new FlatButton(width / 2 - 82, height - 28, 80, 20, "Reset", ChecklistModClient::resetLayout));
		addRenderableWidget(new FlatButton(width / 2 + 2, height - 28, 80, 20, "Done", this::onClose));
	}

	private int pinRows() {
		List<Model.Reminder> pins = Overlay.pinned();
		return pins.isEmpty() ? SAMPLE_ROWS : pins.size();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		Ui.round(graphics, width / 2 - 140, height / 2 - 14, 280, 36, Ui.theme().panel);
		super.extractRenderState(graphics, mouseX, mouseY, delta);
		Ui.centered(graphics, font, "Drag a box to move it. Scroll over it to resize.", width / 2, height / 2 - 6, Ui.theme().text);
		Ui.centered(graphics, font, "Pop-up " + percent(ChecklistModClient.data.popup) + "   Pinned " + percent(ChecklistModClient.data.pins), width / 2, height / 2 + 8, Ui.theme().muted);

		if (Overlay.pinned().isEmpty()) {
			drawSamplePins(graphics);
		} else {
			Overlay.drawPins(graphics);
		}

		Overlay.drawPopupBox(graphics, "Example reminder", 0xFF42A5F5, "Click to dismiss");
	}

	private void drawSamplePins(GuiGraphicsExtractor graphics) {
		Model.Box box = ChecklistModClient.data.pins;
		int boxHeight = Overlay.pinsHeight(SAMPLE_ROWS);
		graphics.nextStratum();
		graphics.pose().pushMatrix();
		graphics.pose().translate((float) box.left(width, Overlay.PINS_WIDTH), (float) box.top(height, boxHeight));
		graphics.pose().scale(box.scale);
		Ui.round(graphics, 0, 0, Overlay.PINS_WIDTH, boxHeight, Ui.theme().panel);
		Ui.text(graphics, font, "Pinned reminder", 4, 4, Ui.theme().ink(0xFF4CAF50));
		Ui.text(graphics, font, "Another one", 4, 15, Ui.theme().ink(0xFFFFB300));
		graphics.pose().popMatrix();
	}

	private static String percent(Model.Box box) {
		return Math.round(box.scale * 100) + "%";
	}

	private boolean over(Model.Box box, int boxWidth, int boxHeight, double x, double y) {
		int left = box.left(width, boxWidth);
		int top = box.top(height, boxHeight);
		return x >= left && x <= left + boxWidth * box.scale && y >= top && y <= top + boxHeight * box.scale;
	}

	private Model.Box boxAt(double x, double y) {
		// The pop-up is drawn last, so it wins where the two overlap.
		if (over(ChecklistModClient.data.popup, Overlay.POPUP_WIDTH, Overlay.POPUP_HEIGHT, x, y)) return ChecklistModClient.data.popup;
		if (over(ChecklistModClient.data.pins, Overlay.PINS_WIDTH, Overlay.pinsHeight(pinRows()), x, y)) return ChecklistModClient.data.pins;
		return null;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) return true;
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;

		dragging = boxAt(event.x(), event.y());
		if (dragging == null) return false;

		boolean popup = dragging == ChecklistModClient.data.popup;
		grabX = event.x() - dragging.left(width, popup ? Overlay.POPUP_WIDTH : Overlay.PINS_WIDTH);
		grabY = event.y() - dragging.top(height, popup ? Overlay.POPUP_HEIGHT : Overlay.pinsHeight(pinRows()));
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (dragging == null) return super.mouseDragged(event, dragX, dragY);

		boolean popup = dragging == ChecklistModClient.data.popup;
		dragging.moveTo(event.x() - grabX, event.y() - grabY, width, height,
				popup ? Overlay.POPUP_WIDTH : Overlay.PINS_WIDTH,
				popup ? Overlay.POPUP_HEIGHT : Overlay.pinsHeight(pinRows()));
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = null;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		Model.Box box = boxAt(mouseX, mouseY);
		if (box == null || scrollY == 0) return false;

		box.resize(scrollY > 0 ? 0.1f : -0.1f);
		return true;
	}

	/** Runs however the screen is closed, including with Escape. */
	@Override
	public void removed() {
		Store.save(ChecklistModClient.data);
	}
}
