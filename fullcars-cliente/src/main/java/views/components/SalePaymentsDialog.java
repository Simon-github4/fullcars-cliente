package views.components;

import static views.components.TrackingUi.*;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import controller.PayController;
import dtos.SalePaymentsResponse;
import dtos.SalePaymentsResponse.PaymentEntry;

/**
 * Pagos que recibio una venta, en el orden en que se registraron, con el saldo antes y despues de cada uno.
 * Doble click en un pago abre su detalle.
 */
public class SalePaymentsDialog extends JDialog {
    private static final long serialVersionUID = 1L;

    private final Long saleId;
    private final PayController controller = new PayController();

    private SalePaymentsDialog(Window owner, Long saleId) {
        super(owner, "Pagos de la venta #" + saleId, ModalityType.APPLICATION_MODAL);
        this.saleId = saleId;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        JLabel loading = new JLabel("Cargando los pagos de la venta #" + saleId + "...", SwingConstants.CENTER);
        loading.setFont(baseFont().deriveFont(15f));
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(BACKGROUND);
        p.add(loading, BorderLayout.CENTER);
        setContentPane(p);
        setSize(520, 180);
        setLocationRelativeTo(owner);
        load();
    }

    public static void show(Long saleId) {
        if (saleId == null) return;
        new SalePaymentsDialog(activeWindow(), saleId).setVisible(true);
    }

    private void load() {
        new SwingWorker<SalePaymentsResponse, Void>() {
            @Override
            protected SalePaymentsResponse doInBackground() throws Exception {
                return controller.getSalePayments(saleId);
            }

            @Override
            protected void done() {
                SalePaymentsResponse data;
                try {
                    data = get();
                } catch (Exception e) {
                    Throwable cause = e.getCause() != null ? e.getCause() : e;
                    JOptionPane.showMessageDialog(SalePaymentsDialog.this,
                            "No se pudieron cargar los pagos de la venta #" + saleId + ": " + cause.getMessage(),
                            "Error", JOptionPane.ERROR_MESSAGE);
                    dispose();
                    return;
                }
                setContentPane(buildContent(data, SalePaymentsDialog.this::dispose, PaymentDetailDialog::show));
                PaymentDetailDialog.fitToScreen(SalePaymentsDialog.this);
            }
        }.execute();
    }

    /** Arma el contenido (separado del JDialog para poder renderizarlo sin mostrar la ventana). */
    public static JPanel buildContent(SalePaymentsResponse r, Runnable onClose, Consumer<Long> onOpenPayment) {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BACKGROUND);

        List<String> meta = new ArrayList<>();
        meta.add(date(r.getDate()));
        meta.add(r.getComprobante() != null ? r.getComprobante() : "Sin facturar");
        meta.add(notBlank(r.getSaleNumber()) ? "Siniestro " + r.getSaleNumber() : "Particular");
        if (r.isAnulada()) meta.add("VENTA ANULADA");
        root.add(header("Venta #" + r.getSaleId(), r.getCustomerName(), String.join("   ·   ", meta)), BorderLayout.NORTH);

        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBackground(BACKGROUND);
        body.setBorder(BorderFactory.createEmptyBorder(14, 18, 8, 18));

        BigDecimal remaining = nz(r.getRemaining());
        JPanel kpis = new JPanel(new GridLayout(1, 3, 10, 0));
        kpis.setOpaque(false);
        kpis.add(kpiCard("TOTAL DE LA VENTA", money(r.getTotal()), TEXT));
        kpis.add(kpiCard("PAGADO", money(r.getPaid()), BLUE));
        kpis.add(kpiCard(remaining.signum() > 0 ? "DEBE HOY" : "SALDO HOY", money(remaining),
                remaining.signum() > 0 ? AMBER : GREEN));
        body.add(alignLeft(kpis));

        List<PaymentEntry> payments = r.getPayments() != null ? r.getPayments() : List.of();
        body.add(Box.createVerticalStrut(16));
        body.add(alignLeft(sectionTitle("PAGOS APLICADOS (" + payments.size() + ") — en el orden en que se registraron")));
        body.add(Box.createVerticalStrut(6));
        if (payments.isEmpty()) {
            body.add(alignLeft(strip("Esta venta todavía no recibió pagos.", AMBER, AMBER_BG)));
        } else {
            JScrollPane table = paymentsTable(payments, onOpenPayment);
            table.setAlignmentX(Component.LEFT_ALIGNMENT);
            body.add(table);
        }
        root.add(body, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setBackground(BACKGROUND);
        footer.setBorder(BorderFactory.createEmptyBorder(6, 18, 12, 18));
        if (!payments.isEmpty()) {
            JLabel hint = new JLabel("Doble click en un pago para ver su detalle");
            hint.setFont(baseFont().deriveFont(Font.ITALIC, 12f));
            hint.setForeground(MUTED);
            footer.add(hint, BorderLayout.WEST);
        }
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        buttons.setOpaque(false);
        JButton close = new JButton("Cerrar");
        LightTheme.aplicarEstiloPrimario(close);
        close.setPreferredSize(new Dimension(120, 34));
        close.addActionListener(e -> onClose.run());
        buttons.add(close);
        footer.add(buttons, BorderLayout.EAST);
        root.add(footer, BorderLayout.SOUTH);
        return root;
    }

    private static JScrollPane paymentsTable(List<PaymentEntry> payments, Consumer<Long> onOpenPayment) {
        DefaultTableModel model = readOnlyModel(new Object[] {
                "Pago", "Fecha", "Saldo antes", "Aplicado", "Pagado con", "Saldo después", "Nota" });
        List<String> tips = new ArrayList<>();
        for (PaymentEntry p : payments) {
            model.addRow(new Object[] { "#" + p.getPaymentId(), date(p.getDate()), money(p.getBalanceBefore()),
                    money(p.getApplied()), partsText(p.getParts()), money(p.getBalanceAfter()),
                    notBlank(p.getDescription()) ? p.getDescription() : "-" });
            tips.add("<html><b>Pago #" + p.getPaymentId() + "</b> · " + date(p.getDate()) + "<br>"
                    + partsDetail(p.getParts())
                    + (notBlank(p.getDescription()) ? "<br>Nota: " + escape(p.getDescription()) : "")
                    + "<br><i>Doble click: ver el detalle del pago</i></html>");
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
                c.setHorizontalAlignment(col >= 2 && col <= 5 && col != 4 ? SwingConstants.RIGHT : SwingConstants.LEFT);
                c.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
                c.setFont(col == 3 ? t.getFont().deriveFont(Font.BOLD) : t.getFont());
                if (!selected) {
                    c.setBackground(Color.WHITE);
                    boolean settled = nz(payments.get(row).getBalanceAfter()).signum() <= 0;
                    c.setForeground(col == 5 ? (settled ? GREEN : AMBER) : TEXT);
                }
                return c;
            }
        };
        for (int i = 0; i < table.getColumnCount(); i++) table.getColumnModel().getColumn(i).setCellRenderer(renderer);
        widths(table, 70, 90, 120, 120, 260, 120, 200);
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = table.rowAtPoint(e.getPoint());
                if (e.getClickCount() == 2 && row >= 0) onOpenPayment.accept(payments.get(row).getPaymentId());
            }
        });
        JScrollPane sp = scroll(table, 12);
        sp.setPreferredSize(new Dimension(Math.max(sp.getPreferredSize().width, 980), sp.getPreferredSize().height));
        return sp;
    }
}
