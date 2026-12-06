package eu.snaketech.faktur4j.pdf.render;

import static eu.snaketech.faktur4j.pdf.render.PdfCanvas.CONTENT_WIDTH;
import static eu.snaketech.faktur4j.pdf.render.PdfCanvas.LEFT;
import static eu.snaketech.faktur4j.pdf.render.PdfCanvas.PAGE_HEIGHT;
import static eu.snaketech.faktur4j.pdf.render.PdfCanvas.RIGHT;
import static eu.snaketech.faktur4j.pdf.render.PdfCanvas.mm;

import eu.snaketech.faktur4j.core.model.AdditionalDocument;
import eu.snaketech.faktur4j.core.model.Buyer;
import eu.snaketech.faktur4j.core.model.Contact;
import eu.snaketech.faktur4j.core.model.CreditTransfer;
import eu.snaketech.faktur4j.core.model.DeliveryInformation;
import eu.snaketech.faktur4j.core.model.DirectDebit;
import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.DocumentTotals;
import eu.snaketech.faktur4j.core.model.ElectronicAddress;
import eu.snaketech.faktur4j.core.model.Identifier;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.InvoiceNote;
import eu.snaketech.faktur4j.core.model.ItemAttribute;
import eu.snaketech.faktur4j.core.model.ItemClassification;
import eu.snaketech.faktur4j.core.model.ItemInformation;
import eu.snaketech.faktur4j.core.model.LineAllowanceCharge;
import eu.snaketech.faktur4j.core.model.LineSubtype;
import eu.snaketech.faktur4j.core.model.LogisticsServiceCharge;
import eu.snaketech.faktur4j.core.model.Payee;
import eu.snaketech.faktur4j.core.model.PaymentInstructions;
import eu.snaketech.faktur4j.core.model.PostalAddress;
import eu.snaketech.faktur4j.core.model.PrecedingInvoiceReference;
import eu.snaketech.faktur4j.core.model.PriceDetails;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.SellerTaxRepresentative;
import eu.snaketech.faktur4j.core.model.SubInvoiceLines;
import eu.snaketech.faktur4j.core.model.ThirdPartyPayment;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.DecimalValue;
import eu.snaketech.faktur4j.core.types.Percentage;
import eu.snaketech.faktur4j.pdf.render.PdfCanvas.Style;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

/**
 * Lays an invoice out on pages: letterhead, address and reference block, the lines, the totals,
 * the payment details and a footer with the details of the seller on every page.
 *
 * <p>Every business term of the invoice that is set is shown, so that the page tells the same as
 * the XML it is embedded with.
 */
final class InvoiceLayout {

    private static final Style BODY = new Style(9f, false, 0f);
    private static final Style BODY_BOLD = new Style(9f, true, 0f);
    private static final Style ADDRESS = new Style(10f, false, 0f);
    private static final Style SMALL = new Style(7.5f, false, 0.2f);
    private static final Style LABEL = new Style(7.5f, false, 0.4f);
    private static final Style COLUMN = new Style(7.5f, true, 0.2f);
    private static final Style TITLE = new Style(15f, true, 0f);
    private static final Style LETTERHEAD = new Style(12f, true, 0f);
    private static final Style TOTAL = new Style(10.5f, true, 0f);
    private static final Style FOOTER = new Style(6.8f, false, 0.35f);

    private static final float RULE = 0.5f;
    private static final float THIN_RULE = 0.25f;
    private static final float RULE_GRAY = 0.55f;
    private static final float GAP = mm(2);
    private static final float SECTION_GAP = mm(6);

    // The address field sits where the window of a C5/6 or DL envelope shows it.
    private static final float ADDRESS_TOP = PAGE_HEIGHT - mm(45);
    private static final float ADDRESS_WIDTH = mm(82);
    /** More lines than any real address has; only text without sense is longer and is cut. */
    private static final int ADDRESS_LINES = 30;
    private static final float INFO_LEFT = LEFT + mm(92);
    private static final float INFO_LABEL_WIDTH = mm(33);
    private static final float LOGO_WIDTH = mm(60);
    private static final float LOGO_HEIGHT = mm(22);

    // The columns of the line table, as distances of their edges from the left margin.
    private static final float POSITION_LEFT = LEFT;
    private static final float DESCRIPTION_LEFT = LEFT + mm(10);
    private static final float DESCRIPTION_WIDTH = mm(64);
    private static final float QUANTITY_RIGHT = LEFT + mm(92);
    private static final float UNIT_LEFT = LEFT + mm(94);
    private static final float PRICE_RIGHT = LEFT + mm(127);
    private static final float VAT_RIGHT = LEFT + mm(140);
    private static final float AMOUNT_RIGHT = RIGHT;
    /** A line with no more text than this is not split over two pages. */
    private static final float KEEP_TOGETHER = mm(30);

    private static final float TOTALS_LEFT = RIGHT - mm(88);
    private static final float KEY_WIDTH = mm(38);

    private static final float FOOTER_BOTTOM = mm(9);
    private static final float FOOTER_COLUMN_GAP = mm(4);
    /** The most lines a column of the footer has; what does not fit is written in the body. */
    private static final int FOOTER_LINES = 9;

    private static final Set<String> CREDIT_NOTE_TYPES = new HashSet<String>(Arrays.asList(
            "81", "83", "261", "262", "296", "308", "381", "396", "420", "458", "532"));
    private static final Pattern CASH_DISCOUNT = Pattern.compile(
            "#SKONTO#TAGE=([0-9]+)#PROZENT=([0-9]+\\.[0-9]{2})(?:#BASISBETRAG=(-?[0-9]+\\.[0-9]{2}))?#");
    private static final Pattern IBAN = Pattern.compile("[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}");
    private static final String SEPARATOR = " \u00B7 ";

    private final Invoice invoice;
    private final RenderLabels labels;
    private final RenderFormats formats;
    private final PDDocument document;
    private final PdfCanvas canvas;
    private final String currency;
    /** The details of the seller that are too long for the footer. */
    private final List<String> sellerDetailsForBody = new ArrayList<String>();

    InvoiceLayout(Invoice invoice, RenderLabels labels, RenderFormats formats, PDDocument document,
            PdfCanvas canvas) {
        this.invoice = invoice;
        this.labels = labels;
        this.formats = formats;
        this.document = document;
        this.canvas = canvas;
        this.currency = invoice.currency() == null ? null : invoice.currency().code();
    }

    /** The heading of the invoice: what kind of document it is, and its number. */
    static String title(Invoice invoice, RenderLabels labels) {
        String code = invoice.typeCode() == null ? null : invoice.typeCode().trim();
        String type = labels.forCode("type.", code,
                labels.get(CREDIT_NOTE_TYPES.contains(code) ? "type.creditNote" : "type.invoice"));
        return invoice.number() == null ? type : type + " " + invoice.number();
    }

    void draw(PDImageXObject logo) throws IOException {
        List<List<String>> footer = footerColumns();
        int footerLines = 0;
        for (List<String> column : footer) {
            footerLines = Math.max(footerLines, column.size());
        }
        float footerTop = FOOTER_BOTTOM + FOOTER.lineHeight() * (footerLines + 1) + GAP;
        canvas.bottom(footerTop + mm(5));

        letterhead(logo);
        addressAndReferences();
        canvas.ensure(TITLE.lineHeight() + SECTION_GAP);
        canvas.text(title(invoice, labels), LEFT, TITLE);
        canvas.down(TITLE.lineHeight() + GAP);
        for (InvoiceNote note : invoice.notes()) {
            canvas.paragraph(note.text(), LEFT, CONTENT_WIDTH, BODY);
            canvas.down(GAP);
        }
        lineTable();
        totals();
        exemptionReasons();
        payment();
        parties();
        documents();
        if (!sellerDetailsForBody.isEmpty()) {
            canvas.down(SECTION_GAP);
            for (String detail : sellerDetailsForBody) {
                canvas.paragraph(detail, LEFT, CONTENT_WIDTH, SMALL);
            }
        }
        canvas.finish();
        footers(footer, footerTop);
    }

    // ---- letterhead, address and references ----

    private void letterhead(PDImageXObject logo) throws IOException {
        float nameWidth = CONTENT_WIDTH;
        if (logo != null) {
            float scale = Math.min(LOGO_WIDTH / logo.getWidth(), LOGO_HEIGHT / logo.getHeight());
            canvas.image(logo, RIGHT, canvas.y(), logo.getWidth() * scale, logo.getHeight() * scale);
            nameWidth -= LOGO_WIDTH + mm(5);
        }
        Seller seller = invoice.seller();
        if (seller != null) {
            List<String> name = canvas.wrap(seller.name(), LETTERHEAD, nameWidth);
            canvas.lines(first(name, 2), LEFT, LETTERHEAD);
            canvas.down(LETTERHEAD.lineHeight() * Math.min(name.size(), 2));
            if (seller.tradingName() != null && !seller.tradingName().equals(seller.name())) {
                canvas.lines(first(canvas.wrap(seller.tradingName(), BODY, nameWidth), 1), LEFT, BODY);
            }
        }
    }

    private void addressAndReferences() throws IOException {
        canvas.y(ADDRESS_TOP);
        Seller seller = invoice.seller();
        if (seller != null) {
            List<String> sender = new ArrayList<String>();
            add(sender, seller.name());
            PostalAddress address = seller.postalAddress();
            if (address != null) {
                add(sender, address.addressLine1());
                add(sender, join(" ", address.postCode(), address.city()));
            }
            canvas.lines(first(canvas.wrap(join(SEPARATOR, sender), LABEL, ADDRESS_WIDTH), 1), LEFT, LABEL);
        }
        canvas.down(LABEL.lineHeight() + GAP);
        List<String> recipient = new ArrayList<String>();
        for (String line : buyerLines()) {
            recipient.addAll(canvas.wrap(line, ADDRESS, ADDRESS_WIDTH));
        }
        recipient = first(recipient, ADDRESS_LINES);
        canvas.lines(recipient, LEFT, ADDRESS);
        float addressEnd = canvas.y() - ADDRESS.lineHeight() * recipient.size();

        // The reference block may run over the page; the address above is short enough not to.
        canvas.y(ADDRESS_TOP);
        int pages = document.getNumberOfPages();
        for (String[] entry : references()) {
            keyValue(entry[0], entry[1], INFO_LEFT, INFO_LABEL_WIDTH, RIGHT - INFO_LEFT - INFO_LABEL_WIDTH);
        }
        if (document.getNumberOfPages() == pages) {
            canvas.y(Math.min(canvas.y(), addressEnd));
        }
        canvas.down(SECTION_GAP + GAP);
    }

    private List<String> buyerLines() {
        List<String> lines = new ArrayList<String>();
        Buyer buyer = invoice.buyer();
        if (buyer == null) {
            return lines;
        }
        add(lines, buyer.name());
        if (buyer.tradingName() != null && !buyer.tradingName().equals(buyer.name())) {
            add(lines, buyer.tradingName());
        }
        if (buyer.contact() != null) {
            add(lines, buyer.contact().contactPoint());
        }
        String sellerCountry = invoice.seller() == null || invoice.seller().postalAddress() == null ? null
                : invoice.seller().postalAddress().countryCode();
        PostalAddress address = buyer.postalAddress();
        lines.addAll(addressLines(address, address != null && address.countryCode() != null
                && !address.countryCode().equalsIgnoreCase(sellerCountry)));
        return lines;
    }

    private List<String> addressLines(PostalAddress address, boolean withCountry) {
        List<String> lines = new ArrayList<String>();
        if (address != null) {
            add(lines, address.addressLine1());
            add(lines, address.addressLine2());
            add(lines, address.addressLine3());
            add(lines, join(" ", address.postCode(), address.city()));
            add(lines, address.countrySubdivision());
            if (withCountry) {
                add(lines, formats.country(address.countryCode()));
            }
        }
        return lines;
    }

    /** The label and value pairs of the block next to the address. */
    private List<String[]> references() {
        List<String[]> entries = new ArrayList<String[]>();
        entry(entries, "info.number", invoice.number());
        entry(entries, "info.date", formats.date(invoice.issueDate()));
        entry(entries, "info.dueDate", formats.date(invoice.paymentDueDate()));
        Buyer buyer = invoice.buyer();
        if (buyer != null) {
            entry(entries, "info.customerNumber", identifier(buyer.identifier()));
            entry(entries, "info.buyerVatId", buyer.vatIdentifier());
            entry(entries, "info.buyerRegistration", identifier(buyer.legalRegistrationIdentifier()));
            entry(entries, "info.buyerElectronicAddress", electronicAddress(buyer.electronicAddress()));
            Contact contact = buyer.contact();
            if (contact != null) {
                entry(entries, "info.buyerContact", join(", ", contact.telephone(), contact.email()));
            }
        }
        entry(entries, "info.buyerReference", invoice.buyerReference());
        entry(entries, "info.purchaseOrder", invoice.purchaseOrderReference());
        entry(entries, "info.salesOrder", invoice.salesOrderReference());
        entry(entries, "info.contract", invoice.contractReference());
        entry(entries, "info.project", invoice.projectReference());
        DeliveryInformation delivery = invoice.delivery();
        if (delivery != null) {
            entry(entries, "info.deliveryDate", formats.date(delivery.actualDeliveryDate()));
            entry(entries, "info.period", formats.period(delivery.invoicingPeriod()));
        }
        entry(entries, "info.despatchAdvice", invoice.despatchAdviceReference());
        entry(entries, "info.receivingAdvice", invoice.receivingAdviceReference());
        entry(entries, "info.tender", invoice.tenderOrLotReference());
        entry(entries, "info.object", identifier(invoice.invoicedObjectIdentifier()));
        entry(entries, "info.accountingReference", invoice.buyerAccountingReference());
        entry(entries, "info.vatPointDate", formats.date(invoice.vatPointDate()));
        if (invoice.vatPointDateCode() != null) {
            entry(entries, "info.vatPoint", labels.get("vatPoint." + invoice.vatPointDateCode().untdid2005Code()));
        }
        for (PrecedingInvoiceReference preceding : invoice.precedingInvoices()) {
            entry(entries, "info.precedingInvoice", preceding.issueDate() == null ? preceding.number()
                    : preceding.number() + " (" + formats.date(preceding.issueDate()) + ")");
        }
        return entries;
    }

    private void entry(List<String[]> entries, String key, String value) {
        if (value != null && !value.trim().isEmpty()) {
            entries.add(new String[] {labels.get(key), value});
        }
    }

    /** Draws a label and, next to it, its wrapped value, and moves the cursor below both. */
    private void keyValue(String label, String value, float x, float labelWidth, float valueWidth)
            throws IOException {
        List<String> labelLines = canvas.wrap(label, LABEL, labelWidth - GAP);
        List<String> valueLines = canvas.wrap(value, BODY, valueWidth);
        for (int i = 0; i < Math.max(labelLines.size(), valueLines.size()); i++) {
            canvas.ensure(BODY.lineHeight());
            if (i < labelLines.size()) {
                canvas.text(labelLines.get(i), x, LABEL, BODY);
            }
            if (i < valueLines.size()) {
                canvas.text(valueLines.get(i), x + labelWidth, BODY);
            }
            canvas.down(BODY.lineHeight());
        }
    }

    // ---- lines (BG-25), document level allowances and charges (BG-20, BG-21) ----

    private void lineTable() throws IOException {
        canvas.down(GAP);
        canvas.ensure(COLUMN.lineHeight() + KEEP_TOGETHER);
        tableHeader();
        canvas.onPageStart(this::tableHeader);
        for (InvoiceLine line : invoice.lines()) {
            line(line);
        }
        for (DocumentAllowanceCharge allowance : invoice.allowances()) {
            documentAllowanceCharge(allowance, false);
        }
        for (DocumentAllowanceCharge charge : invoice.charges()) {
            documentAllowanceCharge(charge, true);
        }
        for (LogisticsServiceCharge charge : invoice.logisticsServiceCharges()) {
            documentRow(allowanceCharge("charge", charge.description(), null, null, null), charge.vatCategory(),
                    charge.vatRate(), formats.money(charge.amount()));
        }
        canvas.onPageStart(null);
    }

    private void tableHeader() throws IOException {
        canvas.text(labels.get("column.position"), POSITION_LEFT, COLUMN);
        canvas.text(labels.get("column.description"), DESCRIPTION_LEFT, COLUMN);
        canvas.textRight(labels.get("column.quantity"), QUANTITY_RIGHT, COLUMN);
        canvas.text(labels.get("column.unit"), UNIT_LEFT, COLUMN);
        canvas.textRight(labels.get("column.price"), PRICE_RIGHT, COLUMN);
        canvas.textRight(labels.get("column.vat"), VAT_RIGHT, COLUMN);
        canvas.textRight(currency == null ? labels.get("column.amount")
                : labels.get("column.amount") + " " + currency, AMOUNT_RIGHT, COLUMN);
        canvas.down(COLUMN.lineHeight() + mm(0.8f));
        canvas.rule(LEFT, RIGHT, RULE, RULE_GRAY);
        canvas.down(mm(1.4f));
    }

    private void line(InvoiceLine line) throws IOException {
        ItemInformation item = line.item();
        List<String> name = canvas.wrap(item == null ? null : item.name(), BODY, DESCRIPTION_WIDTH);
        List<String> details = new ArrayList<String>();
        for (String detail : lineDetails(line)) {
            details.addAll(canvas.wrap(detail, SMALL, DESCRIPTION_WIDTH));
        }
        float height = Math.max(1, name.size()) * BODY.lineHeight() + details.size() * SMALL.lineHeight();
        canvas.ensure(Math.min(height, KEEP_TOGETHER));

        // Drawn in reading order, so that text copied from the page comes out in that order.
        canvas.text(line.identifier(), POSITION_LEFT, BODY);
        if (!name.isEmpty()) {
            canvas.text(name.get(0), DESCRIPTION_LEFT, BODY);
        }
        canvas.textRight(formats.plain(line.quantity()), QUANTITY_RIGHT, BODY);
        canvas.text(unit(line.unitCode()), UNIT_LEFT, BODY);
        PriceDetails price = line.price();
        canvas.textRight(formats.money(price == null ? null : price.netPrice()), PRICE_RIGHT, BODY);
        if (line.vat() != null) {
            canvas.textRight(vatShort(line.vat().category(), line.vat().rate()), VAT_RIGHT, BODY);
        }
        String amount = formats.money(line.netAmount());
        // The amount of a group, information or sub invoice line does not count, so it is shown in brackets.
        canvas.textRight(SubInvoiceLines.counts(invoice, line) || amount == null ? amount : "(" + amount + ")", AMOUNT_RIGHT,
                BODY);
        canvas.down(BODY.lineHeight());
        flow(rest(name), DESCRIPTION_LEFT, BODY);
        flow(details, DESCRIPTION_LEFT, SMALL);
        rowEnd();
    }

    /** What a line tells besides its name, each entry a text of its own below the name. */
    private List<String> lineDetails(InvoiceLine line) {
        List<String> details = new ArrayList<String>();
        if (line.subtype() == LineSubtype.GROUP) {
            add(details, labels.get("line.group"));
        } else if (line.subtype() == LineSubtype.INFORMATION) {
            add(details, labels.get("line.information"));
        }
        if (line.parentIdentifier() != null) {
            add(details, labels.get("line.parent", line.parentIdentifier()));
        }
        ItemInformation item = line.item();
        if (item != null) {
            add(details, item.description());
            List<String> identifiers = new ArrayList<String>();
            add(identifiers, labelled("line.sellersId", item.sellersIdentifier()));
            add(identifiers, labelled("line.buyersId", item.buyersIdentifier()));
            add(identifiers, labelled("line.standardId", identifier(item.standardIdentifier())));
            add(details, join(", ", identifiers));
            List<String> classifications = new ArrayList<String>();
            for (ItemClassification classification : item.classifications()) {
                add(classifications, join(" ", classification.listId(), classification.listVersionId(),
                        classification.code()));
            }
            add(details, labelled("line.classification", join(", ", classifications)));
            add(details, labelled("line.origin", formats.country(item.originCountry())));
            for (ItemAttribute attribute : item.attributes()) {
                add(details, attribute.value() == null ? attribute.name()
                        : attribute.name() + ": " + attribute.value());
            }
        }
        PriceDetails price = line.price();
        if (price != null) {
            if (price.baseQuantity() != null && price.baseQuantity().toBigDecimal().compareTo(BigDecimal.ONE) != 0) {
                add(details, labels.get("line.priceBase", join(" ", formats.plain(price.baseQuantity()),
                        unit(price.baseQuantityUnitCode() != null ? price.baseQuantityUnitCode()
                                : line.unitCode()))));
            }
            add(details, join(", ", labelled("line.grossPrice", formats.money(price.grossPrice())),
                    labelled("line.discount", formats.money(price.discount()))));
        }
        for (LineAllowanceCharge allowance : line.allowances()) {
            add(details, allowanceCharge("allowance", allowance.reason(), allowance.reasonCode(),
                    allowance.percentage(), allowance.baseAmount()) + ": " + negative(allowance.amount()));
        }
        for (LineAllowanceCharge charge : line.charges()) {
            add(details, allowanceCharge("charge", charge.reason(), charge.reasonCode(), charge.percentage(),
                    charge.baseAmount()) + ": " + formats.money(charge.amount()));
        }
        add(details, labelled("line.period", formats.period(line.period())));
        add(details, labelled("line.orderLine", line.orderLineReference()));
        add(details, labelled("line.object", identifier(line.objectIdentifier())));
        add(details, labelled("line.accountingReference", line.buyerAccountingReference()));
        add(details, line.note());
        return details;
    }

    private void documentAllowanceCharge(DocumentAllowanceCharge entry, boolean charge) throws IOException {
        documentRow(allowanceCharge(charge ? "charge" : "allowance", entry.reason(), entry.reasonCode(),
                entry.percentage(), entry.baseAmount()), entry.vatCategory(), entry.vatRate(),
                charge ? formats.money(entry.amount()) : negative(entry.amount()));
    }

    private void documentRow(String text, VatCategory category, Percentage rate, String amount)
            throws IOException {
        List<String> lines = canvas.wrap(text, BODY, QUANTITY_RIGHT - DESCRIPTION_LEFT + mm(30));
        canvas.ensure(lines.size() * BODY.lineHeight());
        canvas.text(lines.get(0), DESCRIPTION_LEFT, BODY);
        if (category != null) {
            canvas.textRight(vatShort(category, rate), VAT_RIGHT, BODY);
        }
        canvas.textRight(amount, AMOUNT_RIGHT, BODY);
        canvas.down(BODY.lineHeight());
        flow(rest(lines), DESCRIPTION_LEFT, BODY);
        rowEnd();
    }

    /** For example "Allowance: Loyalty (95), 10 % of 100.00". */
    private String allowanceCharge(String key, String reason, String reasonCode, Percentage percentage,
            Amount base) {
        String what = join(" ", reason, reasonCode == null ? null : reason == null ? reasonCode
                : "(" + reasonCode + ")");
        String calculation = percentage == null ? null
                : base == null ? formats.percent(percentage)
                : labels.get("percentOf", formats.percent(percentage), formats.money(base));
        String described = join(", ", what, calculation);
        return described == null ? labels.get(key) : labels.get(key) + ": " + described;
    }

    private void flow(List<String> lines, float x, Style style) throws IOException {
        for (String line : lines) {
            canvas.ensure(style.lineHeight());
            canvas.text(line, x, style);
            canvas.down(style.lineHeight());
        }
    }

    private void rowEnd() throws IOException {
        canvas.down(mm(1));
        canvas.rule(LEFT, RIGHT, THIN_RULE, 0.8f);
        canvas.down(mm(1.4f));
    }

    // ---- totals (BG-22) and VAT breakdown (BG-23) ----

    private void totals() throws IOException {
        List<String[]> rows = new ArrayList<String[]>();
        DocumentTotals totals = invoice.totals();
        List<VatBreakdown> breakdowns = invoice.vatBreakdowns();
        if (totals != null) {
            row(rows, "totals.lines", formats.money(totals.sumOfLineNetAmounts(), currency));
            row(rows, "totals.allowances", nonZero(totals.sumOfAllowances()) ? negative(totals.sumOfAllowances())
                    + suffix(currency) : null);
            row(rows, "totals.charges", nonZero(totals.sumOfCharges())
                    ? formats.money(totals.sumOfCharges(), currency) : null);
            row(rows, "totals.net", formats.money(totals.totalWithoutVat(), currency));
        }
        for (VatBreakdown breakdown : breakdowns) {
            rows.add(new String[] {vatLabel(breakdown), formats.money(breakdown.taxAmount(), currency)});
        }
        if (totals != null) {
            if (breakdowns.size() != 1) {
                row(rows, "totals.vat", formats.money(totals.totalVat(), currency));
            }
            if (invoice.vatAccountingCurrency() != null && totals.totalVatInAccountingCurrency() != null) {
                String accounting = invoice.vatAccountingCurrency().code();
                rows.add(new String[] {labels.get("totals.vatAccounting", accounting),
                    formats.money(totals.totalVatInAccountingCurrency(), accounting)});
            }
            row(rows, "totals.gross", formats.money(totals.totalWithVat(), currency));
            row(rows, "totals.paid", nonZero(totals.paidAmount()) ? negative(totals.paidAmount())
                    + suffix(currency) : null);
            row(rows, "totals.rounding", nonZero(totals.roundingAmount())
                    ? formats.money(totals.roundingAmount(), currency) : null);
            // The third party payments of the XRechnung extension raise the amount due (BR-DEX-09).
            for (ThirdPartyPayment payment : invoice.thirdPartyPayments()) {
                if (payment.amount() != null) {
                    rows.add(new String[] {labels.get("totals.thirdParty", payment.description() == null ? ""
                            : payment.description()), formats.money(payment.amount(), currency)});
                }
            }
        }
        boolean due = totals != null && totals.amountDueForPayment() != null;
        if (rows.isEmpty() && !due) {
            return;
        }
        canvas.down(GAP);
        canvas.ensure(Math.min(rows.size() * BODY.lineHeight() + TOTAL.lineHeight() + 2 * GAP, mm(90)));
        for (String[] row : rows) {
            totalRow(row[0], row[1], BODY);
        }
        if (due) {
            canvas.ensure(TOTAL.lineHeight() + 2 * GAP);
            canvas.down(mm(0.8f));
            canvas.rule(TOTALS_LEFT, RIGHT, RULE, RULE_GRAY);
            canvas.down(mm(1.6f));
            totalRow(labels.get("totals.due"), formats.money(totals.amountDueForPayment(), currency), TOTAL);
        }
    }

    private void row(List<String[]> rows, String key, String value) {
        if (value != null && !value.isEmpty()) {
            rows.add(new String[] {labels.get(key), value});
        }
    }

    private void totalRow(String label, String value, Style style) throws IOException {
        float valueWidth = canvas.width(value, style);
        List<String> lines = canvas.wrap(label, style, RIGHT - TOTALS_LEFT - valueWidth - GAP);
        canvas.ensure(Math.max(1, lines.size()) * style.lineHeight());
        if (!lines.isEmpty()) {
            canvas.text(lines.get(0), TOTALS_LEFT, style);
        }
        canvas.textRight(value, RIGHT, style);
        canvas.down(style.lineHeight());
        flow(rest(lines), TOTALS_LEFT, style);
    }

    /** For example "VAT 19 % on 100.00" or "Reverse charge on 100.00". */
    private String vatLabel(VatBreakdown breakdown) {
        String base = formats.money(breakdown.taxableAmount(), currency);
        VatCategory category = breakdown.category();
        if (category == null || VatCategory.STANDARD_RATE.equals(category)) {
            String what = join(" ", labels.get("totals.vat"), formats.percent(breakdown.rate()));
            return base.isEmpty() ? what : labels.get("totals.on", what, base);
        }
        String name = labels.forCode("vat.", category.code(), category.code());
        String what = breakdown.rate() == null || breakdown.rate().isZero() ? name
                : name + " " + formats.percent(breakdown.rate());
        return base.isEmpty() ? what : labels.get("totals.on", what, base);
    }

    /** The rate of a line, or the VAT category where there is no rate above zero to show. */
    private String vatShort(VatCategory category, Percentage rate) {
        if (rate != null && (!rate.isZero() || category == null || VatCategory.STANDARD_RATE.equals(category)
                || VatCategory.ZERO_RATED.equals(category))) {
            return formats.percent(rate);
        }
        return category == null ? "" : category.code();
    }

    private void exemptionReasons() throws IOException {
        Set<String> written = new HashSet<String>();
        boolean first = true;
        for (VatBreakdown breakdown : invoice.vatBreakdowns()) {
            String reason = join(" ", breakdown.exemptionReason(), breakdown.exemptionReasonCode() == null ? null
                    : breakdown.exemptionReason() == null ? breakdown.exemptionReasonCode()
                    : "(" + breakdown.exemptionReasonCode() + ")");
            VatCategory category = breakdown.category();
            boolean special = category != null && !VatCategory.STANDARD_RATE.equals(category);
            if (reason == null && !special) {
                continue;
            }
            String name = category == null ? null : labels.forCode("vat.", category.code(), category.code());
            String text = join(": ", category == null ? null : category.code() + " = " + name, reason);
            if (written.add(text)) {
                if (first) {
                    canvas.down(SECTION_GAP);
                    first = false;
                }
                canvas.paragraph(text, LEFT, CONTENT_WIDTH, SMALL);
            }
        }
    }

    // ---- payment (BG-16 to BG-19, BT-20, BG-10) ----

    private void payment() throws IOException {
        List<String> terms = paymentTerms();
        List<String[]> entries = new ArrayList<String[]>();
        PaymentInstructions payment = invoice.paymentInstructions();
        if (payment != null) {
            entry(entries, "payment.means", payment.paymentMeansText() != null ? payment.paymentMeansText()
                    : labels.forCode("means.", payment.paymentMeansTypeCode(), payment.paymentMeansTypeCode()));
            for (CreditTransfer transfer : payment.creditTransfers()) {
                entry(entries, "payment.account", join(SEPARATOR, account(transfer.accountIdentifier()),
                        labelled("payment.bank", transfer.serviceProviderIdentifier()),
                        labelled("payment.accountName", transfer.accountName())));
            }
            entry(entries, "payment.reference", payment.remittanceInformation());
            if (payment.paymentCard() != null) {
                entry(entries, "payment.card", join(SEPARATOR, payment.paymentCard().primaryAccountNumber(),
                        payment.paymentCard().holderName()));
            }
            DirectDebit debit = payment.directDebit();
            if (debit != null) {
                entry(entries, "payment.mandate", debit.mandateReference());
                entry(entries, "payment.creditorId", debit.creditorIdentifier());
                entry(entries, "payment.debitedAccount", account(debit.debitedAccountIdentifier()));
            }
        }
        Payee payee = invoice.payee();
        if (payee != null) {
            entry(entries, "payment.payee", join(SEPARATOR, payee.name(),
                    labelled("party.id", identifier(payee.identifier())),
                    labelled("party.registration", identifier(payee.legalRegistrationIdentifier()))));
        }
        if (terms.isEmpty() && entries.isEmpty()) {
            return;
        }
        heading("payment.title");
        for (String line : terms) {
            canvas.paragraph(line, LEFT, CONTENT_WIDTH, BODY);
        }
        if (!terms.isEmpty() && !entries.isEmpty()) {
            canvas.down(GAP);
        }
        for (String[] entry : entries) {
            keyValue(entry[0], entry[1], LEFT, KEY_WIDTH, CONTENT_WIDTH - KEY_WIDTH);
        }
    }

    /** The payment terms line by line, with the cash discount lines of XRechnung in plain words. */
    private List<String> paymentTerms() {
        List<String> lines = new ArrayList<String>();
        if (invoice.paymentTerms() != null) {
            for (String line : invoice.paymentTerms().split("\r?\n")) {
                String trimmed = line.trim();
                String discount = cashDiscount(trimmed);
                if (discount != null) {
                    lines.add(discount);
                } else if (!trimmed.isEmpty()) {
                    lines.add(trimmed);
                }
            }
        }
        if (invoice.paymentDueDate() != null) {
            lines.add(labels.get("payment.dueDate", formats.date(invoice.paymentDueDate())));
        }
        return lines;
    }

    /**
     * A cash discount line of XRechnung as a sentence, or {@code null} if the line is none or its
     * numbers are beyond what an amount or a percentage can hold.
     */
    private String cashDiscount(String line) {
        Matcher discount = CASH_DISCOUNT.matcher(line);
        if (!discount.matches()) {
            return null;
        }
        try {
            String percent = formats.plain(Percentage.of(discount.group(2)));
            return discount.group(3) == null
                    ? labels.get("payment.cashDiscount", percent, discount.group(1))
                    : labels.get("payment.cashDiscountBase", percent, discount.group(1),
                            formats.money(Amount.of(discount.group(3)), currency));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** An IBAN in groups of four, any other account identifier as it is. */
    private static String account(String identifier) {
        if (identifier == null) {
            return null;
        }
        String compact = identifier.replace(" ", "");
        if (!IBAN.matcher(compact).matches()) {
            return identifier;
        }
        StringBuilder grouped = new StringBuilder();
        for (int i = 0; i < compact.length(); i += 4) {
            if (i > 0) {
                grouped.append(' ');
            }
            grouped.append(compact, i, Math.min(i + 4, compact.length()));
        }
        return grouped.toString();
    }

    // ---- other parties and supporting documents ----

    private void parties() throws IOException {
        DeliveryInformation delivery = invoice.delivery();
        if (delivery != null) {
            List<String> lines = new ArrayList<String>();
            add(lines, delivery.deliverToPartyName());
            lines.addAll(addressLines(delivery.deliverToAddress(), true));
            add(lines, labelled("party.id", identifier(delivery.deliverToLocationIdentifier())));
            block("party.deliverTo", lines);
        }
        SellerTaxRepresentative representative = invoice.sellerTaxRepresentative();
        if (representative != null) {
            List<String> lines = new ArrayList<String>();
            add(lines, representative.name());
            lines.addAll(addressLines(representative.postalAddress(), true));
            add(lines, labelled("party.vatId", representative.vatIdentifier()));
            block("party.taxRepresentative", lines);
        }
    }

    private void documents() throws IOException {
        List<String> lines = new ArrayList<String>();
        for (AdditionalDocument document : invoice.additionalDocuments()) {
            String attached = document.attachment() == null ? null
                    : labels.get("documents.attached", document.attachment().filename() == null ? ""
                            : document.attachment().filename()).trim();
            add(lines, join(SEPARATOR, document.reference(), document.description(), document.externalLocation(),
                    attached));
        }
        block("documents.title", lines);
    }

    private void block(String titleKey, List<String> lines) throws IOException {
        if (lines.isEmpty()) {
            return;
        }
        heading(titleKey);
        for (String line : lines) {
            canvas.paragraph(line, LEFT, CONTENT_WIDTH, BODY);
        }
    }

    private void heading(String key) throws IOException {
        canvas.down(SECTION_GAP);
        canvas.ensure(BODY_BOLD.lineHeight() + 2 * BODY.lineHeight());
        canvas.text(labels.get(key), LEFT, BODY_BOLD);
        canvas.down(BODY_BOLD.lineHeight() + mm(0.6f));
    }

    // ---- footer: the seller (BG-4), on every page ----

    private List<List<String>> footerColumns() throws IOException {
        float width = (CONTENT_WIDTH - 2 * FOOTER_COLUMN_GAP) / 3;
        List<String> who = new ArrayList<String>();
        List<String> contact = new ArrayList<String>();
        List<String> legal = new ArrayList<String>();
        Seller seller = invoice.seller();
        if (seller != null) {
            add(who, seller.name());
            if (seller.tradingName() != null && !seller.tradingName().equals(seller.name())) {
                add(who, seller.tradingName());
            }
            who.addAll(addressLines(seller.postalAddress(), true));
            if (seller.contact() != null) {
                add(contact, seller.contact().contactPoint());
                add(contact, labelled("party.phone", seller.contact().telephone()));
                add(contact, labelled("party.email", seller.contact().email()));
            }
            add(contact, labelled("party.electronicAddress", electronicAddress(seller.electronicAddress())));
            add(legal, labelled("party.vatId", seller.vatIdentifier()));
            add(legal, labelled("party.taxNumber", seller.taxRegistrationIdentifier()));
            add(legal, labelled("party.registration", identifier(seller.legalRegistrationIdentifier())));
            List<String> identifiers = new ArrayList<String>();
            for (Identifier identifier : seller.identifiers()) {
                add(identifiers, identifier(identifier));
            }
            add(legal, labelled("party.id", join(", ", identifiers)));
            add(legal, seller.additionalLegalInformation());
        }
        List<List<String>> columns = new ArrayList<List<String>>();
        for (List<String> column : Arrays.asList(who, contact, legal)) {
            List<String> wrapped = new ArrayList<String>();
            for (String entry : column) {
                List<String> lines = canvas.wrap(entry, FOOTER, width);
                // Nothing of the seller is dropped: an entry that does not fit goes to the body.
                if (wrapped.size() + lines.size() <= FOOTER_LINES) {
                    wrapped.addAll(lines);
                } else {
                    sellerDetailsForBody.add(entry);
                }
            }
            columns.add(wrapped);
        }
        return columns;
    }

    private void footers(List<List<String>> columns, float top) throws IOException {
        float width = (CONTENT_WIDTH - 2 * FOOTER_COLUMN_GAP) / 3;
        int pages = document.getNumberOfPages();
        int number = 0;
        for (PDPage page : document.getPages()) {
            number++;
            try (PDPageContentStream stream = new PDPageContentStream(document, page,
                    PDPageContentStream.AppendMode.APPEND, true, true)) {
                canvas.rule(stream, LEFT, RIGHT, top, THIN_RULE, RULE_GRAY);
                for (int column = 0; column < columns.size(); column++) {
                    float baseline = top - GAP - FOOTER.size;
                    for (String line : columns.get(column)) {
                        canvas.textOnPage(stream, line, LEFT + column * (width + FOOTER_COLUMN_GAP), baseline, FOOTER);
                        baseline -= FOOTER.lineHeight();
                    }
                }
                String label = labels.get("page", String.valueOf(number), String.valueOf(pages));
                canvas.textOnPage(stream, label, RIGHT - canvas.width(label, FOOTER), FOOTER_BOTTOM, FOOTER);
            }
        }
    }

    // ---- small shared parts ----

    private String unit(String code) {
        return code == null ? "" : labels.forCode("unit.", code.trim(), code.trim());
    }

    private String negative(DecimalValue<?> value) {
        return value == null ? "" : formats.negated(value);
    }

    private static boolean nonZero(DecimalValue<?> value) {
        return value != null && !value.isZero();
    }

    private static String suffix(String currency) {
        return currency == null ? "" : " " + currency;
    }

    /** "Label: value", or {@code null} without a value. */
    private String labelled(String key, String value) {
        return value == null || value.trim().isEmpty() ? null : labels.get(key) + ": " + value;
    }

    private static String identifier(Identifier identifier) {
        if (identifier == null) {
            return null;
        }
        return identifier.schemeId() == null ? identifier.value()
                : identifier.value() + " (" + identifier.schemeId() + ")";
    }

    private static String electronicAddress(ElectronicAddress address) {
        if (address == null) {
            return null;
        }
        return address.schemeId() == null ? address.value() : address.value() + " (" + address.schemeId() + ")";
    }

    private static void add(List<String> lines, String line) {
        if (line != null && !line.trim().isEmpty()) {
            lines.add(line.trim());
        }
    }

    /** Joins the parts that are not blank; {@code null} if there is none. */
    private static String join(String separator, String... parts) {
        return join(separator, Arrays.asList(parts));
    }

    private static String join(String separator, List<String> parts) {
        StringBuilder joined = new StringBuilder();
        for (String part : parts) {
            if (part != null && !part.trim().isEmpty()) {
                if (joined.length() > 0) {
                    joined.append(separator);
                }
                joined.append(part.trim());
            }
        }
        return joined.length() == 0 ? null : joined.toString();
    }

    private static List<String> rest(List<String> lines) {
        return lines.size() <= 1 ? new ArrayList<String>() : lines.subList(1, lines.size());
    }

    private static <T> List<T> first(List<T> list, int count) {
        return list.size() <= count ? list : new ArrayList<T>(list.subList(0, count));
    }
}
