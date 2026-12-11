package componentebd;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Lee un YAML plano:
 *   nombre: SELECT * FROM tabla
 *   otra: |
 *     SELECT *
 *     FROM tabla
 * Soporta valores en una línea (con o sin comillas) y bloques "|" o ">".
 */
public class CargadorConsultasYaml implements CargadorConsultas {

    @Override
    public Map<String, String> analizar(String texto) {
        Map<String, String> resultado = new LinkedHashMap<>();
        String[] lineas = (texto == null ? "" : texto).split("\\R");

        for (int i = 0; i < lineas.length; i++) {
            String linea = lineas[i];
            if (linea.isBlank() || linea.trim().startsWith("#")) {
                continue;
            }
            int dosPuntos = linea.indexOf(':');
            if (dosPuntos <= 0) {
                throw new ExcepcionBD("YAML inválido, línea " + (i + 1) + ": " + linea);
            }
            String clave = linea.substring(0, dosPuntos).trim();
            String valor = linea.substring(dosPuntos + 1).trim();

            if (valor.equals("|") || valor.equals(">")) {
                char separador = valor.equals("|") ? '\n' : ' ';
                StringBuilder sb = new StringBuilder();
                while (i + 1 < lineas.length
                        && (lineas[i + 1].isBlank() || Character.isWhitespace(lineas[i + 1].charAt(0)))) {
                    i++;
                    String parte = lineas[i].trim();
                    if (!parte.isEmpty()) {
                        if (sb.length() > 0) {
                            sb.append(separador);
                        }
                        sb.append(parte);
                    }
                }
                valor = sb.toString();
            } else {
                valor = quitarComillas(valor);
            }
            resultado.put(clave, valor);
        }
        return resultado;
    }

    private static String quitarComillas(String valor) {
        if (valor.length() >= 2) {
            char primera = valor.charAt(0);
            char ultima = valor.charAt(valor.length() - 1);
            if ((primera == '"' || primera == '\'') && primera == ultima) {
                return valor.substring(1, valor.length() - 1);
            }
        }
        return valor;
    }
}
