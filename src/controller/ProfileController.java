package controller;

import javafx.fxml.FXML;
import javafx.scene.control.*;
import security.SessionManager;
import service.UserManagementService;
import java.util.Arrays;
import java.util.logging.*;

public final class ProfileController {
    @FXML private Label username,role,status;
    @FXML private PasswordField oldPassword,newPassword,confirmation;
    private final UserManagementService service = new UserManagementService();
    @FXML private void initialize(){
        var user=SessionManager.requireAuthenticated();
        username.setText(user.username());role.setText(user.role().name());
    }
    @FXML private void save(){
        char[] old=oldPassword.getText().toCharArray(),next=newPassword.getText().toCharArray(),confirm=confirmation.getText().toCharArray();
        try {
            if (!Arrays.equals(next,confirm)) throw new IllegalArgumentException("Les mots de passe ne correspondent pas.");
            service.changeOwnPassword(old,next);status.setText("Mot de passe changé.");
        }catch(IllegalArgumentException|SecurityException e){status.setText(e.getMessage());}
        catch(Exception e){Logger.getLogger(getClass().getName()).log(Level.WARNING,"Password change failed",e);status.setText("Changement impossible. Vérifiez Oracle.");}
        finally{Arrays.fill(old,'\0');Arrays.fill(next,'\0');Arrays.fill(confirm,'\0');oldPassword.clear();newPassword.clear();confirmation.clear();}
    }
}
