package security;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Versioned PBKDF2 encoded form: algorithm$iterations$salt$hash. */
public final class PasswordHasher {
    public static final int ITERATIONS = 600_000;
    public static final int MIN_NEW_LENGTH = 15;
    public static final int MAX_LENGTH = 128;
    private static final String ALGORITHM = "pbkdf2-sha256";
    private static final int SALT_BYTES = 16;
    private static final int HASH_BYTES = 32;
    private static final int MAX_ITERATIONS = 2_000_000;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final byte[] DUMMY_SALT = new byte[SALT_BYTES];

    static {
        RANDOM.nextBytes(DUMMY_SALT);
    }

    private PasswordHasher() {}

    public static String hash(char[] password) {
        if (password == null || password.length < MIN_NEW_LENGTH || password.length > MAX_LENGTH) {
            throw new IllegalArgumentException("Le mot de passe doit contenir 15 à 128 caractères.");
        }
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        byte[] result = null;
        try {
            result = derive(password, salt, ITERATIONS);
            Base64.Encoder encoder = Base64.getEncoder();
            return ALGORITHM + "$" + ITERATIONS + "$" + encoder.encodeToString(salt)
                    + "$" + encoder.encodeToString(result);
        } finally {
            Arrays.fill(salt, (byte) 0);
            if (result != null) Arrays.fill(result, (byte) 0);
        }
    }

    public static boolean verify(char[] password, String encoded) {
        if (password == null || password.length < 1 || password.length > MAX_LENGTH) return false;
        if (encoded == null || encoded.length() > 200) {
            dummyWork(password);
            return false;
        }
        byte[] salt = null, expected = null, actual = null;
        try {
            String[] parts = encoded.split("\\$", -1);
            if (parts.length != 4 || !ALGORITHM.equals(parts[0])) {
                dummyWork(password);
                return false;
            }
            int iterations = Integer.parseInt(parts[1]);
            if (iterations < ITERATIONS || iterations > MAX_ITERATIONS) {
                dummyWork(password);
                return false;
            }
            salt = Base64.getDecoder().decode(parts[2]);
            expected = Base64.getDecoder().decode(parts[3]);
            if (salt.length != SALT_BYTES || expected.length != HASH_BYTES) {
                dummyWork(password);
                return false;
            }
            actual = derive(password, salt, iterations);
            return MessageDigest.isEqual(expected, actual);
        } catch (IllegalArgumentException ex) {
            dummyWork(password);
            return false;
        } finally {
            if (salt != null) Arrays.fill(salt, (byte) 0);
            if (expected != null) Arrays.fill(expected, (byte) 0);
            if (actual != null) Arrays.fill(actual, (byte) 0);
        }
    }

    /** Do comparable password work for missing, locked or inactive accounts. */
    public static void dummyWork(char[] password) {
        if (password == null || password.length < 1 || password.length > MAX_LENGTH) return;
        byte[] data = derive(password, DUMMY_SALT, ITERATIONS);
        Arrays.fill(data, (byte) 0);
    }

    private static byte[] derive(char[] password, byte[] salt, int rounds) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, rounds, HASH_BYTES * 8);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Password hashing unavailable", ex);
        } finally {
            spec.clearPassword();
        }
    }
}
