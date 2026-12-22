package controller;

import dao.StockDao;
import java.net.URL;
import java.sql.SQLException;
import java.util.List;
import java.util.ResourceBundle;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import model.StockItem;

/**
 * Écran Stock : affiche la quantité en stock de chaque produit.
 *
 * Le bouton "Stock" du menu principal cherche la vue /view/StockView.fxml :
 * dès que StockView.fxml + ce contrôleur existent, le bouton devient actif
 * tout seul (voir MainPanelController). Rien d'autre à modifier.
 */
public class StockController implements Initializable {

    @FXML private TextField textFieldSearch;
    @FXML private TableView<StockItem> tableViewStock;
    @FXML private TableColumn<StockItem, String> columnCode;
    @FXML private TableColumn<StockItem, String> columnName;
    @FXML private TableColumn<StockItem, Double> columnQuantity;
    @FXML private TableColumn<StockItem, Double> columnPurchasePrice;
    @FXML private TableColumn<StockItem, Double> columnStockValue;
    @FXML private TableColumn<StockItem, String> columnStatus;
    @FXML private Label labelNombreProduits;
    @FXML private Label labelTotalValeur;

    private final StockDao stockDao = new StockDao();

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        // Relier chaque colonne à une propriété de StockItem (getCode, getName, ...).
        columnCode.setCellValueFactory(new PropertyValueFactory<>("code"));
        columnName.setCellValueFactory(new PropertyValueFactory<>("name"));
        columnQuantity.setCellValueFactory(new PropertyValueFactory<>("quantity"));
        columnPurchasePrice.setCellValueFactory(new PropertyValueFactory<>("purchasePrice"));
        columnStockValue.setCellValueFactory(new PropertyValueFactory<>("stockValue"));
        columnStatus.setCellValueFactory(new PropertyValueFactory<>("status"));

        // Afficher les nombres proprement : quantité sans décimales inutiles,
        // prix et valeur avec 2 décimales, "-" quand le prix d'achat est inconnu.
        formaterQuantite(columnQuantity);
        formaterMontant(columnPurchasePrice);
        formaterMontant(columnStockValue);
        colorerEtat(columnStatus);

        chargerStock();
    }

    // Bouton "Rechercher" (et touche Entrée dans le champ de recherche).
    @FXML
    private void rechercher() {
        chargerStock();
    }

    // Bouton "Actualiser" : recharge tout, sans filtre.
    @FXML
    private void actualiser() {
        textFieldSearch.clear();
        chargerStock();
    }

    private void chargerStock() {
        try {
            List<StockItem> lignes = stockDao.listerStock(textFieldSearch.getText());
            tableViewStock.getItems().setAll(lignes);

            // Total de la valeur du stock affiché (produits sans prix d'achat ignorés).
            double total = 0;
            int sansPrix = 0;
            for (StockItem ligne : lignes) {
                if (ligne.getStockValue() == null) {
                    sansPrix++;
                } else {
                    total += ligne.getStockValue();
                }
            }
            labelNombreProduits.setText(lignes.size() + " produit(s)");
            String texteTotal = "Valeur totale du stock : " + formaterNombre(total);
            if (sansPrix > 0) {
                texteTotal += "  (" + sansPrix + " produit(s) sans prix d'achat, non comptés)";
            }
            labelTotalValeur.setText(texteTotal);
        } catch (SQLException ex) {
            Logger.getLogger(StockController.class.getName()).log(Level.SEVERE, null, ex);
            tableViewStock.getItems().clear();
            labelNombreProduits.setText("");
            labelTotalValeur.setText("");
            new Alert(Alert.AlertType.ERROR,
                    "Impossible de lire le stock.\nVérifiez qu'Oracle est démarré puis cliquez sur Actualiser.")
                    .showAndWait();
        }
    }

    // Quantité : 12 au lieu de 12.0, mais 2.5 reste 2.5. Alignée à droite.
    private void formaterQuantite(TableColumn<StockItem, Double> colonne) {
        colonne.setCellFactory(col -> new TableCell<StockItem, Double>() {
            @Override
            protected void updateItem(Double valeur, boolean vide) {
                super.updateItem(valeur, vide);
                setStyle("-fx-alignment: CENTER-RIGHT;");
                if (vide || valeur == null) {
                    setText(null);
                } else if (valeur == Math.floor(valeur)) {
                    setText(String.format("%,.0f", valeur));
                } else {
                    setText(String.format("%,.2f", valeur));
                }
            }
        });
    }

    // Montant : toujours 2 décimales, "-" si inconnu. Aligné à droite.
    private void formaterMontant(TableColumn<StockItem, Double> colonne) {
        colonne.setCellFactory(col -> new TableCell<StockItem, Double>() {
            @Override
            protected void updateItem(Double valeur, boolean vide) {
                super.updateItem(valeur, vide);
                setStyle("-fx-alignment: CENTER-RIGHT;");
                setText(vide || valeur == null ? (vide ? null : "-") : formaterNombre(valeur));
            }
        });
    }

    // État en couleur : vert = OK, orange = stock bas, rouge = négatif.
    private void colorerEtat(TableColumn<StockItem, String> colonne) {
        colonne.setCellFactory(col -> new TableCell<StockItem, String>() {
            @Override
            protected void updateItem(String etat, boolean vide) {
                super.updateItem(etat, vide);
                if (vide || etat == null) {
                    setText(null);
                    setStyle("");
                    return;
                }
                setText(etat);
                if (etat.equals("Négatif")) {
                    setStyle("-fx-alignment: CENTER; -fx-text-fill: #b3261e; -fx-font-weight: bold;");
                } else if (etat.equals("Stock bas")) {
                    setStyle("-fx-alignment: CENTER; -fx-text-fill: #e65100; -fx-font-weight: bold;");
                } else {
                    setStyle("-fx-alignment: CENTER; -fx-text-fill: #137333; -fx-font-weight: bold;");
                }
            }
        });
    }

    private String formaterNombre(double valeur) {
        return String.format("%,.2f", valeur);
    }
}
