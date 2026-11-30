package alphasport.persistence;

/**
 * Groups several writes, such as a match and its ratings, in one transaction: all are stored or none. With
 * PostgreSQL it is implemented by {@link alphasport.persistence.postgres.ConexionDB}.
 */
public interface UnidadDeTrabajo {

    /** Unit without a database (files and in-memory tests): each write goes on its own. */
    UnidadDeTrabajo DIRECTA = new UnidadDeTrabajo() {
        @Override
        public <T> T enTransaccion(Paso<T> paso) throws PersistenciaException {
            return paso.hacer();
        }
    };

    /**
     * Runs the whole step in one transaction, so a failure leaves nothing half stored.
     *
     * @param <T>  result type
     * @param paso step to run
     * @return the step's result
     * @throws PersistenciaException if the step or the transaction fails
     */
    <T> T enTransaccion(Paso<T> paso) throws PersistenciaException;

    /**
     * Work run inside a transaction.
     *
     * @param <T> result type
     */
    @FunctionalInterface
    interface Paso<T> {
        /**
         * Runs the work.
         *
         * @return the result
         * @throws PersistenciaException if a write fails
         */
        T hacer() throws PersistenciaException;
    }
}
