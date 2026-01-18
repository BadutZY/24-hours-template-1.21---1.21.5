package com.example.twentyfourhours;

import com.example.twentyfourhours.config.ModConfig;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;

/**
 * Mengelola persistensi data waktu untuk 24 Hours Mod
 * Data disimpan per-world untuk memastikan waktu tetap konsisten
 */
public class TimeDataManager {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static TimeData currentData = null;

    public static class TimeData {
        public long startRealTimeMillis;  // Waktu real saat mod diaktifkan
        public long startMinecraftTime;   // Waktu minecraft saat mod diaktifkan
        public boolean wasEnabled;        // Status mod terakhir
        public String worldName;          // Nama world untuk validasi

        public TimeData() {
            this.startRealTimeMillis = System.currentTimeMillis();
            this.startMinecraftTime = 0;
            this.wasEnabled = false;
            this.worldName = "";
        }
    }

    /**
     * Dapatkan file untuk menyimpan data waktu per-world
     */
    private static File getTimeDataFile(MinecraftServer server) {
        // Gunakan getRunDirectory untuk mendapatkan folder root server
        File serverDir = FabricLoader.getInstance().getGameDir().toFile();
        File worldDir = new File(serverDir, "saves/" + server.getSaveProperties().getLevelName());
        return new File(worldDir, "24hours-timedata.json");
    }

    /**
     * Load data waktu dari file
     */
    public static void loadTimeData(MinecraftServer server) {
        File dataFile = getTimeDataFile(server);

        if (dataFile.exists()) {
            try (FileReader reader = new FileReader(dataFile)) {
                currentData = GSON.fromJson(reader, TimeData.class);
                TwentyFourHoursMod.LOGGER.info("Time data loaded - Start time: {}, MC time: {}, Was enabled: {}",
                        currentData.startRealTimeMillis, currentData.startMinecraftTime, currentData.wasEnabled);
            } catch (IOException e) {
                TwentyFourHoursMod.LOGGER.error("Failed to load time data", e);
                currentData = new TimeData();
            }
        } else {
            TwentyFourHoursMod.LOGGER.info("No existing time data, creating new");
            currentData = new TimeData();
        }

        // Set world name untuk validasi
        currentData.worldName = server.getSaveProperties().getLevelName();
    }

    /**
     * Save data waktu ke file
     */
    public static void saveTimeData(MinecraftServer server) {
        if (currentData == null) {
            return;
        }

        File dataFile = getTimeDataFile(server);

        try (FileWriter writer = new FileWriter(dataFile)) {
            GSON.toJson(currentData, writer);
            TwentyFourHoursMod.LOGGER.debug("Time data saved");
        } catch (IOException e) {
            TwentyFourHoursMod.LOGGER.error("Failed to save time data", e);
        }
    }

    /**
     * Initialize atau reset tracking waktu
     */
    public static void initializeTracking(MinecraftServer server) {
        if (currentData == null) {
            currentData = new TimeData();
        }

        ModConfig config = ModConfig.getInstance();

        // Cek apakah mod baru saja diaktifkan atau data baru
        boolean needsReset = !currentData.wasEnabled || currentData.startRealTimeMillis == 0;

        if (needsReset) {
            TwentyFourHoursMod.LOGGER.info("Initializing new time tracking");

            currentData.startRealTimeMillis = System.currentTimeMillis();

            // Ambil waktu minecraft saat ini dari overworld
            for (ServerWorld world : server.getWorlds()) {
                if (world.getRegistryKey() == World.OVERWORLD) {
                    currentData.startMinecraftTime = world.getTimeOfDay();
                    break;
                }
            }

            currentData.wasEnabled = config.enabled;
            currentData.worldName = server.getSaveProperties().getLevelName();

            TwentyFourHoursMod.LOGGER.info("Time tracking initialized - Start real: {}, Start MC: {}",
                    currentData.startRealTimeMillis, currentData.startMinecraftTime);

            saveTimeData(server);
        } else {
            TwentyFourHoursMod.LOGGER.info("Using existing time tracking - Elapsed: {} seconds",
                    (System.currentTimeMillis() - currentData.startRealTimeMillis) / 1000);
        }
    }

    /**
     * Update status mod
     */
    public static void updateModStatus(MinecraftServer server, boolean enabled) {
        if (currentData == null) {
            currentData = new TimeData();
        }

        boolean wasEnabledBefore = currentData.wasEnabled;
        currentData.wasEnabled = enabled;

        // Jika mod baru diaktifkan, reset tracking
        if (enabled && !wasEnabledBefore) {
            TwentyFourHoursMod.LOGGER.info("Mod enabled, resetting tracking");
            currentData.startRealTimeMillis = System.currentTimeMillis();

            for (ServerWorld world : server.getWorlds()) {
                if (world.getRegistryKey() == World.OVERWORLD) {
                    currentData.startMinecraftTime = world.getTimeOfDay();
                    break;
                }
            }
        }

        saveTimeData(server);
    }

    /**
     * Dapatkan elapsed time dalam milliseconds
     */
    public static long getElapsedMillis() {
        if (currentData == null || currentData.startRealTimeMillis == 0) {
            return 0;
        }
        return System.currentTimeMillis() - currentData.startRealTimeMillis;
    }

    /**
     * Dapatkan elapsed time dalam seconds
     */
    public static long getElapsedSeconds() {
        return getElapsedMillis() / 1000;
    }

    /**
     * Dapatkan start time
     */
    public static long getStartRealTimeMillis() {
        if (currentData == null) {
            return System.currentTimeMillis();
        }
        return currentData.startRealTimeMillis;
    }

    /**
     * Dapatkan start minecraft time
     */
    public static long getStartMinecraftTime() {
        if (currentData == null) {
            return 0;
        }
        return currentData.startMinecraftTime;
    }

    /**
     * Check apakah mod was enabled
     */
    public static boolean wasEnabled() {
        if (currentData == null) {
            return false;
        }
        return currentData.wasEnabled;
    }

    /**
     * Clear data saat mod dimatikan
     */
    public static void clearTracking() {
        if (currentData != null) {
            currentData.wasEnabled = false;
            TwentyFourHoursMod.LOGGER.info("Time tracking cleared");
        }
    }

    /**
     * Force reset tracking
     */
    public static void forceReset(MinecraftServer server) {
        currentData = new TimeData();
        currentData.startRealTimeMillis = System.currentTimeMillis();

        for (ServerWorld world : server.getWorlds()) {
            if (world.getRegistryKey() == World.OVERWORLD) {
                currentData.startMinecraftTime = world.getTimeOfDay();
                break;
            }
        }

        currentData.wasEnabled = ModConfig.getInstance().enabled;
        currentData.worldName = server.getSaveProperties().getLevelName();

        saveTimeData(server);
        TwentyFourHoursMod.LOGGER.info("Time tracking force reset");
    }
}