package dev.checklistmod;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Objects;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.loader.api.FabricLoader;

/** Reads and writes config/checklist-mod.json. */
public final class Store {
	private static final Logger LOG = LoggerFactory.getLogger("checklist-mod");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("checklist-mod.json");
	}

	/** Version 1 used a different file name; carry its data over once. */
	private static void importVersionOne(Path file) {
		Path old = file.resolveSibling("ticklist.json");
		if (Files.exists(file) || !Files.exists(old)) return;

		try {
			Files.copy(old, file);
		} catch (IOException e) {
			LOG.error("Could not import {}", old, e);
		}
	}

	public static Model.Data load() {
		Path file = file();
		importVersionOne(file);
		if (!Files.exists(file)) return new Model.Data();

		try {
			Model.Data data = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Model.Data.class);
			if (data == null) return new Model.Data();
			clean(data);
			return data;
		} catch (IOException | RuntimeException e) {
			LOG.error("Could not read {}; keeping a copy and starting empty", file, e);

			try {
				Files.copy(file, file.resolveSibling("checklist-mod.broken-" + System.currentTimeMillis() + ".json"));
			} catch (IOException copyError) {
				LOG.error("Could not back up {}", file, copyError);
			}

			return new Model.Data();
		}
	}

	/** Repairs gaps left by hand-editing the file. */
	private static void clean(Model.Data data) {
		if (data.lists == null) data.lists = new ArrayList<>();
		if (data.reminders == null) data.reminders = new ArrayList<>();
		data.lists.removeIf(Objects::isNull);
		data.reminders.removeIf(Objects::isNull);
		if (data.popup == null) data.popup = new Model.Data().popup;
		if (data.pins == null) data.pins = new Model.Data().pins;
		data.popup.clean();
		data.pins.clean();
		data.columns = Math.clamp(data.columns, 1, Model.MAX_COLUMNS);
		if (data.theme == null) data.theme = Model.Data.DEFAULT_THEME;

		for (Model.TodoList list : data.lists) {
			if (list.title == null) list.title = "";
			if (list.resetType == null) list.resetType = Model.ResetType.NEVER;
			if (list.entries == null) list.entries = new ArrayList<>();
			list.entries.removeIf(entry -> entry == null || entry.text == null);
			list.hour = Math.clamp(list.hour, 0, 23);
			list.minute = Math.clamp(list.minute, 0, 59);
		}

		for (Model.Reminder reminder : data.reminders) {
			if (reminder.title == null) reminder.title = "";
		}
	}

	public static void save(Model.Data data) {
		Path file = file();
		Path temp = file.resolveSibling("checklist-mod.json.tmp");

		try {
			Files.createDirectories(file.getParent());
			Files.writeString(temp, GSON.toJson(data), StandardCharsets.UTF_8);
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			LOG.error("Could not save {}", file, e);
		}
	}

	private Store() { }
}
