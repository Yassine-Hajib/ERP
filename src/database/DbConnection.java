/**
 * @author inforkgodara
 */
package database;

import java.io.FileInputStream;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

public class DbConnection {
    private Connection con;
    private static DbConnection dbc;

    private DbConnection() {
        try (InputStream in = new FileInputStream("db.properties")) {
            Properties p = new Properties();
            p.load(in);
            con = DriverManager.getConnection(
                    p.getProperty("db.url"),
                    p.getProperty("db.user"),
                    p.getProperty("db.password"));
        } catch (Exception ex) {
            Logger.getLogger(DbConnection.class.getName())
                    .log(Level.SEVERE, "DB connection failed", ex);
        }
    }

    public static DbConnection getDatabaseConnection() {
        if (dbc == null) {
            dbc = new DbConnection();
        }
        return dbc;
    }

    public Connection getConnection() {
        return con;
    }

    public static void main(String[] args) {
        DbConnection c = new DbConnection();
        if (c.getConnection() != null) {
            System.out.println("Connection OK");
        }
    }
}