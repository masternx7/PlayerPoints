package org.black_ixx.playerpoints.commands;

import dev.rosewood.rosegarden.command.framework.CommandContext;
import dev.rosewood.rosegarden.command.framework.CommandInfo;
import dev.rosewood.rosegarden.command.framework.annotation.RoseExecutable;
import org.black_ixx.playerpoints.PlayerPoints;
import org.black_ixx.playerpoints.manager.OrderManager;
import org.bukkit.entity.Player;

public class OrderCommand extends BasePointsCommand {

    public OrderCommand(PlayerPoints playerPoints) {
        super(playerPoints);
    }

    @RoseExecutable
    public void execute(CommandContext context) {
        Player player = (Player) context.getSender();
        OrderManager orderManager = this.playerPoints.getManager(OrderManager.class);
        if (!orderManager.isAvailable()) {
            this.localeManager.sendMessage(player, orderManager.getUnavailableMessageKey());
            return;
        }

        this.playerPoints.getScheduler().runTaskAtEntity(player, () -> {
            if (player.isOnline())
                orderManager.openBrowse(player);
        });
    }

    @Override
    protected CommandInfo createCommandInfo() {
        return CommandInfo.builder("order")
                .descriptionKey("command-order-description")
                .permission("playerpoints.order")
                .playerOnly()
                .build();
    }

}
