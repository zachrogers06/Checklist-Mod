package dev.checklistmod;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class ChecklistScreen extends Screen {
	private enum Mode { LISTS, REMINDERS, CHOOSE, SETTINGS, EDIT_LIST, EDIT_REMINDER }

	/** A clickable area in the scrolling Lists tab. */
	record Hit(String name, int x, int y, int width, int height, Runnable action) { }

	private static final int ROW = 18;
	private static final int[] COLORS = {0xFF4CAF50, 0xFF42A5F5, 0xFFFFB300, 0xFFEF5350, 0xFFAB47BC, 0xFFE0E0E0};
	private static final String[] COLOR_NAMES = {"Green", "Blue", "Gold", "Red", "Purple", "White"};

	private Mode mode = Mode.LISTS;
	private Mode returnTo = Mode.LISTS;
	private int left, top, panelWidth, panelHeight;
	private int listScroll, entryScroll, reminderScroll;
	final List<Hit> hits = new ArrayList<>();
	private int listContentHeight;
	private final List<int[]> boxes = new ArrayList<>();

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
	private boolean focusTitle, focusEntry;
	/** Where the colon between the hour and minute boxes goes; 0 when there are none. */
	private int colonX;
	private Object pendingDelete;

	ChecklistScreen() {
		super(Component.literal("Checklist Mod"));
	}

	@Override
	public void tick() {
		if (focusTitle && titleBox != null) setFocused(titleBox);
		if (focusEntry && entryBox != null) setFocused(entryBox);
		focusTitle = focusEntry = false;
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
		panelWidth = Math.min(460, width - 12);
		panelHeight = Math.min(260, height - 12);
		left = (width - panelWidth) / 2;
		top = (height - panelHeight) / 2;
		entryBox = null;
		titleBox = null;
		boxes.clear();
		colonX = 0;
		hits.clear();

		switch (mode) {
			case LISTS -> initHeader();
			case REMINDERS -> initReminders();
			case CHOOSE -> initChoose();
			case SETTINGS -> initSettings();
			case EDIT_LIST -> initListEditor();
			case EDIT_REMINDER -> initReminderEditor();
		}
	}

	private FlatButton button(String label, int x, int y, int w, Runnable action) {
		return addRenderableWidget(new FlatButton(x, y, w, 16, label, action));
	}

	/** A text field on a rounded background drawn by this screen. */
	private EditBox field(int x, int y, int w, String value, int max, String hint, java.util.function.Consumer<String> onChange) {
		boxes.add(new int[] {x, y, w});
		EditBox box = new EditBox(font, x + 5, y + 4, w - 10, 10, Component.literal(hint));
		box.setBordered(false);
		box.setTextShadow(false);
		box.setTextColor(Ui.theme().text);
		box.setMaxLength(max);
		box.setValue(value);
		box.setHint(Component.literal(hint).withColor(Ui.theme().muted & 0xFFFFFF));
		box.setResponder(onChange);
		return addRenderableWidget(box);
	}

	private void initHeader() {
		FlatButton lists = button("Lists", width / 2 - 74, top + 6, 72, () -> show(Mode.LISTS));
		FlatButton reminders = button("Reminders", width / 2 + 2, top + 6, 72, () -> show(Mode.REMINDERS));
		lists.selected = mode == Mode.LISTS;
		reminders.selected = mode == Mode.REMINDERS;
		button("New", left + panelWidth - 44, top + 6, 16, () -> {
			returnTo = mode;
			show(Mode.CHOOSE);
		}).icon(FlatButton.Icon.PLUS);
		button("Settings", left + panelWidth - 24, top + 6, 16, () -> {
			returnTo = mode;
			show(Mode.SETTINGS);
		}).icon(FlatButton.Icon.GEAR);
	}

	private int reminderRows() {
		return Math.max(1, (panelHeight - 32) / 44);
	}

	private void initReminders() {
		initHeader();
		List<Model.Reminder> reminders = ChecklistModClient.data.reminders;
		reminderScroll = Math.clamp(reminderScroll, 0, Math.max(0, reminders.size() - reminderRows()));

		for (int i = reminderScroll; i < Math.min(reminders.size(), reminderScroll + reminderRows()); i++) {
			Model.Reminder reminder = reminders.get(i);
			int index = i;
			int y = top + 46 + (i - reminderScroll) * 44;
			int x = width / 2 - 103;
			button(reminder.pinned ? "Unpin" : "Pin", x, y, 44, () -> {
				reminder.pinned = !reminder.pinned;
				Store.save(ChecklistModClient.data);
				rebuildWidgets();
			});
			button("Restart", x + 48, y, 58, () -> {
				reminder.start(System.currentTimeMillis());
				Store.save(ChecklistModClient.data);
			});
			button("Edit", x + 110, y, 44, () -> editReminder(index));
			button(pendingDelete == reminder ? "Sure?" : "Delete", x + 158, y, 48, () -> {
				if (pendingDelete == reminder) {
					reminders.remove(reminder);
					pendingDelete = null;
					Store.save(ChecklistModClient.data);
				} else {
					pendingDelete = reminder;
				}

				rebuildWidgets();
			});
		}
	}

	private void initChoose() {
		int x = width / 2 - 70;
		button("New checklist", x, top + 50, 140, () -> editList(-1));
		button("New reminder", x, top + 72, 140, () -> editReminder(-1));
		button("Back", x, top + 104, 140, () -> show(returnTo));
	}

	private void initSettings() {
		Model.Data data = ChecklistModClient.data;
		button("Fewer", width / 2 - 62, top + 48, 36, () -> setColumns(data.columns - 1)).active = data.columns > 1;
		button("More", width / 2 + 26, top + 48, 36, () -> setColumns(data.columns + 1)).active = data.columns < Model.MAX_COLUMNS;
		Theme[] themes = Theme.values();

		for (int i = 0; i < themes.length; i++) {
			Theme theme = themes[i];
			FlatButton choice = button(theme.label, width / 2 - 138 + i % 4 * 70, top + 96 + i / 4 * 22, 66, () -> {
				data.theme = theme;
				Store.save(data);
				rebuildWidgets();
			});
			choice.swatch = theme == Theme.BLACK ? 0xFF000000 : theme == Theme.WHITE ? 0xFFFFFFFF : theme.accent;
			choice.selected = data.theme == theme;
		}

		button("Done", width / 2 - 50, top + panelHeight - 24, 100, () -> show(returnTo));
	}

	private void setColumns(int columns) {
		ChecklistModClient.data.columns = Math.clamp(columns, 1, Model.MAX_COLUMNS);
		Store.save(ChecklistModClient.data);
		rebuildWidgets();
	}

	// ---- list editor ----

	private void editList(int index) {
		editIndex = index;
		listDraft = new Model.TodoList();
		listDraft.color = COLORS[0];

		if (index >= 0) {
			Model.TodoList source = ChecklistModClient.data.lists.get(index);
			listDraft.title = source.title;
			listDraft.color = source.color;
			listDraft.resetType = source.resetType;
			listDraft.hour = source.hour;
			listDraft.minute = source.minute;
			listDraft.every = source.every;
			listDraft.nextReset = source.nextReset;
			listDraft.open = source.open;
			source.entries.forEach(entry -> listDraft.entries.add(new Model.Entry(entry.text, entry.checked)));
		}

		hourText = Integer.toString(listDraft.hour);
		minuteText = String.format("%02d", listDraft.minute);
		everyText = Integer.toString(listDraft.every);
		newEntry = "";
		entryScroll = 0;
		show(Mode.EDIT_LIST);
		focusTitle = true;
	}

	private int contentWidth() {
		return Math.min(300, panelWidth - 16);
	}

	private int editorRows() {
		return Math.max(1, (panelHeight - 118) / ROW);
	}

	private void initListEditor() {
		int content = contentWidth();
		int x = width / 2 - content / 2;
		titleBox = field(x, top + 22, content - 74, listDraft.title, 48, "Title", v -> listDraft.title = v);
		button(colorName(listDraft.color), x + content - 70, top + 22, 70, () -> {
			listDraft.color = nextColor(listDraft.color);
			rebuildWidgets();
		}).swatch = listDraft.color;

		String resetLabel = switch (listDraft.resetType) {
			case NEVER -> "Reset: never";
			case DAILY -> "Reset: daily";
			case EVERY_HOURS -> "Reset: every X hours";
			case EVERY_DAYS -> "Reset: every X days";
		};
		boolean interval = listDraft.resetType == Model.ResetType.EVERY_HOURS || listDraft.resetType == Model.ResetType.EVERY_DAYS;
		boolean timed = listDraft.resetType == Model.ResetType.DAILY || listDraft.resetType == Model.ResetType.EVERY_DAYS;
		// Centre whatever this schedule type needs as one group.
		int groupWidth = 130 + (interval ? 38 : 0) + (timed ? 66 : 0);
		int next = width / 2 - groupWidth / 2;
		button(resetLabel, next, top + 42, 130, () -> {
			Model.ResetType[] types = Model.ResetType.values();
			listDraft.resetType = types[(listDraft.resetType.ordinal() + 1) % types.length];
			rebuildWidgets();
		});
		next += 134;

		if (interval) {
			field(next, top + 42, 34, everyText, 3, "X", v -> everyText = v);
			next += 38;
		}

		if (timed) {
			field(next, top + 42, 28, hourText, 2, "HH", v -> hourText = v);
			field(next + 34, top + 42, 28, minuteText, 2, "MM", v -> minuteText = v);
			colonX = next + 31;
		}

		entryBox = field(x, top + 64, content - 50, newEntry, 100, "New entry", v -> newEntry = v);
		button("Add", x + content - 46, top + 64, 46, this::addEntry);

		entryScroll = Math.clamp(entryScroll, 0, Math.max(0, listDraft.entries.size() - editorRows()));

		for (int i = entryScroll; i < Math.min(listDraft.entries.size(), entryScroll + editorRows()); i++) {
			Model.Entry entry = listDraft.entries.get(i);
			button("x", x + content - 18, top + 84 + (i - entryScroll) * ROW, 18, () -> {
				listDraft.entries.remove(entry);
				rebuildWidgets();
			});
		}

		button("Save", width / 2 - 82, top + panelHeight - 22, 80, this::saveList);
		button("Cancel", width / 2 + 2, top + panelHeight - 22, 80, () -> show(Mode.LISTS));
	}

	private void addEntry() {
		if (newEntry.isBlank()) return;

		listDraft.entries.add(new Model.Entry(newEntry.strip(), false));
		newEntry = "";
		entryScroll = Integer.MAX_VALUE;
		rebuildWidgets();
		focusEntry = true;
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

		List<Model.TodoList> lists = ChecklistModClient.data.lists;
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
		} else {
			lists.set(editIndex, listDraft);
		}

		Store.save(ChecklistModClient.data);
		show(Mode.LISTS);
	}

	// ---- reminder editor ----

	private void editReminder(int index) {
		editIndex = index;
		reminderDraft = new Model.Reminder();
		reminderDraft.color = COLORS[1];

		if (index >= 0) {
			Model.Reminder source = ChecklistModClient.data.reminders.get(index);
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
		focusTitle = true;
	}

	private void initReminderEditor() {
		int content = contentWidth();
		titleBox = field(width / 2 - content / 2, top + 24, content, reminderDraft.title, 48, "Title", v -> reminderDraft.title = v);
		field(width / 2 - 100, top + 60, 56, daysText, 3, "0", v -> daysText = v);
		field(width / 2 - 28, top + 60, 56, hoursText, 2, "0", v -> hoursText = v);
		field(width / 2 + 44, top + 60, 56, minutesText, 2, "0", v -> minutesText = v);
		button(reminderDraft.repeat ? "Repeats: yes" : "Repeats: no", width / 2 - 139, top + 84, 100, () -> {
			reminderDraft.repeat = !reminderDraft.repeat;
			rebuildWidgets();
		});
		button(colorName(reminderDraft.color), width / 2 - 35, top + 84, 70, () -> {
			reminderDraft.color = nextColor(reminderDraft.color);
			rebuildWidgets();
		}).swatch = reminderDraft.color;
		button(reminderDraft.pinned ? "On screen: yes" : "On screen: no", width / 2 + 39, top + 84, 100, () -> {
			reminderDraft.pinned = !reminderDraft.pinned;
			rebuildWidgets();
		});
		button(editIndex < 0 ? "Start" : "Save & restart", width / 2 - 92, top + panelHeight - 22, 90, this::saveReminder);
		button("Cancel", width / 2 + 2, top + panelHeight - 22, 90, () -> show(Mode.REMINDERS));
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
			List<Model.Reminder> reminders = ChecklistModClient.data.reminders;

			if (editIndex < 0) reminders.add(reminderDraft);
			else reminders.set(editIndex, reminderDraft);

			Store.save(ChecklistModClient.data);
			show(Mode.REMINDERS);
		}
	}

	// ---- drawing and input ----

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		Theme theme = Ui.theme();
		Ui.round(graphics, left, top, panelWidth, panelHeight, theme.panel);

		for (int[] box : boxes) {
			Ui.round(graphics, box[0], box[1], box[2], 16, theme.surface);
		}

		if (mode == Mode.REMINDERS) drawReminders(graphics);
		super.extractRenderState(graphics, mouseX, mouseY, delta);

		switch (mode) {
			case LISTS -> drawLists(graphics, mouseX, mouseY);
			case CHOOSE -> Ui.centered(graphics, font, "What would you like to create?", width / 2, top + 28, theme.text);
			case SETTINGS -> drawSettings(graphics);
			case EDIT_LIST -> drawListEditor(graphics);
			case EDIT_REMINDER -> drawReminderEditor(graphics);
			default -> { }
		}

		if (!error.isEmpty()) {
			Ui.centered(graphics, font, error, width / 2, top + panelHeight - 34, theme.ink(0xFFFF6B6B));
		}
	}

	private int listViewTop() {
		return top + 28;
	}

	private int listViewBottom() {
		return top + panelHeight - 6;
	}

	/** Every list as a dropdown card, dealt into the chosen number of columns. */
	private void drawLists(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		List<Model.TodoList> lists = ChecklistModClient.data.lists;
		hits.clear();

		if (lists.isEmpty()) {
			Ui.centered(graphics, font, "No lists yet. Press + to make one.", width / 2, top + 40, Ui.theme().muted);
			return;
		}

		int columns = ChecklistModClient.data.columns;
		int columnWidth = (panelWidth - 12 - (columns - 1) * 4) / columns;
		int[] heights = new int[columns];
		listScroll = Math.clamp(listScroll, 0, Math.max(0, listContentHeight - (listViewBottom() - listViewTop())));
		graphics.enableScissor(left, listViewTop(), left + panelWidth, listViewBottom());

		for (int i = 0; i < lists.size(); i++) {
			int column = i % columns;
			int x = left + 6 + column * (columnWidth + 4);
			int y = listViewTop() + heights[column] - listScroll;
			heights[column] += drawCard(graphics, i, x, y, columnWidth, mouseX, mouseY) + 4;
		}

		graphics.disableScissor();
		listContentHeight = 0;

		for (int height : heights) listContentHeight = Math.max(listContentHeight, height - 4);
	}

	private int drawCard(GuiGraphicsExtractor graphics, int index, int x, int y, int w, int mouseX, int mouseY) {
		Theme theme = Ui.theme();
		Model.TodoList list = ChecklistModClient.data.lists.get(index);
		int cardHeight = list.open ? 18 + list.entries.size() * 14 + 20 : 18;
		Ui.round(graphics, x, y, w, cardHeight, theme.card);

		boolean overHeader = hovered(x, y, w, 18, mouseX, mouseY);
		if (overHeader) Ui.round(graphics, x, y, w, 18, theme.surface);
		drawArrow(graphics, x + 5, y + 6, list.open, theme.muted);

		// Title on the left, time until reset on the right of the same row.
		String timer = list.resetType == Model.ResetType.NEVER ? "" : Model.formatShort(list.nextReset - System.currentTimeMillis());
		int timerWidth = timer.isEmpty() ? 0 : font.width(timer) + 4;
		Ui.text(graphics, font, font.plainSubstrByWidth(list.title, w - 20 - timerWidth), x + 15, y + 5, theme.ink(list.color));
		if (!timer.isEmpty()) Ui.text(graphics, font, timer, x + w - timerWidth, y + 5, theme.muted);
		hit("header " + index, x, y, w, 18, () -> list.open = !list.open);

		if (!list.open) return cardHeight;

		int rowY = y + 18;

		for (int i = 0; i < list.entries.size(); i++) {
			Model.Entry entry = list.entries.get(i);
			if (hovered(x, rowY, w, 14, mouseX, mouseY)) graphics.fill(x + 2, rowY, x + w - 2, rowY + 14, theme.surface);
			Ui.round(graphics, x + 5, rowY + 2, 10, 10, theme.muted);
			graphics.fill(x + 6, rowY + 3, x + 14, rowY + 11, entry.checked ? theme.ink(list.color) : theme.card | 0xFF000000);
			Ui.text(graphics, font, font.plainSubstrByWidth(entry.text, w - 24), x + 19, rowY + 3, entry.checked ? theme.muted : theme.text);
			hit("entry " + index + " " + i, x, rowY, w, 14, () -> entry.checked = !entry.checked);
			rowY += 14;
		}

		int third = (w - 12) / 3;
		boolean deleting = pendingDelete == list;
		action(graphics, "edit " + index, "Edit", x + 4, rowY + 2, third, mouseX, mouseY, () -> editList(index));
		action(graphics, "clear " + index, "Clear", x + 6 + third, rowY + 2, third, mouseX, mouseY,
				() -> list.entries.forEach(entry -> entry.checked = false));
		action(graphics, "delete " + index, deleting ? "Sure?" : third < 36 ? "Del" : "Delete", x + 8 + third * 2, rowY + 2, third, mouseX, mouseY, () -> {
			if (pendingDelete == list) {
				ChecklistModClient.data.lists.remove(list);
				pendingDelete = null;
			} else {
				pendingDelete = list;
			}
		});
		return cardHeight;
	}

	private void action(GuiGraphicsExtractor graphics, String name, String label, int x, int y, int w, int mouseX, int mouseY, Runnable run) {
		Theme theme = Ui.theme();
		Ui.round(graphics, x, y, w, 14, hovered(x, y, w, 14, mouseX, mouseY) ? theme.hover : theme.surface);
		Ui.centered(graphics, font, font.plainSubstrByWidth(label, w), x + w / 2, y + 3, theme.text);
		hit(name, x, y, w, 14, run);
	}

	private static void drawArrow(GuiGraphicsExtractor graphics, int x, int y, boolean open, int color) {
		for (int i = 0; i < 3; i++) {
			if (open) graphics.fill(x + i, y + 1 + i, x + 6 - i, y + 2 + i, color);
			else graphics.fill(x + 1 + i, y + i, x + 2 + i, y + 6 - i, color);
		}
	}

	private boolean hovered(int x, int y, int w, int h, double mouseX, double mouseY) {
		return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h
				&& mouseY >= listViewTop() && mouseY < listViewBottom();
	}

	/** Records a clickable area, trimmed to the visible part of the scroll view. */
	private void hit(String name, int x, int y, int w, int h, Runnable action) {
		int from = Math.max(y, listViewTop());
		int to = Math.min(y + h, listViewBottom());
		if (to > from) hits.add(new Hit(name, x, from, w, to - from, action));
	}

	private void drawReminders(GuiGraphicsExtractor graphics) {
		Theme theme = Ui.theme();
		List<Model.Reminder> reminders = ChecklistModClient.data.reminders;

		if (reminders.isEmpty()) {
			Ui.centered(graphics, font, "No reminders yet. Press + to make one.", width / 2, top + 40, theme.muted);
			return;
		}

		int cardWidth = Math.min(300, panelWidth - 16);

		for (int i = reminderScroll; i < Math.min(reminders.size(), reminderScroll + reminderRows()); i++) {
			Model.Reminder reminder = reminders.get(i);
			int y = top + 28 + (i - reminderScroll) * 44;
			Ui.round(graphics, width / 2 - cardWidth / 2, y, cardWidth, 40, theme.card);
			String status = reminder.finished ? "Done" : Model.formatRemaining(reminder.dueAt - System.currentTimeMillis());
			if (reminder.repeat) status += " (repeats)";
			String title = font.plainSubstrByWidth(reminder.title, cardWidth - font.width(status) - 24);
			int start = width / 2 - (font.width(title) + 8 + font.width(status)) / 2;
			Ui.text(graphics, font, title, start, y + 6, theme.ink(reminder.color));
			Ui.text(graphics, font, status, start + font.width(title) + 8, y + 6, theme.muted);
		}
	}

	private void drawSettings(GuiGraphicsExtractor graphics) {
		Theme theme = Ui.theme();
		Ui.centered(graphics, font, "Settings", width / 2, top + 10, theme.text);
		Ui.centered(graphics, font, "List columns", width / 2, top + 34, theme.muted);
		Ui.centered(graphics, font, Integer.toString(ChecklistModClient.data.columns), width / 2, top + 52, theme.text);
		Ui.centered(graphics, font, "Theme", width / 2, top + 82, theme.muted);
	}

	private void drawListEditor(GuiGraphicsExtractor graphics) {
		Theme theme = Ui.theme();
		int content = contentWidth();
		int x = width / 2 - content / 2;
		Ui.centered(graphics, font, editIndex < 0 ? "New checklist" : "Edit checklist", width / 2, top + 9, theme.text);
		if (colonX != 0) Ui.centered(graphics, font, ":", colonX, top + 46, theme.text);

		for (int i = entryScroll; i < Math.min(listDraft.entries.size(), entryScroll + editorRows()); i++) {
			int y = top + 84 + (i - entryScroll) * ROW;
			Ui.round(graphics, x, y, content - 22, 16, theme.surface);
			Ui.text(graphics, font, font.plainSubstrByWidth(listDraft.entries.get(i).text, content - 32), x + 5, y + 4, theme.text);
		}
	}

	private void drawReminderEditor(GuiGraphicsExtractor graphics) {
		Theme theme = Ui.theme();
		Ui.centered(graphics, font, editIndex < 0 ? "New reminder" : "Edit reminder", width / 2, top + 10, theme.text);
		Ui.centered(graphics, font, "Days", width / 2 - 72, top + 48, theme.muted);
		Ui.centered(graphics, font, "Hours", width / 2, top + 48, theme.muted);
		Ui.centered(graphics, font, "Mins", width / 2 + 72, top + 48, theme.muted);
		Ui.centered(graphics, font, "Counts real time, even while the game is closed.", width / 2, top + 108, theme.muted);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (mode == Mode.LISTS && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			for (Hit hit : hits) {
				if (event.x() >= hit.x() && event.x() < hit.x() + hit.width() && event.y() >= hit.y() && event.y() < hit.y() + hit.height()) {
					if (!hit.name().startsWith("delete")) pendingDelete = null;
					hit.action().run();
					Store.save(ChecklistModClient.data);
					return true;
				}
			}
		}

		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int step = scrollY > 0 ? -1 : scrollY < 0 ? 1 : 0;

		if (mode == Mode.LISTS) {
			// Clamped when drawn, once the content height is known.
			listScroll = Math.max(0, listScroll + step * 16);
			return true;
		}

		if (mode == Mode.EDIT_LIST) entryScroll = Math.max(0, entryScroll + step);
		else if (mode == Mode.REMINDERS) reminderScroll = Math.max(0, reminderScroll + step);
		else return false;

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

		if (!typing && ChecklistModClient.openKey.matches(event)) {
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
