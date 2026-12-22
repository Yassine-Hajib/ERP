package dao;

import database.DbConnection;
import model.DashboardData.*;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public final class DashboardDao {
    private static final String DATE_FILTER =
            "(? IS NULL OR h.invoice_date >= ?) AND (? IS NULL OR h.invoice_date < ?)";
    private static final String CUR_FILTER =
            " AND ((? IS NULL AND h.currency IS NULL) OR h.currency = ?)";
    private Connection connection() throws SQLException {
        var db = DbConnection.getDatabaseConnection();
        var c = db == null ? null : db.getConnection();
        if (c == null || c.isClosed() || !c.getAutoCommit())
            throw new SQLException("Connexion Oracle indisponible ou déjà en transaction.");
        return c;
    }

    public List<Currency> currencies() throws SQLException {
        List<Currency> result = new ArrayList<>();
        try (var ps = connection().prepareStatement("SELECT DISTINCT currency FROM sales ORDER BY currency NULLS FIRST");
             var rs = ps.executeQuery()) {
            while (rs.next()) result.add(new Currency(rs.getString(1)));
        }
        if (result.isEmpty()) result.add(new Currency(null));
        return List.copyOf(result);
    }

    private PreparedStatement filtered(String sql, Filter f, boolean currency) throws SQLException {
        var ps = connection().prepareStatement(sql);
        try {
            Date start = f.from() == null ? null : Date.valueOf(f.from());
            Date end = f.to() == null ? null : Date.valueOf(f.to().plusDays(1));
            ps.setDate(1, start); ps.setDate(2, start);
            ps.setDate(3, end); ps.setDate(4, end);
            if (currency) {
                String code = f.currency() == null ? null : f.currency().code();
                ps.setString(5, code); ps.setString(6, code);
            }
            ps.setQueryTimeout(15);
            return ps;
        } catch (SQLException | RuntimeException ex) { ps.close(); throw ex; }
    }

    public SalesTotals sales(Filter f) throws SQLException {
        String sql = "SELECT COUNT(*), NVL(SUM(h.total_payble_amount),0),"
                + " NVL(SUM(h.total_paid_amount),0), NVL(SUM(h.total_due_amount),0)"
                + " FROM sales h WHERE " + DATE_FILTER + CUR_FILTER;
        try (var ps = filtered(sql, f, true); var rs = ps.executeQuery()) {
            rs.next();
            return new SalesTotals(rs.getLong(1), rs.getBigDecimal(2), rs.getBigDecimal(3), rs.getBigDecimal(4));
        }
    }

    public List<Point> trend(Filter f) throws SQLException {
        String bucket = f.bucket(); // fixed internal choices; never raw user input
        String fmt = switch (bucket) { case "YYYY" -> "YYYY"; case "MM" -> "YYYY-MM"; default -> "YYYY-MM-DD"; };
        String dateExpr = "TRUNC(h.invoice_date,'" + bucket + "')";
        return points("SELECT TO_CHAR(" + dateExpr + ",'" + fmt + "'), NVL(SUM(h.total_payble_amount),0)"
                + " FROM sales h WHERE h.invoice_date IS NOT NULL AND " + DATE_FILTER + CUR_FILTER
                + " GROUP BY " + dateExpr + " ORDER BY " + dateExpr, f, true);
    }

    public List<Point> products(Filter f) throws SQLException {
        return points("SELECT NVL(d.item_name,'(sans nom)'), NVL(SUM(d.amount),0)"
                + " FROM sale_details d JOIN sales h ON h.order_id=d.order_id WHERE " + DATE_FILTER + CUR_FILTER
                + " GROUP BY d.item_id,d.item_name ORDER BY 2 DESC,1 FETCH FIRST 5 ROWS ONLY", f, true);
    }

    public List<Point> customers(Filter f) throws SQLException {
        return points("SELECT NVL(h.party_name,'(sans nom)'), NVL(SUM(h.total_payble_amount),0)"
                + " FROM sales h WHERE " + DATE_FILTER + CUR_FILTER
                + " GROUP BY h.party_id,h.party_name ORDER BY 2 DESC,1 FETCH FIRST 5 ROWS ONLY", f, true);
    }

    public enum Activity {
        SALES("sales","Ventes"), PURCHASES("purchases","Achats"),
        RETURN_SALES("sale_returns","Retours clients"), RETURN_PURCHASES("purchase_returns","Retours fournisseurs");
        final String table, label;
        Activity(String table, String label) { this.table=table; this.label=label; }
    }

    public Point count(Activity activity, Filter f) throws SQLException {
        // Document counts cover all currencies; monetary indicators never do.
        try (var ps = filtered("SELECT COUNT(*) FROM " + activity.table + " h WHERE " + DATE_FILTER, f, false);
             var rs = ps.executeQuery()) {
            rs.next();
            return new Point(activity.label, rs.getBigDecimal(1));
        }
    }

    public long activeProducts() throws SQLException {
        try (var ps = connection().prepareStatement("SELECT COUNT(*) FROM items WHERE active=1");
             var rs = ps.executeQuery()) { rs.next(); return rs.getLong(1); }
    }

    private List<Point> points(String sql, Filter f, boolean currency) throws SQLException {
        var result = new ArrayList<Point>();
        try (var ps = filtered(sql, f, currency); var rs = ps.executeQuery()) {
            while (rs.next()) result.add(new Point(rs.getString(1), rs.getBigDecimal(2)));
        }
        return List.copyOf(result);
    }
}
