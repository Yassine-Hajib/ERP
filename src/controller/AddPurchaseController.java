package controller;

import database.DbConnection;
import helper.AlertHelper;
import impl.org.controlsfx.autocompletion.AutoCompletionTextFieldBinding;
import impl.org.controlsfx.autocompletion.SuggestionProvider;
import java.net.URL;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.HashSet;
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
import javafx.stage.Window;
import model.Item;
import org.controlsfx.control.textfield.AutoCompletionBinding;

public class AddPurchaseController implements Initializable {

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

    public AddPurchaseController() {
        DbConnection dbc = DbConnection.getDatabaseConnection();
        con = dbc.getConnection();
    }

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        String rightPositionCSS = "-fx-alignment: CENTER-RIGHT;";
        String centerPositionCSS = "-fx-alignment: CENTER;";

        autoCompleteBinding = new AutoCompletionTextFieldBinding<>(textFieldItem, provider);
        autoCompleteBinding.setOnAutoCompleted(e -> setUomAndPrice());
        // Si le nom est modifié à la main, l'article choisi avant n'est plus valide :
        // on remet itemId à 0, il faudra re-choisir l'article dans la liste.
        textFieldItem.textProperty().addListener((observable, oldText, newText) -> itemId = 0);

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
        comboBoxLocation.getSelectionModel().select("Depot");
        date.setValue(LocalDate.now());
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
            Logger.getLogger(AddPurchaseController.class.getName()).log(Level.SEVERE, null, ex);
        }
    }

    public void setUomAndPrice() {
        String pName = textFieldItem.getText();
        String query = "SELECT a.item_id, b.name AS pack_unit, c.name AS standard_unit, NVL(a.purchase_price, 0) AS purchase_price "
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
                    textFieldPrice.setText(String.valueOf(rs.getFloat("purchase_price")));
                    itemId = rs.getLong("item_id");
                    calculatePrice();
                } else {
                    comboBoxUom.getItems().clear();
                    textFieldPrice.clear();
                    itemId = 0;
                }
            }
        } catch (SQLException ex) {
            Logger.getLogger(AddPurchaseController.class.getName()).log(Level.SEVERE, null, ex);
        }
    }

    public void setPrice() {
        String uom = comboBoxUom.getSelectionModel().getSelectedItem();
        if (uom == null) return;
        String query = "SELECT b.name AS pack_unit, NVL(a.pack_size, 1) AS pack_size, NVL(a.purchase_price, 0) AS purchase_price "
                + "FROM items a LEFT JOIN uoms b ON a.pack_unit_id = b.uom_id WHERE a.name = ?";
        try (PreparedStatement pstmt = con.prepareStatement(query)) {
            pstmt.setString(1, textFieldItem.getText());
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    float basePrice = rs.getFloat("purchase_price");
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
            Logger.getLogger(AddPurchaseController.class.getName()).log(Level.SEVERE, null, ex);
        }
    }

    public void calculatePrice() {
        float qty = parseFloatOrZero(textFieldQty.getText());
        float amt = parseFloatOrZero(textFieldPrice.getText());
        float tot = (float) (Math.round((qty * amt) * 100) / 100.0);
        textFieldAmount.setText(tot > 0 ? String.valueOf(tot) : "");
    }

    public void addItemInTableView() {
        Window owner = buttonSave.getScene().getWindow();

        // 1) L'article doit être choisi dans la liste (itemId > 0).
        //    Un nom tapé à la main sans sélection donnait item_id = 0 en base.
        if (textFieldItem.getText() == null || textFieldItem.getText().trim().isEmpty() || itemId <= 0) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, owner, "Validation",
                    "Choisissez un article dans la liste de suggestions.");
            return;
        }

        // 2) Quantité : nombre valide et strictement positif.
        Float qty = lireNombre(textFieldQty.getText());
        if (qty == null || qty <= 0) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, owner, "Validation",
                    "La quantité doit être un nombre supérieur à 0.");
            return;
        }

        // 3) Prix : nombre valide et positif ou nul (0 = article gratuit, accepté).
        Float price = lireNombre(textFieldPrice.getText());
        if (price == null || price < 0) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, owner, "Validation",
                    "Le prix doit être un nombre positif ou nul.");
            return;
        }
        float amount = (float) (Math.round((qty * price) * 100) / 100.0);
        String uom = comboBoxUom.getSelectionModel().getSelectedItem() != null
                ? comboBoxUom.getSelectionModel().getSelectedItem() : "Piece";
        String location = comboBoxLocation.getSelectionModel().getSelectedItem() != null
                ? comboBoxLocation.getSelectionModel().getSelectedItem() : "Depot";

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
            textFieldItem.setText(selected.getItem());
            itemId = selected.getItemId(); // après setText, sinon le listener le remet à 0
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
    private void save() {
        Window owner = buttonSave.getScene().getWindow();
        if (tableViewItem.getItems().isEmpty()) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, owner, "Validation", "Ajoutez au moins un article avant d'enregistrer.");
            return;
        }
        if (textFieldParty.getText() == null || textFieldParty.getText().trim().isEmpty()) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, owner, "Validation", "Veuillez saisir le nom du fournisseur.");
            return;
        }

        if (con == null) {
            AlertHelper.showAlert(Alert.AlertType.ERROR, owner, "Erreur",
                    "Connexion Oracle indisponible. Démarrez Oracle puis réessayez.");
            return;
        }

        // Date : obligatoire et pas dans le futur.
        LocalDate invoiceDate = date.getValue() != null ? date.getValue() : LocalDate.now();
        if (invoiceDate.isAfter(LocalDate.now())) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, owner, "Validation",
                    "La date de la facture ne peut pas être dans le futur.");
            return;
        }

        // Vérifier chaque ligne et RECALCULER les totaux depuis les lignes.
        // (Avant, les totaux étaient relus depuis les champs texte, modifiables à la main.)
        float totalQuantity = 0f;
        float totalAmount = 0f;
        for (Item item : tableViewItem.getItems()) {
            if (item.getItemId() <= 0 || item.getQuantity() <= 0 || item.getPrice() < 0) {
                AlertHelper.showAlert(Alert.AlertType.WARNING, owner, "Validation",
                        "Une ligne est incorrecte (article, quantité ou prix). Corrigez-la avant d'enregistrer.");
                return;
            }
            totalQuantity += item.getQuantity();
            totalAmount += item.getAmount();
        }
        totalAmount = (float) (Math.round(totalAmount * 100) / 100.0);

        // Autre montant et montant payé : nombres valides (vide = 0).
        Float otherAmount = lireNombreOuZero(textFieldTotalOther.getText());
        Float paidAmount = lireNombreOuZero(textFieldTotalPaidAmount.getText());
        if (otherAmount == null || paidAmount == null) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, owner, "Validation",
                    "Autre montant et montant payé doivent être des nombres.");
            return;
        }
        float payableAmount = (float) (Math.round((totalAmount + otherAmount) * 100) / 100.0);
        if (payableAmount < 0) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, owner, "Validation",
                    "Le montant à payer ne peut pas être négatif.");
            return;
        }
        // Le payé doit être entre 0 et le montant à payer.
        if (paidAmount < 0 || paidAmount > payableAmount) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, owner, "Validation",
                    "Le montant payé doit être entre 0 et le montant à payer (" + payableAmount + ").");
            return;
        }
        float dueAmount = (float) (Math.round((payableAmount - paidAmount) * 100) / 100.0);

        // Afficher les valeurs recalculées : l'écran montre ce qui sera enregistré.
        textFieldTotalQuantity.setText(Float.toString(totalQuantity));
        textFieldTotalAmount.setText(Float.toString(totalAmount));
        textFieldTotalPaybleAmount.setText(Float.toString(payableAmount));
        textFieldTotalDueAmount.setText(Float.toString(dueAmount));
        String insertPurchaseSql = "INSERT INTO purchases (order_id, invoice_date, total_quantity, total_amount, other_amount, "
                + "total_payble_amount, total_paid_amount, total_due_amount, party_name, party_contact, remarks, created_on) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, SYSDATE)";
        String insertDetailSql = "INSERT INTO purchase_details (order_id, item_id, item_name, location, uom, quantity, price, amount) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

        try {
            con.setAutoCommit(false);

            long posSequence;
            try (Statement stmt = con.createStatement();
                 ResultSet rs1 = stmt.executeQuery("SELECT purchases_order_id.NEXTVAL FROM dual")) {
                rs1.next();
                posSequence = rs1.getLong(1);
            }

            try (PreparedStatement psHeader = con.prepareStatement(insertPurchaseSql)) {
                psHeader.setLong(1, posSequence);
                psHeader.setDate(2, Date.valueOf(invoiceDate));
                psHeader.setFloat(3, totalQuantity);
                psHeader.setFloat(4, totalAmount);
                psHeader.setFloat(5, otherAmount);
                psHeader.setFloat(6, payableAmount);
                psHeader.setFloat(7, paidAmount);
                psHeader.setFloat(8, dueAmount);
                psHeader.setString(9, textFieldParty.getText().trim());
                psHeader.setString(10, textFieldContact.getText() != null ? textFieldContact.getText().trim() : "");
                psHeader.setString(11, textFieldRemarks.getText() != null ? textFieldRemarks.getText().trim() : "");
                psHeader.executeUpdate();
            }

            try (PreparedStatement psDetail = con.prepareStatement(insertDetailSql)) {
                for (Item item : tableViewItem.getItems()) {
                    psDetail.setLong(1, posSequence);
                    psDetail.setLong(2, item.getItemId());
                    psDetail.setString(3, item.getItem());
                    psDetail.setString(4, item.getLocation() != null ? item.getLocation() : "Depot");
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
                    "Achat #" + posSequence + " enregistré et stock mis à jour.");
            clearFooterForm();
            date.setValue(LocalDate.now());
            textFieldItem.requestFocus();
        } catch (SQLException ex) {
            try {
                con.rollback();
            } catch (SQLException rbEx) {
                Logger.getLogger(AddPurchaseController.class.getName()).log(Level.SEVERE, null, rbEx);
            }
            Logger.getLogger(AddPurchaseController.class.getName()).log(Level.SEVERE, null, ex);
            AlertHelper.showAlert(Alert.AlertType.ERROR, owner, "Erreur",
                    "Impossible d'enregistrer l'achat. Rien n'a été enregistré.\n"
                            + "Vérifiez Oracle puis réessayez.");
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
        date.setValue(LocalDate.now());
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
                Logger.getLogger(AddPurchaseController.class.getName()).log(Level.SEVERE, null, ex);
            }
        }
    }

    // Lit un nombre tapé par l'utilisateur.
    // Retourne null si le texte est vide ou n'est pas un nombre :
    // comme ça, une saisie fausse donne un message au lieu d'être transformée en 0 en silence.
    private Float lireNombre(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        try {
            return Float.parseFloat(text.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // Comme lireNombre, mais un champ vide vaut 0 (ex. autre montant, montant payé).
    private Float lireNombreOuZero(String text) {
        if (text == null || text.trim().isEmpty()) {
            return 0f;
        }
        return lireNombre(text);
    }

    // Garde pour les calculs d'affichage en direct (montant de la ligne, totaux à l'écran).
    // La validation avant enregistrement utilise lireNombre / lireNombreOuZero.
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