import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.sun.net.httpserver.HttpServer;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.example.Donacion;
import org.example.Inventario;
import org.example.ModalConfirmacionDespacho;
import org.example.SolicitudEntregaEndpoint;
import org.example.SolicitudEntregaService;
import org.example.VistaDespachoSolicitudes;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public class CicloVidaSangreE2ETest {

    private static final String MONGO_URI = "mongodb://rdominguez2024_db_user:Jose123@ac-15adclh-shard-00-00.ddnbvei.mongodb.net:27017,ac-15adclh-shard-00-01.ddnbvei.mongodb.net:27017,ac-15adclh-shard-00-02.ddnbvei.mongodb.net:27017/?ssl=true&replicaSet=atlas-t74n7s-shard-0&authSource=admin";

    @Test
    void test1_cicloCompletoDonacionReservaDespacho_disminuyeInventarioGlobalEn1() throws Exception {
        Inventario inventario = new Inventario();
        SolicitudEntregaService service = new SolicitudEntregaService();
        SolicitudEntregaEndpoint endpoint = new SolicitudEntregaEndpoint(service, true);
        endpoint.iniciar(0);

        ObjectId idDonacion = null;
        ObjectId idSolicitud = null;

        try (MongoClient client = MongoClients.create(MONGO_URI)) {
            MongoCollection<Document> colDonaciones = client.getDatabase("banco_sangre").getCollection("donaciones");
            MongoCollection<Document> colSolicitudes = client.getDatabase("banco_sangre").getCollection("solicitudes_entrega");

            int contadorInicial = inventario.obtenerInventario().size();

            // 1. Donación: ingresa unidad disponible
            Document docDonacion = new Document("nombreDonante", "Donante E2E T12")
                    .append("volumenMl", 450)
                    .append("grupoSanguineo", "O+")
                    .append("fechaCaducidad", LocalDate.now().plusDays(15).toString())
                    .append("estado", "Disponible");
            colDonaciones.insertOne(docDonacion);
            idDonacion = docDonacion.getObjectId("_id");

            assertEquals(contadorInicial + 1, inventario.obtenerInventario().size(),
                    "Al donar una unidad, el inventario global debe aumentar en 1.");

            // 2. Reserva: cambia unidad a Reservado y crea solicitud reservada
            Donacion donacion = new Donacion("Donante E2E T12", 450, "O+", LocalDate.now().plusDays(15));
            donacion.setId(idDonacion.toHexString());
            service.reservarMuestrasEnMongo(List.of(donacion), "HOSP-E2E");

            Document docSolicitud = new Document("tipoSangre", "O+")
                    .append("volumenRequeridoMl", 450)
                    .append("estado", "Reservado");
            colSolicitudes.insertOne(docSolicitud);
            idSolicitud = docSolicitud.getObjectId("_id");

            // 3. Despacho: envía petición PUT al endpoint real
            String urlDespacho = "http://localhost:" + endpoint.getPuerto() + SolicitudEntregaEndpoint.RUTA_DESPACHO;
            String payload = new Document("idSolicitud", idSolicitud.toHexString()).toJson();

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(urlDespacho))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .PUT(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = HttpClient.newHttpClient()
                    .send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            assertEquals(200, response.statusCode(), "El endpoint debe despachar exitosamente (HTTP 200).");

            Document solicitudActualizada = colSolicitudes.find(new Document("_id", idSolicitud)).first();
            assertNotNull(solicitudActualizada);
            assertEquals("Despachado", solicitudActualizada.getString("estado"));

            // 4. Verificación final: el inventario global disminuyó en 1 respecto a la unidad recién donada
            int contadorFinal = inventario.obtenerInventario().size();
            assertEquals(contadorInicial, contadorFinal,
                    "Tras donar, reservar y despachar, el contador global debe disminuir en 1.");
        } finally {
            endpoint.detener();
            try (MongoClient cleanup = MongoClients.create(MONGO_URI)) {
                if (idDonacion != null) {
                    cleanup.getDatabase("banco_sangre").getCollection("donaciones")
                            .deleteOne(new Document("_id", idDonacion));
                }
                if (idSolicitud != null) {
                    cleanup.getDatabase("banco_sangre").getCollection("solicitudes_entrega")
                            .deleteOne(new Document("_id", idSolicitud));
                }
            }
        }
    }

    @Test
    void test2_dobleClicRapidoEnBotonDespachar_bloqueaAlPrimerClicYEvitaDuplicados() throws Exception {
        AtomicInteger peticionesRecibidas = new AtomicInteger(0);

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext(SolicitudEntregaEndpoint.RUTA_DESPACHO, exchange -> {
            peticionesRecibidas.incrementAndGet();
            String json = new Document("exito", true)
                    .append("mensaje", "Solicitud despachada correctamente.")
                    .toJson();
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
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
                VistaDespachoSolicitudes vista = new VistaDespachoSolicitudes(url) {
                    @Override
                    protected void mostrarModalConfirmacion(ModalConfirmacionDespacho modal) {
                        modal.getBtnConfirmar().doClick();
                    }
                };
                try {
                    vista.agregarSolicitudEnTabla("SOL-DOBLE-CLIC", "O+", 450, "Reservado");
                    vista.getTablaSolicitudes().setRowSelectionInterval(0, 0);
                    assertTrue(vista.getBtnDespachar().isEnabled());

                    // Simulamos dos clics consecutivos muy rápidos
                    vista.getBtnDespachar().doClick();
                    assertFalse(vista.getBtnDespachar().isEnabled(),
                            "El botón Despachar debe bloquearse inmediatamente tras el primer clic.");
                    vista.getBtnDespachar().doClick();

                    assertEquals(1, peticionesRecibidas.get(),
                            "Solo debe enviarse 1 petición HTTP, evitando peticiones duplicadas.");
                } finally {
                    vista.dispose();
                }
            });
        } finally {
            server.stop(0);
        }
    }
}