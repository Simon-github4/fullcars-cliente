package Utils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.io.image.ImageDataFactory;
import com.itextpdf.kernel.colors.Color;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.borders.Border;
import com.itextpdf.layout.borders.SolidBorder;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Image;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.HorizontalAlignment;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import com.itextpdf.layout.properties.VerticalAlignment;

import dtos.PaymentApplicationResponse;
import dtos.PaymentApplicationResponse.MethodApplication;
import dtos.PaymentApplicationResponse.SaleApplication;

/**
 * Comprobante de un pago en PDF para mandarle al cliente: cuanto se recibio, como, y a que ventas se aplico con el
 * saldo anterior y el que quedo en cada una. No es un comprobante fiscal.
 */
public class PdfComprobantePagoUtils {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Color AZUL = new DeviceRgb(12, 81, 169);
    private static final Color VERDE = new DeviceRgb(46, 125, 50);
    private static final Color NARANJA = new DeviceRgb(191, 90, 0);
    private static final Color VIOLETA = new DeviceRgb(106, 27, 154);
    private static final Color GRIS = new DeviceRgb(108, 117, 125);
    private static final Color GRIS_CLARO = new DeviceRgb(244, 246, 249);
    private static final Color BORDE = new DeviceRgb(222, 226, 230);

    public static byte[] generar(PaymentApplicationResponse r) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        PdfDocument pdf = new PdfDocument(new PdfWriter(baos));
        Document document = new Document(pdf, PageSize.A4, false);
        document.setMargins(36, 36, 48, 36);

        PdfFont regular = PdfFontFactory.createFont(StandardFonts.HELVETICA);
        PdfFont bold = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD);
        document.setFont(regular).setFontSize(9);

        encabezado(document, bold, r);
        datosCliente(document, bold, r);
        resumen(document, bold, r);
        formaDePago(document, bold, r.getMethods() != null ? r.getMethods() : List.of());
        ventas(document, bold, r.getSales() != null ? r.getSales() : List.of(), r.isCustomerEsCompania());
        if (notBlank(r.getDescription())) {
            document.add(new Paragraph("Nota: " + r.getDescription()).setFontSize(9).setFontColor(GRIS).setMarginTop(10));
        }
        piePaginas(document, pdf);
        document.close();
        return baos.toByteArray();
    }

    // ------------------------------------------------------------------------------------------ secciones

    private static void encabezado(Document document, PdfFont bold, PaymentApplicationResponse r) throws IOException {
        Table header = new Table(UnitValue.createPercentArray(new float[] { 45, 55 })).useAllAvailableWidth();
        Cell logoCell = new Cell().setBorder(Border.NO_BORDER).setVerticalAlignment(VerticalAlignment.MIDDLE);
        try (InputStream is = PdfComprobantePagoUtils.class.getResourceAsStream(PdfRemitosUtils.LOGO_PATH)) {
            if (is != null) logoCell.add(new Image(ImageDataFactory.create(is.readAllBytes())).scaleToFit(120, 85));
        }
        header.addCell(logoCell);

        Cell right = new Cell().setBorder(Border.NO_BORDER).setTextAlignment(TextAlignment.RIGHT)
                .setVerticalAlignment(VerticalAlignment.MIDDLE);
        right.add(new Paragraph("COMPROBANTE DE PAGO").setFont(bold).setFontSize(18).setFontColor(AZUL));
        right.add(new Paragraph("Pago N° " + r.getPaymentId()).setFont(bold).setFontSize(12).setMarginTop(2));
        right.add(new Paragraph(PdfRemitosUtils.ADDRESS + " - " + PdfRemitosUtils.PHONE + "\n" + PdfRemitosUtils.LOCATION)
                .setFontSize(9).setFontColor(GRIS).setMarginTop(2));
        right.add(new Paragraph("Fecha del pago: " + (r.getDate() != null ? r.getDate().format(DATE) : "-"))
                .setFontSize(9).setMarginTop(6));
        header.addCell(right);
        document.add(header);
    }

    private static void datosCliente(Document document, PdfFont bold, PaymentApplicationResponse r) {
        Table box = new Table(UnitValue.createPercentArray(new float[] { 18, 82 })).useAllAvailableWidth()
                .setMarginTop(12).setBackgroundColor(GRIS_CLARO).setBorder(new SolidBorder(BORDE, 0.8f));
        fila(box, bold, "Cliente", nvl(r.getCustomerName()));
        if (notBlank(r.getCustomerCuit())) fila(box, bold, "CUIT", r.getCustomerCuit());
        else if (notBlank(r.getCustomerDni())) fila(box, bold, "DNI", r.getCustomerDni());
        if (notBlank(r.getCustomerAddress())) fila(box, bold, "Domicilio", r.getCustomerAddress());
        document.add(box);
    }

    private static void fila(Table t, PdfFont bold, String label, String value) {
        t.addCell(new Cell().setBorder(Border.NO_BORDER).setPaddingLeft(8).add(new Paragraph(label + ":").setFont(bold).setFontSize(10)));
        t.addCell(new Cell().setBorder(Border.NO_BORDER).add(new Paragraph(value).setFontSize(10)));
    }

    /** Cuadre: recibido + credito = aplicado + saldo a favor (+ sin aplicar). */
    private static void resumen(Document document, PdfFont bold, PaymentApplicationResponse r) {
        BigDecimal cash = nz(r.getCashReceived());
        BigDecimal credit = nz(r.getCreditUsed());
        BigDecimal generated = nz(r.getCreditGenerated());
        BigDecimal unapplied = nz(r.getUnapplied());

        document.add(new Paragraph()
                .add("Recibimos de ").add(new com.itextpdf.layout.element.Text(nvl(r.getCustomerName())).setFont(bold))
                .add(" la suma de ").add(new com.itextpdf.layout.element.Text(money(cash)).setFont(bold))
                .add(credit.signum() > 0 ? ", y se aplicó crédito a favor por " + money(credit) : "")
                .add(", según el detalle siguiente.")
                .setFontSize(10).setMarginTop(14));

        Table b = new Table(UnitValue.createPercentArray(new float[] { 62, 38 })).setWidth(UnitValue.createPercentValue(50))
                .setHorizontalAlignment(HorizontalAlignment.RIGHT).setMarginTop(8).setBorder(new SolidBorder(BORDE, 0.8f));
        b.setKeepTogether(true);
        b.addCell(new Cell(1, 2).setBorder(Border.NO_BORDER).setBackgroundColor(GRIS_CLARO)
                .add(new Paragraph("RESUMEN DEL PAGO").setFont(bold).setFontSize(9).setFontColor(GRIS)));
        resumenFila(b, "Dinero recibido", money(cash), DeviceRgb.BLACK, null);
        resumenFila(b, "Crédito a favor usado", money(credit), credit.signum() > 0 ? VIOLETA : GRIS, null);
        resumenFila(b, "Aplicado a ventas", money(r.getAppliedToSales()), AZUL, bold);
        if (generated.signum() > 0) resumenFila(b, "Saldo a favor generado", money(generated), VERDE, bold);
        if (unapplied.signum() != 0) resumenFila(b, "Sin aplicar a ventas", money(unapplied), NARANJA, bold);
        document.add(b);
    }

    private static void resumenFila(Table b, String label, String value, Color color, PdfFont font) {
        b.addCell(new Cell().setBorder(Border.NO_BORDER).add(new Paragraph(label).setFontSize(10)));
        Paragraph p = new Paragraph(value).setFontSize(10).setFontColor(color);
        if (font != null) p.setFont(font);
        b.addCell(new Cell().setBorder(Border.NO_BORDER).setTextAlignment(TextAlignment.RIGHT).add(p));
    }

    private static void formaDePago(Document document, PdfFont bold, List<MethodApplication> methods) {
        document.add(new Paragraph("FORMA DE PAGO").setFont(bold).setFontSize(10).setFontColor(AZUL).setMarginTop(14));
        Table t = new Table(UnitValue.createPercentArray(new float[] { 28, 50, 22 })).useAllAvailableWidth();
        encabezados(t, bold, new String[] { "Método", "Referencia / origen", "Monto" }, 2);
        boolean zebra = false;
        for (MethodApplication m : methods) {
            Color bg = zebra ? GRIS_CLARO : DeviceRgb.WHITE;
            zebra = !zebra;
            String ref = notBlank(m.getReference()) ? m.getReference() : m.isCredit() ? "Crédito a favor del cliente" : "-";
            t.addCell(celda(m.isCredit() ? "Crédito a favor" : nvl(m.getMethod()), bg, TextAlignment.LEFT, m.isCredit() ? VIOLETA : null, null));
            t.addCell(celda(ref, bg, TextAlignment.LEFT, null, null));
            t.addCell(celda(money(m.getAmount()), bg, TextAlignment.RIGHT, null, bold));
        }
        document.add(t);
    }

    private static void ventas(Document document, PdfFont bold, List<SaleApplication> sales, boolean conSiniestro) {
        document.add(new Paragraph("APLICACIÓN A VENTAS").setFont(bold).setFontSize(10).setFontColor(AZUL).setMarginTop(14));
        String[] headers = conSiniestro
                ? new String[] { "Venta", "Fecha", "Comprobante", "Siniestro", "Total", "Saldo anterior", "Aplicado", "Saldo" }
                : new String[] { "Venta", "Fecha", "Comprobante", "Total", "Saldo anterior", "Aplicado", "Saldo" };
        float[] widths = conSiniestro
                ? new float[] { 6, 10, 22, 12, 12.5f, 12.5f, 12.5f, 12.5f }
                : new float[] { 8, 11, 25, 14, 14, 14, 14 };
        int firstAmount = conSiniestro ? 4 : 3;
        Table t = new Table(UnitValue.createPercentArray(widths)).useAllAvailableWidth();
        encabezados(t, bold, headers, firstAmount);

        if (sales.isEmpty()) {
            t.addCell(new Cell(1, headers.length).setBorder(new SolidBorder(BORDE, 0.5f)).setTextAlignment(TextAlignment.CENTER)
                    .add(new Paragraph("Este pago no quedó aplicado a ninguna venta").setFontColor(GRIS)));
        }
        BigDecimal total = BigDecimal.ZERO, before = BigDecimal.ZERO, applied = BigDecimal.ZERO, after = BigDecimal.ZERO;
        boolean zebra = false;
        for (SaleApplication s : sales) {
            Color bg = zebra ? GRIS_CLARO : DeviceRgb.WHITE;
            zebra = !zebra;
            BigDecimal saldo = nz(s.getBalanceAfter());
            t.addCell(celda(String.valueOf(s.getSaleId()), bg, TextAlignment.LEFT, null, null));
            t.addCell(celda(s.getDate() != null ? s.getDate().format(DATE) : "-", bg, TextAlignment.LEFT, null, null));
            t.addCell(celda(s.getComprobante() != null ? s.getComprobante() : "Sin facturar", bg, TextAlignment.LEFT, null, null)
                    .setFontSize(8)); // "Factura A 00003-00000123" en una sola linea
            if (conSiniestro) t.addCell(celda(notBlank(s.getSaleNumber()) ? s.getSaleNumber() : "Particular", bg, TextAlignment.LEFT, null, null));
            t.addCell(celda(money(s.getTotal()), bg, TextAlignment.RIGHT, null, null));
            t.addCell(celda(money(s.getBalanceBefore()), bg, TextAlignment.RIGHT, null, null));
            t.addCell(celda(money(s.getApplied()), bg, TextAlignment.RIGHT, null, bold));
            t.addCell(celda(money(saldo), bg, TextAlignment.RIGHT, saldo.signum() > 0 ? NARANJA : VERDE, bold));
            total = total.add(nz(s.getTotal()));
            before = before.add(nz(s.getBalanceBefore()));
            applied = applied.add(nz(s.getApplied()));
            after = after.add(saldo.max(BigDecimal.ZERO));
        }
        document.add(t);
        if (sales.isEmpty()) return;

        // Totales en un recuadro aparte (como el resumen): montos de millones sin cortar linea y nunca partido.
        Table b = new Table(UnitValue.createPercentArray(new float[] { 62, 38 })).setWidth(UnitValue.createPercentValue(50))
                .setHorizontalAlignment(HorizontalAlignment.RIGHT).setMarginTop(10).setBorder(new SolidBorder(BORDE, 0.8f));
        b.setKeepTogether(true);
        b.addCell(new Cell(1, 2).setBorder(Border.NO_BORDER).setBackgroundColor(GRIS_CLARO)
                .add(new Paragraph("TOTALES DE LAS " + sales.size() + " VENTAS").setFont(bold).setFontSize(9).setFontColor(GRIS)));
        resumenFila(b, "Total de las ventas", money(total), DeviceRgb.BLACK, null);
        resumenFila(b, "Debían antes de este pago", money(before), DeviceRgb.BLACK, null);
        resumenFila(b, "Aplicado por este pago", money(applied), AZUL, bold);
        resumenFila(b, after.signum() > 0 ? "Quedaron debiendo" : "Quedaron saldadas", money(after),
                after.signum() > 0 ? NARANJA : VERDE, bold);
        document.add(b);
    }

    private static void encabezados(Table t, PdfFont bold, String[] headers, int firstAmountCol) {
        for (int i = 0; i < headers.length; i++) {
            t.addHeaderCell(new Cell().setBackgroundColor(AZUL).setBorder(new SolidBorder(AZUL, 0.5f))
                    .setTextAlignment(i >= firstAmountCol ? TextAlignment.RIGHT : TextAlignment.LEFT)
                    .add(new Paragraph(headers[i]).setFont(bold).setFontColor(DeviceRgb.WHITE).setFontSize(9)));
        }
    }

    private static Cell celda(String text, Color bg, TextAlignment align, Color color, PdfFont font) {
        Paragraph p = new Paragraph(text).setFontSize(9);
        if (color != null) p.setFontColor(color);
        if (font != null) p.setFont(font);
        return new Cell().setBackgroundColor(bg).setBorder(Border.NO_BORDER)
                .setBorderBottom(new SolidBorder(BORDE, 0.5f)).setTextAlignment(align).add(p);
    }

    private static void piePaginas(Document document, PdfDocument pdf) {
        int n = pdf.getNumberOfPages();
        String generado = "Documento no válido como factura · Generado el "
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
        for (int i = 1; i <= n; i++) {
            float y = 24;
            document.showTextAligned(new Paragraph(generado).setFontSize(8).setFontColor(GRIS),
                    36, y, i, TextAlignment.LEFT, VerticalAlignment.BOTTOM, 0);
            document.showTextAligned(new Paragraph("Página " + i + " de " + n).setFontSize(8).setFontColor(GRIS),
                    pdf.getPage(i).getPageSize().getWidth() - 36, y, i, TextAlignment.RIGHT, VerticalAlignment.BOTTOM, 0);
        }
    }

    // ------------------------------------------------------------------------------------------ helpers

    /** "$ 1.234,50" / "-$ 1.234,50", siempre con 2 decimales. */
    static String money(BigDecimal v) {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-AR"));
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        BigDecimal x = nz(v).setScale(2, RoundingMode.HALF_UP);
        return (x.signum() < 0 ? "-$ " : "$ ") + f.format(x.abs());
    }

    private static BigDecimal nz(BigDecimal v) { return v != null ? v : BigDecimal.ZERO; }
    private static boolean notBlank(String s) { return s != null && s.codePoints().anyMatch(Character::isLetterOrDigit); }
    private static String nvl(String s) { return s != null ? s : "-"; }
}
