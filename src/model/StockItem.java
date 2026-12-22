package model;

/**
 * Une ligne de l'écran Stock : un produit et sa quantité en stock.
 *
 * Les données viennent de la vue Oracle V_STOCK (quantité) et de la table
 * ITEMS (prix d'achat). Voir dao.StockDao pour la requete.
 */
public class StockItem {

    // En dessous de ce seuil, le stock est considéré comme "bas".
    // Change ce nombre si tu veux un autre seuil d'alerte.
    public static final double SEUIL_STOCK_BAS = 5;

    private final String code;
    private final String name;
    private final double quantity;
    private final Double purchasePrice; // peut être null si le prix d'achat n'est pas renseigné
    private final Double stockValue;    // quantity * purchasePrice, ou null sans prix

    public StockItem(String code, String name, double quantity, Double purchasePrice) {
        this.code = code;
        this.name = name;
        this.quantity = quantity;
        this.purchasePrice = purchasePrice;
        if (purchasePrice == null) {
            this.stockValue = null;
        } else {
            this.stockValue = quantity * purchasePrice;
        }
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public double getQuantity() {
        return quantity;
    }

    public Double getPurchasePrice() {
        return purchasePrice;
    }

    public Double getStockValue() {
        return stockValue;
    }

    // Etat affiché dans le tableau, avec une couleur (voir StockController).
    public String getStatus() {
        if (quantity < 0) {
            return "Négatif";      // on a vendu plus que le stock : à corriger
        }
        if (quantity <= SEUIL_STOCK_BAS) {
            return "Stock bas";    // il faut recommander
        }
        return "OK";
    }
}
