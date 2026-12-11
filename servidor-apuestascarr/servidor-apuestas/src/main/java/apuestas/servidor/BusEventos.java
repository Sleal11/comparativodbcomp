package apuestas.servidor;

import apuestas.contrato.EventoServidor;
import apuestas.contrato.ProtocoloJson;

import java.io.PrintWriter;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.logging.Logger;

public final class BusEventos {
    private static final Logger LOGGER = Logger.getLogger(BusEventos.class.getName());

    private final ConcurrentMap<PrintWriter, Object> clientes = new ConcurrentHashMap<>();

    public void suscribir(PrintWriter salida) {
        clientes.putIfAbsent(Objects.requireNonNull(salida, "La salida del cliente es obligatoria"), new Object());
    }

    public void desuscribir(PrintWriter salida) {
        if (salida != null) {
            clientes.remove(salida);
        }
    }

    public boolean enviar(PrintWriter salida, String linea) {
        Object cerrojo = clientes.get(salida);
        return cerrojo != null && enviar(salida, cerrojo, linea);
    }

    public void broadcast(EventoServidor evento) {
        String linea = ProtocoloJson.serializarEvento(Objects.requireNonNull(evento, "El evento es obligatorio"));
        clientes.forEach((salida, cerrojo) -> enviar(salida, cerrojo, linea));
    }

    public int clientesConectados() {
        return clientes.size();
    }

    private boolean enviar(PrintWriter salida, Object cerrojo, String linea) {
        synchronized (cerrojo) {
            if (clientes.get(salida) != cerrojo) {
                return false;
            }
            salida.println(linea);
            salida.flush();
            if (!salida.checkError()) {
                return true;
            }
            clientes.remove(salida, cerrojo);
            LOGGER.fine("Se desuscribió una conexión con error de escritura.");
            return false;
        }
    }
}
