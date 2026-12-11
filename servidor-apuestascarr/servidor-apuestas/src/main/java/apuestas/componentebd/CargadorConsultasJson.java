package componentebd;

import java.util.LinkedHashMap;
import java.util.Map;

/** Lee un JSON plano: { "nombre": "SELECT ..." } (solo valores de texto). */
public class CargadorConsultasJson implements CargadorConsultas {

    @Override
    public Map<String, String> analizar(String texto) {
        Cursor c = new Cursor(texto);
        Map<String, String> resultado = new LinkedHashMap<>();

        c.saltarEspacios();
        c.esperar('{');
        c.saltarEspacios();
        if (c.mirar() == '}') {
            return resultado;
        }
        while (true) {
            c.saltarEspacios();
            String clave = c.leerCadena();
            c.saltarEspacios();
            c.esperar(':');
            c.saltarEspacios();
            resultado.put(clave, c.leerCadena());
            c.saltarEspacios();
            char siguiente = c.avanzar();
            if (siguiente == '}') {
                return resultado;
            }
            if (siguiente != ',') {
                throw c.error("se esperaba ',' o '}'");
            }
        }
    }

    /** Lector de caracteres con posición para reportar errores claros. */
    private static final class Cursor {
        private final String texto;
        private int posicion = 0;

        Cursor(String texto) {
            this.texto = texto == null ? "" : texto;
        }

        ExcepcionBD error(String mensaje) {
            return new ExcepcionBD("JSON inválido (posición " + posicion + "): " + mensaje);
        }

        char mirar() {
            if (posicion >= texto.length()) {
                throw error("fin inesperado del archivo");
            }
            return texto.charAt(posicion);
        }

        char avanzar() {
            char ch = mirar();
            posicion++;
            return ch;
        }

        void esperar(char esperado) {
            char ch = avanzar();
            if (ch != esperado) {
                throw error("se esperaba '" + esperado + "' y se encontró '" + ch + "'");
            }
        }

        void saltarEspacios() {
            while (posicion < texto.length() && Character.isWhitespace(texto.charAt(posicion))) {
                posicion++;
            }
        }

        String leerCadena() {
            esperar('"');
            StringBuilder sb = new StringBuilder();
            while (true) {
                char ch = avanzar();
                if (ch == '"') {
                    return sb.toString();
                }
                if (ch != '\\') {
                    sb.append(ch);
                    continue;
                }
                char escape = avanzar();
                switch (escape) {
                    case 'n' -> sb.append('\n');
                    case 't' -> sb.append('\t');
                    case 'r' -> sb.append('\r');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case '"', '\\', '/' -> sb.append(escape);
                    case 'u' -> {
                        if (posicion + 4 > texto.length()) {
                            throw error("secuencia \\u incompleta");
                        }
                        try {
                            sb.append((char) Integer.parseInt(texto.substring(posicion, posicion + 4), 16));
                        } catch (NumberFormatException e) {
                            throw error("secuencia \\u inválida");
                        }
                        posicion += 4;
                    }
                    default -> throw error("escape no válido: \\" + escape);
                }
            }
        }
    }
}
