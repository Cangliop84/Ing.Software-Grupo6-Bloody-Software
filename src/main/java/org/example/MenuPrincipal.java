package org.example;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;

/**
 * Ventana unificada de Bloody Software que agrupa en un menú por pestañas
 * los cuatro módulos del sistema siguiendo el orden del flujo de negocio (US01 - US05).
 */
public class MenuPrincipal extends JFrame {
    private final FormularioDonacion vistaDonacion;
    private final TablaInventario vistaInventario;
    private final FormularioSolicitudEntrega vistaSolicitud;
    private final VistaDespachoSolicitudes vistaDespacho;
    private JTabbedPane tabbedPane;

    public MenuPrincipal(String urlDespacho) {
        this.vistaDonacion = new FormularioDonacion();
        this.vistaInventario = new TablaInventario();
        this.vistaSolicitud = new FormularioSolicitudEntrega(new SolicitudEntregaService(), vistaInventario);
        this.vistaDespacho = new VistaDespachoSolicitudes(urlDespacho, vistaInventario);

        this.vistaSolicitud.setVistaDespacho(vistaDespacho);
        this.vistaDonacion.setVistaDespacho(vistaDespacho);

        setTitle("Bloody Software — Gestión de Banco de Sangre");
        setSize(900, 580);
        setMinimumSize(new Dimension(600, 440));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        inicializarComponentes();
        configurarEventos();

        // Carga inicial silenciosa de stock y solicitudes reservadas/pendientes
        vistaInventario.actualizarStockDesdeServicio();
        vistaDespacho.cargarSolicitudesReservadasDesdeMongo(false);
    }

    private void inicializarComponentes() {
        JPanel raiz = new JPanel(new BorderLayout());

        // Encabezado institucional unificado
        JPanel banner = new JPanel(new BorderLayout(10, 4));
        banner.setBackground(new Color(165, 28, 28));
        banner.setBorder(BorderFactory.createEmptyBorder(12, 20, 12, 20));

        JLabel lblMarca = new JLabel("Bloody Software — Banco de Sangre y Hospitales");
        lblMarca.setFont(new Font("SansSerif", Font.BOLD, 18));
        lblMarca.setForeground(Color.WHITE);

        JLabel lblSubtitulo = new JLabel("Flujo integrado: Donación (US01)  •  Inventario (US02)  •  Solicitudes FIFO (US03/US04)  •  Despacho (US05)");
        lblSubtitulo.setFont(new Font("SansSerif", Font.PLAIN, 12));
        lblSubtitulo.setForeground(new Color(255, 230, 230));

        banner.add(lblMarca, BorderLayout.NORTH);
        banner.add(lblSubtitulo, BorderLayout.SOUTH);
        raiz.add(banner, BorderLayout.NORTH);

        // Menú principal en pestañas ordenadas por User Story
        tabbedPane = new JTabbedPane(JTabbedPane.TOP);
        tabbedPane.setFont(new Font("SansSerif", Font.BOLD, 13));

        tabbedPane.addTab("1. Registro de Donación (US01)", vistaDonacion.getContentPane());
        tabbedPane.addTab("2. Inventario de Stock (US02)", vistaInventario.getContentPane());
        tabbedPane.addTab("3. Solicitud de Entrega (US03 / US04)", vistaSolicitud.getContentPane());
        tabbedPane.addTab("4. Panel de Despacho (US05)", vistaDespacho.getContentPane());

        raiz.add(tabbedPane, BorderLayout.CENTER);
        add(raiz);
    }

    private void configurarEventos() {
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                reajustarVistasEmbebidas();
            }
        });

        tabbedPane.addChangeListener(e -> reajustarVistasEmbebidas());
    }

    private void reajustarVistasEmbebidas() {
        int ancho = tabbedPane.getWidth() > 0 ? tabbedPane.getWidth() : getWidth();
        vistaInventario.ajustarLayoutPanelSuperior(ancho);
        vistaInventario.ajustarColumnasProporcionalmente();
        vistaSolicitud.ajustarDisenoSegunAncho(ancho);
        vistaDespacho.ajustarLayoutPanelSuperior(ancho);
        vistaDespacho.ajustarColumnasProporcionalmente();
    }

    public JTabbedPane getTabbedPane() {
        return tabbedPane;
    }

    public FormularioDonacion getVistaDonacion() {
        return vistaDonacion;
    }

    public TablaInventario getVistaInventario() {
        return vistaInventario;
    }

    public FormularioSolicitudEntrega getVistaSolicitud() {
        return vistaSolicitud;
    }

    public VistaDespachoSolicitudes getVistaDespacho() {
        return vistaDespacho;
    }
}
