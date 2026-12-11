package componentebd;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * Lógica común a cualquier base relacional (JDBC).
 * Las diferencias entre motores se resuelven en las subclases mediante polimorfismo.
 */
public abstract class ComponenteBDAbstracto implements ComponenteBD {

    private static final Object[] SIN_PARAMETROS = new Object[0];

    protected final ConfiguracionBD configuracion;
    private final Map<String, String> consultasNombradas = new HashMap<>();
    private Connection conexion;

    protected ComponenteBDAbstracto(ConfiguracionBD configuracion) {
        this.configuracion = Objects.requireNonNull(configuracion, "La configuración es obligatoria");
    }

    protected static ConfiguracionBD validarPuertoRed(ConfiguracionBD configuracion) {
        Objects.requireNonNull(configuracion, "La configuración es obligatoria");
        if (configuracion.puerto() <= 0) {
            throw new ExcepcionBD("El puerto debe ser mayor que cero para motores de red");
        }
        return configuracion;
    }

    // Puntos de variación (cada motor los implementa) 

    protected abstract String urlJdbc();

    protected abstract String tipoIdAutoincremental();

    protected abstract String catalogo();

    protected abstract String esquema();

    /** Traduce un tipo genérico del modelo YAML a SQL. Si no lo conoce, lo deja tal cual. */
    protected String mapearTipo(String tipoGenerico) {
        return switch (tipoGenerico) {
            case "ID" -> tipoIdAutoincremental();
            case "STRING", "CADENA" -> "VARCHAR(255)";
            case "TEXT", "TEXTO" -> "TEXT";
            case "INT", "ENTERO" -> "INTEGER";
            case "LONG", "LARGO" -> "BIGINT";
            case "DECIMAL" -> "DECIMAL(12,2)";
            case "BOOLEAN", "BOOLEANO" -> "BOOLEAN";
            case "DATE", "FECHA" -> "DATE";
            case "TIMESTAMP", "MARCA_TIEMPO" -> "TIMESTAMP";
            default -> tipoGenerico;
        };
    }

    // Conexión 

    @Override
    public void conectar() {
        if (estaConectado()) {
            return;
        }
        try {
            conexion = DriverManager.getConnection(urlJdbc(), configuracion.usuario(), configuracion.clave());
        } catch (SQLException e) {
            throw new ExcepcionBD("No se pudo conectar: " + e.getMessage(), e);
        }
    }

    @Override
    public void desconectar() {
        if (conexion == null) {
            return;
        }
        try {
            conexion.close();
        } catch (SQLException e) {
            throw new ExcepcionBD("Error al desconectar: " + e.getMessage(), e);
        } finally {
            conexion = null;
        }
    }

    @Override
    public boolean estaConectado() {
        try {
            return conexion != null && !conexion.isClosed();
        } catch (SQLException e) {
            return false;
        }
    }

    @Override
    public void close() {
        desconectar();
    }

    // Consultas nombradas 

    @Override
    public void cargarConsultas(String rutaArchivo) {
        CargadorConsultas cargador = FabricaCargadorConsultas.paraArchivo(rutaArchivo);
        try {
            consultasNombradas.putAll(cargador.analizar(Files.readString(Path.of(rutaArchivo))));
        } catch (IOException e) {
            throw new ExcepcionBD("No se pudo leer el archivo de consultas: " + rutaArchivo, e);
        }
    }

    @Override
    public List<Map<String, Object>> consultaNombrada(String nombre, Object... parametros) {
        return consultar(sqlDe(nombre), parametros);
    }

    @Override
    public int actualizacionNombrada(String nombre, Object... parametros) {
        return actualizar(sqlDe(nombre), parametros);
    }

    private String sqlDe(String nombre) {
        String sql = consultasNombradas.get(nombre);
        if (sql == null) {
            throw new ExcepcionBD("Consulta nombrada no encontrada: " + nombre);
        }
        return sql;
    }

    // Acceso a BD (privado: nadie fuera de la clase ejecuta SQL libre)

    private List<Map<String, Object>> consultar(String sql, Object[] parametros) {
        try (PreparedStatement sentencia = preparar(sql, parametros); ResultSet resultados = sentencia.executeQuery()) {
            ResultSetMetaData metadatos = resultados.getMetaData();
            int columnas = metadatos.getColumnCount();
            List<Map<String, Object>> filas = new ArrayList<>();
            while (resultados.next()) {
                Map<String, Object> fila = new LinkedHashMap<>();
                for (int i = 1; i <= columnas; i++) {
                    fila.put(metadatos.getColumnLabel(i), resultados.getObject(i));
                }
                filas.add(fila);
            }
            return filas;
        } catch (SQLException e) {
            throw new ExcepcionBD("Error en consulta: " + e.getMessage(), e);
        }
    }

    private int actualizar(String sql, Object[] parametros) {
        try (PreparedStatement sentencia = preparar(sql, parametros)) {
            return sentencia.executeUpdate();
        } catch (SQLException e) {
            throw new ExcepcionBD("Error en sentencia: " + e.getMessage(), e);
        }
    }

    private PreparedStatement preparar(String sql, Object[] parametros) throws SQLException {
        Object[] valores = parametros == null ? SIN_PARAMETROS : parametros;
        PreparedStatement sentencia = requerirConexion().prepareStatement(sql);
        try {
            for (int i = 0; i < valores.length; i++) {
                sentencia.setObject(i + 1, valores[i]);
            }
        } catch (SQLException e) {
            sentencia.close();
            throw e;
        }
        return sentencia;
    }

    private Connection requerirConexion() {
        if (!estaConectado()) {
            throw new ExcepcionBD("No hay conexión. Llame a conectar() primero.");
        }
        return conexion;
    }

    // ---------- Transacciones ----------

    @Override
    public void transaccion(Consumer<ComponenteBD> trabajo) {
        Connection c = requerirConexion();
        try {
            if (!c.getAutoCommit()) {
                trabajo.accept(this);
                return;
            }
            c.setAutoCommit(false);
            try {
                trabajo.accept(this);
                c.commit();
            } catch (Throwable fallo) {
                try {
                    c.rollback();
                } catch (SQLException errorRollback) {
                    fallo.addSuppressed(errorRollback);
                }
                throw fallo;
            } finally {
                try {
                    c.setAutoCommit(true);
                } catch (SQLException ignored) {
                }
            }
        } catch (SQLException e) {
            throw new ExcepcionBD("Error en la transacción: " + e.getMessage(), e);
        }
    }

    // ---------- Modelo de datos ----------

    @Override
    public void cargarModeloDatos(String rutaArchivo) {
        if (rutaArchivo == null || rutaArchivo.isBlank()) {
            throw new ExcepcionBD("La ruta del modelo de datos es obligatoria");
        }
        Path archivo = Path.of(rutaArchivo);
        String nombre = archivo.getFileName().toString().toLowerCase();

        List<String> sentencias;
        if (nombre.endsWith(".sql")) {
            sentencias = CargadorModeloDatos.desdeSql(archivo);
        } else if (nombre.endsWith(".yaml") || nombre.endsWith(".yml")) {
            sentencias = CargadorModeloDatos.desdeYaml(archivo, this::mapearTipo);
        } else {
            throw new ExcepcionBD("Formato de modelo no soportado (use .yaml, .yml o .sql): " + rutaArchivo);
        }
        for (String sentencia : sentencias) {
            actualizar(sentencia, SIN_PARAMETROS);
        }
    }

    // ---------- Metadatos ----------

    @Override
    public Map<String, List<String>> listarMetadatos() {
        Map<String, List<String>> resultado = new TreeMap<>();
        try {
            DatabaseMetaData metadatos = requerirConexion().getMetaData();

            List<String> tablas = new ArrayList<>();
            try (ResultSet rs = metadatos.getTables(catalogo(), esquema(), "%", new String[] {"TABLE"})) {
                while (rs.next()) {
                    tablas.add(rs.getString("TABLE_NAME"));
                }
            }

            String escape = metadatos.getSearchStringEscape();
            for (String tabla : tablas) {
                String patron = tabla.replace("_", escape + "_").replace("%", escape + "%");
                List<String> columnas = new ArrayList<>();
                try (ResultSet rs = metadatos.getColumns(catalogo(), esquema(), patron, "%")) {
                    while (rs.next()) {
                        columnas.add(rs.getString("COLUMN_NAME") + " " + rs.getString("TYPE_NAME"));
                    }
                }
                resultado.put(tabla, columnas);
            }
        } catch (SQLException e) {
            throw new ExcepcionBD("Error al leer metadatos: " + e.getMessage(), e);
        }
        return resultado;
    }

    @Override
    public List<Map<String, Object>> leerTabla(String nombreTabla, int limite) {
        if (nombreTabla == null || nombreTabla.isBlank()) {
            throw new ExcepcionBD("El nombre de la tabla es obligatorio");
        }
        if (limite <= 0) {
            throw new ExcepcionBD("El límite de filas debe ser mayor que cero");
        }
        if (!listarMetadatos().containsKey(nombreTabla)) {
            throw new ExcepcionBD("La tabla no existe en el catálogo/esquema actual: " + nombreTabla);
        }

        try {
            String comilla = requerirConexion().getMetaData().getIdentifierQuoteString();
            if (comilla == null || comilla.isBlank()) {
                throw new ExcepcionBD("El motor JDBC no permite delimitar identificadores de tabla");
            }
            String tablaSegura = comilla + nombreTabla.replace(comilla, comilla + comilla) + comilla;
            return consultar("SELECT * FROM " + tablaSegura + " LIMIT ?", new Object[] {limite});
        } catch (SQLException e) {
            throw new ExcepcionBD("Error al leer la tabla " + nombreTabla + ": " + e.getMessage(), e);
        }
    }
}
