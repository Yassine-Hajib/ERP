package controller;

import database.DbConnection;
import helper.AlertHelper;
import impl.org.controlsfx.autocompletion.AutoCompletionTextFieldBinding;
import impl.org.controlsfx.autocompletion.SuggestionProvider;
import java.io.IOException;
import java.net.URL;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import javafx.stage.Window;
import model.Item;
import org.controlsfx.control.textfield.AutoCompletionBinding;

public class EditSalesReturnController implements Initializable {

    @FXML private Label label;
    @FXML private TextField textFieldItem;
    @FXML private ComboBox<String> comboBoxUom;
    @FXML private TextField textFieldQty;
    @FXML private TextField textFieldPrice;
    @FXML private TextField textFieldAmount;
    @FXML private TableView<Item> tableViewItem;
    @FXML private ComboBox<String> comboBoxLocation;
    @FXML private TextField textFieldTotalQuantity;
    @FXML private TextField textFieldTotalAmount;
    @FXML private Button buttonSave;
    @FXML private TextField textFieldTotalOther;
    @FXML private TextField textFieldTotalPaybleAmount;
    @FXML private TextField textFieldTotalPaidAmount;
    @FXML private TextField textFieldTotalDueAmount;
    @FXML private TextField textFieldParty;
    @FXML private TextField textFieldContact;
    @FXML private TextField textFieldRemarks;
    @FXML private DatePicker date;

    private final Set<String> items = new HashSet<>();
    private final SuggestionProvider<String> provider = SuggestionProvider.create(items);
    private AutoCompletionBinding<String> autoCompleteBinding;

    private final Set<String> customers = new HashSet<>();
    private final SuggestionProvider<String> provider1 = SuggestionProvider.create(customers);
    private AutoCompletionBinding<String> autoCompleteBinding1;

    private final Connection con;
    private int selectedTableViewRow = 0;
    private long itemId;

    public static long orderId;

    public EditSalesReturnController() {
        DbConnection dbc = DbConnection.getDatabaseConnection();
        con = dbc.getConnection();
    }

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        String rightPositionCSS = "-fx-alignment: CENTER-RIGHT;";
        String centerPositionCSS = "-fx-alignment: CENTER;";

        autoCompleteBinding = new AutoCompletionTextFieldBinding<>(textFieldItem, provider);
        autoCompleteBinding.setOnAutoCompleted(e -> setUomAndPrice());

        autoCompleteBinding1 = new AutoCompletionTextFieldBinding<>(textFieldParty, provider1);
        autoCompleteBinding1.setOnAutoCompleted(e -> setCustomer());

        TableColumn<Item, Long> columnItemId = new TableColumn<>("Item ID");
        columnItemId.setCellValueFactory(new PropertyValueFactory<>("itemId"));
        columnItemId.setVisible(false);

        TableColumn<Item, String> columnItem = new TableColumn<>("Item");
        columnItem.setCellValueFactory(new PropertyValueFactory<>("item"));
        columnItem.setPrefWidth(400);

        TableColumn<Item, String> columnUom = new TableColumn<>("Uom");
        columnUom.setCellValueFactory(new PropertyValueFactory<>("uom"));

        TableColumn<Item, Float> columnQuantity = new TableColumn<>("Quantity");
        columnQuantity.setCellValueFactory(new PropertyValueFactory<>("quantity"));
        columnQuantity.setStyle(rightPositionCSS);

        TableColumn<Item, String> columnLocation = new TableColumn<>("Location");
        columnLocation.setCellValueFactory(new PropertyValueFactory<>("location"));
        columnLocation.setStyle(centerPositionCSS);

        TableColumn<Item, Float> columnPrice = new TableColumn<>("Price");
        columnPrice.setCellValueFactory(new PropertyValueFactory<>("price"));
        columnPrice.setStyle(rightPositionCSS);

        TableColumn<Item, Float> columnAmount = new TableColumn<>("Amount");
        columnAmount.setCellValueFactory(new PropertyValueFactory<>("amount"));
        columnAmount.setStyle(rightPositionCSS);

        tableViewItem.getColumns().addAll(
                columnItemId, columnItem, columnUom, columnQuantity, columnLocation, columnPrice, columnAmount
        );

        comboBoxLocation.getItems().setAll("Rack", "Depot", "Display");
        comboBoxLocation.getSelectionModel().select("Display");

        try {
            viewInvoice(orderId);
        } catch (SQLException ex) {
            Logger.getLogger(EditSalesReturnController.class.getName()).log(Level.SEVERE, null, ex);
        }
    }

    @FXML
    void searchItem() {
        String typedItem = textFieldItem.getText();
        if (typedItem == null || typedItem.trim().length() < 2) {
            return;
        }
        String cleanInput = typedItem.trim();
        boolean isNumeric = cleanInput.chars().allMatch(Character::isDigit);

        try {
            items.clear();
            if (isNumeric) {
                String exactSql = "SELECT name FROM items WHERE code = ? AND NVL(active, 1) = 1";
                try (PreparedStatement ps = con.prepareStatement(exactSql)) {
                    ps.setString(1, cleanInput);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            textFieldItem.setText(rs.getString("name"));
                            setUomAndPrice();
                            return;
                        }
                    }
                }
            }

            String likeSql = "SELECT name FROM items WHERE (UPPER(name) LIKE UPPER(?) OR code LIKE ?) AND NVL(active, 1) = 1 ORDER BY name";
            try (PreparedStatement ps = con.prepareStatement(likeSql)) {
                ps.setString(1, "%" + cleanInput + "%");
                ps.setString(2, "%" + cleanInput + "%");
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        items.add(rs.getString("name"));
                    }
                }
            }
            provider.clearSuggestions();
            provider.addPossibleSuggestions(new HashSet<>(items));
        } catch (SQLException ex) {
            Logger.getLogger(EditSalesReturnController.class.getName()).log(Level.SEVERE, null, ex);
        }
    }

    private float fetchUnitSalePrice(String itemName) throws SQLException {
        String query = "SELECT COALESCE("
                + "(SELECT ip.sale_price FROM item_prices ip WHERE ip.item_id = a.item_id AND NVL(ip.status, 1) = 1 "
                + "ORDER BY ip.effective_from DESC NULLS LAST, ip.item_price_id DESC FETCH FIRST 1 ROWS ONLY), "
                + "a.purchase_price, 0) AS sale_price "
                + "FROM items a WHERE a.name = ?";
        try (PreparedStatement ps = con.prepareStatement(query)) {
            ps.setString(1, itemName);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getFloat("sale_price") : 0f;
            }
        }
    }

    public void setUomAndPrice() {
        String pName = textFieldItem.getText();
        String query = "SELECT a.item_id, b.name AS pack_unit, c.name AS standard_unit "
                + "FROM items a "
                + "LEFT JOIN uoms b ON a.pack_unit_id = b.uom_id "
                + "LEFT JOIN uoms c ON a.standard_unit_id = c.uom_id "
                + "WHERE a.name = ?";
        try (PreparedStatement pstmt = con.prepareStatement(query)) {
            pstmt.setString(1, pName);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    items.clear();
                    comboBoxUom.getItems().clear();
                    String packUnit = rs.getString("pack_unit");
                    String stdUnit = rs.getString("standard_unit");
                    if (packUnit != null) comboBoxUom.getItems().add(packUnit);
                    if (stdUnit != null && !stdUnit.equals(packUnit)) comboBoxUom.getItems().add(stdUnit);
                    if (!comboBoxUom.getItems().isEmpty()) {
                        comboBoxUom.getSelectionModel().selectFirst();
                    }
                    itemId = rs.getLong("item_id");
                    textFieldPrice.setText(String.valueOf(fetchUnitSalePrice(pName)));
                    calculatePrice();
                } else {
                    comboBoxUom.getItems().clear();
                    textFieldPrice.clear();
                    itemId = 0;
                }
            }
        } catch (SQLException ex) {
            Logger.getLogger(EditSalesReturnController.class.getName()).log(Level.SEVERE, null, ex);
        }
    }

    public void setPrice() {
        String uom = comboBoxUom.getSelectionModel().getSelectedItem();
        if (uom == null) return;
        String query = "SELECT b.name AS pack_unit, NVL(a.pack_size, 1) AS pack_size "
                + "FROM items a LEFT JOIN uoms b ON a.pack_unit_id = b.uom_id WHERE a.name = ?";
        try (PreparedStatement pstmt = con.prepareStatement(query)) {
            pstmt.setString(1, textFieldItem.getText());
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    float basePrice = fetchUnitSalePrice(textFieldItem.getText());
                    int packSize = rs.getInt("pack_size");
                    float finalPrice = uom.equals(rs.getString("pack_unit")) || packSize <= 0
                            ? basePrice
                            : basePrice / packSize;
                    finalPrice = (float) (Math.round(finalPrice * 100) / 100.0);
                    textFieldPrice.setText(String.valueOf(finalPrice));
                    calculatePrice();
                }
            }
        } catch (SQLException ex) {
            Logger.getLogger(EditSalesReturnController.class.getName()).log(Level.SEVERE, null, ex);
        }
    }

    public void calculatePrice() {
        float qty = parseFloatOrZero(textFieldQty.getText());
        float amt = parseFloatOrZero(textFieldPrice.getText());
        float tot = (float) (Math.round((qty * amt) * 100) / 100.0);
        textFieldAmount.setText(tot > 0 ? String.valueOf(tot) : "");
    }

    public void addItemInTableView() {
        float qty = parseFloatOrZero(textFieldQty.getText());
        float price = parseFloatOrZero(textFieldPrice.getText());
        if (textFieldItem.getText().trim().isEmpty() || qty <= 0) {
            return;
        }
        float amount = (float) (Math.round((qty * price) * 100) / 100.0);
        String uom = comboBoxUom.getSelectionModel().getSelectedItem() != null
                ? comboBoxUom.getSelectionModel().getSelectedItem() : "Piece";
        String location = comboBoxLocation.getSelectionModel().getSelectedItem() != null
                ? comboBoxLocation.getSelectionModel().getSelectedItem() : "Display";

        Item line = new Item(textFieldItem.getText().trim(), uom, qty, price, amount, location, itemId);
        if (selectedTableViewRow != 0) {
            int selectedRowNum = tableViewItem.getSelectionModel().getSelectedIndex();
            if (selectedRowNum >= 0) {
                tableViewItem.getItems().set(selectedRowNum, line);
            }
            selectedTableViewRow = 0;
        } else {
            tableViewItem.getItems().add(line);
        }
        clearHeaderForm();
        calculateTotalAmount();
    }

    public void clearHeaderForm() {
        textFieldItem.clear();
        comboBoxUom.getItems().clear();
        textFieldQty.clear();
        textFieldPrice.clear();
        textFieldAmount.clear();
        textFieldItem.requestFocus();
        calculateTotalAmount();
        tableViewItem.scrollTo(tableViewItem.getItems().size());
        selectedTableViewRow = 0;
        itemId = 0;
    }

    @FXML
    private void calculateDueAmount() {
        float payableAmount = parseFloatOrZero(textFieldTotalPaybleAmount.getText());
        float paidAmount = parseFloatOrZero(textFieldTotalPaidAmount.getText());
        float due = (float) (Math.round((payableAmount - paidAmount) * 100) / 100.0);
        textFieldTotalDueAmount.setText(Float.toString(due));
    }

    @FXML
    private void calculateTotalAmount() {
        float amount = 0f;
        float quantity = 0f;
        for (Item item : tableViewItem.getItems()) {
            amount += item.getAmount();
            quantity += item.getQuantity();
        }
        float other = parseFloatOrZero(textFieldTotalOther.getText());
        textFieldTotalPaybleAmount.setText(Float.toString(amount + other));
        textFieldTotalQuantity.setText(Float.toString(quantity));
        textFieldTotalAmount.setText(Float.toString(amount));
        calculateDueAmount();
    }

    public void getSelectedRowTableView() {
        List<Item> collect = tableViewItem.getSelectionModel().getSelectedItems().stream().collect(Collectors.toList());
        if (!collect.isEmpty()) {
            Item selected = collect.get(0);
            selectedTableViewRow = 1;
            itemId = selected.getItemId();
            textFieldItem.setText(selected.getItem());
            comboBoxUom.getItems().setAll(selected.getUom());
            comboBoxUom.getSelectionModel().select(selected.getUom());
            textFieldQty.setText(Float.toString(selected.getQuantity()));
            comboBoxLocation.getSelectionModel().select(selected.getLocation());
            textFieldPrice.setText(Float.toString(selected.getPrice()));
            textFieldAmount.setText(Float.toString(selected.getAmount()));
        }
    }

    public void deleteTableViewRow() {
        int selectedRowNum = tableViewItem.getSelectionModel().getSelectedIndex();
        if (selectedRowNum >= 0) {
            tableViewItem.getItems().remove(selectedRowNum);
        }
        clearHeaderForm();
    }

    @FXML
    private void save(ActionEvent event) {
        Window owner = buttonSave.getScene().getWindow();
        if (tableViewItem.getItems().isEmpty()) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, owner, "Validation", "Ajoutez au moins un article.");
            return;
        }

        LocalDate invoiceDate = date.getValue() != null ? date.getValue() : LocalDate.now();
        String oldDetailsSql = "SELECT item_id, SUM(quantity) AS qty FROM sale_return_details WHERE order_id = ? GROUP BY item_id";
        String stockCheckSql = "SELECT NVL(quantity, 0) AS qty FROM v_stock WHERE item_id = ?";
        String updateHeaderSql = "UPDATE sale_returns SET invoice_date = ?, total_quantity = ?, total_amount = ?, "
                + "other_amount = ?, total_payble_amount = ?, total_paid_amount = ?, total_due_amount = ?, "
                + "party_name = ?, party_contact = ?, remarks = ? WHERE order_id = ?";
        String deleteDetailsSql = "DELETE FROM sale_return_details WHERE order_id = ?";
        String insertDetailSql = "INSERT INTO sale_return_details (order_id, item_id, item_name, location, uom, quantity, price, amount) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

        try {
            con.setAutoCommit(false);

            Map<Long, Float> oldByItem = new HashMap<>();
            try (PreparedStatement psOld = con.prepareStatement(oldDetailsSql)) {
                psOld.setLong(1, orderId);
                try (ResultSet rsOld = psOld.executeQuery()) {
                    while (rsOld.next()) {
                        oldByItem.put(rsOld.getLong("item_id"), rsOld.getFloat("qty"));
                    }
                }
            }

            Map<Long, Float> newByItem = new HashMap<>();
            Map<Long, String> namesByItem = new HashMap<>();
            for (Item item : tableViewItem.getItems()) {
                newByItem.merge(item.getItemId(), item.getQuantity(), Float::sum);
                namesByItem.put(item.getItemId(), item.getItem());
            }

            try (PreparedStatement psStock = con.prepareStatement(stockCheckSql)) {
                for (Map.Entry<Long, Float> entry : oldByItem.entrySet()) {
                    long id = entry.getKey();
                    float oldQty = entry.getValue();
                    float newQty = newByItem.getOrDefault(id, 0f);
                    if (newQty < oldQty) {
                        psStock.setLong(1, id);
                        try (ResultSet rs = psStock.executeQuery()) {
                            float available = rs.next() ? rs.getFloat("qty") : 0f;
                            if (available - oldQty + newQty < 0f) {
                                con.rollback();
                                AlertHelper.showAlert(Alert.AlertType.WARNING, owner, "Stock insuffisant",
                                        "Impossible de réduire ce retour : la quantité retournée a déjà été revendue."
                                        + "\nStock actuel : " + available);
                                return;
                            }
                        }
                    }
                }
            }

            try (PreparedStatement psHeader = con.prepareStatement(updateHeaderSql)) {
                psHeader.setDate(1, Date.valueOf(invoiceDate));
                psHeader.setFloat(2, parseFloatOrZero(textFieldTotalQuantity.getText()));
                psHeader.setFloat(3, parseFloatOrZero(textFieldTotalAmount.getText()));
                psHeader.setFloat(4, parseFloatOrZero(textFieldTotalOther.getText()));
                psHeader.setFloat(5, parseFloatOrZero(textFieldTotalPaybleAmount.getText()));
                psHeader.setFloat(6, parseFloatOrZero(textFieldTotalPaidAmount.getText()));
                psHeader.setFloat(7, parseFloatOrZero(textFieldTotalDueAmount.getText()));
                psHeader.setString(8, textFieldParty.getText().trim());
                psHeader.setString(9, textFieldContact.getText() != null ? textFieldContact.getText().trim() : "");
                psHeader.setString(10, textFieldRemarks.getText() != null ? textFieldRemarks.getText().trim() : "");
                psHeader.setLong(11, orderId);
                psHeader.executeUpdate();
            }

            try (PreparedStatement psDel = con.prepareStatement(deleteDetailsSql)) {
                psDel.setLong(1, orderId);
                psDel.executeUpdate();
            }

            try (PreparedStatement psDetail = con.prepareStatement(insertDetailSql)) {
                for (Item item : tableViewItem.getItems()) {
                    psDetail.setLong(1, orderId);
                    psDetail.setLong(2, item.getItemId());
                    psDetail.setString(3, item.getItem());
                    psDetail.setString(4, item.getLocation() != null ? item.getLocation() : "Display");
                    psDetail.setString(5, item.getUom());
                    psDetail.setFloat(6, item.getQuantity());
                    psDetail.setFloat(7, item.getPrice());
                    psDetail.setFloat(8, item.getAmount());
                    psDetail.addBatch();
                }
                psDetail.executeBatch();
            }

            con.commit();

            AlertHelper.showAlert(Alert.AlertType.INFORMATION, owner, "Information",
                    "Retour de vente #" + orderId + " mis à jour avec ajustement du stock.");

            Scene scene = ((Node) event.getSource()).getScene();
            Parent parent = FXMLLoader.load(getClass().getResource("/view/ListSalesReturnView.fxml"));
            BorderPane borderPane = (BorderPane) scene.lookup("#borderPane");
            borderPane.setCenter(parent);
        } catch (SQLException | IOException ex) {
            try {
                con.rollback();
            } catch (SQLException rbEx) {
                Logger.getLogger(EditSalesReturnController.class.getName()).log(Level.SEVERE, null, rbEx);
            }
            Logger.getLogger(EditSalesReturnController.class.getName()).log(Level.SEVERE, null, ex);
            AlertHelper.showAlert(Alert.AlertType.ERROR, owner, "Erreur", ex.getMessage());
        } finally {
            try {
                con.setAutoCommit(true);
            } catch (SQLException ignored) {}
        }
    }

    @FXML
    private void clearWholeForm() {
        clearHeaderForm();
        clearFooterForm();
        textFieldItem.requestFocus();
    }

    private void clearFooterForm() {
        tableViewItem.getItems().clear();
        textFieldParty.clear();
        textFieldContact.clear();
        textFieldRemarks.clear();
        textFieldTotalAmount.clear();
        textFieldTotalDueAmount.clear();
        textFieldTotalOther.clear();
        textFieldTotalPaidAmount.clear();
        textFieldTotalPaybleAmount.clear();
        textFieldTotalQuantity.clear();
        date.getEditor().clear();
    }

    private void setCustomer() {}

    @FXML
    private void searchCustomer() {
        String searchText = textFieldParty.getText();
        if (searchText != null && searchText.trim().length() >= 2) {
            String query = "SELECT name FROM customers WHERE UPPER(name) LIKE UPPER(?) ORDER BY name";
            try (PreparedStatement pstmt = con.prepareStatement(query)) {
                pstmt.setString(1, "%" + searchText.trim() + "%");
                try (ResultSet rs = pstmt.executeQuery()) {
                    customers.clear();
                    while (rs.next()) {
                        customers.add(rs.getString("name"));
                    }
                }
                provider1.clearSuggestions();
                provider1.addPossibleSuggestions(new HashSet<>(customers));
            } catch (SQLException ex) {
                Logger.getLogger(EditSalesReturnController.class.getName()).log(Level.SEVERE, null, ex);
            }
        }
    }

    public void viewInvoice(long id) throws SQLException {
        String headerQuery = "SELECT * FROM sale_returns WHERE order_id = ?";
        try (PreparedStatement pstmt = con.prepareStatement(headerQuery)) {
            pstmt.setLong(1, id);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    textFieldTotalQuantity.setText(String.valueOf(rs.getFloat("total_quantity")));
                    textFieldTotalAmount.setText(String.valueOf(rs.getFloat("total_amount")));
                    textFieldTotalOther.setText(String.valueOf(rs.getFloat("other_amount")));
                    textFieldTotalPaybleAmount.setText(String.valueOf(rs.getFloat("total_payble_amount")));
                    textFieldTotalPaidAmount.setText(String.valueOf(rs.getFloat("total_paid_amount")));
                    textFieldTotalDueAmount.setText(String.valueOf(rs.getFloat("total_due_amount")));
                    textFieldParty.setText(rs.getString("party_name"));
                    textFieldContact.setText(rs.getString("party_contact"));
                    textFieldRemarks.setText(rs.getString("remarks"));
                    if (rs.getDate("invoice_date") != null) {
                        date.setValue(rs.getDate("invoice_date").toLocalDate());
                    }
                }
            }
        }

        String detailsQuery = "SELECT * FROM sale_return_details WHERE order_id = ?";
        try (PreparedStatement pstmt = con.prepareStatement(detailsQuery)) {
            pstmt.setLong(1, id);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    tableViewItem.getItems().add(new Item(
                            rs.getString("item_name"),
                            rs.getString("uom"),
                            rs.getFloat("quantity"),
                            rs.getFloat("price"),
                            rs.getFloat("amount"),
                            rs.getString("location"),
                            rs.getLong("item_id")
                    ));
                }
            }
        }
    }

    private float parseFloatOrZero(String text) {
        if (text == null || text.trim().isEmpty()) {
            return 0f;
        }
        try {
            return Float.parseFloat(text.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return 0f;
        }
    }
}