package controller;
import database.DbConnection;
import helper.AlertHelper;
import java.net.URL;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.ResourceBundle;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.Window;
import model.Product;
import model.ProductDao;

/**
 * Product management screen (BF03 + BF10): create, search, edit, deactivate, controlled delete.
 * Loaded from MainPanelController with loadFXML("ProductView").
 */
public class ProductController implements Initializable {

    private static final Logger LOG = Logger.getLogger(ProductController.class.getName());

    @FXML private TextField textFieldSearch;
    @FXML private CheckBox checkBoxShowInactive;
    @FXML private TableView<Product> tableViewProduct;
    @FXML private TableColumn<Product, String> columnCode;
    @FXML private TableColumn<Product, String> columnName;
    @FXML private TableColumn<Product, String> columnPackUnit;
    @FXML private TableColumn<Product, Integer> columnPackSize;
    @FXML private TableColumn<Product, String> columnStdUnit;
    @FXML private TableColumn<Product, Double> columnPurchasePrice;
    @FXML private TableColumn<Product, Double> columnSalePrice;
    @FXML private TableColumn<Product, String> columnStatus;

    @FXML private TextField textFieldCode;
    @FXML private TextField textFieldName;
    @FXML private ComboBox<ProductDao.Uom> comboPackUnit;
    @FXML private TextField textFieldPackSize;
    @FXML private ComboBox<ProductDao.Uom> comboStdUnit;
    @FXML private TextField textFieldPurchasePrice;
    @FXML private TextField textFieldSalePrice;
    @FXML private Button buttonToggleActive;
    @FXML private Button buttonDelete;

    /** Product currently loaded in the form; null = the form is in "new product" mode. */
    private Product selected;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        columnCode.setCellValueFactory(new PropertyValueFactory<>("code"));
        columnName.setCellValueFactory(new PropertyValueFactory<>("name"));
        columnPackUnit.setCellValueFactory(new PropertyValueFactory<>("packUnitName"));
        columnPackSize.setCellValueFactory(new PropertyValueFactory<>("packSize"));
        columnStdUnit.setCellValueFactory(new PropertyValueFactory<>("standardUnitName"));
        columnPurchasePrice.setCellValueFactory(new PropertyValueFactory<>("purchasePrice"));
        columnSalePrice.setCellValueFactory(new PropertyValueFactory<>("salePrice"));
        columnStatus.setCellValueFactory(new PropertyValueFactory<>("statusText"));

        tableViewProduct.getSelectionModel().selectedItemProperty().addListener((obs, old, p) -> {
            if (p != null) {
                fillForm(p);
            }
        });

        Connection con = con();
        if (con == null) {
            showError("Cannot connect to the database. Check config/db.properties.");
            return;
        }
        try {
            List<ProductDao.Uom> uoms = ProductDao.listUoms(con);
            comboPackUnit.setItems(FXCollections.observableArrayList(uoms));
            comboStdUnit.setItems(FXCollections.observableArrayList(uoms));
        } catch (SQLException ex) {
            LOG.log(Level.SEVERE, "Loading units failed", ex);
            showError("Could not load the units of measure.");
        }
        search();
        newProduct();
    }

    // ---------------------------------------------------------------- actions

    @FXML
    private void search() {
        Connection con = con();
        if (con == null) {
            showError("Cannot connect to the database.");
            return;
        }
        try {
            List<Product> list = ProductDao.search(con, textFieldSearch.getText(), checkBoxShowInactive.isSelected());
            tableViewProduct.setItems(FXCollections.observableArrayList(list));
        } catch (SQLException ex) {
            LOG.log(Level.SEVERE, "Search failed", ex);
            showError("Search failed. See the log for details.");
        }
    }

    @FXML
    private void newProduct() {
        selected = null;
        tableViewProduct.getSelectionModel().clearSelection();
        textFieldCode.clear();
        textFieldName.clear();
        comboPackUnit.getSelectionModel().clearSelection();
        comboStdUnit.getSelectionModel().clearSelection();
        textFieldPackSize.setText("1");
        textFieldPurchasePrice.clear();
        textFieldSalePrice.clear();
        buttonToggleActive.setText("Deactivate");
        buttonToggleActive.setDisable(true);
        buttonDelete.setDisable(true);
        textFieldCode.requestFocus();
    }

    @FXML
    private void save() {
        Product p = readForm();
        if (p == null) {
            return; // validation message already shown
        }
        Connection con = con();
        if (con == null) {
            showError("Cannot connect to the database.");
            return;
        }
        try {
            if (selected == null) {
                ProductDao.insert(con, p);
            } else {
                p.setItemId(selected.getItemId());
                p.setActive(selected.isActive());
                ProductDao.update(con, p);
            }
            search();
            newProduct();
            showInfo("The product has been saved successfully.");
        } catch (ProductDao.DuplicateCodeException ex) {
            showError("This product code already exists. Codes must be unique.");
        } catch (SQLException ex) {
            if (ex.getErrorCode() == 1) { // ORA-00001 unique constraint
                showError("This product code already exists. Codes must be unique.");
            } else {
                LOG.log(Level.SEVERE, "Save failed", ex);
                showError("The product could not be saved. Nothing was changed.");
            }
        }
    }

    @FXML
    private void toggleActive() {
        if (selected == null) {
            return;
        }
        boolean newState = !selected.isActive();
        String question = newState ? "Reactivate this product?" : "Deactivate this product? It will no longer be offered for sale.";
        if (!confirm(question)) {
            return;
        }
        Connection con = con();
        if (con == null) {
            showError("Cannot connect to the database.");
            return;
        }
        try {
            ProductDao.setActive(con, selected.getItemId(), newState);
            search();
            newProduct();
        } catch (SQLException ex) {
            LOG.log(Level.SEVERE, "Status change failed", ex);
            showError("The status could not be changed. Nothing was changed.");
        }
    }

    @FXML
    private void delete() {
        if (selected == null) {
            return;
        }
        if (!confirm("Delete this product permanently? This cannot be undone.")) {
            return;
        }
        Connection con = con();
        if (con == null) {
            showError("Cannot connect to the database.");
            return;
        }
        try {
            if (ProductDao.deleteIfUnused(con, selected.getItemId())) {
                search();
                newProduct();
                showInfo("The product has been deleted.");
            } else {
                showError("This product already appears in purchases or sales, so it cannot be deleted. "
                        + "Use Deactivate instead.");
            }
        } catch (SQLException ex) {
            LOG.log(Level.SEVERE, "Delete failed", ex);
            showError("The product could not be deleted. Nothing was changed.");
        }
    }

    // ------------------------------------------------------------------ form

    private void fillForm(Product p) {
        selected = p;
        textFieldCode.setText(p.getCode());
        textFieldName.setText(p.getName());
        comboPackUnit.setValue(findUom(comboPackUnit, p.getPackUnitId()));
        comboStdUnit.setValue(findUom(comboStdUnit, p.getStandardUnitId()));
        textFieldPackSize.setText(String.valueOf(p.getPackSize()));
        textFieldPurchasePrice.setText(p.getPurchasePrice() == null ? "" : String.valueOf(p.getPurchasePrice()));
        textFieldSalePrice.setText(p.getSalePrice() == null ? "" : String.valueOf(p.getSalePrice()));
        buttonToggleActive.setText(p.isActive() ? "Deactivate" : "Reactivate");
        buttonToggleActive.setDisable(false);
        buttonDelete.setDisable(false);
    }

    private ProductDao.Uom findUom(ComboBox<ProductDao.Uom> combo, long id) {
        for (ProductDao.Uom u : combo.getItems()) {
            if (u.getId() == id) {
                return u;
            }
        }
        return null;
    }

    /** Validates the form (BF10). Returns the product, or null after showing the first error. */
    private Product readForm() {
        String code = textFieldCode.getText() == null ? "" : textFieldCode.getText().trim();
        String name = textFieldName.getText() == null ? "" : textFieldName.getText().trim();
        if (code.isEmpty()) {
            showError("The code is required.");
            return null;
        }
        if (code.length() > 60) {
            showError("The code is too long (60 characters maximum).");
            return null;
        }
        if (name.isEmpty()) {
            showError("The name is required.");
            return null;
        }
        if (name.length() > 100) {
            showError("The name is too long (100 characters maximum).");
            return null;
        }
        if (comboPackUnit.getValue() == null || comboStdUnit.getValue() == null) {
            showError("Please choose the pack unit and the standard unit.");
            return null;
        }
        int packSize;
        try {
            packSize = Integer.parseInt(textFieldPackSize.getText().trim());
        } catch (NumberFormatException ex) {
            showError("Pack size must be a whole number.");
            return null;
        }
        if (packSize < 1) {
            showError("Pack size must be 1 or more.");
            return null;
        }
        Double purchase = parsePrice(textFieldPurchasePrice.getText(), "Purchase price");
        if (purchase == INVALID) {
            return null;
        }
        Double sale = parsePrice(textFieldSalePrice.getText(), "Sale price");
        if (sale == INVALID) {
            return null;
        }
        Product p = new Product();
        p.setCode(code);
        p.setName(name);
        p.setPackUnitId(comboPackUnit.getValue().getId());
        p.setStandardUnitId(comboStdUnit.getValue().getId());
        p.setPackSize(packSize);
        p.setPurchasePrice(purchase);
        p.setSalePrice(sale);
        return p;
    }

    /** Marker object meaning "invalid, error already shown" (compared by reference). */
    private static final Double INVALID = Double.valueOf(-1);

    /** Empty text = null (allowed). A negative or non-numeric value shows an error and returns INVALID. */
    private Double parsePrice(String text, String label) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        try {
            double v = Double.parseDouble(text.trim().replace(',', '.'));
            if (v < 0 || Double.isNaN(v) || Double.isInfinite(v)) {
                showError(label + " cannot be negative.");
                return INVALID;
            }
            return v;
        } catch (NumberFormatException ex) {
            showError(label + " must be a number.");
            return INVALID;
        }
    }

    // --------------------------------------------------------------- helpers

    private Connection con() {
        return DbConnection.getDatabaseConnection().getConnection();
    }

    private Window owner() {
        return tableViewProduct.getScene() == null ? null : tableViewProduct.getScene().getWindow();
    }

    private void showError(String message) {
        AlertHelper.showAlert(Alert.AlertType.ERROR, owner(), "Error", message);
    }

    private void showInfo(String message) {
        AlertHelper.showAlert(Alert.AlertType.INFORMATION, owner(), "Information", message);
    }

    private boolean confirm(String message) {
        AlertHelper.showAlert(Alert.AlertType.CONFIRMATION, owner(), "Confirmation", message);
        return AlertHelper.result;
    }
}