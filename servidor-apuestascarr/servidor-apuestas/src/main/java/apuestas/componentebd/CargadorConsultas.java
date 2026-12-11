package componentebd;

import java.util.Map;

/** Convierte el texto de un archivo de consultas en un mapa nombre -> SQL. */
public interface CargadorConsultas {

    Map<String, String> analizar(String texto);
}
