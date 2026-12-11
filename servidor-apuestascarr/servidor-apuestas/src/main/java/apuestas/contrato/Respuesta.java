package apuestas.contrato;

import java.util.List;

public record Respuesta(boolean ok, String mensaje, List<?> datos, String idSolicitud) implements MensajeProtocolo {
    public Respuesta(boolean ok, String mensaje, List<?> datos) {
        this(ok, mensaje, datos, null);
    }
}
