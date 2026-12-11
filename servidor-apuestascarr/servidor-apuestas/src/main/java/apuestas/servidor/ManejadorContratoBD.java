package apuestas.servidor;

import apuestas.contrato.Respuesta;
import apuestas.contrato.ServicioApuestas;
import componentebd.ComponenteBD;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

public final class ManejadorContratoBD implements ServicioApuestas {
    private final ComponenteBD componenteBD;

    public ManejadorContratoBD(ComponenteBD componenteBD) {
        this.componenteBD = Objects.requireNonNull(componenteBD, "El componente de base de datos es obligatorio");
    }

    @Override
    public synchronized Respuesta listarApostadores() {
        return new Respuesta(true, "Apostadores listados.", componenteBD.consultaNombrada("listarApostadores"));
    }

    @Override
    public synchronized Respuesta listarEventos() {
        return new Respuesta(true, "Eventos listados.", componenteBD.consultaNombrada("listarEventos"));
    }

    @Override
    public synchronized Respuesta listarPendientes() {
        return new Respuesta(true, "Apuestas pendientes listadas.",
                componenteBD.consultaNombrada("listarApuestasPendientesDetalle"));
    }

    @Override
    public synchronized Respuesta listarApuestas() {
        return new Respuesta(true, "Apuestas listadas.", componenteBD.consultaNombrada("listarApuestas"));
    }

    @Override
    public synchronized Respuesta apuestaMasAlta() {
        return new Respuesta(true, "Apuesta más alta consultada.", componenteBD.consultaNombrada("apuestaMasAlta"));
    }

    @Override
    public synchronized Respuesta listarGanadores() {
        return new Respuesta(true, "Apuestas ganadoras listadas.",
                componenteBD.consultaNombrada("listarGanadores", "GANADA"));
    }

    @Override
    public synchronized Respuesta resolverApuestaAleatoria() {
        List<Map<String, Object>> pendientes = componenteBD.consultaNombrada("listarApuestasPendientes");
        if (pendientes.isEmpty()) {
            return new Respuesta(true, "No hay apuestas pendientes.", List.of());
        }

        Map<String, Object> apuesta = pendientes.get(ThreadLocalRandom.current().nextInt(pendientes.size()));
        int id = enteroRequerido(apuesta, "id");
        BigDecimal monto = decimalRequerido(apuesta, "monto");
        BigDecimal cuota = decimalRequerido(apuesta, "cuota");
        boolean ganada = ThreadLocalRandom.current().nextBoolean();
        String estado = ganada ? "GANADA" : "PERDIDA";
        BigDecimal ganancia = ganada
                ? monto.multiply(cuota).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        int filas = componenteBD.actualizacionNombrada("actualizarResultadoApuesta", estado, ganancia, id);
        if (filas != 1) {
            return new Respuesta(false, "No se pudo actualizar la apuesta #" + id + ".", List.of());
        }
        Map<String, Object> detalle = Map.of(
                "id", id,
                "monto", monto,
                "cuota", cuota,
                "estado", estado,
                "ganancia", ganancia);
        return new Respuesta(true, "Apuesta #" + id + " resuelta: " + estado, List.of(detalle));
    }

    @Override
    public synchronized Respuesta resumenPorApostador(Map<String, Object> parametros) {
        return new Respuesta(true, "Resumen por apostador consultado.",
                componenteBD.consultaNombrada("resumenPorApostador"));
    }

    @Override
    public synchronized Respuesta registrarApuesta(Map<String, Object> parametros) {
        Objects.requireNonNull(parametros, "Los parámetros de la apuesta son obligatorios");
        List<Map<String, Object>> resultadoId = componenteBD.consultaNombrada("siguienteIdApuesta");
        if (resultadoId.isEmpty() || !(resultadoId.get(0).get("id") instanceof Number numeroId)) {
            throw new IllegalStateException("No se pudo obtener el identificador de la nueva apuesta");
        }
        int id = new BigDecimal(numeroId.toString()).intValueExact();
        int filas = componenteBD.actualizacionNombrada(
                "registrarApuesta",
                id,
                enteroRequerido(parametros, "apostador_id"),
                enteroRequerido(parametros, "evento_id"),
                decimalRequerido(parametros, "monto"),
                decimalRequerido(parametros, "cuota"),
                "PENDIENTE",
                BigDecimal.ZERO);
        if (filas != 1) {
            return new Respuesta(false, "No se pudo registrar la apuesta.", List.of());
        }
        return new Respuesta(true, "Apuesta registrada.", List.of(Map.of("id", id)));
    }

    private static int enteroRequerido(Map<String, Object> parametros, String nombre) {
        Object valor = parametros.get(nombre);
        if (valor instanceof Number numero) {
            try {
                return new BigDecimal(numero.toString()).intValueExact();
            } catch (ArithmeticException | NumberFormatException error) {
                throw new IllegalArgumentException("El parámetro '" + nombre + "' debe ser un entero", error);
            }
        }
        if (valor instanceof String texto) {
            try {
                return Integer.parseInt(texto);
            } catch (NumberFormatException error) {
                throw new IllegalArgumentException("El parámetro '" + nombre + "' debe ser un entero", error);
            }
        }
        throw new IllegalArgumentException("Falta el parámetro entero '" + nombre + "'");
    }

    private static BigDecimal decimalRequerido(Map<String, Object> parametros, String nombre) {
        Object valor = parametros.get(nombre);
        if (valor instanceof Number || valor instanceof String) {
            try {
                return new BigDecimal(valor.toString());
            } catch (NumberFormatException error) {
                throw new IllegalArgumentException("El parámetro '" + nombre + "' debe ser numérico", error);
            }
        }
        throw new IllegalArgumentException("Falta el parámetro numérico '" + nombre + "'");
    }
}
