package com.familytime.client.screen;

import com.familytime.network.ModPackets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class WolfMamaScreen extends Screen {
    private final int mamaEntityId;

    public WolfMamaScreen(int mamaEntityId) {
        super(Component.translatable("screen.familytime.wolf_mama"));
        this.mamaEntityId = mamaEntityId;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int centerY = this.height / 2;

        this.addRenderableWidget(Button.builder(
                Component.translatable("gui.familytime.make_child"),
                button -> {
                    ClientPlayNetworking.send(new ModPackets.SpawnChildPayload(this.mamaEntityId));
                    this.onClose();
                })
                .bounds(centerX - 80, centerY - 25, 160, 20)
                .build()
        );

        this.addRenderableWidget(Button.builder(
                Component.translatable("gui.familytime.toggle_follow"),
                button -> {
                    ClientPlayNetworking.send(new ModPackets.ToggleFollowPayload(this.mamaEntityId));
                    this.onClose();
                })
                .bounds(centerX - 80, centerY + 5, 160, 20)
                .build()
        );
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, this.height / 2 - 50, 0xFFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
