package componentebd;

/** Implementación para SQLite, que almacena la base de datos en un archivo local. */
public class ComponenteSQLite extends ComponenteBDAbstracto {

    public ComponenteSQLite(ConfiguracionBD configuracion) {
        super(configuracion);
    }

    @Override
    protected String urlJdbc() {
        return "jdbc:sqlite:" + configuracion.baseDatos();
    }

    @Override
    protected String tipoIdAutoincremental() {
        return "INTEGER PRIMARY KEY AUTOINCREMENT";
    }

    @Override
    protected String catalogo() {
        return null;
    }

    @Override
    protected String esquema() {
        return null;
    }
}
