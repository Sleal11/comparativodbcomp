package componentebd;

/** Implementación para MySQL. Solo define lo propio de este motor. */
public class ComponenteMySQL extends ComponenteBDAbstracto {

    public ComponenteMySQL(ConfiguracionBD configuracion) {
        super(validarPuertoRed(configuracion));
    }

    @Override
    protected String urlJdbc() {
        return "jdbc:mysql://" + configuracion.servidor() + ":" + configuracion.puerto() + "/" + configuracion.baseDatos();
    }

    @Override
    protected String tipoIdAutoincremental() {
        return "INT AUTO_INCREMENT PRIMARY KEY";
    }

    @Override
    protected String catalogo() {
        return configuracion.baseDatos();
    }

    @Override
    protected String esquema() {
        return null;
    }
}
