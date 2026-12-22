package model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/**
 * Tests simples de l'ecran Stock (valeur et etat).
 * Lancer avec : mvn test
 */
class StockItemTest {

    @Test
    void valeurDuStockEgaleQuantiteFoisPrixAchat() {
        StockItem item = new StockItem("CODE1", "Produit test", 10, 2.5);
        assertEquals(25.0, item.getStockValue());
    }

    @Test
    void sansPrixAchatLaValeurEstInconnue() {
        StockItem item = new StockItem("CODE1", "Produit test", 10, null);
        assertNull(item.getStockValue());
    }

    @Test
    void etatOkQuandLeStockEstSuffisant() {
        StockItem item = new StockItem("CODE1", "Produit test", 20, 1.0);
        assertEquals("OK", item.getStatus());
    }

    @Test
    void etatStockBasQuandIlRestePeu() {
        StockItem item = new StockItem("CODE1", "Produit test", 3, 1.0);
        assertEquals("Stock bas", item.getStatus());
    }

    @Test
    void etatNegatifQuandOnAVenduPlusQueLeStock() {
        StockItem item = new StockItem("CODE1", "Produit test", -2, 1.0);
        assertEquals("Négatif", item.getStatus());
    }
}
