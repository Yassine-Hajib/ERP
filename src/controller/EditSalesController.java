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
import java.time.LocalDate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArraySet;
import org.controlsfx.control.textfield.TextFields;
import java.util.List;
import java.util.ResourceBundle;
import java.util.Set;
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
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import model.Item;
import org.controlsfx.control.textfield.AutoCompletionBinding;

/**
 * FXML Controller class
 *
 * @author Ramesh Godara
 */
public class EditSalesController implements Initializable {

    @FXML
    private Label label;

    @FXML
    private TextField textFieldItem;

    @FXML
    private ComboBox comboBoxUom;

    @FXML
    private ComboBox comboBoxCurrency;

    @FXML
    private TextField textFieldTaux;

    @FXML
    private TextField textFieldQty;

    @FXML
    private TextField textFieldPrice;

    @FXML
    private TextField textFieldAmount;

    @FXML
    private TableView<Item> tableViewItem;

    @FXML
    private ComboBox comboBoxLocation;

    @FXML
    private TextField textFieldTotalQuantity;

    @FXML
    private TextField textFieldTotalAmount;

    @FXML
    private Button buttonSave;

    @FXML
    private TextField textFieldTotalOther;

    @FXML
    private TextField textFieldTotalPaybleAmount;

    @FXML
    private TextField textFieldTotalPaidAmount;

    @FXML
    private TextField textFieldTotalDueAmount;

    @FXML
    private TextField textFieldParty;

    @FXML
    private TextField textFieldContact;

    @FXML
    private TextField textFieldRemarks;

    @FXML
    private DatePicker date;

    private final Set<String> items = new CopyOnWriteArraySet<>();
    private AutoCompletionBinding<String> autoCompleteBinding;

    private final Set<String> customers = new CopyOnWriteArraySet<>();
    private AutoCompletionBinding<String> autoCompleteBinding1;

    private final Connection con;

    private int selectedTableViewRow = 0;
    private long itemId;
    private long loadedOrderId;
    private String selectedItemName;
    private boolean restoringRow;


    @Override
    public void initialize(URL url, ResourceBundle rb) {
        String rightPositionCSS = "-fx-alignment: CENTER-RIGHT;";
        String centerPostionCSS = "-fx-alignment: CENTER;";
        autoCompleteBinding = TextFields.bindAutoCompletion(textFieldItem,
                request -> matchingSuggestions(items, request.getUserText()));
        autoCompleteBinding.setOnAutoCompleted(e -> setUomAndPrice());

        autoCompleteBinding1 = TextFields.bindAutoCompletion(textFieldParty,
                request -> matchingSuggestions(customers, request.getUserText()));
        autoCompleteBinding1.setOnAutoCompleted(e -> setCustomer());

        TableColumn<Item, String> columnItem = new TableColumn<>("Item");
        columnItem.setCellValueFactory(new PropertyValueFactory<>("item"));
        columnItem.setPrefWidth(400);

        TableColumn<Item, String> columnUom = new TableColumn<>("Uom");
        columnUom.setCellValueFactory(new PropertyValueFactory<>("uom"));
        columnUom.setSortable(true);

        TableColumn<Item, Float> columnQuantity = new TableColumn<>("Quantity");
        columnQuantity.setCellValueFactory(new PropertyValueFactory<>("quantity"));
        columnQuantity.setSortable(true);
        columnQuantity.setStyle(rightPositionCSS);

        TableColumn<Item, String> columnLocation = new TableColumn<>("Location");
        columnLocation.setCellValueFactory(new PropertyValueFactory<>("location"));
        columnLocation.setSortable(true);
        columnLocation.setStyle(centerPostionCSS);

        TableColumn<Item, Float> columnPrice = new TableColumn<>("Price");
        columnPrice.setCellValueFactory(new PropertyValueFactory<>("price"));
        columnPrice.setSortable(true);
        columnPrice.setStyle(rightPositionCSS);

        TableColumn<Item, Float> columnAmount = new TableColumn<>("Amount");
        columnAmount.setCellValueFactory(new PropertyValueFactory<>("amount"));
        columnAmount.setSortable(true);
        columnAmount.setStyle(rightPositionCSS);

        TableColumn<Item, Long> columnItemId = new TableColumn<>("Item ID");
        columnItemId.setCellValueFactory(new PropertyValueFactory<>("itemId"));
        columnItemId.setVisible(false);

        tableViewItem.getColumns().add(columnItemId);

        tableViewItem.getColumns().add(columnItem);
        tableViewItem.getColumns().add(columnUom);
        tableViewItem.getColumns().add(columnQuantity);
        tableViewItem.getColumns().add(columnLocation);
        tableViewItem.getColumns().add(columnPrice);
        tableViewItem.getColumns().add(columnAmount);

        comboBoxLocation.getItems().setAll("Rack", "Depot", "Display");
        comboBoxLocation.getSelectionModel().select("Depot");

        comboBoxCurrency.getItems().setAll("USD", "FC");
        comboBoxCurrency.getSelectionModel().select("USD");

        buttonSave.setDisable(true);
        textFieldItem.textProperty().addListener((obs, oldValue, newValue) -> {
            if (!restoringRow && !java.util.Objects.equals(selectedItemName, newValue)) {
                itemId = 0;
                selectedItemName = null;
                comboBoxUom.getItems().clear();
                textFieldPrice.clear();
                textFieldAmount.clear();
            }
        });
    }

    private List<String> matchingSuggestions(Set<String> values, String input) {
        if (input == null || input.length() < 3) return List.of();
        String needle = input.toLowerCase(Locale.ROOT);
        return values.stream().filter(v -> v != null && v.toLowerCase(Locale.ROOT).contains(needle))
                .sorted().toList();
    }

    @FXML
    void searchItem() {
        if (con == null || restoringRow) return;
        String typed = textFieldItem.getText();
        items.clear();
        if (typed == null || typed.length() < 3) return;
        boolean numeric = typed.chars().allMatch(Character::isDigit);
        String sql = "SELECT DISTINCT a.name FROM items a JOIN item_prices p ON p.item_id=a.item_id "
                + "WHERE ? BETWEEN p.effective_from AND p.effective_to AND "
                + (numeric ? "a.code=?" : "UPPER(a.name) LIKE UPPER(?)") + " ORDER BY a.name";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setDate(1, java.sql.Date.valueOf(LocalDate.now()));
            ps.setString(2, numeric ? typed : "%" + typed + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) items.add(rs.getString(1));
            }
            if (numeric && items.size() == 1) {
                textFieldItem.setText(items.iterator().next());
                setUomAndPrice();
            }
        } catch (SQLException ex) { reportError("Recherche produit", ex); }
    }

    public EditSalesController() {
        DbConnection dbc = DbConnection.getDatabaseConnection();
        con = dbc.getConnection();
    }

    public void setUomAndPrice() {
        if (con == null || restoringRow) return;
        String sql = "SELECT a.item_id, b.name AS pack_unit, c.name AS standard_unit, p.sale_price "
                + "FROM items a JOIN uoms b ON a.pack_unit_id=b.uom_id "
                + "JOIN uoms c ON a.standard_unit_id=c.uom_id JOIN item_prices p ON a.item_id=p.item_id "
                + "WHERE a.name=? AND ? BETWEEN p.effective_from AND p.effective_to "
                + "ORDER BY p.effective_from DESC, p.item_price_id DESC";
        itemId = 0;
        selectedItemName = null;
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, textFieldItem.getText());
            ps.setDate(2, java.sql.Date.valueOf(LocalDate.now()));
            try (ResultSet rs = ps.executeQuery()) {
                restoringRow = true;
                try {
                    comboBoxUom.getItems().clear();
                    textFieldPrice.clear();
                    if (rs.next()) {
                        itemId = rs.getLong("item_id");
                        selectedItemName = textFieldItem.getText();
                        String pack = rs.getString("pack_unit"), standard = rs.getString("standard_unit");
                        comboBoxUom.getItems().add(pack);
                        if (!java.util.Objects.equals(pack, standard)) comboBoxUom.getItems().add(standard);
                        comboBoxUom.getSelectionModel().select(pack);
                        textFieldPrice.setText(rs.getBigDecimal("sale_price").toPlainString());
                    }
                } finally { restoringRow = false; }
            }
            calculatePrice();
        } catch (SQLException ex) { reportError("Prix produit", ex); }
    }

    public void setPrice() {
        if (restoringRow || con == null || itemId == 0 || comboBoxUom.getValue() == null) return;
        String sql = "SELECT b.name AS pack_unit, c.name AS standard_unit, a.pack_size, p.sale_price "
                + "FROM items a JOIN uoms b ON a.pack_unit_id=b.uom_id "
                + "JOIN uoms c ON a.standard_unit_id=c.uom_id JOIN item_prices p ON a.item_id=p.item_id "
                + "WHERE a.item_id=? AND ? BETWEEN p.effective_from AND p.effective_to "
                + "ORDER BY p.effective_from DESC, p.item_price_id DESC";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setLong(1, itemId);
            ps.setDate(2, java.sql.Date.valueOf(LocalDate.now()));
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) { textFieldPrice.clear(); textFieldAmount.clear(); return; }
                BigDecimal price = rs.getBigDecimal("sale_price");
                String unit = (String) comboBoxUom.getValue();
                if (!unit.equals(rs.getString("pack_unit"))) {
                    BigDecimal size = rs.getBigDecimal("pack_size");
                    if (!unit.equals(rs.getString("standard_unit")) || size == null || size.signum() <= 0) {
                        throw new IllegalArgumentException("Unité ou taille de carton invalide.");
                    }
                    price = price.divide(size, 2, RoundingMode.HALF_UP);
                }
                textFieldPrice.setText(money(price).toPlainString());
                calculatePrice();
            }
        } catch (SQLException | IllegalArgumentException ex) {
            textFieldPrice.clear(); textFieldAmount.clear(); reportError("Prix produit", ex);
        }
    }

    public void calculatePrice() {
        if (restoringRow) return;
        try {
            if (textFieldPrice.getText().isBlank() || textFieldQty.getText().isBlank()) {
                textFieldAmount.clear(); return;
            }
            textFieldAmount.setText(money(readAmount(textFieldQty).multiply(readAmount(textFieldPrice))).toPlainString());
        } catch (IllegalArgumentException ex) { textFieldAmount.clear(); }
    }

    public void addItemInTableView() {
        try {
            BigDecimal qty = readAmount(textFieldQty), price = readAmount(textFieldPrice);
            if (itemId <= 0 || !java.util.Objects.equals(selectedItemName, textFieldItem.getText())
                    || comboBoxUom.getValue() == null || comboBoxLocation.getValue() == null
                    || qty.signum() <= 0 || textFieldPrice.getText().isBlank() || price.signum() < 0) {
                throw new IllegalArgumentException("Produit, quantité, unité, emplacement ou prix invalide.");
            }
            Item item = new Item(textFieldItem.getText(), (String) comboBoxUom.getValue(),
                    qty.floatValue(), price.floatValue(), money(qty.multiply(price)).floatValue(),
                    (String) comboBoxLocation.getValue(), itemId);
            if (!Float.isFinite(item.getQuantity()) || !Float.isFinite(item.getPrice()) || !Float.isFinite(item.getAmount()))
                throw new IllegalArgumentException("Montant trop grand.");
            if (selectedTableViewRow != 0) {
                int index = tableViewItem.getSelectionModel().getSelectedIndex();
                if (index < 0) throw new IllegalArgumentException("Sélectionnez la ligne à modifier.");
                tableViewItem.getItems().set(index, item);
            } else tableViewItem.getItems().add(item);
            clearHeaderForm();
            calculateTotalAmount();
        } catch (IllegalArgumentException ex) { new Alert(Alert.AlertType.WARNING, ex.getMessage()).showAndWait(); }
    }

    public void clearHeaderForm() {
        textFieldItem.clear();
        comboBoxUom.getItems().clear();
        textFieldQty.clear();
//        comboBoxLocation.getItems().clear();
        textFieldPrice.clear();
        textFieldAmount.clear();
        textFieldItem.requestFocus();
        this.calculateTotalAmount();
        tableViewItem.scrollTo(tableViewItem.getItems().size());
        this.selectedTableViewRow = 0;
        itemId = 0;
        selectedItemName = null;
        tableViewItem.getSelectionModel().clearSelection();
    }

    private BigDecimal readAmount(TextField field) {
        String value = field.getText();
        return value == null || value.isBlank() ? BigDecimal.ZERO : new BigDecimal(value.trim().replace(',', '.'));
    }

    private BigDecimal money(BigDecimal amount) { return amount.setScale(2, RoundingMode.HALF_UP); }
    private BigDecimal decimal(float value) { return new BigDecimal(Float.toString(value)); }

    @FXML
    private void calculateDueAmount() {
        try {
            textFieldTotalDueAmount.setText(money(readAmount(textFieldTotalPaybleAmount)
                    .subtract(readAmount(textFieldTotalPaidAmount))).toPlainString());
        } catch (IllegalArgumentException ex) { textFieldTotalDueAmount.clear(); }
    }

    @FXML
    private void calculateTotalAmount() {
        try {
            BigDecimal quantity = BigDecimal.ZERO, amount = BigDecimal.ZERO;
            for (Item item : tableViewItem.getItems()) {
                quantity = quantity.add(decimal(item.getQuantity()));
                amount = amount.add(decimal(item.getAmount()));
            }
            textFieldTotalQuantity.setText(quantity.toPlainString());
            textFieldTotalAmount.setText(money(amount).toPlainString());
            textFieldTotalPaybleAmount.setText(money(amount.add(readAmount(textFieldTotalOther))).toPlainString());
            calculateDueAmount();
        } catch (IllegalArgumentException ex) { textFieldTotalPaybleAmount.clear(); textFieldTotalDueAmount.clear(); }
    }

    public void getSelectedRowTableView() {
        Item item = tableViewItem.getSelectionModel().getSelectedItem();
        if (item == null) return;
        restoringRow = true;
        try {
            selectedTableViewRow = 1;
            itemId = item.getItemId();
            selectedItemName = item.getItem();
            textFieldItem.setText(item.getItem());
            comboBoxUom.getItems().setAll(item.getUom());
            comboBoxUom.setValue(item.getUom());
            textFieldQty.setText(Float.toString(item.getQuantity()));
            comboBoxLocation.setValue(item.getLocation());
            textFieldPrice.setText(Float.toString(item.getPrice()));
            textFieldAmount.setText(Float.toString(item.getAmount()));
        } finally { restoringRow = false; }
    }

    public void deleteTableViewRow() {
        int selectedRowNum = tableViewItem.getSelectionModel().getSelectedIndex();
        if (selectedRowNum >= 0) {
            tableViewItem.getItems().remove(selectedRowNum);
        }
        this.clearHeaderForm();
    }

    @FXML
    private void save(ActionEvent event) {
        if (loadedOrderId <= 0) return;
        if (tableViewItem.getItems().isEmpty()) {
            new Alert(Alert.AlertType.WARNING, "Ajoutez au moins un produit.").showAndWait(); return;
        }
        if (selectedTableViewRow != 0 || !textFieldItem.getText().isBlank()) {
            new Alert(Alert.AlertType.WARNING, "Validez la ligne avec Add/Update ou effacez la saisie avant Save.").showAndWait(); return;
        }
        final BigDecimal totalQty, total, other, payable, paid, due, rate;
        try {
            if (date.getValue() == null || comboBoxCurrency.getValue() == null)
                throw new IllegalArgumentException("Date et devise obligatoires.");
            BigDecimal q = BigDecimal.ZERO, a = BigDecimal.ZERO;
            for (Item item : tableViewItem.getItems()) {
                if (item.getItemId() <= 0 || item.getUom() == null || item.getLocation() == null
                        || item.getQuantity() <= 0 || item.getPrice() < 0)
                    throw new IllegalArgumentException("Ligne de vente invalide.");
                q = q.add(decimal(item.getQuantity()));
                a = a.add(money(decimal(item.getQuantity()).multiply(decimal(item.getPrice()))));
            }
            totalQty = q; total = money(a);
            other = money(readAmount(textFieldTotalOther));
            payable = money(total.add(other));
            paid = money(readAmount(textFieldTotalPaidAmount));
            due = payable.subtract(paid);
            rate = readAmount(textFieldTaux);
            if (payable.signum() <= 0 || paid.signum() < 0 || due.signum() < 0 || rate.signum() < 0)
                throw new IllegalArgumentException("Montants ou taux invalides.");
        } catch (IllegalArgumentException ex) {
            new Alert(Alert.AlertType.WARNING, ex.getMessage()).showAndWait(); return;
        }
        // NOUVEAU (Anouar) : on refuse la modification si le stock est insuffisant.
        // Les anciennes quantités de cette facture sont rajoutées au stock disponible,
        // car elles avaient déjà été déduites par la vente d'origine.
        try {
            String erreurStock = verifierStock();
            if (erreurStock != null) {
                new Alert(Alert.AlertType.WARNING, erreurStock).showAndWait();
                return;
            }
        } catch (SQLException ex) {
            reportError("Impossible de vérifier le stock", ex);
            return;
        }
        try {
            inTransaction(() -> {
                String update = "UPDATE sales SET invoice_date=?, total_quantity=?, total_amount=?, "
                        + "other_amount=?, total_payble_amount=?, total_paid_amount=?, total_due_amount=?, "
                        + "party_name=?, party_contact=?, currency=?, taux=?, remarks=? WHERE order_id=?";
                try (PreparedStatement ps = con.prepareStatement(update)) {
                    ps.setDate(1, java.sql.Date.valueOf(date.getValue()));
                    ps.setBigDecimal(2, totalQty); ps.setBigDecimal(3, total);
                    ps.setBigDecimal(4, other); ps.setBigDecimal(5, payable);
                    ps.setBigDecimal(6, paid); ps.setBigDecimal(7, due);
                    ps.setString(8, textFieldParty.getText()); ps.setString(9, textFieldContact.getText());
                    ps.setString(10, (String) comboBoxCurrency.getValue()); ps.setBigDecimal(11, rate);
                    ps.setString(12, textFieldRemarks.getText()); ps.setLong(13, loadedOrderId);
                    if (ps.executeUpdate() != 1) throw new SQLException("Vente absente ou identifiant non unique.");
                }
                try (PreparedStatement ps = con.prepareStatement("DELETE FROM sale_details WHERE order_id=?")) {
                    ps.setLong(1, loadedOrderId); ps.executeUpdate();
                }
                String insert = "INSERT INTO sale_details (order_id,item_id,item_name,location,uom,quantity,price,amount) VALUES (?,?,?,?,?,?,?,?)";
                try (PreparedStatement ps = con.prepareStatement(insert)) {
                    for (Item item : tableViewItem.getItems()) {
                        ps.setLong(1, loadedOrderId); ps.setLong(2, item.getItemId());
                        ps.setString(3, item.getItem()); ps.setString(4, item.getLocation());
                        ps.setString(5, item.getUom()); ps.setBigDecimal(6, decimal(item.getQuantity()));
                        ps.setBigDecimal(7, decimal(item.getPrice()));
                        ps.setBigDecimal(8, money(decimal(item.getQuantity()).multiply(decimal(item.getPrice()))));
                        if (ps.executeUpdate() != 1) throw new SQLException("Insertion détail incomplète.");
                    }
                }
                // Le stock a déjà été vérifié avant la transaction (verifierStock).
            });
        } catch (SQLException | RuntimeException ex) {
            reportError("Modification non confirmée : vérifiez Oracle avant de réessayer", ex); return;
        }
        buttonSave.setDisable(true);
        new Alert(Alert.AlertType.INFORMATION, "Vente " + loadedOrderId + " modifiée.").showAndWait();
        try {
            Scene scene = ((Node) event.getSource()).getScene();
            BorderPane panel = (BorderPane) scene.lookup("#borderPane");
            if (panel == null) throw new IOException("Dashboard introuvable.");
            Parent parent = FXMLLoader.load(getClass().getResource("/view/ListSalesView.fxml"));
            panel.setCenter(parent);
        } catch (IOException | RuntimeException ex) { reportError("Vente enregistrée, retour à la liste impossible", ex); }
    }

    /**
     * NOUVEAU (Anouar) : contrôle de stock avant la modification de la vente.
     *
     * Attention : les anciennes lignes de cette facture sont déjà déduites
     * dans V_STOCK. Donc, pour chaque produit :
     *   stock réellement disponible = quantité V_STOCK + ancienne quantité de la facture
     * On compare ensuite avec la nouvelle quantité demandée.
     *
     * Retourne null si tout va bien, ou un message d'erreur en français.
     */
    private String verifierStock() throws SQLException {
        // Étape 1 : nouvelles quantités demandées, par produit
        Map<Long, Float> demandeParProduit = new HashMap<>();
        Map<Long, String> nomParProduit = new HashMap<>();
        for (Item item : tableViewItem.getItems()) {
            long id = item.getItemId();
            float total = item.getQuantity();
            if (demandeParProduit.containsKey(id)) {
                total = total + demandeParProduit.get(id);
            }
            demandeParProduit.put(id, total);
            nomParProduit.put(id, item.getItem());
        }

        // Étape 2 : anciennes quantités de cette facture, par produit
        Map<Long, Float> ancienParProduit = new HashMap<>();
        String sqlAncien = "SELECT item_id, SUM(quantity) AS qty FROM sale_details "
                + "WHERE order_id = ? GROUP BY item_id";
        try (PreparedStatement ps = con.prepareStatement(sqlAncien)) {
            ps.setLong(1, loadedOrderId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ancienParProduit.put(rs.getLong("item_id"), rs.getFloat("qty"));
                }
            }
        }

        // Étape 3 : comparer demande et stock disponible (V_STOCK + anciennes quantités)
        String sqlStock = "SELECT NVL(quantity, 0) AS qty FROM v_stock WHERE item_id = ?";
        try (PreparedStatement ps = con.prepareStatement(sqlStock)) {
            for (Map.Entry<Long, Float> ligne : demandeParProduit.entrySet()) {
                long id = ligne.getKey();
                ps.setLong(1, id);
                float disponible = 0;
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        disponible = rs.getFloat("qty");
                    }
                }
                if (ancienParProduit.containsKey(id)) {
                    disponible = disponible + ancienParProduit.get(id);
                }
                float demande = ligne.getValue();
                if (demande > disponible) {
                    return "Stock insuffisant pour : " + nomParProduit.get(id)
                            + "\nStock disponible : " + disponible
                            + "\nQuantité demandée : " + demande
                            + "\n\nLa modification n'a pas été enregistrée.";
                }
            }
        }
        return null; // aucun problème de stock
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

    @FXML
    private void clearWholeForm() {
        clearHeaderForm();
        clearFooterForm();
        textFieldItem.requestFocus();
    }

    private void clearFooterForm() {
        tableViewItem.getItems().clear();
        textFieldTotalAmount.clear();
        textFieldTotalQuantity.clear();
        textFieldParty.clear();
        textFieldTaux.clear();
        textFieldContact.clear();
        textFieldRemarks.clear();
        textFieldTotalAmount.clear();
        textFieldTotalDueAmount.clear();
        textFieldTotalOther.clear();
        textFieldTotalPaidAmount.clear();
        textFieldTotalPaidAmount.clear();
        textFieldTotalPaybleAmount.clear();
        textFieldTotalQuantity.clear();
        date.setValue(null);
    }

    private void setCustomer() {
    }

    @FXML
    private void searchCustomer() {
        customers.clear();
        String value = textFieldParty.getText();
        if (con == null || value == null || value.length() < 3) return;
        try (PreparedStatement ps = con.prepareStatement("SELECT name FROM customers WHERE UPPER(name) LIKE UPPER(?)")) {
            ps.setString(1, "%" + value + "%");
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) customers.add(rs.getString(1)); }
        } catch (SQLException ex) { reportError("Recherche client", ex); }
    }

    public void viewInvoice(long id) throws SQLException {
        loadedOrderId = 0;
        buttonSave.setDisable(true);
        tableViewItem.getItems().clear();
        try (PreparedStatement ps = con.prepareStatement("SELECT * FROM sales WHERE order_id=?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("Vente introuvable : " + id);
                textFieldTotalQuantity.setText(String.valueOf(rs.getFloat("total_quantity")));
                textFieldTotalAmount.setText(String.valueOf(rs.getFloat("total_amount")));
                textFieldTotalOther.setText(String.valueOf(rs.getFloat("other_amount")));
                textFieldTotalPaybleAmount.setText(String.valueOf(rs.getFloat("total_payble_amount")));
                textFieldTotalPaidAmount.setText(String.valueOf(rs.getFloat("total_paid_amount")));
                textFieldTotalDueAmount.setText(String.valueOf(rs.getFloat("total_due_amount")));
                textFieldParty.setText(rs.getString("party_name")); textFieldContact.setText(rs.getString("party_contact"));
                comboBoxCurrency.setValue(rs.getString("currency")); textFieldTaux.setText(String.valueOf(rs.getFloat("taux")));
                textFieldRemarks.setText(rs.getString("remarks"));
                java.sql.Date invoiceDate = rs.getDate("invoice_date");
                date.setValue(invoiceDate == null ? null : invoiceDate.toLocalDate());
                if (rs.next()) throw new SQLException("Identifiant de vente non unique : " + id);
            }
        }
        try (PreparedStatement ps = con.prepareStatement("SELECT * FROM sale_details WHERE order_id=?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) tableViewItem.getItems().add(new Item(rs.getString("item_name"), rs.getString("uom"),
                        rs.getFloat("quantity"), rs.getFloat("price"), rs.getFloat("amount"), rs.getString("location"), rs.getLong("item_id")));
            }
        }
        loadedOrderId = id;
        buttonSave.setDisable(false);
    }
}
