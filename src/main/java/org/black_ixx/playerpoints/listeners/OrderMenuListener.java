package org.black_ixx.playerpoints.listeners;

import org.black_ixx.playerpoints.manager.OrderManager;
import org.black_ixx.playerpoints.menus.BaseOrderMenu;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.InventoryHolder;

public class OrderMenuListener implements Listener {

    private final OrderManager orderManager;

    public OrderMenuListener(OrderManager orderManager) {
        this.orderManager = orderManager;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getView().getTopInventory().getHolder();
        if (!(holder instanceof BaseOrderMenu))
            return;

        event.setCancelled(true);

        BaseOrderMenu menu = (BaseOrderMenu) holder;
        if (!menu.getPlayer().getUniqueId().equals(event.getWhoClicked().getUniqueId()))
            return;

        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(event.getView().getTopInventory()))
            return;

        menu.handleClick(event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof BaseOrderMenu)
            event.setCancelled(true);
    }

}
