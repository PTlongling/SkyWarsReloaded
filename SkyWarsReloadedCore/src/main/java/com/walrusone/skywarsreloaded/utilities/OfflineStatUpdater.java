package com.walrusone.skywarsreloaded.utilities;

import com.walrusone.skywarsreloaded.SkyWarsReloaded;
import com.walrusone.skywarsreloaded.database.DataStorage;
import com.walrusone.skywarsreloaded.managers.PlayerStat;
import org.bukkit.OfflinePlayer;

import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Applies stat changes to players whose stats are not cached (they left the server).
 * All updates run one after another on a single background thread so that two updates for the
 * same player (e.g. a loss and an ELO change at the end of a match) cannot overwrite each other.
 */
public final class OfflineStatUpdater {

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "SkyWars-OfflineStats");
        thread.setDaemon(true);
        return thread;
    });

    private OfflineStatUpdater() {
    }

    /**
     * Update the stats of a player. If the player's stats are cached they are changed in place
     * (and saved with the rest of the cached stats), otherwise they are loaded, changed and saved.
     * Must be called from the main thread.
     */
    public static void update(UUID uuid, Consumer<PlayerStat> change) {
        PlayerStat cached = PlayerStat.getPlayerStats(uuid);
        if (cached != null) {
            change.accept(cached);
            return;
        }

        OfflinePlayer offlinePlayer = SkyWarsReloaded.get().getServer().getOfflinePlayer(uuid);
        String name = offlinePlayer == null ? null : offlinePlayer.getName();
        EXECUTOR.execute(() -> {
            try {
                PlayerStat stats = new PlayerStat(uuid, name);
                DataStorage.get().loadStatsNow(stats);
                change.accept(stats);
                DataStorage.get().saveStats(stats);
            } catch (Exception e) {
                SkyWarsReloaded.get().getLogger().warning("Failed to update offline stats of " + uuid + ": " + e.getMessage());
            }
        });
    }
}
