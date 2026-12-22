package model;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import security.Permission;

/**
 * Tests simples des droits par role.
 * Lancer avec : mvn test
 */
class RoleTest {

    @Test
    void adminPeutToutFaire() {
        assertTrue(Role.ADMIN.allows(Permission.PURCHASES));
        assertTrue(Role.ADMIN.allows(Permission.SALES));
        assertTrue(Role.ADMIN.allows(Permission.FINANCE));
        assertTrue(Role.ADMIN.allows(Permission.MANAGE_USERS));
    }

    @Test
    void caissierVendEtEncaisseMaisNeFaitPasLesAchats() {
        assertTrue(Role.CASHIER.allows(Permission.SALES));
        assertTrue(Role.CASHIER.allows(Permission.FINANCE));
        assertFalse(Role.CASHIER.allows(Permission.PURCHASES));
        assertFalse(Role.CASHIER.allows(Permission.MANAGE_USERS));
    }

    @Test
    void stockFaitLesAchatsEtLesProduitsMaisPasLesVentes() {
        assertTrue(Role.STOCK.allows(Permission.PURCHASES));
        assertTrue(Role.STOCK.allows(Permission.PRODUCTS));
        assertTrue(Role.STOCK.allows(Permission.STOCK));
        assertFalse(Role.STOCK.allows(Permission.SALES));
        assertFalse(Role.STOCK.allows(Permission.FINANCE));
    }
}
