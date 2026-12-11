package apuestas.servidor;

import componentebd.ComponenteBD;
import componentebd.ConfiguracionBD;
import componentebd.FabricaComponenteBD;
import componentebd.TipoBD;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class ServidorApuestas implements AutoCloseable {
    private static final Logger LOGGER = Logger.getLogger(ServidorApuestas.class.getName());
    private static final int PUERTO_SERVIDOR = 5000;
    private static final String ARCHIVO_MODELO = "config/modelo_apuestas.sql";
    private static final String ARCHIVO_CONSULTAS = "config/queries_apuestas.json";
    private static final List<String> TABLAS_REQUERIDAS = List.of("apostadores", "eventos", "apuestas");

    private final ComponenteBD componenteBD;
    private final ManejadorContratoBD manejadorContrato;
    private final BusEventos busEventos = new BusEventos();
    private final ExecutorService executor;
    private final Set<Socket> clientesActivos = ConcurrentHashMap.newKeySet();
    private volatile ServerSocket serverSocket;
    private volatile boolean ejecutando;

    public ServidorApuestas() {
        componenteBD = conectarBaseDatos();
        manejadorContrato = new ManejadorContratoBD(componenteBD);
        int hilos = Math.max(2, Math.min(16, Runtime.getRuntime().availableProcessors()));
        executor = Executors.newFixedThreadPool(hilos);
    }

    public void iniciar() throws IOException {
        ServerSocket servidor = new ServerSocket(PUERTO_SERVIDOR);
        serverSocket = servidor;
        ejecutando = true;
        LOGGER.info("Servidor de apuestas escuchando en el puerto " + PUERTO_SERVIDOR);
        try (servidor) {
            while (ejecutando) {
                try {
                    Socket cliente = servidor.accept();
                    clientesActivos.add(cliente);
                    try {
                        executor.execute(() -> atenderCliente(cliente));
                    } catch (RejectedExecutionException error) {
                        clientesActivos.remove(cliente);
                        try {
                            cliente.close();
                        } catch (IOException errorCierre) {
                            error.addSuppressed(errorCierre);
                        }
                        throw error;
                    }
                } catch (SocketException error) {
                    if (ejecutando) {
                        throw error;
                    }
                } catch (RejectedExecutionException error) {
                    LOGGER.log(Level.WARNING, "No se pudo asignar un hilo al cliente", error);
                }
            }
        } finally {
            ejecutando = false;
            serverSocket = null;
        }
    }

    @Override
    public void close() throws IOException {
        ejecutando = false;
        IOException errorCierre = null;
        ServerSocket servidor = serverSocket;
        if (servidor != null) {
            try {
                servidor.close();
            } catch (IOException error) {
                errorCierre = error;
            }
        }
        for (Socket cliente : clientesActivos) {
            try {
                cliente.close();
            } catch (IOException error) {
                if (errorCierre == null) {
                    errorCierre = error;
                } else {
                    errorCierre.addSuppressed(error);
                }
            }
        }
        executor.shutdownNow();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                LOGGER.warning("Algunos hilos de cliente no terminaron dentro del tiempo de espera.");
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            IOException interrumpido = new IOException("Interrumpido al cerrar los hilos del servidor", error);
            if (errorCierre == null) {
                errorCierre = interrumpido;
            } else {
                errorCierre.addSuppressed(interrumpido);
            }
        }
        try {
            componenteBD.close();
        } catch (RuntimeException error) {
            if (errorCierre != null) {
                error.addSuppressed(errorCierre);
            }
            throw error;
        }
        if (errorCierre != null) {
            throw errorCierre;
        }
    }

    public static void main(String[] args) throws IOException {
        try (ServidorApuestas servidor = new ServidorApuestas()) {
            servidor.iniciar();
        }
    }

    private void atenderCliente(Socket cliente) {
        try {
            new ManejadorCliente(cliente, manejadorContrato, busEventos).run();
        } finally {
            clientesActivos.remove(cliente);
        }
    }

    private static ComponenteBD conectarBaseDatos() {
        Map<String, String> entorno = System.getenv();
        TipoBD tipo = TipoBD.desde(entorno.getOrDefault("APUESTAS_BD_TIPO", "sqlite"));
        String baseDatos = entorno.get("APUESTAS_BD_NOMBRE");
        if (baseDatos == null || baseDatos.isBlank()) {
            if (tipo == TipoBD.SQLITE) {
                baseDatos = "apuestas.db";
            } else {
                throw new IllegalArgumentException("Defina APUESTAS_BD_NOMBRE para el motor " + tipo);
            }
        }

        ConfiguracionBD configuracion = new ConfiguracionBD(
                entorno.getOrDefault("APUESTAS_BD_SERVIDOR", "localhost"),
                leerPuerto(entorno.get("APUESTAS_BD_PUERTO"), tipo.puertoPorDefecto()),
                baseDatos,
                entorno.getOrDefault("APUESTAS_BD_USUARIO", ""),
                entorno.getOrDefault("APUESTAS_BD_CLAVE", ""));
        ComponenteBD componente = FabricaComponenteBD.crear(tipo, configuracion);
        try {
            componente.conectar();
            componente.cargarConsultas(ARCHIVO_CONSULTAS);
            Map<String, List<String>> tablas = componente.listarMetadatos();
            if (tablas.isEmpty()) {
                componente.transaccion(bd -> bd.cargarModeloDatos(ARCHIVO_MODELO));
            } else if (!tablas.keySet().containsAll(TABLAS_REQUERIDAS)) {
                throw new IllegalStateException(
                        "La base de datos no contiene todas las tablas requeridas: " + TABLAS_REQUERIDAS);
            }
            LOGGER.info("Conexión a la base de datos " + tipo + " establecida.");
            return componente;
        } catch (RuntimeException error) {
            try {
                componente.close();
            } catch (RuntimeException errorCierre) {
                error.addSuppressed(errorCierre);
            }
            throw error;
        }
    }

    private static int leerPuerto(String texto, int predeterminado) {
        if (texto == null || texto.isBlank()) {
            return predeterminado;
        }
        try {
            return Integer.parseInt(texto);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("APUESTAS_BD_PUERTO debe ser un número entero", error);
        }
    }
}
