package bg.assetmanager.service.procurement;

import bg.assetmanager.domain.procurement.ProcurementOffer;
import bg.assetmanager.domain.procurement.PurchaseOrder;
import bg.assetmanager.domain.request.ResourceRequest;
import com.itextpdf.kernel.colors.ColorConstants;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.borders.SolidBorder;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import com.itextpdf.layout.properties.VerticalAlignment;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Component
public class PurchaseOrderPdfGenerator {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DeviceRgb PRIMARY    = new DeviceRgb(0x1e, 0x40, 0xaf); // blue-800
    private static final DeviceRgb HEADER_BG  = new DeviceRgb(0xef, 0xf2, 0xff); // indigo-50
    private static final DeviceRgb ROW_ALT    = new DeviceRgb(0xf8, 0xf9, 0xff);
    private static final DeviceRgb BORDER_CLR = new DeviceRgb(0xd1, 0xd5, 0xe0);

    /** Called from ProcurementService — passes all offers for the linked request so we can render the comparison. */
    public byte[] generate(PurchaseOrder order, List<ProcurementOffer> allOffersForRequest) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            PdfDocument pdf = new PdfDocument(new PdfWriter(out));
            Document doc = new Document(pdf, PageSize.A4);
            doc.setMargins(45, 45, 45, 45);

            PdfFont bold, regular, italic;
            try {
                bold    = PdfFontFactory.createFont("fonts/Arial-Bold.ttf", com.itextpdf.io.font.PdfEncodings.IDENTITY_H);
                regular = PdfFontFactory.createFont("fonts/Arial.ttf", com.itextpdf.io.font.PdfEncodings.IDENTITY_H);
                italic  = PdfFontFactory.createFont("fonts/Arial-Italic.ttf", com.itextpdf.io.font.PdfEncodings.IDENTITY_H);
            } catch (IOException e) {
                throw new RuntimeException("Cannot load PDF fonts", e);
            }

            // ── Header bar ───────────────────────────────────────────────────
            Table header = new Table(UnitValue.createPercentArray(new float[]{70, 30}))
                .useAllAvailableWidth().setMarginBottom(0);

            Cell titleCell = new Cell().add(
                    new Paragraph("ДОКЛАД ЗА ЗАКУПУВАНЕ")
                        .setFont(bold).setFontSize(16).setFontColor(ColorConstants.WHITE).setMargin(0))
                .setBackgroundColor(PRIMARY).setPadding(12)
                .setBorder(null);
            if (order.getOrderReference() != null) {
                titleCell.add(new Paragraph("Референция: " + order.getOrderReference())
                    .setFont(regular).setFontSize(9).setFontColor(ColorConstants.WHITE).setMarginTop(2));
            }
            header.addCell(titleCell);

            String statusLabel = order.getStatus().name().replace('_', ' ');
            header.addCell(new Cell()
                .add(new Paragraph("СТАТУС").setFont(bold).setFontSize(7).setFontColor(ColorConstants.WHITE))
                .add(new Paragraph(statusLabel).setFont(bold).setFontSize(11).setFontColor(ColorConstants.WHITE))
                .add(new Paragraph("Дата: " + formatDate(order.getCreatedAt()))
                    .setFont(regular).setFontSize(8).setFontColor(ColorConstants.WHITE))
                .setBackgroundColor(PRIMARY).setPadding(12).setTextAlignment(TextAlignment.RIGHT).setBorder(null));
            doc.add(header);

            // thin accent line
            doc.add(new Table(1).useAllAvailableWidth()
                .addCell(new Cell().setHeight(3).setBackgroundColor(new DeviceRgb(0x60, 0x82, 0xf0)).setBorder(null))
                .setMarginBottom(18));

            // ── Section 1: Original request ──────────────────────────────────
            ResourceRequest req = order.getResourceRequest();
            if (req != null) {
                sectionTitle(doc, bold, "1. Първоначална необходимост");

                Table t = infoTable();
                addInfoRow(t, "Цел / Описание:", req.getPurpose(), bold, regular, true);
                if (req.getDepartment() != null)
                    addInfoRow(t, "Катедра / Отдел:", req.getDepartment(), bold, regular, false);
                if (req.getRequester() != null)
                    addInfoRow(t, "Заявено от:", req.getRequester().getUsername(), bold, regular, true);
                if (req.getPriority() != null)
                    addInfoRow(t, "Приоритет:", req.getPriority().name(), bold, regular, false);
                if (req.getJustification() != null)
                    addInfoRow(t, "Мотивация:", req.getJustification(), bold, regular, true);
                doc.add(t);

                // technical requirements sub-table
                boolean hasSpecs = req.getRequiredCpu() != null || req.getRequiredRamGb() != null
                    || req.getRequiredDiskGb() != null || req.getExpectedUsers() != null;
                if (hasSpecs) {
                    doc.add(new Paragraph("Технически изисквания:")
                        .setFont(bold).setFontSize(10).setMarginTop(6).setMarginBottom(4));
                    Table specs = new Table(UnitValue.createPercentArray(new float[]{25, 25, 25, 25}))
                        .useAllAvailableWidth().setMarginBottom(14);
                    for (String h : new String[]{"CPU (ядра)", "RAM (GB)", "Диск (GB)", "Потребители"}) {
                        specs.addHeaderCell(headerCell(h, bold));
                    }
                    specs.addCell(dataCell(req.getRequiredCpu()    != null ? req.getRequiredCpu()    + " cores" : "—", regular, false));
                    specs.addCell(dataCell(req.getRequiredRamGb()  != null ? req.getRequiredRamGb()  + " GB"    : "—", regular, false));
                    specs.addCell(dataCell(req.getRequiredDiskGb() != null ? req.getRequiredDiskGb() + " GB"    : "—", regular, false));
                    specs.addCell(dataCell(req.getExpectedUsers()  != null ? req.getExpectedUsers()  + " бр."   : "—", regular, false));
                    doc.add(specs);
                }
            }

            // ── Section 2: Offer comparison ──────────────────────────────────
            if (allOffersForRequest != null && !allOffersForRequest.isEmpty()) {
                sectionTitle(doc, bold, "2. Разгледани оферти");

                Table t = new Table(UnitValue.createPercentArray(new float[]{22, 22, 15, 15, 14, 12}))
                    .useAllAvailableWidth().setMarginBottom(14);
                for (String h : new String[]{"Доставчик", "Продукт", "Единична цена", "С ДДС", "Валидност", "Избрана"}) {
                    t.addHeaderCell(headerCell(h, bold));
                }
                boolean alt = false;
                for (ProcurementOffer o : allOffersForRequest) {
                    boolean chosen = order.getSelectedOffer() != null && order.getSelectedOffer().getId().equals(o.getId());
                    PdfFont rowFont = chosen ? bold : regular;
                    t.addCell(dataCell(o.getSupplier().getName(), rowFont, alt));
                    t.addCell(dataCell(o.getProductName() + (o.getModel() != null ? " " + o.getModel() : ""), rowFont, alt));
                    t.addCell(dataCell(formatPrice(o.getUnitPriceExclVat()), rowFont, alt));
                    t.addCell(dataCell(formatPrice(o.totalPriceInclVat()), rowFont, alt));
                    t.addCell(dataCell(o.getOfferValidUntil() != null ? o.getOfferValidUntil().format(DATE_FMT) : "—", rowFont, alt));
                    t.addCell(dataCell(chosen ? "✓" : "", bold, alt)
                        .setTextAlignment(TextAlignment.CENTER)
                        .setFontColor(chosen ? PRIMARY : ColorConstants.BLACK));
                    alt = !alt;
                }
                doc.add(t);
            }

            // ── Section 3: Selected offer detail ─────────────────────────────
            ProcurementOffer offer = order.getSelectedOffer();
            int sectionNum = (allOffersForRequest != null && !allOffersForRequest.isEmpty()) ? 3 : 2;
            if (offer != null) {
                sectionTitle(doc, bold, sectionNum + ". Избрана оферта — детайли");
                sectionNum++;

                Table t = infoTable();
                addInfoRow(t, "Доставчик:", offer.getSupplier().getName(), bold, regular, false);
                if (offer.getSupplier().getContactName() != null)
                    addInfoRow(t, "Контактно лице:", offer.getSupplier().getContactName(), bold, regular, true);
                if (offer.getSupplier().getEmail() != null)
                    addInfoRow(t, "Имейл:", offer.getSupplier().getEmail(), bold, regular, false);
                addInfoRow(t, "Продукт:", offer.getProductName(), bold, regular, true);
                if (offer.getManufacturer() != null)
                    addInfoRow(t, "Производител / Модел:",
                        offer.getManufacturer() + (offer.getModel() != null ? " " + offer.getModel() : ""), bold, regular, false);
                if (offer.getSpecs() != null)
                    addInfoRow(t, "Технически характеристики:", offer.getSpecs(), bold, regular, true);
                addInfoRow(t, "Единична цена (без ДДС):", formatPrice(offer.getUnitPriceExclVat()) + " лв.", bold, regular, false);
                addInfoRow(t, "ДДС:", offer.getVatRate() + "%", bold, regular, true);
                addInfoRow(t, "Обща цена (с ДДС):", formatPrice(offer.totalPriceInclVat()) + " лв.", bold, regular, false);
                if (offer.getOfferValidUntil() != null)
                    addInfoRow(t, "Оферта валидна до:", offer.getOfferValidUntil().format(DATE_FMT), bold, regular, true);
                doc.add(t);
            }

            // ── Section 4: Order summary ──────────────────────────────────────
            sectionTitle(doc, bold, sectionNum + ". Поръчка");
            sectionNum++;

            Table t = infoTable();
            if (order.getTotalPriceExclVat() != null)
                addInfoRow(t, "Обща сума (без ДДС):", formatPrice(order.getTotalPriceExclVat()) + " лв.", bold, regular, false);
            if (order.getBudgetLine() != null)
                addInfoRow(t, "Бюджетна линия:", order.getBudgetLine(), bold, regular, true);
            if (order.getExpectedDeliveryDate() != null)
                addInfoRow(t, "Очаквана доставка:", order.getExpectedDeliveryDate().format(DATE_FMT), bold, regular, false);
            if (order.getCreatedBy() != null)
                addInfoRow(t, "Изготвил:", order.getCreatedBy().getUsername(), bold, regular, true);
            doc.add(t);

            // ── Section 5: Selection rationale ───────────────────────────────
            if (order.getSelectionRationale() != null) {
                sectionTitle(doc, bold, sectionNum + ". Мотивация за избор");
                sectionNum++;
                doc.add(new Paragraph(order.getSelectionRationale())
                    .setFont(regular).setFontSize(10).setMarginBottom(14)
                    .setBorder(new SolidBorder(BORDER_CLR, 1))
                    .setPadding(10).setBackgroundColor(ROW_ALT));
            }

            // ── Section 6: Approval history ───────────────────────────────────
            if (order.getApprovalHistory() != null && !order.getApprovalHistory().equals("[]")) {
                sectionTitle(doc, bold, sectionNum + ". История на одобренията");
                try {
                    com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                    List<java.util.Map<String, Object>> history = mapper.readValue(
                        order.getApprovalHistory(),
                        new com.fasterxml.jackson.core.type.TypeReference<>() {});

                    Table ht = new Table(UnitValue.createPercentArray(new float[]{28, 20, 20, 32}))
                        .useAllAvailableWidth().setMarginBottom(14);
                    for (String h : new String[]{"Дата", "Потребител", "Действие", "Коментар"}) {
                        ht.addHeaderCell(headerCell(h, bold));
                    }
                    boolean alt2 = false;
                    for (java.util.Map<String, Object> entry : history) {
                        String ts = java.util.Objects.toString(entry.get("timestamp"), "");
                        if (ts.length() > 10) ts = ts.substring(0, 10);
                        ht.addCell(dataCell(ts, regular, alt2));
                        ht.addCell(dataCell(java.util.Objects.toString(entry.get("actor"), "—"), regular, alt2));
                        ht.addCell(dataCell(java.util.Objects.toString(entry.get("action"), "—").replace('_', ' '), regular, alt2));
                        ht.addCell(dataCell(java.util.Objects.toString(entry.get("comment"), ""), italic, alt2));
                        alt2 = !alt2;
                    }
                    doc.add(ht);
                } catch (Exception e) {
                    doc.add(new Paragraph("(Грешка при четене на историята: " + e.getMessage() + ")")
                        .setFont(italic).setFontSize(9).setFontColor(ColorConstants.GRAY).setMarginBottom(14));
                }
            }

            // ── Notes ─────────────────────────────────────────────────────────
            if (order.getNotes() != null) {
                sectionTitle(doc, bold, "Бележки");
                doc.add(new Paragraph(order.getNotes())
                    .setFont(italic).setFontSize(10).setMarginBottom(14));
            }

            // ── Footer ────────────────────────────────────────────────────────
            doc.add(new Paragraph("Генерирано от AssetManager · " + LocalDate.now().format(DATE_FMT))
                .setFont(regular).setFontSize(8).setFontColor(ColorConstants.GRAY)
                .setTextAlignment(TextAlignment.RIGHT).setMarginTop(10));

            doc.close();
            return out.toByteArray();

        } catch (Exception e) {
            throw new RuntimeException("PDF generation failed", e);
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private void sectionTitle(Document doc, PdfFont bold, String title) {
        doc.add(new Paragraph(title)
            .setFont(bold).setFontSize(11).setFontColor(PRIMARY)
            .setBorderBottom(new SolidBorder(PRIMARY, 1))
            .setMarginBottom(6).setMarginTop(4).setPaddingBottom(3));
    }

    private Table infoTable() {
        return new Table(UnitValue.createPercentArray(new float[]{35, 65}))
            .useAllAvailableWidth().setMarginBottom(10);
    }

    private void addInfoRow(Table table, String label, String value,
                            PdfFont bold, PdfFont regular, boolean alt) {
        com.itextpdf.kernel.colors.Color bg = alt ? ROW_ALT : ColorConstants.WHITE;
        table.addCell(new Cell()
            .add(new Paragraph(label).setFont(bold).setFontSize(9).setMargin(0))
            .setBackgroundColor(bg).setPadding(5)
            .setBorder(new SolidBorder(BORDER_CLR, 0.5f)));
        table.addCell(new Cell()
            .add(new Paragraph(value != null ? value : "—").setFont(regular).setFontSize(9).setMargin(0))
            .setBackgroundColor(bg).setPadding(5)
            .setBorder(new SolidBorder(BORDER_CLR, 0.5f)));
    }

    private Cell headerCell(String text, PdfFont bold) {
        return new Cell()
            .add(new Paragraph(text).setFont(bold).setFontSize(9).setMargin(0).setFontColor(ColorConstants.WHITE))
            .setBackgroundColor(PRIMARY).setPadding(6)
            .setBorder(new SolidBorder(PRIMARY, 1))
            .setVerticalAlignment(VerticalAlignment.MIDDLE);
    }

    private Cell dataCell(String text, PdfFont font, boolean alt) {
        com.itextpdf.kernel.colors.Color bg = alt ? ROW_ALT : ColorConstants.WHITE;
        return new Cell()
            .add(new Paragraph(text != null ? text : "—").setFont(font).setFontSize(9).setMargin(0))
            .setBackgroundColor(bg).setPadding(5)
            .setBorder(new SolidBorder(BORDER_CLR, 0.5f));
    }

    private String formatPrice(BigDecimal value) {
        if (value == null) return "—";
        return String.format("%,.2f", value);
    }

    private String formatDate(java.time.Instant instant) {
        if (instant == null) return "—";
        return instant.atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(DATE_FMT);
    }
}
