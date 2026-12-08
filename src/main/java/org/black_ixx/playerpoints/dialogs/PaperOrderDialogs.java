package org.black_ixx.playerpoints.dialogs;

import dev.rosewood.rosegarden.utils.HexUtils;
import dev.rosewood.rosegarden.utils.StringPlaceholders;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.black_ixx.playerpoints.PlayerPoints;
import org.black_ixx.playerpoints.manager.OrderManager;
import org.black_ixx.playerpoints.models.OrderType;
import org.bukkit.entity.Player;

/**
 * Paper dialog forms used by the order creation flow. This class is only
 * loaded after {@link PaperDialogSupport} confirms that the server has the
 * dialog API.
 */
public final class PaperOrderDialogs {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private PaperOrderDialogs() {
    }

    public static void openCreate(Player player, OrderType type, OrderManager manager) {
        openCreate(player, type, manager, "", "");
    }

    public static void openCreate(Player player, OrderType type, OrderManager manager, String initialMoney, String initialPoints) {
        List<DialogBody> body = new ArrayList<>();
        body.add(body(manager.getLocaleManager().getLocaleMessage("order-dialog-balance",
                StringPlaceholders.builder("points", manager.formatPoints(manager.getPoints(player)))
                        .add("money", manager.formatMoney(manager.getMoney(player)))
                        .build())));
        body.add(body(manager.getLocaleManager().getLocaleMessage("order-dialog-active",
                StringPlaceholders.builder("active", manager.getActiveOrderCount(player))
                        .add("max", manager.getMaximumActiveOrders())
                        .build())));

        List<DialogInput> inputs = new ArrayList<>();
        if (type.isBuyPoints()) {
            inputs.add(input("money", manager.getLocaleManager().getLocaleMessage("order-dialog-money-label-buy"), initialMoney));
            inputs.add(input("points", manager.getLocaleManager().getLocaleMessage("order-dialog-points-label-buy"), initialPoints));
        } else {
            inputs.add(input("points", manager.getLocaleManager().getLocaleMessage("order-dialog-points-label-sell"), initialPoints));
            inputs.add(input("money", manager.getLocaleManager().getLocaleMessage("order-dialog-money-label-sell"), initialMoney));
        }

        ActionButton next = button(manager.getLocaleManager().getLocaleMessage("order-dialog-next"), (view, audience) -> {
            if (!(audience instanceof Player))
                return;
            Player audiencePlayer = (Player) audience;
            String money = view.getText("money");
            String points = view.getText("points");
            schedule(audiencePlayer, () -> handleInput(audiencePlayer, type, manager, money, points));
        });

        ActionButton back = button(manager.getLocaleManager().getLocaleMessage("order-dialog-back"), (view, audience) -> {
            if (!(audience instanceof Player))
                return;
            Player audiencePlayer = (Player) audience;
            schedule(audiencePlayer, () -> {
                audiencePlayer.closeDialog();
                manager.openCreate(audiencePlayer);
            });
        });

        String titleKey = type.isBuyPoints() ? "order-dialog-buy-title" : "order-dialog-sell-title";
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(component(manager.getLocaleManager().getLocaleMessage(titleKey)))
                        .body(body)
                        .inputs(inputs)
                        .canCloseWithEscape(true)
                        .build())
                .type(DialogType.confirmation(next, back)));

        player.showDialog(dialog);
    }

    private static void handleInput(Player player, OrderType type, OrderManager manager, String moneyText, String pointsText) {
        Integer points = manager.parseWholeNumber(pointsText);
        if (points == null || points < manager.getMinimumPoints() || points > manager.getMaximumPoints()) {
            manager.sendCreateOutcome(player, new OrderManager.CreateOutcome(OrderManager.CreateResult.INVALID_POINTS, null));
            openCreate(player, type, manager, moneyText, pointsText);
            return;
        }

        Double parsedMoney = manager.parseDecimalNumber(moneyText);
        if (parsedMoney == null || Double.isNaN(parsedMoney) || Double.isInfinite(parsedMoney) || parsedMoney <= 0D) {
            manager.sendCreateOutcome(player, new OrderManager.CreateOutcome(OrderManager.CreateResult.INVALID_MONEY, null));
            openCreate(player, type, manager, moneyText, pointsText);
            return;
        }

        double money = manager.roundMoney(parsedMoney);
        double rate = money / points;
        if (rate < manager.getMinimumPrice() || rate > manager.getMaximumPrice()) {
            manager.sendCreateOutcome(player, new OrderManager.CreateOutcome(OrderManager.CreateResult.INVALID_RATE, null));
            openCreate(player, type, manager, moneyText, pointsText);
            return;
        }

        openConfirm(player, type, manager, money, points, moneyText, pointsText);
    }

    private static void openConfirm(Player player, OrderType type, OrderManager manager, double money, int points,
                                    String moneyText, String pointsText) {
        String selling = type.isBuyPoints() ? manager.formatMoney(money) : manager.formatPoints(points);
        String price = type.isBuyPoints() ? manager.formatPoints(points) : manager.formatMoney(money);

        PointsOrderStudio studio = PlayerPoints.getInstance().getOrderStudio();
        if (studio != null) {
            java.util.Map<String, String> values = new java.util.HashMap<>();
            values.put("ppo_offer", selling + (type.isBuyPoints() ? "" : " Points"));
            values.put("ppo_request", price + (type.isBuyPoints() ? " Points" : ""));
            values.put("ppo_rate", manager.formatMoney(money / points));
            values.put("ppo_expiry_hours", String.valueOf(Math.max(1, org.black_ixx.playerpoints.config.SettingKey.ORDERS_EXPIRE_HOURS.get())));
            if (studio.openConfirm(player, manager, values,
                    () -> submit(player, type, manager, money, points, moneyText, pointsText),
                    () -> openCreate(player, type, manager, moneyText, pointsText)))
                return;
        }

        List<DialogBody> body = new ArrayList<>();
        body.add(body(manager.getLocaleManager().getLocaleMessage("order-dialog-sell-summary",
                StringPlaceholders.builder("selling", selling).add("price", price).build())));
        body.add(body(manager.getLocaleManager().getLocaleMessage("order-dialog-rate",
                StringPlaceholders.of("rate", manager.formatMoney(money / points)))));
        body.add(body(manager.getLocaleManager().getLocaleMessage("order-dialog-expires",
                StringPlaceholders.of("hours", Math.max(1, org.black_ixx.playerpoints.config.SettingKey.ORDERS_EXPIRE_HOURS.get())))));

        ActionButton confirm = button(manager.getLocaleManager().getLocaleMessage("order-dialog-confirm"), (view, audience) -> {
            if (!(audience instanceof Player))
                return;
            Player audiencePlayer = (Player) audience;
            schedule(audiencePlayer, () -> submit(audiencePlayer, type, manager, money, points, moneyText, pointsText));
        });

        ActionButton back = button(manager.getLocaleManager().getLocaleMessage("order-dialog-cancel"), (view, audience) -> {
            if (!(audience instanceof Player))
                return;
            Player audiencePlayer = (Player) audience;
            schedule(audiencePlayer, () -> openCreate(audiencePlayer, type, manager, moneyText, pointsText));
        });

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(component(manager.getLocaleManager().getLocaleMessage("order-dialog-confirm-title")))
                        .body(body)
                        .canCloseWithEscape(true)
                        .build())
                .type(DialogType.confirmation(confirm, back)));

        player.showDialog(dialog);
    }

    private static void submit(Player player, OrderType type, OrderManager manager, double money, int points,
                               String moneyText, String pointsText) {
        if (!player.hasPermission("playerpoints.order"))
            return;
        OrderManager.CreateOutcome outcome = manager.createOrder(player, type, points, money);
        manager.sendCreateOutcome(player, outcome);
        if (outcome.result == OrderManager.CreateResult.SUCCESS) {
            player.closeDialog();
            manager.openMyOrders(player);
        } else {
            openCreate(player, type, manager, moneyText, pointsText);
        }
    }

    private static DialogInput input(String key, String label, String initial) {
        return DialogInput.text(key, component(label))
                .initial(initial == null ? "" : initial)
                .maxLength(32)
                .width(320)
                .build();
    }

    private static DialogBody body(String text) {
        return DialogBody.plainMessage(component(text));
    }

    private static ActionButton button(String label, io.papermc.paper.registry.data.dialog.action.DialogActionCallback callback) {
        return ActionButton.create(component(label), Component.empty(), 150,
                DialogAction.customClick(callback, ClickCallback.Options.builder().uses(1).build()));
    }

    private static Component component(String text) {
        return LEGACY.deserialize(HexUtils.colorify(text)).decoration(TextDecoration.ITALIC, false);
    }

    private static void schedule(Player player, Runnable runnable) {
        PlayerPoints.getInstance().getScheduler().runTaskAtEntity(player, runnable);
    }

}
