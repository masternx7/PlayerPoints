package org.black_ixx.playerpoints.manager;

import dev.rosewood.rosegarden.RosePlugin;
import dev.rosewood.rosegarden.manager.Manager;
import dev.rosewood.rosegarden.scheduler.task.ScheduledTask;
import dev.rosewood.rosegarden.utils.StringPlaceholders;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.black_ixx.playerpoints.PlayerPoints;
import org.black_ixx.playerpoints.PlayerPointsAPI;
import org.black_ixx.playerpoints.config.SettingKey;
import org.black_ixx.playerpoints.dialogs.OrderDialogBridge;
import org.black_ixx.playerpoints.economy.OrderEconomy;
import org.black_ixx.playerpoints.economy.VaultOrderEconomy;
import org.black_ixx.playerpoints.listeners.OrderChatListener;
import org.black_ixx.playerpoints.listeners.OrderMenuListener;
import org.black_ixx.playerpoints.menus.BaseOrderMenu;
import org.black_ixx.playerpoints.menus.OrderBrowseMenu;
import org.black_ixx.playerpoints.menus.OrderCancelMenu;
import org.black_ixx.playerpoints.menus.OrderCreateMenu;
import org.black_ixx.playerpoints.menus.OrderFulfillMenu;
import org.black_ixx.playerpoints.menus.OrderMyOrdersMenu;
import org.black_ixx.playerpoints.models.OrderSort;
import org.black_ixx.playerpoints.models.OrderStatus;
import org.black_ixx.playerpoints.models.OrderType;
import org.black_ixx.playerpoints.models.PointsOrder;
import org.black_ixx.playerpoints.util.PointsUtils;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

public class OrderManager extends Manager {

    private final PlayerPoints playerPoints;
    private final DataManager dataManager;
    private final LocaleManager localeManager;
    private final PlayerPointsAPI api;

    private final Map<Long, PointsOrder> activeOrders;
    private final Map<Long, Object> orderLocks;
    private final Map<UUID, PendingOrderInput> pendingInputs;
    private final Set<Long> locallyRefundedOrders;

    private ScheduledTask checkTask;
    private OrderEconomy economy;
    private boolean enabled;
    private String unavailableMessageKey;

    public OrderManager(RosePlugin rosePlugin) {
        super(rosePlugin);

        this.playerPoints = (PlayerPoints) rosePlugin;
        this.dataManager = rosePlugin.getManager(DataManager.class);
        this.localeManager = rosePlugin.getManager(LocaleManager.class);
        this.api = this.playerPoints.getAPI();

        this.activeOrders = new ConcurrentHashMap<>();
        this.orderLocks = new ConcurrentHashMap<>();
        this.pendingInputs = new ConcurrentHashMap<>();
        this.locallyRefundedOrders = Collections.newSetFromMap(new ConcurrentHashMap<Long, Boolean>());
        this.unavailableMessageKey = "order-disabled";

        Bukkit.getPluginManager().registerEvents(new OrderMenuListener(this), rosePlugin);
        Bukkit.getPluginManager().registerEvents(new OrderChatListener(this), rosePlugin);
    }

    @Override
    public void reload() {
        this.stopTask();
        this.closeOpenMenus();
        this.activeOrders.clear();
        this.orderLocks.clear();
        this.pendingInputs.clear();
        this.locallyRefundedOrders.clear();
        this.economy = null;
        this.enabled = false;
        this.unavailableMessageKey = "order-disabled";

        if (!SettingKey.ORDERS_ENABLED.get())
            return;

        try {
            this.economy = this.createEconomy();
        } catch (Exception e) {
            this.economy = null;
            this.playerPoints.getLogger().warning("Could not hook into Vault for the points order system: " + e.getMessage());
            e.printStackTrace();
        }

        if (this.economy == null || !this.economy.isAvailable()) {
            this.economy = null;
            this.unavailableMessageKey = "order-no-economy";
            this.playerPoints.getLogger().warning("The points order system is enabled, but no external Vault economy was found. Orders will stay disabled.");
            this.playerPoints.getLogger().warning("Install Vault and an economy provider, or set orders-enabled to false in config.yml.");
            return;
        }

        try {
            this.loadActiveOrders();
        } catch (Exception e) {
            this.playerPoints.getLogger().severe("Could not load the points order system: " + e.getMessage());
            e.printStackTrace();
            this.economy = null;
            this.unavailableMessageKey = "order-disabled";
            return;
        }

        this.enabled = true;
        this.processExpiredOrders();
        this.processPendingRefunds();

        int interval = Math.max(5, SettingKey.ORDERS_CHECK_INTERVAL.get());
        this.checkTask = this.playerPoints.getScheduler().runTaskTimer(this::tick, interval * 20L, interval * 20L);
        this.playerPoints.getLogger().info("Points order system enabled using Vault economy provider " + this.economy.getProviderName() + ".");
    }

    @Override
    public void disable() {
        this.stopTask();
        this.closeOpenMenus();
        this.activeOrders.clear();
        this.orderLocks.clear();
        this.pendingInputs.clear();
        this.locallyRefundedOrders.clear();
        this.economy = null;
        this.enabled = false;
    }

    private void stopTask() {
        if (this.checkTask != null) {
            this.checkTask.cancel();
            this.checkTask = null;
        }
    }

    private void closeOpenMenus() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!(player.getOpenInventory().getTopInventory().getHolder() instanceof BaseOrderMenu))
                continue;

            if (this.rosePlugin.getScheduler().isEntityThread(player)) {
                player.closeInventory();
            } else {
                this.rosePlugin.getScheduler().runTaskAtEntity(player, player::closeInventory);
            }
        }
    }

    private OrderEconomy createEconomy() {
        if (!Bukkit.getPluginManager().isPluginEnabled("Vault"))
            return null;

        return VaultOrderEconomy.create(this.playerPoints, SettingKey.ORDERS_VAULT_PROVIDER.get());
    }

    private void tick() {
        if (!this.isAvailable())
            return;

        try {
            this.processExpiredOrders();
            this.processPendingRefunds();
        } catch (Exception e) {
            this.playerPoints.getLogger().severe("An error occurred while processing points orders: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public boolean isEnabled() {
        return this.enabled;
    }

    public boolean isAvailable() {
        return this.enabled && this.economy != null && this.economy.isAvailable();
    }

    public String getUnavailableMessageKey() {
        if (this.enabled && (this.economy == null || !this.economy.isAvailable()))
            return "order-no-economy";
        return this.unavailableMessageKey;
    }

    public String getEconomyProviderName() {
        return this.economy == null ? "NONE" : this.economy.getProviderName();
    }

    public LocaleManager getLocaleManager() {
        return this.localeManager;
    }

    public int getMinimumPoints() {
        return Math.max(1, SettingKey.ORDERS_MIN_POINTS.get());
    }

    public int getMaximumPoints() {
        return Math.max(this.getMinimumPoints(), SettingKey.ORDERS_MAX_POINTS.get());
    }

    public double getMinimumPrice() {
        return Math.max(0.01D, SettingKey.ORDERS_MIN_PRICE.get());
    }

    public double getMaximumPrice() {
        return Math.max(this.getMinimumPrice(), SettingKey.ORDERS_MAX_PRICE.get());
    }

    public int getMaximumActiveOrders() {
        return Math.max(1, SettingKey.ORDERS_MAX_ACTIVE.get());
    }

    public int getActiveOrderCount(Player player) {
        return this.countActiveOrders(player.getUniqueId());
    }

    public String formatMoney(double amount) {
        if (this.economy != null)
            return this.economy.format(amount);

        return String.format(Locale.US, "%,.2f", amount);
    }

    public String formatPoints(int amount) {
        return PointsUtils.formatPoints(amount);
    }

    public int getPoints(Player player) {
        return this.api.look(player.getUniqueId());
    }

    public double getMoney(Player player) {
        return this.economy == null ? 0D : this.economy.getBalance(player);
    }

    public String formatDuration(long millis) {
        long seconds = Math.max(0L, (millis + 999L) / 1000L);
        long days = seconds / 86400L;
        long hours = (seconds % 86400L) / 3600L;
        long minutes = (seconds % 3600L) / 60L;
        long remainingSeconds = seconds % 60L;

        if (days > 0)
            return this.timeUnit("order-time-days", days) + " " + this.timeUnit("order-time-hours", hours);
        if (hours > 0)
            return this.timeUnit("order-time-hours", hours) + " " + this.timeUnit("order-time-minutes", minutes);
        if (minutes > 0)
            return this.timeUnit("order-time-minutes", minutes) + " " + this.timeUnit("order-time-seconds", remainingSeconds);
        return this.timeUnit("order-time-seconds", remainingSeconds);
    }

    public String formatTimeAgo(long timestamp) {
        return this.localeManager.getLocaleMessage("order-time-ago",
                StringPlaceholders.of("time", this.formatDuration(System.currentTimeMillis() - timestamp)));
    }

    private String timeUnit(String key, long value) {
        return this.localeManager.getLocaleMessage(key, StringPlaceholders.of("amount", value)).trim();
    }

    public String getTypeName(OrderType type) {
        return this.localeManager.getLocaleMessage(type.isBuyPoints() ? "order-type-buy" : "order-type-sell");
    }

    public String getStatusName(OrderStatus status) {
        switch (status) {
            case FILLED:
                return this.localeManager.getLocaleMessage("order-status-filled");
            case CANCELLED:
                return this.localeManager.getLocaleMessage("order-status-cancelled");
            case EXPIRED:
                return this.localeManager.getLocaleMessage("order-status-expired");
            case ACTIVE:
            default:
                return this.localeManager.getLocaleMessage("order-status-active");
        }
    }

    public double roundMoney(double amount) {
        if (Double.isNaN(amount) || Double.isInfinite(amount))
            return amount;

        int digits = this.economy == null ? 2 : this.economy.fractionalDigits();
        return BigDecimal.valueOf(amount).setScale(digits, RoundingMode.HALF_UP).doubleValue();
    }

    public double calculateMoneyForFill(PointsOrder order, int amount) {
        if (order.getRemainingPoints() <= 0 || amount <= 0)
            return 0D;
        if (amount >= order.getRemainingPoints())
            return order.getRemainingMoney();

        return this.roundMoney(order.getRemainingMoney() * amount / order.getRemainingPoints());
    }

    // region GUI openers

    public void openBrowse(Player player) {
        this.refreshActiveOrders();
        new OrderBrowseMenu(this, player).open();
    }

    public void openMyOrders(Player player) {
        new OrderMyOrdersMenu(this, player).open();
    }

    public void openCreate(Player player) {
        new OrderCreateMenu(this, player).open();
    }

    public void openFulfill(Player player, long orderId) {
        new OrderFulfillMenu(this, player, orderId).open();
    }

    public void openCancel(Player player, long orderId) {
        new OrderCancelMenu(this, player, orderId).open();
    }

    // endregion

    // region Input

    public void startCreateInput(Player player, OrderType type) {
        org.black_ixx.playerpoints.dialogs.PointsOrderStudio studio = PlayerPoints.getInstance().getOrderStudio();
        if (studio != null)
            studio.close(player);
        player.closeInventory();
        this.clearPendingInput(player.getUniqueId());

        if (OrderDialogBridge.openCreate(player, type, this))
            return;

        this.startChatCreateInput(player, type);
    }

    private void startChatCreateInput(Player player, OrderType type) {
        this.pendingInputs.put(player.getUniqueId(), new PendingOrderInput(type));
        if (type.isBuyPoints()) {
            this.localeManager.sendMessage(player, "order-input-money-buy");
        } else {
            this.sendPointsPrompt(player, "order-input-points-sell");
        }
    }

    public boolean hasPendingInput(UUID playerId) {
        return this.pendingInputs.containsKey(playerId);
    }

    public void clearPendingInput(UUID playerId) {
        this.pendingInputs.remove(playerId);
    }

    public void handleChatInput(Player player, String message) {
        if (!player.isOnline())
            return;

        PendingOrderInput input = this.pendingInputs.get(player.getUniqueId());
        if (input == null)
            return;

        if (message.trim().equalsIgnoreCase("cancel")) {
            this.pendingInputs.remove(player.getUniqueId());
            this.localeManager.sendMessage(player, "order-input-cancelled");
            return;
        }

        if (!input.firstValueSet) {
            if (input.type.isBuyPoints()) {
                Double money = this.parseDecimalNumber(message);
                if (!this.isValidMoney(money)) {
                    this.localeManager.sendMessage(player, "order-input-invalid-money");
                    return;
                }
                input.money = this.roundMoney(money);
            } else {
                Integer points = this.parseWholeNumber(message);
                if (!this.isValidPoints(points)) {
                    this.sendPointsPrompt(player, "order-input-invalid-points");
                    return;
                }
                input.points = points;
            }

            input.firstValueSet = true;
            if (input.type.isBuyPoints()) {
                this.sendPointsPrompt(player, "order-input-points-buy");
            } else {
                this.localeManager.sendMessage(player, "order-input-money-sell");
            }
            return;
        }

        if (input.type.isBuyPoints()) {
            Integer points = this.parseWholeNumber(message);
            if (!this.isValidPoints(points)) {
                this.sendPointsPrompt(player, "order-input-invalid-points");
                return;
            }
            input.points = points;
        } else {
            Double money = this.parseDecimalNumber(message);
            if (!this.isValidMoney(money)) {
                this.localeManager.sendMessage(player, "order-input-invalid-money");
                return;
            }
            input.money = this.roundMoney(money);
        }

        this.pendingInputs.remove(player.getUniqueId());
        CreateOutcome outcome = this.createOrder(player, input.type, input.points, input.money);
        this.sendCreateOutcome(player, outcome);
        if (outcome.result == CreateResult.SUCCESS)
            this.openMyOrders(player);
    }

    private void sendPointsPrompt(Player player, String messageKey) {
        this.localeManager.sendMessage(player, messageKey, StringPlaceholders.builder("min", this.formatPoints(this.getMinimumPoints()))
                .add("max", this.formatPoints(this.getMaximumPoints()))
                .build());
    }

    private boolean isValidPoints(Integer points) {
        return points != null && points >= this.getMinimumPoints() && points <= this.getMaximumPoints();
    }

    private boolean isValidMoney(Double money) {
        return money != null && !Double.isNaN(money) && !Double.isInfinite(money) && money > 0D;
    }

    public Integer parseWholeNumber(String input) {
        Double value = this.parseDecimalNumber(input);
        if (value == null || value <= 0D || value > Integer.MAX_VALUE)
            return null;
        if (value != Math.floor(value))
            return null;
        return value.intValue();
    }

    public Double parseDecimalNumber(String input) {
        if (input == null)
            return null;

        String value = input.trim().toLowerCase(Locale.ROOT).replace(",", "");
        if (value.isEmpty())
            return null;

        double multiplier = 1D;
        if (value.endsWith("k")) {
            multiplier = 1000D;
            value = value.substring(0, value.length() - 1).trim();
        } else if (value.endsWith("m")) {
            multiplier = 1000000D;
            value = value.substring(0, value.length() - 1).trim();
        } else if (value.endsWith("b")) {
            multiplier = 1000000000D;
            value = value.substring(0, value.length() - 1).trim();
        }

        try {
            double result = Double.parseDouble(value) * multiplier;
            if (Double.isNaN(result) || Double.isInfinite(result) || result <= 0D)
                return null;
            return result;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // endregion

    // region Orders

    public CreateOutcome createOrder(Player player, OrderType type, int points, double money) {
        if (!this.isAvailable())
            return new CreateOutcome(this.isEnabled() ? CreateResult.NO_ECONOMY : CreateResult.DISABLED, null);

        if (points < this.getMinimumPoints() || points > this.getMaximumPoints())
            return new CreateOutcome(CreateResult.INVALID_POINTS, null);

        if (!this.isValidMoney(money))
            return new CreateOutcome(CreateResult.INVALID_MONEY, null);

        double totalMoney = this.roundMoney(money);
        if (Double.isNaN(totalMoney) || Double.isInfinite(totalMoney) || totalMoney <= 0D)
            return new CreateOutcome(CreateResult.INVALID_MONEY, null);

        double pricePerPoint = totalMoney / points;
        if (Double.isNaN(pricePerPoint) || Double.isInfinite(pricePerPoint)
                || pricePerPoint < this.getMinimumPrice() || pricePerPoint > this.getMaximumPrice())
            return new CreateOutcome(CreateResult.INVALID_RATE, null);

        if (this.countActiveOrders(player.getUniqueId()) >= this.getMaximumActiveOrders())
            return new CreateOutcome(CreateResult.MAX_ACTIVE, null);

        long now = System.currentTimeMillis();
        long expiresAt = now + Math.max(1, SettingKey.ORDERS_EXPIRE_HOURS.get()) * 3600000L;
        PointsOrder draft = new PointsOrder(0L, player.getUniqueId(), player.getName(), type, points, points,
                totalMoney, pricePerPoint, totalMoney, now, expiresAt, OrderStatus.ACTIVE, false);

        if (type.isBuyPoints()) {
            if (!this.economy.has(player, totalMoney))
                return new CreateOutcome(CreateResult.NOT_ENOUGH_MONEY, null);
            if (!this.economy.withdraw(player, totalMoney))
                return new CreateOutcome(CreateResult.ECONOMY_ERROR, null);
        } else {
            if (!this.api.take(player.getUniqueId(), points))
                return new CreateOutcome(CreateResult.NOT_ENOUGH_POINTS, null);
        }

        long id = this.insertOrder(draft);
        if (id <= 0L) {
            if (type.isBuyPoints()) {
                this.economy.deposit(player, totalMoney);
            } else {
                this.api.give(player.getUniqueId(), points);
            }
            return new CreateOutcome(CreateResult.DATABASE_ERROR, null);
        }

        PointsOrder order = draft.withId(id);
        this.activeOrders.put(id, order);
        return new CreateOutcome(CreateResult.SUCCESS, order);
    }

    public FillOutcome fillOrder(Player player, long orderId, int requestedAmount) {
        if (!this.isAvailable())
            return new FillOutcome(this.isEnabled() ? FillResult.NO_ECONOMY : FillResult.DISABLED, null, 0, 0D);

        if (requestedAmount <= 0)
            return new FillOutcome(FillResult.INVALID_AMOUNT, null, 0, 0D);

        PointsOrder cached = this.activeOrders.get(orderId);
        if (cached == null)
            return new FillOutcome(FillResult.NOT_FOUND, null, 0, 0D);
        if (cached.getOwnerId().equals(player.getUniqueId()))
            return new FillOutcome(FillResult.OWN_ORDER, null, 0, 0D);
        if (cached.isExpired())
            return new FillOutcome(FillResult.NOT_FOUND, null, 0, 0D);

        Object lock = this.orderLocks.computeIfAbsent(orderId, key -> new Object());
        synchronized (lock) {
            PointsOrder order = this.activeOrders.get(orderId);
            if (order == null || !order.hasRemaining() || order.isExpired())
                return new FillOutcome(FillResult.NOT_FOUND, null, 0, 0D);
            if (order.getOwnerId().equals(player.getUniqueId()))
                return new FillOutcome(FillResult.OWN_ORDER, null, 0, 0D);

            int amount = Math.min(requestedAmount, order.getRemainingPoints());
            if (amount <= 0)
                return new FillOutcome(FillResult.NOT_FOUND, null, 0, 0D);

            double preliminaryMoney = this.calculateMoneyForFill(order, amount);
            if (order.getType().isBuyPoints()) {
                if (this.api.look(player.getUniqueId()) < amount)
                    return new FillOutcome(FillResult.NOT_ENOUGH_POINTS, null, 0, 0D);
            } else if (!this.economy.has(player, preliminaryMoney)) {
                return new FillOutcome(FillResult.NOT_ENOUGH_MONEY, null, 0, 0D);
            }

            FillClaim claim = this.claimFill(orderId, amount);
            if (claim == null)
                return new FillOutcome(FillResult.NOT_FOUND, null, 0, 0D);

            FillOutcome outcome;
            if (claim.before.getType().isBuyPoints()) {
                outcome = this.completeBuyOrderFill(player, claim);
            } else {
                outcome = this.completeSellOrderFill(player, claim);
            }

            if (outcome.result == FillResult.SUCCESS) {
                this.applyClaimToCache(claim.after);
                this.notifyOwnerOfFill(claim.before, player, claim.amount, claim.money);
            }

            return outcome;
        }
    }

    private FillOutcome completeBuyOrderFill(Player player, FillClaim claim) {
        if (!this.api.take(player.getUniqueId(), claim.amount)) {
            this.restoreClaim(claim);
            return new FillOutcome(FillResult.NOT_ENOUGH_POINTS, claim.after, 0, 0D);
        }

        if (!this.api.give(claim.before.getOwnerId(), claim.amount)) {
            this.api.give(player.getUniqueId(), claim.amount);
            this.restoreClaim(claim);
            return new FillOutcome(FillResult.DATABASE_ERROR, claim.after, 0, 0D);
        }

        if (!this.economy.deposit(player, claim.money)) {
            boolean reversed = this.api.take(claim.before.getOwnerId(), claim.amount);
            if (reversed) {
                this.api.give(player.getUniqueId(), claim.amount);
                this.restoreClaim(claim);
            } else {
                this.applyClaimToCache(claim.after);
                this.playerPoints.getLogger().severe("Failed to complete points order #" + claim.before.getId()
                        + ": the Vault payout to " + player.getName() + " failed and the points could not be reversed.");
            }
            return new FillOutcome(FillResult.ECONOMY_ERROR, claim.after, 0, 0D);
        }

        return new FillOutcome(FillResult.SUCCESS, claim.after, claim.amount, claim.money);
    }

    private FillOutcome completeSellOrderFill(Player player, FillClaim claim) {
        if (!this.economy.withdraw(player, claim.money)) {
            this.restoreClaim(claim);
            return new FillOutcome(FillResult.NOT_ENOUGH_MONEY, claim.after, 0, 0D);
        }

        if (!this.api.give(player.getUniqueId(), claim.amount)) {
            this.economy.deposit(player, claim.money);
            this.restoreClaim(claim);
            return new FillOutcome(FillResult.DATABASE_ERROR, claim.after, 0, 0D);
        }

        if (!this.economy.deposit(Bukkit.getOfflinePlayer(claim.before.getOwnerId()), claim.money)) {
            boolean reversed = this.api.take(player.getUniqueId(), claim.amount);
            if (reversed) {
                this.economy.deposit(player, claim.money);
                this.restoreClaim(claim);
            } else {
                this.applyClaimToCache(claim.after);
                this.playerPoints.getLogger().severe("Failed to complete points order #" + claim.before.getId()
                        + ": the Vault payout to the order owner failed and the points could not be reversed.");
            }
            return new FillOutcome(FillResult.ECONOMY_ERROR, claim.after, 0, 0D);
        }

        return new FillOutcome(FillResult.SUCCESS, claim.after, claim.amount, claim.money);
    }

    public CancelOutcome cancelOrder(Player player, long orderId) {
        if (!this.isAvailable())
            return new CancelOutcome(this.isEnabled() ? CancelResult.NO_ECONOMY : CancelResult.DISABLED, null, false);

        PointsOrder cached = this.activeOrders.get(orderId);
        if (cached == null)
            return new CancelOutcome(CancelResult.NOT_FOUND, null, false);
        if (!cached.getOwnerId().equals(player.getUniqueId()))
            return new CancelOutcome(CancelResult.NOT_OWNER, null, false);

        Object lock = this.orderLocks.computeIfAbsent(orderId, key -> new Object());
        synchronized (lock) {
            PointsOrder closed = this.closeOrder(orderId, OrderStatus.CANCELLED, player.getUniqueId());
            if (closed == null)
                return new CancelOutcome(CancelResult.NOT_FOUND, null, false);

            this.activeOrders.remove(orderId);
            boolean refunded = this.refundOrder(closed);
            if (refunded) {
                this.deleteRefundedCancellations(orderId);
                this.orderLocks.remove(orderId, lock);
            }
            return new CancelOutcome(refunded ? CancelResult.SUCCESS : CancelResult.REFUND_PENDING, closed, refunded);
        }
    }

    public PointsOrder getOrder(long orderId) {
        PointsOrder order = this.activeOrders.get(orderId);
        if (order == null) {
            order = this.getOrderFromDatabase(orderId);
            if (order != null && order.hasRemaining() && !order.isExpired())
                this.activeOrders.put(orderId, order);
        }

        if (order != null && (!order.hasRemaining() || order.isExpired()))
            return null;
        return order;
    }

    public List<PointsOrder> getActiveOrders(OrderType filter) {
        return this.getActiveOrders(filter, OrderSort.NEWEST);
    }

    public List<PointsOrder> getActiveOrders(OrderType filter, OrderSort sort) {
        List<PointsOrder> orders = new ArrayList<>();
        for (PointsOrder order : this.activeOrders.values()) {
            if (!order.isAvailable())
                continue;
            if (filter != null && order.getType() != filter)
                continue;
            orders.add(order);
        }

        if (sort == OrderSort.OLDEST) {
            orders.sort((first, second) -> Long.compare(first.getCreatedAt(), second.getCreatedAt()));
        } else {
            orders.sort((first, second) -> Long.compare(second.getCreatedAt(), first.getCreatedAt()));
        }
        return orders;
    }

    public List<PointsOrder> getOrdersByOwner(UUID ownerId) {
        List<PointsOrder> orders = new ArrayList<>();
        AtomicBoolean success = new AtomicBoolean(false);
        this.dataManager.getDatabaseConnector().connect(connection -> {
            String query = "SELECT * FROM " + this.getOrdersTable()
                    + " WHERE owner_uuid = ? AND status <> 'CANCELLED' ORDER BY created_at DESC LIMIT 100";
            try (PreparedStatement statement = connection.prepareStatement(query)) {
                statement.setString(1, ownerId.toString());
                ResultSet result = statement.executeQuery();
                while (result.next())
                    orders.add(this.readOrder(result));
            }
            success.set(true);
        });

        if (!success.get()) {
            orders.clear();
            for (PointsOrder order : this.activeOrders.values())
                if (order.getOwnerId().equals(ownerId))
                    orders.add(order);
        }

        return orders;
    }

    // endregion

    // region Database

    private String getOrdersTable() {
        return this.dataManager.getTablePrefix() + "orders";
    }

    public void refreshActiveOrders() {
        try {
            this.loadActiveOrders();
        } catch (Exception e) {
            this.playerPoints.getLogger().warning("Could not refresh the points order list: " + e.getMessage());
        }
    }

    private void loadActiveOrders() {
        List<PointsOrder> orders = new ArrayList<>();
        AtomicBoolean success = new AtomicBoolean(false);
        this.dataManager.getDatabaseConnector().connect(connection -> {
            String query = "SELECT * FROM " + this.getOrdersTable() + " WHERE status = 'ACTIVE'";
            try (Statement statement = connection.createStatement();
                 ResultSet result = statement.executeQuery(query)) {
                while (result.next())
                    orders.add(this.readOrder(result));
            }
            success.set(true);
        });

        if (!success.get())
            throw new IllegalStateException("Unable to read the points orders table");

        this.activeOrders.clear();
        for (PointsOrder order : orders)
            this.activeOrders.put(order.getId(), order);
    }

    private PointsOrder readOrder(ResultSet result) throws SQLException {
        try {
            return new PointsOrder(
                    result.getLong("id"),
                    UUID.fromString(result.getString("owner_uuid")),
                    result.getString("owner_name"),
                    OrderType.fromDatabase(result.getString("order_type")),
                    result.getInt("points"),
                    result.getInt("remaining_points"),
                    result.getDouble("money"),
                    result.getDouble("price_per_point"),
                    result.getDouble("escrow"),
                    result.getLong("created_at"),
                    result.getLong("expires_at"),
                    OrderStatus.fromDatabase(result.getString("status")),
                    result.getInt("refunded") != 0
            );
        } catch (IllegalArgumentException e) {
            throw new SQLException("Invalid UUID in points order table", e);
        }
    }

    private long insertOrder(PointsOrder order) {
        AtomicLong id = new AtomicLong(-1L);
        AtomicBoolean success = new AtomicBoolean(false);
        this.dataManager.getDatabaseConnector().connect(connection -> {
            String query = "INSERT INTO " + this.getOrdersTable() +
                    " (owner_uuid, owner_name, order_type, points, remaining_points, money, price_per_point, escrow, created_at, expires_at, status, refunded) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)";
            try (PreparedStatement statement = connection.prepareStatement(query, Statement.RETURN_GENERATED_KEYS)) {
                statement.setString(1, order.getOwnerId().toString());
                statement.setString(2, order.getOwnerName());
                statement.setString(3, order.getType().name());
                statement.setInt(4, order.getOriginalPoints());
                statement.setInt(5, order.getRemainingPoints());
                statement.setDouble(6, order.getMoney());
                statement.setDouble(7, order.getPricePerPoint());
                statement.setDouble(8, order.getRemainingMoney());
                statement.setLong(9, order.getCreatedAt());
                statement.setLong(10, order.getExpiresAt());
                statement.setString(11, order.getStatus().name());
                statement.executeUpdate();
                success.set(true);

                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (keys.next())
                        id.set(keys.getLong(1));
                } catch (SQLException ignored) {
                }

                if (id.get() <= 0L) {
                    String fallback = this.dataManager.getDatabaseConnector() instanceof dev.rosewood.rosegarden.database.SQLiteConnector
                            ? "SELECT last_insert_rowid()" : "SELECT LAST_INSERT_ID()";
                    try (Statement fallbackStatement = connection.createStatement();
                         ResultSet result = fallbackStatement.executeQuery(fallback)) {
                        if (result.next())
                            id.set(result.getLong(1));
                    } catch (SQLException ignored) {
                    }
                }
            }
        });

        return success.get() ? id.get() : -1L;
    }

    private PointsOrder getOrderFromDatabase(long orderId) {
        AtomicReference<PointsOrder> order = new AtomicReference<>();
        AtomicBoolean success = new AtomicBoolean(false);
        this.dataManager.getDatabaseConnector().connect(connection -> {
            String query = "SELECT * FROM " + this.getOrdersTable() + " WHERE id = ?";
            try (PreparedStatement statement = connection.prepareStatement(query)) {
                statement.setLong(1, orderId);
                ResultSet result = statement.executeQuery();
                if (result.next())
                    order.set(this.readOrder(result));
            }
            success.set(true);
        });

        return success.get() ? order.get() : null;
    }

    private int countActiveOrders(UUID ownerId) {
        AtomicInteger count = new AtomicInteger(-1);
        AtomicBoolean success = new AtomicBoolean(false);
        this.dataManager.getDatabaseConnector().connect(connection -> {
            String query = "SELECT COUNT(*) FROM " + this.getOrdersTable() + " WHERE owner_uuid = ? AND status = 'ACTIVE' AND expires_at > ?";
            try (PreparedStatement statement = connection.prepareStatement(query)) {
                statement.setString(1, ownerId.toString());
                statement.setLong(2, System.currentTimeMillis());
                ResultSet result = statement.executeQuery();
                if (result.next())
                    count.set(result.getInt(1));
            }
            success.set(true);
        });

        if (!success.get() || count.get() < 0) {
            int cached = 0;
            for (PointsOrder order : this.activeOrders.values())
                if (order.hasRemaining() && order.getOwnerId().equals(ownerId))
                    cached++;
            return cached;
        }

        return count.get();
    }

    private FillClaim claimFill(long orderId, int requestedAmount) {
        for (int attempt = 0; attempt < 3; attempt++) {
            PointsOrder current = this.getOrderFromDatabase(orderId);
            if (current == null || !current.hasRemaining() || current.isExpired())
                return null;

            int amount = Math.min(requestedAmount, current.getRemainingPoints());
            if (amount <= 0)
                return null;

            double money = this.calculateMoneyForFill(current, amount);
            int newRemaining = current.getRemainingPoints() - amount;
            double newEscrow = this.roundMoney(current.getRemainingMoney() - money);
            if (newRemaining == 0) {
                newRemaining = 0;
                newEscrow = 0D;
            }

            OrderStatus newStatus = newRemaining == 0 ? OrderStatus.FILLED : OrderStatus.ACTIVE;
            PointsOrder updated = current.withState(newRemaining, newEscrow, newStatus);
            if (this.updateClaim(current, updated))
                return new FillClaim(current, updated, amount, money);
        }

        return null;
    }

    private boolean updateClaim(PointsOrder current, PointsOrder updated) {
        AtomicBoolean success = new AtomicBoolean(false);
        this.dataManager.getDatabaseConnector().connect(connection -> {
            String query = "UPDATE " + this.getOrdersTable() +
                    " SET remaining_points = ?, escrow = ?, status = ? " +
                    "WHERE id = ? AND status = 'ACTIVE' AND remaining_points = ? AND escrow = ?";
            try (PreparedStatement statement = connection.prepareStatement(query)) {
                statement.setInt(1, updated.getRemainingPoints());
                statement.setDouble(2, updated.getEscrow());
                statement.setString(3, updated.getStatus().name());
                statement.setLong(4, current.getId());
                statement.setInt(5, current.getRemainingPoints());
                statement.setDouble(6, current.getEscrow());
                success.set(statement.executeUpdate() == 1);
            }
        });
        return success.get();
    }

    private void restoreClaim(FillClaim claim) {
        AtomicBoolean success = new AtomicBoolean(false);
        this.dataManager.getDatabaseConnector().connect(connection -> {
            String query = "UPDATE " + this.getOrdersTable() +
                    " SET remaining_points = ?, escrow = ?, status = 'ACTIVE' " +
                    "WHERE id = ? AND remaining_points = ? AND escrow = ? AND status = ?";
            try (PreparedStatement statement = connection.prepareStatement(query)) {
                statement.setInt(1, claim.before.getRemainingPoints());
                statement.setDouble(2, claim.before.getEscrow());
                statement.setLong(3, claim.before.getId());
                statement.setInt(4, claim.after.getRemainingPoints());
                statement.setDouble(5, claim.after.getEscrow());
                statement.setString(6, claim.after.getStatus().name());
                success.set(statement.executeUpdate() == 1);
            }
        });

        if (success.get()) {
            this.activeOrders.put(claim.before.getId(), claim.before);
        } else {
            this.applyClaimToCache(claim.after);
            this.playerPoints.getLogger().severe("Failed to restore points order #" + claim.before.getId() + " after a failed trade.");
        }
    }

    private void applyClaimToCache(PointsOrder order) {
        if (order.hasRemaining()) {
            this.activeOrders.put(order.getId(), order);
        } else {
            this.activeOrders.remove(order.getId());
            this.orderLocks.remove(order.getId());
        }
    }

    private PointsOrder closeOrder(long orderId, OrderStatus status, UUID requiredOwner) {
        for (int attempt = 0; attempt < 3; attempt++) {
            PointsOrder current = this.getOrderFromDatabase(orderId);
            if (current == null || !current.hasRemaining())
                return null;
            if (requiredOwner != null && !requiredOwner.equals(current.getOwnerId()))
                return null;

            AtomicBoolean success = new AtomicBoolean(false);
            this.dataManager.getDatabaseConnector().connect(connection -> {
                String query = "UPDATE " + this.getOrdersTable() + " SET status = ? " +
                        "WHERE id = ? AND status = 'ACTIVE' AND remaining_points = ? AND escrow = ?" +
                        (requiredOwner != null ? " AND owner_uuid = ?" : "");
                try (PreparedStatement statement = connection.prepareStatement(query)) {
                    statement.setString(1, status.name());
                    statement.setLong(2, current.getId());
                    statement.setInt(3, current.getRemainingPoints());
                    statement.setDouble(4, current.getEscrow());
                    if (requiredOwner != null)
                        statement.setString(5, requiredOwner.toString());
                    success.set(statement.executeUpdate() == 1);
                }
            });

            if (success.get())
                return current.withStatus(status);
        }

        return null;
    }

    private void processExpiredOrders() {
        List<PointsOrder> expired = this.getExpiredOrders();
        for (PointsOrder order : expired) {
            Object lock = this.orderLocks.computeIfAbsent(order.getId(), key -> new Object());
            synchronized (lock) {
                PointsOrder closed = this.closeOrder(order.getId(), OrderStatus.EXPIRED, null);
                if (closed == null) {
                    PointsOrder active = this.activeOrders.get(order.getId());
                    if (active == null || !active.hasRemaining())
                        this.activeOrders.remove(order.getId());
                    continue;
                }

                this.activeOrders.remove(order.getId());
                boolean refunded = this.refundOrder(closed);
                if (refunded)
                    this.orderLocks.remove(order.getId(), lock);
                Player owner = Bukkit.getPlayer(closed.getOwnerId());
                if (owner != null) {
                    this.sendMessageAtPlayer(owner, refunded ? "order-expired-owner" : "order-expired-refund-pending",
                            StringPlaceholders.of("id", closed.getId()));
                }
            }
        }
    }

    private void processPendingRefunds() {
        List<PointsOrder> pending = this.getPendingRefunds();
        for (PointsOrder pendingOrder : pending) {
            long orderId = pendingOrder.getId();
            Object lock = this.orderLocks.computeIfAbsent(orderId, key -> new Object());
            PointsOrder order;
            synchronized (lock) {
                order = this.getOrderFromDatabase(orderId);
                if (order == null || order.isRefunded()) {
                    this.orderLocks.remove(orderId, lock);
                    continue;
                }
                if (this.locallyRefundedOrders.contains(orderId)) {
                    if (this.markRefunded(orderId)) {
                        this.locallyRefundedOrders.remove(orderId);
                        this.orderLocks.remove(orderId, lock);
                    }
                    continue;
                }
                if (!this.refundOrder(order))
                    continue;
                this.orderLocks.remove(orderId, lock);
            }

            Player owner = Bukkit.getPlayer(order.getOwnerId());
            if (owner != null) {
                if (order.getType().isBuyPoints() && order.getEscrow() > 0D) {
                    this.sendMessageAtPlayer(owner, "order-refund-complete", StringPlaceholders.builder("id", order.getId())
                            .add("amount", this.formatMoney(order.getEscrow()))
                            .build());
                } else if (!order.getType().isBuyPoints() && order.getRemainingPoints() > 0) {
                    this.sendMessageAtPlayer(owner, "order-refund-complete", StringPlaceholders.builder("id", order.getId())
                            .add("amount", this.formatPoints(order.getRemainingPoints()))
                            .build());
                }
            }
        }
        this.deleteRefundedCancellations(null);
    }

    private void deleteRefundedCancellations(Long orderId) {
        this.dataManager.getDatabaseConnector().connect(connection -> {
            String query = "DELETE FROM " + this.getOrdersTable() + " WHERE status = 'CANCELLED' AND refunded = 1";
            if (orderId == null) {
                try (Statement statement = connection.createStatement()) {
                    statement.executeUpdate(query);
                }
            } else {
                try (PreparedStatement statement = connection.prepareStatement(query + " AND id = ?")) {
                    statement.setLong(1, orderId);
                    statement.executeUpdate();
                }
            }
        });
    }

    private List<PointsOrder> getExpiredOrders() {
        List<PointsOrder> orders = new ArrayList<>();
        this.dataManager.getDatabaseConnector().connect(connection -> {
            String query = "SELECT * FROM " + this.getOrdersTable() + " WHERE status = 'ACTIVE' AND expires_at <= ?";
            try (PreparedStatement statement = connection.prepareStatement(query)) {
                statement.setLong(1, System.currentTimeMillis());
                ResultSet result = statement.executeQuery();
                while (result.next())
                    orders.add(this.readOrder(result));
            }
        });
        return orders;
    }

    private List<PointsOrder> getPendingRefunds() {
        List<PointsOrder> orders = new ArrayList<>();
        this.dataManager.getDatabaseConnector().connect(connection -> {
            String query = "SELECT * FROM " + this.getOrdersTable() + " WHERE status IN ('CANCELLED', 'EXPIRED') AND refunded = 0";
            try (Statement statement = connection.createStatement();
                 ResultSet result = statement.executeQuery(query)) {
                while (result.next())
                    orders.add(this.readOrder(result));
            }
        });
        return orders;
    }

    private boolean refundOrder(PointsOrder order) {
        if (order.isRefunded())
            return true;

        boolean success = true;
        if (order.getType().isBuyPoints()) {
            if (order.getEscrow() > 0D)
                success = this.economy.deposit(Bukkit.getOfflinePlayer(order.getOwnerId()), order.getEscrow());
        } else if (order.getRemainingPoints() > 0) {
            success = this.api.give(order.getOwnerId(), order.getRemainingPoints());
        }

        if (!success) {
            this.playerPoints.getLogger().warning("Could not refund points order #" + order.getId() + ". It will be retried automatically.");
            return false;
        }

        boolean marked = this.markRefunded(order.getId());
        if (!marked) {
            this.locallyRefundedOrders.add(order.getId());
            this.playerPoints.getLogger().warning("Order #" + order.getId() + " was refunded but its refund flag could not be saved.");
        }

        return true;
    }

    private boolean markRefunded(long orderId) {
        AtomicBoolean success = new AtomicBoolean(false);
        this.dataManager.getDatabaseConnector().connect(connection -> {
            String query = "UPDATE " + this.getOrdersTable() + " SET refunded = 1 WHERE id = ? AND refunded = 0";
            try (PreparedStatement statement = connection.prepareStatement(query)) {
                statement.setLong(1, orderId);
                statement.executeUpdate();
            }
            success.set(true);
        });
        return success.get();
    }

    // endregion

    // region Notifications

    private void notifyOwnerOfFill(PointsOrder before, Player fulfiller, int amount, double money) {
        Player owner = Bukkit.getPlayer(before.getOwnerId());
        if (owner == null)
            return;

        if (before.getType().isBuyPoints()) {
            this.sendMessageAtPlayer(owner, "order-fill-received-buy", StringPlaceholders.builder("player", fulfiller.getName())
                    .add("amount", this.formatPoints(amount))
                    .add("currency", this.localeManager.getCurrencyName(amount))
                    .build());
        } else {
            this.sendMessageAtPlayer(owner, "order-fill-received-sell", StringPlaceholders.builder("player", fulfiller.getName())
                    .add("money", this.formatMoney(money))
                    .build());
        }
    }

    private void sendMessageAtPlayer(Player player, String messageKey, StringPlaceholders placeholders) {
        this.rosePlugin.getScheduler().runTaskAtEntity(player, () -> {
            if (player.isOnline())
                this.localeManager.sendMessage(player, messageKey, placeholders);
        });
    }

    public void sendCreateOutcome(Player player, CreateOutcome outcome) {
        switch (outcome.result) {
            case SUCCESS:
                this.localeManager.sendMessage(player, "order-created", StringPlaceholders.builder("id", outcome.order.getId())
                        .add("type", this.getTypeName(outcome.order.getType()))
                        .add("money", this.formatMoney(outcome.order.getMoney()))
                        .add("points", this.formatPoints(outcome.order.getOriginalPoints()))
                        .add("rate", this.formatMoney(outcome.order.getPricePerPoint()))
                        .build());
                break;
            case DISABLED:
            case NO_ECONOMY:
                this.localeManager.sendMessage(player, this.getUnavailableMessageKey());
                break;
            case INVALID_POINTS:
                this.localeManager.sendMessage(player, "order-input-invalid-points", StringPlaceholders.builder("min", this.formatPoints(this.getMinimumPoints()))
                        .add("max", this.formatPoints(this.getMaximumPoints()))
                        .build());
                break;
            case INVALID_MONEY:
                this.localeManager.sendMessage(player, "order-input-invalid-money");
                break;
            case INVALID_PRICE:
            case INVALID_RATE:
                this.localeManager.sendMessage(player, "order-input-invalid-rate", StringPlaceholders.builder("min", this.formatMoney(this.getMinimumPrice()))
                        .add("max", this.formatMoney(this.getMaximumPrice()))
                        .build());
                break;
            case MAX_ACTIVE:
                this.localeManager.sendMessage(player, "order-create-max-active", StringPlaceholders.of("max", this.getMaximumActiveOrders()));
                break;
            case NOT_ENOUGH_POINTS:
                this.localeManager.sendMessage(player, "order-create-not-enough-points", StringPlaceholders.of("currency", this.localeManager.getCurrencyName(0)));
                break;
            case NOT_ENOUGH_MONEY:
                this.localeManager.sendMessage(player, "order-create-not-enough-money");
                break;
            case ECONOMY_ERROR:
                this.localeManager.sendMessage(player, "order-create-economy-error");
                break;
            case DATABASE_ERROR:
            default:
                this.localeManager.sendMessage(player, "order-create-database-error");
                break;
        }
    }

    public void sendFillOutcome(Player player, FillOutcome outcome) {
        switch (outcome.result) {
            case SUCCESS:
                if (outcome.order != null && outcome.order.getType().isBuyPoints()) {
                    this.localeManager.sendMessage(player, "order-fill-success-buy", StringPlaceholders.builder("amount", this.formatPoints(outcome.amount))
                            .add("currency", this.localeManager.getCurrencyName(outcome.amount))
                            .add("money", this.formatMoney(outcome.money))
                            .build());
                } else {
                    this.localeManager.sendMessage(player, "order-fill-success-sell", StringPlaceholders.builder("amount", this.formatPoints(outcome.amount))
                            .add("currency", this.localeManager.getCurrencyName(outcome.amount))
                            .add("money", this.formatMoney(outcome.money))
                            .build());
                }
                break;
            case DISABLED:
            case NO_ECONOMY:
                this.localeManager.sendMessage(player, this.getUnavailableMessageKey());
                break;
            case NOT_FOUND:
                this.localeManager.sendMessage(player, "order-fill-gone");
                break;
            case OWN_ORDER:
                this.localeManager.sendMessage(player, "order-fill-own");
                break;
            case INVALID_AMOUNT:
                this.localeManager.sendMessage(player, "order-fill-invalid-amount");
                break;
            case NOT_ENOUGH_POINTS:
                this.localeManager.sendMessage(player, "order-fill-not-enough-points", StringPlaceholders.of("currency", this.localeManager.getCurrencyName(0)));
                break;
            case NOT_ENOUGH_MONEY:
                this.localeManager.sendMessage(player, "order-fill-not-enough-money");
                break;
            case ECONOMY_ERROR:
                this.localeManager.sendMessage(player, "order-fill-economy-error");
                break;
            case DATABASE_ERROR:
            default:
                this.localeManager.sendMessage(player, "order-fill-database-error");
                break;
        }
    }

    public void sendCancelOutcome(Player player, CancelOutcome outcome) {
        switch (outcome.result) {
            case SUCCESS:
                this.localeManager.sendMessage(player, "order-cancel-success", StringPlaceholders.of("id", outcome.order.getId()));
                break;
            case REFUND_PENDING:
                this.localeManager.sendMessage(player, "order-cancel-refund-pending", StringPlaceholders.of("id", outcome.order.getId()));
                break;
            case NOT_FOUND:
                this.localeManager.sendMessage(player, "order-cancel-gone");
                break;
            case NOT_OWNER:
                this.localeManager.sendMessage(player, "order-cancel-not-owner");
                break;
            case DISABLED:
            case NO_ECONOMY:
                this.localeManager.sendMessage(player, this.getUnavailableMessageKey());
                break;
            case DATABASE_ERROR:
            default:
                this.localeManager.sendMessage(player, "order-cancel-database-error");
                break;
        }
    }

    // endregion

    public enum CreateResult {
        SUCCESS,
        DISABLED,
        NO_ECONOMY,
        INVALID_POINTS,
        INVALID_MONEY,
        INVALID_PRICE,
        INVALID_RATE,
        MAX_ACTIVE,
        NOT_ENOUGH_POINTS,
        NOT_ENOUGH_MONEY,
        ECONOMY_ERROR,
        DATABASE_ERROR
    }

    public enum FillResult {
        SUCCESS,
        DISABLED,
        NO_ECONOMY,
        NOT_FOUND,
        OWN_ORDER,
        INVALID_AMOUNT,
        NOT_ENOUGH_POINTS,
        NOT_ENOUGH_MONEY,
        ECONOMY_ERROR,
        DATABASE_ERROR
    }

    public enum CancelResult {
        SUCCESS,
        REFUND_PENDING,
        DISABLED,
        NO_ECONOMY,
        NOT_FOUND,
        NOT_OWNER,
        DATABASE_ERROR
    }

    public static class CreateOutcome {
        public final CreateResult result;
        public final PointsOrder order;

        public CreateOutcome(CreateResult result, PointsOrder order) {
            this.result = result;
            this.order = order;
        }
    }

    public static class FillOutcome {
        public final FillResult result;
        public final PointsOrder order;
        public final int amount;
        public final double money;

        public FillOutcome(FillResult result, PointsOrder order, int amount, double money) {
            this.result = result;
            this.order = order;
            this.amount = amount;
            this.money = money;
        }
    }

    public static class CancelOutcome {
        public final CancelResult result;
        public final PointsOrder order;
        public final boolean refunded;

        public CancelOutcome(CancelResult result, PointsOrder order, boolean refunded) {
            this.result = result;
            this.order = order;
            this.refunded = refunded;
        }
    }

    private static class FillClaim {
        private final PointsOrder before;
        private final PointsOrder after;
        private final int amount;
        private final double money;

        private FillClaim(PointsOrder before, PointsOrder after, int amount, double money) {
            this.before = before;
            this.after = after;
            this.amount = amount;
            this.money = money;
        }
    }

    private static class PendingOrderInput {
        private final OrderType type;
        private int points;
        private double money;
        private boolean firstValueSet;

        private PendingOrderInput(OrderType type) {
            this.type = type;
        }
    }

}
