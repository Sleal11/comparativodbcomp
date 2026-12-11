package componentebd;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Lee un archivo TOML de consultas:
 *   nombre = "SELECT * FROM tabla"
 *   otra = """
 *     SELECT *
 *     FROM tabla
 *   """
 * Soporta cadenas básicas (" / """), literales (' / '''), comentarios (#) y secciones ([...]).
 */
public class CargadorConsultasToml implements CargadorConsultas {

    @Override
    public Map<String, String> analizar(String texto) {
        Cursor c = new Cursor(texto);
        Map<String, String> resultado = new LinkedHashMap<>();

        while (true) {
            c.saltarEspaciosYComentarios();
            if (c.finDeArchivo()) {
                return resultado;
            }
            if (c.mirar() == '[') {
                c.saltarEncabezadoSeccion();
                continue;
            }

            String clave = c.leerClave();
            c.saltarEspaciosEnLinea();
            c.esperar('=');
            c.saltarEspaciosEnLinea();
            String valor = c.leerValor(clave);
            c.saltarEspaciosEnLineaYComentario();

            if (!c.finDeArchivo()) {
                c.esperarSaltoLinea();
            }
            resultado.put(clave, valor);
        }
    }

    /** Lector con seguimiento de línea para reportar errores claros. */
    private static final class Cursor {
        private final String texto;
        private int posicion = 0;
        private int linea = 1;

        Cursor(String texto) {
            this.texto = texto == null ? "" : texto;
        }

        ExcepcionBD error(String mensaje) {
            return new ExcepcionBD("TOML inválido (línea " + linea + "): " + mensaje);
        }

        boolean finDeArchivo() {
            return posicion >= texto.length();
        }

        char mirar() {
            if (finDeArchivo()) {
                throw error("fin inesperado del archivo");
            }
            return texto.charAt(posicion);
        }

        boolean empiezaCon(String prefijo) {
            return texto.startsWith(prefijo, posicion);
        }

        char avanzar() {
            char ch = mirar();
            posicion++;
            if (ch == '\n') {
                linea++;
            }
            return ch;
        }

        void esperar(char esperado) {
            char ch = avanzar();
            if (ch != esperado) {
                throw error("se esperaba '" + esperado + "' y se encontró '" + ch + "'");
            }
        }

        void esperarSaltoLinea() {
            char ch = avanzar();
            if (ch == '\r') {
                if (!finDeArchivo() && mirar() == '\n') {
                    avanzar();
                }
                return;
            }
            if (ch != '\n') {
                throw error("se esperaba un salto de línea y se encontró '" + ch + "'");
            }
        }

        void saltarEspaciosEnLinea() {
            while (!finDeArchivo() && (mirar() == ' ' || mirar() == '\t')) {
                avanzar();
            }
        }

        void saltarEspaciosEnLineaYComentario() {
            saltarEspaciosEnLinea();
            if (!finDeArchivo() && mirar() == '#') {
                while (!finDeArchivo() && mirar() != '\n' && mirar() != '\r') {
                    avanzar();
                }
            }
        }

        void saltarEspaciosYComentarios() {
            while (!finDeArchivo()) {
                char ch = mirar();
                if (ch == ' ' || ch == '\t' || ch == '\r' || ch == '\n') {
                    avanzar();
                } else if (ch == '#') {
                    saltarEspaciosEnLineaYComentario();
                } else {
                    break;
                }
            }
        }

        void saltarEncabezadoSeccion() {
            avanzar();
            while (!finDeArchivo() && mirar() != ']' && mirar() != '\n' && mirar() != '\r') {
                avanzar();
            }
            if (finDeArchivo() || mirar() != ']') {
                throw error("encabezado de sección sin cerrar ']'");
            }
            avanzar();
            saltarEspaciosEnLineaYComentario();
            if (!finDeArchivo()) {
                esperarSaltoLinea();
            }
        }

        String leerClave() {
            char ch = mirar();
            if (ch == '"') {
                return leerCadenaBasica();
            }
            if (ch == '\'') {
                return leerCadenaLiteral();
            }
            StringBuilder sb = new StringBuilder();
            while (!finDeArchivo()) {
                char c = mirar();
                if (Character.isLetterOrDigit(c) || c == '_' || c == '-') {
                    sb.append(avanzar());
                } else {
                    break;
                }
            }
            if (sb.isEmpty()) {
                throw error("se esperaba el nombre de una consulta");
            }
            return sb.toString();
        }

        String leerValor(String clave) {
            if (empiezaCon("\"\"\"")) {
                return leerCadenaBasicaMultilinea();
            }
            if (empiezaCon("'''")) {
                return leerCadenaLiteralMultilinea();
            }
            if (mirar() == '"') {
                return leerCadenaBasica();
            }
            if (mirar() == '\'') {
                return leerCadenaLiteral();
            }
            throw error("el valor de '" + clave + "' debe ir entre comillas");
        }

        String leerCadenaBasica() {
            esperar('"');
            StringBuilder sb = new StringBuilder();
            while (true) {
                char ch = avanzar();
                if (ch == '"') {
                    return sb.toString();
                }
                if (ch == '\n' || ch == '\r') {
                    throw error("cadena sin cerrar antes del salto de línea");
                }
                if (ch == '\\') {
                    sb.append(leerEscape());
                } else {
                    sb.append(ch);
                }
            }
        }

        String leerCadenaBasicaMultilinea() {
            posicion += 3;
            recortarSaltoInmediato();
            StringBuilder sb = new StringBuilder();
            while (true) {
                if (finDeArchivo()) {
                    throw error("cadena multilínea \"\"\" sin cerrar");
                }
                if (empiezaCon("\"\"\"")) {
                    posicion += 3;
                    return sb.toString();
                }
                char ch = avanzar();
                if (ch == '\\') {
                    if (!finDeArchivo() && (mirar() == ' ' || mirar() == '\t' || mirar() == '\r' || mirar() == '\n')) {
                        saltarEspaciosYComentarios();
                    } else {
                        sb.append(leerEscape());
                    }
                } else {
                    sb.append(ch);
                }
            }
        }

        String leerCadenaLiteral() {
            esperar('\'');
            StringBuilder sb = new StringBuilder();
            while (true) {
                char ch = avanzar();
                if (ch == '\'') {
                    return sb.toString();
                }
                if (ch == '\n' || ch == '\r') {
                    throw error("cadena literal sin cerrar antes del salto de línea");
                }
                sb.append(ch);
            }
        }

        String leerCadenaLiteralMultilinea() {
            posicion += 3;
            recortarSaltoInmediato();
            StringBuilder sb = new StringBuilder();
            while (true) {
                if (finDeArchivo()) {
                    throw error("cadena multilínea ''' sin cerrar");
                }
                if (empiezaCon("'''")) {
                    posicion += 3;
                    return sb.toString();
                }
                sb.append(avanzar());
            }
        }

        private void recortarSaltoInmediato() {
            if (!finDeArchivo() && mirar() == '\r') {
                avanzar();
            }
            if (!finDeArchivo() && mirar() == '\n') {
                avanzar();
            }
        }

        private char leerEscape() {
            char escape = avanzar();
            return switch (escape) {
                case 'n' -> '\n';
                case 't' -> '\t';
                case 'r' -> '\r';
                case 'b' -> '\b';
                case 'f' -> '\f';
                case '"', '\\' -> escape;
                case 'u' -> leerUnicode(4);
                case 'U' -> leerUnicode(8);
                default -> throw error("escape no válido: \\" + escape);
            };
        }

        private char leerUnicode(int digitos) {
            if (posicion + digitos > texto.length()) {
                throw error("secuencia unicode incompleta");
            }
            try {
                int codigo = Integer.parseInt(texto.substring(posicion, posicion + digitos), 16);
                posicion += digitos;
                return (char) codigo;
            } catch (NumberFormatException e) {
                throw error("secuencia unicode inválida");
            }
        }
    }
}
