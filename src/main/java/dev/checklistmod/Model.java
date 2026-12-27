package dev.checklistmod;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/** Saved data and all time rules. No Minecraft types, so it can be tested on its own. */
public final class Model {
	public static final long MINUTE = 60_000L;
	public static final long HOUR = 60 * MINUTE;
	public static final long DAY = 24 * HOUR;

	public enum ResetType { NEVER, DAILY, EVERY_HOURS, EVERY_DAYS }

	public static final class Entry {
		public String text = "";
		public boolean checked;

		public Entry() { }

		public Entry(String text, boolean checked) {
			this.text = text;
			this.checked = checked;
		}
	}

	public static final class TodoList {
		public String title = "";
		public int color;
		public ResetType resetType = ResetType.NEVER;
		public int hour = 23;
		public int minute = 0;
		public int every = 1;
		public long nextReset;
		/** Whether its dropdown is open. */
		public boolean open = true;
		public List<Entry> entries = new ArrayList<>();

		/** Sets the next reset counting from now. Call after the schedule changes. */
		public void schedule(long now, ZoneId zone) {
			switch (resetType) {
				case NEVER -> nextReset = 0;
				case DAILY -> nextReset = nextTimeOfDay(now, zone);
				case EVERY_HOURS -> nextReset = now + Math.max(1, every) * HOUR;
				case EVERY_DAYS -> {
					ZonedDateTime first = at(nextTimeOfDay(now, zone), zone).plusDays(Math.max(1, every) - 1);
					nextReset = first.toInstant().toEpochMilli();
				}
			}
		}

		/** Unchecks everything if a reset time has passed, including while the game was closed. */
		public boolean applyReset(long now, ZoneId zone) {
			if (resetType == ResetType.NEVER) return false;

			if (nextReset <= 0) {
				schedule(now, zone);
				return true;
			}

			if (now < nextReset) return false;

			for (Entry entry : entries) entry.checked = false;

			switch (resetType) {
				case DAILY -> nextReset = nextTimeOfDay(now, zone);
				case EVERY_HOURS -> {
					long step = Math.max(1, every) * HOUR;
					nextReset += ((now - nextReset) / step + 1) * step;
				}
				case EVERY_DAYS -> {
					ZonedDateTime next = at(nextReset, zone);
					LocalTime time = LocalTime.of(hour, minute);

					while (next.toInstant().toEpochMilli() <= now) {
						next = ZonedDateTime.of(next.toLocalDate().plusDays(Math.max(1, every)), time, zone);
					}

					nextReset = next.toInstant().toEpochMilli();
				}
				default -> { }
			}

			return true;
		}

		private long nextTimeOfDay(long now, ZoneId zone) {
			LocalTime time = LocalTime.of(hour, minute);
			ZonedDateTime next = ZonedDateTime.of(at(now, zone).toLocalDate(), time, zone);

			if (next.toInstant().toEpochMilli() <= now) {
				next = ZonedDateTime.of(next.toLocalDate().plusDays(1), time, zone);
			}

			return next.toInstant().toEpochMilli();
		}

		private static ZonedDateTime at(long millis, ZoneId zone) {
			return Instant.ofEpochMilli(millis).atZone(zone);
		}
	}

	public static final class Reminder {
		public String title = "";
		public int color;
		public long duration = HOUR;
		public long dueAt;
		public boolean repeat;
		/** Keeps the countdown on screen during play. */
		public boolean pinned;
		public boolean finished;
		/** True while the pop-up is waiting to be dismissed. */
		public boolean ringing;

		public void start(long now) {
			dueAt = now + duration;
			finished = false;
			ringing = false;
		}

		/** Returns true if this call changed something. */
		public boolean update(long now) {
			if (finished || now < dueAt) return false;

			ringing = true;

			if (repeat && duration > 0) {
				// Several missed repeats produce one pop-up, not a pile of them.
				dueAt += ((now - dueAt) / duration + 1) * duration;
			} else {
				finished = true;
			}

			return true;
		}
	}

	/** Where an on-screen box sits. x and y are 0-1 fractions of the free space, so they survive window resizes. */
	public static final class Box {
		public static final float MIN_SCALE = 0.5f;
		public static final float MAX_SCALE = 3.0f;
		public float x;
		public float y;
		public float scale = 1.0f;

		public Box() { }

		public Box(float x, float y) {
			this.x = x;
			this.y = y;
		}

		public int left(int screenWidth, int width) {
			return Math.round(x * Math.max(0, screenWidth - width * scale));
		}

		public int top(int screenHeight, int height) {
			return Math.round(y * Math.max(0, screenHeight - height * scale));
		}

		public void moveTo(double left, double top, int screenWidth, int screenHeight, int width, int height) {
			x = fraction(left, screenWidth - width * scale);
			y = fraction(top, screenHeight - height * scale);
		}

		public void resize(float change) {
			scale = Math.clamp(Math.round((scale + change) * 10) / 10f, MIN_SCALE, MAX_SCALE);
		}

		public void clean() {
			x = Float.isFinite(x) ? Math.clamp(x, 0f, 1f) : 0f;
			y = Float.isFinite(y) ? Math.clamp(y, 0f, 1f) : 0f;
			scale = Float.isFinite(scale) ? Math.clamp(scale, MIN_SCALE, MAX_SCALE) : 1f;
		}

		private static float fraction(double position, double room) {
			return room <= 0 ? 0f : (float) Math.clamp(position / room, 0.0, 1.0);
		}
	}

	public static final int MAX_COLUMNS = 4;

	public static final class Data {
		/** How many columns the Lists tab uses. */
		public int columns = 2;
		public static final Theme DEFAULT_THEME = Theme.BLACK;
		public Theme theme = DEFAULT_THEME;
		/** The "reminder complete" pop-up: top centre by default. */
		public Box popup = new Box(0.5f, 0.02f);
		/** The pinned reminders: left side, below the pop-up, by default. */
		public Box pins = new Box(0.01f, 0.3f);
		public List<TodoList> lists = new ArrayList<>();
		public List<Reminder> reminders = new ArrayList<>();

		public boolean update(long now, ZoneId zone) {
			boolean changed = false;

			for (TodoList list : lists) changed |= list.applyReset(now, zone);
			for (Reminder reminder : reminders) changed |= reminder.update(now);

			return changed;
		}
	}

	/** The two largest units only, for narrow list headers. */
	public static String formatShort(long millis) {
		long minutes = (Math.max(0, millis) + MINUTE - 1) / MINUTE;
		long days = minutes / 1440;
		long hours = minutes / 60 % 24;

		if (days > 0) return days + "d " + hours + "h";
		if (hours > 0) return hours + "h " + minutes % 60 + "m";
		return minutes + "m";
	}

	public static String formatRemaining(long millis) {
		long seconds = Math.max(0, millis + 999) / 1000;
		long days = seconds / 86_400;
		long hours = seconds / 3600 % 24;
		long minutes = seconds / 60 % 60;

		if (days > 0) return days + "d " + hours + "h " + minutes + "m";
		if (hours > 0) return hours + "h " + minutes + "m " + seconds % 60 + "s";
		return minutes + "m " + seconds % 60 + "s";
	}

	private Model() { }
}
