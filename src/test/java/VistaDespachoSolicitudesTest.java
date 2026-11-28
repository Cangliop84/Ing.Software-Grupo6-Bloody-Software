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
}
