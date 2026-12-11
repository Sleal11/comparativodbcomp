package apuestas.cliente;

import apuestas.contrato.Respuesta;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

public final class SimuladorApuestas {
    private SimuladorApuestas() {
    }

    public static void main(String[] args) throws IOException {
        String host = args.length > 0 ? args[0].trim() : ClienteSocketApuestas.HOST_PREDETERMINADO;
        int puerto = args.length > 1
                ? leerPuerto(args[1])
                : ClienteSocketApuestas.PUERTO_PREDETERMINADO;
        if (args.length > 2) {
            throw new IllegalArgumentException("Uso: SimuladorApuestas [host] [puerto]");
        }

        ClienteSocketApuestas cliente = new ClienteSocketApuestas(host, puerto);
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
        try {
            cliente.conectar(host, puerto);
            List<Apostador> apostadores = cargarApostadores(cliente.listarApostadores());
            List<Evento> eventos = cargarEventos(cliente.listarEventos());
            if (apostadores.isEmpty() || eventos.isEmpty()) {
                throw new IllegalStateException("El servidor no tiene apostadores o eventos disponibles.");
            }

            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                scheduler.shutdownNow();
                cliente.close();
                System.out.println("Simulador detenido; socket cerrado.");
            }, "simulador-apuestas-shutdown"));

            scheduler.scheduleAtFixedRate(
                    proteger("registrar apuesta", () -> registrarApuesta(cliente, apostadores, eventos)),
                    5, 60, TimeUnit.SECONDS);
            scheduler.scheduleAtFixedRate(
                    proteger("resolver apuesta", () -> resolverApuesta(cliente)),
                    15, 25, TimeUnit.SECONDS);

            System.out.printf("Simulador conectado a %s:%d. Ctrl+C para detener.%n", host, puerto);
        } catch (IOException | RuntimeException error) {
            scheduler.shutdownNow();
            cliente.close();
            throw error;
        }
    }

    private static void registrarApuesta(
            ClienteSocketApuestas cliente,
            List<Apostador> apostadores,
            List<Evento> eventos) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Apostador apostador = apostadores.get(random.nextInt(apostadores.size()));
        Evento evento = eventos.get(random.nextInt(eventos.size()));
        BigDecimal monto = BigDecimal.valueOf(random.nextLong(2_000, 50_001), 2);
        BigDecimal cuota = BigDecimal.valueOf(random.nextInt(125, 451), 2);
        Map<String, Object> parametros = Map.of(
                "apostador_id", apostador.id(),
                "evento_id", evento.id(),
                "monto", monto,
                "cuota", cuota);

        System.out.printf("Enviando apuesta: %s a %s, monto %s, cuota %s%n",
                apostador.nombre(), evento.descripcion(), monto.toPlainString(), cuota.toPlainString());
        Respuesta respuesta = cliente.registrarApuesta(parametros);
        verificarRespuesta(respuesta, "No se pudo registrar la apuesta");
        System.out.println(respuesta.mensaje());
    }

    private static void resolverApuesta(ClienteSocketApuestas cliente) {
        Respuesta respuesta = cliente.resolverApuestaAleatoria();
        verificarRespuesta(respuesta, "No se pudo resolver una apuesta");
        System.out.println(respuesta.mensaje());
    }

    private static List<Apostador> cargarApostadores(Respuesta respuesta) {
        verificarRespuesta(respuesta, "No se pudieron cargar los apostadores");
        List<Apostador> apostadores = new ArrayList<>();
        for (Map<String, Object> fila : convertirFilas(respuesta.datos())) {
            apostadores.add(new Apostador(
                    enteroRequerido(fila, "id"),
                    textoRequerido(fila, "nombre")));
        }
        return List.copyOf(apostadores);
    }

    private static List<Evento> cargarEventos(Respuesta respuesta) {
        verificarRespuesta(respuesta, "No se pudieron cargar los eventos");
        List<Evento> eventos = new ArrayList<>();
        for (Map<String, Object> fila : convertirFilas(respuesta.datos())) {
            eventos.add(new Evento(
                    enteroRequerido(fila, "id"),
                    textoRequerido(fila, "descripcion")));
        }
        return List.copyOf(eventos);
    }

    private static List<Map<String, Object>> convertirFilas(List<?> datos) {
        List<Map<String, Object>> filas = new ArrayList<>();
        if (datos == null) {
            return filas;
        }
        for (Object dato : datos) {
            if (!(dato instanceof Map<?, ?> mapa)) {
                throw new IllegalStateException("El servidor devolvió un registro inválido.");
            }
            Map<String, Object> fila = new java.util.LinkedHashMap<>();
            mapa.forEach((clave, valor) -> {
                if (!(clave instanceof String nombre)) {
                    throw new IllegalStateException("El servidor devolvió una columna inválida.");
                }
                fila.put(nombre, valor);
            });
            filas.add(fila);
        }
        return filas;
    }

    private static int enteroRequerido(Map<String, Object> fila, String columna) {
        Object valor = fila.get(columna);
        if (!(valor instanceof Number numero)) {
            throw new IllegalStateException("El servidor devolvió un identificador inválido.");
        }
        try {
            return new BigDecimal(numero.toString()).intValueExact();
        } catch (ArithmeticException | NumberFormatException error) {
            throw new IllegalStateException("El servidor devolvió un identificador inválido.", error);
        }
    }

    private static String textoRequerido(Map<String, Object> fila, String columna) {
        Object valor = fila.get(columna);
        if (!(valor instanceof String texto) || texto.isBlank()) {
            throw new IllegalStateException("El servidor devolvió un valor inválido para '" + columna + "'.");
        }
        return texto;
    }

    private static void verificarRespuesta(Respuesta respuesta, String error) {
        if (respuesta == null || !respuesta.ok()) {
            throw new IllegalStateException(error + ": "
                    + (respuesta == null ? "respuesta vacía." : respuesta.mensaje()));
        }
    }

    private static Runnable proteger(String operacion, Runnable tarea) {
        return () -> {
            try {
                tarea.run();
            } catch (RuntimeException error) {
                System.err.println("Error al " + operacion + ": " + error.getMessage());
            }
        };
    }

    private static int leerPuerto(String texto) {
        try {
            return Integer.parseInt(texto);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("El puerto debe ser un número entero.", error);
        }
    }

    private record Apostador(int id, String nombre) {
    }

    private record Evento(int id, String descripcion) {
    }
}
