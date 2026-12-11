package apuestas.cliente;

import apuestas.contrato.AccionContrato;
import apuestas.contrato.EventoServidor;
import apuestas.contrato.MensajeProtocolo;
import apuestas.contrato.ProtocoloJson;
import apuestas.contrato.Respuesta;
import apuestas.contrato.ServicioApuestas;
import apuestas.contrato.Solicitud;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class ClienteSocketApuestas implements ServicioApuestas, AutoCloseable {
    public static final String HOST_PREDETERMINADO = "localhost";
    public static final int PUERTO_PREDETERMINADO = 5000;
    private static final Logger LOGGER = Logger.getLogger(ClienteSocketApuestas.class.getName());
    private static final int TIEMPO_CONEXION_MS = 5000;
    private static final int TIEMPO_RESPUESTA_SEGUNDOS = 30;

    private final Object cerrojoConexion = new Object();
    private final ConcurrentMap<String, CompletableFuture<Respuesta>> solicitudesPendientes =
            new ConcurrentHashMap<>();

    private volatile String host = HOST_PREDETERMINADO;
    private volatile int puerto = PUERTO_PREDETERMINADO;
    private volatile Socket socket;
    private volatile BufferedReader entrada;
    private volatile PrintWriter salida;
    private volatile Thread hiloLector;
    private volatile boolean conectado;
    private volatile Consumer<EventoServidor> listenerEventos = evento -> { };
    private volatile Consumer<Boolean> listenerConexion = estado -> { };

    public ClienteSocketApuestas() {
    }

    public ClienteSocketApuestas(String host, int puerto) {
        validarDestino(host, puerto);
        this.host = host.trim();
        this.puerto = puerto;
    }

    public void conectar(String host, int puerto) throws IOException {
        validarDestino(host, puerto);
        String hostValidado = host.trim();
        synchronized (cerrojoConexion) {
            if (conectado) {
                if (this.host.equals(hostValidado) && this.puerto == puerto) {
                    return;
                }
                throw new IllegalStateException("Desconecta antes de cambiar el destino del servidor");
            }

            Socket nuevoSocket = new Socket();
            try {
                nuevoSocket.connect(new InetSocketAddress(hostValidado, puerto), TIEMPO_CONEXION_MS);
                BufferedReader nuevaEntrada = new BufferedReader(
                        new InputStreamReader(nuevoSocket.getInputStream(), StandardCharsets.UTF_8));
                PrintWriter nuevaSalida = new PrintWriter(
                        new OutputStreamWriter(nuevoSocket.getOutputStream(), StandardCharsets.UTF_8), true);

                this.host = hostValidado;
                this.puerto = puerto;
                this.socket = nuevoSocket;
                this.entrada = nuevaEntrada;
                this.salida = nuevaSalida;
                this.conectado = true;
                notificarEstadoConexion(true);

                Thread lector = new Thread(() -> leerMensajes(nuevoSocket, nuevaEntrada),
                        "lector-apuestas-" + hostValidado + "-" + puerto);
                lector.setDaemon(true);
                hiloLector = lector;
                lector.start();
            } catch (IOException | RuntimeException error) {
                try {
                    nuevoSocket.close();
                } catch (IOException errorCierre) {
                    error.addSuppressed(errorCierre);
                }
                throw error;
            }
        }
    }

    public void desconectar() {
        Socket socketAnterior;
        boolean estabaConectado;
        synchronized (cerrojoConexion) {
            estabaConectado = conectado;
            conectado = false;
            socketAnterior = socket;
            socket = null;
            entrada = null;
            salida = null;
            hiloLector = null;
        }

        completarPendientesConError(new IllegalStateException("El cliente se desconectó"));
        cerrarSocket(socketAnterior);
        if (estabaConectado) {
            notificarEstadoConexion(false);
        }
    }

    public boolean estaConectado() {
        Socket actual = socket;
        return conectado && actual != null && actual.isConnected() && !actual.isClosed();
    }

    public void setListener(Consumer<EventoServidor> listener) {
        listenerEventos = listener == null ? evento -> { } : listener;
    }

    public void setConnectionListener(Consumer<Boolean> listener) {
        listenerConexion = listener == null ? estado -> { } : listener;
    }

    @Override
    public Respuesta listarApostadores() {
        return enviar(AccionContrato.LISTAR_APOSTADORES, Map.of());
    }

    @Override
    public Respuesta listarEventos() {
        return enviar(AccionContrato.LISTAR_EVENTOS, Map.of());
    }

    @Override
    public Respuesta listarPendientes() {
        return enviar(AccionContrato.LISTAR_PENDIENTES, Map.of());
    }

    @Override
    public Respuesta listarApuestas() {
        return enviar(AccionContrato.LISTAR_APUESTAS, Map.of());
    }

    @Override
    public Respuesta apuestaMasAlta() {
        return enviar(AccionContrato.APUESTA_MAS_ALTA, Map.of());
    }

    @Override
    public Respuesta listarGanadores() {
        return enviar(AccionContrato.LISTAR_GANADORES, Map.of());
    }

    @Override
    public Respuesta resolverApuestaAleatoria() {
        return enviar(AccionContrato.RESOLVER_APUESTA_ALEATORIA, Map.of());
    }

    @Override
    public Respuesta resumenPorApostador(Map<String, Object> parametros) {
        return enviar(AccionContrato.RESUMEN_POR_APOSTADOR, parametros == null ? Map.of() : parametros);
    }

    @Override
    public Respuesta registrarApuesta(Map<String, Object> parametros) {
        return enviar(AccionContrato.REGISTRAR_APUESTA,
                Map.copyOf(Objects.requireNonNull(parametros, "Los parámetros son obligatorios")));
    }

    @Override
    public void close() {
        desconectar();
    }

    private Respuesta enviar(AccionContrato accion, Map<String, Object> parametros) {
        Socket socketActual = socket;
        PrintWriter salidaActual = salida;
        if (!estaConectado() || socketActual == null || salidaActual == null) {
            throw new IllegalStateException("El cliente no está conectado");
        }

        String idSolicitud = UUID.randomUUID().toString();
        Solicitud solicitud = new Solicitud(accion, parametros, idSolicitud);
        CompletableFuture<Respuesta> futuro = new CompletableFuture<>();
        solicitudesPendientes.put(idSolicitud, futuro);
        try {
            synchronized (salidaActual) {
                if (!estaConectado() || socket != socketActual) {
                    throw new IOException("La conexión se cerró antes de enviar la solicitud");
                }
                salidaActual.println(ProtocoloJson.serializarSolicitud(solicitud));
                salidaActual.flush();
                if (salidaActual.checkError()) {
                    throw new IOException("No se pudo escribir en el socket");
                }
            }
            return futuro.get(TIEMPO_RESPUESTA_SEGUNDOS, TimeUnit.SECONDS);
        } catch (IOException error) {
            solicitudesPendientes.remove(idSolicitud, futuro);
            desconexionPorError(socketActual, error);
            throw new IllegalStateException("No se pudo enviar la solicitud: " + error.getMessage(), error);
        } catch (InterruptedException error) {
            solicitudesPendientes.remove(idSolicitud, futuro);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("La espera de respuesta fue interrumpida", error);
        } catch (TimeoutException error) {
            solicitudesPendientes.remove(idSolicitud, futuro);
            throw new IllegalStateException("Tiempo de espera agotado esperando la respuesta del servidor", error);
        } catch (ExecutionException error) {
            throw new IllegalStateException("Se perdió la conexión antes de recibir la respuesta", error.getCause());
        } finally {
            solicitudesPendientes.remove(idSolicitud, futuro);
        }
    }

    private void leerMensajes(Socket socketLector, BufferedReader entradaLector) {
        Throwable causaCierre = null;
        try {
            String linea;
            while ((linea = entradaLector.readLine()) != null) {
                try {
                    procesarMensaje(ProtocoloJson.deserializarMensaje(linea));
                } catch (RuntimeException error) {
                    LOGGER.log(Level.WARNING, "Se recibió una línea JSON inválida del servidor", error);
                }
            }
        } catch (IOException error) {
            causaCierre = error;
            LOGGER.log(Level.FINE, "Se cerró la conexión con el servidor", error);
        } finally {
            desconexionPorError(socketLector, causaCierre);
        }
    }

    private void procesarMensaje(MensajeProtocolo mensaje) {
        if (mensaje instanceof Respuesta respuesta) {
            String id = respuesta.idSolicitud();
            CompletableFuture<Respuesta> futuro = id == null ? null : solicitudesPendientes.remove(id);
            if (futuro == null) {
                LOGGER.fine("Se recibió una respuesta sin solicitud pendiente: " + id);
                return;
            }
            futuro.complete(respuesta);
        } else if (mensaje instanceof EventoServidor evento) {
            try {
                listenerEventos.accept(evento);
            } catch (RuntimeException error) {
                LOGGER.log(Level.WARNING, "El listener de eventos falló", error);
            }
        }
    }

    private void desconexionPorError(Socket socketLector, Throwable causa) {
        boolean eraConexionActual;
        synchronized (cerrojoConexion) {
            eraConexionActual = socket == socketLector;
            if (eraConexionActual) {
                conectado = false;
                socket = null;
                entrada = null;
                salida = null;
                hiloLector = null;
            }
        }
        if (!eraConexionActual) {
            return;
        }

        Throwable error = causa == null
                ? new IllegalStateException("El servidor cerró la conexión")
                : causa;
        completarPendientesConError(error);
        cerrarSocket(socketLector);
        notificarEstadoConexion(false);
    }

    private void completarPendientesConError(Throwable causa) {
        IllegalStateException error = new IllegalStateException(
                "Conexión no disponible: " + (causa.getMessage() == null ? "desconectada" : causa.getMessage()),
                causa);
        solicitudesPendientes.forEach((id, futuro) -> {
            if (solicitudesPendientes.remove(id, futuro)) {
                futuro.completeExceptionally(error);
            }
        });
    }

    private void notificarEstadoConexion(boolean estado) {
        try {
            listenerConexion.accept(estado);
        } catch (RuntimeException error) {
            LOGGER.log(Level.WARNING, "El listener de conexión falló", error);
        }
    }

    private static void validarDestino(String host, int puerto) {
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("El host es obligatorio");
        }
        if (puerto < 1 || puerto > 65535) {
            throw new IllegalArgumentException("El puerto debe estar entre 1 y 65535");
        }
    }

    private static void cerrarSocket(Socket socket) {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException error) {
                LOGGER.log(Level.FINE, "No se pudo cerrar el socket", error);
            }
        }
    }
}
