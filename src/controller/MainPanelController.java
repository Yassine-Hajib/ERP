package controller;

import java.io.IOException;
import java.net.URL;
import java.util.List;
import java.util.ResourceBundle;
import java.util.logging.*;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.fxml.*;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import model.User;
import navigation.SceneRouter;
import security.Permission;
import security.SessionManager;

/** Application shell: screen navigation only; business controllers stay independent. */
public class MainPanelController implements Initializable {
    @FXML private BorderPane borderPane;
    @FXML private Label sessionLabel, pageLabel;
    @FXML private Button dashboard, addPurchase, purchaseDetail, addPurchaseReturn, purchaseReturnDetail,
            addSales, salesDetail, addSalesReturn, salesReturnDetail, products, stock, payments, users, profile, logoutButton;
    private List<Button> menus;
    private static final Logger LOG=Logger.getLogger(MainPanelController.class.getName());
    private static final PseudoClass SELECTED=PseudoClass.getPseudoClass("selected");

    @Override public void initialize(URL url, ResourceBundle rb) {
        menus=List.of(dashboard,addPurchase,purchaseDetail,addPurchaseReturn,purchaseReturnDetail,addSales,
                salesDetail,addSalesReturn,salesReturnDetail,products,stock,payments,users,profile);
        User user=SessionManager.requireAuthenticated();
        sessionLabel.setText(user.username()+"  ·  "+user.role().name());
        for(Button b:List.of(addPurchase,purchaseDetail,addPurchaseReturn,purchaseReturnDetail))
            b.setDisable(!SessionManager.hasPermission(Permission.PURCHASES));
        for(Button b:List.of(addSales,salesDetail,addSalesReturn,salesReturnDetail))
            b.setDisable(!SessionManager.hasPermission(Permission.SALES));
        products.setDisable(!SessionManager.hasPermission(Permission.PRODUCTS));
        stock.setDisable(!SessionManager.hasPermission(Permission.STOCK)||getClass().getResource("/view/StockView.fxml")==null);
        // NOUVEAU : Encaissements actif si le role a FINANCE et si la vue existe.
        payments.setDisable(!SessionManager.hasPermission(Permission.FINANCE)||getClass().getResource("/view/PaymentsView.fxml")==null);
        users.setVisible(SessionManager.hasPermission(Permission.MANAGE_USERS));users.setManaged(users.isVisible());
        open("DashboardView",dashboard);
    }

    private boolean allowed(String view) {
        if (!SessionManager.isAuthenticated() || view==null) return false;
        return switch(view) {
            case "DashboardView","ProfileView" -> true;
            case "AddPurchaseView","ListPurchaseView","EditPurchaseView","AddPurchaseReturnView",
                 "ListPurchaseReturnView","EditPurchaseReturnView" -> SessionManager.hasPermission(Permission.PURCHASES);
            case "AddSalesView","ListSalesView","EditSalesView","AddSalesReturnView",
                 "ListSalesReturnView","EditSalesReturnView" -> SessionManager.hasPermission(Permission.SALES);
            case "ProductView" -> SessionManager.hasPermission(Permission.PRODUCTS);
            case "StockView" -> SessionManager.hasPermission(Permission.STOCK);
            case "PaymentsView" -> SessionManager.hasPermission(Permission.FINANCE);
            case "UsersView" -> SessionManager.hasPermission(Permission.MANAGE_USERS);
            default -> false;
        };
    }

    private void open(String view, Button selected) {
        if (!allowed(view)) {
            new Alert(Alert.AlertType.WARNING,"Votre rôle ne permet pas cet accès.").showAndWait();return;
        }
        try {
            new service.UserManagementService().validateSession();
        } catch (SecurityException ex) {
            Label expired=new Label("Session invalide. Déconnectez-vous puis reconnectez-vous.");
            expired.setWrapText(true); borderPane.setCenter(expired);
            for(Button menu:menus)menu.setDisable(true);
            SessionManager.clear(); pageLabel.setText("Session expirée");
            return;
        } catch (java.sql.SQLException ex) {
            LOG.log(Level.WARNING,"Session validation failed",ex);
            Label unavailable=new Label("Vérification de session impossible. Relancez Oracle puis réessayez.");
            unavailable.setWrapText(true);borderPane.setCenter(unavailable);
            return;
        }
        URL url=getClass().getResource("/view/"+view+".fxml");
        if(url==null) {
            new Alert(Alert.AlertType.INFORMATION,"Module non intégré : "+view).showAndWait();return;
        }
        try {
            Parent parent=FXMLLoader.load(url);
            borderPane.setCenter(parent);
            for(Button menu:menus)menu.pseudoClassStateChanged(SELECTED,menu==selected);
            pageLabel.setText(selected.getText());
            System.out.println("[ERP] Module loaded: "+view);
        } catch(Exception ex) {
            LOG.log(Level.SEVERE,"Module load failed: "+view,ex);
            // MainPanel may be loading before a Stage is visible. Avoid nested dialog in initial layout.
            Label error=new Label("Impossible de charger "+view+". Vérifiez le journal de l'application.");
            error.setWrapText(true);borderPane.setCenter(error);
            pageLabel.setText("Erreur");
        }
    }

    @FXML private void loadDashboardView(ActionEvent e){open("DashboardView",dashboard);}
    @FXML private void loadUsersView(ActionEvent e){open("UsersView",users);}
    @FXML private void loadProfileView(ActionEvent e){open("ProfileView",profile);}
    @FXML private void loadProductView(ActionEvent e){open("ProductView",products);}
    @FXML private void loadStockView(ActionEvent e){open("StockView",stock);}
    @FXML private void loadPaymentsView(ActionEvent e){open("PaymentsView",payments);}
    @FXML private void loadAddSalesView(ActionEvent e){open("AddSalesView",addSales);}
    @FXML private void loadListSalesView(ActionEvent e){open("ListSalesView",salesDetail);}
    @FXML private void loadAddSalesReturnView(ActionEvent e){open("AddSalesReturnView",addSalesReturn);}
    @FXML private void loadListSalesReturnView(ActionEvent e){open("ListSalesReturnView",salesReturnDetail);}
    @FXML private void loadAddPurchaseView(ActionEvent e){open("AddPurchaseView",addPurchase);}
    @FXML private void loadListPurchaseView(ActionEvent e){open("ListPurchaseView",purchaseDetail);}
    @FXML private void loadAddPurchaseReturnView(ActionEvent e){open("AddPurchaseReturnView",addPurchaseReturn);}
    @FXML private void loadListPurchaseReturnView(ActionEvent e){open("ListPurchaseReturnView",purchaseReturnDetail);}
    public void loadEditSalesView(ActionEvent e){open("ListSalesView",salesDetail);}
    public void loadEditPurchaseView(ActionEvent e){open("ListPurchaseView",purchaseDetail);}
    @FXML private void clear(){borderPane.setCenter(null);}
    @FXML private void close(){SessionManager.clear();((Stage)borderPane.getScene().getWindow()).close();}
    @FXML private void logout(ActionEvent e){
        Stage stage=(Stage)borderPane.getScene().getWindow();
        Alert confirmation=new Alert(Alert.AlertType.CONFIRMATION,"Les modifications non enregistrées seront perdues.",ButtonType.OK,ButtonType.CANCEL);
        confirmation.initOwner(stage);confirmation.setTitle("ERP — Déconnexion");confirmation.setHeaderText("Se déconnecter ?");
        if(confirmation.showAndWait().orElse(ButtonType.CANCEL)!=ButtonType.OK)return;
        SessionManager.clear();
        try{SceneRouter.showLogin(stage);}catch(IOException|RuntimeException ex){LOG.log(Level.SEVERE,"Logout navigation failed",ex);stage.close();}
    }
}
