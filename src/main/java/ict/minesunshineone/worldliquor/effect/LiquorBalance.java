package ict.minesunshineone.worldliquor.effect;

import net.kaleidoscope.lib.plugin.ConfigValues;
import org.bukkit.plugin.java.JavaPlugin;

/** Published atomically so combat and effect ticks never read a partially reloaded configuration. */
record LiquorBalance(int healInterval, double healPerLevel, double healCap, double tequilaFloor,
                     boolean beheadPlayers, double beheadCap, boolean fallImmunity, double elbowPerLevel, double elbowCap) {
    static final LiquorBalance DEFAULTS = new LiquorBalance(1, 1, 1024, .05, true, 1, true, .25, .75);

    LiquorBalance reload(JavaPlugin owner) {
        var config = owner.getConfig();
        var log = owner.getLogger();
        return new LiquorBalance(
                ConfigValues.integer(config, log, "balance.continuous-heal.interval-ticks", DEFAULTS.healInterval, healInterval, 1, 72000),
                ConfigValues.number(config, log, "balance.continuous-heal.per-level", DEFAULTS.healPerLevel, healPerLevel, 0, 1024),
                ConfigValues.number(config, log, "balance.continuous-heal.maximum", DEFAULTS.healCap, healCap, 0, 1024),
                ConfigValues.number(config, log, "balance.tequila.minimum-cap-fraction", DEFAULTS.tequilaFloor, tequilaFloor, .05, 1),
                ConfigValues.flag(config, log, "balance.beheading.allow-players", DEFAULTS.beheadPlayers, beheadPlayers),
                ConfigValues.number(config, log, "balance.beheading.max-chance", DEFAULTS.beheadCap, beheadCap, 0, 1),
                ConfigValues.flag(config, log, "balance.multi-jump.fall-immunity", DEFAULTS.fallImmunity, fallImmunity),
                ConfigValues.number(config, log, "balance.elbow-strike.per-level", DEFAULTS.elbowPerLevel, elbowPerLevel, 0, 10),
                ConfigValues.number(config, log, "balance.elbow-strike.maximum", DEFAULTS.elbowCap, elbowCap, 0, 10));
    }

    double elbow(int amplifier) {
        return amplifier < 0 ? 0 : Math.min(elbowCap, (amplifier + 1.0) * elbowPerLevel);
    }

    float heal(int amplifier) {
        return amplifier < 0 ? 0 : (float) Math.min(healCap, (amplifier + 1.0) * healPerLevel);
    }
}
