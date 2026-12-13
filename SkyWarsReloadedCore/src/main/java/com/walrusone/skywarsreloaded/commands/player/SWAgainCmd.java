package com.walrusone.skywarsreloaded.commands.player;

import com.walrusone.skywarsreloaded.commands.BaseCmd;
import com.walrusone.skywarsreloaded.managers.AutoJoinManager;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * /sw again - join the next game right away (the [Play again] button).
 * Works after being eliminated or when the game has ended; in bungee mode it keeps the player on this server.
 */
public class SWAgainCmd extends BaseCmd {

    public SWAgainCmd(String t) {
        type = t;
        forcePlayer = true;
        cmdName = "again";
        alias = new String[]{"playagain", "next"};
        argLength = 1;
    }

    @Override
    public boolean run(CommandSender sender, Player player, String[] args) {
        AutoJoinManager.playAgain(player);
        return true;
    }
}
