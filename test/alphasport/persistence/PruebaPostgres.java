package alphasport.persistence;

import alphasport.model.Campeonato;
import alphasport.model.ConfiguracionTorneo;
import alphasport.model.Equipo;
import alphasport.model.EstadoPartido;
import alphasport.model.Gol;
import alphasport.model.Jugador;
import alphasport.model.Noticia;
import alphasport.model.Partido;
import alphasport.model.Tarjeta;
import alphasport.model.TipoFormato;
import alphasport.persistence.postgres.ConexionDB;
import alphasport.persistence.postgres.ConsultasDAO;
import alphasport.persistence.postgres.MigradorArchivos;
import alphasport.persistence.postgres.PostgresRepositorioCampeonato;
import alphasport.persistence.postgres.PostgresRepositorioHistorial;
import alphasport.persistence.postgres.PostgresRepositorioNoticias;
import alphasport.service.CalificacionesPartido;
import alphasport.service.CampeonatoService;
import alphasport.service.MotorCampeonato;
import alphasport.service.NoticiasService;
import alphasport.service.ReglaNegocioException;
import alphasport.ui.Presentador;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Tests PostgreSQL persistence. It uses the db.properties connection but works in a temporary schema
 * ({@code prueba_...}) dropped at the end, so it never touches the program's data. It ends with TODO BIEN.
 */
public final class PruebaPostgres {

    private static final ConexionDB.Configuracion CONFIGURACION = configuracion();
    private static int fallos;

    private PruebaPostgres() {
    }

    private interface Prueba {
        boolean correr(ConexionDB db) throws Exception;
    }

    /**
     * Runs every PostgreSQL test and exits with status {@code 1} if any fails.
     *
     * @param args not used
     */
    public static void main(String[] args) {
        try (ConexionDB db = new ConexionDB(CONFIGURACION)) {
            db.ejecutar(con -> null);
        } catch (PersistenciaException e) {
            System.out.println("SIN CONEXION: " + e.getMessage());
            System.exit(2);
        }
        probar("Configuración y mensajes de error de la conexión", db -> probarConexion());
        probar("Esquema: tablas, vistas y restricciones", PruebaPostgres::probarEsquema);
        probar("Datos de prueba (seed.sql)", PruebaPostgres::probarSeed);
        probar("Los 6 formatos se guardan y se leen iguales", PruebaPostgres::probarFormatos);
        probar("Partido completo: XI, goles, tarjetas, cambios y votos", PruebaPostgres::probarPartido);
        probar("Consultas SQL iguales a los cálculos del programa", PruebaPostgres::probarConsultas);
        probar("Plantilla: dorsales intercambiados y jugadores retirados", PruebaPostgres::probarPlantilla);
        probar("Identidad: los ids no cambian al guardar ni al archivar", PruebaPostgres::probarIdentidad);
        probar("Temporadas: el campeonato anterior pasa al historial con sus ids", PruebaPostgres::probarTemporadas);
        probar("W.O.: sin notas ni votación, y vuelve a la normalidad al borrarlo", PruebaPostgres::probarWalkover);
        probar("Dos programas a la vez: sincronización y conflictos", PruebaPostgres::probarDosProgramas);
        probar("Una transacción: el partido no queda guardado sin sus notas", PruebaPostgres::probarUnaTransaccion);
        probar("Historial: copias que no cambian con el campeonato actual", PruebaPostgres::probarHistorial);
        probar("Noticias y comentarios", PruebaPostgres::probarNoticias);
        probar("Migración de los archivos anteriores", PruebaPostgres::probarMigracion);
        probar("Contratos: PostgreSQL, archivo y memoria responden igual", PruebaPostgres::probarContratos);
        probar("Documento único también en la base de datos", PruebaPostgres::probarDocumentoUnico);
        probar("Ascensos y descensos al pasar de temporada", PruebaPostgres::probarAscensos);
        probar("Migraciones del esquema (database/migraciones)", PruebaPostgres::probarMigraciones);
        probar("Imágenes en la base: fotos, escudos y noticias", PruebaPostgres::probarImagenes);
        probar("Cuentas: registro e inicio de sesión en la tabla usuarios", PruebaPostgres::probarCuentas);
        probar("Varios campeonatos en curso: dueños, sin mezclar datos y terminar uno", PruebaPostgres::probarVariosCampeonatos);
        probar("Aficionado: elige, cambia y sigue un campeonato", PruebaPostgres::probarAficionadoElige);
        System.out.println(fallos == 0 ? "TODO BIEN" : "FALLOS: " + fallos);
        System.exit(fallos == 0 ? 0 : 1);
    }

    private static ConexionDB.Configuracion configuracion() {
        try {
            return ConexionDB.leerConfiguracion(ConexionDB.ARCHIVO);
        } catch (PersistenciaException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Runs a test in a freshly created temporary schema and drops it at the end. */
    private static void probar(String nombre, Prueba prueba) {
        String esquema = "prueba_" + java.util.UUID.randomUUID().toString().substring(0, 8);
        boolean correcto = false;
        try (ConexionDB admin = new ConexionDB(CONFIGURACION)) {
            sql(admin, "CREATE SCHEMA " + esquema);
            try (ConexionDB db = new ConexionDB(CONFIGURACION, esquema)) {
                script(db, "database/schema.sql");
                correcto = prueba.correr(db);
            } finally {
                sql(admin, "DROP SCHEMA " + esquema + " CASCADE");
            }
        } catch (Exception e) {
            System.out.println("  ERROR: " + e);
            e.printStackTrace(System.out);
        }
        System.out.println(nombre + ": " + (correcto ? "correcto" : "MAL"));
        if (!correcto) {
            fallos++;
        }
    }

    private static void sql(ConexionDB db, String texto) throws PersistenciaException {
        db.ejecutar(con -> {
            try (var st = con.createStatement()) {
                return st.execute(texto);
            }
        });
    }

    /** Runs a .sql file; its BEGIN and COMMIT are redundant because a transaction is already open. */
    private static void script(ConexionDB db, String archivo) throws Exception {
        sql(db, Files.readString(Path.of(archivo)).replaceAll("(?m)^(BEGIN|COMMIT);\\s*$", ""));
    }

    private static int contar(ConexionDB db, String consulta) throws PersistenciaException {
        return db.ejecutar(con -> {
            try (var st = con.createStatement(); var rs = st.executeQuery(consulta)) {
                rs.next();
                return rs.getInt(1);
            }
        });
    }

    private interface Accion {
        void hacer() throws Exception;
    }

    private static boolean falla(Class<? extends Exception> tipo, Accion accion) {
        try {
            accion.hacer();
            return false;
        } catch (Exception e) {
            return tipo.isInstance(e);
        }
    }

    private static CampeonatoService servicio(ConexionDB db) throws PersistenciaException {
        CampeonatoService s = new CampeonatoService(new PostgresRepositorioCampeonato(db), new PostgresRepositorioHistorial(db), db);
        s.cargarGuardado();
        return s;
    }

    /** The championship as the interface sees it, used to compare what was stored with what was read. */
    private static String foto(CampeonatoService s) {
        return String.valueOf(new Presentador(s).estado());
    }

    /** Another program opening the same database: what it reads must be the same. */
    private static boolean seLeeIgual(ConexionDB db, CampeonatoService s) throws PersistenciaException {
        String antes = foto(s), despues = foto(servicio(db));
        if (!antes.equals(despues)) {
            int i = 0;
            while (i < Math.min(antes.length(), despues.length()) && antes.charAt(i) == despues.charAt(i)) {
                i++;
            }
            System.out.println("  diferente en " + i + ":\n    " + antes.substring(Math.max(0, i - 60), Math.min(antes.length(), i + 80))
                    + "\n    " + despues.substring(Math.max(0, i - 60), Math.min(despues.length(), i + 80)));
        }
        return antes.equals(despues);
    }

    private static CampeonatoService liga(ConexionDB db, int equipos) throws PersistenciaException {
        CampeonatoService s = servicio(db);
        ConfiguracionTorneo cfg = new ConfiguracionTorneo();
        cfg.setSorteoAleatorio(false);
        s.crear("Liga de prueba", TipoFormato.LIGA, cfg, false);
        s.equipos().cargarDatosPrueba(4242, equipos, true);
        s.avanzar();
        return s;
    }

    private static Partido copia(Partido p) {
        Partido datos = new Partido();
        datos.copiarDatosDe(p);
        return datos;
    }

    private static boolean probarConexion() throws Exception {
        Path vacio = Files.createTempFile("alphasport", ".properties");
        ConexionDB.Configuracion c = ConexionDB.leerConfiguracion(vacio);
        boolean porDefecto = c.host().equals("localhost") && c.puerto() == 5432 && c.base().equals("alphasport_db") && c.usuario().equals("postgres");
        Files.writeString(vacio, "db.host=otro\ndb.port=9999\ndb.name=base\ndb.user=yo\ndb.password=secreta\n");
        c = ConexionDB.leerConfiguracion(vacio);
        boolean leida = c.url().equals("jdbc:postgresql://otro:9999/base") && c.clave().equals("secreta") && !c.toString().contains("secreta");
        boolean sinBase = mensaje(new ConexionDB.Configuracion(CONFIGURACION.host(), CONFIGURACION.puerto(), "no_existe_" + System.nanoTime(),
                CONFIGURACION.usuario(), CONFIGURACION.clave(), CONFIGURACION.ssl())).contains("no existe");
        boolean sinServidor = mensaje(new ConexionDB.Configuracion("localhost", 1, "x", "x", "x")).contains("No hay conexión");
        // A failed unit of work is fully rolled back and the connection keeps working.
        boolean deshace;
        try (ConexionDB db = new ConexionDB(CONFIGURACION)) {
            deshace = falla(PersistenciaException.class, () -> sql(db, "SELECT 1/0")) && contar(db, "SELECT 1") == 1;
        }
        return porDefecto && leida && sinBase && sinServidor && deshace;
    }

    private static String mensaje(ConexionDB.Configuracion c) {
        try (ConexionDB db = new ConexionDB(c)) {
            db.verificar();
            return "";
        } catch (PersistenciaException e) {
            return e.getMessage();
        }
    }

    private static boolean probarEsquema(ConexionDB db) throws Exception {
        db.verificar();
        Set<String> tablas = new HashSet<>();
        db.ejecutar(con -> {
            try (var st = con.createStatement(); var rs = st.executeQuery("SELECT table_name FROM information_schema.tables WHERE table_schema = current_schema()")) {
                while (rs.next()) {
                    tablas.add(rs.getString(1));
                }
                return null;
            }
        });
        boolean completas = tablas.containsAll(List.of("usuarios", "torneos", "divisiones", "equipos", "jugadores", "partidos", "alineaciones",
                "eventos_partido", "noticias", "comentarios", "votos_publico", "calificaciones_partido", "v_tabla_posiciones",
                "v_ultima_alineacion", "v_votaciones_activas", "v_calificaciones", "imagenes"));
        sql(db, "INSERT INTO usuarios (nombre, username, password_hash, rol) VALUES ('A', 'a', 'x', 'ORGANIZADOR')");
        boolean restricciones = falla(PersistenciaException.class, () -> sql(db, "INSERT INTO usuarios (nombre, username, password_hash) VALUES ('B', 'a', 'x')"))
                && falla(PersistenciaException.class, () -> sql(db, "INSERT INTO usuarios (nombre, username, password_hash, rol) VALUES ('B', 'b', 'x', 'JEFE')"))
                && falla(PersistenciaException.class, () -> sql(db, "INSERT INTO usuarios (nombre, username, password_hash, rol) VALUES ('B', 'b', 'x', 'ADMIN')"))
                && falla(PersistenciaException.class, () -> sql(db, "INSERT INTO usuarios (nombre, username, password_hash) VALUES ('B', 'Bea', 'x')"))
                && !falla(PersistenciaException.class, () -> sql(db, "INSERT INTO usuarios (nombre, username, password_hash) VALUES ('C', 'c', 'x')"))
                // Default role.
                && contar(db, "SELECT COUNT(*) FROM usuarios WHERE username = 'c' AND rol = 'AFICIONADO'") == 1
                && falla(PersistenciaException.class, () -> sql(db, "INSERT INTO comentarios (noticia_id, autor, texto) VALUES (99, 'a', 'b')"));
        return completas && restricciones;
    }

    private static boolean probarSeed(ConexionDB db) throws Exception {
        script(db, "database/seed.sql");
        CampeonatoService s = servicio(db);
        // No demo accounts: each person signs up from the app.
        boolean usuarios = contar(db, "SELECT COUNT(*) FROM usuarios") == 0;
        boolean leido = s.getCampeonato().getEquipos().size() == 6 && s.getCampeonato().getEquipos().stream().allMatch(e -> e.getJugadores().size() == 16)
                && contar(db, "SELECT COUNT(*) FROM jugadores WHERE es_capitan") == 6;
        // The test tournament can be started and keeps working.
        s.avanzar();
        s.equipos().guardarEquipo(1, "Pumas del Sur", "", null, s.getCampeonato().buscarEquipo(1).getJugadores());
        // Saving does not erase the captain.
        boolean capitan = contar(db, "SELECT COUNT(*) FROM jugadores WHERE es_capitan") == 6;
        return usuarios && leido && capitan && s.getCampeonato().getPartidos().size() == 15 && seLeeIgual(db, s);
    }

    private static boolean probarFormatos(ConexionDB db) throws Exception {
        boolean bien = true;
        Random azar = new Random(7);
        for (TipoFormato formato : TipoFormato.values()) {
            CampeonatoService s = servicio(db);
            ConfiguracionTorneo cfg = new ConfiguracionTorneo();
            cfg.setClasificadosPlayoff(4);
            cfg.setRondasSuizo(4);
            cfg.setDirectosSuizo(4);
            cfg.setRepechajeSuizo(0);
            if (formato == TipoFormato.LIGA) {
                cfg.setDivisiones(2);
            }
            s.crear("Torneo " + formato, formato, cfg, false);
            s.equipos().cargarDatosPrueba(99, 8, true);
            s.avanzar();
            boolean igual = seLeeIgual(db, s);
            for (int vuelta = 0; vuelta < 60 && !s.getCampeonato().isTerminado(); vuelta++) {
                for (Partido p : new ArrayList<>(s.getCampeonato().getPartidos())) {
                    if (!p.isJugado()) {
                        Partido d = copia(p);
                        d.setEstado(EstadoPartido.JUGADO);
                        d.setGolesLocal(azar.nextInt(4));
                        d.setGolesVisitante(azar.nextInt(4));
                        d.setPenalesLocal(4);
                        d.setPenalesVisitante(3);
                        s.partidos().guardarPartido(p.getId(), d, true);
                    }
                }
                s.avanzar();
                igual &= seLeeIgual(db, s);
            }
            boolean terminado = s.getCampeonato().isTerminado();
            if (!igual || !terminado) {
                System.out.println("  " + formato + ": igual=" + igual + " terminado=" + terminado);
            }
            bien &= igual && terminado;
        }
        // Only one remains active; the finished ones are in the history.
        return bien && contar(db, "SELECT COUNT(*) FROM torneos WHERE situacion = 'ACTUAL'") == 1
                && servicio(db).historial().listar().size() == TipoFormato.values().length;
    }

    /** A 2-1 result with everything: eleven, assisted goal, own goal, yellow, red and substitution. */
    private static void jugarCompleto(CampeonatoService s, Partido p) throws PersistenciaException {
        Campeonato c = s.getCampeonato();
        List<Jugador> loc = c.buscarEquipo(p.getIdLocal()).getJugadores(), vis = c.buscarEquipo(p.getIdVisitante()).getJugadores();
        Partido d = copia(p);
        d.setEstado(EstadoPartido.JUGADO);
        // Neither before the championship was created nor in the future.
        d.setFecha(java.time.LocalDate.now().toString());
        d.setHora("18:30");
        d.setSede("Estadio de prueba");
        d.setObservaciones("Con lluvia");
        d.setFormaciones("4-4-2", "4-3-3");
        d.setGolesLocal(2);
        d.setGolesVisitante(1);
        ArrayList<Integer> xi = new ArrayList<>(loc.subList(0, 11).stream().map(Jugador::getId).toList());
        // The order in which they were chosen is kept.
        java.util.Collections.reverse(xi);
        d.setTitulares(xi, new ArrayList<>(vis.subList(0, 11).stream().map(Jugador::getId).toList()));
        d.setGoles(new ArrayList<>(List.of(new Gol(p.getIdLocal(), 20, loc.get(8), false, loc.get(7)), new Gol(p.getIdLocal(), 0, vis.get(2), true, null),
                new Gol(p.getIdVisitante(), 88, vis.get(9), false, null))));
        Tarjeta amarilla = new Tarjeta(p.getIdLocal(), loc.get(3), Tarjeta.AMARILLA, 0);
        amarilla.setMinuto(33);
        d.setTarjetas(new ArrayList<>(List.of(amarilla, new Tarjeta(p.getIdVisitante(), vis.get(4), Tarjeta.ROJA, 2))), p.getIdLocal());
        d.setCambios(new ArrayList<>(List.of(new alphasport.model.Cambio(p.getIdLocal(), 66, loc.get(10), loc.get(12)))));
        s.votacion().programarVotacion(d, 48);
        s.partidos().guardarPartido(p.getId(), d, false);
    }

    /** The match (or the vote) and its ratings are stored together: if the ratings fail, nothing is left half done. */
    private static boolean probarUnaTransaccion(ConexionDB db) throws Exception {
        liga(db, 4);
        boolean[] fallar = {true};
        PostgresRepositorioCampeonato repositorio = new PostgresRepositorioCampeonato(db) {
            @Override
            public void guardarNotas(int idPartido, List<NotaJugador> notas) throws PersistenciaException {
                // Writes and then fails: it is rolled back as well.
                super.guardarNotas(idPartido, notas);
                if (fallar[0]) {
                    throw new PersistenciaException("Falla simulada al guardar las notas", null);
                }
            }
        };
        CampeonatoService s = new CampeonatoService(repositorio, new PostgresRepositorioHistorial(db), db);
        s.cargarGuardado();
        int idPartido = s.getCampeonato().getPartidos().get(0).getId();
        String antes = foto(s);
        int version = contar(db, "SELECT version FROM torneos WHERE situacion = 'ACTUAL'");
        boolean falla = falla(PersistenciaException.class, () -> jugarCompleto(s, s.buscarPartido(idPartido)));
        // Neither the result nor the ratings: the database and the program stay as before.
        boolean nada = contar(db, "SELECT version FROM torneos WHERE situacion = 'ACTUAL'") == version
                && contar(db, "SELECT COUNT(*) FROM eventos_partido") == 0 && contar(db, "SELECT COUNT(*) FROM alineaciones") == 0
                && contar(db, "SELECT COUNT(*) FROM calificaciones_partido") == 0
                && foto(servicio(db)).equals(antes) && foto(s).equals(antes) && !s.buscarPartido(idPartido).isJugado();
        // The next action works: the program kept no data the database lacks.
        fallar[0] = false;
        jugarCompleto(s, s.buscarPartido(idPartido));
        int notas = contar(db, "SELECT COUNT(*) FROM calificaciones_partido");
        boolean despues = servicio(db).buscarPartido(idPartido).isJugado() && notas > 0 && seLeeIgual(db, s);
        // Same with the public vote: it is never left without its rating.
        int portero = s.buscarPartido(idPartido).getTitularesVisitante().get(0);
        String notasAntes = notasDe(db);
        fallar[0] = true;
        boolean voto = falla(PersistenciaException.class, () -> s.votacion().votarJugador(idPartido, portero, 7, "dispositivo-U1"))
                && contar(db, "SELECT COUNT(*) FROM votos_publico") == 0 && notasDe(db).equals(notasAntes)
                && s.votacion().calificaciones(idPartido, null).local().stream().allMatch(n -> n.votos() == 0)
                && s.votacion().calificaciones(idPartido, null).visitante().stream().allMatch(n -> n.votos() == 0);
        fallar[0] = false;
        s.votacion().votarJugador(idPartido, portero, 7, "dispositivo-U1");
        voto &= contar(db, "SELECT COUNT(*) FROM votos_publico") == 1 && !notasDe(db).equals(notasAntes) && seLeeIgual(db, s);
        if (!(falla && nada && despues && voto)) {
            System.out.println("  falla=" + falla + " nada=" + nada + " despues=" + despues + " voto=" + voto);
        }
        return falla && nada && despues && voto;
    }

    private static String notasDe(ConexionDB db) throws PersistenciaException {
        return db.ejecutar(con -> {
            try (var st = con.createStatement(); var rs = st.executeQuery("SELECT jugador_id, votos, nota_final FROM calificaciones_partido ORDER BY jugador_id")) {
                StringBuilder texto = new StringBuilder();
                while (rs.next()) {
                    texto.append(rs.getInt(1)).append(':').append(rs.getInt(2)).append(':').append(rs.getString(3)).append(' ');
                }
                return texto.toString();
            }
        });
    }

    private static boolean probarPartido(ConexionDB db) throws Exception {
        CampeonatoService s = liga(db, 4);
        Partido p = s.getCampeonato().getPartidos().get(0);
        jugarCompleto(s, p);
        List<Jugador> loc = s.getCampeonato().buscarEquipo(p.getIdLocal()).getJugadores();
        s.votacion().votarJugadores(p.getId(), Map.of(loc.get(0).getId(), 9, loc.get(8).getId(), 10), "dispositivo-A1");
        s.votacion().votarJugador(p.getId(), loc.get(0).getId(), 6, "dispositivo-B2");
        boolean igual = seLeeIgual(db, s);
        Partido leido = servicio(db).buscarPartido(p.getId());
        igual &= leido.getTitularesLocal().equals(p.getTitularesLocal()) && leido.getFinalizadoEn() == p.getFinalizadoEn()
                && leido.getHorasVotacion() == 48 && leido.getVotos().size() == 3 && leido.getHora().equals("18:30")
                && leido.getGoles().get(1).isEnContra() && leido.getGoles().get(1).getMinuto() == 0
                && leido.getTarjetas().get(1).getFechasSuspension() == 2;
        boolean tablas = contar(db, "SELECT COUNT(*) FROM alineaciones WHERE titular") == 22 && contar(db, "SELECT COUNT(*) FROM alineaciones WHERE NOT titular") > 0
                && contar(db, "SELECT COUNT(*) FROM eventos_partido") == 6 && contar(db, "SELECT COUNT(*) FROM votos_publico") == 3;
        // Saving something else does not change the match or player ids.
        int idFila = contar(db, "SELECT id FROM partidos WHERE numero = " + p.getId());
        Partido otro = s.getCampeonato().getPartidos().get(1);
        Partido d = copia(otro);
        d.setSede("Otra sede");
        s.partidos().guardarPartido(otro.getId(), d, false);
        boolean estable = contar(db, "SELECT id FROM partidos WHERE numero = " + p.getId()) == idFila;
        // Close and clear the result.
        s.votacion().cerrarVotacion(p.getId());
        boolean cerrada = servicio(db).buscarPartido(p.getId()).getVotacionCerradaEn() > 0;
        Partido borrado = copia(p);
        borrado.reiniciarResultado();
        s.partidos().guardarPartido(p.getId(), borrado, false);
        boolean limpio = contar(db, "SELECT COUNT(*) FROM votos_publico") == 0 && contar(db, "SELECT COUNT(*) FROM eventos_partido") == 0
                && contar(db, "SELECT COUNT(*) FROM calificaciones_partido") == 0 && contar(db, "SELECT COUNT(*) FROM alineaciones WHERE titular") == 22;
        return igual && tablas && estable && cerrada && limpio && seLeeIgual(db, s);
    }

    private static boolean probarConsultas(ConexionDB db) throws Exception {
        CampeonatoService s = liga(db, 6);
        ConsultasDAO consultas = new ConsultasDAO(db);
        Campeonato c = s.getCampeonato();
        Random azar = new Random(3);
        for (Partido p : c.getPartidos()) {
            Partido d = copia(p);
            d.setEstado(EstadoPartido.JUGADO);
            d.setGolesLocal(azar.nextInt(5));
            d.setGolesVisitante(azar.nextInt(5));
            s.partidos().guardarPartido(p.getId(), d, false);
        }
        // Standings: the same figures the program computes.
        Map<Integer, ConsultasDAO.Posicion> enSql = new java.util.HashMap<>();
        consultas.tablaPosiciones(c.getCodigo(), 0).forEach(x -> enSql.put(x.equipo(), x));
        boolean tabla = enSql.size() == 6 && s.getMotor().tablaDeFase(0).stream().allMatch(f -> {
            ConsultasDAO.Posicion x = enSql.get(f.getIdEquipo());
            return x.pts() == f.getPuntos() && x.pj() == f.getJugados() && x.pg() == f.getGanados() && x.pe() == f.getEmpatados()
                    && x.pp() == f.getPerdidos() && x.gf() == f.getGolesFavor() && x.gc() == f.getGolesContra() && x.dg() == f.getDiferenciaGoles();
        });
        // Latest line-up and ratings.
        Partido p = c.getPartidos().get(0);
        jugarCompleto(s, p);
        List<ConsultasDAO.Titular> ultima = consultas.ultimaAlineacion(c.getCodigo(), p.getIdLocal());
        boolean alineacion = ultima.stream().map(ConsultasDAO.Titular::jugador).toList().equals(p.getTitularesLocal())
                && ultima.get(0).formacion().equals("4-4-2") && ultima.get(0).partido() == p.getId()
                && consultas.ultimaAlineacion(c.getCodigo(), c.getPartidos().get(1).getIdLocal()).stream().noneMatch(t -> t.partido() != p.getId());
        int portero = c.buscarEquipo(p.getIdLocal()).getJugadores().get(0).getId();
        s.votacion().votarJugador(p.getId(), portero, 10, "dispositivo-A1");
        CalificacionesPartido notas = s.votacion().calificaciones(p.getId(), null);
        List<CalificacionesPartido.Calificacion> todas = new ArrayList<>(notas.local());
        todas.addAll(notas.visitante());
        List<ConsultasDAO.Nota> guardadas = consultas.notas(c.getCodigo(), p.getId());
        boolean hibrida = guardadas.size() == todas.size() && todas.stream().allMatch(n -> guardadas.stream().anyMatch(g -> g.jugador() == n.idJugador()
                && g.sistema() == n.notaSistema() && g.notaFinal() == n.notaFinal() && g.votos() == n.votos() && g.mvp() == n.mvp()));
        // Active votes: the same ones the fan sees.
        List<Integer> activas = consultas.votacionesActivas(c.getCodigo()).stream().map(ConsultasDAO.VotacionActiva::partido).toList();
        boolean votaciones = activas.equals(s.votacion().votacionesAbiertas().stream().map(Partido::getId).toList()) && activas.equals(List.of(p.getId()));
        s.votacion().cerrarVotacion(p.getId());
        votaciones &= consultas.votacionesActivas(c.getCodigo()).isEmpty() && s.votacion().votacionesAbiertas().isEmpty();
        if (!(tabla && alineacion && hibrida && votaciones)) {
            System.out.println("  tabla=" + tabla + " alineacion=" + alineacion + " hibrida=" + hibrida + " votaciones=" + votaciones + " " + activas);
        }
        return tabla && alineacion && hibrida && votaciones;
    }

    private static boolean probarPlantilla(ConexionDB db) throws Exception {
        CampeonatoService s = liga(db, 4);
        Partido p = s.getCampeonato().getPartidos().get(0);
        jugarCompleto(s, p);
        Equipo e = s.getCampeonato().buscarEquipo(p.getIdLocal());
        List<Jugador> plantilla = new ArrayList<>(e.getJugadores());
        // Swapping shirt numbers does not clash with «dorsal unico».
        int d0 = plantilla.get(0).getDorsal();
        plantilla.get(0).setDorsal(plantilla.get(1).getDorsal());
        plantilla.get(1).setDorsal(d0);
        s.equipos().guardarEquipo(e.getId(), e.getNombreEquipo(), "Nuevo estadio", null, plantilla);
        boolean intercambio = seLeeIgual(db, s);
        // The scorer leaves the squad: the goal stays and the id is not reused.
        Jugador goleador = plantilla.remove(8);
        int antes = s.getCampeonato().getSiguienteIdJugador();
        plantilla.add(new Jugador("Nuevo Refuerzo", "99001", 98, "Delantero centro"));
        s.equipos().guardarEquipo(e.getId(), e.getNombreEquipo(), "", null, plantilla);
        CampeonatoService otro = servicio(db);
        boolean gol = otro.buscarPartido(p.getId()).getGoles().get(0).getIdAutor() == goleador.getId()
                && otro.buscarPartido(p.getId()).getGoles().get(0).getNombreAutor().equals(goleador.getNombre())
                && contar(db, "SELECT COUNT(*) FROM jugadores WHERE NOT activo") == 1;
        boolean ids = otro.getCampeonato().buscarEquipo(e.getId()).getJugadores().stream().anyMatch(j -> j.getNombre().equals("Nuevo Refuerzo") && j.getId() >= antes);
        return intercambio && gol && ids && seLeeIgual(db, s);
    }

    /** Number -> id of the active championship's rows, as text to compare. */
    private static String idsActuales(ConexionDB db, String tabla) throws PersistenciaException {
        return db.ejecutar(con -> {
            try (var st = con.createStatement(); var rs = st.executeQuery("SELECT x.numero, x.id FROM " + tabla
                    + " x JOIN torneos t ON t.id = x.torneo_id WHERE t.situacion = 'ACTUAL' ORDER BY x.numero")) {
                StringBuilder texto = new StringBuilder();
                while (rs.next()) {
                    texto.append(rs.getInt(1)).append('=').append(rs.getInt(2)).append(' ');
                }
                return texto.toString();
            }
        });
    }

    /** Squads without ids: name, document and number of each player, per team. */
    private static String plantillas(Campeonato c) {
        StringBuilder texto = new StringBuilder();
        for (Equipo e : c.getEquipos()) {
            texto.append(e.getNombreEquipo()).append(':');
            e.getJugadores().forEach(j -> texto.append(j.getNombre()).append('/').append(j.getDocumento()).append('/').append(j.getDorsal()).append(' '));
        }
        return texto.toString();
    }

    private static boolean probarIdentidad(ConexionDB db) throws Exception {
        CampeonatoService s = liga(db, 4);
        Partido p = s.getCampeonato().getPartidos().get(0);
        String jugadores = idsActuales(db, "jugadores"), partidos = idsActuales(db, "partidos"), equipos = idsActuales(db, "equipos");
        String personas = personasActuales(db);
        int plantilla = contar(db, "SELECT COUNT(*) FROM jugadores j JOIN torneos t ON t.id = j.torneo_id WHERE t.situacion = 'ACTUAL'");
        jugarCompleto(s, p);
        int portero = p.getTitularesVisitante().get(0);
        s.votacion().votarJugador(p.getId(), portero, 8, "dispositivo-A1");
        // The team editor rebuilds each player from what the screen sends.
        alphasport.ui.ApiControlador api = new alphasport.ui.ApiControlador(s, new alphasport.service.AutenticacionService());
        api.ejecutar("login", Map.of("usuario", "admin", "clave", "123"));
        Equipo e = s.getCampeonato().getEquipos().get(0);
        List<Object> enviados = new ArrayList<>();
        e.getJugadores().forEach(j -> enviados.add(Map.of("id", j.getId(), "nombre", j.getNombre() + " Jr.", "documento", j.getDocumento(),
                "dorsal", j.getDorsal(), "posicion", j.getPosicion(), "foto", j.getFoto())));
        api.ejecutar("equipo", Map.of("id", e.getId(), "nombre", e.getNombreEquipo(), "estadio", "", "jugadores", enviados));
        s.historial().archivarActual();
        boolean estables = idsActuales(db, "jugadores").equals(jugadores) && idsActuales(db, "partidos").equals(partidos)
                && idsActuales(db, "equipos").equals(equipos) && servicio(db).getCampeonato().getEquipos().get(0).getJugadores().get(0).getNombre().endsWith(" Jr.");
        // Whatever points at the player still points at the same one.
        boolean votos = contar(db, "SELECT COUNT(*) FROM votos_publico v JOIN jugadores j ON j.id = v.jugador_id JOIN torneos t ON t.id = j.torneo_id"
                + " WHERE t.situacion = 'ACTUAL' AND j.numero = " + portero) == 1;
        // Each player is a person; editing or archiving does not change it, and the history copy is the same person.
        boolean unaPersona = personasActuales(db).equals(personas) && contar(db, "SELECT COUNT(*) FROM personas") == plantilla
                && contar(db, "SELECT COUNT(*) FROM personas WHERE nombre LIKE '% Jr.'") == enviados.size()
                && contar(db, "SELECT COUNT(*) FROM jugadores a JOIN torneos ta ON ta.id = a.torneo_id AND ta.situacion = 'ARCHIVADO'"
                        + " JOIN torneos tb ON tb.codigo = ta.codigo AND tb.situacion = 'ACTUAL'"
                        + " JOIN jugadores b ON b.torneo_id = tb.id AND b.numero = a.numero WHERE a.persona_id = b.persona_id") == plantilla;
        // The next season and «mismos equipos» keep the squads and the people.
        String antes = plantillas(s.getCampeonato()), quienes = codigosPersonas(db);
        s.siguienteTemporada("Temporada 2");
        boolean temporada = plantillas(servicio(db).getCampeonato()).equals(antes) && codigosPersonas(db).equals(quienes);
        s.crear("Otro torneo", TipoFormato.LIGA, new ConfiguracionTorneo(), true);
        boolean mismos = plantillas(servicio(db).getCampeonato()).equals(antes) && codigosPersonas(db).equals(quienes)
                && contar(db, "SELECT COUNT(*) FROM personas") == plantilla;
        // New teams are new people, even with the same names.
        s.crear("Desde cero", TipoFormato.LIGA, new ConfiguracionTorneo(), false);
        s.equipos().cargarDatosPrueba(7, 2, false);
        boolean nuevas = contar(db, "SELECT COUNT(*) FROM personas") == plantilla + 2 * s.getCampeonato().getEquipos().get(0).getJugadores().size();
        if (!(estables && votos && unaPersona && temporada && mismos && nuevas)) {
            System.out.println("  estables=" + estables + " votos=" + votos + " unaPersona=" + unaPersona + " temporada=" + temporada
                    + " mismos=" + mismos + " nuevas=" + nuevas);
        }
        return estables && votos && unaPersona && temporada && mismos && nuevas;
    }

    /** Player number -> person id, in the active championship. */
    private static String personasActuales(ConexionDB db) throws PersistenciaException {
        return db.ejecutar(con -> {
            try (var st = con.createStatement(); var rs = st.executeQuery("SELECT j.numero, j.persona_id FROM jugadores j"
                    + " JOIN torneos t ON t.id = j.torneo_id WHERE t.situacion = 'ACTUAL' ORDER BY j.numero")) {
                StringBuilder texto = new StringBuilder();
                while (rs.next()) {
                    texto.append(rs.getInt(1)).append('=').append(rs.getInt(2)).append(' ');
                }
                return texto.toString();
            }
        });
    }

    /** Person codes of the active squad, by team and shirt number (numbers change between seasons). */
    private static String codigosPersonas(ConexionDB db) throws PersistenciaException {
        return db.ejecutar(con -> {
            try (var st = con.createStatement(); var rs = st.executeQuery("SELECT e.nombre, j.dorsal, p.codigo FROM jugadores j"
                    + " JOIN torneos t ON t.id = j.torneo_id AND t.situacion = 'ACTUAL' JOIN equipos e ON e.id = j.equipo_id"
                    + " JOIN personas p ON p.id = j.persona_id WHERE j.activo ORDER BY e.nombre, j.dorsal")) {
                StringBuilder texto = new StringBuilder();
                while (rs.next()) {
                    texto.append(rs.getString(1)).append('#').append(rs.getInt(2)).append('=').append(rs.getString(3)).append(' ');
                }
                return texto.toString();
            }
        });
    }

    private static boolean probarTemporadas(ConexionDB db) throws Exception {
        CampeonatoService s = liga(db, 4);
        Partido p = s.getCampeonato().getPartidos().get(0);
        jugarCompleto(s, p);
        int portero = p.getTitularesVisitante().get(0);
        s.votacion().votarJugador(p.getId(), portero, 8, "dispositivo-T1");
        String codigo = s.getCampeonato().getCodigo();
        String jugadores = idsActuales(db, "jugadores"), partidos = idsActuales(db, "partidos"), equipos = idsActuales(db, "equipos");
        int notas = contar(db, "SELECT COUNT(*) FROM calificaciones_partido");
        // A table pointing at the players, as the Fantasy module will.
        sql(db, "CREATE TABLE fantasy_prueba (jugador_id INTEGER NOT NULL REFERENCES jugadores (id) ON DELETE CASCADE)");
        sql(db, "INSERT INTO fantasy_prueba SELECT j.id FROM jugadores j JOIN torneos t ON t.id = j.torneo_id AND t.situacion = 'ACTUAL'"
                + " WHERE j.numero = " + portero);
        s.siguienteTemporada("Temporada 2");
        // The previous championship is the history one, with the same ids, ratings and votes.
        boolean conserva = ids(db, codigo, "jugadores").equals(jugadores) && ids(db, codigo, "partidos").equals(partidos)
                && ids(db, codigo, "equipos").equals(equipos) && notas > 0 && contar(db, "SELECT COUNT(*) FROM calificaciones_partido") == notas
                && contar(db, "SELECT COUNT(*) FROM votos_publico") == 1 && contar(db, "SELECT COUNT(*) FROM torneos WHERE situacion = 'ARCHIVADO'") == 1;
        Campeonato archivado = servicio(db).historial().listar().get(0);
        conserva &= archivado.getCodigo().equals(codigo) && archivado.getFechaArchivo() != null
                && archivado.getPartidos().stream().filter(Partido::isJugado).count() == 1 && !s.getCampeonato().getCodigo().equals(codigo);
        // Whatever points at the player still finds it, and it is the same person playing the new season.
        boolean fantasy = contar(db, "SELECT COUNT(*) FROM fantasy_prueba f JOIN jugadores j ON j.id = f.jugador_id"
                + " JOIN jugadores n ON n.persona_id = j.persona_id JOIN torneos t ON t.id = n.torneo_id AND t.situacion = 'ACTUAL'") == 1;
        // Same when creating another championship and opening a backup; changing format or cancelling discards the current one.
        s.avanzar();
        jugarCompleto(s, s.getCampeonato().getPartidos().get(0));
        String segunda = s.getCampeonato().getCodigo(), jugadores2 = idsActuales(db, "jugadores");
        s.crear("Otro torneo", TipoFormato.LIGA, new ConfiguracionTorneo(), true);
        boolean otros = ids(db, segunda, "jugadores").equals(jugadores2) && servicio(db).historial().listar().size() == 2;
        byte[] respaldo = s.historial().respaldo();
        s.cambiarFormato("Otro torneo 2", TipoFormato.LIGA, new ConfiguracionTorneo());
        otros &= servicio(db).historial().listar().size() == 2 && contar(db, "SELECT COUNT(*) FROM torneos") == 3;
        s.cancelar();
        s.historial().abrirRespaldo(respaldo);
        otros &= servicio(db).historial().listar().size() == 2 && seLeeIgual(db, s) && contar(db, "SELECT COUNT(*) FROM fantasy_prueba") == 1;
        if (!(conserva && fantasy && otros)) {
            System.out.println("  conserva=" + conserva + " fantasy=" + fantasy + " otros=" + otros);
        }
        return conserva && fantasy && otros;
    }

    /** Number -> id of a table in the archived copy of the tournament. */
    private static String ids(ConexionDB db, String codigo, String tabla) throws PersistenciaException {
        return db.ejecutar(con -> {
            try (var st = con.prepareStatement("SELECT x.numero, x.id FROM " + tabla
                    + " x JOIN torneos t ON t.id = x.torneo_id WHERE t.situacion = 'ARCHIVADO' AND t.codigo = ? ORDER BY x.numero")) {
                st.setString(1, codigo);
                try (var rs = st.executeQuery()) {
                    StringBuilder texto = new StringBuilder();
                    while (rs.next()) {
                        texto.append(rs.getInt(1)).append('=').append(rs.getInt(2)).append(' ');
                    }
                    return texto.toString();
                }
            }
        });
    }

    private static void walkover(CampeonatoService s, Partido p, int ganador) throws PersistenciaException {
        s.partidos().darWalkover(p.getId(), copia(p), ganador, true);
    }

    private static boolean probarWalkover(ConexionDB db) throws Exception {
        CampeonatoService s = liga(db, 4);
        Partido p = s.getCampeonato().getPartidos().get(0);
        List<Integer> xi = new ArrayList<>(s.getCampeonato().buscarEquipo(p.getIdLocal()).getJugadores().subList(0, 11).stream().map(Jugador::getId).toList());
        Partido previa = copia(p);
        previa.setTitulares(new ArrayList<>(xi), new ArrayList<>(s.getCampeonato().buscarEquipo(p.getIdVisitante()).getJugadores()
                .subList(0, 11).stream().map(Jugador::getId).toList()));
        s.partidos().guardarPartido(p.getId(), previa, false);
        walkover(s, p, p.getIdVisitante());
        CampeonatoService otro = servicio(db);
        CalificacionesPartido notas = otro.votacion().calificaciones(p.getId(), null);
        boolean sinNotas = otro.buscarPartido(p.getId()).getGolesVisitante() == 3 && !notas.disponible() && notas.motivoSinCalificaciones().contains("W.O.")
                && contar(db, "SELECT COUNT(*) FROM calificaciones_partido") == 0;
        boolean sinVotos = falla(ReglaNegocioException.class, () -> s.votacion().votarJugador(p.getId(), xi.get(0), 8, "dispositivo-A1"))
                && s.votacion().votacionesAbiertas().isEmpty() && new ConsultasDAO(db).votacionesActivas(s.getCampeonato().getCodigo()).isEmpty();
        // The field decides, not the text: changing a walkover's notes does not turn it into a played match...
        Partido reclamo = copia(p);
        reclamo.setObservaciones("Reclamo en estudio");
        s.partidos().guardarPartido(p.getId(), reclamo, false);
        boolean porCampo = servicio(db).buscarPartido(p.getId()).isWalkover() && !s.votacion().calificaciones(p.getId(), null).disponible()
                && contar(db, "SELECT COUNT(*) FROM partidos WHERE walkover") == 1;
        // ...but recording a goal does: the match was played.
        Partido conGol = copia(p);
        conGol.setGoles(new ArrayList<>(List.of(new Gol(p.getIdVisitante(), 10, s.getCampeonato().buscarEquipo(p.getIdVisitante()).getJugadores().get(9), false, null))));
        s.partidos().guardarPartido(p.getId(), conGol, false);
        porCampo &= !servicio(db).buscarPartido(p.getId()).isWalkover() && s.votacion().calificaciones(p.getId(), null).disponible();
        // A played match whose notes start with «W.O.» has ratings and a vote.
        Partido otroPartido = s.getCampeonato().getPartidos().get(1);
        jugarCompleto(s, otroPartido);
        Partido conTexto = copia(otroPartido);
        conTexto.setObservaciones("W.O. solicitado, pero el partido se jugó");
        s.partidos().guardarPartido(otroPartido.getId(), conTexto, false);
        porCampo &= s.votacion().calificaciones(otroPartido.getId(), null).disponible() && s.votacion().votacionesAbiertas().contains(otroPartido)
                && new ConsultasDAO(db).votacionesActivas(s.getCampeonato().getCodigo()).size() == 2;
        s.votacion().cerrarVotacion(otroPartido.getId());
        // The walkover is cleared and the match is played: now it has ratings and a vote.
        Partido borrado = copia(p);
        borrado.reiniciarResultado();
        s.partidos().guardarPartido(p.getId(), borrado, false);
        Partido jugado = copia(p);
        jugado.setObservaciones("");
        jugado.setEstado(EstadoPartido.JUGADO);
        jugado.setGolesLocal(1);
        s.partidos().guardarPartido(p.getId(), jugado, false);
        boolean normal = s.votacion().calificaciones(p.getId(), null).disponible() && s.votacion().votacionesAbiertas().equals(List.of(p))
                && new ConsultasDAO(db).votacionesActivas(s.getCampeonato().getCodigo()).size() == 1;
        // Withdrawing a team awards its pending matches by walkover.
        Partido pendiente = s.getCampeonato().getPartidos().stream().filter(x -> !x.isJugado()).findFirst().orElseThrow();
        s.equipos().quitarEquipo(pendiente.getIdLocal());
        boolean retiro = pendiente.isJugado() && pendiente.getGolesVisitante() == 3
                && servicio(db).votacion().calificaciones(pendiente.getId(), null).motivoSinCalificaciones().contains("W.O.");
        if (!(sinNotas && sinVotos && porCampo && normal && retiro)) {
            System.out.println("  sinNotas=" + sinNotas + " sinVotos=" + sinVotos + " porCampo=" + porCampo + " normal=" + normal + " retiro=" + retiro);
        }
        return sinNotas && sinVotos && porCampo && normal && retiro && seLeeIgual(db, s);
    }

    /** An older backup lacks the field: it is inferred once from the text the program used to write. */
    private static boolean walkoverAnterior() throws Exception {
        Partido p = new Partido(1, 1, 2);
        MotorCampeonato.darWalkover(p, 1, "W.O. a favor de A");
        java.lang.reflect.Field campo = Partido.class.getDeclaredField("walkover");
        campo.setAccessible(true);
        campo.set(p, null);
        Partido jugado = new Partido(2, 1, 2);
        jugado.setEstado(EstadoPartido.JUGADO);
        jugado.setObservaciones("W.O. solicitado, pero se jugó");
        campo.set(jugado, null);
        return p.isWalkover() && !jugado.isWalkover();
    }

    /**
     * PostgresImagenes: photos, crests and news photos in the imagenes table, seen by every computer on the same
     * database. Older ones in datos/imagenes are uploaded automatically and never duplicated.
     */
    private static boolean probarImagenes(ConexionDB db) throws Exception {
        Path carpeta = Files.createTempDirectory("imagenes-anteriores");
        byte[] vieja = {1, 2, 3, 4}, otra = {9, 8, 7};
        Files.write(carpeta.resolve("jugador-aaaaaaaaaaaa.jpg"), vieja);
        Files.write(carpeta.resolve("noticia-bbbbbbbb.png"), otra);
        Files.write(carpeta.resolve("no-es-imagen.txt"), new byte[] {0});
        alphasport.persistence.postgres.PostgresImagenes repo = new alphasport.persistence.postgres.PostgresImagenes(db, carpeta);
        // Store and read: photos and crests (RepositorioFotos) and news photos (RepositorioImagenes).
        byte[] foto = {10, 20, 30};
        String nombreFoto = repo.guardar(foto, "jugador", "jpg");
        String nombreEscudo = repo.guardar(new byte[] {5}, "escudo", "png");
        String nombreNoticia = repo.guardar(new byte[] {6, 6}, "png");
        boolean guardar = nombreFoto.matches("jugador-[a-z0-9]{12}\\.jpg") && nombreEscudo.matches("escudo-[a-z0-9]{12}\\.png")
                && nombreNoticia.matches("noticia-[a-z0-9]{8}\\.png") && java.util.Arrays.equals(repo.leer(nombreFoto), foto)
                && contar(db, "SELECT COUNT(*) FROM imagenes") == 3;
        // Delete (news photos) and invented names or names with «../».
        repo.eliminar(nombreNoticia);
        boolean seguridad = repo.leer(nombreNoticia) == null && repo.leer("../db.properties") == null && repo.leer("JUGADOR-x.exe") == null
                && repo.leer(null) == null && contar(db, "SELECT COUNT(*) FROM imagenes") == 2;
        // Older ones: all uploaded once (without the .txt), and repeating does not duplicate them.
        int subidas = repo.subirArchivosAnteriores(), otraVez = repo.subirArchivosAnteriores();
        boolean anteriores = subidas == 2 && otraVez == 0 && contar(db, "SELECT COUNT(*) FROM imagenes") == 4
                && java.util.Arrays.equals(repo.leer("jugador-aaaaaaaaaaaa.jpg"), vieja);
        // One missing from the database but still in the folder is uploaded when requested.
        Files.write(carpeta.resolve("escudo-cccccccccccc.png"), otra);
        boolean alPedir = java.util.Arrays.equals(repo.leer("escudo-cccccccccccc.png"), otra)
                && contar(db, "SELECT COUNT(*) FROM imagenes WHERE nombre = 'escudo-cccccccccccc.png'") == 1;
        if (!(guardar && seguridad && anteriores && alPedir)) {
            System.out.println("  guardar=" + guardar + " seguridad=" + seguridad + " anteriores=" + anteriores + " (" + subidas + "/" + otraVez
                    + ") alPedir=" + alPedir);
        }
        return guardar && seguridad && anteriores && alPedir;
    }

    /** The migrations bring an older database to the same structure as schema.sql and can be repeated. */
    private static boolean probarMigraciones(ConexionDB db) throws Exception {
        boolean anterior = walkoverAnterior();
        CampeonatoService s = liga(db, 4);
        Partido p = s.getCampeonato().getPartidos().get(0);
        walkover(s, p, p.getIdLocal());
        jugarCompleto(s, s.getCampeonato().getPartidos().get(1));
        // The history copy must keep the same people.
        s.historial().archivarActual();
        String antes = foto(s);
        volverAVersionCero(db);
        boolean avisa = falla(PersistenciaException.class, db::verificar);
        List<Path> archivos = migraciones();
        for (Path m : archivos) {
            script(db, m.toString());
        }
        db.verificar();
        // 005: the accounts are still there with the new role, in lower case.
        boolean cuentas = contar(db, "SELECT COUNT(*) FROM usuarios") == 2
                && contar(db, "SELECT COUNT(*) FROM usuarios WHERE username = 'admin' AND rol = 'ORGANIZADOR'") == 1
                && contar(db, "SELECT COUNT(*) FROM usuarios WHERE username = 'ana' AND email = 'ana@correo.com' AND rol = 'AFICIONADO' AND password_hash = 'y'") == 1;
        // 006: several active, each tournament owned by the oldest organizer, and the news in the active championship.
        cuentas &= contar(db, "SELECT COUNT(*) FROM torneos WHERE propietario_id = (SELECT id FROM usuarios WHERE username = 'admin')")
                == contar(db, "SELECT COUNT(*) FROM torneos") && contar(db, "SELECT COUNT(*) FROM torneos") == 2
                && contar(db, "SELECT COUNT(*) FROM noticias n JOIN torneos t ON t.id = n.torneo_id WHERE t.situacion = 'ACTUAL'") == 1
                && contar(db, "SELECT COUNT(*) FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'torneos_un_actual'") == 0
                // 007: the images table
                && contar(db, "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'imagenes'") == 1
                // 008: emails of up to 254 characters
                && contar(db, "SELECT character_maximum_length FROM information_schema.columns WHERE table_schema = current_schema()"
                        + " AND table_name = 'usuarios' AND column_name = 'email'") == 254
                // 009: email verification
                && contar(db, "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'usuarios'"
                        + " AND column_name IN ('correo_verificado', 'codigo_verificacion', 'codigo_vence', 'codigo_intentos')") == 4;
        // The championship and its copy.
        boolean igual = cuentas && foto(servicio(db)).equals(antes) && contar(db, "SELECT COUNT(*) FROM partidos WHERE walkover") == 2;
        // One person per player, shared by the active championship and its history copy.
        int jugadores = contar(db, "SELECT COUNT(*) FROM jugadores j JOIN torneos t ON t.id = j.torneo_id WHERE t.situacion = 'ACTUAL'");
        boolean personas = jugadores > 0 && contar(db, "SELECT COUNT(*) FROM personas") == jugadores
                && contar(db, "SELECT COUNT(DISTINCT persona_id) FROM jugadores") == jugadores
                && contar(db, "SELECT COUNT(*) FROM jugadores j JOIN torneos t ON t.id = j.torneo_id WHERE t.situacion = 'ARCHIVADO'") == jugadores;
        // The program keeps saving on the migrated database.
        CampeonatoService migrado = servicio(db);
        Equipo e = migrado.getCampeonato().getEquipos().get(0);
        migrado.equipos().guardarEquipo(e.getId(), e.getNombreEquipo() + " 2", e.getEstadio(), e.getDirectorTecnico(), new ArrayList<>(e.getJugadores()));
        personas &= contar(db, "SELECT COUNT(*) FROM personas") == jugadores;
        antes = foto(migrado);
        for (Path m : archivos) {
            // Repeating them changes nothing.
            script(db, m.toString());
        }
        igual &= foto(servicio(db)).equals(antes) && contar(db, "SELECT COUNT(*) FROM usuarios") == 2
                && contar(db, "SELECT MAX(version) FROM esquema_version") == ConexionDB.VERSION_ESQUEMA
                && archivos.size() == ConexionDB.VERSION_ESQUEMA;
        if (!(anterior && avisa && igual && personas)) {
            System.out.println("  anterior=" + anterior + " avisa=" + avisa + " igual=" + igual + " personas=" + personas);
        }
        return anterior && avisa && igual && personas;
    }

    /**
     * PostgresRepositorioUsuarios: sign-up (SELECT then INSERT), repeated username or email regardless of case,
     * the password only as a hash, sign-in, and the same answers as the in-memory version.
     */
    private static boolean probarCuentas(ConexionDB db) throws Exception {
        alphasport.service.ClavesPbkdf2 rapido = new alphasport.service.ClavesPbkdf2(1000);
        alphasport.persistence.postgres.PostgresRepositorioUsuarios repo = new alphasport.persistence.postgres.PostgresRepositorioUsuarios(db);
        alphasport.service.AutenticacionService auth = new alphasport.service.AutenticacionService(repo, rapido);
        alphasport.model.Usuario ana = auth.registrar(new alphasport.service.AutenticacionService.SolicitudRegistro(
                " Ana.Torres ", "Ana Torres", "Ana@Correo.COM", "Clave#1234", "Clave#1234", "ORGANIZADOR"));
        auth.registrar(new alphasport.service.AutenticacionService.SolicitudRegistro("luis", "Luis", "luis@x.co", "Futbol#2026", "Futbol#2026", "AFICIONADO"));
        // The row: username and email in lower case, new role and the password only as a hash.
        boolean fila = ana.getNombre().equals("ana.torres") && contar(db, "SELECT COUNT(*) FROM usuarios") == 2
                // The session carries the account id.
                && ana.getId() == contar(db, "SELECT id FROM usuarios WHERE username = 'ana.torres'")
                && contar(db, "SELECT COUNT(*) FROM usuarios WHERE username = 'ana.torres' AND email = 'ana@correo.com' AND rol = 'ORGANIZADOR'"
                        + " AND nombre = 'Ana Torres' AND password_hash LIKE 'pbkdf2_sha256$%' AND password_hash NOT LIKE '%Clave#1234%'") == 1
                && contar(db, "SELECT COUNT(*) FROM usuarios WHERE username = 'luis' AND rol = 'AFICIONADO'") == 1;
        // Reads and queries ignore case and surrounding spaces.
        alphasport.model.CuentaUsuario leida = repo.buscar("  ANA.TORRES ").orElseThrow();
        boolean lectura = leida.rol() == alphasport.model.Rol.ORGANIZADOR && leida.correo().equals("ana@correo.com")
                && repo.buscar("nadie").isEmpty() && repo.existeUsuario("Ana.Torres") && !repo.existeUsuario("otra")
                && repo.existeCorreo(" ANA@correo.com") && !repo.existeCorreo("otra@x.co");
        // Repeats: the repository reports them and does not insert; skipping the query, the UNIQUE key stops the INSERT.
        boolean repetidos = repo.crear(new alphasport.model.CuentaUsuario("ANA.torres", "Otra", "otra@x.co", alphasport.model.Rol.AFICIONADO, "h"))
                == RepositorioUsuarios.Alta.USUARIO_EN_USO
                && repo.crear(new alphasport.model.CuentaUsuario("otra", "Otra", "ana@CORREO.com", alphasport.model.Rol.AFICIONADO, "h"))
                == RepositorioUsuarios.Alta.CORREO_EN_USO
                && contar(db, "SELECT COUNT(*) FROM usuarios") == 2;
        boolean unico = falla(PersistenciaException.class, () -> sql(db,
                "INSERT INTO usuarios (nombre, username, email, password_hash, rol) VALUES ('X', 'luis', 'z@x.co', 'h', 'AFICIONADO')"));
        // Sign-in against the table.
        boolean login = auth.iniciarSesion("ANA.TORRES", "Clave#1234").puedeEditar() && !auth.iniciarSesion("luis", "Futbol#2026").puedeEditar()
                && falla(alphasport.service.ReglaNegocioException.class, () -> auth.iniciarSesion("luis", "otra1234"))
                && falla(alphasport.service.ReglaNegocioException.class, () -> auth.iniciarSesion("nadie", "otra1234"));
        // An unknown role in the table does not let anyone in (no role is guessed).
        sql(db, "ALTER TABLE usuarios DROP CONSTRAINT usuarios_rol_check");
        sql(db, "UPDATE usuarios SET rol = 'JEFE' WHERE username = 'luis'");
        boolean rolRaro = falla(PersistenciaException.class, () -> repo.buscar("luis"));
        // The in-memory version answers the same questions the same way.
        RepositorioUsuariosEnMemoria memoria = new RepositorioUsuariosEnMemoria(List.of(leida));
        boolean contratos = memoria.existeUsuario("ANA.TORRES") == repo.existeUsuario("ANA.TORRES")
                && memoria.existeCorreo("ANA@correo.com") == repo.existeCorreo("ANA@correo.com")
                && memoria.buscar("nadie").isEmpty() == repo.buscar("nadie").isEmpty()
                && memoria.crear(new alphasport.model.CuentaUsuario("ana.torres", "x", "q@x.co", alphasport.model.Rol.AFICIONADO, "h"))
                == RepositorioUsuarios.Alta.USUARIO_EN_USO;
        // An old account whose password breaks today's rules still signs in (login does not measure strength),
        // and a valid email longer than 120 characters fits the column (up to 254).
        repo.crear(new alphasport.model.CuentaUsuario("viejo", "Viejo", "viejo@x.co", alphasport.model.Rol.AFICIONADO, rapido.hash("abc123")));
        String correoLargo = "a".repeat(60) + "@" + "b".repeat(60) + "." + "c".repeat(60) + ".com";
        auth.registrar(new alphasport.service.AutenticacionService.SolicitudRegistro("largo", "Largo", correoLargo, "Clave#1234", "Clave#1234", "AFICIONADO"));
        boolean nuevasReglas = auth.iniciarSesion("viejo", "abc123").getRol() == alphasport.model.Rol.AFICIONADO
                && repo.existeCorreo(correoLargo) && correoLargo.length() > 120;
        // Profile in the table: data, password and verification code with SELECT / UPDATE (the «largo» account).
        List<String> enviados = new ArrayList<>();
        alphasport.service.PerfilService perfil = new alphasport.service.PerfilService(repo, rapido, (correo, codigo) -> enviados.add(codigo),
                java.time.Clock.systemUTC());
        perfil.actualizarDatos("largo", "Largo Nuevo", "largo@x.co", "Clave#1234");
        boolean perfilDatos = contar(db, "SELECT COUNT(*) FROM usuarios WHERE username = 'largo' AND nombre = 'Largo Nuevo' AND email = 'largo@x.co'"
                + " AND correo_verificado = FALSE") == 1
                && falla(alphasport.service.ReglaNegocioException.class, () -> perfil.actualizarDatos("largo", "Largo", "viejo@x.co", "Clave#1234"));
        perfil.cambiarClave("largo", "Clave#1234", "Otra#9876", "Otra#9876");
        perfil.enviarCodigo("largo");
        RepositorioUsuarios.Verificacion pendiente = repo.verificacion("largo");
        boolean perfilCodigo = auth.iniciarSesion("largo", "Otra#9876") != null && enviados.size() == 1
                && pendiente.codigoHash() != null && !pendiente.codigoHash().contains(enviados.get(0)) && pendiente.intentos() == 0
                && pendiente.venceEn() > System.currentTimeMillis() + 14 * 60_000L && pendiente.venceEn() <= System.currentTimeMillis() + 15 * 60_000L
                && falla(alphasport.service.ReglaNegocioException.class, () -> perfil.verificarCodigo("largo", enviados.get(0).equals("000000") ? "111111" : "000000"))
                && repo.verificacion("largo").intentos() == 1;
        perfil.verificarCodigo("largo", enviados.get(0));
        perfilCodigo &= repo.verificacion("largo").correoVerificado() && repo.verificacion("largo").codigoHash() == null
                && contar(db, "SELECT COUNT(*) FROM usuarios WHERE username = 'largo' AND correo_verificado AND codigo_verificacion IS NULL") == 1;
        // Another email: back to unverified.
        perfil.actualizarDatos("largo", "Largo Nuevo", "largo2@x.co", "Otra#9876");
        perfilCodigo &= !repo.verificacion("largo").correoVerificado();
        nuevasReglas &= perfilDatos && perfilCodigo;
        if (!(fila && lectura && repetidos && unico && login && rolRaro && contratos && nuevasReglas)) {
            System.out.println("  fila=" + fila + " lectura=" + lectura + " repetidos=" + repetidos + " unico=" + unico + " login=" + login
                    + " rolRaro=" + rolRaro + " contratos=" + contratos + " nuevasReglas=" + nuevasReglas + " perfilDatos=" + perfilDatos
                    + " perfilCodigo=" + perfilCodigo);
        }
        return fila && lectura && repetidos && unico && login && rolRaro && contratos && nuevasReglas;
    }

    /**
     * Several active championships in the database: each tournament with its owner, teams, matches, votes and news
     * kept apart; another program sees the same; an organizer never touches another's; ending one leaves the rest;
     * and a championship without owner can be taken only once.
     */
    private static boolean probarVariosCampeonatos(ConexionDB db) throws Exception {
        alphasport.service.ClavesPbkdf2 rapido = new alphasport.service.ClavesPbkdf2(1000);
        alphasport.service.AutenticacionService auth = new alphasport.service.AutenticacionService(
                new alphasport.persistence.postgres.PostgresRepositorioUsuarios(db), rapido);
        java.util.function.BiFunction<String, String, alphasport.model.Usuario> registrar = (usuario, tipo) -> {
            try {
                return auth.registrar(new alphasport.service.AutenticacionService.SolicitudRegistro(usuario, usuario.toUpperCase(),
                        usuario + "@x.co", "Clave#1234", "Clave#1234", tipo));
            } catch (PersistenciaException e) {
                throw new IllegalStateException(e);
            }
        };
        alphasport.model.Usuario ana = registrar.apply("anabel", "ORGANIZADOR"), beto = registrar.apply("beto", "ORGANIZADOR"),
                luis = registrar.apply("luis", "AFICIONADO");
        java.util.function.Supplier<alphasport.service.GestorCampeonatos> programa = () -> {
            PostgresRepositorioHistorial historial = new PostgresRepositorioHistorial(db);
            return new alphasport.service.GestorCampeonatos(new alphasport.persistence.postgres.PostgresRepositorioCampeonatos(db), historial,
                    r -> new CampeonatoService(r, historial, db));
        };
        alphasport.service.GestorCampeonatos gestor = programa.get();
        ConfiguracionTorneo cfg = new ConfiguracionTorneo();
        cfg.setSorteoAleatorio(false);
        CampeonatoService ligaAna = gestor.crear(ana, "Liga Ana", TipoFormato.LIGA, cfg, null).servicio();
        CampeonatoService copaAna = gestor.crear(ana, "Copa Ana", TipoFormato.ELIMINACION_DIRECTA, cfg, null).servicio();
        CampeonatoService ligaBeto = gestor.crear(beto, "Liga Beto", TipoFormato.LIGA, cfg, null).servicio();
        ligaAna.equipos().cargarDatosPrueba(11, 4, true);
        copaAna.equipos().cargarDatosPrueba(22, 2, true);
        ligaBeto.equipos().cargarDatosPrueba(33, 4, true);
        String a = ligaAna.getCampeonato().getCodigo(), c = copaAna.getCampeonato().getCodigo(), b = ligaBeto.getCampeonato().getCodigo();
        // Three active, each with its owner in the row.
        java.util.function.ToIntFunction<String> duenoDe = codigo -> {
            try {
                return contar(db, "SELECT COALESCE(propietario_id, 0) FROM torneos WHERE situacion = 'ACTUAL' AND codigo = '" + codigo + "'");
            } catch (PersistenciaException e) {
                throw new IllegalStateException(e);
            }
        };
        boolean filas = contar(db, "SELECT COUNT(*) FROM torneos WHERE situacion = 'ACTUAL'") == 3
                && duenoDe.applyAsInt(a) == ana.getId() && duenoDe.applyAsInt(c) == ana.getId() && duenoDe.applyAsInt(b) == beto.getId();
        // Another program (another manager) sees the same, and each organizer only their own.
        alphasport.service.GestorCampeonatos otro = programa.get();
        java.util.function.Function<alphasport.model.Usuario, List<String>> nombres = u -> otro.activos(u).stream()
                .map(alphasport.service.GestorCampeonatos.Resumen::nombre).toList();
        boolean listado = nombres.apply(ana).equals(List.of("Liga Ana", "Copa Ana")) && nombres.apply(beto).equals(List.of("Liga Beto"))
                && nombres.apply(luis).equals(List.of("Liga Ana", "Copa Ana", "Liga Beto"))
                && otro.activos(luis).stream().filter(r -> r.codigo().equals(b)).findFirst().orElseThrow().organizador().equals("BETO")
                && otro.paraLeer(a, luis).getCampeonato().getEquipos().size() == 4 && otro.paraLeer(c, luis).getCampeonato().getEquipos().size() == 2;
        // Saving one does not change the version (or the data) of the others.
        int versionBeto = contar(db, "SELECT version FROM torneos WHERE codigo = '" + b + "' AND situacion = 'ACTUAL'");
        ligaAna.avanzar();
        Partido jugado = ligaAna.getCampeonato().getPartidos().get(0);
        jugarCompleto(ligaAna, jugado);
        int titular = ligaAna.getCampeonato().buscarPartido(jugado.getId()).getTitularesLocal().get(0);
        ligaAna.votacion().votarJugador(jugado.getId(), titular, 8, "dispositivo-P1");
        boolean separados = contar(db, "SELECT version FROM torneos WHERE codigo = '" + b + "' AND situacion = 'ACTUAL'") == versionBeto
                && contar(db, "SELECT COUNT(*) FROM partidos p JOIN torneos t ON t.id = p.torneo_id WHERE t.codigo = '" + b + "'") == 0
                && contar(db, "SELECT COUNT(*) FROM votos_publico v JOIN partidos p ON p.id = v.partido_id JOIN torneos t ON t.id = p.torneo_id"
                        + " WHERE t.codigo = '" + a + "'") > 0
                && contar(db, "SELECT COUNT(*) FROM equipos e JOIN torneos t ON t.id = e.torneo_id WHERE t.codigo = '" + b + "'") == 4
                && otro.paraLeer(a, luis).getCampeonato().getPartidos().stream().filter(Partido::isJugado).count() == 1
                && otro.paraLeer(b, luis).getCampeonato().getPartidos().isEmpty();
        // Permissions: Ana neither manages nor sees Beto's; Luis reads everything and changes nothing.
        boolean permisos = codigoDe(() -> gestor.paraGestionar(b, ana)).equals("PERMISO") && codigoDe(() -> gestor.paraLeer(b, ana)).equals("PERMISO")
                && codigoDe(() -> gestor.paraGestionar(a, luis)).equals("PERMISO") && codigoDe(() -> gestor.terminar(b, ana)).equals("PERMISO")
                && gestor.paraLeer(b, luis) != null && codigoDe(() -> gestor.paraLeer("nada0000", luis)).equals("CAMPEONATO");
        // News per championship (noticias.torneo_id).
        alphasport.service.NoticiasService noticias = new alphasport.service.NoticiasService(new PostgresRepositorioNoticias(db));
        alphasport.model.Noticia propuesta = noticias.de(a).proponer("Para la liga de Ana", "Cuerpo de la noticia", "Luis", null);
        boolean deAna = noticias.de(a).pendientes().size() == 1 && noticias.de(b).pendientes().isEmpty()
                && contar(db, "SELECT COUNT(*) FROM noticias n JOIN torneos t ON t.id = n.torneo_id WHERE t.codigo = '" + a + "'") == 1
                && codigoDe(() -> noticias.de(b).aprobar(propuesta.getId())).equals("REGLA");
        // Ending Ana's league: it moves to the history with its ids; Ana's cup and Beto's league stay the same.
        int idLigaAna = contar(db, "SELECT id FROM torneos WHERE codigo = '" + a + "' AND situacion = 'ACTUAL'");
        gestor.terminar(a, ana);
        boolean terminar = contar(db, "SELECT COUNT(*) FROM torneos WHERE situacion = 'ACTUAL'") == 2
                && contar(db, "SELECT COUNT(*) FROM torneos WHERE id = " + idLigaAna + " AND situacion = 'ARCHIVADO'") == 1
                && contar(db, "SELECT version FROM torneos WHERE codigo = '" + b + "' AND situacion = 'ACTUAL'") == versionBeto
                && programa.get().historial(ana).stream().map(Campeonato::getNombreCampeonato).toList().equals(List.of("Liga Ana"))
                && programa.get().historial(beto).isEmpty() && programa.get().activos(luis).size() == 2;
        // Without owner (for example the one from seed.sql): it can be taken only once.
        sql(db, "UPDATE torneos SET propietario_id = NULL WHERE codigo = '" + c + "'");
        alphasport.service.GestorCampeonatos tercero = programa.get();
        boolean tomar = tercero.sinOrganizador(beto).size() == 1 && tercero.activos(ana).isEmpty()
                && codigoDe(() -> tercero.paraGestionar(c, ana)).equals("PERMISO");
        tercero.tomar(c, beto);
        tomar &= codigoDe(() -> programa.get().tomar(c, ana)).equals("PERMISO") && duenoDe.applyAsInt(c) == beto.getId()
                && programa.get().paraGestionar(c, beto) != null;
        if (!(filas && listado && separados && permisos && deAna && terminar && tomar)) {
            System.out.println("  filas=" + filas + " listado=" + listado + " separados=" + separados + " permisos=" + permisos + " deAna=" + deAna
                    + " terminar=" + terminar + " tomar=" + tomar);
        }
        return filas && listado && separados && permisos && deAna && terminar && tomar;
    }

    /**
     * What the fan's «Campeonatos» screen does, through the API and on the database: sees every active championship
     * with its organizer, picks one, switches to another, cannot manage any and, if the followed one ends, must
     * choose again.
     */
    private static boolean probarAficionadoElige(ConexionDB db) throws Exception {
        alphasport.service.ClavesPbkdf2 rapido = new alphasport.service.ClavesPbkdf2(1000);
        alphasport.service.AutenticacionService auth = new alphasport.service.AutenticacionService(
                new alphasport.persistence.postgres.PostgresRepositorioUsuarios(db), rapido);
        for (String[] cuenta : new String[][] {{"anita", "ORGANIZADOR"}, {"beto", "ORGANIZADOR"}, {"luis", "AFICIONADO"}, {"maria", "AFICIONADO"}}) {
            auth.registrar(new alphasport.service.AutenticacionService.SolicitudRegistro(cuenta[0], cuenta[0].toUpperCase(), cuenta[0] + "@x.co",
                    "Futbol#2026", "Futbol#2026", cuenta[1]));
        }
        PostgresRepositorioHistorial historial = new PostgresRepositorioHistorial(db);
        alphasport.service.GestorCampeonatos gestor = new alphasport.service.GestorCampeonatos(
                new alphasport.persistence.postgres.PostgresRepositorioCampeonatos(db), historial, r -> new CampeonatoService(r, historial, db));
        alphasport.ui.ApiControlador base = new alphasport.ui.ApiControlador(gestor, new alphasport.service.SesionService(auth),
                new alphasport.service.NoticiasService(new PostgresRepositorioNoticias(db)),
                new alphasport.service.FotosService(new alphasport.persistence.RepositorioFotosEnMemoria()));
        java.util.function.Function<String, alphasport.ui.ApiControlador> entrar = usuario -> {
            alphasport.ui.ApiControlador api = base.cliente(null);
            try {
                api.ejecutar("login", java.util.Map.of("usuario", usuario, "clave", "Futbol#2026"));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            return api;
        };
        ConfiguracionTorneo cfg = new ConfiguracionTorneo();
        alphasport.model.Usuario ana = entrar.apply("anita").getUsuarioActual(), beto = entrar.apply("beto").getUsuarioActual();
        CampeonatoService ligaAna = gestor.crear(ana, "Liga Ana", TipoFormato.LIGA, cfg, null).servicio();
        CampeonatoService copaAna = gestor.crear(ana, "Copa Ana", TipoFormato.ELIMINACION_DIRECTA, cfg, null).servicio();
        CampeonatoService ligaBeto = gestor.crear(beto, "Liga Beto", TipoFormato.LIGA, cfg, null).servicio();
        ligaAna.equipos().cargarDatosPrueba(11, 4, true);
        copaAna.equipos().cargarDatosPrueba(22, 2, true);
        ligaBeto.equipos().cargarDatosPrueba(33, 4, true);
        copaAna.avanzar();
        jugarCompleto(copaAna, copaAna.getCampeonato().getPartidos().get(0));
        String a = ligaAna.getCampeonato().getCodigo(), c = copaAna.getCampeonato().getCodigo(), b = ligaBeto.getCampeonato().getCodigo();
        java.util.function.Function<java.util.Map<String, Object>, String> nombreDe = estado -> Boolean.TRUE.equals(estado.get("hay"))
                ? String.valueOf(((java.util.Map<?, ?>) estado.get("campeonato")).get("nombre")) : "(ninguno)";

        // The list: the three active ones with their organizer; without a choice, one must be chosen.
        alphasport.ui.ApiControlador luis = entrar.apply("luis");
        List<?> lista = (List<?>) luis.consultar("campeonatos").get("campeonatos");
        List<String> vistos = lista.stream().map(x -> ((java.util.Map<?, ?>) x).get("nombre") + "/" + ((java.util.Map<?, ?>) x).get("organizador")).toList();
        boolean listado = vistos.equals(List.of("Liga Ana/ANITA", "Copa Ana/ANITA", "Liga Beto/BETO"))
                && ((List<?>) luis.consultar("campeonatos").get("sinOrganizador")).isEmpty()
                && "(ninguno)".equals(nombreDe.apply(luis.consultar("estado"))) && Boolean.TRUE.equals(luis.consultar("estado").get("elegir"));
        // Picks Beto's league and sees it (with its teams); switches to Ana's cup.
        luis.ejecutar("campeonato/elegir", java.util.Map.of("codigo", b));
        boolean elige = nombreDe.apply(luis.consultar("estado")).equals("Liga Beto")
                && ((List<?>) luis.consultar("estado").get("equipos")).size() == 4
                && b.equals(luis.consultar("campeonatos").get("elegido"));
        luis.ejecutar("campeonato/elegir", java.util.Map.of("codigo", c));
        boolean cambia = nombreDe.apply(luis.consultar("estado")).equals("Copa Ana") && ((List<?>) luis.consultar("estado").get("equipos")).size() == 2;
        // Read-only: manages neither the followed one nor another.
        boolean soloLectura = "PERMISO".equals(codigoDe(() -> luis.ejecutar("equipo/rapido", java.util.Map.of("nombre", "Intruso"))))
                && "PERMISO".equals(codigoDe(() -> luis.ejecutar("campeonato/terminar", java.util.Map.of("codigo", c))))
                && copaAna.getCampeonato().getEquipos().size() == 2;
        // Each fan picks their own: Luis's choice does not change Maria's.
        alphasport.ui.ApiControlador maria = entrar.apply("maria");
        maria.ejecutar("campeonato/elegir", java.util.Map.of("codigo", a));
        boolean independientes = nombreDe.apply(maria.consultar("estado")).equals("Liga Ana") && nombreDe.apply(luis.consultar("estado")).equals("Copa Ana");
        // A new session does not remember the choice (that is why the screen keeps the last followed one on the computer).
        alphasport.ui.ApiControlador luisOtraVez = entrar.apply("luis");
        boolean sesionNueva = "(ninguno)".equals(nombreDe.apply(luisOtraVez.consultar("estado")));
        luisOtraVez.ejecutar("campeonato/elegir", java.util.Map.of("codigo", c));
        // Ana ends the cup: whoever followed it goes back to the list, and it can no longer be chosen.
        gestor.terminar(c, ana);
        java.util.Map<String, Object> despues = luisOtraVez.consultar("estado");
        boolean termina = "(ninguno)".equals(nombreDe.apply(despues)) && Boolean.TRUE.equals(despues.get("elegir"))
                && "CAMPEONATO".equals(codigoDe(() -> luisOtraVez.ejecutar("campeonato/elegir", java.util.Map.of("codigo", c))))
                && ((List<?>) luisOtraVez.consultar("campeonatos").get("campeonatos")).size() == 2
                && nombreDe.apply(maria.consultar("estado")).equals("Liga Ana");
        boolean todo = listado && elige && cambia && soloLectura && independientes && sesionNueva && termina;
        if (!todo) {
            System.out.println("  listado=" + listado + " " + vistos + " elige=" + elige + " cambia=" + cambia + " soloLectura=" + soloLectura
                    + " independientes=" + independientes + " sesionNueva=" + sesionNueva + " termina=" + termina);
        }
        return todo;
    }

    /** Code of the ReglaNegocioException the action throws (null if it throws none). */
    private static String codigoDe(Accion accion) {
        try {
            accion.hacer();
            return "NINGUNO";
        } catch (alphasport.service.ReglaNegocioException e) {
            return e.getCodigo();
        } catch (Exception e) {
            return "otra excepcion: " + e;
        }
    }

    private static List<Path> migraciones() throws Exception {
        try (var archivos = Files.list(Path.of("database/migraciones"))) {
            return archivos.filter(f -> f.toString().endsWith(".sql")).sorted().toList();
        }
    }

    /** Leaves the database as the first version of schema.sql created it. */
    private static void volverAVersionCero(ConexionDB db) throws Exception {
        // As before 007: images still in the datos/imagenes folder.
        sql(db, "DROP TABLE imagenes");
        // As before 006: a single active championship, tournaments without owner and news without championship.
        sql(db, "ALTER TABLE noticias DROP COLUMN torneo_id");
        sql(db, "ALTER TABLE torneos DROP COLUMN propietario_id");
        sql(db, "CREATE UNIQUE INDEX torneos_un_actual ON torneos (situacion) WHERE situacion = 'ACTUAL'");
        sql(db, "INSERT INTO noticias (titulo, cuerpo, autor, rol_autor, aprobado) VALUES ('Noticia anterior', 'Cuerpo', 'Ana', 'ADMIN', TRUE)");
        // usuarios as before 005: ADMIN and VISITANTE roles, and username or email with upper case.
        sql(db, "ALTER TABLE usuarios DROP CONSTRAINT usuarios_minusculas");
        sql(db, "ALTER TABLE usuarios DROP CONSTRAINT usuarios_rol_check");
        sql(db, "ALTER TABLE usuarios ALTER COLUMN rol TYPE VARCHAR(10)");
        sql(db, "ALTER TABLE usuarios ALTER COLUMN rol SET DEFAULT 'VISITANTE'");
        sql(db, "ALTER TABLE usuarios ADD CONSTRAINT usuarios_rol_check CHECK (rol IN ('ADMIN', 'VISITANTE'))");
        sql(db, "INSERT INTO usuarios (nombre, username, email, password_hash, rol) VALUES ('Administrador', 'admin', 'admin@alphasport.local', 'x', 'ADMIN'),"
                + " ('Ana', 'Ana', 'Ana@Correo.COM', 'y', 'VISITANTE')");
        sql(db, "DROP TABLE movimientos_division");
        sql(db, "ALTER TABLE jugadores DROP CONSTRAINT jugadores_documento_unico");
        sql(db, "ALTER TABLE jugadores DROP COLUMN persona_id");
        sql(db, "DROP TABLE personas");
        sql(db, "DROP VIEW v_votaciones_activas");
        sql(db, "ALTER TABLE partidos DROP COLUMN walkover");
        sql(db, "DROP TABLE esquema_version");
        sql(db, "CREATE VIEW v_votaciones_activas AS SELECT p.id AS partido_id, p.torneo_id, p.numero AS partido_numero, ''::varchar(200) AS local,"
                + " ''::varchar(200) AS visitante, p.goles_local, p.goles_visitante, p.horas_votacion, p.finalizado_en AS cierra_en, 0::bigint AS votos FROM partidos p");
    }

    private static boolean probarDosProgramas(ConexionDB db) throws Exception {
        CampeonatoService escritorio = liga(db, 4);
        try (ConexionDB otraConexion = new ConexionDB(CONFIGURACION, esquemaDe(db))) {
            CampeonatoService web = servicio(otraConexion);
            Partido p = escritorio.getCampeonato().getPartidos().get(0);
            Partido d = copia(p);
            d.setSede("Cambiada en el escritorio");
            escritorio.partidos().guardarPartido(p.getId(), d, false);
            // Without synchronizing, the web does not overwrite the change: it is warned and keeps the new data.
            Partido dw = copia(web.buscarPartido(p.getId()));
            dw.setSede("Cambiada en la web");
            boolean conflicto = falla(PersistenciaException.class, () -> web.partidos().guardarPartido(p.getId(), dw, false))
                    && web.buscarPartido(p.getId()).getSede().equals("Cambiada en el escritorio");
            // Retrying does save.
            web.partidos().guardarPartido(p.getId(), dw, false);
            escritorio.sincronizar();
            boolean sincroniza = escritorio.buscarPartido(p.getId()).getSede().equals("Cambiada en la web") && foto(escritorio).equals(foto(web));
            // One cancels the championship: the other notices.
            web.cancelar();
            escritorio.sincronizar();
            boolean cancelado = !escritorio.hayCampeonato() && contar(db, "SELECT COUNT(*) FROM equipos") == 0;
            return conflicto && sincroniza && cancelado;
        }
    }

    private static String esquemaDe(ConexionDB db) throws PersistenciaException {
        return db.ejecutar(con -> con.getSchema());
    }

    private static boolean probarHistorial(ConexionDB db) throws Exception {
        CampeonatoService s = liga(db, 4);
        Partido p = s.getCampeonato().getPartidos().get(0);
        jugarCompleto(s, p);
        s.historial().archivarActual();
        String codigo = s.getCampeonato().getCodigo();
        Partido d = copia(p);
        d.setSede("Cambio posterior");
        s.partidos().guardarPartido(p.getId(), d, false);
        CampeonatoService otro = servicio(db);
        Campeonato archivado = otro.historial().listar().get(0);
        boolean copia = otro.historial().listar().size() == 1 && archivado.getCodigo().equals(codigo) && archivado.getPartidos().get(0).getSede().equals("Estadio de prueba")
                && archivado.getPartidos().get(0).getGoles().size() == 3 && otro.buscarPartido(p.getId()).getSede().equals("Cambio posterior");
        // Archived again: it replaces the copy.
        s.historial().archivarActual();
        boolean reemplaza = servicio(db).historial().listar().size() == 1 && servicio(db).historial().listar().get(0).getPartidos().get(0).getSede().equals("Cambio posterior");
        s.siguienteTemporada("Liga 2");
        boolean siguiente = seLeeIgual(db, s) && s.getCampeonato().getPartidos().isEmpty() && servicio(db).historial().listar().size() == 1;
        byte[] respaldo = s.historial().respaldo();
        s.cancelar();
        s.historial().abrirRespaldo(respaldo);
        boolean respaldado = seLeeIgual(db, s);
        s.historial().eliminarDelHistorial(codigo);
        boolean borrado = servicio(db).historial().listar().isEmpty() && falla(ReglaNegocioException.class, () -> s.historial().eliminarDelHistorial(codigo));
        if (!(copia && reemplaza && siguiente && respaldado && borrado)) {
            System.out.println("  copia=" + copia + " reemplaza=" + reemplaza + " siguiente=" + siguiente + " respaldado=" + respaldado + " borrado=" + borrado);
        }
        return copia && reemplaza && siguiente && respaldado && borrado;
    }

    /** An 8-team league in 2 divisions with 1 promotion, played until there is a champion. */
    private static CampeonatoService ligaConDivisionesTerminada(ConexionDB db) throws Exception {
        CampeonatoService s = servicio(db);
        ConfiguracionTorneo cfg = new ConfiguracionTorneo();
        cfg.setSorteoAleatorio(false);
        cfg.setDivisiones(2);
        cfg.setAscensos(1);
        s.crear("Temporada 1", TipoFormato.LIGA, cfg, false);
        s.equipos().cargarDatosPrueba(11, 8, true);
        s.avanzar();
        Random azar = new Random(3);
        while (!s.getCampeonato().isTerminado()) {
            for (Partido p : new ArrayList<>(s.getCampeonato().getPartidos())) {
                if (!p.isJugado()) {
                    Partido d = copia(p);
                    d.setEstado(EstadoPartido.JUGADO);
                    d.setGolesLocal(azar.nextInt(4));
                    d.setGolesVisitante(azar.nextInt(4));
                    s.partidos().guardarPartido(p.getId(), d, true);
                }
            }
            s.avanzar();
        }
        return s;
    }

    /**
     * On a season change («Siguiente temporada» or a new championship with the same teams) the top teams of each
     * division go up and the bottom ones go down; the reason is stored, and the players stay the same
     * people.
     */
    private static boolean probarAscensos(ConexionDB db) throws Exception {
        boolean bien = true;
        for (String camino : List.of("siguiente", "nuevo")) {
            sql(db, "DELETE FROM torneos");
            CampeonatoService s = ligaConDivisionesTerminada(db);
            Campeonato antes = s.getCampeonato();
            int primeroB = MotorCampeonato.ids(s.getMotor().tablaDeGrupo(0, 1)).get(0);
            List<Integer> tablaA = MotorCampeonato.ids(s.getMotor().tablaDeGrupo(0, 0));
            String sube = antes.nombreDe(primeroB), baja = antes.nombreDe(tablaA.get(tablaA.size() - 1));
            String personas = personasPorDocumento(db, "ACTUAL");
            String resumen = camino.equals("siguiente") ? s.siguienteTemporada("Temporada 2")
                    : s.crear("Temporada 2", TipoFormato.LIGA, antes.getConfiguracion(), true);
            // What was stored.
            CampeonatoService leido = servicio(db);
            Campeonato c = leido.getCampeonato();
            boolean movidos = c.getNombreCampeonato().equals("Temporada 2") && c.divisionDe(c.buscarEquipoPorNombre(sube)) == 0
                    && c.divisionDe(c.buscarEquipoPorNombre(baja)) == 1 && resumen.contains("Suben a la Liga A: " + sube)
                    && resumen.contains("Bajan a la Liga B: " + baja);
            boolean constancia = c.getMovimientos().size() == 2 && c.getMovimientos().stream().anyMatch(m -> m.isAscenso()
                    && m.nombreEquipo().equals(sube) && m.puesto() == 1 && m.temporadaAnterior().equals("Temporada 1")
                    && m.idEquipo() == c.buscarEquipoPorNombre(sube).getId())
                    && contar(db, "SELECT COUNT(*) FROM movimientos_division m JOIN torneos t ON t.id = m.torneo_id AND t.situacion = 'ACTUAL'") == 2;
            boolean identidad = !personas.isEmpty() && personasPorDocumento(db, "ACTUAL").equals(personas)
                    && personasPorDocumento(db, "ARCHIVADO").equals(personas)
                    && leido.historial().listar().size() == 1;
            if (!(movidos && constancia && identidad)) {
                System.out.println("  " + camino + ": movidos=" + movidos + " constancia=" + constancia + " identidad=" + identidad + " " + resumen);
            }
            bien &= movidos && constancia && identidad;
        }
        return bien;
    }

    /** Document -> person code of the active players of the CURRENT or ARCHIVED tournament. */
    private static String personasPorDocumento(ConexionDB db, String situacion) throws PersistenciaException {
        return db.ejecutar(con -> {
            try (var st = con.createStatement(); var rs = st.executeQuery("SELECT j.documento, p.codigo FROM jugadores j"
                    + " JOIN torneos t ON t.id = j.torneo_id AND t.situacion = '" + situacion + "' JOIN personas p ON p.id = j.persona_id"
                    + " WHERE j.activo ORDER BY j.documento")) {
                StringBuilder texto = new StringBuilder();
                while (rs.next()) {
                    texto.append(rs.getString(1)).append('=').append(rs.getString(2)).append(' ');
                }
                return texto.toString();
            }
        });
    }

    /**
     * The database also rejects two active players of the tournament with the same document (even bypassing the
     * service), with a clear message; and migration 003 is not applied if there are repeats: it names them.
     */
    private static boolean probarDocumentoUnico(ConexionDB db) throws Exception {
        CampeonatoService s = liga(db, 4);
        String doc = s.getCampeonato().getEquipos().get(0).getJugadores().get(0).getDocumento();
        int otro = s.getCampeonato().getEquipos().get(1).getJugadores().get(0).getId();
        String error = "";
        try {
            sql(db, "UPDATE jugadores SET documento = ' " + doc.toLowerCase() + " ' WHERE numero = " + otro
                    + " AND torneo_id = (SELECT id FROM torneos WHERE situacion = 'ACTUAL')");
        } catch (PersistenciaException e) {
            error = e.getMessage();
        }
        boolean base = error.contains("mismo documento");
        // A player who left the squad (inactive) does not count, nor does one in another tournament (the history).
        sql(db, "UPDATE jugadores SET activo = FALSE WHERE numero = " + otro);
        sql(db, "UPDATE jugadores SET documento = '" + doc + "' WHERE numero = " + otro);
        // The migration names any repeats it finds.
        sql(db, "ALTER TABLE jugadores DROP CONSTRAINT jugadores_documento_unico");
        sql(db, "UPDATE jugadores SET activo = TRUE WHERE numero = " + otro);
        String aviso = "";
        try {
            script(db, "database/migraciones/003_documento_unico.sql");
        } catch (PersistenciaException e) {
            aviso = e.getMessage();
        }
        boolean migracion = aviso.contains("mismo documento") && aviso.contains(doc);
        sql(db, "UPDATE jugadores SET documento = 'OTRO-" + otro + "' WHERE numero = " + otro);
        script(db, "database/migraciones/003_documento_unico.sql");
        migracion &= contar(db, "SELECT COUNT(*) FROM pg_constraint WHERE conname = 'jugadores_documento_unico'"
                // Only in the test schema, not in public.
                + " AND connamespace = to_regnamespace(current_schema())") == 1;
        if (!(base && migracion)) {
            System.out.println("  base=" + base + " (" + error + ") migracion=" + migracion + " (" + aviso + ")");
        }
        return base && migracion;
    }

    /**
     * Any repository version can replace another: without a championship, cargar() is empty (not null nor an
     * exception); looking up a missing news item is empty, removing one of its comments is false and commenting
     * on it is an error.
     */
    private static boolean probarContratos(ConexionDB db) throws Exception {
        Path carpeta = Files.createTempDirectory("alphasport-contrato");
        List<alphasport.persistence.RepositorioCampeonato> campeonatos = List.of(new PostgresRepositorioCampeonato(db),
                new alphasport.persistence.ArchivoRepositorioCampeonato(carpeta));
        boolean vacios = true;
        for (var r : campeonatos) {
            vacios &= r.cargar().isEmpty() && !r.existe();
        }
        CampeonatoService s = liga(db, 4);
        var archivo = new alphasport.persistence.ArchivoRepositorioCampeonato(carpeta);
        archivo.guardar(s.getCampeonato());
        for (var r : List.of(new PostgresRepositorioCampeonato(db), archivo)) {
            vacios &= r.existe() && r.cargar().orElseThrow().getEquipos().size() == 4;
        }
        List<alphasport.persistence.RepositorioNoticias> noticias = List.of(new PostgresRepositorioNoticias(db),
                new alphasport.persistence.RepositorioNoticiasEnMemoria(), new alphasport.persistence.ArchivoRepositorioNoticias(carpeta));
        boolean iguales = true;
        for (var r : noticias) {
            iguales &= r.buscar(999).isEmpty() && !r.eliminarComentario(999, 1)
                    && falla(PersistenciaException.class, () -> r.insertarComentario(999, new alphasport.model.Comentario(0, "Ana", "Hola", "2026-11-22 10:00")));
        }
        if (!(vacios && iguales)) {
            System.out.println("  vacios=" + vacios + " iguales=" + iguales);
        }
        return vacios && iguales;
    }

    private static boolean probarNoticias(ConexionDB db) throws Exception {
        Path imagenes = Files.createTempDirectory("alphasport-imagenes");
        NoticiasService n = new NoticiasService(new PostgresRepositorioNoticias(db), new alphasport.persistence.ImagenesEnDisco(imagenes));
        Noticia propuesta = n.proponer("Propuesta de un hincha", "Texto de la propuesta del visitante.", "Ana", new NoticiasService.Imagen(new byte[]{1, 2, 3}, "png"));
        Noticia oficial = n.publicar(null, "Noticia oficial", "Texto oficial de la noticia.", null, false);
        // Another program.
        NoticiasService otra = new NoticiasService(new PostgresRepositorioNoticias(db), new alphasport.persistence.ImagenesEnDisco(imagenes));
        boolean filtro = otra.publicadas().size() == 1 && otra.pendientes().size() == 1 && otra.pendientes().get(0).getTitulo().equals(propuesta.getTitulo());
        boolean foto = otra.imagen(propuesta.getImagenRuta(), false) == null && otra.imagen(propuesta.getImagenRuta(), true).length == 3;
        otra.aprobar(propuesta.getId());
        boolean aprobada = n.publicadas().size() == 2 && n.pendientes().isEmpty() && n.imagen(propuesta.getImagenRuta(), false) != null;
        n.comentar(oficial.getId(), "Luis", "Buen partido");
        int comentario = otra.buscar(oficial.getId()).getComentarios().get(0).getId();
        boolean comentarios = otra.publicadas().stream().filter(x -> x.getId() == oficial.getId()).findFirst().orElseThrow().getComentarios().size() == 1
                && falla(ReglaNegocioException.class, () -> n.eliminarComentario(oficial.getId(), comentario + 99));
        n.publicar(oficial.getId(), "Título corregido", "Texto oficial corregido.", null, false);
        boolean editada = otra.buscar(oficial.getId()).getTitulo().equals("Título corregido") && otra.buscar(oficial.getId()).getComentarios().size() == 1;
        // Text with quotes or SQL is stored as is.
        n.comentar(oficial.getId(), "O'Neil", "'); DROP TABLE noticias; --");
        boolean segura = otra.buscar(oficial.getId()).getComentarios().get(1).getTexto().equals("'); DROP TABLE noticias; --");
        n.eliminar(oficial.getId());
        boolean cascada = contar(db, "SELECT COUNT(*) FROM comentarios") == 0 && falla(ReglaNegocioException.class, () -> otra.buscar(oficial.getId()));
        return filtro && foto && aprobada && comentarios && editada && segura && cascada;
    }

    private static boolean probarMigracion(ConexionDB db) throws Exception {
        Path carpeta = Files.createTempDirectory("alphasport-datos");
        CampeonatoService viejo = new CampeonatoService(new ArchivoRepositorioCampeonato(carpeta), new ArchivoRepositorioHistorial(carpeta));
        ConfiguracionTorneo cfg = new ConfiguracionTorneo();
        cfg.setSorteoAleatorio(false);
        viejo.crear("Liga vieja", TipoFormato.LIGA, cfg, false);
        viejo.equipos().cargarDatosPrueba(11, 4, true);
        viejo.avanzar();
        Partido p = viejo.getCampeonato().getPartidos().get(0);
        jugarCompleto(viejo, p);
        // The scorer is no longer in the squad.
        viejo.getCampeonato().buscarEquipo(p.getIdLocal()).getJugadores().remove(8);
        viejo.historial().archivarActual();
        NoticiasService noticias = new NoticiasService(new ArchivoRepositorioNoticias(carpeta), new alphasport.persistence.ImagenesEnDisco(carpeta.resolve("imagenes")));
        noticias.comentar(noticias.publicar(null, "Noticia vieja", "Texto de la noticia vieja.", null, false).getId(), "Ana", "Hola");
        MigradorArchivos.migrar(db, carpeta);
        CampeonatoService nuevo = servicio(db);
        boolean igual = foto(nuevo).equals(foto(viejo)) && nuevo.historial().listar().size() == 1;
        NoticiasService migradas = new NoticiasService(new PostgresRepositorioNoticias(db), new alphasport.persistence.ImagenesEnDisco(carpeta.resolve("imagenes")));
        igual &= migradas.publicadas().size() == 1 && migradas.publicadas().get(0).getComentarios().size() == 1;
        // Repeating it duplicates nothing.
        MigradorArchivos.migrar(db, carpeta);
        boolean unaVez = contar(db, "SELECT COUNT(*) FROM torneos") == 2 && contar(db, "SELECT COUNT(*) FROM noticias") == 1;
        return igual && unaVez;
    }
}
