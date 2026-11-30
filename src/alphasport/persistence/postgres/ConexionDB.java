package alphasport.persistence.postgres;

import alphasport.persistence.PersistenciaException;
import alphasport.persistence.UnidadDeTrabajo;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * PostgreSQL connection used by every DAO and repository in this package. The settings come from
 * {@code db.properties}, the {@code DATABASE_URL} environment variable or local defaults; the password is
 * never stored in the code. Keeps one reusable connection and runs all work inside a transaction, acting as
 * the {@link UnidadDeTrabajo} of the PostgreSQL storage.
 */
public final class ConexionDB implements AutoCloseable, UnidadDeTrabajo {

    /** File with the connection settings; Git ignores it. */
    public static final Path ARCHIVO = Path.of("db.properties");
    /** Schema version required by the program: the last file in {@code database/migraciones}. */
    public static final int VERSION_ESQUEMA = 9;

    /**
     * Connection settings.
     *
     * @param host    server name or address
     * @param puerto  server port
     * @param base    database name
     * @param usuario database user
     * @param clave   user password
     * @param ssl     driver SSL mode ({@code db.ssl}): empty lets the server decide (local database);
     *                {@code require} forces an encrypted connection, as cloud databases such as Neon demand
     */
    public record Configuracion(String host, int puerto, String base, String usuario, String clave, String ssl) {

        /**
         * Creates settings without SSL, for a local database or the tests.
         *
         * @param host    server name or address
         * @param puerto  server port
         * @param base    database name
         * @param usuario database user
         * @param clave   user password
         */
        public Configuracion(String host, int puerto, String base, String usuario, String clave) {
            this(host, puerto, base, usuario, clave, "");
        }

        /**
         * Tells whether the connection must be encrypted, as with a database on the internet.
         *
         * @return {@code true} if an SSL mode other than {@code disable} is set
         */
        public boolean conSsl() {
            return ssl != null && !ssl.isBlank() && !ssl.equalsIgnoreCase("disable");
        }

        /**
         * Builds the JDBC URL of the database.
         *
         * @return the {@code jdbc:postgresql://} URL
         */
        public String url() {
            return "jdbc:postgresql://" + host + ":" + puerto + "/" + base;
        }

        /**
         * Describes the connection without the password, so it can appear in messages.
         *
         * @return {@code user@host:port/database}
         */
        @Override
        public String toString() {
            return usuario + "@" + host + ":" + puerto + "/" + base;
        }
    }

    /**
     * Unit of database work that returns a result.
     *
     * @param <T> type of the result
     */
    public interface Trabajo<T> {

        /**
         * Runs the work on an open connection.
         *
         * @param con connection inside the current transaction
         * @return the result of the work
         * @throws SQLException         if a statement fails
         * @throws PersistenciaException if the work detects an invalid state
         */
        T hacer(Connection con) throws SQLException, PersistenciaException;
    }

    private final Configuracion configuracion;
    private final String esquema;
    private Connection conexion;
    // Connection of the open transaction; work started inside other work joins it.
    private Connection enCurso;

    /**
     * Creates a connection that works on the default schema.
     *
     * @param configuracion connection settings
     */
    public ConexionDB(Configuracion configuracion) {
        this(configuracion, null);
    }

    /**
     * Creates a connection that works on the given schema.
     *
     * @param configuracion connection settings
     * @param esquema       schema to work on (the tests use a temporary one), or {@code null} for the default
     */
    public ConexionDB(Configuracion configuracion, String esquema) {
        this.configuracion = configuracion;
        this.esquema = esquema;
    }

    /**
     * Reads the connection settings, filling in defaults for anything missing.
     * Without the file, the {@code DATABASE_URL} environment variable is used (as on Render). Inside the file,
     * {@code db.url} replaces {@code db.host}, {@code db.user} and the other separate keys. Without
     * {@code db.password}, the password comes from {@code ALPHASPORT_DB_PASSWORD}.
     *
     * @param archivo properties file to read
     * @return the connection settings
     * @throws PersistenciaException if the file cannot be read, the port is not a number, the SSL mode is
     *                               unknown or the connection string is invalid
     */
    public static Configuracion leerConfiguracion(Path archivo) throws PersistenciaException {
        String cadena = System.getenv("DATABASE_URL");
        if (!Files.isRegularFile(archivo) && cadena != null && !cadena.isBlank()) {
            return desdeCadena(cadena.trim());
        }
        Properties p = new Properties();
        if (Files.isRegularFile(archivo)) {
            try (Reader lector = Files.newBufferedReader(archivo, StandardCharsets.UTF_8)) {
                p.load(lector);
            } catch (IOException | IllegalArgumentException e) {
                throw new PersistenciaException("No se pudo leer " + archivo, e);
            }
        }
        // db.url holds the full Neon connection string written by configurar_base.bat.
        String url = p.getProperty("db.url");
        if (url != null && !url.isBlank()) {
            return desdeCadena(url.trim());
        }
        String clave = p.getProperty("db.password");
        if (clave == null) {
            String entorno = System.getenv("ALPHASPORT_DB_PASSWORD");
            clave = entorno == null ? "" : entorno;
        }
        int puerto;
        try {
            puerto = Integer.parseInt(p.getProperty("db.port", "5432").trim());
        } catch (NumberFormatException e) {
            throw new PersistenciaException("El puerto (db.port) de " + archivo + " no es un número", e);
        }
        String ssl = p.getProperty("db.ssl", "").trim().toLowerCase();
        if (!ssl.isEmpty() && !java.util.Set.of("disable", "allow", "prefer", "require", "verify-ca", "verify-full").contains(ssl)) {
            throw new PersistenciaException("db.ssl de " + archivo + " debe ser require (bases en la nube como Neon) o quedar vacío: " + ssl, null);
        }
        return new Configuracion(p.getProperty("db.host", "localhost").trim(), puerto,
                p.getProperty("db.name", "alphasport_db").trim(), p.getProperty("db.user", "postgres").trim(), clave.trim(), ssl);
    }

    /**
     * Parses a connection string such as {@code postgresql://user:password@server/database?sslmode=require}.
     * Uses the direct host (without {@code -pooler}) and requires SSL when the string does not set
     * {@code sslmode}.
     *
     * @param cadena connection string
     * @return the connection settings
     * @throws PersistenciaException if the string has no host, user or password, or is not a valid URI
     */
    static Configuracion desdeCadena(String cadena) throws PersistenciaException {
        try {
            java.net.URI u = new java.net.URI(cadena.replaceFirst("^postgres(ql)?://", "http://"));
            String datos = u.getRawUserInfo();
            if (u.getHost() == null || datos == null || !datos.contains(":")) {
                throw new PersistenciaException("DATABASE_URL debe tener la forma postgresql://usuario:clave@servidor/base", null);
            }
            String usuario = java.net.URLDecoder.decode(datos.substring(0, datos.indexOf(':')), StandardCharsets.UTF_8);
            String clave = java.net.URLDecoder.decode(datos.substring(datos.indexOf(':') + 1), StandardCharsets.UTF_8);
            String base = u.getPath() == null || u.getPath().length() <= 1 ? "neondb" : u.getPath().substring(1);
            String ssl = "require";
            if (u.getRawQuery() != null) {
                for (String parte : u.getRawQuery().split("&")) {
                    if (parte.startsWith("sslmode=")) {
                        ssl = parte.substring("sslmode=".length()).toLowerCase();
                    }
                }
            }
            if (!java.util.Set.of("disable", "allow", "prefer", "require", "verify-ca", "verify-full").contains(ssl)) {
                ssl = "require";
            }
            return new Configuracion(u.getHost().replace("-pooler", ""), u.getPort() > 0 ? u.getPort() : 5432, base, usuario, clave, ssl);
        } catch (java.net.URISyntaxException | IllegalArgumentException e) {
            throw new PersistenciaException("DATABASE_URL no es una cadena de conexión válida (postgresql://…)", null);
        }
    }

    public Configuracion getConfiguracion() {
        return configuracion;
    }

    /**
     * Runs the work in a transaction, committing at the end or rolling everything back on error.
     * Work started inside another transaction of the same thread joins it and is committed or rolled back
     * with the rest. Other threads wait while it runs.
     *
     * @param <T>     type of the result
     * @param trabajo work to run
     * @return the result of the work
     * @throws PersistenciaException if a statement fails (with a readable message) or the work rejects the state
     */
    public synchronized <T> T ejecutar(Trabajo<T> trabajo) throws PersistenciaException {
        if (enCurso != null) {
            try {
                return trabajo.hacer(enCurso);
            } catch (SQLException e) {
                // The outer transaction rolls everything back.
                throw traducir(e);
            }
        }
        Connection con = abierta();
        enCurso = con;
        try {
            T resultado = trabajo.hacer(con);
            con.commit();
            return resultado;
        } catch (SQLException e) {
            deshacer(con);
            throw traducir(e);
        } catch (PersistenciaException | RuntimeException e) {
            deshacer(con);
            throw e;
        } finally {
            enCurso = null;
        }
    }

    @Override
    public <T> T enTransaccion(UnidadDeTrabajo.Paso<T> paso) throws PersistenciaException {
        return ejecutar(con -> paso.hacer());
    }

    /**
     * Checks that the database is reachable, that {@code schema.sql} was run and that no migration is missing.
     *
     * @throws PersistenciaException if the connection fails, the tables do not exist or the schema version is
     *                               lower than {@link #VERSION_ESQUEMA}
     */
    public void verificar() throws PersistenciaException {
        int version = ejecutar(con -> {
            if (Sql.uno(con, "SELECT to_regclass('torneos') IS NOT NULL", rs -> rs.getBoolean(1))) {
                return Sql.uno(con, "SELECT to_regclass('esquema_version') IS NOT NULL", rs -> rs.getBoolean(1))
                        ? Sql.uno(con, "SELECT COALESCE(MAX(version), 0) FROM esquema_version", rs -> rs.getInt(1)) : 0;
            }
            return -1;
        });
        if (version < 0) {
            throw new PersistenciaException("La base de datos " + configuracion.base()
                    + " no tiene las tablas de AlphaSport. Ejecute database/schema.sql (ver README_DB.md).", null);
        }
        if (version < VERSION_ESQUEMA) {
            throw new PersistenciaException("La base de datos " + configuracion.base() + " está en la versión " + version + " y el programa necesita la "
                    + VERSION_ESQUEMA + ". Ejecute en orden los archivos de database/migraciones que falten (ver README_DB.md).", null);
        }
    }

    private Connection abierta() throws PersistenciaException {
        try {
            if (conexion == null || conexion.isClosed() || !conexion.isValid(3)) {
                close();
                Properties p = new Properties();
                p.setProperty("user", configuracion.usuario());
                p.setProperty("password", configuracion.clave());
                // A cloud database (Neon) may take a few seconds to wake up on the first connection.
                p.setProperty("connectTimeout", configuracion.conSsl() ? "30" : "5");
                p.setProperty("ApplicationName", "AlphaSport");
                if (configuracion.conSsl()) {
                    p.setProperty("sslmode", configuracion.ssl());
                    // Keeps routers from dropping the idle connection.
                    p.setProperty("tcpKeepAlive", "true");
                }
                if (esquema != null) {
                    p.setProperty("currentSchema", esquema);
                }
                conexion = conectar(p);
                if (esquema != null) {
                    // Some cloud servers (Neon) ignore currentSchema; it is set before the transaction starts so
                    // that a ROLLBACK cannot undo it.
                    try (java.sql.Statement st = conexion.createStatement()) {
                        st.execute("SET search_path TO \"" + esquema.replace("\"", "\"\"") + "\"");
                    }
                }
                conexion.setAutoCommit(false);
            }
            return conexion;
        } catch (SQLException e) {
            throw traducir(e);
        }
    }

    /** Opens the connection, retrying network failures (SQLState 08) up to three times for a cloud database. */
    private Connection conectar(Properties p) throws SQLException {
        int intentos = configuracion.conSsl() ? 3 : 1;
        for (int i = 1; ; i++) {
            try {
                return DriverManager.getConnection(configuracion.url(), p);
            } catch (SQLException e) {
                String estado = e.getSQLState() == null ? "" : e.getSQLState();
                if (i >= intentos || !estado.startsWith("08")) {
                    throw e;
                }
                try {
                    Thread.sleep(1000L * i);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }

    private void deshacer(Connection con) {
        try {
            con.rollback();
        } catch (SQLException e) {
            // The connection dropped; the next operation opens a new one.
            close();
        }
    }

    /** Translates a PostgreSQL error into a readable message according to its SQLState. */
    private PersistenciaException traducir(SQLException e) {
        String estado = e.getSQLState() == null ? "" : e.getSQLState();
        String donde = configuracion.host() + ":" + configuracion.puerto();
        if (estado.startsWith("08")) {
            return new PersistenciaException(configuracion.conSsl()
                    ? "No hay conexión con la base de datos en internet (" + configuracion.host() + "). Revise su conexión a internet e intente de nuevo."
                    : "No hay conexión con PostgreSQL en " + donde + ". ¿Está encendido el servicio?", e);
        }
        return switch (estado) {
            case "28P01", "28000" -> new PersistenciaException("PostgreSQL rechazó el usuario o la contraseña de " + configuracion.usuario()
                    + ". Revise db.properties.", e);
            case "3D000" -> new PersistenciaException("La base de datos " + configuracion.base() + " no existe. Créela en pgAdmin (ver README_DB.md).", e);
            case "42P01" -> new PersistenciaException("Faltan tablas en " + configuracion.base() + ". Ejecute database/schema.sql (ver README_DB.md).", e);
            case "23P01" -> new PersistenciaException(e.getMessage() != null && e.getMessage().contains("jugadores_documento_unico")
                    ? "Dos jugadores del campeonato tienen el mismo documento. Cada jugador debe tener el suyo: revise los documentos."
                    : e.getMessage() != null && e.getMessage().contains("jugadores_dorsal_unico")
                    ? "Dos jugadores del mismo equipo tienen el mismo dorsal." : "Error en la base de datos: " + e.getMessage(), e);
            // Two simultaneous sign-ups with the same user or email: the UNIQUE key rejects the second one.
            case "23505" -> new PersistenciaException(e.getMessage() != null && e.getMessage().contains("usuarios_")
                    ? "Ese nombre de usuario o correo ya está registrado. Elija otro." : "Error en la base de datos: " + e.getMessage(), e);
            default -> new PersistenciaException("Error en la base de datos: " + e.getMessage(), e);
        };
    }

    @Override
    public synchronized void close() {
        if (conexion != null) {
            try {
                conexion.close();
            } catch (SQLException e) {
                // Already closed.
            }
            conexion = null;
        }
    }
}
