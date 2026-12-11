package componentebd;

/** Motores relacionales soportados y su puerto por defecto. */
public enum TipoBD {
    POSTGRES(5432),
    MYSQL(3306),
    SQLITE(0);

    private final int puertoPorDefecto;

    TipoBD(int puertoPorDefecto) {
        this.puertoPorDefecto = puertoPorDefecto;
    }

    public int puertoPorDefecto() {
        return puertoPorDefecto;
    }

    public static TipoBD desde(String texto) {
        String valor = texto == null ? "" : texto.trim().toLowerCase();
        return switch (valor) {
            case "postgres", "postgresql" -> POSTGRES;
            case "mysql" -> MYSQL;
            case "sqlite" -> SQLITE;
            default -> throw new ExcepcionBD("Motor no soportado: " + texto);
        };
    }
}
