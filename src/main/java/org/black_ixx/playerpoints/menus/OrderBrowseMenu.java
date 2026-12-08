package org.black_ixx.playerpoints.menus;

import dev.rosewood.rosegarden.utils.StringPlaceholders;
import java.util.ArrayList;
import java.util.List;
import org.black_ixx.playerpoints.manager.OrderManager;
import org.black_ixx.playerpoints.models.OrderSort;
import org.black_ixx.playerpoints.models.OrderType;
import org.black_ixx.playerpoints.models.PointsOrder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public class OrderBrowseMenu extends BaseOrderMenu {

    private static final int ITEMS_PER_PAGE = 45;

    private int page;
    private OrderType filter;
    private OrderSort sort;
    private List<PointsOrder> pageOrders;

    public OrderBrowseMenu(OrderManager orderManager, Player player) {
        this(orderManager, player, 1, null, OrderSort.NEWEST);
    }

    public OrderBrowseMenu(OrderManager orderManager, Player player, int page, OrderType filter, OrderSort sort) {
        super(orderManager, player);
        this.page = page;
        this.filter = filter;
        this.sort = sort;
    }

    @Override
    public void open() {
        if (!this.orderManager.isAvailable()) {
            this.localeManager.sendMessage(this.player, this.orderManager.getUnavailableMessageKey());
            this.player.closeInventory();
            return;
        }

        List<PointsOrder> orders = this.orderManager.getActiveOrders(this.filter, this.sort);
        int pages = Math.max(1, (orders.size() + ITEMS_PER_PAGE - 1) / ITEMS_PER_PAGE);
        this.page = Math.max(1, Math.min(this.page, pages));

        this.createInventory(54, this.localeManager.getLocaleMessage("order-gui-browse-title",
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
                    this.localeManager.getLocaleMessage("order-gui-empty"),
                    this.localeManager.getLocaleMessage("order-gui-empty-lore")));
        }

        if (this.page > 1)
            this.inventory.setItem(45, this.item(Material.ARROW, this.localeManager.getLocaleMessage("order-gui-prev")));

        this.inventory.setItem(48, this.item(Material.HOPPER,
                this.localeManager.getLocaleMessage("order-gui-sort"),
                this.getSortLore()));

        this.inventory.setItem(49, this.item(Material.BOOK,
                this.localeManager.getLocaleMessage("order-gui-info"),
                this.localeManager.getLocaleMessage("order-gui-info-economy", StringPlaceholders.of("provider", this.orderManager.getEconomyProviderName())),
                this.localeManager.getLocaleMessage("order-gui-info-limits", StringPlaceholders.builder("min", this.orderManager.formatPoints(this.orderManager.getMinimumPoints()))
                        .add("max", this.orderManager.formatPoints(this.orderManager.getMaximumPoints()))
                        .add("minprice", this.orderManager.formatMoney(this.orderManager.getMinimumPrice()))
                        .add("maxprice", this.orderManager.formatMoney(this.orderManager.getMaximumPrice()))
                        .build())));

        this.inventory.setItem(50, this.item(Material.HOPPER,
                this.localeManager.getLocaleMessage("order-gui-filter", StringPlaceholders.of("filter", this.getFilterName())),
                this.localeManager.getLocaleMessage("order-gui-filter-lore")));

        this.inventory.setItem(51, this.item(Material.CHEST, this.localeManager.getLocaleMessage("order-gui-my-orders")));
        this.inventory.setItem(52, this.item(Material.EMERALD, this.localeManager.getLocaleMessage("order-gui-create")));

        if (this.page < pages)
            this.inventory.setItem(53, this.item(Material.ARROW, this.localeManager.getLocaleMessage("order-gui-next")));

        this.present("main", this.pageOrders.size(),
                java.util.Collections.singletonMap("ppo_page", this.page + " / " + pages),
                49, 45, 48, 50, 51, 52, 53);
    }

    private List<String> getSortLore() {
        List<String> lore = new ArrayList<>();
        lore.add(this.localeManager.getLocaleMessage(this.sort == OrderSort.NEWEST ? "order-gui-sort-newest-selected" : "order-gui-sort-newest"));
        lore.add(this.localeManager.getLocaleMessage(this.sort == OrderSort.OLDEST ? "order-gui-sort-oldest-selected" : "order-gui-sort-oldest"));
        lore.add("");
        lore.add(this.localeManager.getLocaleMessage("order-gui-sort-lore"));
        return lore;
    }

    private String getFilterName() {
        if (this.filter == null)
            return this.localeManager.getLocaleMessage("order-gui-filter-all");
        if (this.filter.isBuyPoints())
            return this.localeManager.getLocaleMessage("order-gui-filter-buy");
        return this.localeManager.getLocaleMessage("order-gui-filter-sell");
    }

    private ItemStack buildOrderItem(PointsOrder order) {
        boolean sellsMoney = order.getType().isBuyPoints();
        Material material = sellsMoney ? Material.GOLD_INGOT : Material.DIAMOND;

        String name = this.localeManager.getLocaleMessage("order-item-name", StringPlaceholders.of("id", order.getId()));

        List<String> lore = new ArrayList<>();
        lore.add(this.localeManager.getLocaleMessage("order-item-lore-owner", StringPlaceholders.of("player", order.getOwnerName())));

        if (sellsMoney) {
            lore.add(this.localeManager.getLocaleMessage("order-item-lore-selling-money", StringPlaceholders.of("money", this.orderManager.formatMoney(order.getMoney()))));
            lore.add(this.localeManager.getLocaleMessage("order-item-lore-price-points", StringPlaceholders.of("points", this.orderManager.formatPoints(order.getOriginalPoints()))));
        } else {
            lore.add(this.localeManager.getLocaleMessage("order-item-lore-selling-points", StringPlaceholders.of("points", this.orderManager.formatPoints(order.getOriginalPoints()))));
            lore.add(this.localeManager.getLocaleMessage("order-item-lore-price-money", StringPlaceholders.of("money", this.orderManager.formatMoney(order.getMoney()))));
        }

        lore.add(this.localeManager.getLocaleMessage("order-item-lore-rate", StringPlaceholders.of("rate", this.orderManager.formatMoney(order.getPricePerPoint()))));
        lore.add(this.localeManager.getLocaleMessage("order-item-lore-listed", StringPlaceholders.of("time", this.orderManager.formatTimeAgo(order.getCreatedAt()))));

        if (order.getRemainingPoints() != order.getOriginalPoints()) {
            lore.add(this.localeManager.getLocaleMessage("order-item-lore-remaining", StringPlaceholders.of("amount", this.orderManager.formatPoints(order.getRemainingPoints()))));
            lore.add(this.localeManager.getLocaleMessage("order-item-lore-remaining-money", StringPlaceholders.of("money", this.orderManager.formatMoney(order.getRemainingMoney()))));
        }

        lore.add("");
        lore.add(this.localeManager.getLocaleMessage(order.getOwnerId().equals(this.player.getUniqueId())
                ? "order-item-lore-cancel" : "order-item-lore-details"));

        return this.item(material, name, lore);
    }

    @Override
    public void handleSlot(int slot) {

        if (slot >= 0 && slot < ITEMS_PER_PAGE) {
            if (slot >= this.pageOrders.size())
                return;

            PointsOrder order = this.pageOrders.get(slot);
            if (order.getOwnerId().equals(this.player.getUniqueId())) {
                this.orderManager.openCancel(this.player, order.getId());
            } else {
                this.orderManager.openFulfill(this.player, order.getId());
            }
            return;
        }

        if (slot == 45) {
            this.page--;
            this.open();
            return;
        }

        if (slot == 48) {
            this.sort = this.sort == OrderSort.NEWEST ? OrderSort.OLDEST : OrderSort.NEWEST;
            this.page = 1;
            this.open();
            return;
        }

        if (slot == 50) {
            if (this.filter == null) {
                this.filter = OrderType.BUY_POINTS;
            } else if (this.filter == OrderType.BUY_POINTS) {
                this.filter = OrderType.SELL_POINTS;
            } else {
                this.filter = null;
            }
            this.page = 1;
            this.open();
            return;
        }

        if (slot == 51) {
            this.orderManager.openMyOrders(this.player);
            return;
        }

        if (slot == 52) {
            this.orderManager.openCreate(this.player);
            return;
        }

        if (slot == 53) {
            this.page++;
            this.open();
        }
    }

}
