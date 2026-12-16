/*
 * Adapted from Store POS by Ramesh Godara (MIT).
 * ERP - Sales returns. See LICENSE-Store-POS.txt.
 */
package controller;

import java.io.IOException;
import java.net.URL;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Pagination;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.BorderPane;
import javafx.stage.Window;
import model.SalesReturnModel;

/** Pagination, ouverture et suppression atomique des retours clients. */
public class ListSalesReturnController implements Initializable {
    private static final Logger LOG = Logger.getLogger(ListSalesReturnController.class.getName());
    private static final int PAGE_SIZE = 100;
    @FXML private Button deleteButton;
    @FXML private Button viewButton;
    @FXML private Pagination pagination;
    private TableView<SalesReturnModel> tableView;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        refresh();
    }

    private void refresh() {
        int current = pagination.getCurrentPageIndex();
        int pages = 1;
        try (PreparedStatement ps = AddSalesReturnController.connection().prepareStatement(
                "SELECT COUNT(*) FROM sale_returns"); ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                long count = rs.getLong(1);
                pages = (int) Math.min(Integer.MAX_VALUE, Math.max(1L, (count + PAGE_SIZE - 1L) / PAGE_SIZE));
            }
        } catch (SQLException | RuntimeException ex) {
            // La page affiche elle-meme un message si la connexion est indisponible.
            LOG.log(Level.WARNING, "Impossible de compter les retours.", ex);
        }
        pagination.setPageCount(pages);
        pagination.setCurrentPageIndex(Math.min(current, pages - 1));
        pagination.setPageFactory(index -> createPage(index));
    }

    private Node createPage(int pageIndex) {
        TableView<SalesReturnModel> table = new TableView<>();
        tableView = table;
        table.getColumns().setAll(List.of(
                column("Order Id", SalesReturnModel::getOrderId),
                column("Invoice Date", SalesReturnModel::getInvoiceDate),
                column("Party", SalesReturnModel::getPartyName),
                column("Quantity", SalesReturnModel::getTotalQuantityExact),
                column("Total Amount", SalesReturnModel::getTotalAmountExact),
                column("Other Amount", SalesReturnModel::getOtherAmountExact),
                column("Payable Amount", SalesReturnModel::getTotalPaybleAmountExact),
                column("Paid Amount", SalesReturnModel::getTotalPaidAmountExact),
                column("Due Amount", SalesReturnModel::getTotalDueAmountExact)
        ));
        table.getColumns().get(2).setPrefWidth(195);
        table.getSelectionModel().selectedItemProperty().addListener((obs, old, item) -> {
            if (table == tableView) {
                viewButton.setDisable(item == null);
                deleteButton.setDisable(item == null);
            }
        });
        viewButton.setDisable(true);
        deleteButton.setDisable(true);
        try {
            Connection con = AddSalesReturnController.connection();
            try (PreparedStatement ps = con.prepareStatement("""
                    SELECT order_id,invoice_date,party_name,total_quantity,total_amount,other_amount,
                           total_payble_amount,total_paid_amount,total_due_amount
                    FROM sale_returns ORDER BY order_id DESC
                    OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
                    """)) {
                ps.setLong(1, (long) pageIndex * PAGE_SIZE);
                ps.setInt(2, PAGE_SIZE);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        java.sql.Date date = rs.getDate("invoice_date");
                        table.getItems().add(new SalesReturnModel(rs.getLong("order_id"),
                                date == null ? "" : date.toLocalDate().toString(), rs.getString("party_name"),
                                rs.getBigDecimal("total_quantity"), rs.getBigDecimal("total_amount"),
                                rs.getBigDecimal("other_amount"), rs.getBigDecimal("total_payble_amount"),
                                rs.getBigDecimal("total_paid_amount"), rs.getBigDecimal("total_due_amount")));
                    }
                }
            }
        } catch (SQLException | RuntimeException ex) {
            table.setPlaceholder(new javafx.scene.control.Label("Lecture impossible : verifiez Oracle."));
            LOG.log(Level.SEVERE, "Lecture des retours impossible.", ex);
        }
        return table;
    }

    private static <T> TableColumn<SalesReturnModel, T> column(String title, Function<SalesReturnModel, T> f) {
        TableColumn<SalesReturnModel, T> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(f.apply(cell.getValue())));
        return column;
    }

    private SalesReturnModel selected() {
        return tableView == null ? null : tableView.getSelectionModel().getSelectedItem();
    }

    @FXML public void viewInvoice(ActionEvent event) {
        SalesReturnModel row = selected();
        if (row == null) {
            alert(Alert.AlertType.WARNING, "Selectionnez d'abord un retour.");
            return;
        }
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/EditSalesReturnView.fxml"));
            Parent page = loader.load();
            EditSalesReturnController controller = loader.getController();
            controller.viewInvoice(row.getOrderId());
            Node source = (Node) event.getSource();
            Node destination = source.getScene().lookup("#borderPane");
            if (!(destination instanceof BorderPane border)) {
                alert(Alert.AlertType.ERROR, "Conteneur principal #borderPane introuvable.");
                return;
            }
            border.setCenter(page);
        } catch (IOException | SQLException | RuntimeException ex) {
            error("Impossible d'ouvrir le retour.", ex);
        }
    }

    @FXML private void deleteInvoice(ActionEvent event) {
        SalesReturnModel row = selected();
        if (row == null) {
            alert(Alert.AlertType.WARNING, "Selectionnez d'abord un retour.");
            return;
        }
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION);
        Window owner = owner();
        if (owner != null) confirmation.initOwner(owner);
        confirmation.setTitle("ERP - Confirmation");
        confirmation.setHeaderText("Supprimer le retour n° " + row.getOrderId() + " ?");
        confirmation.setContentText("Cette operation retire aussi ses lignes. Verifiez l'impact sur le stock.");
        if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        try {
            AddSalesReturnController.transaction(con -> {
                AddSalesReturnController.lockReturn(con, row.getOrderId());
                AddSalesReturnController.deleteDetails(con, row.getOrderId());
                try (PreparedStatement ps = con.prepareStatement("DELETE FROM sale_returns WHERE order_id=?")) {
                    ps.setLong(1, row.getOrderId());
                    if (ps.executeUpdate() != 1) throw new SQLException("Suppression impossible.");
                }
                return null;
            });
            refresh();
            alert(Alert.AlertType.INFORMATION, "Retour supprime.");
        } catch (SQLException | RuntimeException ex) {
            error("Impossible de supprimer le retour.", ex);
        }
    }

    private Window owner() {
        return pagination.getScene() == null ? null : pagination.getScene().getWindow();
    }

    private void alert(Alert.AlertType type, String message) {
        Alert alert = new Alert(type);
        if (owner() != null) alert.initOwner(owner());
        alert.setTitle("ERP");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void error(String message, Exception ex) {
        LOG.log(Level.SEVERE, message, ex);
        alert(Alert.AlertType.ERROR, message + "\n" + (ex.getMessage() == null ? "" : ex.getMessage()));
    }
}
