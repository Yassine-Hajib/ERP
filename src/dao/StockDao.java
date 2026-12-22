package dao;

import database.DbConnection;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import model.StockItem;

/**
 * Lit le stock dans Oracle.
 *
 * La quantité vient de la vue V_STOCK, déjà créée dans la base :
 *   stock = achats - ventes - retours fournisseurs + retours clients
 * Le prix d'achat vient de la table ITEMS (colonne purchase_price).
 */
public class StockDao {

    /**
     * Retourne la liste des produits actifs avec leur stock.
     * Si recherche est vide, retourne tous les produits.
     * Sinon, garde les produits dont le code ou le nom contient le texte cherché.
     */
    public List<StockItem> listerStock(String recherche) throws SQLException {
        List<StockItem> resultat = new ArrayList<>();

        Connection con = DbConnection.getDatabaseConnection().getConnection();
        if (con == null) {
            throw new SQLException("Connexion Oracle indisponible");
        }

        String sql = "SELECT v.code, v.name, NVL(v.quantity, 0) AS quantity, i.purchase_price "
                + "FROM v_stock v "
                + "JOIN items i ON i.item_id = v.item_id "
                + "WHERE NVL(v.active, 1) = 1";

        boolean avecRecherche = recherche != null && !recherche.trim().isEmpty();
        if (avecRecherche) {
            sql += " AND (UPPER(v.name) LIKE UPPER(?) ESCAPE '\\'"
                    + " OR UPPER(v.code) LIKE UPPER(?) ESCAPE '\\')";
        }
        sql += " ORDER BY v.name";

        try (PreparedStatement ps = con.prepareStatement(sql)) {
            if (avecRecherche) {
                String motif = "%" + echapperLike(recherche.trim()) + "%";
                ps.setString(1, motif);
                ps.setString(2, motif);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    // purchase_price peut être NULL en base : getDouble + wasNull pour le savoir.
                    double prix = rs.getDouble("purchase_price");
                    Double prixAchat = rs.wasNull() ? null : prix;

                    resultat.add(new StockItem(
                            rs.getString("code"),
                            rs.getString("name"),
                            rs.getDouble("quantity"),
                            prixAchat));
                }
            }
        }
        return resultat;
    }

    // Dans un LIKE, % et _ sont des caractères spéciaux.
    // On les échappe pour que la recherche cherche le texte tapé, rien d'autre.
    private String echapperLike(String texte) {
        return texte.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
