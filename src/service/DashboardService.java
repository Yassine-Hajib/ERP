package service;

import dao.DashboardDao;
import dao.DashboardDao.Activity;
import model.DashboardData;
import model.DashboardData.*;
import security.Permission;
import security.SessionManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public final class DashboardService {
    private final DashboardDao dao = new DashboardDao();
    public List<Currency> currencies() throws SQLException {
        SessionManager.requirePermission(Permission.SALES);
        new UserManagementService().validateSession();
        return dao.currencies();
    }
    public DashboardData load(Filter filter) throws SQLException {
        SessionManager.requireAuthenticated();
        new UserManagementService().validateSession();
        boolean sales = SessionManager.hasPermission(Permission.SALES);
        boolean purchases = SessionManager.hasPermission(Permission.PURCHASES);
        boolean products = SessionManager.hasPermission(Permission.PRODUCTS);
        var activities = new ArrayList<Point>();
        if (sales) {
            if (filter.currency() == null) throw new IllegalArgumentException("Sélectionnez une devise.");
            activities.add(dao.count(Activity.SALES, filter));
            activities.add(dao.count(Activity.RETURN_SALES, filter));
        }
        if (purchases) {
            activities.add(dao.count(Activity.PURCHASES, filter));
            activities.add(dao.count(Activity.RETURN_PURCHASES, filter));
        }
        return new DashboardData(sales ? dao.sales(filter) : null,
                sales ? dao.trend(filter) : List.of(), List.copyOf(activities),
                sales ? dao.products(filter) : List.of(), sales ? dao.customers(filter) : List.of(),
                products ? dao.activeProducts() : null);
    }
}
