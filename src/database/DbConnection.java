package database;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Connexion unique a Oracle, renouvelee automatiquement si elle est morte.
 *
 * Meme utilisation qu'avant, rien a changer dans les autres fichiers :
 *     Connection con = DbConnection.getDatabaseConnection().getConnection();
 *
 * Nouveaute : avant de rendre la connexion, on verifie qu'elle repond
 * encore. Si Oracle a redemarre ou si un ecran a ferme la connexion,
 * on en cree une nouvelle au lieu de rendre une connexion cassee.
 */
public class DbConnection {

    private static final Logger LOG = Logger.getLogger(DbConnection.class.getName());
    private static DbConnection dbc;

    private Connection con;

    private DbConnection() {
        // Ne pas attendre trop longtemps si Oracle est arrete (5 secondes).
        DriverManager.setLoginTimeout(5);
    }

    public static synchronized DbConnection getDatabaseConnection() {
        if (dbc == null) {
            dbc = new DbConnection();
        }
        return dbc;
    }

    /**
     * Rend une connexion valide, ou null si Oracle est injoignable.
     * "synchronized" evite que deux ecrans recreent la connexion en meme temps.
     */
    public synchronized Connection getConnection() {
        if (connexionValide()) {
            return con;
        }
        fermerSilencieusement();
        con = creerConnexion();
        return con;
    }

    /** La connexion existe-t-elle encore et repond-elle ? */
    private boolean connexionValide() {
        try {
            // isValid(2) = Oracle repond-il en moins de 2 secondes ?
            return con != null && !con.isClosed() && con.isValid(2);
        } catch (Exception ex) {
            return false;
        }
    }

    private void fermerSilencieusement() {
        try {
            if (con != null && !con.isClosed()) {
                con.close();
            }
        } catch (Exception ignore) {
            // Connexion deja morte : rien a faire, on va en creer une autre.
        }
        con = null;
    }

    /** Lit db.properties et ouvre une nouvelle connexion. */
    private Connection creerConnexion() {
        File fichier = trouverDbProperties();
        if (fichier == null) {
            LOG.severe("Fichier db.properties introuvable. "
                    + "Copiez db.properties.example en db.properties a la racine du projet.");
            return null;
        }
        try (InputStream in = new FileInputStream(fichier)) {
            Properties p = new Properties();
            p.load(in);
            return DriverManager.getConnection(
                    p.getProperty("db.url"),
                    p.getProperty("db.user"),
                    p.getProperty("db.password"));
        } catch (Exception ex) {
            LOG.log(Level.SEVERE,
                    "Connexion Oracle impossible. Verifiez qu'Oracle est demarre "
                            + "(service Oracle + listener, par exemple "
                            + "OracleOraDB19Home2TNSListenerLISTENER19 sur le port 1522), "
                            + "puis reessayez : l'application se reconnectera toute seule.", ex);
            return null;
        }
    }

    /**
     * Cherche db.properties d'abord dans le dossier de lancement
     * (racine du projet), sinon a cote du jar / des classes compilees.
     */
    private File trouverDbProperties() {
        File aLaRacine = new File("db.properties");
        if (aLaRacine.isFile()) {
            return aLaRacine;
        }
        try {
            File code = new File(DbConnection.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI());
            File dossier = code.isDirectory() ? code : code.getParentFile();
            // On remonte de 3 dossiers maximum (ex. target/classes -> racine).
            for (int i = 0; i < 3 && dossier != null; i++) {
                File candidat = new File(dossier, "db.properties");
                if (candidat.isFile()) {
                    return candidat;
                }
                dossier = dossier.getParentFile();
            }
        } catch (Exception ignore) {
            // Si la recherche echoue, on retourne null proprement.
        }
        return null;
    }

    /** Petit test manuel : lancer cette classe doit afficher "Connection OK". */
    public static void main(String[] args) {
        Connection c = DbConnection.getDatabaseConnection().getConnection();
        System.out.println(c != null ? "Connection OK"
                : "Connection KO : demarrez Oracle et son listener, puis reessayez.");
    }
}
