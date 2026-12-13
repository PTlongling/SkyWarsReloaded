package com.walrusone.skywarsreloaded.utilities;

import org.bukkit.entity.Player;

public class Tagged {
    private Player player;
    private Long time;
    // Whether the last hit was done with a projectile (arrow, snowball, ...)
    private boolean projectile;

    public Tagged(Player player, Long time) {
        this(player, time, false);
    }

    public Tagged(Player player, Long time, boolean projectile) {
        this.player = player;
        this.time = time;
        this.projectile = projectile;
    }

    public Player getPlayer() {
        return player;
    }

    public Long getTime() {
        return time;
    }

    public boolean isProjectile() {
        return projectile;
    }
}
