package views.components;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.UIManager;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;

import dtos.PaymentApplicationResponse.Part;

/** Piezas visuales compartidas por el detalle de un pago y los pagos de una venta. */
final class TrackingUi {

    static final Color GREEN = new Color(46, 125, 50);
    static final Color GREEN_BG = new Color(232, 245, 233);
    static final Color AMBER = new Color(191, 90, 0);
    static final Color AMBER_BG = new Color(255, 243, 224);
    static final Color BLUE = LightTheme.COLOR_AZUL_FIRME;
    static final Color PURPLE = new Color(106, 27, 154);
    static final Color TEXT = new Color(33, 37, 41);
    static final Color MUTED = new Color(108, 117, 125);
    static final Color BACKGROUND = new Color(244, 246, 249);
    static final Color CARD = Color.WHITE;
    static final Color BORDER = new Color(222, 226, 230);
    static final Color HEADER_BG = new Color(233, 238, 245);

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private TrackingUi() {}

    /** Banda azul de arriba: titulo, subtitulo y una linea de datos. */
    static JPanel header(String title, String subtitle, String meta) {
        JPanel header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.setBackground(BLUE);
        header.setBorder(BorderFactory.createEmptyBorder(14, 20, 14, 20));

        JLabel t = new JLabel(title);
        t.setFont(baseFont().deriveFont(Font.BOLD, 21f));
        t.setForeground(Color.WHITE);
        header.add(t);
        if (subtitle != null && !subtitle.isBlank()) {
            JLabel s = new JLabel(subtitle);
            s.setFont(baseFont().deriveFont(Font.BOLD, 15f));
            s.setForeground(new Color(255, 255, 255, 235));
            header.add(Box.createVerticalStrut(2));
            header.add(s);
        }
        if (meta != null && !meta.isBlank()) {
            JLabel m = new JLabel(meta);
            m.setFont(baseFont().deriveFont(13f));
            m.setForeground(new Color(255, 255, 255, 215));
            header.add(Box.createVerticalStrut(4));
            header.add(m);
        }
        return header;
    }

    static JPanel kpiCard(String caption, String value, Color color) {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(CARD);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(4, 0, 0, 0, color),
                        BorderFactory.createMatteBorder(0, 1, 1, 1, BORDER)),
                BorderFactory.createEmptyBorder(8, 12, 10, 12)));
        JLabel c = new JLabel(caption);
        c.setFont(baseFont().deriveFont(Font.BOLD, 11f));
        c.setForeground(MUTED);
        JLabel v = new JLabel(value);
        v.setFont(baseFont().deriveFont(Font.BOLD, 19f));
        v.setForeground(color);
        card.add(c);
        card.add(Box.createVerticalStrut(3));
        card.add(v);
        return card;
    }

    static JLabel sectionTitle(String text) {
        JLabel label = new JLabel(text);
        label.setFont(baseFont().deriveFont(Font.BOLD, 12f));
        label.setForeground(MUTED);
        return label;
    }

    /** Franja de aviso o confirmacion. */
    static JPanel strip(String text, Color fg, Color bg) {
        JPanel strip = new JPanel(new BorderLayout());
        strip.setBackground(bg);
        strip.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 4, 0, 0, fg),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        JLabel l = new JLabel("<html>" + text + "</html>");
        l.setFont(baseFont().deriveFont(13f));
        l.setForeground(fg.darker());
        strip.add(l, BorderLayout.CENTER);
        return strip;
    }

    /** Modelo de tabla de solo lectura. */
    static DefaultTableModel readOnlyModel(Object[] columns) {
        return new DefaultTableModel(columns, 0) {
            private static final long serialVersionUID = 1L;
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    static void styleTable(JTable table) {
        table.setRowHeight(26);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(true);
        table.setGridColor(BORDER);
        table.setFillsViewportHeight(true);
        table.setAutoCreateRowSorter(false);
        table.getTableHeader().setReorderingAllowed(false);
        JTableHeader h = table.getTableHeader();
        h.setFont(baseFont().deriveFont(Font.BOLD, 12f));
        h.setBackground(HEADER_BG);
        h.setForeground(TEXT);
    }

    /** Tabla con scroll que muestra hasta maxRows filas sin scrollear. */
    static JScrollPane scroll(JTable table, int maxRows) {
        JScrollPane sp = new JScrollPane(table);
        sp.setBorder(BorderFactory.createLineBorder(BORDER));
        int rows = Math.max(1, Math.min(table.getRowCount(), maxRows));
        int height = table.getTableHeader().getPreferredSize().height + rows * table.getRowHeight() + 3;
        sp.setPreferredSize(new Dimension(table.getPreferredSize().width, height));
        return sp;
    }

    static void widths(JTable table, int... widths) {
        for (int i = 0; i < widths.length && i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
    }

    static String money(BigDecimal v) {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-AR"));
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        BigDecimal x = nz(v).setScale(2, RoundingMode.HALF_UP);
        return (x.signum() < 0 ? "-$ " : "$ ") + f.format(x.abs());
    }

    static String date(LocalDate d) {
        return d != null ? d.format(DATE) : "-";
    }

    static BigDecimal nz(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }

    static boolean notBlank(String s) {
        return s != null && s.codePoints().anyMatch(Character::isLetterOrDigit);
    }

    static String methodLabel(String method, boolean credit) {
        return credit ? "Crédito a favor" : (method != null ? method : "-");
    }

    /**
     * Metodos con los que se cubrio, sin montos (van en el tooltip): "Transferencia", "Transferencia + Crédito a favor",
     * "Transferencia (5) + Cheque" si hubo varias del mismo metodo.
     */
    static String partsText(List<Part> parts) {
        if (parts == null || parts.isEmpty()) return "-";
        java.util.Map<String, Integer> count = new java.util.LinkedHashMap<>();
        for (Part p : parts) count.merge(methodLabel(p.getMethod(), p.isCredit()), 1, Integer::sum);
        List<String> out = new ArrayList<>();
        count.forEach((method, n) -> out.add(n > 1 ? method + " (" + n + ")" : method));
        return String.join(" + ", out);
    }

    /** Detalle de las partes con referencia, en HTML (una por linea) para tooltips. */
    static String partsDetail(List<Part> parts) {
        if (parts == null || parts.isEmpty()) return "-";
        List<String> out = new ArrayList<>();
        for (Part p : parts) {
            String ref = notBlank(p.getReference()) ? " (" + p.getReference() + ")" : "";
            out.add(escape(methodLabel(p.getMethod(), p.isCredit()) + ref) + ": " + money(p.getAmount()));
        }
        return String.join("<br>", out);
    }

    static String escape(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    static <T extends JComponent> T alignLeft(T component) {
        component.setAlignmentX(Component.LEFT_ALIGNMENT);
        component.setMaximumSize(new Dimension(Integer.MAX_VALUE, component.getPreferredSize().height));
        return component;
    }

    static Font baseFont() {
        Font f = UIManager.getFont("Label.font");
        return f != null ? f : new Font(Font.SANS_SERIF, Font.PLAIN, 14);
    }

    static Window activeWindow() {
        return KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
    }
}
