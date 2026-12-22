/*
 * Adapted from Store POS by Ramesh Godara (MIT).
 * ERP - Sales returns. See LICENSE-Store-POS.txt.
 */
package controller;

import java.math.BigDecimal;
import java.net.URL;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ResourceBundle;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;

/** Edit the existing header and replace its details in one transaction. */
public class EditSalesReturnController extends AddSalesReturnController {
    private long loadedId;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        super.initialize(url, rb);
        buttonSave.setDisable(true);
    }

    public void viewInvoice(long id) throws SQLException {
        if (!databaseReady) throw new SQLException("Catalogue Oracle indisponible.");
        if (id <= 0) throw new SQLException("Identifiant du retour invalide.");
        loadedId = 0;
        buttonSave.setDisable(true);
        super.clearWholeForm();
        Connection con = connection();
        try (PreparedStatement ps = con.prepareStatement("SELECT * FROM sale_returns WHERE order_id=?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("Retour introuvable : " + id);
                java.sql.Date invoiceDate = rs.getDate("invoice_date");
                date.setValue(invoiceDate == null ? null : invoiceDate.toLocalDate());
                textFieldParty.setText(rs.getString("party_name") == null ? "" : rs.getString("party_name"));
                textFieldContact.setText(rs.getString("party_contact") == null ? "" : rs.getString("party_contact"));
                textFieldRemarks.setText(rs.getString("remarks") == null ? "" : rs.getString("remarks"));
                textFieldTotalOther.setText(format(rs.getBigDecimal("other_amount")));
                textFieldTotalPaidAmount.setText(format(rs.getBigDecimal("total_paid_amount")));
            }
        }
        try (PreparedStatement ps = con.prepareStatement("""
                SELECT item_id,item_name,uom,location,quantity,price,amount
                FROM sale_return_details WHERE order_id=?
                """)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BigDecimal qty = rs.getBigDecimal("quantity");
                    BigDecimal price = rs.getBigDecimal("price");
                    BigDecimal amount = rs.getBigDecimal("amount");
                    if (qty == null || price == null) throw new SQLException("Ligne existante incomplete.");
                    // Les anciennes lignes peuvent ne pas avoir d'emplacement : il doit etre renseigne avant sauvegarde.
                    tableViewItem.getItems().add(new ReturnLine(rs.getLong("item_id"),
                            rs.getString("item_name"), rs.getString("uom"), rs.getString("location"),
                            qty, price, amount == null ? money(qty.multiply(price)) : amount));
                }
            }
        }
        loadedId = id;
        calculateTotalAmount();
        buttonSave.setDisable(false);
    }

    @Override
    @FXML public void save() {
        if (buttonSave.isDisabled() || loadedId <= 0) return;
        try {
            Document doc = formDocument();
            long id = loadedId;
            transaction(con -> {
                lockReturn(con, id);
                validateReturnQuantities(con, doc, id);
                writeHeader(con, id, doc, true);
                deleteDetails(con, id);
                writeDetails(con, id, doc.lines());
                return null;
            });
            showAlert(Alert.AlertType.INFORMATION, "Retour modifie", "Retour client n° " + id + " mis a jour.");
            clearHeaderForm();
            calculateTotalAmount();
            printReceipt(id, doc);
        } catch (IllegalArgumentException ex) {
            showAlert(Alert.AlertType.WARNING, "Validation", ex.getMessage());
        } catch (SQLException | RuntimeException ex) {
            showError("Impossible de modifier le retour. Verifiez la base avant de reessayer.", ex);
        }
    }

    @Override
    @FXML public void clearWholeForm() {
        if (loadedId <= 0) {
            super.clearWholeForm();
            return;
        }
        long id = loadedId;
        try {
            viewInvoice(id);
        } catch (SQLException ex) {
            showError("Impossible de recharger le retour.", ex);
        }
    }
}
