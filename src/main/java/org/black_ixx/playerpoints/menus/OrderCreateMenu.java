package org.black_ixx.playerpoints.menus;

import dev.rosewood.rosegarden.utils.StringPlaceholders;
import org.black_ixx.playerpoints.manager.OrderManager;
import org.black_ixx.playerpoints.models.OrderType;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

public class OrderCreateMenu extends BaseOrderMenu {

    public OrderCreateMenu(OrderManager orderManager, Player player) {
        super(orderManager, player);
    }

    @Override
    public void open() {
        if (!this.orderManager.isAvailable()) {
            this.localeManager.sendMessage(this.player, this.orderManager.getUnavailableMessageKey());
            this.player.closeInventory();
            return;
        }

        this.createInventory(27, this.localeManager.getLocaleMessage("order-gui-create-title"));

        this.inventory.setItem(4, this.item(Material.BOOK, this.localeManager.getLocaleMessage("order-gui-info"),
                this.localeManager.getLocaleMessage("order-create-info", StringPlaceholders.builder("min", this.orderManager.formatPoints(this.orderManager.getMinimumPoints()))
                        .add("max", this.orderManager.formatPoints(this.orderManager.getMaximumPoints()))
                        .add("minprice", this.orderManager.formatMoney(this.orderManager.getMinimumPrice()))
                        .add("maxprice", this.orderManager.formatMoney(this.orderManager.getMaximumPrice()))
                        .add("maxactive", this.orderManager.getMaximumActiveOrders())
                        .build())));

        this.inventory.setItem(11, this.item(Material.EMERALD,
                this.localeManager.getLocaleMessage("order-create-buy-name"),
                this.localeManager.getLocaleMessage("order-create-buy-lore")));

        this.inventory.setItem(15, this.item(Material.GOLD_INGOT,
                this.localeManager.getLocaleMessage("order-create-sell-name"),
                this.localeManager.getLocaleMessage("order-create-sell-lore")));

        this.inventory.setItem(22, this.item(Material.ARROW, this.localeManager.getLocaleMessage("order-gui-back")));
        this.openInventory();
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        if (slot == 11) {
            this.orderManager.startCreateInput(this.player, OrderType.BUY_POINTS);
        } else if (slot == 15) {
            this.orderManager.startCreateInput(this.player, OrderType.SELL_POINTS);
        } else if (slot == 22) {
            this.orderManager.openBrowse(this.player);
        }
    }

}
