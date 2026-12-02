package org.example;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.io.IOException;

public class Main {
    private static final int PUERTO_API = 8080;

    public static void main(String[] args) {
        SolicitudEntregaEndpoint endpoint = new SolicitudEntregaEndpoint();
        try {
            endpoint.iniciar(PUERTO_API);
            System.out.println("Servidor HTTP iniciado en http://localhost:" + endpoint.getPuerto());
            Runtime.getRuntime().addShutdownHook(new Thread(endpoint::detener));
        } catch (IOException e) {
            System.err.println("No se pudo iniciar el servidor en el puerto " + PUERTO_API + ": " + e.getMessage());
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
                    null,
                    "No se pudo iniciar el servidor local en el puerto " + PUERTO_API + ".\n"
                            + "Verifica que no haya otra instancia de la app abierta.\nDetalle: " + e.getMessage(),
                    "Error de servidor",
                    JOptionPane.ERROR_MESSAGE
            ));
            return;
        }

        String urlDespacho = "http://localhost:" + endpoint.getPuerto() + SolicitudEntregaEndpoint.RUTA_DESPACHO;

        SwingUtilities.invokeLater(() -> {
            FormularioDonacion formulario = new FormularioDonacion();
            formulario.setVisible(true);

            TablaInventario inventario = new TablaInventario();
            inventario.setVisible(true);

            FormularioSolicitudEntrega solicitud = new FormularioSolicitudEntrega(
                    new SolicitudEntregaService(),
                    inventario
            );
            solicitud.setVisible(true);

            VistaDespachoSolicitudes despacho = new VistaDespachoSolicitudes(urlDespacho, inventario);
            solicitud.setVistaDespacho(despacho);
            formulario.setVistaDespacho(despacho);
            despacho.setVisible(true);
            despacho.cargarSolicitudesReservadasDesdeMongo();
        });
    }
}