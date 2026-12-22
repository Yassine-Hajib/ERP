package model;

import security.Permission;

public enum Role {
    ADMIN, CASHIER, STOCK;

    public boolean allows(Permission permission) {
        if (permission == null) return false;
        return switch (this) {
            case ADMIN -> true;
            // NOUVEAU : le caissier encaisse aussi les paiements clients.
            case CASHIER -> permission == Permission.SALES
                    || permission == Permission.FINANCE;
            case STOCK -> permission == Permission.PURCHASES
                    || permission == Permission.PRODUCTS
                    || permission == Permission.STOCK;
        };
    }
}
