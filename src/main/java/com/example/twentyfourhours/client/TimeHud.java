package com.example.twentyfourhours.client;

import com.example.twentyfourhours.TimeManager;
import com.example.twentyfourhours.config.ModConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.world.World;

public class TimeHud {

    private String currentTime = "00:00:00";
    private int tickCounter = 0;

    public void updateTime(World world) {
        // Update every tick for smooth display
        tickCounter++;
        if (tickCounter >= 1) { // Update every tick for real-time accuracy
            currentTime = TimeManager.getFormattedTime(world);
            tickCounter = 0;
        }
    }

    public void render(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return;
        }

        ModConfig config = ModConfig.getInstance();
        TextRenderer textRenderer = client.textRenderer;

        // Get current time string
        String timeText = currentTime;

        // Calculate text dimensions
        int textWidth = textRenderer.getWidth(timeText);
        int textHeight = textRenderer.fontHeight;

        // Note: Scale feature temporarily disabled for 1.21.6 stability
        // Will be re-implemented in future update when API stabilizes
        float scale = 1.0f; // config.clockScale;

        // Position
        int x = config.clockX;
        int y = config.clockY;

        // Color conversion to ARGB
        int argbColor = (config.clockColor & 0x00FFFFFF) | 0xFF000000;
        int argbBgColor = config.backgroundColor;

        // Draw background if enabled
        if (config.showBackground) {
            int padding = 4;
            context.fill(
                    x - padding,
                    y - padding,
                    x + textWidth + padding,
                    y + textHeight + padding,
                    argbBgColor
            );
        }

        // Minecraft 1.21.6: Simple, stable rendering
        context.drawText(textRenderer, timeText, x, y, argbColor, true);
    }
}