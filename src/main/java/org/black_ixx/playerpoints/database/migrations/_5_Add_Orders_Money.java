package org.black_ixx.playerpoints.database.migrations;

import dev.rosewood.rosegarden.database.DataMigration;
import dev.rosewood.rosegarden.database.DatabaseConnector;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Adds the total money column used by the reworked points order amounts.
 */
public class _5_Add_Orders_Money extends DataMigration {

    public _5_Add_Orders_Money() {
        super(5);
    }

    @Override
    public void migrate(DatabaseConnector connector, Connection connection, String tablePrefix) throws SQLException {
        String tableName = tablePrefix + "orders";

        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("ALTER TABLE " + tableName + " ADD COLUMN money DOUBLE NOT NULL DEFAULT 0");
        }

        // Old orders only stored the rate per point. Rebuild the total money from it.
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("UPDATE " + tableName + " SET money = price_per_point * points WHERE money = 0");
        }

        // Old sell-points orders did not track the money that was still wanted.
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("UPDATE " + tableName +
                    " SET escrow = CASE WHEN points > 0 THEN (money * remaining_points) / points ELSE 0 END " +
                    "WHERE order_type = 'SELL_POINTS' AND status = 'ACTIVE' AND escrow = 0");
        }
    }

}
