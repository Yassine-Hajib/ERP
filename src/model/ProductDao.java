package model;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

/**
 * All SQL for product management (BF03). Every query is a PreparedStatement.
 *
 * Usage:
 *     Connection con = DbConnection.getDatabaseConnection().getConnection();
 *     List<Product> list = ProductDao.search(con, "milk", false);
 *
 * Transactions: insert / update / setActive / deleteIfUnused run in their OWN
 * transaction (commit on success, rollback on any error). Do not call them from
 * inside another transaction. Read methods never change anything.
 *
 * Tables touched: ITEMS (+ columns ACTIVE, PURCHASE_PRICE from schema.sql part B),
 * ITEM_PRICES (current sale price), UOMS (units), and the 4 *_DETAILS tables
 * (read only, to know if a product was already used).
 */
public class ProductDao {

    /** Far-future end date used for an open-ended sale price. */
    private static final String OPEN_END = "DATE '2099-12-31'";

    /** Thrown when the product code already exists. */
    public static class DuplicateCodeException extends SQLException {
        public DuplicateCodeException(String code) {
            super("Product code already exists: " + code);
        }
    }

    /** Small holder for the unit-of-measure combo boxes. */
    public static class Uom {
        private final long id;
        private final String name;

        public Uom(long id, String name) { this.id = id; this.name = name; }
        public long getId() { return id; }
        public String getName() { return name; }
        @Override public String toString() { return name; }
    }

    // ------------------------------------------------------------------ reads

    /** Search by code or name (case-insensitive, partial). Empty text = all products. */
    public static List<Product> search(Connection con, String text, boolean includeInactive) throws SQLException {
        String like = "%" + (text == null ? "" : text.trim()) + "%";
        String sql = "SELECT i.item_id, i.code, i.name, i.pack_unit_id, pu.name AS pack_unit, i.pack_size, "
                + "       i.standard_unit_id, su.name AS std_unit, i.purchase_price, i.active, "
                + "       (SELECT p.sale_price FROM item_prices p WHERE p.item_id = i.item_id "
                + "          AND TRUNC(SYSDATE) BETWEEN p.effective_from AND p.effective_to AND ROWNUM = 1) AS sale_price "
                + "FROM items i "
                + "LEFT JOIN uoms pu ON pu.uom_id = i.pack_unit_id "
                + "LEFT JOIN uoms su ON su.uom_id = i.standard_unit_id "
                + "WHERE (UPPER(i.code) LIKE UPPER(?) OR UPPER(i.name) LIKE UPPER(?)) "
                + "  AND (? = 1 OR i.active = 1) "
                + "ORDER BY i.name";
        List<Product> result = new ArrayList<>();
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, like);
            ps.setString(2, like);
            ps.setInt(3, includeInactive ? 1 : 0);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Product p = new Product();
                    p.setItemId(rs.getLong("item_id"));
                    p.setCode(rs.getString("code"));
                    p.setName(rs.getString("name"));
                    p.setPackUnitId(rs.getLong("pack_unit_id"));
                    p.setPackUnitName(rs.getString("pack_unit"));
                    p.setPackSize(rs.getInt("pack_size"));
                    p.setStandardUnitId(rs.getLong("standard_unit_id"));
                    p.setStandardUnitName(rs.getString("std_unit"));
                    double pp = rs.getDouble("purchase_price");
                    p.setPurchasePrice(rs.wasNull() ? null : pp);
                    double sp = rs.getDouble("sale_price");
                    p.setSalePrice(rs.wasNull() ? null : sp);
                    p.setActive(rs.getInt("active") == 1);
                    result.add(p);
                }
            }
        }
        return result;
    }

    public static List<Uom> listUoms(Connection con) throws SQLException {
        List<Uom> list = new ArrayList<>();
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT uom_id, name FROM uoms ORDER BY name")) {
            while (rs.next()) {
                list.add(new Uom(rs.getLong("uom_id"), rs.getString("name")));
            }
        }
        return list;
    }

    public static boolean codeExists(Connection con, String code, long excludeItemId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM items WHERE UPPER(code) = UPPER(?) AND item_id <> ?";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, code);
            ps.setLong(2, excludeItemId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1) > 0;
            }
        }
    }

    /** True if the product appears in any purchase, sale or return line. */
    public static boolean isUsed(Connection con, long itemId) throws SQLException {
        String sql = "SELECT (SELECT COUNT(*) FROM purchase_details        WHERE item_id = ?) "
                + "      + (SELECT COUNT(*) FROM sale_details            WHERE item_id = ?) "
                + "      + (SELECT COUNT(*) FROM purchase_return_details WHERE item_id = ?) "
                + "      + (SELECT COUNT(*) FROM sale_return_details     WHERE item_id = ?) FROM dual";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 1; i <= 4; i++) {
                ps.setLong(i, itemId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1) > 0;
            }
        }
    }

    // ----------------------------------------------------------------- writes

    /** Inserts a product (and its first sale price if given). Returns the new item_id. */
    public static long insert(Connection con, Product p) throws SQLException {
        return inTransaction(con, () -> {
            if (codeExists(con, p.getCode(), 0)) {
                throw new DuplicateCodeException(p.getCode());
            }
            long id;
            try (Statement st = con.createStatement();
                 ResultSet rs = st.executeQuery("SELECT items_seq.NEXTVAL FROM dual")) {
                rs.next();
                id = rs.getLong(1);
            }
            String sql = "INSERT INTO items (item_id, code, name, pack_unit_id, pack_size, standard_unit_id, "
                    + "created, modified, active, purchase_price) "
                    + "VALUES (?, ?, ?, ?, ?, ?, SYSTIMESTAMP, SYSTIMESTAMP, 1, ?)";
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setLong(1, id);
                ps.setString(2, p.getCode().trim());
                ps.setString(3, p.getName().trim());
                ps.setLong(4, p.getPackUnitId());
                ps.setInt(5, p.getPackSize());
                ps.setLong(6, p.getStandardUnitId());
                setNullableDouble(ps, 7, p.getPurchasePrice());
                ps.executeUpdate();
            }
            if (p.getSalePrice() != null) {
                insertPrice(con, id, p.getSalePrice());
            }
            return id;
        });
    }

    /** Updates the product. If the sale price changed, the old price is closed and a new one opened. */
    public static void update(Connection con, Product p) throws SQLException {
        inTransaction(con, () -> {
            if (codeExists(con, p.getCode(), p.getItemId())) {
                throw new DuplicateCodeException(p.getCode());
            }
            String sql = "UPDATE items SET code = ?, name = ?, pack_unit_id = ?, pack_size = ?, "
                    + "standard_unit_id = ?, purchase_price = ?, modified = SYSTIMESTAMP WHERE item_id = ?";
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, p.getCode().trim());
                ps.setString(2, p.getName().trim());
                ps.setLong(3, p.getPackUnitId());
                ps.setInt(4, p.getPackSize());
                ps.setLong(5, p.getStandardUnitId());
                setNullableDouble(ps, 6, p.getPurchasePrice());
                ps.setLong(7, p.getItemId());
                if (ps.executeUpdate() != 1) {
                    throw new SQLException("Product not found: " + p.getItemId());
                }
            }
            if (p.getSalePrice() != null) {
                changeSalePrice(con, p.getItemId(), p.getSalePrice());
            }
            return null;
        });
    }

    /** Deactivates (false) or reactivates (true) a product. Safe even if the product was used. */
    public static void setActive(Connection con, long itemId, boolean active) throws SQLException {
        inTransaction(con, () -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "UPDATE items SET active = ?, modified = SYSTIMESTAMP WHERE item_id = ?")) {
                ps.setInt(1, active ? 1 : 0);
                ps.setLong(2, itemId);
                if (ps.executeUpdate() != 1) {
                    throw new SQLException("Product not found: " + itemId);
                }
            }
            return null;
        });
    }

    /**
     * Deletes the product ONLY if it was never bought, sold or returned.
     * Returns false (and changes nothing) if it is used: deactivate it instead.
     */
    public static boolean deleteIfUnused(Connection con, long itemId) throws SQLException {
        return inTransaction(con, () -> {
            if (isUsed(con, itemId)) {
                return false;
            }
            try (PreparedStatement ps = con.prepareStatement("DELETE FROM item_prices WHERE item_id = ?")) {
                ps.setLong(1, itemId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = con.prepareStatement("DELETE FROM items WHERE item_id = ?")) {
                ps.setLong(1, itemId);
                ps.executeUpdate();
            }
            return true;
        });
    }

    // ---------------------------------------------------------------- helpers

    private static void insertPrice(Connection con, long itemId, double price) throws SQLException {
        String sql = "INSERT INTO item_prices (item_price_id, item_id, sale_price, effective_from, effective_to, status) "
                + "VALUES (item_prices_seq.NEXTVAL, ?, ?, TRUNC(SYSDATE), " + OPEN_END + ", 1)";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setLong(1, itemId);
            ps.setDouble(2, price);
            ps.executeUpdate();
        }
    }

    private static void changeSalePrice(Connection con, long itemId, double newPrice) throws SQLException {
        Double current = null;
        String sel = "SELECT sale_price FROM item_prices WHERE item_id = ? "
                + "AND TRUNC(SYSDATE) BETWEEN effective_from AND effective_to AND ROWNUM = 1";
        try (PreparedStatement ps = con.prepareStatement(sel)) {
            ps.setLong(1, itemId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    double c = rs.getDouble(1);
                    current = rs.wasNull() ? null : c;
                }
            }
        }
        if (current != null && Double.compare(current, newPrice) == 0) {
            return; // nothing changed
        }
        // A price created today is simply corrected.
        int updated;
        try (PreparedStatement ps = con.prepareStatement(
                "UPDATE item_prices SET sale_price = ? WHERE item_id = ? "
                        + "AND effective_from = TRUNC(SYSDATE) AND TRUNC(SYSDATE) <= effective_to")) {
            ps.setDouble(1, newPrice);
            ps.setLong(2, itemId);
            updated = ps.executeUpdate();
        }
        if (updated > 0) {
            return;
        }
        // Otherwise close the old price (until yesterday) and open a new one from today.
        try (PreparedStatement ps = con.prepareStatement(
                "UPDATE item_prices SET effective_to = TRUNC(SYSDATE) - 1 WHERE item_id = ? "
                        + "AND TRUNC(SYSDATE) BETWEEN effective_from AND effective_to")) {
            ps.setLong(1, itemId);
            ps.executeUpdate();
        }
        insertPrice(con, itemId, newPrice);
    }

    private static void setNullableDouble(PreparedStatement ps, int index, Double value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.NUMERIC);
        } else {
            ps.setDouble(index, value);
        }
    }

    private interface Work<T> {
        T run() throws SQLException;
    }

    /** Commit on success, rollback on any error, and restore the previous auto-commit mode. */
    private static <T> T inTransaction(Connection con, Work<T> work) throws SQLException {
        boolean previous = con.getAutoCommit();
        try {
            con.setAutoCommit(false);
            T result = work.run();
            con.commit();
            return result;
        } catch (SQLException | RuntimeException ex) {
            con.rollback();
            throw ex;
        } finally {
            con.setAutoCommit(previous);
        }
    }
}