package org.black_ixx.playerpoints.menus;

import dev.rosewood.rosegarden.utils.StringPlaceholders;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.black_ixx.playerpoints.manager.OrderManager;
import org.black_ixx.playerpoints.models.PointsOrder;
import org.bukkit.Material;
import org.bukkit.entity.Player;

public class OrderFulfillMenu extends BaseOrderMenu {

    private final long orderId;
    private final Map<Integer, Integer> amountOptions;
    private int selectedAmount;

    public OrderFulfillMenu(OrderManager orderManager, Player player, long orderId) {
        super(orderManager, player);
        this.orderId = orderId;
        this.amountOptions = new LinkedHashMap<>();
        this.selectedAmount = 1;
    }

    @Override
    public void open() {
        if (!this.orderManager.isAvailable()) {
            this.localeManager.sendMessage(this.player, this.orderManager.getUnavailableMessageKey());
            this.player.closeInventory();
            return;
        }

        PointsOrder order = this.orderManager.getOrder(this.orderId);
        if (order == null || order.getStatus() != org.black_ixx.playerpoints.models.OrderStatus.ACTIVE
                || !order.hasRemaining() || order.getExpiresAt() <= System.currentTimeMillis()) {
            this.localeManager.sendMessage(this.player, "order-fill-gone");
            this.orderManager.openBrowse(this.player);
            return;
        }

        if (order.getOwnerId().equals(this.player.getUniqueId())) {
            this.localeManager.sendMessage(this.player, "order-fill-own");
            this.orderManager.openBrowse(this.player);
            return;
        }

        if (this.selectedAmount < 1 || this.selectedAmount > order.getRemainingPoints())
            this.selectedAmount = 1;

        this.createInventory(27, this.localeManager.getLocaleMessage("order-gui-fulfill-title", StringPlaceholders.of("id", order.getId())));

        boolean sellsMoney = order.getType().isBuyPoints();
        List<String> infoLore = new ArrayList<>();
        infoLore.add(this.localeManager.getLocaleMessage("order-item-lore-owner", StringPlaceholders.of("player", order.getOwnerName())));

        if (sellsMoney) {
            infoLore.add(this.localeManager.getLocaleMessage("order-item-lore-selling-money", StringPlaceholders.of("money", this.orderManager.formatMoney(order.getMoney()))));
            infoLore.add(this.localeManager.getLocaleMessage("order-item-lore-price-points", StringPlaceholders.of("points", this.orderManager.formatPoints(order.getOriginalPoints()))));
        } else {
            infoLore.add(this.localeManager.getLocaleMessage("order-item-lore-selling-points", StringPlaceholders.of("points", this.orderManager.formatPoints(order.getOriginalPoints()))));
            infoLore.add(this.localeManager.getLocaleMessage("order-item-lore-price-money", StringPlaceholders.of("money", this.orderManager.formatMoney(order.getMoney()))));
        }

        infoLore.add(this.localeManager.getLocaleMessage("order-item-lore-rate", StringPlaceholders.of("rate", this.orderManager.formatMoney(order.getPricePerPoint()))));
        infoLore.add(this.localeManager.getLocaleMessage("order-item-lore-listed", StringPlaceholders.of("time", this.orderManager.formatTimeAgo(order.getCreatedAt()))));
        infoLore.add(this.localeManager.getLocaleMessage("order-item-lore-remaining", StringPlaceholders.of("amount", this.orderManager.formatPoints(order.getRemainingPoints()))));
        infoLore.add(this.localeManager.getLocaleMessage("order-gui-your-balance", StringPlaceholders.builder("points", this.orderManager.formatPoints(this.orderManager.getPoints(this.player)))
                .add("money", this.orderManager.formatMoney(this.orderManager.getMoney(this.player)))
                .build()));

        this.inventory.setItem(4, this.item(sellsMoney ? Material.GOLD_INGOT : Material.DIAMOND,
                this.localeManager.getLocaleMessage("order-item-name", StringPlaceholders.of("id", order.getId())), infoLore));

        this.amountOptions.clear();
        Set<Integer> options = new LinkedHashSet<>();
        options.add(1);
        options.add(10);
        options.add(100);
        options.add(1000);
        options.add(order.getRemainingPoints());

        Map<String, String> values = new LinkedHashMap<>();
        int slot = 10;
        for (Integer amount : options) {
            if (amount == null || amount <= 0 || amount > order.getRemainingPoints())
                continue;
            if (slot > 14)
                break;

            this.amountOptions.put(slot, amount);
            boolean selected = amount == this.selectedAmount;
            boolean max = amount == order.getRemainingPoints();
            String amountText = this.orderManager.formatPoints(amount);
            values.put("ppo_amount_" + slot, max ? "Max" : amountText);
            String name = max
                    ? this.localeManager.getLocaleMessage("order-gui-amount-max", StringPlaceholders.of("amount", amountText))
                    : this.localeManager.getLocaleMessage("order-gui-amount", StringPlaceholders.of("amount", amountText));

            double money = this.orderManager.calculateMoneyForFill(order, amount);
            List<String> lore = new ArrayList<>();
            lore.add(this.localeManager.getLocaleMessage("order-gui-transaction", StringPlaceholders.builder("points", amountText)
                    .add("money", this.orderManager.formatMoney(money))
                    .build()));
            lore.add(selected ? this.localeManager.getLocaleMessage("order-gui-selected") : this.localeManager.getLocaleMessage("order-gui-click-select"));
            this.inventory.setItem(slot, this.item(selected ? Material.EMERALD : Material.PAPER, name, lore));
            slot++;
        }

        double selectedMoney = this.orderManager.calculateMoneyForFill(order, this.selectedAmount);
        this.inventory.setItem(16, this.item(Material.EMERALD,
                this.localeManager.getLocaleMessage("order-gui-confirm"),
                this.localeManager.getLocaleMessage("order-gui-confirm-lore"),
                this.localeManager.getLocaleMessage(sellsMoney ? "order-gui-you-give" : "order-gui-you-pay",
                        StringPlaceholders.builder("points", this.orderManager.formatPoints(this.selectedAmount))
                                .add("money", this.orderManager.formatMoney(selectedMoney))
                                .build())));

        this.inventory.setItem(22, this.item(Material.ARROW, this.localeManager.getLocaleMessage("order-gui-back")));
        values.put("ppo_trade", sellsMoney ? "Sell Points" : "Buy Points");
        values.put("ppo_trade_points", this.orderManager.formatPoints(this.selectedAmount));
        values.put("ppo_trade_money", this.orderManager.formatMoney(selectedMoney));
        values.put("ppo_trade_side", sellsMoney ? "SELL" : "BUY");
        this.present("page_4", 0, values, 4, 10, 11, 12, 13, 14, 16, 22);
    }

    @Override
    public void handleSlot(int slot) {

        if (this.amountOptions.containsKey(slot)) {
            this.selectedAmount = this.amountOptions.get(slot);
            this.open();
            return;
        }

        if (slot == 22) {
            this.orderManager.openBrowse(this.player);
            return;
        }

        if (slot == 16) {
            OrderManager.FillOutcome outcome = this.orderManager.fillOrder(this.player, this.orderId, this.selectedAmount);
            this.orderManager.sendFillOutcome(this.player, outcome);
            if (outcome.result == OrderManager.FillResult.SUCCESS) {
                this.player.closeInventory();
                this.orderManager.openBrowse(this.player);
            } else {
                this.open();
            }
        }
    }

}
