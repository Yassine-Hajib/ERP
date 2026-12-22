/*
 * Adapted from Store POS by Ramesh Godara (MIT).
 * ERP - Sales returns. See LICENSE-Store-POS.txt.
 */
package controller;

import database.DbConnection;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URL;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Window;
import org.controlsfx.control.textfield.TextFields;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.data.JRMapCollectionDataSource;
import net.sf.jasperreports.view.JasperViewer;

/**
 * Formulaire de retour client. Les deux tables historiques sont conservees.
 * Base commune du formulaire de creation et du formulaire de modification.
 */
public class AddSalesReturnController implements Initializable {
    private static final Logger LOG = Logger.getLogger(AddSalesReturnController.class.getName());
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final int MONEY_SCALE = 2;

    @FXML protected TextField textFieldItem, textFieldQty, textFieldPrice, textFieldAmount;
    @FXML protected ComboBox<String> comboBoxUom, comboBoxLocation;
    @FXML protected TableView<ReturnLine> tableViewItem;
    @FXML protected TextField textFieldTotalQuantity, textFieldTotalAmount, textFieldTotalOther;
    @FXML protected TextField textFieldTotalPaybleAmount, textFieldTotalPaidAmount, textFieldTotalDueAmount;
    @FXML protected TextField textFieldParty, textFieldContact, textFieldRemarks;
    @FXML protected DatePicker date;
    @FXML protected Button buttonSave;

    private volatile List<Product> products = List.of();
    private volatile List<String> customers = List.of();
    private Product selectedProduct;
    private ReturnLine selectedLine;
    private boolean changingFields;
    protected boolean databaseReady;

    protected record ReturnLine(long itemId, String itemName, String uom,
                                String location, BigDecimal quantity, BigDecimal price,
                                BigDecimal amount) { }
    private record Product(long id, String code, String name, String packUnit,
                           String standardUnit, BigDecimal packSize, BigDecimal salePrice,
                           String label) { }
    private record ProductUnit(long itemId, String uom) { }
    protected record Document(LocalDate invoiceDate, String party, String contact,
                              String remarks, List<ReturnLine> lines, BigDecimal quantity,
                              BigDecimal amount, BigDecimal other, BigDecimal payable,
                              BigDecimal paid, BigDecimal due) { }
    @FunctionalInterface
    protected interface SqlWork<T> { T run(Connection connection) throws SQLException; }

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        buildTable();
        comboBoxLocation.getItems().setAll("Rack", "Depot", "Display");
        comboBoxLocation.setValue("Depot");
        date.setValue(LocalDate.now());
        textFieldTotalOther.setText("0");
        textFieldTotalPaidAmount.setText("0");
        textFieldQty.textProperty().addListener((o, a, b) -> calculatePrice());
        textFieldPrice.textProperty().addListener((o, a, b) -> calculatePrice());
        textFieldTotalOther.textProperty().addListener((o, a, b) -> calculateTotalAmount());
        textFieldTotalPaidAmount.textProperty().addListener((o, a, b) -> calculateTotalAmount());
        textFieldItem.textProperty().addListener((o, a, b) -> {
            if (!changingFields && selectedProduct != null && !selectedProduct.label().equals(b)) {
                selectedProduct = null;
                comboBoxUom.getItems().clear();
                textFieldPrice.clear();
            }
        });
        // La fonction ControlsFX travaille sur des listes immuables et non sur JDBC.
        TextFields.bindAutoCompletion(textFieldItem, request -> {
            String term = normalized(request.getUserText());
            if (term.isEmpty()) return List.<String>of();
            return products.stream().filter(p -> normalized(p.label()).contains(term)
                            || normalized(p.code()).contains(term))
                    .map(Product::label).limit(40).toList();
        }).setOnAutoCompleted(e -> selectProduct(findProduct(e.getCompletion())));
        TextFields.bindAutoCompletion(textFieldParty, request -> {
            String term = normalized(request.getUserText());
            if (term.isEmpty()) return List.<String>of();
            return customers.stream().filter(c -> normalized(c).contains(term))
                    .limit(40).toList();
        });
        calculateTotalAmount();

        try {
            loadCatalog();
            databaseReady = true;
        } catch (SQLException | RuntimeException ex) {
            databaseReady = false;
            buttonSave.setDisable(true);
            showError("Impossible de charger le catalogue. Verifiez Oracle puis rouvrez le module.", ex);
        }
    }

    protected static Connection connection() throws SQLException {
        DbConnection db = DbConnection.getDatabaseConnection();
        Connection con = db == null ? null : db.getConnection();
        if (con == null || con.isClosed()) {
            throw new SQLException("Connexion Oracle indisponible.");
        }
        return con;
    }

    private void loadCatalog() throws SQLException {
        Connection con = connection();
        String sql = """
            SELECT i.item_id, i.code, i.name, i.pack_size, p.name pack_unit,
                   s.name standard_unit, ip.sale_price
            FROM items i
            LEFT JOIN uoms p ON p.uom_id = i.pack_unit_id
            LEFT JOIN uoms s ON s.uom_id = i.standard_unit_id
            LEFT JOIN (
                SELECT item_id, sale_price,
                       ROW_NUMBER() OVER (PARTITION BY item_id
                           ORDER BY effective_from DESC NULLS LAST, item_price_id DESC) rn
                FROM item_prices
                WHERE effective_from <= TRUNC(SYSDATE)
                  AND (effective_to IS NULL OR effective_to >= TRUNC(SYSDATE))
            ) ip ON ip.item_id = i.item_id AND ip.rn = 1
            ORDER BY i.name, i.item_id
            """;
        List<Product> loaded = new ArrayList<>();
        try (PreparedStatement ps = con.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String name = rs.getString("name");
                String code = rs.getString("code");
                if (name == null || name.isBlank()) continue;
                long id = rs.getLong("item_id");
                String label = name + " [" + (code == null || code.isBlank() ? id : code) + "]";
                loaded.add(new Product(id, code, name, rs.getString("pack_unit"),
                        rs.getString("standard_unit"), rs.getBigDecimal("pack_size"),
                        rs.getBigDecimal("sale_price"), label));
            }
        }
        products = List.copyOf(loaded);
        List<String> names = new ArrayList<>();
        try (PreparedStatement ps = con.prepareStatement("""
                SELECT name FROM customers WHERE name IS NOT NULL
                UNION
                SELECT party_name FROM sales WHERE party_name IS NOT NULL
                ORDER BY 1
                """); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) names.add(rs.getString(1));
        }
        customers = List.copyOf(names);
    }

    private static String normalized(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private Product findProduct(String input) {
        String search = normalized(input);
        if (search.isBlank()) return null;
        List<Product> exact = products.stream().filter(p -> normalized(p.label()).equals(search)
                || normalized(p.code()).equals(search) || normalized(p.name()).equals(search)).toList();
        return exact.size() == 1 ? exact.get(0) : null;
    }

    private void selectProduct(Product product) {
        if (product == null) return;
        changingFields = true;
        try {
            selectedProduct = product;
            textFieldItem.setText(product.label());
            comboBoxUom.getItems().clear();
            if (product.packUnit() != null) comboBoxUom.getItems().add(product.packUnit());
            if (product.standardUnit() != null && !comboBoxUom.getItems().contains(product.standardUnit())) {
                comboBoxUom.getItems().add(product.standardUnit());
            }
            if (!comboBoxUom.getItems().isEmpty()) comboBoxUom.setValue(comboBoxUom.getItems().get(0));
        } finally {
            changingFields = false;
        }
        setPrice();
    }

    @FXML public void searchItem() {
        Product product = findProduct(textFieldItem.getText());
        if (product != null && selectedProduct != product) selectProduct(product);
    }

    @FXML public void searchCustomer() {
        // Suggestions ControlsFX gerees par la liaison en initialize().
    }

    @FXML public void setPrice() {
        if (changingFields || selectedProduct == null) return;
        String unit = comboBoxUom.getValue();
        BigDecimal price = selectedProduct.salePrice();
        if (unit == null || price == null) {
            textFieldPrice.clear();
            return;
        }
        if (unit.equals(selectedProduct.standardUnit()) && !unit.equals(selectedProduct.packUnit())) {
            BigDecimal size = selectedProduct.packSize();
            if (size == null || size.signum() <= 0) {
                textFieldPrice.clear();
                return;
            }
            price = price.divide(size, 6, RoundingMode.HALF_UP);
        }
        textFieldPrice.setText(format(price));
        calculatePrice();
    }

    @FXML public void calculatePrice() {
        try {
            BigDecimal qty = decimal(textFieldQty.getText(), "Quantite", false);
            BigDecimal price = decimal(textFieldPrice.getText(), "Prix", false);
            if (qty.signum() <= 0 || price.signum() < 0) throw new IllegalArgumentException();
            textFieldAmount.setText(format(money(qty.multiply(price))));
        } catch (IllegalArgumentException ex) {
            textFieldAmount.clear();
        }
    }

    private void buildTable() {
        TableColumn<ReturnLine, String> item = new TableColumn<>("Item");
        item.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().itemName()));
        item.setPrefWidth(370);
        TableColumn<ReturnLine, String> uom = new TableColumn<>("Uom");
        uom.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().uom()));
        TableColumn<ReturnLine, BigDecimal> qty = new TableColumn<>("Quantity");
        qty.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().quantity()));
        TableColumn<ReturnLine, String> location = new TableColumn<>("Location");
        location.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().location()));
        TableColumn<ReturnLine, BigDecimal> price = new TableColumn<>("Price");
        price.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().price()));
        TableColumn<ReturnLine, BigDecimal> amount = new TableColumn<>("Amount");
        amount.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().amount()));
        tableViewItem.getColumns().setAll(List.of(item, uom, qty, location, price, amount));
    }

    @FXML public void addItemInTableView() {
        try {
            if (selectedProduct == null) selectedProduct = findProduct(textFieldItem.getText());
            if (selectedProduct == null) throw new IllegalArgumentException("Selectionnez un article du catalogue.");
            String unit = comboBoxUom.getValue();
            String location = comboBoxLocation.getValue();
            if (unit == null || unit.isBlank() || location == null || location.isBlank()) {
                throw new IllegalArgumentException("Selectionnez l'unite et l'emplacement.");
            }
            if (!unit.equals(selectedProduct.packUnit()) && !unit.equals(selectedProduct.standardUnit())) {
                throw new IllegalArgumentException("Unite non valide pour cet article.");
            }
            BigDecimal qty = decimal(textFieldQty.getText(), "Quantite", false);
            BigDecimal price = decimal(textFieldPrice.getText(), "Prix", false);
            if (qty.signum() <= 0 || price.signum() < 0) {
                throw new IllegalArgumentException("Quantite strictement positive et prix non negatif requis.");
            }
            ReturnLine line = new ReturnLine(selectedProduct.id(), selectedProduct.name(), unit, location,
                    qty, price, money(qty.multiply(price)));
            int index = selectedLine == null ? -1 : tableViewItem.getItems().indexOf(selectedLine);
            if (index >= 0) tableViewItem.getItems().set(index, line);
            else tableViewItem.getItems().add(line);
            clearHeaderForm();
            calculateTotalAmount();
        } catch (IllegalArgumentException ex) {
            showAlert(Alert.AlertType.WARNING, "Validation", ex.getMessage());
        }
    }

    @FXML public void getSelectedRowTableView() {
        ReturnLine line = tableViewItem.getSelectionModel().getSelectedItem();
        if (line == null) return;
        changingFields = true;
        try {
            selectedLine = line;
            selectedProduct = products.stream().filter(p -> p.id() == line.itemId()).findFirst().orElse(null);
            textFieldItem.setText(selectedProduct == null ? line.itemName() : selectedProduct.label());
            comboBoxUom.getItems().clear();
            if (selectedProduct != null) {
                if (selectedProduct.packUnit() != null) comboBoxUom.getItems().add(selectedProduct.packUnit());
                if (selectedProduct.standardUnit() != null && !comboBoxUom.getItems().contains(selectedProduct.standardUnit())) {
                    comboBoxUom.getItems().add(selectedProduct.standardUnit());
                }
            }
            if (!comboBoxUom.getItems().contains(line.uom())) comboBoxUom.getItems().add(line.uom());
            comboBoxUom.setValue(line.uom());
            comboBoxLocation.setValue(line.location());
            textFieldQty.setText(format(line.quantity()));
            textFieldPrice.setText(format(line.price()));
        } finally {
            changingFields = false;
        }
        calculatePrice();
    }

    @FXML public void deleteTableViewRow() {
        ReturnLine line = tableViewItem.getSelectionModel().getSelectedItem();
        if (line != null) tableViewItem.getItems().remove(line);
        clearHeaderForm();
        calculateTotalAmount();
    }

    @FXML public void clearHeaderForm() {
        changingFields = true;
        try {
            selectedLine = null;
            selectedProduct = null;
            tableViewItem.getSelectionModel().clearSelection();
            textFieldItem.clear();
            comboBoxUom.getItems().clear();
            textFieldQty.clear();
            textFieldPrice.clear();
            textFieldAmount.clear();
        } finally {
            changingFields = false;
        }
        textFieldItem.requestFocus();
    }

    @FXML public void clearWholeForm() {
        clearHeaderForm();
        tableViewItem.getItems().clear();
        textFieldParty.clear();
        textFieldContact.clear();
        textFieldRemarks.clear();
        textFieldTotalOther.setText("0");
        textFieldTotalPaidAmount.setText("0");
        date.setValue(LocalDate.now());
        comboBoxLocation.setValue("Depot");
        calculateTotalAmount();
    }

    protected static BigDecimal decimal(String raw, String field, boolean optional) {
        if (raw == null || raw.trim().isEmpty()) {
            if (optional) return ZERO;
            throw new IllegalArgumentException(field + " obligatoire.");
        }
        try {
            String value = raw.trim().replace(',', '.');
            if (!value.matches("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)")) throw new NumberFormatException();
            BigDecimal n = new BigDecimal(value).stripTrailingZeros();
            if (n.scale() > 6 || n.abs().compareTo(new BigDecimal("1000000000000")) >= 0) {
                throw new NumberFormatException();
            }
            return n.scale() < 0 ? n.setScale(0) : n;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(field + " invalide (maximum 6 decimales).");
        }
    }

    protected static BigDecimal money(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    static String format(BigDecimal value) {
        return value == null ? "0" : value.stripTrailingZeros().toPlainString();
    }

    @FXML public void calculateDueAmount() { calculateTotalAmount(); }

    @FXML public void calculateTotalAmount() {
        BigDecimal qty = ZERO, amount = ZERO;
        for (ReturnLine line : tableViewItem.getItems()) {
            qty = qty.add(line.quantity());
            amount = amount.add(line.amount());
        }
        textFieldTotalQuantity.setText(format(qty));
        textFieldTotalAmount.setText(format(money(amount)));
        try {
            BigDecimal other = money(decimal(textFieldTotalOther.getText(), "Other", true));
            BigDecimal paid = money(decimal(textFieldTotalPaidAmount.getText(), "Paid", true));
            BigDecimal payable = money(amount.add(other));
            textFieldTotalPaybleAmount.setText(format(payable));
            textFieldTotalDueAmount.setText(format(payable.subtract(paid)));
        } catch (IllegalArgumentException ex) {
            textFieldTotalPaybleAmount.clear();
            textFieldTotalDueAmount.clear();
        }
    }

    protected Document formDocument() {
        if (!databaseReady) throw new IllegalArgumentException("Connexion ou catalogue indisponible.");
        if (!textFieldItem.getText().isBlank()) {
            throw new IllegalArgumentException("Validez la ligne avec Add/Update ou effacez-la avec Clear.");
        }
        if (tableViewItem.getItems().isEmpty()) throw new IllegalArgumentException("Ajoutez au moins un article.");
        LocalDate d = date.getValue();
        if (d == null || d.isAfter(LocalDate.now())) throw new IllegalArgumentException("Date de retour invalide.");
        String party = textFieldParty.getText().trim();
        String contact = textFieldContact.getText().trim();
        String remarks = textFieldRemarks.getText().trim();
        if (party.isBlank()) throw new IllegalArgumentException("Client obligatoire.");
        if (party.length() > 120 || contact.length() > 40 || remarks.length() > 1200) {
            throw new IllegalArgumentException("Client, contact ou remarques trop longs.");
        }
        List<ReturnLine> lines = List.copyOf(tableViewItem.getItems());
        BigDecimal qty = ZERO, amount = ZERO;
        for (ReturnLine line : lines) {
            if (line.itemId() <= 0 || line.quantity().signum() <= 0 || line.price().signum() < 0
                    || line.uom() == null || line.uom().isBlank() || line.location() == null || line.location().isBlank()) {
                throw new IllegalArgumentException("Une ligne du retour est invalide ou sans emplacement.");
            }
            qty = qty.add(line.quantity());
            amount = amount.add(line.amount());
        }
        amount = money(amount);
        BigDecimal other = money(decimal(textFieldTotalOther.getText(), "Other", true));
        BigDecimal paid = money(decimal(textFieldTotalPaidAmount.getText(), "Paid", true));
        BigDecimal payable = money(amount.add(other));
        if (payable.signum() < 0 || paid.signum() < 0 || paid.compareTo(payable) > 0) {
            throw new IllegalArgumentException("Le montant paye doit etre compris entre 0 et le total payable.");
        }
        return new Document(d, party, contact, remarks, lines, qty, amount, other, payable, paid,
                money(payable.subtract(paid)));
    }

    /**
     * Controle transitoire: quantites vendues moins retours deja enregistres
     * pour le meme nom de client, le meme article et la meme unite.
     * Le schema ne possede pas de lien retour -> facture initiale.
     */
    protected static void validateReturnQuantities(Connection con, Document doc, Long currentId) throws SQLException {
        try (PreparedStatement lock = con.prepareStatement("""
                SELECT order_id FROM sales WHERE UPPER(TRIM(party_name)) = UPPER(TRIM(?))
                ORDER BY order_id FOR UPDATE
                """)) {
            lock.setString(1, doc.party());
            try (ResultSet rs = lock.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("Aucune vente trouvee pour ce client.");
                while (rs.next()) { /* Verrouiller les ventes de ce client. */ }
            }
        }
        Map<ProductUnit, BigDecimal> requested = new LinkedHashMap<>();
        for (ReturnLine line : doc.lines()) {
            requested.merge(new ProductUnit(line.itemId(), normalized(line.uom())), line.quantity(), BigDecimal::add);
        }
        String soldSql = """
                SELECT NVL(SUM(d.quantity), 0) FROM sales s
                JOIN sale_details d ON d.order_id = s.order_id
                WHERE UPPER(TRIM(s.party_name)) = UPPER(TRIM(?))
                  AND d.item_id = ? AND UPPER(TRIM(d.uom)) = ?
                  AND s.invoice_date < ?
                """;
        // Compte tous les retours deja enregistres, y compris ceux posterieurs.
        String returnedSql = """
                SELECT NVL(SUM(d.quantity), 0) FROM sale_returns r
                JOIN sale_return_details d ON d.order_id = r.order_id
                WHERE UPPER(TRIM(r.party_name)) = UPPER(TRIM(?))
                  AND d.item_id = ? AND UPPER(TRIM(d.uom)) = ?
                """ + (currentId == null ? "" : " AND r.order_id <> ?");
        try (PreparedStatement sold = con.prepareStatement(soldSql);
             PreparedStatement returned = con.prepareStatement(returnedSql)) {
            for (var entry : requested.entrySet()) {
                ProductUnit key = entry.getKey();
                sold.setString(1, doc.party());
                sold.setLong(2, key.itemId());
                sold.setString(3, key.uom());
                sold.setDate(4, Date.valueOf(doc.invoiceDate().plusDays(1)));
                returned.setString(1, doc.party());
                returned.setLong(2, key.itemId());
                returned.setString(3, key.uom());
                if (currentId != null) returned.setLong(4, currentId);
                BigDecimal available;
                try (ResultSet sr = sold.executeQuery(); ResultSet rr = returned.executeQuery()) {
                    sr.next(); rr.next();
                    available = sr.getBigDecimal(1).subtract(rr.getBigDecimal(1).max(ZERO)).max(ZERO);
                }
                if (entry.getValue().compareTo(available) > 0) {
                    String label = doc.lines().stream().filter(l -> l.itemId() == key.itemId())
                            .map(ReturnLine::itemName).findFirst().orElse(Long.toString(key.itemId()));
                    throw new IllegalArgumentException("Retour excessif : " + label + " (" + key.uom()
                            + "). Quantite restante : " + format(available));
                }
            }
        }
    }

    protected static <T> T transaction(SqlWork<T> work) throws SQLException {
        Connection con = connection();
        // Ne jamais commiter une transaction ouverte par un autre module.
        if (!con.getAutoCommit()) throw new SQLException("Connexion deja en transaction. Fermez l'operation precedente.");
        con.setAutoCommit(false);
        boolean finished = false;
        try {
            T value = work.run(con);
            con.commit();
            finished = true;
            return value;
        } catch (SQLException | RuntimeException ex) {
            try {
                con.rollback();
                finished = true;
            } catch (SQLException rollbackError) {
                ex.addSuppressed(rollbackError);
                LOG.log(Level.SEVERE, "Rollback impossible. Reconnexion necessaire.", rollbackError);
            }
            throw ex;
        } finally {
            if (finished) {
                try { con.setAutoCommit(true); }
                catch (SQLException ex) {
                    LOG.log(Level.SEVERE, "Impossible de restaurer autoCommit. Reconnexion necessaire.", ex);
                }
            }
        }
    }

    protected static long nextId(Connection con) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("SELECT sale_returns_order_id.NEXTVAL FROM dual");
             ResultSet rs = ps.executeQuery()) {
            if (!rs.next()) throw new SQLException("Sequence SALE_RETURNS_ORDER_ID indisponible.");
            return rs.getLong(1);
        }
    }

    protected static void lockReturn(Connection con, long id) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("SELECT order_id FROM sale_returns WHERE order_id = ? FOR UPDATE")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("Retour introuvable : " + id);
            }
        }
    }

    protected static void writeHeader(Connection con, long id, Document doc, boolean update) throws SQLException {
        String sql = update ? """
            UPDATE sale_returns SET invoice_date=?, total_quantity=?, total_amount=?, other_amount=?,
                total_payble_amount=?, total_paid_amount=?, total_due_amount=?, party_name=?,
                party_contact=?, remarks=? WHERE order_id=?
            """ : """
            INSERT INTO sale_returns (invoice_date,total_quantity,total_amount,other_amount,total_payble_amount,
                total_paid_amount,total_due_amount,party_name,party_contact,remarks,order_id,created_on)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,SYSDATE)
            """;
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setDate(1, Date.valueOf(doc.invoiceDate()));
            ps.setBigDecimal(2, doc.quantity());
            ps.setBigDecimal(3, doc.amount());
            ps.setBigDecimal(4, doc.other());
            ps.setBigDecimal(5, doc.payable());
            ps.setBigDecimal(6, doc.paid());
            ps.setBigDecimal(7, doc.due());
            ps.setString(8, doc.party());
            ps.setString(9, doc.contact());
            ps.setString(10, doc.remarks());
            ps.setLong(11, id);
            if (ps.executeUpdate() != 1) throw new SQLException("Ecriture de l'en-tete impossible.");
        }
    }

    protected static void deleteDetails(Connection con, long id) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("DELETE FROM sale_return_details WHERE order_id=?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    protected static void writeDetails(Connection con, long id, List<ReturnLine> lines) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("""
                INSERT INTO sale_return_details
                    (order_id,item_id,item_name,location,uom,quantity,price,amount)
                VALUES (?,?,?,?,?,?,?,?)
                """)) {
            for (ReturnLine line : lines) {
                ps.setLong(1, id);
                ps.setLong(2, line.itemId());
                ps.setString(3, line.itemName());
                ps.setString(4, line.location());
                ps.setString(5, line.uom());
                ps.setBigDecimal(6, line.quantity());
                ps.setBigDecimal(7, line.price());
                ps.setBigDecimal(8, line.amount());
                ps.addBatch();
            }
            int[] results = ps.executeBatch();
            if (results.length != lines.size()) throw new SQLException("Insertion incomplete des lignes.");
            for (int result : results) {
                if (result != 1 && result != java.sql.Statement.SUCCESS_NO_INFO) {
                    throw new SQLException("Une ligne n'a pas ete enregistree.");
                }
            }
        }
    }

    @FXML public void save() {
        if (buttonSave.isDisabled()) return;
        try {
            Document doc = formDocument();
            long id = transaction(con -> {
                validateReturnQuantities(con, doc, null);
                long newId = nextId(con);
                writeHeader(con, newId, doc, false);
                writeDetails(con, newId, doc.lines());
                return newId;
            });
            showAlert(Alert.AlertType.INFORMATION, "Retour enregistre", "Retour client n° " + id + " enregistre.");
            clearWholeForm();
            printReceipt(id, doc);
        } catch (IllegalArgumentException ex) {
            showAlert(Alert.AlertType.WARNING, "Validation", ex.getMessage());
        } catch (SQLException | RuntimeException ex) {
            showError("Impossible d'enregistrer le retour. Verifiez la base avant une nouvelle tentative.", ex);
        }
    }

    protected void printReceipt(long id, Document doc) {
        // L'impression est separee de la transaction: un echec ne reinsert pas le retour.
        try (InputStream source = getClass().getResourceAsStream("/print/SalesReturnReceipt.jrxml")) {
            if (source == null) throw new IllegalStateException("SalesReturnReceipt.jrxml introuvable.");
            Map<String, Object> parameters = new HashMap<>();
            parameters.put("RETURN_NO", Long.toString(id));
            parameters.put("RETURN_DATE", doc.invoiceDate().toString());
            parameters.put("CUSTOMER", doc.party());
            parameters.put("TOTAL", format(doc.amount()));
            parameters.put("OTHER", format(doc.other()));
            parameters.put("PAYABLE", format(doc.payable()));
            parameters.put("PAID", format(doc.paid()));
            parameters.put("DUE", format(doc.due()));
            List<Map<String, ?>> data = new ArrayList<>();
            for (ReturnLine line : doc.lines()) {
                Map<String, Object> row = new HashMap<>();
                row.put("ITEM", line.itemName());
                row.put("UOM", line.uom());
                row.put("LOCATION", line.location());
                row.put("QTY", format(line.quantity()));
                row.put("PRICE", format(line.price()));
                row.put("AMOUNT", format(line.amount()));
                data.add(row);
            }
            JasperPrint print = JasperFillManager.fillReport(JasperCompileManager.compileReport(source),
                    parameters, new JRMapCollectionDataSource(data));
            javax.swing.SwingUtilities.invokeLater(() -> {
                try { JasperViewer.viewReport(print, false); }
                catch (RuntimeException ex) { LOG.log(Level.SEVERE, "Affichage du recu impossible", ex); }
            });
        } catch (Exception ex) {
            showError("Le retour est enregistre, mais le document n'a pas pu etre genere.", ex);
        }
    }

    protected Window owner() {
        return buttonSave == null || buttonSave.getScene() == null ? null : buttonSave.getScene().getWindow();
    }

    protected void showAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        if (owner() != null) alert.initOwner(owner());
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    protected void showError(String message, Exception ex) {
        LOG.log(Level.SEVERE, message, ex);
        showAlert(Alert.AlertType.ERROR, "ERP", message + "\n" + (ex.getMessage() == null ? "" : ex.getMessage()));
    }
}
