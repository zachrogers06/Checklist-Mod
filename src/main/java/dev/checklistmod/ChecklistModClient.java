package dev.checklistmod;

import java.time.ZoneId;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.Command;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;

public final class ChecklistModClient implements ClientModInitializer {
	static Model.Data data = new Model.Data();
	static KeyMapping openKey;
	private int ticks;
	private boolean openLayout;

	static void resetLayout() {
		Model.Data defaults = new Model.Data();
		data.popup = defaults.popup;
		data.pins = defaults.pins;
		Store.save(data);
	}

	@Override
	public void onInitializeClient() {
		data = Store.load();

		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("checklist-mod", "main"));
		openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.checklist-mod.open", InputConstants.Type.KEYBOARD, InputConstants.KEY_K, category));

		ClientTickEvents.END_CLIENT_TICK.register(this::tick);

		// A client command: handled here and never sent to the server.
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
				ClientCommands.literal("checklist")
						.executes(context -> {
							// Opened on a later tick, after the chat screen has closed.
							openLayout = true;
							return Command.SINGLE_SUCCESS;
						})
						.then(ClientCommands.literal("reset").executes(context -> {
							resetLayout();
							context.getSource().sendFeedback(Component.literal("Checklist Mod boxes reset."));
							return Command.SINGLE_SUCCESS;
						}))));

		// Pinned countdowns during play.
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("checklist-mod", "pins"), (graphics, delta) -> {
			if (!(Minecraft.getInstance().gui.screen() instanceof LayoutScreen)) Overlay.drawPins(graphics);
		});

		// Pop-up while playing with no menu open.
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("checklist-mod", "popup"), (graphics, delta) -> {
			if (Minecraft.getInstance().gui.screen() == null) Overlay.drawPopup(graphics, false);
		});

		// Pop-up on top of any menu, including the title screen.
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof LayoutScreen) return;

			ScreenEvents.afterExtract(screen).register((current, graphics, mouseX, mouseY, delta) -> Overlay.drawPopup(graphics, true));
			ScreenMouseEvents.allowMouseClick(screen).register((current, event) -> !Overlay.click(event.x(), event.y()));
		});
	}

	private void tick(Minecraft client) {
		while (openKey.consumeClick()) {
			if (client.gui.screen() == null) client.gui.setScreen(new ChecklistScreen());
		}

		if (openLayout && client.gui.screen() == null) {
			openLayout = false;
			client.gui.setScreen(new LayoutScreen());
		}

		if (ticks++ % 10 == 0 && data.update(System.currentTimeMillis(), ZoneId.systemDefault())) {
			Store.save(data);
		}
	}
}
