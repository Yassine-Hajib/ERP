package controller;

import dao.PaymentDao;
import java.math.BigDecimal;
import java.net.URL;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.ResourceBundle;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Alert;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import model.Payment;
import security.SessionManager;

/**
 * NOUVEAU (Anouar) : écran Encaissements clients.
 *
 * Il permet de :
 *   - voir la liste des encaissements (direction ENTREE dans PAYMENTS) ;
 *   - chercher par client, numéro de facture ou référence ;
 *   - ajouter un encaissement pour une facture de vente.
 *
 * Tout le SQL est dans dao.PaymentDao, ici on ne fait que l'écran.
 */
public class PaymentsController implements Initializable {

    @FXML
    private TextField txtRecherche;

    @FXML
    private TableView<Payment> tablePaiements;

    @FXML
    private TableColumn<Payment, Long> colId;

    @FXML
    private TableColumn<Payment, Long> colFacture;

    @FXML
    private TableColumn<Payment, String> colClient;

    @FXML
    private TableColumn<Payment, BigDecimal> colMontant;

    @FXML
    private TableColumn<Payment, String> colMode;

    @FXML
    private TableColumn<Payment, LocalDate> colDate;

    @FXML
    private TableColumn<Payment, String> colReference;

    @FXML
    private TableColumn<Payment, String> colPar;

    @FXML
    private TextField txtFacture;

    @FXML
    private TextField txtMontant;

    @FXML
    private ComboBox<String> comboMode;

    @FXML
    private DatePicker datePaiement;

    @FXML
    private TextField txtReference;

    @FXML
    private Label labelInfosFacture;

    private final PaymentDao dao = new PaymentDao();

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        // Lier chaque colonne du tableau à un getter de model.Payment
        colId.setCellValueFactory(new PropertyValueFactory<>("paymentId"));
        colFacture.setCellValueFactory(new PropertyValueFactory<>("saleId"));
        colClient.setCellValueFactory(new PropertyValueFactory<>("partnerName"));
        colMontant.setCellValueFactory(new PropertyValueFactory<>("amount"));
        colMode.setCellValueFactory(new PropertyValueFactory<>("method"));
        colDate.setCellValueFactory(new PropertyValueFactory<>("paidAt"));
        colReference.setCellValueFactory(new PropertyValueFactory<>("reference"));
        colPar.setCellValueFactory(new PropertyValueFactory<>("createdBy"));

        comboMode.getItems().setAll("ESPECES", "VIREMENT", "CHEQUE", "CARTE");
        comboMode.getSelectionModel().select("ESPECES");
        datePaiement.setValue(LocalDate.now());

        actualiser();
    }

    /** Recharge la liste complète des encaissements. */
    @FXML
    private void actualiser() {
        txtRecherche.clear();
        chargerListe("");
    }

    /** Cherche avec le texte tapé dans le champ de recherche. */
    @FXML
    private void rechercher() {
        chargerListe(txtRecherche.getText());
    }

    private void chargerListe(String recherche) {
        try {
            List<Payment> liste = dao.listerEncaissements(recherche);
            tablePaiements.getItems().setAll(liste);
        } catch (SQLException ex) {
            erreur("Impossible de charger les encaissements. "
                    + "La table PAYMENTS existe-t-elle ? (migration de Yassine)\n"
                    + ex.getMessage());
        }
    }

    /** Affiche le client et le reste dû de la facture tapée dans le formulaire. */
    @FXML
    private void verifierFacture() {
        Long saleId = lireNumeroFacture();
        if (saleId == null) {
            return;
        }
        try {
            String infos = dao.infosFacture(saleId);
            if (infos == null) {
                labelInfosFacture.setText("Facture de vente introuvable : " + saleId);
            } else {
                labelInfosFacture.setText(infos);
            }
        } catch (SQLException ex) {
            erreur("Impossible de lire la facture : " + ex.getMessage());
        }
    }

    /** Bouton "Enregistrer l'encaissement". */
    @FXML
    private void enregistrer() {
        // 1. Lire et vérifier le formulaire
        Long saleId = lireNumeroFacture();
        if (saleId == null) {
            return;
        }
        BigDecimal montant;
        try {
            montant = new BigDecimal(txtMontant.getText().trim().replace(",", "."));
        } catch (Exception ex) {
            avertissement("Montant invalide. Exemple : 150 ou 150,50");
            return;
        }
        if (montant.signum() <= 0) {
            avertissement("Le montant doit être supérieur à 0.");
            return;
        }
        if (comboMode.getValue() == null) {
            avertissement("Choisissez un mode de paiement.");
            return;
        }
        if (datePaiement.getValue() == null) {
            avertissement("Choisissez la date du paiement.");
            return;
        }

        // 2. Qui enregistre ? L'utilisateur connecté (pour la colonne created_by)
        String createdBy = "inconnu";
        if (SessionManager.current().isPresent()) {
            createdBy = SessionManager.current().get().username();
        }

        // 3. Enregistrer (le DAO vérifie le reste dû et met SALES à jour)
        try {
            String erreur = dao.ajouterEncaissement(saleId, montant, comboMode.getValue(),
                    datePaiement.getValue(), txtReference.getText(), createdBy);
            if (erreur != null) {
                avertissement(erreur);
                return;
            }
        } catch (SQLException ex) {
            erreur("Encaissement non enregistré : " + ex.getMessage());
            return;
        }

        // 4. Succès : message, liste rechargée, formulaire vidé
        new Alert(Alert.AlertType.INFORMATION,
                "Encaissement enregistré pour la facture " + saleId + ".").showAndWait();
        effacerFormulaire();
        chargerListe(txtRecherche.getText());
    }

    /** Vide le formulaire d'ajout (mais garde la liste). */
    @FXML
    private void effacerFormulaire() {
        txtFacture.clear();
        txtMontant.clear();
        txtReference.clear();
        comboMode.getSelectionModel().select("ESPECES");
        datePaiement.setValue(LocalDate.now());
        labelInfosFacture.setText("Tapez un numéro de facture puis cliquez sur Vérifier.");
    }

    /** Lit le numéro de facture du formulaire. Retourne null si invalide. */
    private Long lireNumeroFacture() {
        try {
            long saleId = Long.parseLong(txtFacture.getText().trim());
            if (saleId <= 0) {
                throw new NumberFormatException();
            }
            return saleId;
        } catch (Exception ex) {
            avertissement("Numéro de facture invalide. Exemple : 161");
            return null;
        }
    }

    private void avertissement(String message) {
        new Alert(Alert.AlertType.WARNING, message).showAndWait();
    }

    private void erreur(String message) {
        new Alert(Alert.AlertType.ERROR, message).showAndWait();
    }
}
