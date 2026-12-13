package com.walrusone.skywarsreloaded.utilities;

import com.google.common.base.Charsets;
import com.walrusone.skywarsreloaded.SkyWarsReloaded;
import com.walrusone.skywarsreloaded.enums.GameType;
import com.walrusone.skywarsreloaded.managers.AutoJoinManager;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;

/**
 * Settings for the features ported from the 4.1.3 fork (damage display, bow hit/kill
 * messages, kill title, run count and ELO). Backed by ext_config.yml.
 * The root level keys are kept identical to the fork so an existing ext_config.yml keeps working.
 */
public class ExtConfig {

    public static final int FALLBACK_DEFAULT_ELO = 1500;
    private static final String FILE_NAME = "ext_config.yml";

    private static ExtConfig instance;

    private int fadein;
    private int stay;
    private int fadeout;
    private String healths;
    private String killSubtitle;
    private String hitSubtitle;
    private String bowHit;
    private String bowKill;
    private String shon;
    private String shonAlready;
    private String shonNotify;
    private String shoff;
    private String shoffAlready;
    private String shoffNotify;

    private boolean damageTitleEnabled;
    private boolean damageTitleDefault;
    private boolean joinNotifyEnabled;
    private boolean bowHitMessageEnabled;
    private boolean rodHitMessageEnabled;
    private boolean bowKillBroadcastEnabled;
    private boolean killTitleEnabled;
    private boolean countRunsEnabled;

    private boolean eloEnabled;
    private int defaultElo;
    private double eloKFactor;
    private boolean eloTeamGames;
    private String eloChangeMessage;

    private boolean autoJoinEnabled;
    private long autoJoinDelay;
    private boolean autoJoinRequeue;
    private long autoJoinRequeueDelay;
    private long autoJoinRetryDelay;
    private GameType autoJoinGameType;
    private String autoJoinWaitingMessage;

    private String joinMessage;
    private String quitMessage;

    private boolean choiceButtons;
    private String promptSingle;
    private String promptBungee;
    private String promptDeadSingle;
    private String promptDeadBungee;
    private String againButton;
    private String againHover;
    private String leaveButton;
    private String leaveHoverSingle;
    private String leaveHoverBungee;
    private String kickMessage;
    private String againInGame;
    private String againFailedBungee;

    public ExtConfig() {
        instance = this;
        load();
    }

    public static ExtConfig get() {
        return instance;
    }

    /**
     * @return the configured starting ELO, also safe to call before the config was loaded
     */
    public static int defaultElo() {
        return instance == null ? FALLBACK_DEFAULT_ELO : instance.defaultElo;
    }

    public void load() {
        SkyWarsReloaded plugin = SkyWarsReloaded.get();
        File file = new File(plugin.getDataFolder(), FILE_NAME);
        if (!file.exists()) {
            plugin.saveResource(FILE_NAME, false);
        }

        FileConfiguration config = loadUtf8(file);
        YamlConfiguration defaults = loadDefaults();
        if (defaults != null) {
            config.setDefaults(defaults);
            // Add keys introduced after the user's file was created (e.g. an ext_config.yml from the old fork)
            boolean missingKeys = false;
            for (String key : defaults.getKeys(true)) {
                if (!config.isSet(key)) {
                    missingKeys = true;
                    break;
                }
            }
            if (missingKeys) {
                config.options().copyDefaults(true);
                try {
                    config.save(file);
                } catch (IOException e) {
                    plugin.getLogger().warning("Failed to update " + FILE_NAME + ": " + e.getMessage());
                }
            }
        }

        // Read through get(path) so the bundled defaults are used for keys the user's file does not have yet
        // (get(path, fallback) would return the fallback instead of the bundled default)
        cfg = config;
        fadein = (int) num("fadein", 20);
        stay = (int) num("stay", 40);
        fadeout = (int) num("fadeout", 20);
        healths = str("healths", "");
        killSubtitle = str("kill_subtitle", "");
        hitSubtitle = str("hit_subtitle", "");
        bowHit = str("bow_hit", "");
        bowKill = str("bow_kill", "");
        shon = str("shon", "");
        shonAlready = str("shon_e", "");
        shonNotify = str("shon_notif", "");
        shoff = str("shoff", "");
        shoffAlready = str("shoff_e", "");
        shoffNotify = str("shoff_notif", "");

        damageTitleEnabled = bool("features.damage-title", true);
        damageTitleDefault = bool("features.damage-title-default", true);
        joinNotifyEnabled = bool("features.join-notify", true);
        bowHitMessageEnabled = bool("features.bow-hit-message", true);
        rodHitMessageEnabled = bool("features.rod-hit-message", true);
        bowKillBroadcastEnabled = bool("features.bow-kill-broadcast", true);
        killTitleEnabled = bool("features.kill-title", true);
        countRunsEnabled = bool("features.count-runs", true);

        eloEnabled = bool("elo.enabled", true);
        defaultElo = (int) num("elo.default", FALLBACK_DEFAULT_ELO);
        eloKFactor = dbl("elo.k-factor", 32);
        eloTeamGames = bool("elo.team-games", false);
        eloChangeMessage = str("elo.change-message", "");

        autoJoinEnabled = bool("auto-join.enabled", true);
        autoJoinDelay = num("auto-join.delay", 20L);
        autoJoinRequeue = bool("auto-join.requeue", true);
        autoJoinRequeueDelay = num("auto-join.requeue-delay", 100L);
        autoJoinRetryDelay = Math.max(20L, num("auto-join.retry-delay", 100L));
        autoJoinGameType = AutoJoinManager.parseGameType(str("auto-join.game-type", "ALL"));
        autoJoinWaitingMessage = str("auto-join.waiting-message", "");

        joinMessage = str("join-message", "");
        quitMessage = str("quit-message", "");

        choiceButtons = bool("after-game.choice-buttons", true);
        promptSingle = str("after-game.prompt-single", "");
        promptBungee = str("after-game.prompt-bungee", "");
        promptDeadSingle = str("after-game.prompt-dead-single", "");
        promptDeadBungee = str("after-game.prompt-dead-bungee", "");
        againButton = str("after-game.again-button", "[Play again]");
        againHover = str("after-game.again-hover", "");
        leaveButton = str("after-game.leave-button", "[Leave]");
        leaveHoverSingle = str("after-game.leave-hover-single", "");
        leaveHoverBungee = str("after-game.leave-hover-bungee", "");
        kickMessage = str("after-game.kick-message", "");
        againInGame = str("after-game.again-in-game", "");
        againFailedBungee = str("after-game.again-failed-bungee", "");
        cfg = null;
    }

    private FileConfiguration cfg;

    private String str(String path, String fallback) {
        Object v = cfg.get(path);
        return v != null ? String.valueOf(v) : fallback;
    }

    private boolean bool(String path, boolean fallback) {
        Object v = cfg.get(path);
        return v instanceof Boolean ? (Boolean) v : fallback;
    }

    private long num(String path, long fallback) {
        Object v = cfg.get(path);
        return v instanceof Number ? ((Number) v).longValue() : fallback;
    }

    private double dbl(String path, double fallback) {
        Object v = cfg.get(path);
        return v instanceof Number ? ((Number) v).doubleValue() : fallback;
    }

    private static FileConfiguration loadUtf8(File file) {
        try (Reader reader = new InputStreamReader(new FileInputStream(file), Charsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        } catch (IOException e) {
            SkyWarsReloaded.get().getLogger().warning("Failed to read " + FILE_NAME + ", using defaults: " + e.getMessage());
            return new YamlConfiguration();
        }
    }

    private static YamlConfiguration loadDefaults() {
        InputStream stream = SkyWarsReloaded.get().getResource(FILE_NAME);
        if (stream == null) return null;
        try (Reader reader = new InputStreamReader(stream, Charsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        } catch (IOException e) {
            return null;
        }
    }

    public static String color(String message) {
        return message == null ? "" : ChatColor.translateAlternateColorCodes('&', message);
    }

    public int getFadein() {
        return fadein;
    }

    public int getStay() {
        return stay;
    }

    public int getFadeout() {
        return fadeout;
    }

    public String getHealths() {
        return healths;
    }

    public String getKillSubtitle() {
        return killSubtitle;
    }

    public String getHitSubtitle() {
        return hitSubtitle;
    }

    public String getBowHit() {
        return bowHit;
    }

    public String getBowKill() {
        return bowKill;
    }

    public String getShon() {
        return shon;
    }

    public String getShonAlready() {
        return shonAlready;
    }

    public String getShonNotify() {
        return shonNotify;
    }

    public String getShoff() {
        return shoff;
    }

    public String getShoffAlready() {
        return shoffAlready;
    }

    public String getShoffNotify() {
        return shoffNotify;
    }

    public boolean isDamageTitleEnabled() {
        return damageTitleEnabled;
    }

    public boolean getDamageTitleDefault() {
        return damageTitleDefault;
    }

    public boolean isJoinNotifyEnabled() {
        return joinNotifyEnabled;
    }

    public boolean isBowHitMessageEnabled() {
        return bowHitMessageEnabled;
    }

    public boolean isRodHitMessageEnabled() {
        return rodHitMessageEnabled;
    }

    public boolean isBowKillBroadcastEnabled() {
        return bowKillBroadcastEnabled;
    }

    public boolean isKillTitleEnabled() {
        return killTitleEnabled;
    }

    public boolean isCountRunsEnabled() {
        return countRunsEnabled;
    }

    public boolean isEloEnabled() {
        return eloEnabled;
    }

    public int getDefaultElo() {
        return defaultElo;
    }

    public double getEloKFactor() {
        return eloKFactor;
    }

    public boolean isEloTeamGames() {
        return eloTeamGames;
    }

    public String getEloChangeMessage() {
        return eloChangeMessage;
    }

    public boolean isAutoJoinEnabled() {
        return autoJoinEnabled;
    }

    public long getAutoJoinDelay() {
        return autoJoinDelay;
    }

    public boolean isAutoJoinRequeue() {
        return autoJoinRequeue;
    }

    public long getAutoJoinRequeueDelay() {
        return autoJoinRequeueDelay;
    }

    public long getAutoJoinRetryDelay() {
        return autoJoinRetryDelay;
    }

    public GameType getAutoJoinGameType() {
        return autoJoinGameType;
    }

    public String getAutoJoinWaitingMessage() {
        return autoJoinWaitingMessage;
    }

    /**
     * Server join/quit message replacing the vanilla "joined the game"; "" hides it.
     */
    public String getJoinMessage() {
        return joinMessage;
    }

    public String getQuitMessage() {
        return quitMessage;
    }

    public boolean isChoiceButtons() {
        return choiceButtons;
    }

    /**
     * @param bungee whether the server runs in bungee mode
     * @param dead   true when shown to an eliminated player (spectating until the game ends)
     */
    public String getPrompt(boolean bungee, boolean dead) {
        if (dead) return bungee ? promptDeadBungee : promptDeadSingle;
        return bungee ? promptBungee : promptSingle;
    }

    public String getAgainButton() {
        return againButton;
    }

    public String getAgainHover() {
        return againHover;
    }

    public String getLeaveButton() {
        return leaveButton;
    }

    public String getLeaveHover(boolean bungee) {
        return bungee ? leaveHoverBungee : leaveHoverSingle;
    }

    public String getKickMessage() {
        return kickMessage;
    }

    public String getAgainInGame() {
        return againInGame;
    }

    public String getAgainFailedBungee() {
        return againFailedBungee;
    }
}
