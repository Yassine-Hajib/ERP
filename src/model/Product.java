package model;
public class Product {

    private long itemId;
    private String code;
    private String name;
    private long packUnitId;
    private String packUnitName;
    private int packSize = 1;
    private long standardUnitId;
    private String standardUnitName;
    private Double purchasePrice;   // nullable: reference price, not always known
    private Double salePrice;       // nullable: product may have no current price yet
    private boolean active = true;

    public Product() {
    }

    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public long getPackUnitId() { return packUnitId; }
    public void setPackUnitId(long packUnitId) { this.packUnitId = packUnitId; }

    public String getPackUnitName() { return packUnitName; }
    public void setPackUnitName(String packUnitName) { this.packUnitName = packUnitName; }

    public int getPackSize() { return packSize; }
    public void setPackSize(int packSize) { this.packSize = packSize; }

    public long getStandardUnitId() { return standardUnitId; }
    public void setStandardUnitId(long standardUnitId) { this.standardUnitId = standardUnitId; }

    public String getStandardUnitName() { return standardUnitName; }
    public void setStandardUnitName(String standardUnitName) { this.standardUnitName = standardUnitName; }

    public Double getPurchasePrice() { return purchasePrice; }
    public void setPurchasePrice(Double purchasePrice) { this.purchasePrice = purchasePrice; }

    public Double getSalePrice() { return salePrice; }
    public void setSalePrice(Double salePrice) { this.salePrice = salePrice; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    /** Used by the TableView status column. */
    public String getStatusText() { return active ? "Active" : "Inactive"; }
}