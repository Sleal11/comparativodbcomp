package componentebd;

/** Elige el lector de consultas según la extensión del archivo. */
public final class FabricaCargadorConsultas {

    private FabricaCargadorConsultas() {
    }

    public static CargadorConsultas paraArchivo(String rutaArchivo) {
        if (rutaArchivo == null || rutaArchivo.isBlank()) {
            throw new ExcepcionBD("La ruta del archivo de consultas es obligatoria");
        }
        String nombre = rutaArchivo.toLowerCase();
        if (nombre.endsWith(".json")) {
            return new CargadorConsultasJson();
        }
        if (nombre.endsWith(".yml") || nombre.endsWith(".yaml")) {
            return new CargadorConsultasYaml();
        }
        if (nombre.endsWith(".toml")) {
            return new CargadorConsultasToml();
        }
        if (nombre.endsWith(".properties")) {
            return new CargadorConsultasProperties();
        }
        throw new ExcepcionBD("Formato de consultas no soportado (use .json, .yml, .toml o .properties): " + rutaArchivo);
    }
}
