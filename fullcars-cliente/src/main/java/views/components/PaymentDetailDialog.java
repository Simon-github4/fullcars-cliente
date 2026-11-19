package views.components;

import static views.components.TrackingUi.*;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import Utils.Icons;
import Utils.PdfComprobantePagoUtils;
import controller.PayController;
import dtos.MultiPaymentResponse;
import dtos.PaymentApplicationResponse;
import dtos.PaymentApplicationResponse.GeneratedCredit;
import dtos.PaymentApplicationResponse.MethodApplication;
import dtos.PaymentApplicationResponse.OtherPayment;
import dtos.PaymentApplicationResponse.SaleAmount;
import dtos.PaymentApplicationResponse.SaleApplication;
import views.CustomerSummaryHistory;

/**
 * Detalle de un pago: cuadre (recibido + credito = aplicado + saldo a favor), cuanto fue a cada venta con su saldo
 * antes y despues, como se pago y el saldo a favor que genero. Doble click en una venta abre todos sus pagos.
 */
public class PaymentDetailDialog extends JDialog {
    private static final long serialVersionUID = 1L;

    /** Que hacer con los botones; separado para poder armar el contenido sin mostrar la ventana. */
    public record Actions(Runnable onPdf, Runnable onClose, Consumer<Long> onOpenSale) {
        public static Actions none() {
            return new Actions(() -> {}, () -> {}, id -> {});
        }
    }

    private enum State { SALDADA, PARCIAL, ANULADA }

    private final Long payId;
    private final PayController controller = new PayController();
    private PaymentApplicationResponse data;

    private PaymentDetailDialog(Window owner, Long payId) {
        super(owner, "Detalle del pago #" + payId, ModalityType.APPLICATION_MODAL);
        this.payId = payId;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        JLabel loading = new JLabel("Cargando el pago #" + payId + "...", SwingConstants.CENTER);
        loading.setFont(baseFont().deriveFont(15f));
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(BACKGROUND);
        p.add(loading, BorderLayout.CENTER);
        setContentPane(p);
        setSize(520, 180);
        setLocationRelativeTo(owner);
        load();
    }

    /** Lo usan las pantallas que ya tienen el pago de la lista; el detalle se pide al servidor. */
    public static void show(MultiPaymentResponse payment) {
        if (payment != null) show(payment.getPaymentId());
    }

    public static void show(Long payId) {
        if (payId == null) return;
        new PaymentDetailDialog(activeWindow(), payId).setVisible(true);
    }

    private void load() {
        new SwingWorker<PaymentApplicationResponse, Void>() {
            @Override
            protected PaymentApplicationResponse doInBackground() throws Exception {
                return controller.getApplication(payId);
            }

            @Override
            protected void done() {
                try {
                    data = get();
                } catch (Exception e) {
                    Throwable cause = e.getCause() != null ? e.getCause() : e;
                    JOptionPane.showMessageDialog(PaymentDetailDialog.this,
                            "No se pudo cargar el pago #" + payId + ": " + cause.getMessage(), "Error",
                            JOptionPane.ERROR_MESSAGE);
                    dispose();
                    return;
                }
                setContentPane(buildContent(data, new Actions(PaymentDetailDialog.this::savePdf,
                        PaymentDetailDialog.this::dispose, SalePaymentsDialog::show)));
                fitToScreen(PaymentDetailDialog.this);
            }
        }.execute();
    }

    /** Ajusta el dialogo a su contenido sin pasarse de la pantalla. */
    static void fitToScreen(JDialog dialog) {
        dialog.pack();
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        Dimension size = dialog.getSize();
        dialog.setSize(Math.min(size.width, screen.width - 40), Math.min(size.height, screen.height - 40));
        dialog.setLocationRelativeTo(dialog.getOwner());
    }

    // ------------------------------------------------------------------------------------------ contenido

    /** Arma el contenido del dialogo (separado del JDialog para poder renderizarlo sin mostrar la ventana). */
    public static JPanel buildContent(PaymentApplicationResponse r, Actions actions) {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BACKGROUND);

        List<String> meta = new ArrayList<>();
        meta.add(date(r.getDate()));
        if (notBlank(r.getDescription())) meta.add("Nota: " + r.getDescription());
        root.add(header("Pago #" + r.getPaymentId(), r.getCustomerName(), String.join("   ·   ", meta)),
                BorderLayout.NORTH);

        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBackground(BACKGROUND);
        body.setBorder(BorderFactory.createEmptyBorder(14, 18, 8, 18));

        body.add(alignLeft(kpis(r)));
        body.add(Box.createVerticalStrut(10));
        body.add(alignLeft(cuadre(r)));

        List<SaleApplication> sales = r.getSales() != null ? r.getSales() : List.of();
        body.add(Box.createVerticalStrut(16));
        body.add(alignLeft(sectionTitle("VENTAS A LAS QUE SE APLICÓ (" + sales.size() + ") — de la más vieja a la más nueva")));
        body.add(Box.createVerticalStrut(6));
        if (sales.isEmpty()) {
            body.add(alignLeft(strip("Este pago no quedó aplicado a ninguna venta.", AMBER, AMBER_BG)));
        } else {
            JScrollPane salesTable = salesTable(sales, actions.onOpenSale());
            salesTable.setAlignmentX(Component.LEFT_ALIGNMENT);
            body.add(salesTable);
            body.add(alignLeft(salesTotals(sales)));
        }

        body.add(Box.createVerticalStrut(14));
        body.add(alignLeft(sectionTitle("CÓMO SE PAGÓ")));
        body.add(Box.createVerticalStrut(6));
        JScrollPane methodsTable = methodsTable(r.getMethods() != null ? r.getMethods() : List.of());
        methodsTable.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(methodsTable);

        List<GeneratedCredit> generated = r.getGeneratedCredits() != null ? r.getGeneratedCredits() : List.of();
        if (!generated.isEmpty()) {
            body.add(Box.createVerticalStrut(14));
            body.add(alignLeft(sectionTitle("SALDO A FAVOR GENERADO")));
            body.add(Box.createVerticalStrut(6));
            for (GeneratedCredit c : generated) body.add(alignLeft(generatedCredit(c)));
        }

        JScrollPane scroll = new JScrollPane(body);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        root.add(scroll, BorderLayout.CENTER);
        root.add(footer(actions, !sales.isEmpty()), BorderLayout.SOUTH);
        return root;
    }

    private static JPanel kpis(PaymentApplicationResponse r) {
        BigDecimal credit = nz(r.getCreditUsed());
        BigDecimal generated = nz(r.getCreditGenerated());
        BigDecimal unapplied = nz(r.getUnapplied());
        JPanel kpis = new JPanel(new GridLayout(1, unapplied.signum() != 0 ? 5 : 4, 10, 0));
        kpis.setOpaque(false);
        kpis.add(kpiCard("DINERO RECIBIDO", money(r.getCashReceived()), BLUE));
        kpis.add(kpiCard("CRÉDITO USADO", money(credit), credit.signum() > 0 ? PURPLE : MUTED));
        kpis.add(kpiCard("APLICADO A VENTAS", money(r.getAppliedToSales()), TEXT));
        kpis.add(kpiCard("SALDO A FAVOR GENERADO", money(generated), generated.signum() > 0 ? GREEN : MUTED));
        if (unapplied.signum() != 0) kpis.add(kpiCard("SIN APLICAR", money(unapplied), AMBER));
        return kpis;
    }

    /** "Recibido + credito = aplicado + saldo a favor", con tilde si cierra sin resto. */
    private static JPanel cuadre(PaymentApplicationResponse r) {
        BigDecimal unapplied = nz(r.getUnapplied());
        String formula = "Recibido <b>" + money(r.getCashReceived()) + "</b> + crédito usado <b>" + money(r.getCreditUsed())
                + "</b> = aplicado a ventas <b>" + money(r.getAppliedToSales()) + "</b> + saldo a favor <b>"
                + money(r.getCreditGenerated()) + "</b>";
        if (unapplied.signum() == 0) {
            return strip("&#10003; El pago cuadra: " + formula, GREEN, GREEN_BG);
        }
        return strip(formula + " + sin aplicar <b>" + money(unapplied) + "</b><br>"
                + money(unapplied) + " de este pago no quedaron aplicados a ninguna venta.", AMBER, AMBER_BG);
    }

    private static JScrollPane salesTable(List<SaleApplication> sales, Consumer<Long> onOpenSale) {
        boolean siniestro = sales.stream().anyMatch(s -> notBlank(s.getSaleNumber()));
        List<String> cols = new ArrayList<>(List.of("Venta", "Fecha", "Comprobante"));
        if (siniestro) cols.add("Siniestro");
        cols.addAll(List.of("Total", "Saldo antes", "Aplicado", "Pagado con", "Saldo después", "Estado", "Debe hoy"));
        int firstAmount = siniestro ? 4 : 3;
        int pagadoCon = firstAmount + 3;
        int estadoCol = cols.size() - 2;
        int hoyCol = cols.size() - 1;

        DefaultTableModel model = readOnlyModel(cols.toArray());
        List<State> states = new ArrayList<>();
        List<String> tips = new ArrayList<>();
        for (SaleApplication s : sales) {
            List<Object> row = new ArrayList<>();
            row.add(s.getSaleId());
            row.add(date(s.getDate()));
            row.add(s.getComprobante() != null ? s.getComprobante() : "Sin facturar");
            if (siniestro) row.add(notBlank(s.getSaleNumber()) ? s.getSaleNumber() : "Particular");
            row.add(money(s.getTotal()));
            row.add(money(s.getBalanceBefore()));
            row.add(money(s.getApplied()));
            row.add(partsText(s.getParts()));
            row.add(money(s.getBalanceAfter()));
            row.add(estado(s));
            row.add(money(s.getBalanceToday()));
            model.addRow(row.toArray());
            states.add(s.isAnulada() ? State.ANULADA : nz(s.getBalanceAfter()).signum() > 0 ? State.PARCIAL : State.SALDADA);
            tips.add(saleTooltip(s));
        }

        JTable table = new JTable(model) {
            private static final long serialVersionUID = 1L;
            @Override
            public String getToolTipText(MouseEvent e) {
                int row = rowAtPoint(e.getPoint());
                return row >= 0 ? tips.get(row) : null;
            }
        };
        styleTable(table);
        DefaultTableCellRenderer renderer = new DefaultTableCellRenderer() {
            private static final long serialVersionUID = 1L;
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value, boolean selected, boolean focus, int row, int col) {
                JLabel c = (JLabel) super.getTableCellRendererComponent(t, value, selected, focus, row, col);
                State st = states.get(row);
                c.setHorizontalAlignment(col >= firstAmount && col != pagadoCon && col != estadoCol
                        ? SwingConstants.RIGHT : SwingConstants.LEFT);
                c.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
                c.setFont(t.getFont());
                if (selected) return c;
                c.setBackground(st == State.PARCIAL ? AMBER_BG : Color.WHITE);
                c.setForeground(st == State.ANULADA ? MUTED : TEXT);
                if (col == estadoCol) {
                    c.setForeground(st == State.SALDADA ? GREEN : st == State.PARCIAL ? AMBER : MUTED);
                    c.setFont(t.getFont().deriveFont(Font.BOLD));
                } else if (col == hoyCol) {
                    boolean debe = nz(sales.get(row).getBalanceToday()).signum() > 0;
                    c.setForeground(debe ? AMBER : MUTED);
                    if (debe) c.setFont(t.getFont().deriveFont(Font.BOLD));
                } else if (col == firstAmount + 2 || (col == firstAmount + 4 && st == State.PARCIAL)) {
                    c.setFont(t.getFont().deriveFont(Font.BOLD)); // aplicado y lo que quedo debiendo
                }
                return c;
            }
        };
        for (int i = 0; i < table.getColumnCount(); i++) table.getColumnModel().getColumn(i).setCellRenderer(renderer);
        if (siniestro) widths(table, 55, 90, 205, 110, 115, 115, 115, 225, 110, 80, 105);
        else widths(table, 55, 90, 205, 115, 115, 115, 225, 110, 80, 105);

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = table.rowAtPoint(e.getPoint());
                if (e.getClickCount() == 2 && row >= 0) onOpenSale.accept(sales.get(row).getSaleId());
            }
        });
        JScrollPane sp = scroll(table, 14);
        sp.setPreferredSize(new Dimension(siniestro ? 1325 : 1215, sp.getPreferredSize().height));
        return sp;
    }

    /** Como quedo la venta despues de este pago; lo de hoy va en "Debe hoy" y el tooltip. */
    private static String estado(SaleApplication s) {
        if (s.isAnulada()) return "Anulada";
        return nz(s.getBalanceAfter()).signum() > 0 ? "Parcial" : "Saldada";
    }

    private static String saleTooltip(SaleApplication s) {
        StringBuilder sb = new StringBuilder("<html><b>Venta " + s.getSaleId() + "</b> · " + date(s.getDate()));
        if (s.getComprobante() != null) sb.append(" · ").append(escape(s.getComprobante()));
        if (notBlank(s.getCae())) sb.append(" · CAE ").append(escape(s.getCae()));
        sb.append("<br>Pagado con:<br>").append(partsDetail(s.getParts()));
        List<OtherPayment> later = s.getLaterPayments() != null ? s.getLaterPayments() : List.of();
        if (!later.isEmpty()) {
            sb.append("<br>Pagos posteriores:");
            for (OtherPayment p : later)
                sb.append("<br>Pago #").append(p.getPaymentId()).append(" (").append(date(p.getDate())).append("): ")
                        .append(money(p.getAmount()));
        }
        sb.append("<br>Hoy debe: ").append(money(s.getBalanceToday()));
        sb.append("<br><i>Doble click: ver todos los pagos de esta venta</i></html>");
        return sb.toString();
    }

    private static JPanel salesTotals(List<SaleApplication> sales) {
        BigDecimal total = BigDecimal.ZERO, before = BigDecimal.ZERO, applied = BigDecimal.ZERO, after = BigDecimal.ZERO;
        for (SaleApplication s : sales) {
            total = total.add(nz(s.getTotal()));
            before = before.add(nz(s.getBalanceBefore()));
            applied = applied.add(nz(s.getApplied()));
            after = after.add(nz(s.getBalanceAfter()).max(BigDecimal.ZERO));
        }
        JPanel p = new JPanel(new FlowLayout(FlowLayout.RIGHT, 18, 6));
        p.setOpaque(false);
        p.add(totalLabel("Debían antes: ", money(before), TEXT));
        p.add(totalLabel("Aplicado: ", money(applied), TEXT));
        p.add(totalLabel("Quedaron debiendo: ", money(after), after.signum() > 0 ? AMBER : GREEN));
        return p;
    }

    private static JLabel totalLabel(String caption, String value, Color color) {
        JLabel l = new JLabel("<html>" + caption + "<b>" + value + "</b></html>");
        l.setFont(baseFont().deriveFont(14f));
        l.setForeground(color);
        return l;
    }

    private static JScrollPane methodsTable(List<MethodApplication> methods) {
        DefaultTableModel model = readOnlyModel(new Object[] { "Método", "Referencia / origen", "Monto", "Repartido en" });
        List<String> tips = new ArrayList<>();
        for (MethodApplication m : methods) {
            String ref = notBlank(m.getReference()) ? m.getReference() : m.isCredit() ? "Sin detalle del origen" : "-";
            // Hasta 3 ventas con monto; con mas, cuantas y cuales (los montos van en el tooltip).
            List<SaleAmount> covered = m.getSales() != null ? m.getSales() : List.of();
            List<String> detail = new ArrayList<>();
            List<String> ids = new ArrayList<>();
            BigDecimal spread = BigDecimal.ZERO;
            for (SaleAmount a : covered) {
                detail.add("Venta " + a.getSaleId() + ": " + money(a.getAmount()));
                ids.add(String.valueOf(a.getSaleId()));
                spread = spread.add(nz(a.getAmount()));
            }
            BigDecimal rest = nz(m.getAmount()).subtract(spread);
            String sinAplicar = rest.signum() > 0 ? "sin aplicar a ventas: " + money(rest) : null;
            String repartido = covered.size() <= 3 ? String.join("  ·  ", detail)
                    : covered.size() + " ventas: " + String.join(", ", ids);
            if (sinAplicar != null) repartido = repartido.isEmpty() ? sinAplicar : repartido + "  ·  " + sinAplicar;
            if (sinAplicar != null) detail.add(sinAplicar);
            model.addRow(new Object[] { methodLabel(m.getMethod(), m.isCredit()), ref, money(m.getAmount()),
                    repartido.isEmpty() ? "-" : repartido });
            tips.add(detail.isEmpty() ? null : "<html>" + escape(String.join("\n", detail)).replace("\n", "<br>") + "</html>");
        }
        JTable table = new JTable(model) {
            private static final long serialVersionUID = 1L;
            @Override
            public String getToolTipText(MouseEvent e) {
                int row = rowAtPoint(e.getPoint());
                return row >= 0 && row < tips.size() ? tips.get(row) : null;
            }
        };
        styleTable(table);
        DefaultTableCellRenderer renderer = new DefaultTableCellRenderer() {
            private static final long serialVersionUID = 1L;
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value, boolean selected, boolean focus, int row, int col) {
                JLabel c = (JLabel) super.getTableCellRendererComponent(t, value, selected, focus, row, col);
                c.setHorizontalAlignment(col == 2 ? SwingConstants.RIGHT : SwingConstants.LEFT);
                c.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
                c.setFont(col == 2 ? t.getFont().deriveFont(Font.BOLD) : t.getFont());
                if (!selected) {
                    c.setBackground(Color.WHITE);
                    c.setForeground(methods.get(row).isCredit() ? PURPLE : TEXT);
                }
                return c;
            }
        };
        for (int i = 0; i < table.getColumnCount(); i++) table.getColumnModel().getColumn(i).setCellRenderer(renderer);
        widths(table, 150, 230, 130, 590);
        return scroll(table, 8);
    }

    private static JPanel generatedCredit(GeneratedCredit c) {
        String text = "Saldo a favor <b>#" + c.getCreditId() + "</b> por <b>" + money(c.getAmount()) + "</b>"
                + " &nbsp;·&nbsp; usado " + money(c.getAmountUsed())
                + " &nbsp;·&nbsp; disponible <b>" + money(c.getRemaining()) + "</b>";
        List<Long> used = c.getUsedInPayments() != null ? c.getUsedInPayments() : List.of();
        if (!used.isEmpty()) {
            List<String> ids = new ArrayList<>();
            for (Long id : used) ids.add("#" + id);
            text += " &nbsp;·&nbsp; usado en pago " + String.join(", ", ids);
        }
        return strip(text, GREEN, GREEN_BG);
    }

    private static JPanel footer(Actions actions, boolean hasSales) {
        JPanel footer = new JPanel(new BorderLayout());
        footer.setBackground(BACKGROUND);
        footer.setBorder(BorderFactory.createEmptyBorder(6, 18, 12, 18));
        if (hasSales) {
            JLabel hint = new JLabel("Doble click en una venta para ver todos sus pagos");
            hint.setFont(baseFont().deriveFont(Font.ITALIC, 12f));
            hint.setForeground(MUTED);
            footer.add(hint, BorderLayout.WEST);
        }
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        buttons.setOpaque(false);
        JButton pdf = new JButton("Comprobante PDF", Icons.PDF.create(18, 18));
        LightTheme.aplicarEstiloSecundario(pdf);
        pdf.addActionListener(e -> actions.onPdf().run());
        JButton close = new JButton("Cerrar");
        LightTheme.aplicarEstiloPrimario(close);
        close.setPreferredSize(new Dimension(120, 34));
        close.addActionListener(e -> actions.onClose().run());
        buttons.add(pdf);
        buttons.add(close);
        footer.add(buttons, BorderLayout.EAST);
        return footer;
    }

    // ------------------------------------------------------------------------------------------ PDF

    private void savePdf() {
        byte[] pdf;
        try {
            pdf = PdfComprobantePagoUtils.generar(data);
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "No se pudo generar el PDF: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Guardar comprobante de pago");
        File downloads = new File(System.getProperty("user.home"), "Downloads");
        chooser.setCurrentDirectory(downloads);
        String cliente = data.getCustomerName() != null
                ? data.getCustomerName().trim().replaceAll("[^\\p{L}\\p{N}]+", "_") : "cliente";
        String fecha = (data.getDate() != null ? data.getDate() : LocalDate.now()).format(DateTimeFormatter.ofPattern("d-M-yyyy"));
        chooser.setSelectedFile(CustomerSummaryHistory.archivoLibre(
                new File(downloads, "Pago_" + data.getPaymentId() + "_" + cliente + "_" + fecha + ".pdf")));
        chooser.setFileFilter(new FileNameExtensionFilter("Archivos PDF", "pdf"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;

        File file = chooser.getSelectedFile();
        if (!file.getName().toLowerCase().endsWith(".pdf")) file = new File(file.getAbsolutePath() + ".pdf");
        file = CustomerSummaryHistory.archivoLibre(file);
        try {
            Files.write(file.toPath(), pdf);
            if (Desktop.isDesktopSupported()) Desktop.getDesktop().open(file);
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "No se pudo guardar el PDF: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }
}
