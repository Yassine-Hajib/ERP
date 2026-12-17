package model;

import security.Permission;

public enum Role {
    ADMIN, CASHIER, STOCK;

    public boolean allows(Permission permission) {
        if (permission == null) return false;
        return switch (this) {
            case ADMIN -> true;
            case CASHIER -> permission == Permission.SALES;
            case STOCK -> permission == Permission.PURCHASES
                    || permission == Permission.PRODUCTS
                    || permission == Permission.STOCK;
        };
    }
}
