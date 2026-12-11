package componentebd;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Convierte un archivo de modelo (.sql o .yaml) en una lista de sentencias SQL. */
final class CargadorModeloDatos {

    private CargadorModeloDatos() {
    }

    /** Script SQL: sentencias separadas por ';'. Se ignoran las líneas que empiezan con "--". */
    static List<String> desdeSql(Path archivo) {
        StringBuilder sb = new StringBuilder();
        for (String linea : leerLineas(archivo)) {
            if (!linea.trim().startsWith("--")) {
                sb.append(linea).append('\n');
            }
        }
        List<String> sentencias = new ArrayList<>();
        for (String parte : sb.toString().split(";")) {
            if (!parte.isBlank()) {
                sentencias.add(parte.trim());
            }
        }
        return sentencias;
    }

    /**
     * YAML de tablas:
     *   tables:
     *     usuarios:
     *       id: ID
     *       nombre: STRING NOT NULL
     */
    static List<String> desdeYaml(Path archivo, Function<String, String> mapeadorTipos) {
        Map<String, List<String>> tablas = new LinkedHashMap<>();
        List<String> actual = null;

        for (String lineaCruda : leerLineas(archivo)) {
            if (lineaCruda.isBlank() || lineaCruda.trim().startsWith("#")) {
                continue;
            }
            boolean esRaiz = !Character.isWhitespace(lineaCruda.charAt(0));
            String texto = lineaCruda.trim();
            int dosPuntos = texto.indexOf(':');
            if (dosPuntos <= 0) {
                throw new ExcepcionBD("Modelo YAML inválido: " + lineaCruda);
            }
            if (esRaiz) {
                continue;
            }
            String clave = texto.substring(0, dosPuntos).trim();
            String valor = texto.substring(dosPuntos + 1).trim();

            if (valor.isEmpty()) {
                actual = new ArrayList<>();
                tablas.put(clave, actual);
            } else {
                if (actual == null) {
                    throw new ExcepcionBD("Columna fuera de una tabla en el modelo: " + lineaCruda);
                }
                String[] partes = valor.split("\\s+", 2);
                String tipo = mapeadorTipos.apply(partes[0].toUpperCase());
                actual.add(clave + " " + tipo + (partes.length > 1 ? " " + partes[1] : ""));
            }
        }

        List<String> sentencias = new ArrayList<>();
        for (Map.Entry<String, List<String>> tabla : tablas.entrySet()) {
            if (tabla.getValue().isEmpty()) {
                throw new ExcepcionBD("La tabla '" + tabla.getKey() + "' no tiene columnas");
            }
            sentencias.add("CREATE TABLE IF NOT EXISTS " + tabla.getKey()
                    + " (" + String.join(", ", tabla.getValue()) + ")");
        }
        return sentencias;
    }

    private static List<String> leerLineas(Path archivo) {
        try {
            return Files.readAllLines(archivo);
        } catch (IOException e) {
            throw new ExcepcionBD("No se pudo leer el modelo: " + archivo, e);
        }
    }
}
