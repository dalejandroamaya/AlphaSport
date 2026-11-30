package alphasport.service;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * {@link VerificadorClaves} based on PBKDF2-HMAC-SHA256, which ships with Java. The stored text is
 * {@code pbkdf2_sha256$iterations$salt$hash} with salt and hash in Base64; since it carries its own iteration
 * count, the count can be raised later without invalidating stored passwords. It fits in
 * {@code usuarios.password_hash}.
 */
public final class ClavesPbkdf2 implements VerificadorClaves {

    /** Algorithm prefix of the stored text. */
    public static final String PREFIJO = "pbkdf2_sha256";
    /** Iterations recommended by OWASP (2023) for PBKDF2-HMAC-SHA256. */
    public static final int ITERACIONES = 600_000;
    private static final int BYTES_SAL = 16;
    private static final int BITS_HASH = 256;

    private final int iteraciones;
    private final SecureRandom azar = new SecureRandom();

    /** Creates the hasher with the recommended {@link #ITERACIONES}. */
    public ClavesPbkdf2() {
        this(ITERACIONES);
    }

    /**
     * Creates the hasher with another iteration count; fewer iterations are meant only for fast tests.
     *
     * @param iteraciones iterations for new hashes
     */
    public ClavesPbkdf2(int iteraciones) {
        this.iteraciones = iteraciones;
    }

    @Override
    public String hash(String clave) {
        byte[] sal = new byte[BYTES_SAL];
        azar.nextBytes(sal);
        Base64.Encoder b64 = Base64.getEncoder().withoutPadding();
        return PREFIJO + "$" + iteraciones + "$" + b64.encodeToString(sal) + "$" + b64.encodeToString(derivar(clave, sal, iteraciones));
    }

    @Override
    public boolean coincide(String clave, String hash) {
        if (clave == null || hash == null) {
            return false;
        }
        String[] partes = hash.split("\\$");
        if (partes.length != 4 || !partes[0].equals(PREFIJO)) {
            return false;
        }
        try {
            int veces = Integer.parseInt(partes[1]);
            byte[] sal = Base64.getDecoder().decode(partes[2]);
            byte[] esperado = Base64.getDecoder().decode(partes[3]);
            if (veces < 1 || sal.length == 0 || esperado.length == 0) {
                return false;
            }
            // Constant-time comparison: it does not reveal how many bytes match.
            return MessageDigest.isEqual(esperado, derivar(clave, sal, veces));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static byte[] derivar(String clave, byte[] sal, int veces) {
        PBEKeySpec spec = new PBEKeySpec(clave.toCharArray(), sal, veces, BITS_HASH);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Java no tiene PBKDF2WithHmacSHA256", e);
        } finally {
            spec.clearPassword();
        }
    }

    /**
     * Prints the hash of a password, to put it in the {@code usuarios} table by hand.
     *
     * @param args the password as the only argument
     */
    public static void main(String[] args) {
        if (args.length != 1) {
            System.out.println("Uso: java -cp bin alphasport.service.ClavesPbkdf2 <clave>");
            return;
        }
        System.out.println(new ClavesPbkdf2().hash(args[0]));
    }
}
