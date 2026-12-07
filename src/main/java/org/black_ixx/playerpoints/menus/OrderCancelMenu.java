package org.black_ixx.playerpoints.menus;

import dev.rosewood.rosegarden.utils.StringPlaceholders;
import java.util.ArrayList;
import java.util.List;
import org.black_ixx.playerpoints.manager.OrderManager;
import org.black_ixx.playerpoints.models.PointsOrder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

public class OrderCancelMenu extends BaseOrderMenu {

    private final long orderId;

    public OrderCancelMenu(OrderManager orderManager, Player player, long orderId) {
        super(orderManager, player);
        this.orderId = orderId;
    }

    @Override
    public void open() {
        if (!this.orderManager.isAvailable()) {
            this.localeManager.sendMessage(this.player, this.orderManager.getUnavailableMessageKey());
            this.player.closeInventory();
            return;
        }

        PointsOrder order = this.orderManager.getOrder(this.orderId);
        if (order == null) {
            this.localeManager.sendMessage(this.player, "order-cancel-gone");
            this.orderManager.openMyOrders(this.player);
            return;
        }

        if (!order.getOwnerId().equals(this.player.getUniqueId())) {
            this.localeManager.sendMessage(this.player, "order-cancel-not-owner");
            this.orderManager.openBrowse(this.player);
            return;
        }

        this.createInventory(27, this.localeManager.getLocaleMessage("order-gui-cancel-title", StringPlaceholders.of("id", order.getId())));

        List<String> lore = new ArrayList<>();
        if (order.getType().isBuyPoints()) {
            lore.add(this.localeManager.getLocaleMessage("order-item-lore-selling-money", StringPlaceholders.of("money", this.orderManager.formatMoney(order.getMoney()))));
            lore.add(this.localeManager.getLocaleMessage("order-item-lore-price-points", StringPlaceholders.of("points", this.orderManager.formatPoints(order.getOriginalPoints()))));
        } else {
            lore.add(this.localeManager.getLocaleMessage("order-item-lore-selling-points", StringPlaceholders.of("points", this.orderManager.formatPoints(order.getOriginalPoints()))));
            lore.add(this.localeManager.getLocaleMessage("order-item-lore-price-money", StringPlaceholders.of("money", this.orderManager.formatMoney(order.getMoney()))));
        }
        lore.add(this.localeManager.getLocaleMessage("order-item-lore-rate", StringPlaceholders.of("rate", this.orderManager.formatMoney(order.getPricePerPoint()))));
        lore.add(this.localeManager.getLocaleMessage("order-item-lore-remaining", StringPlaceholders.of("amount", this.orderManager.formatPoints(order.getRemainingPoints()))));
        lore.add(this.localeManager.getLocaleMessage("order-item-lore-remaining-money", StringPlaceholders.of("money", this.orderManager.formatMoney(order.getRemainingMoney()))));

        this.inventory.setItem(13, this.item(Material.BOOK,
                this.localeManager.getLocaleMessage("order-item-name", StringPlaceholders.of("id", order.getId())), lore));

        this.inventory.setItem(11, this.item(Material.ARROW, this.localeManager.getLocaleMessage("order-gui-back")));
        this.inventory.setItem(15, this.item(Material.REDSTONE,
                this.localeManager.getLocaleMessage("order-gui-cancel-confirm"),
                this.localeManager.getLocaleMessage("order-gui-cancel-confirm-lore")));
        this.openInventory();
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        if (slot == 11) {
            this.orderManager.openMyOrders(this.player);
            return;
        }

        if (slot == 15) {
            OrderManager.CancelOutcome outcome = this.orderManager.cancelOrder(this.player, this.orderId);
            this.orderManager.sendCancelOutcome(this.player, outcome);
            this.orderManager.openMyOrders(this.player);
        }
    }

}
