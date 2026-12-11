package componentebd;

/** Único lugar donde se conoce qué clase concreta corresponde a cada motor. */
public final class FabricaComponenteBD {

    private FabricaComponenteBD() {
    }

    public static ComponenteBD crear(TipoBD tipo, ConfiguracionBD configuracion) {
        return switch (tipo) {
            case POSTGRES -> new ComponentePostgres(configuracion);
            case MYSQL -> new ComponenteMySQL(configuracion);
            case SQLITE -> new ComponenteSQLite(configuracion);
        };
    }
}
