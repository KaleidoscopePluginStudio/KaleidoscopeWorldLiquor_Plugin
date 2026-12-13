package ict.minesunshineone.worldliquor.effect;

import org.bukkit.World;

/** Raw player respawn coordinates resolved across MC 1.21.1-26.3. */
public record RespawnPoint(World world, int x, int y, int z) { }
