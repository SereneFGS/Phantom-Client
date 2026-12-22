package dev.vanta.client.module;

public enum Category {
	COMBAT("Combat"),
	GHOST("Ghost"),
	RENDER("Render"),
	MOVEMENT("Movement"),
	PLAYER("Player"),
	UTILITY("Utility"),
	HUD("HUD"),
	CLIENT("Client");

	private final String displayName;

	Category(String displayName) {
		this.displayName = displayName;
	}

	public String getDisplayName() {
		return displayName;
	}
}
