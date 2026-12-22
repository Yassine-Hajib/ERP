/*
 * Adapted from Store POS by Ramesh Godara (MIT).
 * ERP - Sales returns. See LICENSE-Store-POS.txt.
 */
package model;

import java.math.BigDecimal;

public class SalesReturnModel {
    private long orderId;
    private String invoiceDate;
    private String partyName;
    private BigDecimal totalQuantity = BigDecimal.ZERO;
    private BigDecimal totalAmount = BigDecimal.ZERO;
    private BigDecimal otherAmount = BigDecimal.ZERO;
    private BigDecimal totalPaybleAmount = BigDecimal.ZERO;
    private BigDecimal totalPaidAmount = BigDecimal.ZERO;
    private BigDecimal totalDueAmount = BigDecimal.ZERO;

    public SalesReturnModel() {}

    public SalesReturnModel(long orderId, String invoiceDate, String partyName, float totalQuantity, float totalAmount, float otherAmount, float totalPaybleAmount, float totalPaidAmount, float totalDueAmount) {
        this(orderId, invoiceDate, partyName,
                fromFloat(totalQuantity), fromFloat(totalAmount), fromFloat(otherAmount), fromFloat(totalPaybleAmount), fromFloat(totalPaidAmount), fromFloat(totalDueAmount));
    }

    public SalesReturnModel(long orderId, String invoiceDate, String partyName, BigDecimal totalQuantity, BigDecimal totalAmount, BigDecimal otherAmount, BigDecimal totalPaybleAmount, BigDecimal totalPaidAmount, BigDecimal totalDueAmount) {
        this.orderId = orderId;
        this.invoiceDate = invoiceDate;
        this.partyName = partyName;
        this.totalQuantity = zeroIfNull(totalQuantity);
        this.totalAmount = zeroIfNull(totalAmount);
        this.otherAmount = zeroIfNull(otherAmount);
        this.totalPaybleAmount = zeroIfNull(totalPaybleAmount);
        this.totalPaidAmount = zeroIfNull(totalPaidAmount);
        this.totalDueAmount = zeroIfNull(totalDueAmount);
    }

    private static BigDecimal fromFloat(float value) { return new BigDecimal(Float.toString(value)); }
    private static BigDecimal zeroIfNull(BigDecimal value) { return value == null ? BigDecimal.ZERO : value; }
    public long getOrderId() { return orderId; }
    public void setOrderId(long value) { orderId = value; }
    public String getInvoiceDate() { return invoiceDate; }
    public void setInvoiceDate(String value) { invoiceDate = value; }
    public String getPartyName() { return partyName; }
    public void setPartyName(String value) { partyName = value; }

    public float getTotalQuantity() { return totalQuantity.floatValue(); }
    public BigDecimal getTotalQuantityExact() { return totalQuantity; }
    public void setTotalQuantity(float value) { totalQuantity = fromFloat(value); }

    public float getTotalAmount() { return totalAmount.floatValue(); }
    public BigDecimal getTotalAmountExact() { return totalAmount; }
    public void setTotalAmount(float value) { totalAmount = fromFloat(value); }

    public float getOtherAmount() { return otherAmount.floatValue(); }
    public BigDecimal getOtherAmountExact() { return otherAmount; }
    public void setOtherAmount(float value) { otherAmount = fromFloat(value); }

    public float getTotalPaybleAmount() { return totalPaybleAmount.floatValue(); }
    public BigDecimal getTotalPaybleAmountExact() { return totalPaybleAmount; }
    public void setTotalPaybleAmount(float value) { totalPaybleAmount = fromFloat(value); }

    public float getTotalPaidAmount() { return totalPaidAmount.floatValue(); }
    public BigDecimal getTotalPaidAmountExact() { return totalPaidAmount; }
    public void setTotalPaidAmount(float value) { totalPaidAmount = fromFloat(value); }

    public float getTotalDueAmount() { return totalDueAmount.floatValue(); }
    public BigDecimal getTotalDueAmountExact() { return totalDueAmount; }
    public void setTotalDueAmount(float value) { totalDueAmount = fromFloat(value); }
}
