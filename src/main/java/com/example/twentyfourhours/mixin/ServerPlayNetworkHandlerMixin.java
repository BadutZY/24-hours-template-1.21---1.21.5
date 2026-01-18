package com.example.twentyfourhours.mixin;

import com.example.twentyfourhours.TimeManager;
import com.example.twentyfourhours.TwentyFourHoursMod;
import com.example.twentyfourhours.config.ModConfig;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayNetworkHandler.class)
public class ServerPlayNetworkHandlerMixin {

    @Shadow
    public ServerPlayerEntity player;

    @Unique
    private boolean hasInitializedTime = false;

    /**
     * Hook saat player pertama kali bergerak - indikasi player sudah fully loaded
     */
    @Inject(method = "onPlayerMove", at = @At("HEAD"))
    private void onPlayerMove(PlayerMoveC2SPacket packet, CallbackInfo ci) {
        if (!hasInitializedTime && this.player != null) {
            ModConfig config = ModConfig.getInstance();

            if (config.enabled) {
                hasInitializedTime = true;

                TwentyFourHoursMod.LOGGER.info("Player {} fully loaded - forcing immediate time sync",
                        this.player.getName().getString());

                // Schedule sync
                scheduleTimeSyncs();
            }
        }
    }

    @Unique
    private void scheduleTimeSyncs() {
        if (this.player == null || this.player.getServer() == null) {
            return;
        }

        var server = this.player.getServer();

        // Sync langsung 30x
        for (int i = 0; i < 30; i++) {
            TimeManager.updateServerTime(server);
        }

        // Sync lagi setelah 1 tick
        server.execute(() -> {
            for (int i = 0; i < 30; i++) {
                TimeManager.updateServerTime(server);
            }
        });

        // Sync lagi setelah 20 ticks (1 detik)
        scheduleDelayedSync(server, 20, 30);

        // Sync lagi setelah 40 ticks (2 detik)
        scheduleDelayedSync(server, 40, 20);

        TwentyFourHoursMod.LOGGER.info("Post-join time sync scheduled for {}",
                this.player.getName().getString());
    }

    @Unique
    private void scheduleDelayedSync(net.minecraft.server.MinecraftServer server, int delayTicks, int syncCount) {
        new Thread(() -> {
            try {
                Thread.sleep(delayTicks * 50L); // 50ms per tick
                server.execute(() -> {
                    for (int i = 0; i < syncCount; i++) {
                        TimeManager.updateServerTime(server);
                    }
                    TwentyFourHoursMod.LOGGER.debug("Delayed sync executed ({} times after {} ticks)",
                            syncCount, delayTicks);
                });
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }).start();
    }
}