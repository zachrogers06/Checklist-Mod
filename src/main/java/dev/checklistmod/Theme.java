package dev.checklistmod;

/** Colours for every box the mod draws. Panels are slightly see-through. */
public enum Theme {
	WHITE("White", 0xEBFAFBFD, 0xFFEDEFF3, 0xFFDADFE8, 0xFFC3CBD9, 0xFF5B6472, 0xFF1B1F27, 0xFF5F6877),
	BLACK("Black", 0xDE0E0F12, 0xF01B1D22, 0xF0333741, 0xFF4B505D, 0xFF9AA0AA, 0xFFF2F3F5, 0xFF9AA0AA),
	RED("Red", 0xDE1D0A0D, 0xF0321216, 0xF0592129, 0xFF7C2F39, 0xFFFF5D68, 0xFFFFF0F1, 0xFFD3A2A7),
	BLUE("Blue", 0xDE09111F, 0xF0101F37, 0xF01F3D6A, 0xFF2C5797, 0xFF4EA1FF, 0xFFEEF5FF, 0xFF9DB4D3),
	GREEN("Green", 0xDE08150E, 0xF0102719, 0xF01E4A33, 0xFF2B6848, 0xFF45D483, 0xFFEDFFF4, 0xFF9CC6AD),
	PURPLE("Purple", 0xDE130C20, 0xF0211638, 0xF0402B68, 0xFF5A3E90, 0xFFA77BFF, 0xFFF5F0FF, 0xFFB8A8D8),
	ORANGE("Orange", 0xDE1D1004, 0xF0321E08, 0xF05F3811, 0xFF844E19, 0xFFFF9A3D, 0xFFFFF4EA, 0xFFD6B595),
	PINK("Pink", 0xDE1F0B16, 0xF0361327, 0xF0632347, 0xFF893263, 0xFFFF6FB5, 0xFFFFF0F8, 0xFFDBA6C3);

	public final String label;
	/** Window background. */
	public final int panel;
	/** List and reminder cards. */
	public final int card;
	/** Buttons and text fields. */
	public final int surface;
	public final int hover;
	public final int accent;
	public final int text;
	public final int muted;

	Theme(String label, int panel, int card, int surface, int hover, int accent, int text, int muted) {
		this.label = label;
		this.panel = panel;
		this.card = card;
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
