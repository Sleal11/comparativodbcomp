package componentebd;

/** Datos de conexión inmutables, independientes de cualquier motor de BD. */
public record ConfiguracionBD(String servidor, int puerto, String baseDatos, String usuario, String clave) {

    public ConfiguracionBD {
        if (servidor == null || servidor.isBlank()) {
            throw new ExcepcionBD("El servidor es obligatorio");
        }
        if (baseDatos == null || baseDatos.isBlank()) {
            throw new ExcepcionBD("La base de datos es obligatoria");
        }
        if (puerto < 0) {
            throw new ExcepcionBD("Puerto inválido: " + puerto);
        }
    }
}
