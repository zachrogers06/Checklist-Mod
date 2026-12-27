package dev.ticklist;

import java.time.ZoneId;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

@SuppressWarnings("UnstableApiUsage")
public class SmokeTest implements FabricClientGameTest {
	private static void step(String name) {
		System.out.println("SMOKE ok: " + name);
	}

	private static void require(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
		step(what);
	}

	/** Moves the mouse to a point in GUI coordinates and left-clicks. */
	private static void click(ClientGameTestContext context, double x, double y) {
		double scale = context.computeOnClient(client -> (double) client.getWindow().getGuiScale());
		context.getInput().setCursorPos(x * scale, y * scale);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();

			context.getInput().pressKey(InputConstants.KEY_K);
			context.waitForScreen(TickListScreen.class);
			step("hotkey opens the screen");
			context.takeScreenshot("a_empty");

			context.clickScreenButton("+");
			context.takeScreenshot("b_choose");
			context.clickScreenButton("New checklist");
			context.getInput().typeChars("Typed title");
			context.takeScreenshot("c_new_list");
			context.setScreen(() -> null);

			context.runOnClient(client -> {
				Model.TodoList list = new Model.TodoList();
				list.title = "Daily chores";
				list.color = 0xFF4CAF50;
				list.resetType = Model.ResetType.DAILY;
				list.schedule(System.currentTimeMillis(), ZoneId.systemDefault());
				list.entries.add(new Model.Entry("Feed the animals", false));
				list.entries.add(new Model.Entry("Harvest wheat", false));
				TickListClient.data.lists.add(list);

				Model.Reminder reminder = new Model.Reminder();
				reminder.title = "Check the furnaces";
				reminder.color = 0xFF42A5F5;
				reminder.duration = 2 * Model.DAY;
				reminder.pinned = true;
				reminder.start(System.currentTimeMillis());
				TickListClient.data.reminders.add(reminder);
				client.gui.setScreen(new TickListScreen());
			});
			context.waitTicks(2);

			// First checkbox: same layout maths as the screen.
			int[] size = context.computeOnClient(client -> new int[] {client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight()});
			int panelWidth = Math.min(360, size[0] - 12);
			int panelHeight = Math.min(236, size[1] - 12);
			int left = (size[0] - panelWidth) / 2;
			int top = (size[1] - panelHeight) / 2;
			click(context, left + Math.min(100, panelWidth / 3) + 19, top + 57);
			require(context.computeOnClient(client -> TickListClient.data.lists.get(0).entries.get(0).checked), "clicking a checkbox ticks it");
			context.takeScreenshot("d_list");
			context.clickScreenButton("Edit");
			context.takeScreenshot("d2_edit_list");
			context.clickScreenButton("Cancel");

			context.clickScreenButton("Reminders");
			context.takeScreenshot("e_reminders");
			context.clickScreenButton("Edit");
			context.takeScreenshot("f_edit_reminder");
			context.setScreen(() -> null);

			context.runOnClient(client -> {
				Model.Reminder due = new Model.Reminder();
				due.title = "Time is up";
				due.color = 0xFFFFB300;
				due.start(System.currentTimeMillis() - 2 * Model.HOUR);
				TickListClient.data.reminders.add(due);
			});
			context.waitTicks(25);
			require(context.computeOnClient(client -> TickListClient.data.reminders.get(1).ringing), "an overdue reminder rings");
			context.takeScreenshot("g_hud_popup_and_pins");

			context.runOnClient(client -> client.player.connection.sendCommand("ticklist"));
			context.waitForScreen(LayoutScreen.class);
			step("/ticklist opens the layout screen");
			context.takeScreenshot("h_layout");

			double scale = context.computeOnClient(client -> (double) client.getWindow().getGuiScale());
			double pinsY = context.computeOnClient(client -> (double) TickListClient.data.pins.top(client.getWindow().getGuiScaledHeight(), Overlay.pinsHeight(1))) + 8;
			context.getInput().setCursorPos(20 * scale, pinsY * scale);
			context.waitTick();
			context.getInput().scroll(1);
			context.waitTicks(2);
			require(context.computeOnClient(client -> TickListClient.data.pins.scale > 1f), "scrolling resizes the pinned box");

			context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTick();
			context.getInput().setCursorPos(20 * scale, (pinsY + 80) * scale);
			context.waitTicks(2);
			context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(2);
			require(context.computeOnClient(client -> TickListClient.data.pins.y > 0.5f), "dragging moves the pinned box");
			context.takeScreenshot("i_layout_moved");
			context.setScreen(() -> null);

			context.getInput().pressKey(InputConstants.KEY_K);
			context.waitForScreen(TickListScreen.class);
			click(context, size[0] / 2.0, size[1] * 0.02 + 20);
			require(context.computeOnClient(client -> !TickListClient.data.reminders.get(1).ringing), "clicking the pop-up dismisses it");

			require(context.computeOnClient(client -> Store.load().lists.size() == 1), "data is saved to disk");
			context.setScreen(() -> null);
		}
	}
}
