package com.walrusone.skywarsreloaded.commands;

import com.walrusone.skywarsreloaded.SkyWarsReloaded;
import com.walrusone.skywarsreloaded.database.DataStorage;
import com.walrusone.skywarsreloaded.managers.PlayerStat;
import com.walrusone.skywarsreloaded.utilities.ExtConfig;
import com.walrusone.skywarsreloaded.utilities.Messaging;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * /shon and /shoff - turn the damage subtitle on or off for yourself (ported from the 4.1.3 fork).
 */
public class ShowDamageCmd implements CommandExecutor {

    private final boolean enable;

    public ShowDamageCmd(boolean enable) {
        this.enable = enable;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(new Messaging.MessageFormatter().format("error.must-be-player"));
            return true;
        }
        Player player = (Player) sender;
        PlayerStat stats = PlayerStat.getPlayerStats(player);
        if (stats == null || !stats.isInitialized()) {
            player.sendMessage(new Messaging.MessageFormatter().format("stats.not-ready"));
            return true;
        }

        ExtConfig ext = ExtConfig.get();
        if (stats.isShowDamage() == enable) {
            player.sendMessage(ExtConfig.color(enable ? ext.getShonAlready() : ext.getShoffAlready()));
            return true;
        }

        stats.setShowDamage(enable);
        Bukkit.getScheduler().runTaskAsynchronously(SkyWarsReloaded.get(), () -> DataStorage.get().saveStats(stats));
        player.sendMessage(ExtConfig.color(enable ? ext.getShon() : ext.getShoff()));
        return true;
    }
}
