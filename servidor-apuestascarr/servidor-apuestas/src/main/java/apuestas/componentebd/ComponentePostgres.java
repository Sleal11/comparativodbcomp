package componentebd;

/** Implementación para PostgreSQL. Solo define lo propio de este motor. */
public class ComponentePostgres extends ComponenteBDAbstracto {

    public ComponentePostgres(ConfiguracionBD configuracion) {
        super(validarPuertoRed(configuracion));
    }

    @Override
    protected String urlJdbc() {
        return "jdbc:postgresql://" + configuracion.servidor() + ":" + configuracion.puerto() + "/" + configuracion.baseDatos();
    }

    @Override
    protected String tipoIdAutoincremental() {
        return "SERIAL PRIMARY KEY";
    }

    @Override
    protected String catalogo() {
        return null;
    }

    @Override
    protected String esquema() {
        return "public";
    }
}
