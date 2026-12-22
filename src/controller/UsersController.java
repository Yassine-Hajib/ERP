package controller;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.geometry.Insets;
import model.*;
import security.SessionManager;
import service.UserManagementService;
import java.util.*;
import java.util.function.Function;
import java.time.format.DateTimeFormatter;
import java.util.logging.*;

public final class UsersController {
    @FXML private TableView<UserSummary> table;
    @FXML private TextField search;
    @FXML private Label status, selection;
    @FXML private Button roleButton, activeButton, unlockButton, resetButton;
    private final UserManagementService service=new UserManagementService();
    private List<UserSummary> users=List.of();
    private static final Logger LOG=Logger.getLogger(UsersController.class.getName());

    @FXML private void initialize() {
        table.getColumns().setAll(col("Identifiant",UserSummary::username,190),
                col("Rôle",u->u.role().name(),110),col("État",UserSummary::status,130),
                col("Dernière connexion",u->time(u.lastLogin()),190),col("Créé le",u->time(u.created()),190));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        search.textProperty().addListener((obs,old,v)->filter());
        table.getSelectionModel().selectedItemProperty().addListener((obs,old,u)->selectionChanged());
        refresh();
    }

    private TableColumn<UserSummary,String> col(String name,Function<UserSummary,String> f,double width) {
        var c=new TableColumn<UserSummary,String>(name);
        c.setCellValueFactory(v->new ReadOnlyStringWrapper(f.apply(v.getValue())));
        c.setPrefWidth(width);return c;
    }
    private String time(java.time.LocalDateTime v) {return v==null?"—":v.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));}
    @FXML private void refresh() {
        try {
            users=service.list();filter();status.setText(users.size()+" compte(s) enregistrés.");
        } catch(Exception ex){users=List.of();filter();error(ex);}
    }
    private void filter(){
        String q=search.getText()==null?"":search.getText().trim().toLowerCase(Locale.ROOT);
        table.setItems(FXCollections.observableArrayList(users.stream().filter(u->
                u.username().contains(q)||u.role().name().toLowerCase(Locale.ROOT).contains(q)
                ||u.status().toLowerCase(Locale.ROOT).contains(q)).toList()));
        selectionChanged();
    }
    private UserSummary selected(){return table.getSelectionModel().getSelectedItem();}
    private void selectionChanged(){
        var u=selected(); boolean own=u!=null && u.id()==SessionManager.requireAuthenticated().id();
        boolean disabled=u==null||own;
        roleButton.setDisable(disabled);activeButton.setDisable(disabled);resetButton.setDisable(disabled);unlockButton.setDisable(disabled||!u.locked());
        activeButton.setText(u!=null&&!u.active()?"Activer":"Désactiver");
        selection.setText(u==null?"Sélectionnez un compte.":own?"Votre compte : utilisez Mon profil.":u.username()+" • "+u.status());
    }

    @FXML private void create(){
        Dialog<ButtonType> d=dialog("Créer un compte");
        var username=new TextField();username.setPromptText("ex. cashier01");
        var role=new ComboBox<Role>(FXCollections.observableArrayList(Role.values()));role.setValue(Role.CASHIER);
        var pass=new PasswordField();var confirm=new PasswordField();
        pass.setPromptText("15 à 128 caractères");
        var grid=grid();
        grid.addRow(0,new Label("Identifiant"),username);
        grid.addRow(1,new Label("Rôle"),role);
        grid.addRow(2,new Label("Mot de passe"),pass);
        grid.addRow(3,new Label("Confirmation"),confirm);
        d.getDialogPane().setContent(grid);
        submitPassword(d,pass,confirm,p->service.create(username.getText(),p,role.getValue()),"Compte créé.");
    }
    @FXML private void reset(){
        var u=selected();if(u==null)return;
        Dialog<ButtonType> d=dialog("Réinitialiser le mot de passe : "+u.username());
        var p=new PasswordField();var c=new PasswordField();p.setPromptText("15 à 128 caractères");
        var grid=grid();grid.addRow(0,new Label("Nouveau mot de passe"),p);grid.addRow(1,new Label("Confirmation"),c);
        d.getDialogPane().setContent(grid);
        submitPassword(d,p,c,pw->service.resetPassword(u.id(),pw),"Mot de passe réinitialisé.");
    }
    @FXML private void changeRole(){
        var u=selected();if(u==null)return;
        var d=new ChoiceDialog<Role>(u.role(),Role.values());
        d.setTitle("Modifier le rôle");d.setHeaderText(u.username());d.setContentText("Nouveau rôle :");
        d.initOwner(table.getScene().getWindow());
        d.showAndWait().ifPresent(r->run(()->service.changeRole(u.id(),r),"Rôle modifié. Le compte doit se reconnecter."));
    }
    @FXML private void toggleActive(){
        var u=selected();if(u==null)return;
        if(confirm((u.active()?"Désactiver ":"Activer ")+u.username()+" ?"))
            run(()->service.setActive(u.id(),!u.active()),"État du compte modifié.");
    }
    @FXML private void unlock(){
        var u=selected();if(u!=null&&confirm("Déverrouiller "+u.username()+" ?"))
            run(()->service.unlock(u.id()),"Compte déverrouillé.");
    }
    private boolean confirm(String text){
        var a=new Alert(Alert.AlertType.CONFIRMATION,text,ButtonType.OK,ButtonType.CANCEL);
        a.initOwner(table.getScene().getWindow());return a.showAndWait().orElse(ButtonType.CANCEL)==ButtonType.OK;
    }
    private Dialog<ButtonType> dialog(String title) {
        var d=new Dialog<ButtonType>();d.setTitle(title);d.setHeaderText(title);
        d.initOwner(table.getScene().getWindow());d.getDialogPane().getButtonTypes().setAll(ButtonType.OK,ButtonType.CANCEL);return d;
    }
    private GridPane grid(){var g=new GridPane();g.setHgap(12);g.setVgap(12);g.setPadding(new Insets(12));return g;}
    @FunctionalInterface private interface Action{void run()throws Exception;}
    @FunctionalInterface private interface PasswordAction{void run(char[] p)throws Exception;}
    private void submitPassword(Dialog<ButtonType> d,PasswordField p,PasswordField c,PasswordAction action,String message){
        var ok=d.getDialogPane().lookupButton(ButtonType.OK);
        ok.addEventFilter(javafx.event.ActionEvent.ACTION,e->{
            char[] a=p.getText().toCharArray(),b=c.getText().toCharArray();
            try{
                if(!Arrays.equals(a,b))throw new IllegalArgumentException("Les mots de passe ne correspondent pas.");
                action.run(a);refresh();status.setText(message);
            }catch(Exception ex){e.consume();error(ex);}
            finally{Arrays.fill(a,'\0');Arrays.fill(b,'\0');p.clear();c.clear();}
        });
        d.showAndWait();p.clear();c.clear();
    }
    private void run(Action a,String message){try{a.run();refresh();status.setText(message);}catch(Exception ex){error(ex);}}
    private void error(Exception e){
        String message;
        if(e instanceof IllegalArgumentException||e instanceof SecurityException)message=e.getMessage();
        else {LOG.log(Level.WARNING,"Account operation failed",e);message="Opération impossible. Vérifiez Oracle.";}
        status.setText(message);
        var a=new Alert(Alert.AlertType.ERROR,message);if(table.getScene()!=null)a.initOwner(table.getScene().getWindow());a.showAndWait();
    }
}
