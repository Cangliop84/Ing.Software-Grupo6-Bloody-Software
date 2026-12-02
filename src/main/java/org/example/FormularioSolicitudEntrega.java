package org.example;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import org.bson.Document;

public class FormularioSolicitudEntrega extends JFrame {
    private static final String[] GRUPOS_SANGUINEOS = {
            "A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"
    };
    private static final int UMBRAL_ANCHO_COMPACTO = 460;
    private static final String URL_ENDPOINT_DEFECTO = "http://localhost:8080/api/solicitudes";
    private static final Duration TIMEOUT_CONEXION = Duration.ofSeconds(3);
    private static final Duration TIMEOUT_RESPUESTA = Duration.ofSeconds(5);

    private JPanel panelTarjeta;
    private JPanel panelCampos;
    private JLabel lblTitulo;
    private JLabel lblTipoSangre;
    private JComboBox<String> cmbTipoSangre;
    private JLabel lblVolumen;
    private JTextField txtVolumenMl;
    private JLabel lblMensajeEstado;
    private JButton btnSolicitar;
    private JButton btnLimpiar;

    private final SolicitudEntregaService servicioSolicitud;
    private final TablaInventario vistaInventario;
    private VistaDespachoSolicitudes vistaDespacho;

    public void setVistaDespacho(VistaDespachoSolicitudes vistaDespacho) {
        this.vistaDespacho = vistaDespacho;
    }
    private final String urlEndpoint;
    private final HttpClient httpClient;
    private ModalErrorConexion ultimoModalError;
    private boolean modoCompacto = false;

    public FormularioSolicitudEntrega() {
        this(new SolicitudEntregaService(), null, URL_ENDPOINT_DEFECTO);
    }

    public FormularioSolicitudEntrega(SolicitudEntregaService servicioSolicitud) {
        this(servicioSolicitud, null, URL_ENDPOINT_DEFECTO);
    }

    public FormularioSolicitudEntrega(SolicitudEntregaService servicioSolicitud, TablaInventario vistaInventario) {
        this(servicioSolicitud, vistaInventario, URL_ENDPOINT_DEFECTO);
    }

    public FormularioSolicitudEntrega(
            SolicitudEntregaService servicioSolicitud,
            TablaInventario vistaInventario,
            String urlEndpoint
    ) {
        this.servicioSolicitud = servicioSolicitud;
        this.vistaInventario = vistaInventario;
        this.urlEndpoint = (urlEndpoint != null && !urlEndpoint.trim().isEmpty())
                ? urlEndpoint.trim()
                : URL_ENDPOINT_DEFECTO;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(TIMEOUT_CONEXION)
                .build();
        setTitle("Solicitud de Entrega de Sangre");
        setSize(520, 320);
        setMinimumSize(new Dimension(320, 260));
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLocationRelativeTo(null);

        inicializarComponentes();
        configurarResponsividad();
        configurarEventos();
    }

    private void inicializarComponentes() {
        JPanel fondo = new JPanel(new GridBagLayout());
        fondo.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        panelTarjeta = new JPanel(new BorderLayout(10, 10));
        panelTarjeta.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(200, 200, 200), 1),
                BorderFactory.createEmptyBorder(16, 18, 16, 18)
        ));

        lblTitulo = new JLabel("Solicitud de Entrega", SwingConstants.CENTER);
        lblTitulo.setFont(new Font("SansSerif", Font.BOLD, 16));
        panelTarjeta.add(lblTitulo, BorderLayout.NORTH);

        lblTipoSangre = new JLabel("Tipo de sangre:");
        cmbTipoSangre = new JComboBox<>(GRUPOS_SANGUINEOS);
        cmbTipoSangre.setSelectedIndex(-1);

        lblVolumen = new JLabel("Volumen (ml):");
        txtVolumenMl = new JTextField(12);
        txtVolumenMl.setToolTipText("Ingrese el volumen requerido en mililitros");

        panelCampos = new JPanel();
        reconstruirPanelCampos(false);
        panelTarjeta.add(panelCampos, BorderLayout.CENTER);

        JPanel panelSur = new JPanel(new BorderLayout(6, 8));
        lblMensajeEstado = new JLabel(" ", SwingConstants.CENTER);
        lblMensajeEstado.setFont(new Font("SansSerif", Font.PLAIN, 12));
        panelSur.add(lblMensajeEstado, BorderLayout.NORTH);

        JPanel panelBotones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btnLimpiar = new JButton("Limpiar");
        btnSolicitar = new JButton("Solicitar");
        panelBotones.add(btnLimpiar);
        panelBotones.add(btnSolicitar);
        panelSur.add(panelBotones, BorderLayout.SOUTH);

        panelTarjeta.add(panelSur, BorderLayout.SOUTH);

        GridBagConstraints gbcTarjeta = new GridBagConstraints();
        gbcTarjeta.gridx = 0;
        gbcTarjeta.gridy = 0;
        gbcTarjeta.weightx = 1.0;
        gbcTarjeta.weighty = 1.0;
        gbcTarjeta.fill = GridBagConstraints.BOTH;
        fondo.add(panelTarjeta, gbcTarjeta);

        add(fondo);
    }

    private void configurarResponsividad() {
        ajustarDisenoSegunAncho(getWidth());
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                ajustarDisenoSegunAncho(getWidth());
            }
        });
    }

    public void ajustarDisenoSegunAncho(int ancho) {
        boolean compacto = ancho > 0 && ancho < UMBRAL_ANCHO_COMPACTO;
        if (compacto == modoCompacto && panelCampos.getComponentCount() > 0) {
            return;
        }
        modoCompacto = compacto;
        reconstruirPanelCampos(compacto);
        panelTarjeta.revalidate();
        panelTarjeta.repaint();
    }

    private void reconstruirPanelCampos(boolean compacto) {
        panelCampos.removeAll();
        if (compacto) {
            panelCampos.setLayout(new GridLayout(4, 1, 4, 4));
            panelCampos.add(lblTipoSangre);
            panelCampos.add(cmbTipoSangre);
            panelCampos.add(lblVolumen);
            panelCampos.add(txtVolumenMl);
        } else {
            panelCampos.setLayout(new GridLayout(2, 2, 10, 10));
            panelCampos.add(lblTipoSangre);
            panelCampos.add(cmbTipoSangre);
            panelCampos.add(lblVolumen);
            panelCampos.add(txtVolumenMl);
        }
    }

    private void configurarEventos() {
        btnSolicitar.setEnabled(false);

        cmbTipoSangre.addActionListener(e -> actualizarEstadoBotonSolicitar());
        txtVolumenMl.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                actualizarEstadoBotonSolicitar();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                actualizarEstadoBotonSolicitar();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                actualizarEstadoBotonSolicitar();
            }
        });

        btnLimpiar.addActionListener(e -> limpiarFormulario());
        btnSolicitar.addActionListener(e -> enviarSolicitud());
    }

    public void actualizarEstadoBotonSolicitar() {
        Object seleccionado = cmbTipoSangre.getSelectedItem();
        boolean tipoValido = seleccionado != null && !seleccionado.toString().trim().isEmpty();

        String textoVolumen = txtVolumenMl.getText().trim();
        boolean volumenValido = false;
        if (!textoVolumen.isEmpty()) {
            try {
                volumenValido = Integer.parseInt(textoVolumen) > 0;
            } catch (NumberFormatException ignored) {
                volumenValido = false;
            }
        }

        btnSolicitar.setEnabled(tipoValido && volumenValido);
    }

    private void enviarSolicitud() {
        Object seleccionado = cmbTipoSangre.getSelectedItem();
        String tipo = seleccionado != null ? seleccionado.toString().trim() : "";
        String volumen = txtVolumenMl.getText().trim();

        String payload = new Document("tipoSangre", tipo)
                .append("volumenRequeridoMl", volumen)
                .toJson();

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(urlEndpoint))
                .timeout(TIMEOUT_RESPUESTA)
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            Document body = (response.body() != null && !response.body().trim().isEmpty())
                    ? Document.parse(response.body())
                    : new Document();

            boolean exito = body.containsKey("exito")
                    ? body.getBoolean("exito", false)
                    : (response.statusCode() >= 200 && response.statusCode() < 300);

            String mensaje = body.getString("mensaje");
            if (mensaje == null || mensaje.trim().isEmpty()) {
                mensaje = exito
                        ? "Solicitud de entrega generada correctamente."
                        : "Error al procesar la solicitud (HTTP " + response.statusCode() + ").";
            }

            if (exito) {
                mostrarAlertaConfirmacion(mensaje);
                Document docSolicitud = body.get("solicitud", Document.class);
                String idSolicitudCreada = docSolicitud != null ? docSolicitud.getString("id") : null;

                try {
                    int volumenSolicitado = Integer.parseInt(volumen);
                    String idHospital = "HOSP-DEFAULT";

                    List<Donacion> disponibles = servicioSolicitud.obtenerMuestrasDisponiblesFifo(tipo);
                    int disponibleMl = disponibles.stream().mapToInt(Donacion::getVolumenMl).sum();

                    if (disponibleMl >= volumenSolicitado) {
                        // Caso 1: Stock suficiente -> reserva completa normal
                        List<Donacion> muestrasReservadas =
                                servicioSolicitud.seleccionarMuestrasDetalleFifo(tipo, volumenSolicitado);
                        servicioSolicitud.reservarMuestrasEnMongo(muestrasReservadas, idHospital);

                        if (idSolicitudCreada != null && !idSolicitudCreada.trim().isEmpty()) {
                            servicioSolicitud.marcarSolicitudReservadaPorId(idSolicitudCreada);
                        } else {
                            servicioSolicitud.marcarSolicitudReservadaEnMongo(tipo, volumenSolicitado);
                        }

                        if (vistaDespacho != null) {
                            vistaDespacho.cargarSolicitudesReservadasDesdeMongo(false);
                        }

                        mostrarModalConfirmacionReserva(muestrasReservadas);
                        limpiarFormulario();
                        lblMensajeEstado.setForeground(new Color(0, 128, 0));
                        lblMensajeEstado.setText(mensaje);

                    } else if (disponibleMl == 0) {
                        // Caso 2: Sin stock -> queda PENDIENTE y se reservará al ingresar stock
                        limpiarFormulario();
                        lblMensajeEstado.setForeground(new Color(180, 100, 0));
                        lblMensajeEstado.setText("Solicitud en PENDIENTE: sin stock de " + tipo + " (esperando " + volumenSolicitado + " ml).");
                        JOptionPane.showMessageDialog(
                                this,
                                "No hay stock disponible de " + tipo + " en este momento (0 ml).\n\n"
                                        + "La solicitud por " + volumenSolicitado + " ml quedó en estado PENDIENTE\n"
                                        + "y se reservará automáticamente apenas ingrese stock suficiente.",
                                "Solicitud en espera (Pendiente)",
                                JOptionPane.INFORMATION_MESSAGE
                        );

                    } else {
                        // Caso 3: Stock parcial -> ofrecer dejar pendiente o tomar lo disponible ahora
                        int faltanteMl = volumenSolicitado - disponibleMl;
                        Object[] opciones = {
                                "Dejar pendiente (" + volumenSolicitado + " ml)",
                                "Aceptar " + disponibleMl + " ml ahora",
                                "Tomar " + disponibleMl + " ml + esperar " + faltanteMl + " ml"
                        };

                        int eleccion = JOptionPane.showOptionDialog(
                                this,
                                "Stock insuficiente para " + tipo + ".\n"
                                        + "Solicitaste: " + volumenSolicitado + " ml\n"
                                        + "Disponible ahora: " + disponibleMl + " ml (faltan " + faltanteMl + " ml)\n\n"
                                        + "¿Cómo deseas proceder?",
                                "Stock Parcial Disponible",
                                JOptionPane.DEFAULT_OPTION,
                                JOptionPane.QUESTION_MESSAGE,
                                null,
                                opciones,
                                opciones[0]
                        );

                        if (eleccion == 1 || eleccion == 2) {
                            servicioSolicitud.reservarMuestrasEnMongo(disponibles, idHospital);

                            if (idSolicitudCreada != null && !idSolicitudCreada.trim().isEmpty()) {
                                servicioSolicitud.marcarSolicitudReservadaConVolumen(idSolicitudCreada, disponibleMl);
                            } else {
                                servicioSolicitud.marcarSolicitudReservadaEnMongo(tipo, volumenSolicitado);
                            }

                            if (eleccion == 2) {
                                SolicitudEntrega restoPendiente = new SolicitudEntrega(tipo, faltanteMl);
                                restoPendiente.guardarEnMongo();
                            }

                            if (vistaDespacho != null) {
                                vistaDespacho.cargarSolicitudesReservadasDesdeMongo(false);
                            }

                            mostrarModalConfirmacionReserva(disponibles);
                            limpiarFormulario();

                            if (eleccion == 2) {
                                lblMensajeEstado.setForeground(new Color(0, 128, 0));
                                lblMensajeEstado.setText("Reservados " + disponibleMl + " ml. Restan " + faltanteMl + " ml en PENDIENTE.");
                                JOptionPane.showMessageDialog(
                                        this,
                                        "Se reservaron " + disponibleMl + " ml de " + tipo + " para despacho inmediato.\n"
                                                + "Los " + faltanteMl + " ml restantes quedaron en PENDIENTE y se reservarán\n"
                                                + "automáticamente cuando ingrese nuevo stock.",
                                        "Reserva Parcial + Pendiente",
                                        JOptionPane.INFORMATION_MESSAGE
                                );
                            } else {
                                lblMensajeEstado.setForeground(new Color(0, 128, 0));
                                lblMensajeEstado.setText("Reserva ajustada y confirmada por " + disponibleMl + " ml.");
                            }
                        } else {
                            // Eligió dejar pendiente o cerró el diálogo
                            limpiarFormulario();
                            lblMensajeEstado.setForeground(new Color(180, 100, 0));
                            lblMensajeEstado.setText("Solicitud de " + volumenSolicitado + " ml (" + tipo + ") quedó en PENDIENTE.");
                            JOptionPane.showMessageDialog(
                                    this,
                                    "La solicitud por " + volumenSolicitado + " ml de " + tipo + " quedó en estado PENDIENTE.\n"
                                            + "Se reservará automáticamente cuando exista el stock suficiente.",
                                    "Solicitud en espera (Pendiente)",
                                    JOptionPane.INFORMATION_MESSAGE
                            );
                        }
                    }
                } catch (Exception ex) {
                    lblMensajeEstado.setForeground(Color.RED);
                    lblMensajeEstado.setText("Error al procesar reserva: " + ex.getMessage());
                    JOptionPane.showMessageDialog(
                            this,
                            "La solicitud se registró, pero ocurrió un error al gestionar el stock:\n" + ex.getMessage(),
                            "Error en reserva",
                            JOptionPane.ERROR_MESSAGE
                    );
                }
            } else {
                lblMensajeEstado.setForeground(Color.RED);
                lblMensajeEstado.setText(mensaje);
            }
        } catch (Exception ex) {
            String detalle = ex.getMessage() != null && !ex.getMessage().trim().isEmpty()
                    ? ex.getMessage().trim()
                    : ex.getClass().getSimpleName();
            lblMensajeEstado.setForeground(Color.RED);
            lblMensajeEstado.setText("Error de conexión: " + detalle);
            mostrarModalErrorConexion(detalle);
        }
    }

    protected void mostrarAlertaConfirmacion(String mensaje) {
        JOptionPane.showMessageDialog(
                this,
                mensaje,
                "Confirmación de solicitud",
                JOptionPane.INFORMATION_MESSAGE
        );
    }

    protected void mostrarModalConfirmacionReserva(List<Donacion> muestrasReservadas) {
        ModalConfirmacionReserva modal =
                new ModalConfirmacionReserva(this, muestrasReservadas, vistaInventario);
        modal.setVisible(true);
    }

    public void mostrarModalErrorConexion(String detalle) {
        ultimoModalError = new ModalErrorConexion(this, detalle);
        ultimoModalError.setVisible(true);
    }

    public void limpiarFormulario() {
        cmbTipoSangre.setSelectedIndex(-1);
        txtVolumenMl.setText("");
        lblMensajeEstado.setText(" ");
        actualizarEstadoBotonSolicitar();
    }

    public JComboBox<String> getCmbTipoSangre() {
        return cmbTipoSangre;
    }

    public JTextField getTxtVolumenMl() {
        return txtVolumenMl;
    }

    public JButton getBtnSolicitar() {
        return btnSolicitar;
    }

    public JButton getBtnLimpiar() {
        return btnLimpiar;
    }

    public JPanel getPanelTarjeta() {
        return panelTarjeta;
    }

    public JLabel getLblMensajeEstado() {
        return lblMensajeEstado;
    }

    public ModalErrorConexion getUltimoModalError() {
        return ultimoModalError;
    }
}