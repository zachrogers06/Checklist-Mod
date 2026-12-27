package dev.checklistmod;

import java.time.ZoneId;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.components.events.GuiEventListener;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

@SuppressWarnings("UnstableApiUsage")
public class SmokeTest implements FabricClientGameTest {
	private static void require(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
		System.out.println("SMOKE ok: " + what);
	}

	/** Moves the mouse to a point in GUI coordinates and left-clicks. */
	private static void click(ClientGameTestContext context, double x, double y) {
		double scale = context.computeOnClient(client -> (double) client.getWindow().getGuiScale());
		context.getInput().setCursorPos(x * scale, y * scale);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private static void press(ClientGameTestContext context, String label) {
		double[] at = context.computeOnClient(client -> {
			for (GuiEventListener child : client.gui.screen().children()) {
				if (child instanceof FlatButton button && button.getMessage().getString().equals(label)) {
					return new double[] {button.getX() + button.getWidth() / 2.0, button.getY() + button.getHeight() / 2.0};
				}
			}

			throw new AssertionError("no button " + label);
		});
		click(context, at[0], at[1]);
	}

	private static void hit(ClientGameTestContext context, String name) {
		double[] at = context.computeOnClient(client -> {
			for (ChecklistScreen.Hit hit : ((ChecklistScreen) client.gui.screen()).hits) {
				if (hit.name().equals(name)) return new double[] {hit.x() + hit.width() / 2.0, hit.y() + hit.height() / 2.0};
			}

			throw new AssertionError("no area " + name);
		});
		click(context, at[0], at[1]);
	}

	private static Model.TodoList list(String title, int color, Model.ResetType type, String... entries) {
		Model.TodoList list = new Model.TodoList();
		list.title = title;
		list.color = color;
		list.resetType = type;
		list.every = 6;
		list.schedule(System.currentTimeMillis(), ZoneId.systemDefault());
		for (String entry : entries) list.entries.add(new Model.Entry(entry, false));
		return list;
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();

			context.getInput().pressKey(InputConstants.KEY_K);
			context.waitForScreen(ChecklistScreen.class);
			require(true, "hotkey opens the screen");
			context.takeScreenshot("a_empty");

			press(context, "New");
			press(context, "New checklist");
			context.getInput().typeChars("Typed list");
			press(context, "Reset: never");
			context.takeScreenshot("b_new_list");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTick();

			press(context, "New");
			press(context, "New reminder");
			context.getInput().typeChars("Typed reminder");
			context.takeScreenshot("c_new_reminder");
			press(context, "Start");
			require(context.computeOnClient(client -> ChecklistModClient.data.reminders.size() == 1), "a reminder can be created");
			context.runOnClient(client -> ChecklistModClient.data.reminders.get(0).pinned = true);
			press(context, "Lists");
			press(context, "Reminders");
			context.takeScreenshot("d_reminders");

			context.runOnClient(client -> {
				ChecklistModClient.data.lists.add(list("Daily chores", 0xFF4CAF50, Model.ResetType.DAILY, "Feed the animals", "Harvest wheat"));
				ChecklistModClient.data.lists.add(list("Mining trip", 0xFF42A5F5, Model.ResetType.NEVER, "Torches", "Food", "Spare pickaxe"));
				ChecklistModClient.data.lists.add(list("Villager trades", 0xFFFFB300, Model.ResetType.EVERY_HOURS, "Librarian", "Farmer"));
				ChecklistModClient.data.lists.add(list("Build ideas", 0xFFE0E0E0, Model.ResetType.NEVER, "Lighthouse"));
			});
			press(context, "Lists");
			context.waitTick();
			hit(context, "entry 0 0");
			require(context.computeOnClient(client -> ChecklistModClient.data.lists.get(0).entries.get(0).checked), "clicking an entry ticks it");
			context.takeScreenshot("e_two_columns");
			hit(context, "header 1");
			require(context.computeOnClient(client -> !ChecklistModClient.data.lists.get(1).open), "clicking a title closes its dropdown");
			context.takeScreenshot("f_dropdown_closed");

			press(context, "Settings");
			context.takeScreenshot("g_settings");
			press(context, "More");
			press(context, "More");
			require(context.computeOnClient(client -> ChecklistModClient.data.columns == 4), "columns can be changed");
			press(context, "Done");
			context.takeScreenshot("h_four_columns");

			for (Theme theme : Theme.values()) {
				press(context, "Settings");
				press(context, theme.label);
				press(context, "Done");
				require(context.computeOnClient(client -> ChecklistModClient.data.theme == theme), "theme " + theme.label);
				context.takeScreenshot("i_theme_" + theme.ordinal() + "_" + theme.label);
			}

			context.runOnClient(client -> ChecklistModClient.data.theme = Theme.WHITE);
			press(context, "Reminders");
			context.takeScreenshot("j_white_reminders");
			press(context, "Edit");
			context.takeScreenshot("k_white_editor");
			context.setScreen(() -> null);

			context.runOnClient(client -> {
				ChecklistModClient.data.theme = Theme.PURPLE;
				Model.Reminder due = new Model.Reminder();
				due.title = "Time is up";
				due.color = 0xFFFFB300;
				due.start(System.currentTimeMillis() - 2 * Model.HOUR);
				ChecklistModClient.data.reminders.add(due);
			});
			context.waitTicks(25);
			require(context.computeOnClient(client -> ChecklistModClient.data.reminders.get(1).ringing), "an overdue reminder rings");
			context.takeScreenshot("l_hud");

			context.runOnClient(client -> client.player.connection.sendCommand("checklist"));
			context.waitForScreen(LayoutScreen.class);
			require(true, "/checklist opens the layout screen");
			context.takeScreenshot("m_layout");
			require(context.computeOnClient(client -> Store.load().columns == 4), "settings are saved to disk");
			context.setScreen(() -> null);
		}

		context.waitTicks(20);
		context.takeScreenshot("n_title_screen_popup");
		double[] popup = context.computeOnClient(client -> new double[] {client.getWindow().getGuiScaledWidth() / 2.0,
				client.getWindow().getGuiScaledHeight() * 0.02 + 20});
		click(context, popup[0], popup[1]);
		require(context.computeOnClient(client -> !ChecklistModClient.data.reminders.get(1).ringing), "the pop-up can be dismissed on the title screen");
	}
}
