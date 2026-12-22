/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package controller;

import database.DbConnection;
import org.controlsfx.control.textfield.TextFields;
import org.controlsfx.control.textfield.AutoCompletionBinding;
import java.net.URL;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.List;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import model.Item;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.data.JRBeanCollectionDataSource;
import net.sf.jasperreports.view.JasperViewer;
import java.io.InputStream;
import java.math.BigDecimal;

/**
 *
 * @author Ramesh Godara
 */
public class AddSalesController implements Initializable {

    @FXML
    private Label label;

    @FXML
    private TextField textFieldItem;

    @FXML
    private ComboBox comboBoxUom;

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
    private ComboBox comboBoxCurrency;

    @FXML
    private TextField textFieldTaux;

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

    private static final boolean PREVIEW_ONLY = false;
    private long lastSavedOrderId;
    private int selectedTableViewRow = 0;
    private long itemId;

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

        TableColumn<Item, Float> columnQuantity = new TableColumn<>("Quantity");
        columnQuantity.setCellValueFactory(new PropertyValueFactory<>("quantity"));
        columnQuantity.setStyle(rightPositionCSS);

        TableColumn<Item, String> columnLocation = new TableColumn<>("Location");
        columnLocation.setCellValueFactory(new PropertyValueFactory<>("location"));
        columnLocation.setStyle(centerPostionCSS);

        TableColumn<Item, Float> columnPrice = new TableColumn<>("Price");
        columnPrice.setCellValueFactory(new PropertyValueFactory<>("price"));
        columnPrice.setStyle(rightPositionCSS);

        TableColumn<Item, Float> columnAmount = new TableColumn<>("Amount");
        columnAmount.setCellValueFactory(new PropertyValueFactory<>("amount"));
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

        date.setValue(LocalDate.now());
        // Le contrôle de stock est fait dans save(), avant l'enregistrement.
        if (buttonSave != null) buttonSave.setDisable(PREVIEW_ONLY);
    }

    private List<String> matchingSuggestions(Set<String> values, String input) {
        if (input == null || input.length() < 3) {
            return List.of();
        }
        String needle = input.toLowerCase(Locale.ROOT);
        return values.stream().filter(value -> value != null
                        && value.toLowerCase(Locale.ROOT).contains(needle))
                .sorted().toList();
    }

    @FXML
    @SuppressWarnings("empty-statement")
    void searchItem() {

        if (con == null) return;
        String typedItem = textFieldItem.getText();
        items.clear();
        if (typedItem != null && typedItem.length() > 2) {
            try {
                boolean isNumeric = typedItem.chars().allMatch(Character::isDigit);
                LocalDate documentDate = LocalDate.now();
                Statement stmt = con.createStatement();
                String query = null;
                if (isNumeric) {
                    query = "select code, a.name item_name, b.name as pack_unit, a.pack_size, c.name as standard_unit, "
                            + "p.sale_price from items a, uoms b, uoms c,\n"
                            + "(select item_id, sale_price from item_prices\n"
                            + "where date'" + documentDate + "' between effective_from and effective_to) p\n"
                            + "where code = ? and a.pack_unit_id = b.UOM_ID and a.standard_unit_id = c.uom_id\n"
                            + "and a.item_id = p.item_id\n"
                            + "order by 2";
                    PreparedStatement pstmt = con.prepareStatement(query);
                    pstmt.setString(1, typedItem);
                    ResultSet rs = pstmt.executeQuery();

                    String selectedItem = null;
                    while (rs.next()) {
                        items.add(rs.getString("item_name"));
                        selectedItem = rs.getString("item_name");
                    }
                    if (selectedItem != null) {
                        textFieldItem.setText(selectedItem);
                        setUomAndPrice();
                    } else {
                        query = "select code, a.name item_name, b.name as pack_unit, a.pack_size, c.name as standard_unit, "
                                + "p.sale_price from items a, uoms b, uoms c,\n"
                                + "(select item_id, sale_price from item_prices\n"
                                + "where date'" + documentDate + "' between effective_from and effective_to) p\n"
                                + "where upper(a.name) LIKE upper(?) and a.pack_unit_id = b.UOM_ID and a.standard_unit_id = c.uom_id\n"
                                + "and a.item_id = p.item_id\n"
                                + "order by 2";
                        pstmt = con.prepareStatement(query);
                        pstmt.setString(1, "%" + typedItem + "%");
                        rs = pstmt.executeQuery();

                        while (rs.next()) {
                            items.add(rs.getString("item_name"));
                        }

                    }
                } else {
                    query = "select code, a.name item_name, b.name as pack_unit, a.pack_size, c.name as standard_unit, "
                            + "p.sale_price from items a, uoms b, uoms c,\n"
                            + "(select item_id, sale_price from item_prices\n"
                            + "where date'" + documentDate + "' between effective_from and effective_to) p\n"
                            + "where upper(a.name) LIKE upper(?) and a.pack_unit_id = b.UOM_ID and a.standard_unit_id = c.uom_id\n"
                            + "and a.item_id = p.item_id\n"
                            + "order by 2";
                    PreparedStatement pstmt = con.prepareStatement(query);
                    pstmt.setString(1, "%" + typedItem + "%");
                    ResultSet rs = pstmt.executeQuery();

                    while (rs.next()) {
                        items.add(rs.getString("item_name"));
                    }

                }
            } catch (SQLException ex) {
                Logger.getLogger(AddSalesController.class.getName()).log(Level.SEVERE, null, ex);
            }
        }
    }

    public AddSalesController() {
        DbConnection dbc = DbConnection.getDatabaseConnection();
        con = dbc.getConnection();
    }

    public void setUomAndPrice() {
        if (con == null) return;
        String pName = textFieldItem.getText();
        try {
            LocalDate documentDate = LocalDate.now();
            Statement stmt = con.createStatement();
            String query = "select a.item_id, a.name item_name, b.name as pack_unit, a.pack_size, c.name as standard_unit,"
                    + "p.sale_price from items a, uoms b, uoms c,\n"
                    + "(select item_id, sale_price from item_prices\n"
                    + "where date'" + documentDate + "' between effective_from and effective_to) p\n"
                    + "where a.name=? and a.pack_unit_id = b.UOM_ID and a.standard_unit_id = c.uom_id\n"
                    + "and a.item_id = p.item_id\n"
                    + "order by 2";
            PreparedStatement pstmt = con.prepareStatement(query);
            pstmt.setString(1, pName);
            ResultSet rs = pstmt.executeQuery();

            if (rs.next()) {
                items.clear();
                comboBoxUom.getItems().clear();
                comboBoxUom.getItems().setAll(rs.getString("pack_unit"), rs.getString("standard_unit"));
                comboBoxUom.getSelectionModel().select(rs.getString("pack_unit"));
                textFieldPrice.setText(rs.getString("sale_price"));
                itemId = rs.getLong("item_id");
            } else {
                comboBoxUom.getItems().clear();
                textFieldPrice.clear();
                itemId = 0;
            }
        } catch (SQLException ex) {
            System.out.println(ex);
        }
    }

    public void setPrice() {
        String uom = (String) comboBoxUom.getSelectionModel().getSelectedItem();
        if (con == null || uom == null) return;
        try {
            Statement stmt = con.createStatement();
            String query = "select * from uoms where name=?";
            PreparedStatement pstmt = con.prepareStatement(query);
            pstmt.setString(1, uom);

            ResultSet rs = pstmt.executeQuery();

            if (rs.next()) {
                String unitName = rs.getString("name");
                String pCode = textFieldItem.getText();
                LocalDate documentDate = LocalDate.now();
                String query1 = "select code, a.name item_name, b.name as pack_unit, a.pack_size, c.name as standard_unit, "
                        + "p.sale_price from items a, uoms b, uoms c,\n"
                        + "(select item_id, sale_price from item_prices\n"
                        + "where date'" + documentDate + "' between effective_from and effective_to) p\n"
                        + "where a.name=? and a.pack_unit_id = b.UOM_ID and a.standard_unit_id = c.uom_id\n"
                        + "and a.item_id = p.item_id\n"
                        + "order by 2";
                PreparedStatement pstmt1 = con.prepareStatement(query1);
                pstmt1.setString(1, pCode);
                ResultSet rs1 = pstmt1.executeQuery();
                if (rs1.next()) {
                    if (unitName.equals(rs1.getString("pack_unit"))) {
                        float price = rs1.getFloat("sale_price");
                        price = (float) (Math.round(price * 100) / 100.0);
                        textFieldPrice.setText(String.valueOf(price));
                    } else {
                        int packSize = rs1.getInt("pack_size");
                        float salePrice = rs1.getFloat("sale_price");
                        if (packSize <= 0) return;
                        float pricePerStandardUnit = salePrice / packSize;
                        pricePerStandardUnit = (float) (Math.round(pricePerStandardUnit * 100) / 100.0);
                        textFieldPrice.setText(String.valueOf(pricePerStandardUnit));
                    }
                }
                this.calculatePrice();
            } else {

            }
        } catch (SQLException ex) {
            System.out.println(ex);
        }
    }

    public void calculatePrice() {
        if (!textFieldPrice.getText().isEmpty() && !textFieldQty.getText().isEmpty()) {
            float qty = Float.parseFloat(textFieldQty.getText());
            float amt = Float.parseFloat(textFieldPrice.getText());
            float tot = qty * amt;
            tot = (float) (Math.round(tot * 100) / 100.0);
            textFieldAmount.setText(String.valueOf(tot));
        }
    }

    public void addItemInTableView() {
        try {
            if (itemId <= 0 || comboBoxUom.getValue() == null || comboBoxLocation.getValue() == null
                    || readAmount(textFieldQty).signum() <= 0 || textFieldPrice.getText().isBlank()
                    || readAmount(textFieldPrice).signum() < 0 || textFieldAmount.getText().isBlank()) {
                throw new IllegalArgumentException("Sélectionnez un produit, une unité et une quantité valide.");
            }
        } catch (IllegalArgumentException ex) {
            new Alert(Alert.AlertType.WARNING, "Produit, quantité ou prix invalide.").showAndWait();
            return;
        }
        if (selectedTableViewRow != 0) {
            int selectedRowNum = tableViewItem.getSelectionModel().getSelectedIndex();
            tableViewItem.getItems().remove(selectedRowNum);

            tableViewItem.getItems().add(selectedRowNum, new Item(textFieldItem.getText(), (String) comboBoxUom.getSelectionModel().getSelectedItem(),
                    Float.parseFloat(textFieldQty.getText()), Float.parseFloat(textFieldPrice.getText()), Float.parseFloat(textFieldAmount.getText()), (String) comboBoxLocation.getSelectionModel().getSelectedItem(),
                    itemId)
            );
            selectedTableViewRow = 0;
        } else {
            tableViewItem.getItems().add(new Item(textFieldItem.getText(), (String) comboBoxUom.getSelectionModel().getSelectedItem(),
                    Float.parseFloat(textFieldQty.getText()), Float.parseFloat(textFieldPrice.getText()), Float.parseFloat(textFieldAmount.getText()), (String) comboBoxLocation.getSelectionModel().getSelectedItem(),
                    itemId)
            );
        }
        this.clearHeaderForm();
        this.calculateTotalAmount();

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
    }

    @FXML
    private void calculateDueAmount() {
        float paidAmount = (float) 0.0;
        float paybleAmount = Float.parseFloat(textFieldTotalPaybleAmount.getText());
        if (!textFieldTotalPaidAmount.getText().isEmpty()) {
            paidAmount = Float.parseFloat(textFieldTotalPaidAmount.getText());
        }

        textFieldTotalDueAmount.setText(Float.toString(paybleAmount - paidAmount));
    }

    @FXML
    private void calculateTotalAmount() {
        float amount = 0;
        float quantity = 0;
        float other = 0;
        amount = tableViewItem.getItems().stream().map((item) -> item.getAmount()).reduce(amount, (accumulator, _item) -> accumulator + _item);

        quantity = tableViewItem.getItems().stream().map((item) -> item.getQuantity()).reduce(quantity, (accumulator, _item) -> accumulator + _item);

        try {
            other = Float.parseFloat(textFieldTotalOther.getText());
        } catch (Exception e) {

        }
        textFieldTotalPaybleAmount.setText(Float.toString(amount + other));

        textFieldTotalQuantity.setText(Float.toString(quantity));
        textFieldTotalAmount.setText(Float.toString(amount));
        calculateDueAmount();
    }

    public void getSelectedRowTableView() {
        List<Item> collect = (List<Item>) tableViewItem.getSelectionModel().getSelectedItems().stream().collect(Collectors.toList());
        if (collect.size() > 0) {
            selectedTableViewRow = 1;
            itemId = collect.get(0).getItemId();
            textFieldItem.setText(collect.get(0).getItem());
            comboBoxUom.getItems().clear();
            comboBoxUom.getItems().add(collect.get(0).getUom());
            comboBoxUom.getSelectionModel().select(collect.get(0).getUom());
            textFieldQty.setText(Float.toString(collect.get(0).getQuantity()));
            comboBoxLocation.getSelectionModel().select(collect.get(0).getLocation());
            textFieldPrice.setText(Float.toString(collect.get(0).getPrice()));
            textFieldAmount.setText(Float.toString(collect.get(0).getAmount()));
        }
    }

    public void deleteTableViewRow() {
        int selectedRowNum = tableViewItem.getSelectionModel().getSelectedIndex();
        if (selectedRowNum >= 0) {
            tableViewItem.getItems().remove(selectedRowNum);
        }
        this.clearHeaderForm();
    }

    @FXML
    private void save() {
        if (PREVIEW_ONLY) {
            new Alert(Alert.AlertType.INFORMATION, "Enregistrement désactivé : règles de stock à valider.").showAndWait();
            return;
        }

        if (tableViewItem.getItems().isEmpty()) {
            new Alert(Alert.AlertType.WARNING,
                    "Ajoutez au moins un produit.")
                    .showAndWait();
            return;
        }

        try {
            BigDecimal payable =
                    readAmount(textFieldTotalPaybleAmount);

            BigDecimal paid =
                    readAmount(textFieldTotalPaidAmount);

            if (date.getValue() == null) {
                throw new IllegalArgumentException(
                        "Veuillez sélectionner une date.");
            }

            if (payable.signum() <= 0) {
                throw new IllegalArgumentException(
                        "Le montant total doit être positif.");
            }

            if (paid.signum() < 0 || paid.compareTo(payable) > 0) {
                throw new IllegalArgumentException(
                        "Le montant payé est invalide.");
            }

        } catch (IllegalArgumentException ex) {
            new Alert(Alert.AlertType.WARNING, ex.getMessage())
                    .showAndWait();
            return;
        }

        if (con == null) {
            new Alert(Alert.AlertType.ERROR,
                    "Base de données non connectée.")
                    .showAndWait();
            return;
        }

        // NOUVEAU (Anouar) : on refuse la vente si le stock est insuffisant.
        // Le contrôle se fait avant l'enregistrement, donc rien n'est écrit en base.
        try {
            String erreurStock = verifierStock();
            if (erreurStock != null) {
                new Alert(Alert.AlertType.WARNING, erreurStock).showAndWait();
                return;
            }
        } catch (SQLException ex) {
            new Alert(Alert.AlertType.ERROR,
                    "Impossible de vérifier le stock : " + ex.getMessage())
                    .showAndWait();
            return;
        }

        try {
            if (!con.getAutoCommit()) {
                throw new SQLException(
                        "Une transaction est déjà active.");
            }

            con.setAutoCommit(false);
            boolean transactionResolved = false;

            try {
                long orderId;

                // 1. Générer l'identifiant de la vente
                try (Statement stmt = con.createStatement();
                     ResultSet rs = stmt.executeQuery(
                             "SELECT sales_order_id.NEXTVAL FROM dual")) {

                    if (!rs.next()) {
                        throw new SQLException("Identifiant introuvable");
                    }

                    orderId = rs.getLong(1);
                }

                // 2. Enregistrer la vente
                String sql = """
                    INSERT INTO sales (
                        order_id, invoice_date,
                        total_quantity, total_amount,
                        other_amount, total_payble_amount,
                        total_paid_amount, total_due_amount,
                        party_name, party_contact,
                        currency, taux, remarks
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """;

                try (PreparedStatement ps = con.prepareStatement(sql)) {

                    ps.setLong(1, orderId);
                    ps.setDate(2, java.sql.Date.valueOf(date.getValue()));

                    ps.setBigDecimal(3, readAmount(textFieldTotalQuantity));
                    ps.setBigDecimal(4, readAmount(textFieldTotalAmount));
                    ps.setBigDecimal(5, readAmount(textFieldTotalOther));
                    ps.setBigDecimal(6, readAmount(textFieldTotalPaybleAmount));
                    ps.setBigDecimal(7, readAmount(textFieldTotalPaidAmount));
                    ps.setBigDecimal(8, readAmount(textFieldTotalDueAmount));

                    ps.setString(9, textFieldParty.getText());
                    ps.setString(10, textFieldContact.getText());
                    ps.setString(11, (String) comboBoxCurrency.getValue());
                    ps.setBigDecimal(12, readAmount(textFieldTaux));
                    ps.setString(13, textFieldRemarks.getText());

                    ps.executeUpdate();
                }

                // 3. Enregistrer les produits de la vente
                String detailsSql = """
                    INSERT INTO sale_details (
                        order_id, item_id, item_name,
                        location, uom, quantity, price, amount
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """;

                try (PreparedStatement ps =
                             con.prepareStatement(detailsSql)) {

                    for (Item item : tableViewItem.getItems()) {

                        ps.setLong(1, orderId);
                        ps.setLong(2, item.getItemId());
                        ps.setString(3, item.getItem());
                        ps.setString(4, item.getLocation());
                        ps.setString(5, item.getUom());
                        ps.setFloat(6, item.getQuantity());
                        ps.setFloat(7, item.getPrice());
                        ps.setFloat(8, item.getAmount());

                        ps.addBatch();
                    }

                    ps.executeBatch();
                }

                // Le stock a déjà été vérifié avant la transaction (verifierStock).
                // La vue V_STOCK se met à jour toute seule après l'insertion des lignes.

                // 4. Valider la transaction
                con.commit();
                transactionResolved = true;
                lastSavedOrderId = orderId;

            } catch (Exception ex) {
                try {
                    con.rollback();
                    transactionResolved = true;
                } catch (SQLException rollbackError) {
                    ex.addSuppressed(rollbackError);
                    // Do not restore autoCommit on an unresolved transaction.
                    try { con.close(); }
                    catch (SQLException closeError) { ex.addSuppressed(closeError); }
                }
                throw ex;
            } finally {
                if (transactionResolved && !con.isClosed()) {
                    con.setAutoCommit(true);
                }
            }

        } catch (Exception ex) {

            new Alert(Alert.AlertType.ERROR,
                    "Erreur : " + ex.getMessage())
                    .showAndWait();

            ex.printStackTrace();
            return;
        }

        // 5. Afficher la confirmation
        new Alert(Alert.AlertType.INFORMATION,
                "Vente enregistrée avec succès !")
                .showAndWait();

        // 6. Générer la facture
        printInvoice();

        // 7. Réinitialiser le formulaire
        clearFooterForm();
        textFieldItem.requestFocus();
    }
    /**
     * NOUVEAU (Anouar) : contrôle de stock avant la vente.
     *
     * Pour chaque produit de la facture, on additionne les quantités demandées
     * (le même produit peut être sur plusieurs lignes), puis on compare avec
     * la quantité disponible dans la vue V_STOCK.
     *
     * Retourne null si tout va bien, ou un message d'erreur en français
     * si un produit n'a pas assez de stock.
     *
     * Même principe que le contrôle déjà fait dans AddPurchaseReturnController.
     */
    private String verifierStock() throws SQLException {
        // Étape 1 : total demandé par produit (clé = item_id)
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

        // Étape 2 : comparer avec le stock disponible dans V_STOCK
        String sql = "SELECT NVL(quantity, 0) AS qty FROM v_stock WHERE item_id = ?";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            for (Map.Entry<Long, Float> ligne : demandeParProduit.entrySet()) {
                ps.setLong(1, ligne.getKey());
                float disponible = 0;
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        disponible = rs.getFloat("qty");
                    }
                }
                float demande = ligne.getValue();
                if (demande > disponible) {
                    return "Stock insuffisant pour : " + nomParProduit.get(ligne.getKey())
                            + "\nStock disponible : " + disponible
                            + "\nQuantité demandée : " + demande
                            + "\n\nLa vente n'a pas été enregistrée.";
                }
            }
        }
        return null; // aucun problème de stock
    }

    // added by ali ( méthode utilitaire )
    private BigDecimal readAmount(TextField field) {

        String value = field.getText();

        if (value == null || value.isBlank()) {
            return BigDecimal.ZERO;
        }

        return new BigDecimal(
                value.trim().replace(",", ".")
        );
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
    }

    private void setCustomer() {
    }

    public void printInvoice() {
        try (InputStream sourceFile =
                     getClass().getResourceAsStream("/print/Invoice.jrxml")) {

            if (sourceFile == null) {
                throw new IllegalStateException(
                        "Invoice.jrxml introuvable"
                );
            }
            JasperReport jr = JasperCompileManager.compileReport(sourceFile);
            HashMap<String, Object> para = new HashMap<>();
            para.put("invoiceNo", lastSavedOrderId > 0 ? "SHOP01/" + lastSavedOrderId : "BROUILLON");
            para.put("party", textFieldParty.getText());
            para.put("currency", comboBoxCurrency.getValue());
            para.put("taux", textFieldTaux.getText());
            para.put("contact", textFieldContact.getText());
            para.put("totalQuantity", textFieldTotalQuantity.getText());
            para.put("totalAmount", textFieldTotalAmount.getText());
            para.put("otherAmount", textFieldTotalOther.getText());
            para.put("paybleAmount", textFieldTotalPaybleAmount.getText());
            para.put("paidAmount", textFieldTotalPaidAmount.getText());
            para.put("dueAmount", textFieldTotalDueAmount.getText());
            para.put("remarks", textFieldRemarks.getText());
            para.put("point1", "Lorem Ipsum is simply dummy text of the printing and typesetting industry.");
            para.put("point2", "If you have any questions concerning this invoice, use the following contact information:");
            para.put("point3", "+243 999999999, sales@example.com");

            ArrayList<Item> plist = new ArrayList<>();

            for (Item item : tableViewItem.getItems()) {
                plist.add(new Item(item.getItem(), item.getUom(), item.getQuantity(), item.getPrice(), item.getAmount(), item.getLocation(), item.getItemId()));
            }

            JRBeanCollectionDataSource jcs = new JRBeanCollectionDataSource(plist);
            JasperPrint jp = JasperFillManager.fillReport(jr, para, jcs);
            JasperViewer.viewReport(jp, false);

        } catch (Exception ex) {
            Logger.getLogger(AddSalesController.class.getName()).log(Level.SEVERE, "Invoice generation failed", ex);
            new Alert(Alert.AlertType.ERROR, "Facture non générée : " + ex.getMessage()).showAndWait();
        }
    }

    @FXML
    private void searchCustomer() {
        if (con == null) return;
        String searchText = textFieldParty.getText();
        customers.clear();
        if (searchText != null && searchText.length() > 2) {
            try {
                Statement stmt = con.createStatement();
                String query = "select * from customers where upper(name) LIKE upper(?)";
                PreparedStatement pstmt = con.prepareStatement(query);
                pstmt.setString(1, "%" + searchText + "%");
                ResultSet rs = pstmt.executeQuery();

                while (rs.next()) {
                    customers.add(rs.getString("NAME"));
                }

            } catch (SQLException ex) {
//                Logger.getLogger(Dashboard.class.getName()).log(Level.SEVERE, null, ex);
            }
        }
    }
}
