package dev.ticklist;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class TickListScreen extends Screen {
	private enum Mode { LISTS, REMINDERS, CHOOSE, EDIT_LIST, EDIT_REMINDER }

	private static final int ROW = 18;
	private static final int[] COLORS = {0xFF4CAF50, 0xFF42A5F5, 0xFFFFB300, 0xFFEF5350, 0xFFAB47BC, 0xFFE0E0E0};
	private static final String[] COLOR_NAMES = {"Green", "Blue", "Gold", "Red", "Purple", "White"};

	private Mode mode = Mode.LISTS;
	private Mode returnTo = Mode.LISTS;
	private int left, top, panelWidth, panelHeight;
	private int selected;
	private int listScroll, entryScroll, reminderScroll;

	// Draft of whatever is being edited. -1 means it is new.
	private int editIndex = -1;
	private Model.TodoList listDraft;
	private Model.Reminder reminderDraft;
	private String newEntry = "";
	private String hourText = "", minuteText = "", everyText = "";
	private String daysText = "", hoursText = "", minutesText = "";
	private String error = "";
	private EditBox entryBox;
	private EditBox titleBox;
	private Object pendingDelete;

	TickListScreen() {
		super(Component.literal("TickList"));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private void show(Mode next) {
		mode = next;
		error = "";
		pendingDelete = null;
		rebuildWidgets();
	}

	// ---- layout ----

	@Override
	protected void init() {
		panelWidth = Math.min(360, width - 12);
		panelHeight = Math.min(236, height - 12);
		left = (width - panelWidth) / 2;
		top = (height - panelHeight) / 2;
		entryBox = null;

		switch (mode) {
			case LISTS -> initLists();
			case REMINDERS -> initReminders();
			case CHOOSE -> initChoose();
			case EDIT_LIST -> initListEditor();
			case EDIT_REMINDER -> initReminderEditor();
		}
	}

	private Button button(String label, int x, int y, int w, Runnable action) {
		return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).pos(x, y).size(w, 16).build());
	}

	private EditBox field(int x, int y, int w, String value, int max, java.util.function.Consumer<String> onChange) {
		EditBox box = new EditBox(font, x, y, w, 16, Component.empty());
		box.setMaxLength(max);
		box.setValue(value);
		box.setResponder(onChange);
		return addRenderableWidget(box);
	}

	private void initHeader() {
		button("Lists", left + 6, top + 5, 60, () -> show(Mode.LISTS)).active = mode != Mode.LISTS;
		button("Reminders", left + 70, top + 5, 70, () -> show(Mode.REMINDERS)).active = mode != Mode.REMINDERS;
		button("+", left + panelWidth - 22, top + 5, 16, () -> {
			returnTo = mode;
			show(Mode.CHOOSE);
		});
	}

	private int sidebarWidth() {
		return Math.min(100, panelWidth / 3);
	}

	private int visibleRows() {
		return Math.max(1, (panelHeight - 54) / ROW);
	}

	private void initLists() {
		initHeader();
		List<Model.TodoList> lists = TickListClient.data.lists;
		selected = Math.clamp(selected, 0, Math.max(0, lists.size() - 1));
		listScroll = Math.clamp(listScroll, 0, Math.max(0, lists.size() - visibleRows()));

		for (int i = listScroll; i < Math.min(lists.size(), listScroll + visibleRows()); i++) {
			int index = i;
			String label = font.plainSubstrByWidth(lists.get(i).title, sidebarWidth() - 10);
			button(label, left + 6, top + 28 + (i - listScroll) * ROW, sidebarWidth(), () -> {
				selected = index;
				entryScroll = 0;
				pendingDelete = null;
				rebuildWidgets();
			}).active = i != selected;
		}

		if (lists.isEmpty()) return;

		Model.TodoList list = lists.get(selected);
		int y = top + panelHeight - 22;
		int x = left + sidebarWidth() + 14;
		button("Edit", x, y, 46, () -> editList(selected));
		button("Uncheck all", x + 50, y, 74, () -> {
			list.entries.forEach(entry -> entry.checked = false);
			Store.save(TickListClient.data);
		});
		button(pendingDelete == list ? "Confirm?" : "Delete", x + 128, y, 56, () -> {
			if (pendingDelete == list) {
				lists.remove(list);
				pendingDelete = null;
				Store.save(TickListClient.data);
			} else {
				pendingDelete = list;
			}

			rebuildWidgets();
		});
	}

	private int reminderRows() {
		return Math.max(1, (panelHeight - 34) / 30);
	}

	private void initReminders() {
		initHeader();
		List<Model.Reminder> reminders = TickListClient.data.reminders;
		reminderScroll = Math.clamp(reminderScroll, 0, Math.max(0, reminders.size() - reminderRows()));

		for (int i = reminderScroll; i < Math.min(reminders.size(), reminderScroll + reminderRows()); i++) {
			Model.Reminder reminder = reminders.get(i);
			int index = i;
			int y = top + 32 + (i - reminderScroll) * 30;
			int right = left + panelWidth - 6;
			button(reminder.pinned ? "Unpin" : "Pin", right - 190, y, 36, () -> {
				reminder.pinned = !reminder.pinned;
				Store.save(TickListClient.data);
				rebuildWidgets();
			});
			button("Restart", right - 152, y, 52, () -> {
				reminder.start(System.currentTimeMillis());
				Store.save(TickListClient.data);
			});
			button("Edit", right - 96, y, 36, () -> editReminder(index));
			button(pendingDelete == reminder ? "Sure?" : "Delete", right - 56, y, 50, () -> {
				if (pendingDelete == reminder) {
					reminders.remove(reminder);
					pendingDelete = null;
					Store.save(TickListClient.data);
				} else {
					pendingDelete = reminder;
				}

				rebuildWidgets();
			});
		}
	}

	private void initChoose() {
		int x = left + panelWidth / 2 - 70;
		button("New checklist", x, top + 50, 140, () -> editList(-1));
		button("New reminder", x, top + 72, 140, () -> editReminder(-1));
		button("Back", x, top + 104, 140, () -> show(returnTo));
	}

	// ---- list editor ----

	private void editList(int index) {
		editIndex = index;
		listDraft = new Model.TodoList();
		listDraft.color = COLORS[0];

		if (index >= 0) {
			Model.TodoList source = TickListClient.data.lists.get(index);
			listDraft.title = source.title;
			listDraft.color = source.color;
			listDraft.resetType = source.resetType;
			listDraft.hour = source.hour;
			listDraft.minute = source.minute;
			listDraft.every = source.every;
			listDraft.nextReset = source.nextReset;
			source.entries.forEach(entry -> listDraft.entries.add(new Model.Entry(entry.text, entry.checked)));
		}

		hourText = Integer.toString(listDraft.hour);
		minuteText = String.format("%02d", listDraft.minute);
		everyText = Integer.toString(listDraft.every);
		newEntry = "";
		entryScroll = 0;
		show(Mode.EDIT_LIST);
		setFocused(titleBox);
	}

	private int editorRows() {
		return Math.max(1, (panelHeight - 128) / ROW);
	}

	private void initListEditor() {
		int x = left + 8;
		int inner = panelWidth - 16;
		titleBox = field(x + 34, top + 22, inner - 108, listDraft.title, 48, v -> listDraft.title = v);
		button(colorName(listDraft.color), x + inner - 70, top + 22, 70, () -> {
			listDraft.color = nextColor(listDraft.color);
			rebuildWidgets();
		});

		String resetLabel = switch (listDraft.resetType) {
			case NEVER -> "Reset: never";
			case DAILY -> "Reset: daily";
			case EVERY_HOURS -> "Reset: every X hours";
			case EVERY_DAYS -> "Reset: every X days";
		};
		button(resetLabel, x, top + 42, 120, () -> {
			Model.ResetType[] types = Model.ResetType.values();
			listDraft.resetType = types[(listDraft.resetType.ordinal() + 1) % types.length];
			rebuildWidgets();
		});

		if (listDraft.resetType == Model.ResetType.EVERY_HOURS || listDraft.resetType == Model.ResetType.EVERY_DAYS) {
			field(x + 138, top + 42, 30, everyText, 3, v -> everyText = v);
		}

		if (listDraft.resetType == Model.ResetType.DAILY || listDraft.resetType == Model.ResetType.EVERY_DAYS) {
			field(x + 210, top + 42, 24, hourText, 2, v -> hourText = v);
			field(x + 242, top + 42, 24, minuteText, 2, v -> minuteText = v);
		}

		entryBox = field(x, top + 64, inner - 50, newEntry, 100, v -> newEntry = v);
		button("Add", x + inner - 46, top + 64, 46, this::addEntry);

		entryScroll = Math.clamp(entryScroll, 0, Math.max(0, listDraft.entries.size() - editorRows()));

		for (int i = entryScroll; i < Math.min(listDraft.entries.size(), entryScroll + editorRows()); i++) {
			Model.Entry entry = listDraft.entries.get(i);
			button("x", x + inner - 18, top + 84 + (i - entryScroll) * ROW, 18, () -> {
				listDraft.entries.remove(entry);
				rebuildWidgets();
			});
		}

		button("Save", left + panelWidth / 2 - 82, top + panelHeight - 22, 80, this::saveList);
		button("Cancel", left + panelWidth / 2 + 2, top + panelHeight - 22, 80, () -> show(Mode.LISTS));
	}

	private void addEntry() {
		if (newEntry.isBlank()) return;

		listDraft.entries.add(new Model.Entry(newEntry.strip(), false));
		newEntry = "";
		entryScroll = Integer.MAX_VALUE;
		rebuildWidgets();
		setFocused(entryBox);
	}

	private void saveList() {
		if (listDraft.title.isBlank()) {
			error = "Give the list a title.";
			return;
		}

		Model.ResetType type = listDraft.resetType;

		if (type == Model.ResetType.DAILY || type == Model.ResetType.EVERY_DAYS) {
			int hour = number(hourText, 0, 23);
			int minute = number(minuteText, 0, 59);

			if (hour < 0 || minute < 0) {
				error = "Time must be hour 0-23 and minute 0-59.";
				return;
			}

			listDraft.hour = hour;
			listDraft.minute = minute;
		}

		if (type == Model.ResetType.EVERY_HOURS || type == Model.ResetType.EVERY_DAYS) {
			int every = number(everyText, 1, 999);

			if (every < 0) {
				error = "Interval must be 1-999.";
				return;
			}

			listDraft.every = every;
		}

		// Text still in the box counts as an entry.
		if (!newEntry.isBlank()) listDraft.entries.add(new Model.Entry(newEntry.strip(), false));
		newEntry = "";

		List<Model.TodoList> lists = TickListClient.data.lists;
		Model.TodoList old = editIndex >= 0 ? lists.get(editIndex) : null;

		// Keep the running countdown unless the schedule itself changed.
		if (old == null || old.resetType != listDraft.resetType || old.hour != listDraft.hour
				|| old.minute != listDraft.minute || old.every != listDraft.every) {
			listDraft.schedule(System.currentTimeMillis(), ZoneId.systemDefault());
		} else {
			listDraft.nextReset = old.nextReset;
		}

		if (old == null) {
			lists.add(listDraft);
			selected = lists.size() - 1;
		} else {
			lists.set(editIndex, listDraft);
			selected = editIndex;
		}

		Store.save(TickListClient.data);
		show(Mode.LISTS);
	}

	// ---- reminder editor ----

	private void editReminder(int index) {
		editIndex = index;
		reminderDraft = new Model.Reminder();
		reminderDraft.color = COLORS[1];

		if (index >= 0) {
			Model.Reminder source = TickListClient.data.reminders.get(index);
			reminderDraft.title = source.title;
			reminderDraft.color = source.color;
			reminderDraft.duration = source.duration;
			reminderDraft.repeat = source.repeat;
			reminderDraft.pinned = source.pinned;
		}

		daysText = Long.toString(reminderDraft.duration / Model.DAY);
		hoursText = Long.toString(reminderDraft.duration % Model.DAY / Model.HOUR);
		minutesText = Long.toString(reminderDraft.duration % Model.HOUR / Model.MINUTE);
		show(Mode.EDIT_REMINDER);
		setFocused(titleBox);
	}

	private void initReminderEditor() {
		int x = left + 8;
		int inner = panelWidth - 16;
		titleBox = field(x + 34, top + 28, inner - 34, reminderDraft.title, 48, v -> reminderDraft.title = v);
		field(x + 34, top + 54, 36, daysText, 3, v -> daysText = v);
		field(x + 114, top + 54, 30, hoursText, 2, v -> hoursText = v);
		field(x + 194, top + 54, 30, minutesText, 2, v -> minutesText = v);
		button(reminderDraft.repeat ? "Repeats: yes" : "Repeats: no", x, top + 80, 100, () -> {
			reminderDraft.repeat = !reminderDraft.repeat;
			rebuildWidgets();
		});
		button(colorName(reminderDraft.color), x + 106, top + 80, 70, () -> {
			reminderDraft.color = nextColor(reminderDraft.color);
			rebuildWidgets();
		});
		button(reminderDraft.pinned ? "On screen: yes" : "On screen: no", x + 182, top + 80, 100, () -> {
			reminderDraft.pinned = !reminderDraft.pinned;
			rebuildWidgets();
		});
		button(editIndex < 0 ? "Start" : "Save & restart", left + panelWidth / 2 - 92, top + panelHeight - 22, 90, this::saveReminder);
		button("Cancel", left + panelWidth / 2 + 2, top + panelHeight - 22, 90, () -> show(Mode.REMINDERS));
	}

	private void saveReminder() {
		int days = number(daysText.isBlank() ? "0" : daysText, 0, 999);
		int hours = number(hoursText.isBlank() ? "0" : hoursText, 0, 23);
		int minutes = number(minutesText.isBlank() ? "0" : minutesText, 0, 59);

		if (reminderDraft.title.isBlank()) {
			error = "Give the reminder a title.";
		} else if (days < 0 || hours < 0 || minutes < 0 || days + hours + minutes == 0) {
			error = "Enter days 0-999, hours 0-23, minutes 0-59 (not all 0).";
		} else {
			reminderDraft.duration = days * Model.DAY + hours * Model.HOUR + minutes * Model.MINUTE;
			reminderDraft.start(System.currentTimeMillis());
			List<Model.Reminder> reminders = TickListClient.data.reminders;

			if (editIndex < 0) reminders.add(reminderDraft);
			else reminders.set(editIndex, reminderDraft);

			Store.save(TickListClient.data);
			show(Mode.REMINDERS);
		}
	}

	// ---- drawing and input ----

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		graphics.fill(left - 1, top - 1, left + panelWidth + 1, top + panelHeight + 1, 0xFF707070);
		graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xF0181818);
		super.extractRenderState(graphics, mouseX, mouseY, delta);

		switch (mode) {
			case LISTS -> drawList(graphics);
			case REMINDERS -> drawReminders(graphics);
			case CHOOSE -> graphics.centeredText(font, "What would you like to create?", width / 2, top + 28, 0xFFFFFFFF);
			case EDIT_LIST -> drawListEditor(graphics);
			case EDIT_REMINDER -> drawReminderEditor(graphics);
		}

		if (!error.isEmpty()) {
			graphics.centeredText(font, error, width / 2, top + panelHeight - 34, 0xFFFF6B6B);
		}
	}

	private int entryRows() {
		return Math.max(1, (panelHeight - 68) / ROW);
	}

	private void drawList(GuiGraphicsExtractor graphics) {
		List<Model.TodoList> lists = TickListClient.data.lists;
		int x = left + sidebarWidth() + 14;

		if (lists.isEmpty()) {
			graphics.text(font, "No lists yet. Press + to make one.", left + 12, top + 34, 0xFFA0A0A0);
			return;
		}

		Model.TodoList list = lists.get(Math.clamp(selected, 0, lists.size() - 1));
		int textWidth = left + panelWidth - x - 20;
		graphics.text(font, font.plainSubstrByWidth(list.title, textWidth), x, top + 28, list.color);

		if (list.resetType != Model.ResetType.NEVER) {
			String resets = "Resets in " + Model.formatRemaining(list.nextReset - System.currentTimeMillis());
			graphics.text(font, resets, x, top + 39, 0xFF808080);
		}

		entryScroll = Math.clamp(entryScroll, 0, Math.max(0, list.entries.size() - entryRows()));

		for (int i = entryScroll; i < Math.min(list.entries.size(), entryScroll + entryRows()); i++) {
			Model.Entry entry = list.entries.get(i);
			int y = top + 52 + (i - entryScroll) * ROW;
			graphics.fill(x, y, x + 11, y + 11, 0xFFB0B0B0);
			graphics.fill(x + 1, y + 1, x + 10, y + 10, 0xFF101010);
			if (entry.checked) graphics.fill(x + 3, y + 3, x + 8, y + 8, list.color);
			graphics.text(font, font.plainSubstrByWidth(entry.text, textWidth), x + 16, y + 2, entry.checked ? 0xFF808080 : 0xFFFFFFFF);
		}
	}

	private void drawReminders(GuiGraphicsExtractor graphics) {
		List<Model.Reminder> reminders = TickListClient.data.reminders;

		if (reminders.isEmpty()) {
			graphics.text(font, "No reminders yet. Press + to make one.", left + 12, top + 34, 0xFFA0A0A0);
			return;
		}

		for (int i = reminderScroll; i < Math.min(reminders.size(), reminderScroll + reminderRows()); i++) {
			Model.Reminder reminder = reminders.get(i);
			int y = top + 30 + (i - reminderScroll) * 30;
			String status = reminder.finished ? "Done" : Model.formatRemaining(reminder.dueAt - System.currentTimeMillis());
			if (reminder.repeat) status += " (repeats)";
			graphics.text(font, font.plainSubstrByWidth(reminder.title, panelWidth - 208), left + 10, y, reminder.color);
			graphics.text(font, status, left + 10, y + 12, 0xFFA0A0A0);
		}
	}

	private void drawListEditor(GuiGraphicsExtractor graphics) {
		int x = left + 8;
		graphics.text(font, editIndex < 0 ? "New checklist" : "Edit checklist", x, top + 8, 0xFFFFFFFF);
		graphics.text(font, "Title", x, top + 26, listDraft.color);

		if (listDraft.resetType == Model.ResetType.DAILY || listDraft.resetType == Model.ResetType.EVERY_DAYS) {
			graphics.text(font, "at", x + 196, top + 46, 0xFFA0A0A0);
			graphics.text(font, ":", x + 237, top + 46, 0xFFFFFFFF);
			graphics.text(font, "(24h)", x + 270, top + 46, 0xFF808080);
		}

		for (int i = entryScroll; i < Math.min(listDraft.entries.size(), entryScroll + editorRows()); i++) {
			String text = font.plainSubstrByWidth("- " + listDraft.entries.get(i).text, panelWidth - 44);
			graphics.text(font, text, x, top + 88 + (i - entryScroll) * ROW, 0xFFE0E0E0);
		}
	}

	private void drawReminderEditor(GuiGraphicsExtractor graphics) {
		int x = left + 8;
		graphics.text(font, editIndex < 0 ? "New reminder" : "Edit reminder", x, top + 10, 0xFFFFFFFF);
		graphics.text(font, "Title", x, top + 32, reminderDraft.color);
		graphics.text(font, "Days", x, top + 58, 0xFFA0A0A0);
		graphics.text(font, "Hours", x + 78, top + 58, 0xFFA0A0A0);
		graphics.text(font, "Mins", x + 164, top + 58, 0xFFA0A0A0);
		graphics.text(font, "Counts real time, even while the game is closed.", x, top + 104, 0xFF808080);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (mode == Mode.LISTS && event.button() == InputConstants.MOUSE_BUTTON_LEFT && !TickListClient.data.lists.isEmpty()) {
			Model.TodoList list = TickListClient.data.lists.get(Math.clamp(selected, 0, TickListClient.data.lists.size() - 1));
			int x = left + sidebarWidth() + 14;
			double mouseX = event.x();
			double offset = event.y() - (top + 52);

			if (mouseX >= x && mouseX <= left + panelWidth - 6 && offset >= 0) {
				int row = (int) (offset / ROW);
				int index = entryScroll + row;

				if (row < entryRows() && index < list.entries.size()) {
					Model.Entry entry = list.entries.get(index);
					entry.checked = !entry.checked;
					Store.save(TickListClient.data);
					return true;
				}
			}
		}

		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int step = scrollY > 0 ? -1 : scrollY < 0 ? 1 : 0;

		if (mode == Mode.LISTS && mouseX < left + sidebarWidth() + 10) listScroll += step;
		else if (mode == Mode.LISTS || mode == Mode.EDIT_LIST) entryScroll += step;
		else if (mode == Mode.REMINDERS) reminderScroll += step;
		else return false;

		entryScroll = Math.max(0, entryScroll);
		listScroll = Math.max(0, listScroll);
		reminderScroll = Math.max(0, reminderScroll);
		rebuildWidgets();
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		boolean typing = getFocused() instanceof EditBox;

		if (event.key() == InputConstants.KEY_ESCAPE && mode != Mode.LISTS && mode != Mode.REMINDERS) {
			show(mode == Mode.EDIT_REMINDER ? Mode.REMINDERS : mode == Mode.EDIT_LIST ? Mode.LISTS : returnTo);
			return true;
		}

		if (event.key() == InputConstants.KEY_RETURN && entryBox != null && getFocused() == entryBox) {
			addEntry();
			return true;
		}

		if (!typing && TickListClient.openKey.matches(event)) {
			onClose();
			return true;
		}

		return super.keyPressed(event);
	}

	// ---- helpers ----

	/** Parses a whole number in range, or returns -1. */
	private static int number(String text, int min, int max) {
		try {
			int value = Integer.parseInt(text.strip());
			return value >= min && value <= max ? value : -1;
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	private static int colorIndex(int color) {
		for (int i = 0; i < COLORS.length; i++) {
			if (COLORS[i] == color) return i;
		}

		return 0;
	}

	private static int nextColor(int color) {
		return COLORS[(colorIndex(color) + 1) % COLORS.length];
	}

	private static String colorName(int color) {
		return COLOR_NAMES[colorIndex(color)];
	}
}
