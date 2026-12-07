package org.black_ixx.playerpoints.listeners;

import org.black_ixx.playerpoints.PlayerPoints;
import org.black_ixx.playerpoints.manager.OrderManager;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class OrderChatListener implements Listener {

    private final OrderManager orderManager;

    public OrderChatListener(OrderManager orderManager) {
        this.orderManager = orderManager;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        if (!this.orderManager.hasPendingInput(player.getUniqueId()))
            return;

        event.setCancelled(true);
        String message = event.getMessage();
        PlayerPoints.getInstance().getScheduler().runTaskAtEntity(player, () -> this.orderManager.handleChatInput(player, message));
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        this.orderManager.clearPendingInput(event.getPlayer().getUniqueId());
    }

}
