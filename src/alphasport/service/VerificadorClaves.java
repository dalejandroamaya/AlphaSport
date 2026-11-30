package alphasport.service;

/**
 * Turns a password into a hash that can be stored and checks whether a password matches it. The password itself
 * is never stored, so reading the {@code usuarios} table reveals no passwords. {@link ClavesPbkdf2} is the
 * implementation used by {@link AutenticacionService}.
 */
public interface VerificadorClaves {

    /**
     * Computes a new hash with its own salt, so two hashes of the same password differ.
     *
     * @param clave password
     * @return the hash to store
     */
    String hash(String clave);

    /**
     * Checks a password against a stored hash.
     *
     * @param clave password typed by the user
     * @param hash  stored hash
     * @return {@code true} if they match; {@code false} otherwise or if the hash format is unknown
     */
    boolean coincide(String clave, String hash);
}
