import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.example.SolicitudEntregaService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class AlgoritmoReservaMermaTest {

    private static final String MONGO_URI = "mongodb://rdominguez2024_db_user:Jose123@ac-15adclh-shard-00-00.ddnbvei.mongodb.net:27017,ac-15adclh-shard-00-01.ddnbvei.mongodb.net:27017,ac-15adclh-shard-00-02.ddnbvei.mongodb.net:27017/?ssl=true&replicaSet=atlas-t74n7s-shard-0&authSource=admin";

    @Test
    void test1_solicita10UnidadesCon8Disponibles_reserva8YNotificaFaltante() {
        SolicitudEntregaService service = new SolicitudEntregaService();
        String grupoTest = "TEST-T08-PARCIAL";
        List<ObjectId> idsInsertados = new ArrayList<>();

        try (MongoClient client = MongoClients.create(MONGO_URI)) {
            MongoCollection<Document> donaciones = client.getDatabase("banco_sangre").getCollection("donaciones");

            // Insertamos 8 unidades de 450 ml (3600 ml totales)
            for (int i = 1; i <= 8; i++) {
                Document doc = new Document("nombreDonante", "Donante T08 #" + i)
                        .append("volumenMl", 450)
                        .append("grupoSanguineo", grupoTest)
                        .append("fechaCaducidad", LocalDate.now().plusDays(i + 2).toString())
                        .append("estado", "Disponible");
                donaciones.insertOne(doc);
                idsInsertados.add(doc.getObjectId("_id"));
            }

            // Solicitamos 10 unidades (4500 ml)
            SolicitudEntregaService.ResultadoReservaFifo resultado =
                    service.reservarConManejoFaltanteFifo(grupoTest, 4500, "HOSP-T08");

            assertTrue(resultado.isExito(), "Debe completar la reserva parcial sin caerse.");
            assertFalse(resultado.isReservaCompleta(), "La reserva no debe marcarse como completa.");
            assertEquals(8, resultado.getMuestrasReservadas().size(), "Debe reservar las 8 unidades disponibles.");
            assertEquals(900, resultado.getVolumenFaltanteMl(), "Debe calcular el faltante de 2 unidades (900 ml).");
            assertTrue(resultado.getMensaje().toLowerCase().contains("faltante"),
                    "Debe notificar el faltante al usuario.");

            for (ObjectId id : idsInsertados) {
                Document actualizado = donaciones.find(new Document("_id", id)).first();
                assertNotNull(actualizado);
                assertEquals("Reservado", actualizado.getString("estado"));
            }
        } finally {
            try (MongoClient cleanup = MongoClients.create(MONGO_URI)) {
                MongoCollection<Document> donaciones = cleanup.getDatabase("banco_sangre").getCollection("donaciones");
                for (ObjectId id : idsInsertados) {
                    donaciones.deleteOne(new Document("_id", id));
                }
            }
        }
    }

    @Test
    void test2_grupoSanguineoConStockCero_rechazaDeInmediatoSinModificarBd() {
        SolicitudEntregaService service = new SolicitudEntregaService();
        String grupoSinStock = "TEST-T08-CERO";

        try (MongoClient client = MongoClients.create(MONGO_URI)) {
            MongoCollection<Document> donaciones = client.getDatabase("banco_sangre").getCollection("donaciones");
            long documentosAntes = donaciones.countDocuments();

            SolicitudEntregaService.ResultadoReservaFifo resultado =
                    service.reservarConManejoFaltanteFifo(grupoSinStock, 450, "HOSP-T08");

            long documentosDespues = donaciones.countDocuments();

            assertFalse(resultado.isExito(), "Debe rechazar la solicitud si el stock es cero.");
            assertTrue(resultado.getMuestrasReservadas().isEmpty(), "No debe reservar ninguna unidad.");
            assertEquals(documentosAntes, documentosDespues, "No debe alterar la base de datos.");
        }
    }
}