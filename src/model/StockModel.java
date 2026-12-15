package model;

public class StockModel {
    private long itemId;
    private String code;
    private String name;
    private String uom;
    private float purchasePrice;
    private float salePrice;
    private float quantity;
    private float stockValue;
    private String status;

    public StockModel(long itemId, String code, String name, String uom,
                      float purchasePrice, float salePrice, float quantity) {
        this.itemId = itemId;
        this.code = code;
        this.name = name;
        this.uom = uom;
        this.purchasePrice = purchasePrice;
        this.salePrice = salePrice;
        this.quantity = quantity;
        this.stockValue = (float) (Math.round((quantity * purchasePrice) * 100.0) / 100.0);
        if (quantity <= 0f) {
            this.status = "Rupture";
        } else if (quantity <= 5f) {
            this.status = "Stock faible";
        } else {
            this.status = "Disponible";
        }
    }

    public long getItemId() { return itemId; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getUom() { return uom; }
    public float getPurchasePrice() { return purchasePrice; }
    public float getSalePrice() { return salePrice; }
    public float getQuantity() { return quantity; }
    public float getStockValue() { return stockValue; }
    public String getStatus() { return status; }
}