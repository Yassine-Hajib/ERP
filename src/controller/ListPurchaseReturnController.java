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
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ResourceBundle;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Pagination;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import model.PurchaseReturnModel;

/**
 * FXML Controller class
 *
 * @author Ramesh Godara
 */
public class ListPurchaseReturnController implements Initializable {

    private Connection con;

//    @FXML
//    private TableView tableView;

    @FXML
    private Button deleteButton;

    @FXML
    private Pagination pagination;

    private final TableView<PurchaseReturnModel> tableView = createTable();
    private static final int rowsPerPage = 100;

    /**
     * Initializes the controller class.
     */
    @Override
    public void initialize(URL url, ResourceBundle rb) {
        DbConnection dbc = DbConnection.getDatabaseConnection();
        con = dbc.getConnection();
        // Le bouton Supprimer reste grisé tant qu'aucune ligne n'est sélectionnée.
        deleteButton.setDisable(true);
        tableView.getSelectionModel().selectedItemProperty().addListener(
                (observable, oldValue, newValue) -> deleteButton.setDisable(newValue == null));
        pagination.setPageFactory(this::createPage);

    }

    private Node createPage(int pageIndex) {
        this.createData(pageIndex);
        return tableView;
    }

    private void createData(int pageIndex) {
        tableView.getItems().clear();
        if (con == null) {
            return; // Oracle indisponible : la liste reste vide, pas de plantage
        }
        // Même requête qu'avant, mais avec des ? (PreparedStatement) au lieu de collér
        // les nombres dans le texte SQL : c'est plus sûr et plus lisible.
        String query = "SELECT * FROM ( SELECT a.*, rownum r__ FROM "
                + "( SELECT * FROM purchase_returns ORDER BY order_id DESC ) a "
                + "WHERE rownum < (? * ? + 1) ) WHERE r__ >= ((? - 1) * ? + 1)";
        try (PreparedStatement ps = con.prepareStatement(query)) {
            ps.setInt(1, pageIndex + 1);
            ps.setInt(2, rowsPerPage);
            ps.setInt(3, pageIndex + 1);
            ps.setInt(4, rowsPerPage);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    tableView.getItems().add(new PurchaseReturnModel(rs.getLong("order_id"), String.valueOf(rs.getDate("invoice_date")),
                            rs.getString("party_name"), rs.getFloat("total_quantity"), rs.getFloat("total_amount"),
                            rs.getFloat("other_amount"), rs.getFloat("total_payble_amount"), rs.getFloat("total_paid_amount"), rs.getFloat("total_due_amount")));
                }
            }
        } catch (SQLException ex) {
            Logger.getLogger(ListPurchaseReturnController.class.getName()).log(Level.SEVERE, null, ex);
        }
    }

    private TableView<PurchaseReturnModel> createTable() {

        TableView<PurchaseReturnModel> tableView = new TableView<>();

        String rightPositionCSS = "-fx-alignment: CENTER-RIGHT;";
        String centerPostionCSS = "-fx-alignment: CENTER;";

        TableColumn<PurchaseReturnModel, Long> columnInvoiceId = new TableColumn<>("N\u00b0 facture");
        columnInvoiceId.setCellValueFactory(new PropertyValueFactory<>("orderId"));

        TableColumn<PurchaseReturnModel, Long> columnInvoiceDate = new TableColumn<>("Date");
        columnInvoiceDate.setCellValueFactory(new PropertyValueFactory<>("invoiceDate"));

        TableColumn<PurchaseReturnModel, Long> columnPartyName = new TableColumn<>("Fournisseur");
        columnPartyName.setCellValueFactory(new PropertyValueFactory<>("partyName"));

        TableColumn<PurchaseReturnModel, Long> columnTotalQuantity = new TableColumn<>("Quantité");
        columnTotalQuantity.setCellValueFactory(new PropertyValueFactory<>("totalQuantity"));
        columnTotalQuantity.setStyle(rightPositionCSS);

        TableColumn<PurchaseReturnModel, Long> columnTotalAmount = new TableColumn<>("Total");
        columnTotalAmount.setCellValueFactory(new PropertyValueFactory<>("totalAmount"));
        columnTotalAmount.setStyle(rightPositionCSS);

        TableColumn<PurchaseReturnModel, Long> columnOtherAmount = new TableColumn<>("Autre montant");
        columnOtherAmount.setCellValueFactory(new PropertyValueFactory<>("otherAmount"));
        columnOtherAmount.setStyle(rightPositionCSS);

        TableColumn<PurchaseReturnModel, Long> columnTotalPaybleAmount = new TableColumn<>("À payer");
        columnTotalPaybleAmount.setCellValueFactory(new PropertyValueFactory<>("totalPaybleAmount"));
        columnTotalPaybleAmount.setStyle(rightPositionCSS);

        TableColumn<PurchaseReturnModel, Long> columnTotalPaidAmount = new TableColumn<>("Payé");
        columnTotalPaidAmount.setCellValueFactory(new PropertyValueFactory<>("totalPaidAmount"));
        columnTotalPaidAmount.setStyle(rightPositionCSS);

        TableColumn<PurchaseReturnModel, Long> columnTotalDueAmount = new TableColumn<>("Reste dû");
        columnTotalDueAmount.setCellValueFactory(new PropertyValueFactory<>("totalDueAmount"));
        columnTotalDueAmount.setStyle(rightPositionCSS);

        tableView.getColumns().addAll(columnInvoiceId, columnInvoiceDate, columnPartyName, columnTotalQuantity,
                columnTotalAmount, columnOtherAmount, columnTotalPaybleAmount, columnTotalPaidAmount, columnTotalDueAmount);

        return tableView;
    }

    @FXML
    public void viewInvoice(ActionEvent event) {
        // Vérifier la selection avant de l'utiliser (avant : plantage si aucune ligne).
        PurchaseReturnModel selected = tableView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            new Alert(Alert.AlertType.WARNING, "Sélectionnez d'abord une ligne.").showAndWait();
            return;
        }
        long orderId = selected.getOrderId();
        EditPurchaseReturnController.orderId = orderId;
        Scene scene = (Scene) ((Node) event.getSource()).getScene();
        Parent parent;
        try {
            parent = FXMLLoader.load(getClass().getResource("/view/EditPurchaseReturnView.fxml"));
            BorderPane borderPane = (BorderPane) scene.lookup("#borderPane");
            borderPane.setCenter(parent);
        } catch (IOException ex) {
            Logger.getLogger(ListPurchaseReturnController.class.getName()).log(Level.SEVERE, null, ex);
        }
    }

    @FXML
    private void deleteInvoice(ActionEvent event) {
        // 1) Vérifier qu'une ligne est sélectionnée (avant : plantage si aucune ligne).
        PurchaseReturnModel selected = tableView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            new Alert(Alert.AlertType.WARNING, "Sélectionnez d'abord le retour fournisseur à supprimer.").showAndWait();
            return;
        }
        long orderId = selected.getOrderId();

        // 2) Demander confirmation, en français.
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                "Supprimer définitivement le retour fournisseur n\u00b0 " + orderId + " et toutes ses lignes ?\n"
                        + "Le stock sera recalculé sans ce document.",
                ButtonType.OK, ButtonType.CANCEL);
        confirmation.setTitle("Confirmation");
        confirmation.setHeaderText(null);
        confirmation.initOwner(deleteButton.getScene().getWindow());
        if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return; // l'utilisateur a annulé : on ne touche à rien
        }

        // 3) Supprimer dans UNE transaction : d'abord les lignes, puis l'en-tête.
        //    Si une étape échoue, rollback = rien n'est supprimé (pas de lignes orphelines).
        if (con == null) {
            new Alert(Alert.AlertType.ERROR,
                    "Connexion Oracle indisponible. Démarrez Oracle puis réessayez.").showAndWait();
            return;
        }
        try {
            con.setAutoCommit(false); // début de la transaction

            // Verrouiller l'en-tête pendant la suppression (comme dans les Ventes).
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT order_id FROM purchase_returns WHERE order_id = ? FOR UPDATE")) {
                ps.setLong(1, orderId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new SQLException("Document introuvable : " + orderId);
                    }
                }
            }

            // a) Supprimer les lignes du document.
            try (PreparedStatement ps = con.prepareStatement(
                    "DELETE FROM purchase_return_details WHERE order_id = ?")) {
                ps.setLong(1, orderId);
                ps.executeUpdate();
            }

            // b) Supprimer l'en-tête. On vérifie qu'exactement 1 ligne est supprimée.
            try (PreparedStatement ps = con.prepareStatement(
                    "DELETE FROM purchase_returns WHERE order_id = ?")) {
                ps.setLong(1, orderId);
                if (ps.executeUpdate() != 1) {
                    throw new SQLException("Suppression incomplète du document " + orderId);
                }
            }

            con.commit(); // tout a réussi : on valide
        } catch (SQLException ex) {
            // En cas d'erreur, on annule tout ce qui a été fait dans la transaction.
            try {
                con.rollback();
            } catch (SQLException rollbackEx) {
                Logger.getLogger(ListPurchaseReturnController.class.getName())
                        .log(Level.SEVERE, null, rollbackEx);
            }
            Logger.getLogger(ListPurchaseReturnController.class.getName())
                    .log(Level.SEVERE, null, ex);
            new Alert(Alert.AlertType.ERROR,
                    "Suppression impossible. Rien n'a été supprimé.\n"
                            + "Vérifiez Oracle puis réessayez.").showAndWait();
            return;
        } finally {
            // Toujours remettre la connexion en mode normal pour les autres écrans.
            try {
                con.setAutoCommit(true);
            } catch (SQLException ignored) {
            }
        }

        // 4) Recharger la liste depuis Oracle (et revenir d'une page si elle devient vide).
        int page = pagination.getCurrentPageIndex();
        createData(page);
        if (tableView.getItems().isEmpty() && page > 0) {
            pagination.setCurrentPageIndex(page - 1);
        }
        new Alert(Alert.AlertType.INFORMATION,
                "Retour fournisseur n\u00b0 " + orderId + " supprimé avec ses lignes.").showAndWait();
    }
}
