package com.walrusone.skywarsreloaded.managers;

import com.walrusone.skywarsreloaded.SkyWarsReloaded;
import com.walrusone.skywarsreloaded.enums.GameType;
import com.walrusone.skywarsreloaded.enums.MatchState;
import com.walrusone.skywarsreloaded.enums.PlayerRemoveReason;
import com.walrusone.skywarsreloaded.game.GameMap;
import com.walrusone.skywarsreloaded.utilities.ExtConfig;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What happens to a player after their game (ported design for this server):
 * <ul>
 * <li>Single server (bungeeMode off): players are put into a game when they join the server. After a game
 * (or when eliminated without spectating) they go to the next game automatically. Leaving (the [Leave]
 * button, /sw quit, exit item) kicks them from the server.</li>
 * <li>Bungee mode: after a game players are sent to the bungee lobby server, unless they clicked
 * [Play again], then they stay on this server and join the next game.</li>
 * </ul>
 * Eliminated players and players of a finished game get clickable [Play again] [Leave] buttons.
 */
public final class AutoJoinManager {

    private static final Map<UUID, BukkitTask> pending = new HashMap<>();
    // Players that were already told that no game is available, to not repeat the message every retry
    private static final Set<UUID> notified = new HashSet<>();
    // Bungee mode: players that chose [Play again] and must not be sent to the lobby server
    private static final Set<UUID> staying = new HashSet<>();

    private AutoJoinManager() {
    }

    private static boolean bungee() {
        return SkyWarsReloaded.getCfg().bungeeMode();
    }

    /**
     * Single-server mode with auto join enabled.
     */
    public static boolean isActive() {
        ExtConfig ext = ExtConfig.get();
        return ext != null && ext.isAutoJoinEnabled() && !bungee();
    }

    /**
     * Bungee mode: the player chose to play again, so do not send them to the lobby server.
     */
    public static boolean isStaying(UUID uuid) {
        return staying.contains(uuid);
    }

    // ---------------------------------------------------------------- events

    /**
     * Player joined the server.
     */
    public static void onServerJoin(Player player) {
        if (isActive()) schedule(player, ExtConfig.get().getAutoJoinDelay());
    }

    /**
     * Player is back in the lobby because their game ended or they died without spectating.
     */
    public static void onReturnedToLobby(Player player) {
        if (isActive() && ExtConfig.get().isAutoJoinRequeue()) schedule(player, ExtConfig.get().getAutoJoinRequeueDelay());
    }

    /**
     * Player was eliminated and now spectates until the game ends.
     */
    public static void onEliminatedSpectating(Player player) {
        sendChoiceLater(player, true, 20L);
    }

    /**
     * Player was eliminated and, without spectating, sent back to the lobby (single-server mode only gives a choice,
     * in bungee mode they are already on their way to the lobby server).
     */
    public static void onEliminatedToLobby(Player player) {
        if (!bungee()) sendChoiceLater(player, false, 20L);
    }

    /**
     * The game was won; everyone still in the map gets the choice.
     */
    public static void onGameEnded(GameMap gameMap) {
        List<Player> players = new ArrayList<>(gameMap.getAlivePlayers());
        for (UUID uuid : gameMap.getSpectators()) {
            Player spec = Bukkit.getPlayer(uuid);
            if (spec != null && !players.contains(spec)) players.add(spec);
        }
        for (Player p : players) {
            if (p != null) sendChoiceLater(p, false, 40L);
        }
    }

    /**
     * Player left a game on purpose (/sw quit, exit item, spectator exit) or used [Leave].
     * Single-server mode: kick from the server. Bungee mode: the removal already sends them to the lobby server,
     * when they were not in a game they are sent there now.
     */
    public static void afterVoluntaryLeave(Player player, boolean wasInGame) {
        UUID uuid = player.getUniqueId();
        cancel(uuid);
        staying.remove(uuid);
        if (bungee()) {
            if (!wasInGame) {
                SkyWarsReloaded.get().sendBungeeMsg(player, "Connect", SkyWarsReloaded.getCfg().getBungeeLobby());
            }
            return;
        }
        if (!isActive()) return;
        // Give the restore / lobby teleport a moment before kicking
        if (!SkyWarsReloaded.get().isEnabled()) return;
        Bukkit.getScheduler().runTaskLater(SkyWarsReloaded.get(), () -> {
            if (player.isOnline()) player.kickPlayer(ExtConfig.color(ExtConfig.get().getKickMessage()));
        }, 5L);
    }

    public static void cancel(UUID uuid) {
        BukkitTask task = pending.remove(uuid);
        if (task != null) task.cancel();
        notified.remove(uuid);
    }

    public static void onQuit(UUID uuid) {
        cancel(uuid);
        staying.remove(uuid);
    }

    // ---------------------------------------------------------------- commands

    /**
     * [Play again] / /sw again.
     */
    public static void playAgain(Player player) {
        MatchManager matchManager = MatchManager.get();
        UUID uuid = player.getUniqueId();
        GameMap gameMap = matchManager.getPlayerMap(player);
        boolean spectating = gameMap != null && gameMap.getSpectators().contains(uuid);

        if (gameMap != null && !spectating && gameMap.getMatchState() != MatchState.ENDING) {
            // Still playing or waiting in this game
            player.sendMessage(ExtConfig.color(ExtConfig.get().getAgainInGame()));
            return;
        }
        if (bungee()) staying.add(uuid);
        if (gameMap != null) {
            // Leave the finished game / stop spectating; in bungee mode "staying" keeps the player on this server
            SkyWarsReloaded.get().getPlayerManager().removePlayer(player, PlayerRemoveReason.PLAYER_QUIT_GAME, null, false);
            schedule(player, 10L);
        } else {
            schedule(player, 1L);
        }
    }

    /**
     * [Leave] / /sw quit.
     */
    public static void leave(Player player) {
        GameMap gameMap = MatchManager.get().getPlayerMap(player);
        boolean inGame = gameMap != null;
        if (inGame) {
            boolean spectator = gameMap.getTeamCard(player) == null && gameMap.getSpectators().contains(player.getUniqueId());
            SkyWarsReloaded.get().getPlayerManager().removePlayer(player, PlayerRemoveReason.PLAYER_QUIT_GAME, null, !spectator);
        }
        afterVoluntaryLeave(player, inGame);
    }

    // ---------------------------------------------------------------- joining

    private static void schedule(Player player, long delayTicks) {
        // No tasks can be scheduled while the plugin is being disabled
        if (!SkyWarsReloaded.get().isEnabled()) return;
        UUID uuid = player.getUniqueId();
        BukkitTask old = pending.remove(uuid);
        if (old != null) old.cancel();
        pending.put(uuid, Bukkit.getScheduler().runTaskLater(SkyWarsReloaded.get(), () -> attempt(uuid), Math.max(1L, delayTicks)));
    }

    private static void attempt(UUID uuid) {
        pending.remove(uuid);
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !player.isOnline()) {
            notified.remove(uuid);
            staying.remove(uuid);
            return;
        }
        boolean stayingBungee = bungee() && staying.contains(uuid);
        if (!isActive() && !stayingBungee) return;

        MatchManager matchManager = MatchManager.get();
        // Already playing or spectating (e.g. joined through a menu or sign in the meantime)
        if (matchManager.getPlayerMap(player) != null || matchManager.isSpectating(player)) {
            notified.remove(uuid);
            staying.remove(uuid);
            return;
        }
        ExtConfig ext = ExtConfig.get();
        PlayerStat stats = PlayerStat.getPlayerStats(player);
        if (stats == null || !stats.isInitialized()) {
            // Stats still loading, try again shortly
            schedule(player, 20L);
            return;
        }

        GameMap joined = matchManager.joinGame(player, ext.getAutoJoinGameType());
        if (joined != null) {
            notified.remove(uuid);
            staying.remove(uuid);
            return;
        }
        if (stayingBungee) {
            // Bungee mode has no waiting lobby on this server: go to the lobby server instead
            staying.remove(uuid);
            player.sendMessage(ExtConfig.color(ext.getAgainFailedBungee()));
            SkyWarsReloaded.get().sendBungeeMsg(player, "Connect", SkyWarsReloaded.getCfg().getBungeeLobby());
            return;
        }
        // No free game right now (all running or full): wait and retry
        if (notified.add(uuid)) {
            String message = ext.getAutoJoinWaitingMessage();
            if (message != null && !message.isEmpty()) player.sendMessage(ExtConfig.color(message));
        }
        schedule(player, ext.getAutoJoinRetryDelay());
    }

    // ---------------------------------------------------------------- buttons

    private static void sendChoiceLater(Player player, boolean dead, long delay) {
        if (!SkyWarsReloaded.get().isEnabled()) return;
        ExtConfig ext = ExtConfig.get();
        if (ext == null || !ext.isChoiceButtons()) return;
        // Only useful where a choice changes something: single-server mode with auto join, or bungee mode
        if (!bungee() && !isActive()) return;
        Bukkit.getScheduler().runTaskLater(SkyWarsReloaded.get(), () -> {
            if (!player.isOnline()) return;
            if (dead) {
                // The death ended the game (or the player already left): the game-ended message covers it
                GameMap gameMap = MatchManager.get().getPlayerMap(player);
                if (gameMap == null || gameMap.getMatchState() == MatchState.ENDING) return;
            }
            sendChoice(player, dead);
        }, delay);
    }

    private static void sendChoice(Player player, boolean dead) {
        ExtConfig ext = ExtConfig.get();
        boolean bungee = bungee();
        List<BaseComponent> parts = new ArrayList<>();
        Collections.addAll(parts, TextComponent.fromLegacyText(ExtConfig.color(ext.getPrompt(bungee, dead))));
        Collections.addAll(parts, button(ext.getAgainButton(), ext.getAgainHover(), "/sw again"));
        parts.add(new TextComponent(" "));
        Collections.addAll(parts, button(ext.getLeaveButton(), ext.getLeaveHover(bungee), "/sw quit"));
        player.spigot().sendMessage(parts.toArray(new BaseComponent[0]));
    }

    private static BaseComponent[] button(String text, String hover, String command) {
        BaseComponent[] components = TextComponent.fromLegacyText(ExtConfig.color(text));
        for (BaseComponent c : components) {
            c.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command));
            if (hover != null && !hover.isEmpty()) {
                c.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, TextComponent.fromLegacyText(ExtConfig.color(hover))));
            }
        }
        return components;
    }

    /**
     * Parse the configured game type, falling back to ALL.
     */
    public static GameType parseGameType(String value) {
        if (value != null) {
            for (GameType type : GameType.values()) {
                if (type.name().equalsIgnoreCase(value.trim())) return type;
            }
        }
        return GameType.ALL;
    }
}
