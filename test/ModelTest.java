import java.time.*;
import dev.checklistmod.Model;
import dev.checklistmod.Theme;

public class ModelTest {
	static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
		System.out.println("ok  " + what);
	}

	static long ms(ZoneId z, int month, int day, int hour, int minute) {
		return ZonedDateTime.of(2027, month, day, hour, minute, 0, 0, z).toInstant().toEpochMilli();
	}

	public static void main(String[] args) {
		ZoneId z = ZoneId.of("America/Chicago");
		Model.TodoList daily = new Model.TodoList();
		daily.resetType = Model.ResetType.DAILY;
		daily.entries.add(new Model.Entry("a", true));
		daily.schedule(ms(z, 1, 5, 12, 0), z);
		check(daily.nextReset == ms(z, 1, 5, 23, 0), "daily: next is tonight 11pm");
		check(!daily.applyReset(ms(z, 1, 5, 22, 59), z) && daily.entries.get(0).checked, "daily: no early reset");
		check(daily.applyReset(ms(z, 1, 9, 8, 0), z) && !daily.entries.get(0).checked, "daily: resets after days closed");
		check(daily.nextReset == ms(z, 1, 9, 23, 0), "daily: skips missed days");
		daily.schedule(ms(z, 3, 13, 23, 30), z);
		check(daily.nextReset == ms(z, 3, 14, 23, 0), "daily: stays 11pm across DST");

		Model.TodoList hours = new Model.TodoList();
		hours.resetType = Model.ResetType.EVERY_HOURS;
		hours.every = 6;
		long start = ms(z, 1, 1, 0, 0);
		hours.schedule(start, z);
		hours.applyReset(start + 20 * Model.HOUR, z);
		check(hours.nextReset == start + 24 * Model.HOUR, "every 6h: keeps its rhythm");

		Model.TodoList days = new Model.TodoList();
		days.resetType = Model.ResetType.EVERY_DAYS;
		days.every = 3;
		days.hour = 9;
		days.schedule(ms(z, 1, 1, 10, 0), z);
		check(days.nextReset == ms(z, 1, 4, 9, 0), "every 3d: first reset");
		days.applyReset(ms(z, 1, 11, 0, 0), z);
		check(days.nextReset == ms(z, 1, 13, 9, 0), "every 3d: keeps its rhythm");

		Model.Reminder once = new Model.Reminder();
		once.duration = 2 * Model.DAY;
		once.start(start);
		check(!once.update(start + Model.DAY) && !once.ringing, "reminder: waits");
		check(once.update(start + 5 * Model.DAY) && once.ringing && once.finished, "reminder: rings after being closed");
		check(!once.update(start + 6 * Model.DAY), "reminder: rings once");

		Model.Reminder loop = new Model.Reminder();
		loop.duration = Model.HOUR;
		loop.repeat = true;
		loop.start(start);
		loop.update(start + 5 * Model.HOUR + 1);
		check(loop.ringing && !loop.finished && loop.dueAt == start + 6 * Model.HOUR, "repeat: one pop-up for missed runs");
		Model.Box box = new Model.Box(0.5f, 0f);
		check(box.left(400, 200) == 100, "box: centred");
		box.moveTo(999, -5, 400, 300, 200, 46);
		check(box.x == 1f && box.y == 0f, "box: stays on screen");
		for (int i = 0; i < 40; i++) box.resize(0.1f);
		check(box.scale == 3f && box.left(400, 200) == 0, "box: size is capped");
		check(Model.formatShort(2 * Model.DAY).equals("2d 0h") && Model.formatShort(Model.HOUR - 1).equals("1h 0m"), "short format");
		check(Theme.BLACK.ink(0xFF4CAF50) == 0xFF4CAF50 && Theme.WHITE.ink(0xFFFFFFFF) == 0xFF8C8C8C, "theme: darkens on white");
		check(Theme.values().length == 8, "theme: all eight");
		check(Model.formatRemaining(2 * Model.DAY).equals("2d 0h 0m"), "format");
	}
}
