package componentebd;

/** Excepción única del componente (no comprobada, para mantener el código simple). */
public class ExcepcionBD extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ExcepcionBD(String mensaje) {
        super(mensaje);
    }

    public ExcepcionBD(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
