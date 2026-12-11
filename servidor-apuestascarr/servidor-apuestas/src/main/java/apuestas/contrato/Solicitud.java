package apuestas.contrato;

import java.util.Map;

public record Solicitud(AccionContrato accion, Map<String, Object> parametros, String idSolicitud) {
    public Solicitud(AccionContrato accion, Map<String, Object> parametros) {
        this(accion, parametros, null);
    }
}
