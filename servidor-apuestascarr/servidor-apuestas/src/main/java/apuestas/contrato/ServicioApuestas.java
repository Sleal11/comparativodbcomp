package apuestas.contrato;

import java.util.Map;

public interface ServicioApuestas {
    Respuesta listarApostadores();

    Respuesta listarEventos();

    Respuesta listarPendientes();

    Respuesta listarApuestas();

    Respuesta apuestaMasAlta();

    Respuesta listarGanadores();

    Respuesta resolverApuestaAleatoria();

    Respuesta resumenPorApostador(Map<String, Object> parametros);

    Respuesta registrarApuesta(Map<String, Object> parametros);
}
