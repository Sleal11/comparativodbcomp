package apuestas.contrato;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonParseException;

public final class ProtocoloJson {
    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    private ProtocoloJson() {
    }

    public static String serializarSolicitud(Solicitud solicitud) {
        return GSON.toJson(solicitud);
    }

    public static Solicitud deserializarSolicitud(String json) {
        return GSON.fromJson(json, Solicitud.class);
    }

    public static String serializarRespuesta(Respuesta respuesta) {
        return GSON.toJson(respuesta);
    }

    public static Respuesta deserializarRespuesta(String json) {
        return GSON.fromJson(json, Respuesta.class);
    }

    public static String serializarEvento(EventoServidor evento) {
        return GSON.toJson(evento);
    }

    public static EventoServidor deserializarEvento(String json) {
        return GSON.fromJson(json, EventoServidor.class);
    }

    public static MensajeProtocolo deserializarMensaje(String json) {
        JsonElement elemento = JsonParser.parseString(json);
        if (!elemento.isJsonObject()) {
            throw new JsonParseException("El mensaje JSON debe ser un objeto");
        }
        JsonObject objeto = elemento.getAsJsonObject();
        if (objeto.has("tipoEvento")) {
            return GSON.fromJson(objeto, EventoServidor.class);
        }
        if (objeto.has("idSolicitud")) {
            return GSON.fromJson(objeto, Respuesta.class);
        }
        throw new JsonParseException("El mensaje no contiene tipoEvento ni idSolicitud");
    }
}
