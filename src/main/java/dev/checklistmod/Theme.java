package dev.checklistmod;

/** Colours for every box the mod draws. Panels are slightly see-through. */
public enum Theme {
	WHITE("White", 0xE6F4F5F7, 0xF0FFFFFF, 0xFFDDE1E8, 0xFF5B6472, 0xFF1B1F27, 0xFF5F6877),
	BLACK("Black", 0xD9101114, 0xE61E2025, 0xFF31343C, 0xFF9AA0AA, 0xFFF2F3F5, 0xFF9AA0AA),
	RED("Red", 0xD9220D10, 0xE6391519, 0xFF5A2027, 0xFFFF5D68, 0xFFFFF0F1, 0xFFD3A2A7),
	BLUE("Blue", 0xD90B1524, 0xE612233D, 0xFF1C3762, 0xFF4EA1FF, 0xFFEEF5FF, 0xFF9DB4D3),
	GREEN("Green", 0xD90B1B12, 0xE6122C1E, 0xFF1C4730, 0xFF45D483, 0xFFEDFFF4, 0xFF9CC6AD),
	PURPLE("Purple", 0xD9170F26, 0xE6261940, 0xFF3D2866, 0xFFA77BFF, 0xFFF5F0FF, 0xFFB8A8D8),
	ORANGE("Orange", 0xD9231405, 0xE63A2209, 0xFF5E370E, 0xFFFF9A3D, 0xFFFFF4EA, 0xFFD6B595),
	PINK("Pink", 0xD9250E1B, 0xE63D162C, 0xFF622346, 0xFFFF6FB5, 0xFFFFF0F8, 0xFFDBA6C3);

	public final String label;
	/** Window background. */
	public final int panel;
	/** Buttons, cards and text fields. */
	public final int surface;
	public final int hover;
	public final int accent;
	public final int text;
	public final int muted;

	Theme(String label, int panel, int surface, int hover, int accent, int text, int muted) {
		this.label = label;
		this.panel = panel;
		this.surface = surface;
		this.hover = hover;
		this.accent = accent;
		this.text = text;
		this.muted = muted;
	}

	/** Darkens a list or reminder colour on the light theme so it stays readable. */
	public int ink(int color) {
		if (this != WHITE) return color | 0xFF000000;

		int red = (color >> 16 & 0xFF) * 11 / 20;
		int green = (color >> 8 & 0xFF) * 11 / 20;
		int blue = (color & 0xFF) * 11 / 20;
		return 0xFF000000 | red << 16 | green << 8 | blue;
	}
}
