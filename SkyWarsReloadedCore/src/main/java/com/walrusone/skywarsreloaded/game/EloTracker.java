package com.walrusone.skywarsreloaded.game;

import com.walrusone.skywarsreloaded.SkyWarsReloaded;
import com.walrusone.skywarsreloaded.managers.PlayerStat;
import com.walrusone.skywarsreloaded.utilities.ExtConfig;
import com.walrusone.skywarsreloaded.utilities.OfflineStatUpdater;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * ELO rating for one match (ported from the 4.1.3 fork).
 * <p>
 * The participants and their rating are recorded when the match starts, because player cards are cleared
 * as soon as a player dies. When a team's final place is known (eliminated, or winner) the rating change of
 * its members is computed pairwise against every player of the other teams:
 * {@code change = round(K / opponents * sum(S - E))}, where S is 1/0.5/0 for a better/equal/worse place and
 * E is the expected score {@code 1 / (1 + 10^((opponentElo - ownElo) / 400))}.
 * Teams that are still alive have place 1, so an eliminated team scores 0 against them.
 */
public class EloTracker {

    private final GameMap gameMap;
    private final Map<UUID, Entry> entries = new LinkedHashMap<>();
    // Rating change of this match per player, for the {score} variable of the win/lose messages
    private final Map<UUID, Integer> changes = new HashMap<>();

    EloTracker(GameMap gameMap) {
        this.gameMap = gameMap;
    }

    public void clear() {
        entries.clear();
        changes.clear();
    }

    /**
     * @return the colored rating change of the player in this match (e.g. "+16" green), or "" when not rated
     */
    public String formatChange(UUID uuid) {
        Integer change = changes.get(uuid);
        if (change == null) return "";
        return ExtConfig.color(change > 0 ? "&a+" + change : (change < 0 ? "&c" + change : "&70"));
    }

    /**
     * Record the participants of the match. Call when the match starts.
     */
    public void start() {
        entries.clear();
        changes.clear();
        ExtConfig ext = ExtConfig.get();
        if (ext == null || !ext.isEloEnabled()) return;
        if (gameMap.getTeamSize() > 1 && !ext.isEloTeamGames()) return;

        Set<TeamCard> teams = new HashSet<>();
        for (TeamCard team : gameMap.getTeamCards()) {
            for (PlayerCard pCard : team.getPlayerCards()) {
                UUID uuid = pCard.getUUID();
                if (uuid == null) continue;
                PlayerStat stats = PlayerStat.getPlayerStats(uuid);
                int elo = stats != null ? stats.getElo() : ExtConfig.defaultElo();
                entries.put(uuid, new Entry(uuid, team, elo));
                teams.add(team);
            }
        }
        // A rating needs at least two sides
        if (teams.size() < 2) entries.clear();
    }

    /**
     * Apply the rating change for the members of a team whose final place is now known.
     * Must be called on the main thread.
     */
    public void teamPlaced(TeamCard team) {
        if (team == null || entries.isEmpty()) return;
        double kFactor = ExtConfig.get().getEloKFactor();

        for (Entry entry : entries.values()) {
            if (entry.team != team || entry.applied) continue;

            int opponents = 0;
            double score = 0;
            for (Entry opponent : entries.values()) {
                if (opponent.team == team) continue;
                opponents++;
                int ownPlace = team.getPlace();
                int opponentPlace = opponent.team.getPlace();
                double actual = ownPlace < opponentPlace ? 1.0 : (ownPlace == opponentPlace ? 0.5 : 0.0);
                double expected = 1.0 / (1.0 + Math.pow(10.0, (opponent.preElo - entry.preElo) / 400.0));
                score += actual - expected;
            }
            if (opponents == 0) continue;

            entry.applied = true;
            int change = (int) Math.round(kFactor / opponents * score);
            changes.put(entry.uuid, change);
            OfflineStatUpdater.update(entry.uuid, stats -> stats.setElo(stats.getElo() + change));
            notifyChange(entry.uuid, change);
        }
    }

    private void notifyChange(UUID uuid, int change) {
        // No tasks can be scheduled while the plugin is being disabled
        if (!SkyWarsReloaded.get().isEnabled()) return;
        String format = ExtConfig.get().getEloChangeMessage();
        if (format == null || format.isEmpty()) return;
        // Sent after the "you lost / you won" messages
        Bukkit.getScheduler().runTaskLater(SkyWarsReloaded.get(), () -> {
            Player player = Bukkit.getPlayer(uuid);
            PlayerStat stats = PlayerStat.getPlayerStats(uuid);
            if (player == null || stats == null) return;
            String changeText = change > 0 ? "&a+" + change : (change < 0 ? "&c" + change : "&70");
            player.sendMessage(ExtConfig.color(format
                    .replace("{change}", changeText)
                    .replace("{elo}", Integer.toString(stats.getElo()))));
        }, 15L);
    }

    private static class Entry {
        private final UUID uuid;
        private final TeamCard team;
        private final int preElo;
        private boolean applied;

        Entry(UUID uuid, TeamCard team, int preElo) {
            this.uuid = uuid;
            this.team = team;
            this.preElo = preElo;
        }
    }
}
