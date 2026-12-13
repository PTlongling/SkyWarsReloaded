package com.walrusone.skywarsreloaded.utilities.placeholders;

import com.walrusone.skywarsreloaded.SkyWarsReloaded;
import com.walrusone.skywarsreloaded.enums.LeaderType;
import com.walrusone.skywarsreloaded.managers.Leaderboard;
import com.walrusone.skywarsreloaded.managers.PlayerStat;
import com.walrusone.skywarsreloaded.utilities.Util;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;

import javax.annotation.Nullable;
import java.util.List;

public class SWRPlaceholderAPI extends PlaceholderExpansion {

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String getIdentifier() {
        return "swr";
    }

    @Override
    public String getAuthor() {
        return "Devmart";
    }

    @Override
    public String getVersion() {
        return SkyWarsReloaded.get().getDescription().getVersion();
    }

    @Override
    public boolean canRegister() {
        return true;
    }

    @Override
    public String onPlaceholderRequest(Player p, String identifier) {
        // Leaderboard placeholders do not need a player: %swr_top_<type>_<field>_<rank>%
        if (identifier != null && identifier.toLowerCase().startsWith("top_")) {
            return topPlaceholder(identifier.substring(4).toLowerCase());
        }
        if (p == null) {
            return "";
        }

        PlayerStat stat = SkyWarsReloaded.get().getPlayerStat(p);
        if (stat == null) {
            return "0";
        }
        if (identifier.equalsIgnoreCase("wins")) {
            return "" + stat.getWins();
        } else if (identifier.equalsIgnoreCase("losses")) {
            return "" + stat.getLosses();
        } else if (identifier.equalsIgnoreCase("kills")) {
            return "" + stat.getKills();
        } else if (identifier.equalsIgnoreCase("deaths")) {
            return "" + stat.getDeaths();
        } else if (identifier.equalsIgnoreCase("xp")) {
            return "" + stat.getXp();
        } else if (identifier.equalsIgnoreCase("elo")) {
            return "" + stat.getElo();
        } else if (identifier.equalsIgnoreCase("runcount")) {
            return "" + stat.getRunCount();
        } else if (identifier.equalsIgnoreCase("showdamage")) {
            return "" + stat.isShowDamage();
        } else if (identifier.equalsIgnoreCase("games_played") ||
                identifier.equalsIgnoreCase("games")) {
            return "" + (stat.getWins() + stat.getLosses());
        } else if (identifier.equalsIgnoreCase("level")) {
            return "" + Util.get().getPlayerLevel(p, false);
        } else if (identifier.equalsIgnoreCase("kill_death")) {
            double stat1 = (double) stat.getKills() / (double) stat.getDeaths();
            return String.format("%1$,.2f", stat1);
        } else if (identifier.equalsIgnoreCase("win_loss")) {
            double stat1 = (double) stat.getWins() / (double) stat.getLosses();
            return String.format("%1$,.2f", stat1);
        }
        else {
            return null;
        }

    }

    /**
     * Leaderboard placeholder in the form {@code <type>_<field>_<rank>}, e.g. {@code wins_player_1} or {@code elo_elo_3}.
     * Types: wins, losses, kills, deaths, xp, elo. Fields: player, wins, losses, kills, deaths, xp, elo, games, kd, wl.
     * An empty rank shows "暂无" for the player name and "0" for numbers.
     */
    private static String topPlaceholder(String key) {
        String[] parts = key.split("_");
        if (parts.length != 3) {
            return "";
        }
        LeaderType type = LeaderType.matchType(parts[0]);
        int rank;
        try {
            rank = Integer.parseInt(parts[2]);
        } catch (NumberFormatException e) {
            return "";
        }
        if (type == null || rank < 1 || SkyWarsReloaded.getLB() == null) {
            return "";
        }

        List<Leaderboard.LeaderData> topList = SkyWarsReloaded.getLB().getTopList(type);
        if (topList == null || topList.size() < rank) {
            return parts[1].equals("player") ? "暂无" : "0";
        }

        Leaderboard.LeaderData data = topList.get(rank - 1);
        switch (parts[1]) {
            case "player":
                return data.getName();
            case "wins":
                return "" + data.getWins();
            case "losses":
                return "" + data.getLoses();
            case "kills":
                return "" + data.getKills();
            case "deaths":
                return "" + data.getDeaths();
            case "xp":
                return "" + data.getXp();
            case "elo":
                return "" + data.getElo();
            case "games":
                return "" + (data.getWins() + data.getLoses());
            case "kd":
                return String.format("%1$,.2f", data.getDeaths() == 0 ? (double) data.getKills() : (double) data.getKills() / data.getDeaths());
            case "wl":
                return String.format("%1$,.2f", data.getLoses() == 0 ? (double) data.getWins() : (double) data.getWins() / data.getLoses());
            default:
                return "";
        }
    }

    public static String getLeaderBoardVariable(String var, @Nullable LeaderType type) {
        String[] parts = var.split("_");
        if (SkyWarsReloaded.getLB() != null) {
            List<Leaderboard.LeaderData> topList = SkyWarsReloaded.getLB().getTopList(type);

            if (topList != null && Util.get().isInteger(parts[1])) {
                int playerLeaderboardRank;
                try {
                    playerLeaderboardRank = Integer.parseInt(parts[1]);
                } catch (NumberFormatException e) {
                    return "INVALID-INPUT-(NAN)";
                }

                int playerLeaderboardIndex = playerLeaderboardRank - 1;
                if (playerLeaderboardIndex < 0) {
                    return "INVALID-INPUT-(RANK<1)";
                }

                if (topList.size() > playerLeaderboardIndex) {
                    String firstPartLower = parts[0].toLowerCase();

                    switch (firstPartLower) {
                        case "wins":
                            return "" + topList.get(playerLeaderboardIndex).getWins();
                        case "losses":
                            return "" + topList.get(playerLeaderboardIndex).getLoses();
                        case "kills":
                            return "" + topList.get(playerLeaderboardIndex).getKills();
                        case "deaths":
                            return "" + topList.get(playerLeaderboardIndex).getDeaths();
                        case "xp":
                            return "" + topList.get(playerLeaderboardIndex).getXp();
                        case "elo":
                            return "" + topList.get(playerLeaderboardIndex).getElo();
                        case "player":
                            return "" + topList.get(playerLeaderboardIndex).getName();
                        case "games_played":
                            return "" + (topList.get(playerLeaderboardIndex).getLoses() + topList.get(playerLeaderboardIndex).getWins());
                        case "kill_death": {
                            double stat = (double) topList.get(playerLeaderboardIndex).getKills() / (double) topList.get(playerLeaderboardIndex).getDeaths();
                            return String.format("%1$,.2f", stat);
                        }
                        case "win_loss": {
                            double stat = (double) topList.get(playerLeaderboardIndex).getWins() / (double) topList.get(playerLeaderboardIndex).getLoses();
                            return String.format("%1$,.2f", stat);
                        }
                    }
                }
            }
        }
        return "NO DATA";
    }
}
