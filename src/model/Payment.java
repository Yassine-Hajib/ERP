package model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * NOUVEAU (Anouar) : un encaissement client.
 *
 * C'est une simple classe de données : elle sert à afficher une ligne
 * de la table PAYMENTS dans le tableau de l'écran Encaissements.
 * Les noms des getters (getAmount, getMethod...) sont utilisés par
 * PropertyValueFactory dans PaymentsController.
 */
public class Payment {

    private long paymentId;
    private long saleId;
    private String partnerName;
    private BigDecimal amount;
    private String method;
    private LocalDate paidAt;
    private String reference;
    private String createdBy;

    public Payment() {
    }

    public Payment(long paymentId, long saleId, String partnerName, BigDecimal amount,
                   String method, LocalDate paidAt, String reference, String createdBy) {
        this.paymentId = paymentId;
        this.saleId = saleId;
        this.partnerName = partnerName;
        this.amount = amount;
        this.method = method;
        this.paidAt = paidAt;
        this.reference = reference;
        this.createdBy = createdBy;
    }

    public long getPaymentId() {
        return paymentId;
    }

    public void setPaymentId(long paymentId) {
        this.paymentId = paymentId;
    }

    public long getSaleId() {
        return saleId;
    }

    public void setSaleId(long saleId) {
        this.saleId = saleId;
    }

    public String getPartnerName() {
        return partnerName;
    }

    public void setPartnerName(String partnerName) {
        this.partnerName = partnerName;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getMethod() {
        return method;
    }

    public void setMethod(String method) {
        this.method = method;
    }

    public LocalDate getPaidAt() {
        return paidAt;
    }

    public void setPaidAt(LocalDate paidAt) {
        this.paidAt = paidAt;
    }

    public String getReference() {
        return reference;
    }

    public void setReference(String reference) {
        this.reference = reference;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }
}
