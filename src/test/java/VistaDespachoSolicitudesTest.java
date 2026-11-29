import com.sun.net.httpserver.HttpServer;
import org.bson.Document;
import org.example.ModalConfirmacionDespacho;
import org.example.SolicitudEntregaEndpoint;
import org.example.VistaDespachoSolicitudes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.*;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.table.TableCellRenderer;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas unitarias y de aceptación para la integración del botón de despacho con el backend
 * (Sprint 02 - T11 / US05).
 */
public class VistaDespachoSolicitudesTest {

    private VistaDespachoSolicitudes vista;

    @AfterEach
    void tearDown() throws Exception {
        if (vista != null) {
            SwingUtilities.invokeAndWait(() -> vista.dispose());
            vista = null;
        }
    }

    /**
     * Test 1 (T11): Dado el botón de despacho, al hacer clic, se muestra un modal de confirmación
     * antes de ejecutar la acción.
     */
    @Test
    void testClicDespacharMuestraModalConfirmacionAntesDeEjecutar_Test1_T11() throws Exception {
        AtomicInteger peticionesRecibidas = new AtomicInteger(0);
        AtomicBoolean modalMostrado = new AtomicBoolean(false);

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext(SolicitudEntregaEndpoint.RUTA_DESPACHO, exchange -> {
            peticionesRecibidas.incrementAndGet();
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();

        try {
            String url = "http://localhost:" + server.getAddress().getPort() + SolicitudEntregaEndpoint.RUTA_DESPACHO;

            SwingUtilities.invokeAndWait(() -> {
                vista = new VistaDespachoSolicitudes(url) {
                    @Override
                    protected void mostrarModalConfirmacion(ModalConfirmacionDespacho modal) {
                        modalMostrado.set(true);
                        // Verificamos que el modal está configurado antes de ejecutar la acción HTTP
                        assertEquals(0, peticionesRecibidas.get(),
                                "No debe enviarse ninguna petición HTTP antes de confirmar en el modal.");
                    }
                };
                vista.agregarSolicitudEnTabla("SOL-101", "O+", 450, "Reservado");
                vista.getTablaSolicitudes().setRowSelectionInterval(0, 0);

                assertTrue(vista.getBtnDespachar().isEnabled(),
                        "El botón Despachar debe habilitarse al seleccionar una solicitud en estado Reservado.");

                vista.getBtnDespachar().doClick();

                ModalConfirmacionDespacho modal = vista.getUltimoModalConfirmacion();
                assertTrue(modalMostrado.get(), "Al hacer clic en Despachar debe mostrarse el modal de confirmación.");
                assertNotNull(modal, "Debe haberse instanciado ModalConfirmacionDespacho.");
                assertTrue(modal.getLblMensajeConfirmacion().getText().contains("SOL-101"),
                        "El modal debe mostrar el ID de la solicitud a despachar.");
                assertEquals(0, peticionesRecibidas.get(),
                        "Mientras no se confirme el modal, no se debe ejecutar el despacho.");

                // Si se cancela en el modal, la fila permanece intacta y sin llamadas HTTP
                modal.getBtnCancelar().doClick();
                assertFalse(modal.isConfirmado());
                assertEquals(1, vista.getTablaSolicitudes().getRowCount());
                assertEquals(0, peticionesRecibidas.get());
            });
        } finally {
            server.stop(0);
        }
    }

    /**
     * Test 2 (T11): Al confirmar la acción en el modal, se envía la petición HTTP y tras el éxito,
     * la fila desaparece dinámicamente de la tabla.
     */
    @Test
    void testConfirmarModalEnviaHttpYRemueveFilaDinamicamente_Test2_T11() throws Exception {
        AtomicInteger peticionesRecibidas = new AtomicInteger(0);
        AtomicReference<String> metodoRecibido = new AtomicReference<>();
        AtomicReference<String> cuerpoRecibido = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext(SolicitudEntregaEndpoint.RUTA_DESPACHO, exchange -> {
            peticionesRecibidas.incrementAndGet();
            metodoRecibido.set(exchange.getRequestMethod());
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            cuerpoRecibido.set(body);

            String respuestaJson = new Document("exito", true)
                    .append("mensaje", "Solicitud SOL-201 despachada y stock descontado exitosamente.")
                    .toJson();
            byte[] bytes = respuestaJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();

        try {
            String url = "http://localhost:" + server.getAddress().getPort() + SolicitudEntregaEndpoint.RUTA_DESPACHO;

            SwingUtilities.invokeAndWait(() -> {
                vista = new VistaDespachoSolicitudes(url) {
                    @Override
                    protected void mostrarModalConfirmacion(ModalConfirmacionDespacho modal) {
                        // Simulamos la confirmación inmediata del usuario en el modal abierto
                        modal.getBtnConfirmar().doClick();
                    }
                };
                vista.agregarSolicitudEnTabla("SOL-201", "O-", 450, "Reservado");
                vista.agregarSolicitudEnTabla("SOL-202", "A+", 300, "Reservado");
                assertEquals(2, vista.getTablaSolicitudes().getRowCount());

                vista.getTablaSolicitudes().setRowSelectionInterval(0, 0);
                vista.getBtnDespachar().doClick();

                assertEquals(1, peticionesRecibidas.get(),
                        "Al confirmar en el modal debe enviarse la petición HTTP al endpoint de despacho.");
                assertEquals("POST", metodoRecibido.get());

                Document payload = Document.parse(cuerpoRecibido.get());
                assertEquals("SOL-201", payload.getString("idSolicitud"));

                assertEquals(1, vista.getTablaSolicitudes().getRowCount(),
                        "Tras recibir éxito del backend, la fila despachada debe desaparecer dinámicamente de la tabla.");
                assertEquals("SOL-202", vista.getTablaSolicitudes().getValueAt(0, 0),
                        "Solo debe quedar en la tabla la solicitud restante.");
                assertTrue(vista.getLblMensajeEstado().getText().contains("despachada"),
                        "Debe mostrarse el mensaje de confirmación visual tras descontar el stock.");
                assertEquals(new Color(0, 128, 0), vista.getLblMensajeEstado().getForeground());
            });
        } finally {
            server.stop(0);
        }
    }

    /**
     * Verifica que si el backend responde con error (ej. HTTP 409), la fila no desaparece
     * de la tabla y se informa el error al usuario.
     */
    @Test
    void testErrorBackendConservaFilaEnTabla_T11() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext(SolicitudEntregaEndpoint.RUTA_DESPACHO, exchange -> {
            String respuestaJson = new Document("exito", false)
                    .append("mensaje", "La solicitud no está en estado 'Reservado'.")
                    .toJson();
            byte[] bytes = respuestaJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(409, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();

        try {
            String url = "http://localhost:" + server.getAddress().getPort() + SolicitudEntregaEndpoint.RUTA_DESPACHO;

            SwingUtilities.invokeAndWait(() -> {
                vista = new VistaDespachoSolicitudes(url) {
                    @Override
                    protected void mostrarModalConfirmacion(ModalConfirmacionDespacho modal) {
                        modal.getBtnConfirmar().doClick();
                    }
                };
                vista.agregarSolicitudEnTabla("SOL-301", "B+", 450, "Reservado");
                vista.getTablaSolicitudes().setRowSelectionInterval(0, 0);
                vista.getBtnDespachar().doClick();

                assertEquals(1, vista.getTablaSolicitudes().getRowCount(),
                        "Si el endpoint retorna error, la fila debe permanecer en la tabla.");
                assertEquals(Color.RED, vista.getLblMensajeEstado().getForeground());
                assertTrue(vista.getLblMensajeEstado().getText().contains("Reservado"));
            });
        } finally {
            server.stop(0);
        }
    }
    /**
     * Test 1 (T10): Dado el panel de control del banco cargado,
     * la tabla muestra únicamente las solicitudes con estado "Reservado",
     * ocultando las ya despachadas.
     */
    @Test
    void testTablaMuestraUnicamenteSolicitudesReservadas_Test1_T10() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            vista = new VistaDespachoSolicitudes();
            vista.cargarSolicitudes(List.of(
                    new Object[]{"SOL-001", "O+", 450, "Reservado"},
                    new Object[]{"SOL-002", "A-", 900, "Despachado"},
                    new Object[]{"SOL-003", "B+", 450, "Reservado"},
                    new Object[]{"SOL-004", "O-", 450, "PENDIENTE"}
            ));

            JTable tabla = vista.getTablaSolicitudes();

            assertEquals(4, vista.getModeloTabla().getRowCount(),
                    "El modelo debe contener los 4 registros cargados.");
            assertEquals(2, tabla.getRowCount(),
                    "La tabla visible debe mostrar únicamente las 2 solicitudes en estado 'Reservado'.");

            assertEquals("SOL-001", tabla.getValueAt(0, 0));
            assertEquals("Reservado", tabla.getValueAt(0, 3));

            assertEquals("SOL-003", tabla.getValueAt(1, 0));
            assertEquals("Reservado", tabla.getValueAt(1, 3));
        });
    }

    /**
     * Test 2 (T10): Dada una fila de la tabla de solicitudes,
     * se visualiza claramente un botón de acción llamado "Despachar".
     */
    @Test
    void testFilaTablaVisualizaBotonAccionDespachar_Test2_T10() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            vista = new VistaDespachoSolicitudes();
            vista.agregarSolicitudEnTabla("SOL-010", "AB+", 450, "Reservado");

            JTable tabla = vista.getTablaSolicitudes();
            assertEquals(1, tabla.getRowCount(), "Debe existir 1 fila visible en la tabla.");

            int columnaAccion = 4;
            assertEquals("Acción", tabla.getColumnName(columnaAccion));

            TableCellRenderer renderer = tabla.getCellRenderer(0, columnaAccion);
            Component componenteCelda = tabla.prepareRenderer(renderer, 0, columnaAccion);

            assertInstanceOf(JButton.class, componenteCelda,
                    "La celda de acción de la fila debe renderizarse como un JButton.");

            JButton botonFila = (JButton) componenteCelda;
            assertEquals("Despachar", botonFila.getText(),
                    "El botón de acción de la fila debe tener el texto 'Despachar'.");
            assertTrue(botonFila.isEnabled(),
                    "El botón 'Despachar' de la fila debe estar habilitado.");
        });
    }

    /**
     * Verifica que el panel y las columnas de la tabla se adapten sin desbordar
     * en resoluciones compactas y de escritorio (T10).
     */
    @Test
    void testPanelSolicitudesResponsivoDiferentesResoluciones_T10() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            vista = new VistaDespachoSolicitudes();
            vista.agregarSolicitudEnTabla("SOL-020", "O+", 450, "Reservado");

            vista.cambiarResolucion(500, 360);
            assertTrue(vista.isModoCompactoActivo(),
                    "En ancho menor a 580px debe activarse el modo compacto del encabezado.");
            assertTrue(vista.esEstructuraResponsivaValida(),
                    "La estructura de la tabla debe mantenerse válida en resolución compacta.");

            vista.cambiarResolucion(1024, 600);
            assertFalse(vista.isModoCompactoActivo(),
                    "En resolución de escritorio debe usarse el encabezado horizontal.");
            assertTrue(vista.esEstructuraResponsivaValida(),
                    "La estructura de la tabla debe mantenerse válida en resolución de escritorio.");
        });
    }
}
