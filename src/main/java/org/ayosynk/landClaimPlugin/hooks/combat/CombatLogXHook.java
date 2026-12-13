package org.ayosynk.landClaimPlugin.hooks.combat;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;

/**
 * Reflection-based hook for CombatLogX (v11+) that checks whether a player
 * is currently combat-tagged without requiring a compile-time dependency.
 */
public class CombatLogXHook implements CombatHook {

    private final Object combatManager;
    private final Method isInCombatMethod;

    public CombatLogXHook() throws ReflectiveOperationException {
        Plugin combatLogX = Bukkit.getPluginManager().getPlugin("CombatLogX");
        if (combatLogX == null) {
            throw new IllegalStateException("CombatLogX plugin not loaded");
        }
        Method getCombatManager = combatLogX.getClass().getMethod("getCombatManager");
        this.combatManager = getCombatManager.invoke(combatLogX);
        if (this.combatManager == null) {
            throw new IllegalStateException("CombatLogX combat manager is null");
        }
        this.isInCombatMethod = this.combatManager.getClass().getMethod("isInCombat", Player.class);
    }

    @Override
    public boolean isInCombat(Player player) {
        if (player == null || combatManager == null || isInCombatMethod == null) {
            return false;
        }
        try {
            Object result = isInCombatMethod.invoke(combatManager, player);
            return result instanceof Boolean b && b;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
