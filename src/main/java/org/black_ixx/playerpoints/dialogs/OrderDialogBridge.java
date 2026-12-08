package org.black_ixx.playerpoints.dialogs;

import org.black_ixx.playerpoints.PlayerPoints;
import org.black_ixx.playerpoints.manager.OrderManager;
import org.black_ixx.playerpoints.models.OrderType;
import org.bukkit.entity.Player;

/**
 * A Paper-class-free bridge so the rest of the plugin can run on Spigot/older
 * servers without ever loading the dialog implementation.
 */
public final class OrderDialogBridge {

    private static boolean warned;

    private OrderDialogBridge() {
    }

    public static boolean isAvailable() {
        return PaperDialogSupport.isAvailable();
    }

    public static boolean openCreate(Player player, OrderType type, OrderManager manager) {
        if (!isAvailable())
            return false;

        try {
            Class<?> dialogClass = Class.forName("org.black_ixx.playerpoints.dialogs.PaperOrderDialogs");
            dialogClass.getMethod("openCreate", Player.class, OrderType.class, OrderManager.class)
                    .invoke(null, player, type, manager);
            return true;
        } catch (ReflectiveOperationException | LinkageError e) {
            if (!warned) {
                warned = true;
                PlayerPoints.getInstance().getLogger().log(java.util.logging.Level.WARNING,
                        "Could not open the order creation dialog; using chat input.", e);
            }
            return false;
        }
    }

}
