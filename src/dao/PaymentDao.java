package dao;

import database.DbConnection;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import model.Payment;

/**
 * NOUVEAU (Anouar) : accès à la table PAYMENTS pour les encaissements clients.
 *
 * Table attendue (créée par la migration de Yassine, voir README-Anouar.md) :
 *   PAYMENTS (payment_id, direction, sale_id, purchase_id, partner_name,
 *             amount, method, paid_at, reference, created_by)
 *   + la séquence payments_seq pour générer payment_id.
 *
 * Ici on ne gère que direction = 'ENTREE' (argent reçu des clients).
 * Les décaissements fournisseurs (direction = 'SORTIE') sont la partie d'Ali.
 */
public class PaymentDao {

    private final Connection con;

    public PaymentDao() {
        con = DbConnection.getDatabaseConnection().getConnection();
    }

    /**
     * Liste les encaissements clients, du plus récent au plus ancien.
     * Si recherche est vide, on retourne tout.
     * Sinon on cherche dans le nom du client, le numéro de facture et la référence.
     */
    public List<Payment> listerEncaissements(String recherche) throws SQLException {
        List<Payment> liste = new ArrayList<>();
        String sql = "SELECT payment_id, sale_id, partner_name, amount, method, "
                + "paid_at, reference, created_by FROM payments "
                + "WHERE direction = 'ENTREE' ";
        boolean avecRecherche = recherche != null && !recherche.isBlank();
        if (avecRecherche) {
            sql = sql + "AND (UPPER(partner_name) LIKE UPPER(?) "
                    + "OR TO_CHAR(sale_id) LIKE ? "
                    + "OR UPPER(NVL(reference, '')) LIKE UPPER(?)) ";
        }
        sql = sql + "ORDER BY paid_at DESC, payment_id DESC";

        try (PreparedStatement ps = con.prepareStatement(sql)) {
            if (avecRecherche) {
                String motif = "%" + recherche.trim() + "%";
                ps.setString(1, motif);
                ps.setString(2, motif);
                ps.setString(3, motif);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Payment p = new Payment();
                    p.setPaymentId(rs.getLong("payment_id"));
                    p.setSaleId(rs.getLong("sale_id"));
                    p.setPartnerName(rs.getString("partner_name"));
                    p.setAmount(rs.getBigDecimal("amount"));
                    p.setMethod(rs.getString("method"));
                    Date d = rs.getDate("paid_at");
                    p.setPaidAt(d == null ? null : d.toLocalDate());
                    p.setReference(rs.getString("reference"));
                    p.setCreatedBy(rs.getString("created_by"));
                    liste.add(p);
                }
            }
        }
        return liste;
    }

    /**
     * Retourne un petit résumé de la facture de vente, pour l'afficher à l'écran
     * avant d'encaisser. Retourne null si la facture n'existe pas.
     */
    public String infosFacture(long saleId) throws SQLException {
        String sql = "SELECT party_name, NVL(total_payble_amount, 0) AS payable, "
                + "NVL(total_paid_amount, 0) AS paid, NVL(total_due_amount, 0) AS due "
                + "FROM sales WHERE order_id = ?";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setLong(1, saleId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                String client = rs.getString("party_name");
                if (client == null || client.isBlank()) {
                    client = "(sans nom)";
                }
                return "Facture " + saleId + " — Client : " + client
                        + " | Total à payer : " + rs.getBigDecimal("payable")
                        + " | Déjà payé : " + rs.getBigDecimal("paid")
                        + " | Reste dû : " + rs.getBigDecimal("due");
            }
        }
    }

    /**
     * Enregistre un encaissement pour une facture de vente.
     *
     * Étapes, dans UNE SEULE transaction :
     *   1. lire la facture (avec verrou FOR UPDATE) ;
     *   2. vérifier que le montant ne dépasse pas le reste dû ;
     *   3. insérer la ligne dans PAYMENTS ;
     *   4. mettre à jour total_paid_amount et total_due_amount dans SALES.
     * Si une étape échoue, tout est annulé (rollback).
     *
     * Retourne null si tout va bien, ou un message d'erreur en français.
     */
    public String ajouterEncaissement(long saleId, BigDecimal montant, String mode,
                                      LocalDate datePaiement, String reference,
                                      String createdBy) throws SQLException {
        if (con == null || con.isClosed()) {
            return "Base de données non connectée.";
        }
        if (!con.getAutoCommit()) {
            return "Une transaction est déjà active. Réessayez.";
        }

        con.setAutoCommit(false);
        try {
            // Étape 1 : lire la facture et la verrouiller pendant la transaction
            String client;
            BigDecimal payable;
            BigDecimal dejaPaye;
            String sqlFacture = "SELECT party_name, NVL(total_payble_amount, 0) AS payable, "
                    + "NVL(total_paid_amount, 0) AS paid FROM sales "
                    + "WHERE order_id = ? FOR UPDATE";
            try (PreparedStatement ps = con.prepareStatement(sqlFacture)) {
                ps.setLong(1, saleId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        con.rollback();
                        return "Facture de vente introuvable : " + saleId;
                    }
                    client = rs.getString("party_name");
                    payable = rs.getBigDecimal("payable");
                    dejaPaye = rs.getBigDecimal("paid");
                }
            }

            // Étape 2 : le montant ne doit pas dépasser le reste dû
            BigDecimal resteDu = payable.subtract(dejaPaye);
            if (montant.compareTo(resteDu) > 0) {
                con.rollback();
                return "Montant trop élevé : le reste dû de la facture " + saleId
                        + " est de " + resteDu + ".";
            }

            // Étape 3 : insérer l'encaissement dans PAYMENTS
            String sqlInsert = "INSERT INTO payments (payment_id, direction, sale_id, purchase_id, "
                    + "partner_name, amount, method, paid_at, reference, created_by) "
                    + "VALUES (payments_seq.NEXTVAL, 'ENTREE', ?, NULL, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement ps = con.prepareStatement(sqlInsert)) {
                ps.setLong(1, saleId);
                ps.setString(2, client);
                ps.setBigDecimal(3, montant);
                ps.setString(4, mode);
                ps.setDate(5, Date.valueOf(datePaiement));
                ps.setString(6, reference);
                ps.setString(7, createdBy);
                ps.executeUpdate();
            }

            // Étape 4 : mettre à jour les montants de la facture dans SALES
            BigDecimal nouveauPaye = dejaPaye.add(montant);
            BigDecimal nouveauDu = payable.subtract(nouveauPaye);
            String sqlUpdate = "UPDATE sales SET total_paid_amount = ?, total_due_amount = ? "
                    + "WHERE order_id = ?";
            try (PreparedStatement ps = con.prepareStatement(sqlUpdate)) {
                ps.setBigDecimal(1, nouveauPaye);
                ps.setBigDecimal(2, nouveauDu);
                ps.setLong(3, saleId);
                ps.executeUpdate();
            }

            con.commit();
            return null; // tout va bien
        } catch (SQLException ex) {
            con.rollback();
            throw ex;
        } finally {
            con.setAutoCommit(true);
        }
    }
}
