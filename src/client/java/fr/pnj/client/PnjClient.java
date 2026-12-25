package fr.pnj.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;

public class PnjClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        KeyMapping menu = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.pnj.menu", InputConstants.Type.KEYBOARD, InputConstants.KEY_N, KeyMapping.Category.MISC));
        KeyMapping micro = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.pnj.micro", InputConstants.Type.KEYBOARD, InputConstants.KEY_V, KeyMapping.Category.MISC));
        VoiceListener voice = new VoiceListener();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menu.consumeClick()) client.gui.setScreen(new PnjScreen());
            while (micro.consumeClick()) voice.toggle();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> voice.stop());
    }
}
