/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package controller;

import database.DbConnection;
import java.io.IOException;
import java.net.URL;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.PreparedStatement;
import javafx.scene.control.ButtonType;
import java.util.ResourceBundle;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Pagination;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import model.SalesModel;

/**
 * FXML Controller class
 *
 * @author Ramesh Godara
 */
public class ListSalesController implements Initializable {

    private Connection con;

//    @FXML
//    private TableView tableView;

    @FXML
    private Button deleteButton;

    @FXML
    private Pagination pagination;

    private final TableView<SalesModel> tableView = createTable();
    private static final int rowsPerPage = 100;

    /**
     * Initializes the controller class.
     */
    @Override
    public void initialize(URL url, ResourceBundle rb) {
        DbConnection dbc = DbConnection.getDatabaseConnection();
        con = dbc.getConnection();
        refreshPageCount();
        pagination.setPageFactory(this::createPage);

    }

    private Node createPage(int pageIndex) {
        this.createData(pageIndex);
        return tableView;
    }

    private void refreshPageCount() {
        if (con == null) return;
        try (PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM sales"); ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                int pages = (int) Math.max(1, (rs.getLong(1) + rowsPerPage - 1) / rowsPerPage);
                pagination.setPageCount(pages);
                if (pagination.getCurrentPageIndex() >= pages) pagination.setCurrentPageIndex(pages - 1);
            }
        } catch (SQLException ex) { reportError("Nombre de ventes", ex); }
    }

    private void createData(int pageIndex) {
        tableView.getItems().clear();
        if (con == null) return;
        String sql = "SELECT * FROM sales ORDER BY order_id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setLong(1, (long) pageIndex * rowsPerPage);
            ps.setInt(2, rowsPerPage);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) tableView.getItems().add(new SalesModel(rs.getLong("order_id"), String.valueOf(rs.getDate("invoice_date")),
                        rs.getString("party_name"), rs.getString("currency"), rs.getFloat("taux"), rs.getFloat("total_quantity"), rs.getFloat("total_amount"),
                        rs.getFloat("other_amount"), rs.getFloat("total_payble_amount"), rs.getFloat("total_paid_amount"), rs.getFloat("total_due_amount")));
            }
        } catch (SQLException ex) { reportError("Chargement des ventes", ex); }
    }

    private TableView<SalesModel> createTable() {

        TableView<SalesModel> tableView = new TableView<>();

        String rightPositionCSS = "-fx-alignment: CENTER-RIGHT;";
        String centerPostionCSS = "-fx-alignment: CENTER;";

        TableColumn<SalesModel, Long> columnInvoiceId = new TableColumn<>("Order Id");
        columnInvoiceId.setCellValueFactory(new PropertyValueFactory<>("orderId"));

        TableColumn<SalesModel, String> columnInvoiceDate = new TableColumn<>("Invoice Date");
        columnInvoiceDate.setCellValueFactory(new PropertyValueFactory<>("invoiceDate"));

        TableColumn<SalesModel, String> columnPartyName = new TableColumn<>("Party");
        columnPartyName.setCellValueFactory(new PropertyValueFactory<>("partyName"));

        TableColumn<SalesModel, String> columnCurrency = new TableColumn<>("Currency");
        columnCurrency.setCellValueFactory(new PropertyValueFactory<>("currency"));

        TableColumn<SalesModel, Float> columnTaux = new TableColumn<>("Taux");
        columnTaux.setCellValueFactory(new PropertyValueFactory<>("taux"));

        TableColumn<SalesModel, Float> columnTotalQuantity = new TableColumn<>("Quantity");
        columnTotalQuantity.setCellValueFactory(new PropertyValueFactory<>("totalQuantity"));
        columnTotalQuantity.setStyle(rightPositionCSS);

        TableColumn<SalesModel, Float> columnTotalAmount = new TableColumn<>("Total Amount");
        columnTotalAmount.setCellValueFactory(new PropertyValueFactory<>("totalAmount"));
        columnTotalAmount.setStyle(rightPositionCSS);

        TableColumn<SalesModel, Float> columnOtherAmount = new TableColumn<>("Other Amount");
        columnOtherAmount.setCellValueFactory(new PropertyValueFactory<>("otherAmount"));
        columnOtherAmount.setStyle(rightPositionCSS);

        TableColumn<SalesModel, Float> columnTotalPaybleAmount = new TableColumn<>("Payble Amount");
        columnTotalPaybleAmount.setCellValueFactory(new PropertyValueFactory<>("totalPaybleAmount"));
        columnTotalPaybleAmount.setStyle(rightPositionCSS);

        TableColumn<SalesModel, Float> columnTotalPaidAmount = new TableColumn<>("Paid Amount");
        columnTotalPaidAmount.setCellValueFactory(new PropertyValueFactory<>("totalPaidAmount"));
        columnTotalPaidAmount.setStyle(rightPositionCSS);

        TableColumn<SalesModel, Float> columnTotalDueAmount = new TableColumn<>("Due Amount");
        columnTotalDueAmount.setCellValueFactory(new PropertyValueFactory<>("totalDueAmount"));
        columnTotalDueAmount.setStyle(rightPositionCSS);

        tableView.getColumns().addAll(columnInvoiceId, columnInvoiceDate, columnPartyName, columnCurrency, columnTaux, columnTotalQuantity,
                columnTotalAmount, columnOtherAmount, columnTotalPaybleAmount, columnTotalPaidAmount, columnTotalDueAmount);

        return tableView;
    }

    @FXML
    public void viewInvoice(ActionEvent event) {
        SalesModel selected = tableView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            new Alert(Alert.AlertType.WARNING, "Sélectionnez une vente.").showAndWait(); return;
        }
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/EditSalesView.fxml"));
            Parent parent = loader.load();
            EditSalesController controller = loader.getController();
            controller.viewInvoice(selected.getOrderId());
            Scene scene = ((Node) event.getSource()).getScene();
            BorderPane panel = (BorderPane) scene.lookup("#borderPane");
            if (panel == null) throw new IOException("Dashboard introuvable.");
            panel.setCenter(parent);
        } catch (IOException | SQLException | RuntimeException ex) { reportError("Ouverture de la vente", ex); }
    }

    @FXML
    private void deleteInvoice(ActionEvent event) {
        SalesModel selected = tableView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            new Alert(Alert.AlertType.WARNING, "Sélectionnez une vente.").showAndWait(); return;
        }
        long id = selected.getOrderId();
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Supprimer définitivement la vente " + id + " et toutes ses lignes ? Test sur base locale uniquement.",
                ButtonType.OK, ButtonType.CANCEL);
        confirm.initOwner(deleteButton.getScene().getWindow());
        if (confirm.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        try {
            inTransaction(() -> {
                // Lock the header before deleting its children, just as edit locks it via UPDATE.
                try (PreparedStatement ps = con.prepareStatement("SELECT order_id FROM sales WHERE order_id=? FOR UPDATE")) {
                    ps.setLong(1, id);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next() || rs.next()) throw new SQLException("Vente absente ou identifiant non unique.");
                    }
                }
                try (PreparedStatement ps = con.prepareStatement("DELETE FROM sale_details WHERE order_id=?")) {
                    ps.setLong(1, id); ps.executeUpdate();
                }
                try (PreparedStatement ps = con.prepareStatement("DELETE FROM sales WHERE order_id=?")) {
                    ps.setLong(1, id);
                    if (ps.executeUpdate() != 1) throw new SQLException("Suppression incomplète.");
                }
                // Aucun retour n'est supprimé automatiquement : lien métier non défini.
            });
        } catch (SQLException | RuntimeException ex) {
            reportError("Suppression non confirmée : vérifiez Oracle avant de réessayer", ex); return;
        }
        refreshPageCount();
        createData(pagination.getCurrentPageIndex());
        new Alert(Alert.AlertType.INFORMATION, "Vente " + id + " et ses lignes supprimées.").showAndWait();
    }

    @FunctionalInterface
    private interface SqlWork { void run() throws SQLException; }

    private void inTransaction(SqlWork work) throws SQLException {
        if (con == null || con.isClosed() || !con.getAutoCommit())
            throw new SQLException("Connexion indisponible ou transaction déjà active.");
        con.setAutoCommit(false);
        boolean committed = false;
        try {
            work.run();
            con.commit();
            committed = true;
        } catch (SQLException | RuntimeException ex) {
            try { con.rollback(); }
            catch (SQLException rollbackError) {
                ex.addSuppressed(rollbackError);
                try { con.close(); } catch (SQLException closeError) { ex.addSuppressed(closeError); }
                throw ex;
            }
            try { con.setAutoCommit(true); }
            catch (SQLException restoreError) {
                ex.addSuppressed(restoreError);
                try { con.close(); } catch (SQLException closeError) { ex.addSuppressed(closeError); }
            }
            throw ex;
        }
        if (committed) {
            try { con.setAutoCommit(true); }
            catch (SQLException ex) {
                // The commit succeeded; do not tell the user to repeat the write.
                try { con.close(); } catch (SQLException closeError) { ex.addSuppressed(closeError); }
                ex.printStackTrace();
                new Alert(Alert.AlertType.WARNING, "Transaction enregistrée. Redémarrez ERP : connexion à réinitialiser.").showAndWait();
            }
        }
    }

    private void reportError(String title, Exception ex) {
        ex.printStackTrace();
        Alert alert = new Alert(Alert.AlertType.ERROR, String.valueOf(ex.getMessage()));
        alert.setHeaderText(title);
        alert.showAndWait();
    }
}
