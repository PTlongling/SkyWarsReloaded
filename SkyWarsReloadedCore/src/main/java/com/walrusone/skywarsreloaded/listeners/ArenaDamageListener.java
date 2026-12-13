package com.walrusone.skywarsreloaded.listeners;

import com.walrusone.skywarsreloaded.SkyWarsReloaded;
import com.walrusone.skywarsreloaded.enums.MatchState;
import com.walrusone.skywarsreloaded.game.GameMap;
import com.walrusone.skywarsreloaded.game.PlayerData;
import com.walrusone.skywarsreloaded.managers.PlayerStat;
import com.walrusone.skywarsreloaded.managers.GameMapManager;
import com.walrusone.skywarsreloaded.managers.MatchManager;
import com.walrusone.skywarsreloaded.matchevents.EnderDragonEvent;
import com.walrusone.skywarsreloaded.matchevents.MatchEvent;
import com.walrusone.skywarsreloaded.utilities.ExtConfig;
import com.walrusone.skywarsreloaded.utilities.Util;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.*;

public class ArenaDamageListener implements org.bukkit.event.Listener {


    public ArenaDamageListener() {
    }

    @EventHandler
    public void dragonDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof EnderDragon) {
            GameMap map = SkyWarsReloaded.getGameMapMgr().getMap(e.getEntity().getLocation().getWorld().getName());
            if (map == null) return;

            for (MatchEvent event : map.getEvents()) {
                if (event instanceof EnderDragonEvent && event.isEnabled()) {
                    if (((EnderDragonEvent)event).makeDragonInvulnerable) {
                        e.setDamage(0);
                    }
                }
            }

         }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void playerDamagedByAlly(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        if ((event.getEntity() instanceof Player)) {
            Player target = (Player) event.getEntity();
            GameMap gameMap = MatchManager.get().getPlayerMap(target);
            if ((gameMap != null) && (!gameMap.getSpectators().contains(target.getUniqueId()))) {
                if ((gameMap.getMatchState() == MatchState.ENDING || gameMap.getMatchState() == MatchState.WAITINGSTART || gameMap.getMatchState() == MatchState.WAITINGLOBBY) ||
                        gameMap.isDisableDamage()) {
                    event.setCancelled(true);
                // Friendly fire attack
                } else if (!gameMap.allowFriendlyFire() && damager instanceof Player && gameMap.getMatchState() == MatchState.PLAYING && gameMap.getTeamCard(target).equals(gameMap.getTeamCard((Player)damager))) {
                    event.setCancelled(true);
                // Friendly fire shoot
                } else if (!gameMap.allowFriendlyFire() && event.getCause() == EntityDamageEvent.DamageCause.PROJECTILE && gameMap.getMatchState() == MatchState.PLAYING && ((Projectile)damager).getShooter() != null
                        && ((Projectile)damager).getShooter() instanceof Player
                        && gameMap.getTeamCard(target).equals(gameMap.getTeamCard((Player) ((Projectile)damager).getShooter()))) {
                    event.setCancelled(true);
                // Process pvp events
                } else {
                    event.setCancelled(false);
                    if (gameMap.getProjectilesOnly()) {
                        if ((damager instanceof Projectile)) {
                            doProjectile(gameMap, damager, event, target);
                        } else if ((damager instanceof Player)) {
                            event.setCancelled(true);
                        }
                    } else if ((damager instanceof Projectile)) {
                        doProjectile(gameMap, damager, event, target);
                    } else if ((damager instanceof Player)) {
                        doPVP(damager, target, event, gameMap);
                    }
                }
            }
        }
    }


    private void doProjectile(GameMap gMap, Entity damager, EntityDamageByEntityEvent event, Player victim) {
        Projectile proj = (Projectile) damager;
        if ((damager instanceof Snowball)) {
            event.setDamage(com.walrusone.skywarsreloaded.SkyWarsReloaded.getCfg().getSnowDamage());
        }
        if ((damager instanceof Egg)) {
            event.setDamage(com.walrusone.skywarsreloaded.SkyWarsReloaded.getCfg().getEggDamage());
        }
        if (gMap.isDoubleDamageEnabled()) {
            event.setDamage(event.getDamage() * 2.0D);
        }
        if ((proj.getShooter() instanceof Player)) {
            Player attacker = (Player) proj.getShooter();
            if ((attacker != null) && (attacker != victim)) {
                PlayerData pd = PlayerData.getPlayerData(victim.getUniqueId());
                if (pd != null) {
                    pd.setTaggedBy(attacker, true);
                    sendProjectileHitFeedback(damager, event, attacker, victim);
                }
            }
        }
    }

    /**
     * Arrow hit: tell the shooter the damage, distance and remaining health of the victim.
     * Fishing rod hit: tell the user the remaining health of the victim.
     */
    private void sendProjectileHitFeedback(Entity damager, EntityDamageByEntityEvent event, Player attacker, Player victim) {
        ExtConfig ext = ExtConfig.get();
        boolean arrow = damager instanceof Arrow;
        boolean rod = damager instanceof FishHook;
        if (!(arrow && ext.isBowHitMessageEnabled()) && !(rod && ext.isRodHitMessageEnabled())) return;

        double damage = event.getFinalDamage();
        double remainingHealth = Math.max(0.0, victim.getHealth() - damage);
        if (arrow) {
            double distance = attacker.getWorld().equals(victim.getWorld()) ? attacker.getLocation().distance(victim.getLocation()) : 0;
            attacker.sendMessage(ExtConfig.color(ext.getBowHit()
                    .replace("{target}", victim.getName())
                    .replace("{hurt_two}", String.format("%.2f", damage))
                    .replace("{hurt_one}", String.format("%.1f", damage))
                    .replace("{distance}", String.format("%.2f", distance))));
        }
        attacker.sendMessage(ExtConfig.color(ext.getHealths()
                .replace("{player}", victim.getName())
                .replace("{hurt_two}", String.format("%.2f", remainingHealth))
                .replace("{hurt_one}", String.format("%.1f", remainingHealth))));
    }

    private void doPVP(Entity damager, Player victim, EntityDamageByEntityEvent event, GameMap gMap) {
        Player attacker = (Player) damager;
        PlayerData playerData = PlayerData.getPlayerData(victim.getUniqueId());
        if (gMap.isDoubleDamageEnabled()) {
            event.setDamage(event.getDamage() * 2.0D);
        }
        if (playerData != null && victim != damager) {
            playerData.setTaggedBy(attacker);
            sendDamageTitle(event, attacker);
        }
    }

    /**
     * Show the dealt damage as a subtitle to the attacker, unless they turned it off with /shoff.
     */
    private void sendDamageTitle(EntityDamageByEntityEvent event, Player attacker) {
        ExtConfig ext = ExtConfig.get();
        if (!ext.isDamageTitleEnabled()) return;
        PlayerStat stats = PlayerStat.getPlayerStats(attacker);
        if (stats == null || !stats.isShowDamage()) return;

        String subtitle = ext.getHitSubtitle().replace("{hurt_one}", String.format("%.1f", event.getFinalDamage()));
        Util.get().sendTitle(attacker, ext.getFadein(), ext.getStay(), ext.getFadeout(), "", ExtConfig.color(subtitle));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void playerDamaged(EntityDamageEvent event) {
        if ((event.getEntity() instanceof Player)) {
            Player player = (Player) event.getEntity();
            GameMap gameMap = MatchManager.get().getPlayerMap(player);
            if (gameMap != null) {
                if (gameMap.getMatchState() == MatchState.ENDING || gameMap.getMatchState() == MatchState.WAITINGSTART || gameMap.getMatchState() == MatchState.WAITINGLOBBY) {
                    event.setCancelled(true);
                } else if (!gameMap.getAllowFallDamage() && event.getCause() == EntityDamageEvent.DamageCause.FALL) {
                    event.setCancelled(true);
                } else if (gameMap.isDisableDamage() && event.getCause() != EntityDamageEvent.DamageCause.VOID) {
                    event.setCancelled(true);
                } else {
                    event.setCancelled(false);
                }
            }
        }
    }


    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void satLoss(FoodLevelChangeEvent event) {
        if ((event.getEntity() instanceof Player)) {
            Player player = (Player) event.getEntity();
            GameMap gameMap = MatchManager.get().getPlayerMap(player);
            if (gameMap != null && (gameMap.getMatchState() == MatchState.WAITINGSTART || gameMap.getMatchState() == MatchState.WAITINGLOBBY || gameMap.getMatchState() == MatchState.ENDING)) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void regen(EntityRegainHealthEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getEntity();
        GameMap gameMap = MatchManager.get().getPlayerMap(player);
        if (gameMap != null && !gameMap.allowRegen()) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void bowEvent(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getEntity();
        GameMap gameMap = MatchManager.get().getPlayerMap(player);
        if ((gameMap != null) && (
                (gameMap.getMatchState() == MatchState.WAITINGSTART || gameMap.getMatchState() == MatchState.WAITINGLOBBY) || (gameMap.getMatchState() == MatchState.ENDING))) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onAnvilLand(EntityChangeBlockEvent event) {
        FallingBlock fb;
        if ((event.getEntity() instanceof FallingBlock)) {
            fb = (FallingBlock) event.getEntity();
            if (com.walrusone.skywarsreloaded.SkyWarsReloaded.getNMS().checkMaterial(fb, org.bukkit.Material.ANVIL)) {
                for (GameMap gMap : SkyWarsReloaded.getGameMapMgr().getPlayableArenas(com.walrusone.skywarsreloaded.enums.GameType.ALL)) {
                    if (gMap.getAnvils().contains(event.getEntity().getUniqueId().toString())) {
                        event.setCancelled(true);
                        gMap.getAnvils().remove(event.getEntity().getUniqueId().toString());
                        return;
                    }
                }
            } else if (com.walrusone.skywarsreloaded.SkyWarsReloaded.getNMS().checkMaterial(fb, org.bukkit.Material.SAND)) {
                for (GameMap gMap : SkyWarsReloaded.getGameMapMgr().getPlayableArenas(com.walrusone.skywarsreloaded.enums.GameType.ALL)) {
                    for (com.walrusone.skywarsreloaded.game.Crate crate : gMap.getCrates()) {
                        if (fb.equals(crate.getEntity())) {
                            event.setCancelled(true);
                            fb.setDropItem(false);
                            fb.getWorld().getBlockAt(fb.getLocation()).setType(org.bukkit.Material.ENDER_CHEST);
                            crate.setLocation(fb.getWorld().getBlockAt(fb.getLocation()));
                            fb.remove();
                        }
                    }
                }
            }
        }
    }
}
