package com.walrusone.skywarsreloaded.listeners;

import com.walrusone.skywarsreloaded.SkyWarsReloaded;
import com.walrusone.skywarsreloaded.enums.PlayerRemoveReason;
import com.walrusone.skywarsreloaded.game.GameMap;
import com.walrusone.skywarsreloaded.managers.AutoJoinManager;
import com.walrusone.skywarsreloaded.managers.PlayerStat;
import com.walrusone.skywarsreloaded.utilities.ExtConfig;
import com.walrusone.skywarsreloaded.utilities.Party;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

public class PlayerQuitListener implements org.bukkit.event.Listener {
    public PlayerQuitListener() {
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        final Player player = event.getPlayer();
        String quitMessage = ExtConfig.get().getQuitMessage();
        event.setQuitMessage(quitMessage.isEmpty() ? null : ExtConfig.color(quitMessage.replace("{player}", player.getName())));
        final UUID uuid = player.getUniqueId();
        AutoJoinManager.onQuit(uuid);
        Party party = Party.getParty(player);
        if (party != null) {
            party.removeMember(player);
        }

        GameMap playerMap = SkyWarsReloaded.get().getMatchManager().getPlayerMap(player);
        if (playerMap != null) {
            SkyWarsReloaded.get().getPlayerManager().removePlayer(
                    player, PlayerRemoveReason.PLAYER_QUIT_SERVER, null, true);
        }

        PlayerStat pStats = PlayerStat.getPlayerStats(uuid);
        // Save right away, also when leaving a running game: the removal above may have changed the
        // stats (death, kill credit, run count, ELO) and the player is no longer part of the match
        // when it ends. Changes made after this (e.g. a loss for their team) go through OfflineStatUpdater.
        if (pStats != null) {
            pStats.saveStats(() -> PlayerStat.removePlayer(uuid.toString()));
        }
        PlayerStat.resetScoreboard(player);
    }
}
