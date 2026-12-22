package security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests simples du hachage des mots de passe.
 * Lancer avec : mvn test
 */
class PasswordHasherTest {

    // Mot de passe de test seulement (15 caracteres minimum).
    private static final char[] MOT_DE_PASSE = "mot-de-passe-de-test".toCharArray();

    @Test
    void leBonMotDePasseEstAccepte() {
        String hash = PasswordHasher.hash(MOT_DE_PASSE);
        assertTrue(PasswordHasher.verify(MOT_DE_PASSE, hash));
    }

    @Test
    void unMauvaisMotDePasseEstRefuse() {
        String hash = PasswordHasher.hash(MOT_DE_PASSE);
        assertFalse(PasswordHasher.verify("mauvais-mot-de-passe".toCharArray(), hash));
    }

    @Test
    void deuxHashDuMemeMotDePasseSontDifferents() {
        // Le sel aleatoire fait que le hash change a chaque fois.
        String hash1 = PasswordHasher.hash(MOT_DE_PASSE);
        String hash2 = PasswordHasher.hash(MOT_DE_PASSE);
        assertNotEquals(hash1, hash2);
    }

    @Test
    void unMotDePasseTropCourtEstRefuse() {
        assertThrows(IllegalArgumentException.class,
                () -> PasswordHasher.hash("court".toCharArray()));
    }

    @Test
    void unHashInvalideEstRefuse() {
        assertFalse(PasswordHasher.verify(MOT_DE_PASSE, "nimporte-quoi"));
        assertFalse(PasswordHasher.verify(MOT_DE_PASSE, null));
    }
}
