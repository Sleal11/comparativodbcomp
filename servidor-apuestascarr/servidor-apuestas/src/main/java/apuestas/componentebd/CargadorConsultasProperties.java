package componentebd;

import java.io.IOException;
import java.io.StringReader;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/** Lee un archivo .properties: nombre=SELECT ... */
public class CargadorConsultasProperties implements CargadorConsultas {

    @Override
    public Map<String, String> analizar(String texto) {
        Properties propiedades = new Properties();
        try {
            propiedades.load(new StringReader(texto == null ? "" : texto));
        } catch (IOException | IllegalArgumentException e) {
            throw new ExcepcionBD("Archivo .properties inválido: " + e.getMessage(), e);
        }
        Map<String, String> resultado = new LinkedHashMap<>();
        for (String clave : propiedades.stringPropertyNames()) {
            resultado.put(clave, propiedades.getProperty(clave));
        }
        return resultado;
    }
}
