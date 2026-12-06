package com.leandro.tectoniclayers.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent.Init.Post;

@EventBusSubscriber(modid = "tectoniclayers", value = Dist.CLIENT)
public final class WorldCreationPresetButton {
    private WorldCreationPresetButton() {
    }

    @SubscribeEvent
    public static void onScreenInit(Post event) {
        if (event.getScreen() instanceof CreateWorldScreen screen) {
            int bottom = 0;

            for (GuiEventListener listener : event.getListenersList()) {
                if (listener instanceof AbstractWidget widget && widget.visible && widget.getY() < screen.height - 52) {
                    bottom = Math.max(bottom, widget.getY() + widget.getHeight());
                }
            }

            int buttonWidth = 200;
            int x = screen.width / 2 - buttonWidth / 2;
            int y = bottom > 0 ? bottom + 6 : screen.height / 2 + 70;
            y = Math.min(y, screen.height - 74);
            event.addListener(
                Button.builder(
                        Component.translatable("tectoniclayers.create_world.configure_stack"),
                        button -> Minecraft.getInstance().setScreen(new TectonicLayersConfigScreen(screen))
                    )
                    .bounds(x, y, buttonWidth, 20)
                    .build()
            );
        }
    }
}
