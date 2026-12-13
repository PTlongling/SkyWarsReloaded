package com.walrusone.skywarsreloaded.commands.player;

import com.walrusone.skywarsreloaded.SkyWarsReloaded;
import com.walrusone.skywarsreloaded.commands.BaseCmd;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * /sw info - shows the plugin version and its authors.
 */
public class SWInfoCmd extends BaseCmd {

    public SWInfoCmd(String t) {
        type = t;
        forcePlayer = false;
        cmdName = "info";
        alias = new String[]{"i", "about", "author"};
        argLength = 1;
    }

    @Override
    public boolean run(CommandSender sender, Player player, String[] args) {
        for (String line : SkyWarsReloaded.getAuthorInfo()) {
            sender.sendMessage(line);
        }
        return true;
    }
}
