package apuestas.servidor;

import apuestas.contrato.AccionContrato;
import apuestas.contrato.EventoServidor;
import apuestas.contrato.ProtocoloJson;
import apuestas.contrato.Respuesta;
import apuestas.contrato.Solicitud;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class ManejadorCliente implements Runnable {
    private static final Logger LOGGER = Logger.getLogger(ManejadorCliente.class.getName());

    private final Socket socket;
    private final ManejadorContratoBD manejadorContrato;
    private final BusEventos busEventos;

    public ManejadorCliente(Socket socket, ManejadorContratoBD manejadorContrato, BusEventos busEventos) {
        this.socket = Objects.requireNonNull(socket, "El socket del cliente es obligatorio");
        this.manejadorContrato = Objects.requireNonNull(manejadorContrato, "El manejador del contrato es obligatorio");
        this.busEventos = Objects.requireNonNull(busEventos, "El bus de eventos es obligatorio");
    }

    @Override
    public void run() {
        try (Socket cliente = socket;
             BufferedReader entrada = new BufferedReader(
                     new InputStreamReader(cliente.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter salida = new PrintWriter(
                     new OutputStreamWriter(cliente.getOutputStream(), StandardCharsets.UTF_8), true)) {
            busEventos.suscribir(salida);
            try {
                String linea;
                while ((linea = entrada.readLine()) != null) {
                    if (!procesarSolicitud(linea, salida)) {
                        return;
                    }
                }
            } finally {
                busEventos.desuscribir(salida);
            }
        } catch (IOException error) {
            LOGGER.log(Level.FINE, "Conexión de cliente cerrada con error", error);
        }
    }

    private boolean procesarSolicitud(String linea, PrintWriter salida) {
        Solicitud solicitud = null;
        Respuesta respuesta;
        try {
            solicitud = ProtocoloJson.deserializarSolicitud(linea);
            respuesta = despachar(solicitud);
        } catch (Exception error) {
            LOGGER.log(Level.WARNING, "No se pudo procesar una solicitud del cliente", error);
            respuesta = new Respuesta(false, mensajeError(error), List.of());
        }

        respuesta = new Respuesta(respuesta.ok(), respuesta.mensaje(), respuesta.datos(),
                solicitud == null ? null : solicitud.idSolicitud());
        if (!busEventos.enviar(salida, ProtocoloJson.serializarRespuesta(respuesta))) {
            return false;
        }

        if (respuesta.ok() && solicitud != null
                && solicitud.accion() == AccionContrato.REGISTRAR_APUESTA) {
            try {
                busEventos.broadcast(crearEventoNuevaApuesta(solicitud, respuesta));
            } catch (RuntimeException error) {
                LOGGER.log(Level.WARNING, "No se pudo emitir el evento de nueva apuesta", error);
            }
        } else if (respuesta.ok() && solicitud != null
                && solicitud.accion() == AccionContrato.RESOLVER_APUESTA_ALEATORIA
                && respuesta.datos() != null && !respuesta.datos().isEmpty()) {
            try {
                busEventos.broadcast(new EventoServidor(
                        "RESULTADO_APUESTA", respuesta.mensaje(), datosResultadoApuesta(respuesta)));
            } catch (RuntimeException error) {
                LOGGER.log(Level.WARNING, "No se pudo emitir el evento de resultado de apuesta", error);
            }
        }
        return true;
    }

    private Respuesta despachar(Solicitud solicitud) {
        if (solicitud == null || solicitud.accion() == null) {
            throw new IllegalArgumentException("La solicitud y su acción son obligatorias");
        }
        Map<String, Object> parametros = solicitud.parametros() == null ? Map.of() : solicitud.parametros();
        return switch (solicitud.accion()) {
            case LISTAR_APOSTADORES -> manejadorContrato.listarApostadores();
            case LISTAR_EVENTOS -> manejadorContrato.listarEventos();
            case LISTAR_PENDIENTES -> manejadorContrato.listarPendientes();
            case LISTAR_APUESTAS -> manejadorContrato.listarApuestas();
            case APUESTA_MAS_ALTA -> manejadorContrato.apuestaMasAlta();
            case LISTAR_GANADORES -> manejadorContrato.listarGanadores();
            case RESOLVER_APUESTA_ALEATORIA -> manejadorContrato.resolverApuestaAleatoria();
            case RESUMEN_POR_APOSTADOR -> manejadorContrato.resumenPorApostador(parametros);
            case REGISTRAR_APUESTA -> manejadorContrato.registrarApuesta(parametros);
        };
    }

    private static EventoServidor crearEventoNuevaApuesta(Solicitud solicitud, Respuesta respuesta) {
        Map<String, Object> datos = new LinkedHashMap<>();
        if (respuesta.datos() != null && !respuesta.datos().isEmpty()
                && respuesta.datos().get(0) instanceof Map<?, ?> fila) {
            fila.forEach((clave, valor) -> {
                if (clave instanceof String nombre) {
                    datos.put(nombre, valor);
                }
            });
        }
        if (solicitud.parametros() != null) {
            datos.putAll(solicitud.parametros());
        }
        datos.put("estado", "PENDIENTE");
        return new EventoServidor("NUEVA_APUESTA", "Se registró una apuesta nueva.", datos);
    }

    private static Map<String, Object> datosResultadoApuesta(Respuesta respuesta) {
        Map<String, Object> datos = new LinkedHashMap<>();
        if (respuesta.datos().get(0) instanceof Map<?, ?> fila) {
            fila.forEach((clave, valor) -> {
                if (clave instanceof String nombre) {
                    datos.put(nombre, valor);
                }
            });
        }
        return datos;
    }

    private static String mensajeError(Exception error) {
        String mensaje = error.getMessage();
        return mensaje == null || mensaje.isBlank() ? error.getClass().getSimpleName() : mensaje;
    }
}
