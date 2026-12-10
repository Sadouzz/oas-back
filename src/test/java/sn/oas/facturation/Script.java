package sn.oas.facturation;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

public class Script {
    public static void main(String[] args) {
        String url = "jdbc:postgresql://localhost:5432/oas";
        String user = "postgres";
        String password = requiredDatabasePassword();
        try (Connection conn = DriverManager.getConnection(url, user, password);
             Statement stmt = conn.createStatement()) {
            stmt.execute("ALTER TABLE IF EXISTS fiches_atelier RENAME TO ordres_reparation;");
            stmt.execute("ALTER TABLE IF EXISTS ligne_fiche_atelier_piece RENAME TO ligne_ordre_reparation_piece;");
            stmt.execute("ALTER TABLE IF EXISTS ligne_fiche_atelier_main_doeuvre RENAME TO ligne_ordre_reparation_main_doeuvre;");
            System.out.println("Tables successfully renamed.");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static String requiredDatabasePassword() {
        String password = System.getenv("DATABASE_PASSWORD");
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("DATABASE_PASSWORD must be set to run this local database utility.");
        }
        return password;
    }
}
