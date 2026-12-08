package org.black_ixx.playerpoints.menus;

import dev.rosewood.rosegarden.utils.StringPlaceholders;
import java.util.ArrayList;
import java.util.List;
import org.black_ixx.playerpoints.manager.OrderManager;
import org.black_ixx.playerpoints.models.OrderStatus;
import org.black_ixx.playerpoints.models.PointsOrder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public class OrderMyOrdersMenu extends BaseOrderMenu {

    private static final int ITEMS_PER_PAGE = 45;

    private int page;
    private List<PointsOrder> pageOrders;

    public OrderMyOrdersMenu(OrderManager orderManager, Player player) {
        this(orderManager, player, 1);
    }

    public OrderMyOrdersMenu(OrderManager orderManager, Player player, int page) {
        super(orderManager, player);
        this.page = page;
    }

    @Override
    public void open() {
        if (!this.orderManager.isAvailable()) {
            this.localeManager.sendMessage(this.player, this.orderManager.getUnavailableMessageKey());
            this.player.closeInventory();
            return;
        }

        List<PointsOrder> orders = this.orderManager.getOrdersByOwner(this.player.getUniqueId());
        int pages = Math.max(1, (orders.size() + ITEMS_PER_PAGE - 1) / ITEMS_PER_PAGE);
        this.page = Math.max(1, Math.min(this.page, pages));

        this.createInventory(54, this.localeManager.getLocaleMessage("order-gui-my-title",
                StringPlaceholders.builder("page", this.page).add("pages", pages).build()));

        this.pageOrders = new ArrayList<>();
        int start = (this.page - 1) * ITEMS_PER_PAGE;
        for (int slot = 0; slot < ITEMS_PER_PAGE; slot++) {
            int index = start + slot;
            if (index >= orders.size())
                break;

            PointsOrder order = orders.get(index);
            this.pageOrders.add(order);
            this.inventory.setItem(slot, this.buildOrderItem(order));
        }

        if (this.pageOrders.isEmpty()) {
            this.inventory.setItem(22, this.item(Material.BOOK,
                    this.localeManager.getLocaleMessage("order-gui-my-empty"),
                    this.localeManager.getLocaleMessage("order-gui-empty-lore")));
        }

        if (this.page > 1)
            this.inventory.setItem(45, this.item(Material.ARROW, this.localeManager.getLocaleMessage("order-gui-prev")));

        this.inventory.setItem(49, this.item(Material.EMERALD, this.localeManager.getLocaleMessage("order-gui-create")));
        this.inventory.setItem(53, this.item(Material.CLOCK, this.localeManager.getLocaleMessage("order-gui-refresh")));
        if (this.page < pages)
            this.inventory.setItem(52, this.item(Material.ARROW, this.localeManager.getLocaleMessage("order-gui-next")));
        this.inventory.setItem(46, this.item(Material.ARROW, this.localeManager.getLocaleMessage("order-gui-back")));
        this.present("page_2", this.pageOrders.size(),
                java.util.Collections.singletonMap("ppo_page", this.page + " / " + pages),
                -1, 45, 46, 49, 52, 53);
    }

    private ItemStack buildOrderItem(PointsOrder order) {
        Material material;
        switch (order.getStatus()) {
            case FILLED:
                material = Material.EMERALD_BLOCK;
                break;
            case CANCELLED:
                material = Material.REDSTONE_BLOCK;
                break;
            case EXPIRED:
                material = Material.COAL_BLOCK;
                break;
            case ACTIVE:
            default:
                material = order.getType().isBuyPoints() ? Material.EMERALD : Material.GOLD_INGOT;
                break;
        }

        String name = this.localeManager.getLocaleMessage("order-item-name", StringPlaceholders.of("id", order.getId()));

        List<String> lore = new ArrayList<>();
        lore.add(this.localeManager.getLocaleMessage("order-item-lore-status", StringPlaceholders.of("status", this.orderManager.getStatusName(order.getStatus()))));

        if (order.getType().isBuyPoints()) {
            lore.add(this.localeManager.getLocaleMessage("order-item-lore-selling-money", StringPlaceholders.of("money", this.orderManager.formatMoney(order.getMoney()))));
            lore.add(this.localeManager.getLocaleMessage("order-item-lore-price-points", StringPlaceholders.of("points", this.orderManager.formatPoints(order.getOriginalPoints()))));
        } else {
            lore.add(this.localeManager.getLocaleMessage("order-item-lore-selling-points", StringPlaceholders.of("points", this.orderManager.formatPoints(order.getOriginalPoints()))));
            lore.add(this.localeManager.getLocaleMessage("order-item-lore-price-money", StringPlaceholders.of("money", this.orderManager.formatMoney(order.getMoney()))));
        }

        lore.add(this.localeManager.getLocaleMessage("order-item-lore-rate", StringPlaceholders.of("rate", this.orderManager.formatMoney(order.getPricePerPoint()))));
        lore.add(this.localeManager.getLocaleMessage("order-item-lore-listed", StringPlaceholders.of("time", this.orderManager.formatTimeAgo(order.getCreatedAt()))));
        lore.add(this.localeManager.getLocaleMessage("order-item-lore-remaining", StringPlaceholders.of("amount", this.orderManager.formatPoints(order.getRemainingPoints()))));

        if (order.getStatus() == OrderStatus.ACTIVE) {
            lore.add(this.localeManager.getLocaleMessage("order-item-lore-expires", StringPlaceholders.of("time", this.orderManager.formatDuration(order.getExpiresAt() - System.currentTimeMillis()))));
            lore.add("");
            lore.add(this.localeManager.getLocaleMessage("order-item-lore-cancel"));
        }

        return this.item(material, name, lore);
    }

    @Override
    public void handleSlot(int slot) {

        if (slot >= 0 && slot < ITEMS_PER_PAGE) {
            if (slot >= this.pageOrders.size())
                return;

            PointsOrder order = this.pageOrders.get(slot);
            if (order.getStatus() == OrderStatus.ACTIVE && order.hasRemaining())
                this.orderManager.openCancel(this.player, order.getId());
            return;
        }

        if (slot == 45) {
            this.page--;
            this.open();
            return;
        }

        if (slot == 49) {
            this.orderManager.openCreate(this.player);
            return;
        }

        if (slot == 46) {
            this.orderManager.openBrowse(this.player);
            return;
        }

        if (slot == 52)
            this.page++;
        if (slot == 52 || slot == 53)
            this.open();
    }

}
