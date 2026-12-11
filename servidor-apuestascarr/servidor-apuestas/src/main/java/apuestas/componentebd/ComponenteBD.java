package componentebd;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Contrato del componente de base de datos.
 * Quien lo use solo conoce esta interfaz, nunca una implementación concreta del motor.
 */
public interface ComponenteBD extends AutoCloseable {

    void conectar();

    void desconectar();

    boolean estaConectado();

    /** Carga consultas nombradas desde un archivo .json, .yml/.yaml, .toml o .properties. */
    void cargarConsultas(String rutaArchivo);

    /** Ejecuta una consulta nombrada de lectura (SELECT). */
    List<Map<String, Object>> consultaNombrada(String nombre, Object... parametros);

    /** Ejecuta una consulta nombrada de escritura (INSERT/UPDATE/DELETE). Devuelve filas afectadas. */
    int actualizacionNombrada(String nombre, Object... parametros);

    /** Ejecuta el bloque dentro de una transacción: commit si sale bien, rollback si falla. */
    void transaccion(Consumer<ComponenteBD> trabajo);

    /** Crea el modelo de datos desde un archivo .yaml/.yml (tablas) o .sql (script). */
    void cargarModeloDatos(String rutaArchivo);

    /** Devuelve tabla -> lista de columnas ("nombre TIPO"). */
    Map<String, List<String>> listarMetadatos();

    /** Lee hasta limite filas de una tabla existente en el catálogo/esquema actual. */
    List<Map<String, Object>> leerTabla(String nombreTabla, int limite);

    /** Igual que desconectar(), permite usar try-with-resources. */
    @Override
    void close();
}
