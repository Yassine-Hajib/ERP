package controller;

import database.DbConnection;
import helper.AlertHelper;
import java.net.URL;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Alert;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import model.StockModel;

public class StockController implements Initializable {

    @FXML private TextField textFieldSearch;
    @FXML private CheckBox checkLowStockOnly;
    @FXML private TableView<StockModel> tableViewStock;
    @FXML private Label lblTotalItems;
    @FXML private Label lblLowStockCount;
    @FXML private Label lblTotalValuation;

    private final Connection con;
    private final ObservableList<StockModel> masterList = FXCollections.observableArrayList();
    private FilteredList<StockModel> filteredList;

    public StockController() {
        DbConnection dbc = DbConnection.getDatabaseConnection();
        con = dbc.getConnection();
    }

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        String rightCSS = "-fx-alignment: CENTER-RIGHT;";
        String centerCSS = "-fx-alignment: CENTER;";

        TableColumn<StockModel, String> colCode = new TableColumn<>("Code");
        colCode.setCellValueFactory(new PropertyValueFactory<>("code"));
        colCode.setPrefWidth(110);
        colCode.setStyle(centerCSS);

        TableColumn<StockModel, String> colName = new TableColumn<>("Article");
        colName.setCellValueFactory(new PropertyValueFactory<>("name"));
        colName.setPrefWidth(340);

        TableColumn<StockModel, String> colUom = new TableColumn<>("Unité");
        colUom.setCellValueFactory(new PropertyValueFactory<>("uom"));
        colUom.setPrefWidth(95);
        colUom.setStyle(centerCSS);

        TableColumn<StockModel, Float> colQty = new TableColumn<>("Stock Dispo");
        colQty.setCellValueFactory(new PropertyValueFactory<>("quantity"));
        colQty.setPrefWidth(115);
        colQty.setStyle(rightCSS + " -fx-font-weight: bold;");

        TableColumn<StockModel, Float> colBuy = new TableColumn<>("Prix Achat");
        colBuy.setCellValueFactory(new PropertyValueFactory<>("purchasePrice"));
        colBuy.setPrefWidth(115);
        colBuy.setStyle(rightCSS);

        TableColumn<StockModel, Float> colSell = new TableColumn<>("Prix Vente");
        colSell.setCellValueFactory(new PropertyValueFactory<>("salePrice"));
        colSell.setPrefWidth(115);
        colSell.setStyle(rightCSS);

        TableColumn<StockModel, Float> colVal = new TableColumn<>("Valeur Stock");
        colVal.setCellValueFactory(new PropertyValueFactory<>("stockValue"));
        colVal.setPrefWidth(130);
        colVal.setStyle(rightCSS);

        TableColumn<StockModel, String> colStatus = new TableColumn<>("Statut");
        colStatus.setCellValueFactory(new PropertyValueFactory<>("status"));
        colStatus.setPrefWidth(120);
        colStatus.setStyle(centerCSS);

        tableViewStock.getColumns().addAll(
                colCode, colName, colUom, colQty, colBuy, colSell, colVal, colStatus
        );

        tableViewStock.setRowFactory(tv -> new TableRow<StockModel>() {
            @Override
            protected void updateItem(StockModel item, boolean empty) {
                super.updateItem(item, empty);
                if (item == null || empty) {
                    setStyle("");
                } else if (item.getQuantity() <= 0f) {
                    setStyle("-fx-background-color: #fadbd8;");
                } else if (item.getQuantity() <= 5f) {
                    setStyle("-fx-background-color: #fcf3cf;");
                } else {
                    setStyle("");
                }
            }
        });

        filteredList = new FilteredList<>(masterList, p -> true);
        tableViewStock.setItems(filteredList);
        loadStockData();
    }

    @FXML
    public void loadStockData() {
        masterList.clear();
        String sql = "SELECT vs.item_id, vs.code, vs.name, NVL(u.name, 'Piece') AS uom, "
                + "NVL(i.purchase_price, 0) AS purchase_price, "
                + "COALESCE((SELECT ip.sale_price FROM item_prices ip WHERE ip.item_id = vs.item_id AND NVL(ip.status, 1) = 1 "
                + "ORDER BY ip.effective_from DESC NULLS LAST, ip.item_price_id DESC FETCH FIRST 1 ROWS ONLY), i.purchase_price, 0) AS sale_price, "
                + "NVL(vs.quantity, 0) AS quantity "
                + "FROM v_stock vs "
                + "JOIN items i ON vs.item_id = i.item_id "
                + "LEFT JOIN uoms u ON i.pack_unit_id = u.uom_id "
                + "WHERE NVL(vs.active, 1) = 1 "
                + "ORDER BY vs.code";

        double totalValuation = 0.0;
        int lowStockCount = 0;

        try (PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                StockModel row = new StockModel(
                        rs.getLong("item_id"),
                        rs.getString("code"),
                        rs.getString("name"),
                        rs.getString("uom"),
                        rs.getFloat("purchase_price"),
                        rs.getFloat("sale_price"),
                        rs.getFloat("quantity")
                );
                masterList.add(row);
                totalValuation += row.getStockValue();
                if (row.getQuantity() <= 5f) {
                    lowStockCount++;
                }
            }
            lblTotalItems.setText("Articles : " + masterList.size());
            lblLowStockCount.setText("Alertes stock : " + lowStockCount);
            lblTotalValuation.setText(String.format(Locale.US, "Valeur Stock : %.2f MAD", totalValuation));
            filterStock();
        } catch (SQLException ex) {
            Logger.getLogger(StockController.class.getName()).log(Level.SEVERE, null, ex);
            if (tableViewStock.getScene() != null) {
                AlertHelper.showAlert(Alert.AlertType.ERROR, tableViewStock.getScene().getWindow(),
                        "Erreur Oracle", ex.getMessage());
            }
        }
    }

    @FXML
    public void filterStock() {
        String keyword = textFieldSearch.getText() == null ? "" : textFieldSearch.getText().trim().toLowerCase();
        boolean lowOnly = checkLowStockOnly.isSelected();

        filteredList.setPredicate(item -> {
            if (lowOnly && item.getQuantity() > 5f) {
                return false;
            }
            if (keyword.isEmpty()) {
                return true;
            }
            return (item.getCode() != null && item.getCode().toLowerCase().contains(keyword))
                    || (item.getName() != null && item.getName().toLowerCase().contains(keyword));
        });
    }
}