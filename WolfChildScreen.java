package com.familytime.client.screen;

import com.familytime.network.ModPackets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class WolfChildScreen extends Screen {
    private EditBox amountInput;

    public WolfChildScreen() {
        super(Component.translatable("screen.familytime.wolf_child"));
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int centerY = this.height / 2;
        int buttonWidth = 160;
        int buttonHeight = 20;
        
        // Чтобы всё было ровно по центру, вычисляем левый край кнопок
        int x = centerX - (buttonWidth / 2);

        // 1. Поле ввода количества (сверху)
        this.amountInput = new EditBox(
                this.font,
                x,
                centerY - 45,
                buttonWidth,
                buttonHeight,
                Component.translatable("gui.familytime.wood_amount")
        );
        this.amountInput.setValue("10");
        this.amountInput.setMaxLength(3);
        this.addRenderableWidget(this.amountInput);

        // 2. Кнопка "Собрать дерево"
        this.addRenderableWidget(Button.builder(
                Component.translatable("gui.familytime.gather_wood"),
                button -> {
                    int amount = parseAmount(this.amountInput.getValue());
                    ClientPlayNetworking.send(new ModPackets.GatherWoodPayload(amount));
                    this.onClose();
                })
                .bounds(x, centerY - 15, buttonWidth, buttonHeight)
                .build()
        );

        // 3. Кнопка "Все дети: Следовать за мной"
        this.addRenderableWidget(Button.builder(
                Component.literal("Все дети: Следовать за мной"),
                button -> {
                    ClientPlayNetworking.send(new ModPackets.ChildCommandPayload(1));
                    this.onClose();
                })
                .bounds(x, centerY + 15, buttonWidth, buttonHeight)
                .build()
        );

        // 4. Кнопка "Все дети: Остановиться"
        this.addRenderableWidget(Button.builder(
                Component.literal("Все дети: Остановиться"),
                button -> {
                    ClientPlayNetworking.send(new ModPackets.ChildCommandPayload(0));
                    this.onClose();
                })
                .bounds(x, centerY + 45, buttonWidth, buttonHeight)
                .build()
        );
    }

    private int parseAmount(String text) {
        try {
            int val = Integer.parseInt(text.trim());
            return Math.max(1, val);
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Отрисовка фона и виджетов
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        
        // Отрисовка заголовка (подняли чуть выше, чтобы не мешало)
        graphics.drawCenteredString(this.font, this.title, this.width / 2, this.height / 2 - 80, 0xFFFFFF);
        
        // Подсказка над полем ввода
        graphics.drawCenteredString(this.font, "Количество ресурсов:", this.width / 2, this.height / 2 - 60, 0xAAAAAA);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}