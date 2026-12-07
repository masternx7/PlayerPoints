package org.black_ixx.playerpoints.database.migrations;

import dev.rosewood.rosegarden.database.DataMigration;
import dev.rosewood.rosegarden.database.DatabaseConnector;
import dev.rosewood.rosegarden.database.MySQLConnector;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Creates the points order table used by the order system.
 */
public class _4_Add_Table_Orders extends DataMigration {

    public _4_Add_Table_Orders() {
        super(4);
    }

    @Override
    public void migrate(DatabaseConnector connector, Connection connection, String tablePrefix) throws SQLException {
        String autoIncrement = connector instanceof MySQLConnector ? " AUTO_INCREMENT" : "";
        String tableName = tablePrefix + "orders";

        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE " + tableName + " (" +
                    "id INTEGER PRIMARY KEY" + autoIncrement + ", " +
                    "owner_uuid VARCHAR(36) NOT NULL, " +
                    "owner_name VARCHAR(30) NOT NULL, " +
                    "order_type VARCHAR(20) NOT NULL, " +
                    "points INTEGER NOT NULL, " +
                    "remaining_points INTEGER NOT NULL, " +
                    "price_per_point DOUBLE NOT NULL, " +
                    "escrow DOUBLE NOT NULL, " +
                    "created_at BIGINT NOT NULL, " +
                    "expires_at BIGINT NOT NULL, " +
                    "status VARCHAR(20) NOT NULL, " +
                    "refunded INTEGER NOT NULL DEFAULT 0" +
                    ")");
        }

        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE INDEX " + tablePrefix + "orders_status_idx ON " + tableName + " (status, expires_at)");
        }

        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE INDEX " + tablePrefix + "orders_owner_idx ON " + tableName + " (owner_uuid, status)");
        }

        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE INDEX " + tablePrefix + "orders_refund_idx ON " + tableName + " (status, refunded)");
        }
    }

}
