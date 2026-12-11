package dao;

import java.sql.*;
import java.util.*;

/** Sales, receipts, and the part changes made by staff. */
public class SaleDao {

    /** Saves a sale (cart: partId -> quantity) as one transaction and returns the sale ID. */
    public int checkout(int customerId, int staffId, Map<Integer, Integer> cart) throws SQLException {
        try (Connection c = DatabaseConnection.getConnection()) {
            c.setAutoCommit(false);
            try {
                int saleId;
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO sales (customer_id, user_id, total_amount) VALUES (?, ?, 0)")) {
                    if (customerId == 0) ps.setNull(1, Types.INTEGER); else ps.setInt(1, customerId);
                    ps.setInt(2, staffId);
                    ps.executeUpdate();
                }
                try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT last_insert_rowid()")) {
                    rs.next();
                    saleId = rs.getInt(1);
                }
                for (var item : cart.entrySet()) {
                    int part = item.getKey(), qty = item.getValue();
                    if (run(c, "UPDATE motorcycle_parts SET stock = stock - ? WHERE part_id = ? AND stock >= ?",
                            qty, part, qty) == 0) {
                        throw new SQLException("Not enough stock for part " + part);
                    }
                    run(c, "INSERT INTO sale_details (sale_id, part_id, quantity, price, subtotal) "
                            + "SELECT ?, part_id, ?, price, price * ? FROM motorcycle_parts WHERE part_id = ?",
                            saleId, qty, qty, part);
                }
                run(c, "UPDATE sales SET total_amount = (SELECT SUM(subtotal) FROM sale_details WHERE sale_id = ?) "
                        + "WHERE sale_id = ?", saleId, saleId);
                c.commit();
                return saleId;
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        }
    }

    public boolean addPart(String name, String category, String brand, double price, int stock, String description) {
        return update("INSERT INTO motorcycle_parts (part_name, category, brand, price, stock, description) "
                + "VALUES (?, ?, ?, ?, ?, ?)", name, category, brand, price, stock, description);
    }

    public boolean updatePart(int partId, double price, int stock) {
        return update("UPDATE motorcycle_parts SET price = ?, stock = ? WHERE part_id = ?", price, stock, partId);
    }

    /** Prints sales; customerId 0 means all sales (staff view). */
    public void printSales(int customerId) {
        var rows = query("SELECT s.sale_id, datetime(s.sale_date, 'localtime'), COALESCE(u.name, 'Walk-in'), s.total_amount "
                + "FROM sales s LEFT JOIN users u ON u.id = s.customer_id "
                + "WHERE ? = 0 OR s.customer_id = ? ORDER BY s.sale_id DESC", customerId, customerId);
        if (rows.isEmpty()) System.out.println("No records found.");
        for (var r : rows) System.out.printf("Sale #%s | %s | %s | PHP %.2f%n", r[0], r[1], r[2], num(r[3]));
    }

    /** Prints one receipt; a non-zero customerId limits it to that customer's own sales. */
    public void printReceipt(int saleId, int customerId) {
        var rows = query("SELECT p.part_name, d.quantity, d.price, d.subtotal, s.total_amount, datetime(s.sale_date, 'localtime') "
                + "FROM sales s JOIN sale_details d ON d.sale_id = s.sale_id JOIN motorcycle_parts p ON p.part_id = d.part_id "
                + "WHERE s.sale_id = ? AND (? = 0 OR s.customer_id = ?)", saleId, customerId, customerId);
        if (rows.isEmpty()) {
            System.out.println("Receipt not found.");
            return;
        }
        System.out.println("\n===== JETMOTOHUB RECEIPT #" + saleId + " =====\n" + rows.get(0)[5]);
        for (var r : rows) System.out.printf("%-20s %3s x %9.2f = %10.2f%n", r[0], r[1], num(r[2]), num(r[3]));
        System.out.printf("TOTAL: PHP %.2f%n", num(rows.get(0)[4]));
    }

    /** Returns {name, price, stock, category, brand, description}, or null if the part does not exist. */
    public Object[] findPart(int partId) {
        var rows = query("SELECT part_name, price, stock, category, brand, description "
                + "FROM motorcycle_parts WHERE part_id = ?", partId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public boolean isCustomer(int userId) {
        return !query("SELECT 1 FROM users WHERE id = ? AND roles = 'CUSTOMER' AND status = 'APPROVED'", userId).isEmpty();
    }

    private static double num(Object o) { return ((Number) o).doubleValue(); }

    private static int run(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            return ps.executeUpdate();
        }
    }

    private boolean update(String sql, Object... args) {
        try (Connection c = DatabaseConnection.getConnection()) {
            return run(c, sql, args) > 0;
        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
            return false;
        }
    }

    private List<Object[]> query(String sql, Object... args) {
        List<Object[]> rows = new ArrayList<>();
        try (Connection c = DatabaseConnection.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Object[] row = new Object[rs.getMetaData().getColumnCount()];
                    for (int i = 0; i < row.length; i++) row[i] = rs.getObject(i + 1);
                    rows.add(row);
                }
            }
        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
        }
        return rows;
    }
}
