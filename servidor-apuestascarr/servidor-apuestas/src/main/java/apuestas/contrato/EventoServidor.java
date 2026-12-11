package apuestas.contrato;

import java.util.Map;

public record EventoServidor(String tipoEvento, String mensaje, Map<String, Object> datos)
        implements MensajeProtocolo {
}
