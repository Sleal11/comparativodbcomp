package apuestas.cliente;

import java.math.BigDecimal;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;

import apuestas.contrato.EventoServidor;
import apuestas.contrato.Respuesta;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.StringConverter;

public class AppClienteFX extends Application {
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "cliente-socket-apuestas");
        thread.setDaemon(true);
        return thread;
    });
    private final ClienteSocketApuestas clienteSocket = new ClienteSocketApuestas();
    private final List<Button> botonesOperacion = new ArrayList<>();
    private final TableView<Map<String, Object>> tabla = new TableView<>();
    private final TextField hostField = new TextField(ClienteSocketApuestas.HOST_PREDETERMINADO);
    private final TextField puertoField = new TextField(Integer.toString(ClienteSocketApuestas.PUERTO_PREDETERMINADO));
    private final ComboBox<OpcionSeleccion> apostadorCombo = new ComboBox<>();
    private final ComboBox<OpcionSeleccion> eventoCombo = new ComboBox<>();
    private final TextField montoField = new TextField();
    private final TextField cuotaField = new TextField();
    private final Label mensajeEstado = new Label("Sin conexión");
    private final Label cantidadRegistros = new Label("0 registros");

    private Button botonConexion;
    private Function<ClienteSocketApuestas, Respuesta> ultimaConsultaVisible;
    private int tareasPendientes;
    private boolean conectando;

    @Override
    public void start(Stage stage) {
        BorderPane raiz = new BorderPane();
        raiz.getStyleClass().add("app-root");
        raiz.setTop(crearCabecera());
        raiz.setLeft(crearPanelAcciones());
        raiz.setCenter(crearPanelResultados());
        raiz.setBottom(crearBarraEstado());

        URL hojaEstilos = getClass().getResource("/apuestas/cliente/cliente.css");
        if (hojaEstilos == null) {
            throw new IllegalStateException("No se encontró la hoja de estilos del cliente");
        }
        Scene escena = new Scene(raiz, 1220, 780);
        escena.getStylesheets().add(hojaEstilos.toExternalForm());

        clienteSocket.setListener(this::recibirEvento);
        clienteSocket.setConnectionListener(
                conectado -> Platform.runLater(() -> actualizarEstadoConexion(conectado)));
        actualizarControlesConexion();

        stage.setTitle("Apuestas | Panel de cliente");
        stage.setMinWidth(980);
        stage.setMinHeight(680);
        stage.setScene(escena);
        stage.show();
    }

    @Override
    public void stop() {
        clienteSocket.desconectar();
        executor.shutdownNow();
    }

    public static void main(String[] args) {
        launch(args);
    }

    private VBox crearCabecera() {
        Label titulo = new Label("APUESTAS");
        titulo.getStyleClass().add("brand-title");
        Label subtitulo = new Label("Panel de consulta y gestión");
        subtitulo.getStyleClass().add("brand-subtitle");
        VBox marca = new VBox(3, titulo, subtitulo);

        Label hostLabel = new Label("HOST");
        hostLabel.getStyleClass().add("field-label");
        hostField.setPromptText("localhost");
        hostField.getStyleClass().add("connection-field");
        hostField.setPrefColumnCount(14);

        Label puertoLabel = new Label("PUERTO");
        puertoLabel.getStyleClass().add("field-label");
        puertoField.getStyleClass().add("connection-field");
        puertoField.setPrefColumnCount(6);

        VBox hostBox = new VBox(5, hostLabel, hostField);
        VBox puertoBox = new VBox(5, puertoLabel, puertoField);
        botonConexion = new Button("Conectar");
        botonConexion.getStyleClass().add("primary-button");
        botonConexion.setOnAction(event -> alternarConexion());

        HBox configuracion = new HBox(12, hostBox, puertoBox, botonConexion);
        configuracion.setAlignment(Pos.BOTTOM_LEFT);
        configuracion.getStyleClass().add("connection-panel");

        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox fila = new HBox(20, marca, espacio, configuracion);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.getStyleClass().add("header-row");

        VBox cabecera = new VBox(fila);
        cabecera.getStyleClass().add("app-header");
        return cabecera;
    }

    private VBox crearPanelAcciones() {
        Label encabezado = new Label("OPERACIONES");
        encabezado.getStyleClass().add("section-heading");

        Button listar = crearBoton("Todas las apuestas", "action-button",
                () -> ejecutar("Consultando apuestas...", ClienteSocketApuestas::listarApuestas, false, true));
        Button alta = crearBoton("Apuesta más alta", "action-button",
                () -> ejecutar("Consultando apuesta más alta...", ClienteSocketApuestas::apuestaMasAlta, false, true));
        Button ganadores = crearBoton("Ganadores", "action-button",
                () -> ejecutar("Consultando ganadores...", ClienteSocketApuestas::listarGanadores, false, true));
        Button resumen = crearBoton("Resumen por apostador", "action-button",
                () -> ejecutar("Consultando resumen...",
                        cliente -> cliente.resumenPorApostador(Map.of()), false, true));
        Button pendientes = crearBoton("Apuestas pendientes", "action-button",
                () -> ejecutar("Consultando apuestas pendientes...",
                        ClienteSocketApuestas::listarPendientes, false, true));

        Label formularioTitulo = new Label("Registrar nueva apuesta");
        formularioTitulo.getStyleClass().add("form-heading");

        GridPane formulario = new GridPane();
        formulario.setHgap(10);
        formulario.setVgap(10);
        formulario.add(campo("Apostador", apostadorCombo, "Selecciona un apostador"), 0, 0);
        formulario.add(campo("Evento", eventoCombo, "Selecciona un evento"), 1, 0);
        formulario.add(campo("Monto", montoField, "0.00"), 0, 1);
        formulario.add(campo("Cuota", cuotaField, "1.50"), 1, 1);
        formulario.getStyleClass().add("bet-form");
        GridPane.setHgrow(formulario.getChildren().get(0), Priority.ALWAYS);
        GridPane.setHgrow(formulario.getChildren().get(1), Priority.ALWAYS);

        Button registrar = crearBoton("Registrar apuesta", "primary-button", this::registrarApuesta);
        registrar.setMaxWidth(Double.MAX_VALUE);

        VBox panel = new VBox(12,
                encabezado,
                listar,
                alta,
                ganadores,
                resumen,
                pendientes,
                formularioTitulo,
                formulario,
                registrar);
        panel.setPadding(new Insets(22));
        panel.setPrefWidth(300);
        panel.getStyleClass().add("action-sidebar");
        return panel;
    }

    private VBox campo(String etiqueta, TextField campo, String prompt) {
        Label label = new Label(etiqueta);
        label.getStyleClass().add("field-label");
        campo.setPromptText(prompt);
        campo.getStyleClass().add("form-field");
        campo.setPrefColumnCount(8);
        VBox contenedor = new VBox(5, label, campo);
        contenedor.setMinWidth(0);
        return contenedor;
    }

    private VBox campo(String etiqueta, ComboBox<OpcionSeleccion> campo, String prompt) {
        Label label = new Label(etiqueta);
        label.getStyleClass().add("field-label");
        campo.setPromptText(prompt);
        campo.getStyleClass().add("form-field");
        campo.setMaxWidth(Double.MAX_VALUE);
        campo.setCellFactory(lista -> crearCeldaCombo());
        campo.setButtonCell(crearCeldaCombo());
        campo.setConverter(new StringConverter<>() {
            @Override
            public String toString(OpcionSeleccion opcion) {
                return opcion == null ? "" : opcion.toString();
            }

            @Override
            public OpcionSeleccion fromString(String texto) {
                return campo.getItems().stream()
                        .filter(opcion -> opcion.toString().equals(texto))
                        .findFirst()
                        .orElse(null);
            }
        });
        VBox contenedor = new VBox(5, label, campo);
        contenedor.setMinWidth(0);
        return contenedor;
    }

    private static ListCell<OpcionSeleccion> crearCeldaCombo() {
        return new ListCell<>() {
            @Override
            protected void updateItem(OpcionSeleccion opcion, boolean vacia) {
                super.updateItem(opcion, vacia);
                setText(vacia || opcion == null ? null : opcion.toString());
            }
        };
    }

    private VBox crearPanelResultados() {
        Label titulo = new Label("Resultados");
        titulo.getStyleClass().add("results-heading");
        Label subtitulo = new Label("Los datos recibidos del servidor aparecen aquí");
        subtitulo.getStyleClass().add("results-subtitle");
        VBox encabezado = new VBox(4, titulo, subtitulo);

        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tabla.setPlaceholder(new Label("Selecciona una operación para consultar los datos."));
        tabla.getStyleClass().add("results-table");

        VBox panel = new VBox(18, encabezado, tabla);
        panel.setPadding(new Insets(28));
        VBox.setVgrow(tabla, Priority.ALWAYS);
        panel.getStyleClass().add("results-panel");
        return panel;
    }

    private HBox crearBarraEstado() {
        Label etiqueta = new Label("ESTADO");
        etiqueta.getStyleClass().add("status-caption");
        mensajeEstado.getStyleClass().addAll("status-message", "status-neutral");
        cantidadRegistros.getStyleClass().add("record-count");

        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox barra = new HBox(12, etiqueta, mensajeEstado, espacio, cantidadRegistros);
        barra.setAlignment(Pos.CENTER_LEFT);
        barra.setPadding(new Insets(14, 24, 14, 24));
        barra.getStyleClass().add("status-bar");
        return barra;
    }

    private Button crearBoton(String texto, String estilo, Runnable accion) {
        Button boton = new Button(texto);
        boton.getStyleClass().add(estilo);
        boton.setMaxWidth(Double.MAX_VALUE);
        boton.setOnAction(event -> accion.run());
        botonesOperacion.add(boton);
        return boton;
    }

    private void alternarConexion() {
        if (clienteSocket.estaConectado()) {
            clienteSocket.desconectar();
            actualizarEstadoConexion(false);
            return;
        }

        final String host = hostField.getText().trim();
        final int puerto;
        try {
            puerto = Integer.parseInt(puertoField.getText().trim());
            if (host.isBlank() || puerto < 1 || puerto > 65535) {
                throw new IllegalArgumentException("Indica un host y un puerto válidos.");
            }
        } catch (IllegalArgumentException error) {
            mostrarErrorLocal(error.getMessage() == null ? "El puerto debe ser un entero válido." : error.getMessage());
            return;
        }

        conectando = true;
        mensajeEstado.setText("Conectando...");
        cambiarEstado("status-neutral");
        actualizarControlesConexion();

        Task<Catalogos> tarea = new Task<>() {
            @Override
            protected Catalogos call() throws Exception {
                clienteSocket.conectar(host, puerto);
                Respuesta apostadores = clienteSocket.listarApostadores();
                Respuesta eventos = clienteSocket.listarEventos();
                if (!apostadores.ok()) {
                    throw new IllegalStateException("No se pudieron cargar los apostadores: " + apostadores.mensaje());
                }
                if (!eventos.ok()) {
                    throw new IllegalStateException("No se pudieron cargar los eventos: " + eventos.mensaje());
                }
                List<OpcionSeleccion> opcionesApostadores = crearOpciones(
                        apostadores, fila -> textoRequerido(fila, "nombre"));
                List<OpcionSeleccion> opcionesEventos = crearOpciones(
                        eventos, fila -> textoRequerido(fila, "descripcion")
                                + " (" + textoRequerido(fila, "deporte") + ")");
                return new Catalogos(opcionesApostadores, opcionesEventos);
            }
        };
        tarea.setOnSucceeded(event -> {
            Catalogos catalogos = tarea.getValue();
            apostadorCombo.getItems().setAll(catalogos.apostadores());
            eventoCombo.getItems().setAll(catalogos.eventos());
            if (!catalogos.apostadores().isEmpty()) {
                apostadorCombo.getSelectionModel().selectFirst();
            }
            if (!catalogos.eventos().isEmpty()) {
                eventoCombo.getSelectionModel().selectFirst();
            }
            conectando = false;
            actualizarEstadoConexion(true);
        });
        tarea.setOnFailed(event -> {
            conectando = false;
            actualizarControlesConexion();
            mostrarErrorLocal(mensajeError(tarea.getException()));
        });
        executor.execute(tarea);
    }

    private void ejecutar(
            String mensajeInicial,
            Function<ClienteSocketApuestas, Respuesta> operacion,
            boolean limpiarFormulario,
            boolean esConsulta) {
        if (!clienteSocket.estaConectado()) {
            mostrarErrorLocal("Sin conexión");
            return;
        }
        if (esConsulta) {
            ultimaConsultaVisible = operacion;
        }

        tareasPendientes++;
        mensajeEstado.setText(mensajeInicial);
        cambiarEstado("status-neutral");
        actualizarControlesConexion();

        Task<Respuesta> tarea = new Task<>() {
            @Override
            protected Respuesta call() {
                return operacion.apply(clienteSocket);
            }
        };
        tarea.setOnSucceeded(event -> {
            Respuesta respuesta = tarea.getValue();
            if (respuesta == null) {
                mostrarErrorLocal("El servidor devolvió una respuesta vacía.");
            } else {
                mostrarRespuesta(respuesta);
                if (limpiarFormulario && respuesta.ok()) {
                    montoField.clear();
                    cuotaField.clear();
                }
            }
            tareaFinalizada();
        });
        tarea.setOnFailed(event -> {
            mostrarErrorLocal(mensajeError(tarea.getException()));
            tareaFinalizada();
        });
        executor.execute(tarea);
    }

    private void recibirEvento(EventoServidor evento) {
        Platform.runLater(() -> {
            mensajeEstado.setText(evento.mensaje() == null ? evento.tipoEvento() : evento.mensaje());
            cambiarEstado("status-success");
            if ("NUEVA_APUESTA".equals(evento.tipoEvento())
                    || "RESULTADO_APUESTA".equals(evento.tipoEvento())) {
                refrescarUltimaConsulta(evento.mensaje());
            }
        });
    }

    private void refrescarUltimaConsulta(String mensajeEvento) {
        Function<ClienteSocketApuestas, Respuesta> consulta = ultimaConsultaVisible;
        if (consulta == null || !clienteSocket.estaConectado()) {
            return;
        }

        tareasPendientes++;
        actualizarControlesConexion();
        Task<Respuesta> tarea = new Task<>() {
            @Override
            protected Respuesta call() {
                return consulta.apply(clienteSocket);
            }
        };
        tarea.setOnSucceeded(event -> {
            Respuesta respuesta = tarea.getValue();
            if (respuesta != null && respuesta.ok()) {
                mostrarRespuesta(respuesta);
                mensajeEstado.setText(mensajeEvento == null ? "Nueva apuesta recibida." : mensajeEvento);
                cambiarEstado("status-success");
            } else if (respuesta != null) {
                mostrarRespuesta(respuesta);
                mensajeEstado.setText((mensajeEvento == null ? "Nueva apuesta recibida." : mensajeEvento)
                        + " " + respuesta.mensaje());
                cambiarEstado("status-error");
            }
            tareaFinalizada();
        });
        tarea.setOnFailed(event -> {
            mensajeEstado.setText((mensajeEvento == null ? "Nueva apuesta recibida." : mensajeEvento)
                    + " No se pudo actualizar la consulta: " + mensajeError(tarea.getException()));
            cambiarEstado("status-error");
            tareaFinalizada();
        });
        executor.execute(tarea);
    }

    private void registrarApuesta() {
        try {
            OpcionSeleccion apostador = apostadorCombo.getValue();
            OpcionSeleccion evento = eventoCombo.getValue();
            if (apostador == null || evento == null) {
                throw new IllegalArgumentException("Selecciona un apostador y un evento.");
            }
            BigDecimal monto = decimalPositivo(montoField.getText(), "Monto");
            BigDecimal cuota = decimalPositivo(cuotaField.getText(), "Cuota");
            Map<String, Object> parametros = Map.of(
                    "apostador_id", apostador.id(),
                    "evento_id", evento.id(),
                    "monto", monto,
                    "cuota", cuota);
            ejecutar("Registrando apuesta...", cliente -> cliente.registrarApuesta(parametros), true, false);
        } catch (IllegalArgumentException error) {
            mostrarErrorLocal(error.getMessage());
        }
    }

    private void mostrarRespuesta(Respuesta respuesta) {
        try {
            List<Map<String, Object>> filas = convertirFilas(respuesta.datos());
            actualizarColumnas(filas);
            tabla.getItems().setAll(filas);
            mensajeEstado.setText(respuesta.mensaje() == null ? "" : respuesta.mensaje());
            cantidadRegistros.setText(formatoCantidad(filas.size()));
            cambiarEstado(respuesta.ok() ? "status-success" : "status-error");
        } catch (IllegalArgumentException error) {
            mostrarErrorLocal(error.getMessage());
        }
    }

    private void actualizarColumnas(List<Map<String, Object>> filas) {
        LinkedHashMap<String, Boolean> llaves = new LinkedHashMap<>();
        for (Map<String, Object> fila : filas) {
            fila.keySet().forEach(llave -> llaves.putIfAbsent(llave, Boolean.TRUE));
        }

        tabla.getColumns().clear();
        for (String llave : llaves.keySet()) {
            TableColumn<Map<String, Object>, Object> columna = new TableColumn<>(llave);
            columna.setCellValueFactory(celda ->
                    new ReadOnlyObjectWrapper<>(celda.getValue().get(llave)));
            tabla.getColumns().add(columna);
        }
    }

    private static List<Map<String, Object>> convertirFilas(List<?> datos) {
        List<Map<String, Object>> filas = new ArrayList<>();
        if (datos == null) {
            return filas;
        }
        for (Object dato : datos) {
            if (!(dato instanceof Map<?, ?> mapa)) {
                throw new IllegalArgumentException("El servidor devolvió un registro que no es un objeto JSON.");
            }
            Map<String, Object> fila = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entrada : mapa.entrySet()) {
                if (!(entrada.getKey() instanceof String llave)) {
                    throw new IllegalArgumentException("El servidor devolvió una columna con clave inválida.");
                }
                fila.put(llave, entrada.getValue());
            }
            filas.add(fila);
        }
        return filas;
    }

    private static List<OpcionSeleccion> crearOpciones(
            Respuesta respuesta,
            Function<Map<String, Object>, String> etiqueta) {
        List<OpcionSeleccion> opciones = new ArrayList<>();
        for (Map<String, Object> fila : convertirFilas(respuesta.datos())) {
            Object valorId = fila.get("id");
            if (!(valorId instanceof Number numeroId)) {
                throw new IllegalArgumentException("El servidor devolvió un identificador inválido.");
            }
            int id;
            try {
                id = new BigDecimal(numeroId.toString()).intValueExact();
            } catch (ArithmeticException | NumberFormatException error) {
                throw new IllegalArgumentException("El servidor devolvió un identificador inválido.", error);
            }
            opciones.add(new OpcionSeleccion(id, id + " - " + etiqueta.apply(fila)));
        }
        return opciones;
    }

    private static String textoRequerido(Map<String, Object> fila, String columna) {
        Object valor = fila.get(columna);
        if (!(valor instanceof String texto) || texto.isBlank()) {
            throw new IllegalArgumentException("El servidor devolvió un valor inválido para '" + columna + "'.");
        }
        return texto;
    }

    private void mostrarErrorLocal(String mensaje) {
        mensajeEstado.setText(mensaje == null || mensaje.isBlank() ? "Ocurrió un error." : mensaje);
        cambiarEstado("status-error");
        cantidadRegistros.setText(formatoCantidad(tabla.getItems().size()));
    }

    private void actualizarEstadoConexion(boolean conectado) {
        botonConexion.setText(conectado ? "Desconectar" : "Conectar");
        if (!conectado) {
            apostadorCombo.getItems().clear();
            eventoCombo.getItems().clear();
            apostadorCombo.getSelectionModel().clearSelection();
            eventoCombo.getSelectionModel().clearSelection();
        }
        if (!conectando) {
            mensajeEstado.setText(conectado ? "Conectado" : "Sin conexión");
            cambiarEstado(conectado ? "status-success" : "status-neutral");
        }
        actualizarControlesConexion();
    }

    private void actualizarControlesConexion() {
        boolean conectado = clienteSocket.estaConectado();
        boolean ocupada = conectando || tareasPendientes > 0;
        if (botonConexion != null) {
            botonConexion.setText(conectado ? "Desconectar" : "Conectar");
            botonConexion.setDisable(ocupada);
        }
        hostField.setDisable(conectado || ocupada);
        puertoField.setDisable(conectado || ocupada);
        apostadorCombo.setDisable(!conectado || ocupada);
        eventoCombo.setDisable(!conectado || ocupada);
        botonesOperacion.forEach(boton -> boton.setDisable(!conectado || ocupada));
    }

    private void tareaFinalizada() {
        tareasPendientes = Math.max(0, tareasPendientes - 1);
        actualizarControlesConexion();
    }

    private void cambiarEstado(String estado) {
        mensajeEstado.getStyleClass().removeAll("status-neutral", "status-success", "status-error");
        mensajeEstado.getStyleClass().add(estado);
    }

    private static int enteroPositivo(String valor, String nombre) {
        try {
            int numero = Integer.parseInt(valor.trim());
            if (numero <= 0) {
                throw new IllegalArgumentException(nombre + " debe ser mayor que cero.");
            }
            return numero;
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(nombre + " debe ser un entero válido.");
        }
    }

    private static BigDecimal decimalPositivo(String valor, String nombre) {
        try {
            BigDecimal numero = new BigDecimal(valor.trim());
            if (numero.signum() <= 0) {
                throw new IllegalArgumentException(nombre + " debe ser mayor que cero.");
            }
            return numero;
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(nombre + " debe ser un número válido.");
        }
    }

    private static String formatoCantidad(int cantidad) {
        return cantidad + (cantidad == 1 ? " registro" : " registros");
    }

    private static String mensajeError(Throwable error) {
        if (error == null || error.getMessage() == null || error.getMessage().isBlank()) {
            return "No se pudo completar la solicitud.";
        }
        return error.getMessage();
    }

    private record OpcionSeleccion(int id, String etiqueta) {
        @Override
        public String toString() {
            return etiqueta;
        }
    }

    private record Catalogos(List<OpcionSeleccion> apostadores, List<OpcionSeleccion> eventos) {
    }
}
