package eu.snaketech.faktur4j.json;

import eu.snaketech.faktur4j.core.model.AdditionalDocument;
import eu.snaketech.faktur4j.core.model.Attachment;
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
import eu.snaketech.faktur4j.core.model.LineVatInformation;
import eu.snaketech.faktur4j.core.model.LogisticsServiceCharge;
import eu.snaketech.faktur4j.core.model.MimeCode;
import eu.snaketech.faktur4j.core.model.Payee;
import eu.snaketech.faktur4j.core.model.PaymentCard;
import eu.snaketech.faktur4j.core.model.PaymentInstructions;
import eu.snaketech.faktur4j.core.model.Period;
import eu.snaketech.faktur4j.core.model.PostalAddress;
import eu.snaketech.faktur4j.core.model.PrecedingInvoiceReference;
import eu.snaketech.faktur4j.core.model.PriceDetails;
import eu.snaketech.faktur4j.core.model.ProcessControl;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.SellerTaxRepresentative;
import eu.snaketech.faktur4j.core.model.ThirdPartyPayment;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.model.VatPointDateCode;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.CurrencyCode;
import eu.snaketech.faktur4j.core.types.Percentage;
import eu.snaketech.faktur4j.core.types.Quantity;
import eu.snaketech.faktur4j.core.types.UnitPrice;

/**
 * The JSON form of every class of the invoice model. The property names are the names of the
 * accessors of the model classes; the terms and titles are those of EN16931-1.
 */
final class InvoiceShapes {

    static final Shape<Identifier> IDENTIFIER = Shape.<Identifier>named("Identifier", null,
            "An identifier with an optional scheme")
            .string("value", null, "The identifier", Identifier::value).required()
            .string("schemeId", null, "The identification scheme of the identifier", Identifier::schemeId)
            .build(v -> Identifier.of(v.get("value"), v.get("schemeId")));

    static final Shape<ElectronicAddress> ELECTRONIC_ADDRESS = Shape.<ElectronicAddress>named("ElectronicAddress",
            null, "An electronic address to which business documents are delivered")
            .string("value", null, "The electronic address", ElectronicAddress::value).required()
            .string("schemeId", null, "The scheme of the address, a code of the EAS list",
                    ElectronicAddress::schemeId)
            .build(v -> ElectronicAddress.of(v.get("value"), v.get("schemeId")));

    static final Shape<PostalAddress> POSTAL_ADDRESS = Shape.<PostalAddress>named("PostalAddress", null,
            "A postal address (BG-5, BG-8, BG-12, BG-15)")
            .string("addressLine1", "BT-35, BT-50, BT-64, BT-75", "Address line 1", PostalAddress::addressLine1)
            .string("addressLine2", "BT-36, BT-51, BT-65, BT-76", "Address line 2", PostalAddress::addressLine2)
            .string("addressLine3", "BT-162, BT-163, BT-164, BT-165", "Address line 3", PostalAddress::addressLine3)
            .string("city", "BT-37, BT-52, BT-66, BT-77", "City", PostalAddress::city)
            .string("postCode", "BT-38, BT-53, BT-67, BT-78", "Post code", PostalAddress::postCode)
            .string("countrySubdivision", "BT-39, BT-54, BT-68, BT-79", "Country subdivision",
                    PostalAddress::countrySubdivision)
            .string("countryCode", "BT-40, BT-55, BT-69, BT-80", "Country code (ISO 3166-1 alpha-2)",
                    PostalAddress::countryCode)
            .build(v -> PostalAddress.builder()
                    .addressLine1(v.get("addressLine1"))
                    .addressLine2(v.get("addressLine2"))
                    .addressLine3(v.get("addressLine3"))
                    .city(v.get("city"))
                    .postCode(v.get("postCode"))
                    .countrySubdivision(v.get("countrySubdivision"))
                    .countryCode(v.get("countryCode"))
                    .build());

    static final Shape<Contact> CONTACT = Shape.<Contact>named("Contact", "BG-6, BG-9", "Contact information")
            .string("contactPoint", "BT-41, BT-56", "Contact point", Contact::contactPoint)
            .string("telephone", "BT-42, BT-57", "Contact telephone number", Contact::telephone)
            .string("email", "BT-43, BT-58", "Contact email address", Contact::email)
            .build(v -> Contact.builder()
                    .contactPoint(v.get("contactPoint"))
                    .telephone(v.get("telephone"))
                    .email(v.get("email"))
                    .build());

    static final Shape<Period> PERIOD = Shape.<Period>named("Period", "BG-14, BG-26", "A period of time")
            .date("startDate", "BT-73, BT-134", "Start date", Period::startDate)
            .date("endDate", "BT-74, BT-135", "End date", Period::endDate)
            .build(v -> Period.of(v.get("startDate"), v.get("endDate")));

    static final Shape<InvoiceNote> NOTE = Shape.<InvoiceNote>named("InvoiceNote", "BG-1", "Invoice note")
            .string("text", "BT-22", "Invoice note", InvoiceNote::text).required()
            .string("subjectCode", "BT-21", "Invoice note subject code (UNTDID 4451)", InvoiceNote::subjectCode)
            .build(v -> InvoiceNote.of(v.get("text"), v.get("subjectCode")));

    static final Shape<ProcessControl> PROCESS_CONTROL = Shape.<ProcessControl>named("ProcessControl", "BG-2",
            "Process control")
            .string("specificationIdentifier", "BT-24", "Specification identifier",
                    ProcessControl::specificationIdentifier).required()
            .string("businessProcessType", "BT-23", "Business process type", ProcessControl::businessProcessType)
            .build(v -> ProcessControl.of(v.get("specificationIdentifier"), v.get("businessProcessType")));

    static final Shape<PrecedingInvoiceReference> PRECEDING_INVOICE = Shape.<PrecedingInvoiceReference>named(
            "PrecedingInvoiceReference", "BG-3", "Preceding invoice reference")
            .string("number", "BT-25", "Preceding invoice number", PrecedingInvoiceReference::number).required()
            .date("issueDate", "BT-26", "Preceding invoice issue date", PrecedingInvoiceReference::issueDate)
            .build(v -> PrecedingInvoiceReference.of(v.get("number"), v.get("issueDate")));

    static final Shape<Seller> SELLER = Shape.<Seller>named("Seller", "BG-4", "Seller")
            .string("name", "BT-27", "Seller name", Seller::name)
            .string("tradingName", "BT-28", "Seller trading name", Seller::tradingName)
            .list("identifiers", "BT-29", "Seller identifiers", IDENTIFIER, Seller::identifiers)
            .object("legalRegistrationIdentifier", "BT-30", "Seller legal registration identifier", IDENTIFIER,
                    Seller::legalRegistrationIdentifier)
            .string("vatIdentifier", "BT-31", "Seller VAT identifier", Seller::vatIdentifier)
            .string("taxRegistrationIdentifier", "BT-32", "Seller tax registration identifier",
                    Seller::taxRegistrationIdentifier)
            .string("additionalLegalInformation", "BT-33", "Seller additional legal information",
                    Seller::additionalLegalInformation)
            .object("electronicAddress", "BT-34", "Seller electronic address", ELECTRONIC_ADDRESS,
                    Seller::electronicAddress)
            .object("postalAddress", "BG-5", "Seller postal address", POSTAL_ADDRESS, Seller::postalAddress)
            .object("contact", "BG-6", "Seller contact", CONTACT, Seller::contact)
            .build(v -> Seller.builder()
                    .name(v.get("name"))
                    .tradingName(v.get("tradingName"))
                    .identifiers(v.<Identifier>list("identifiers"))
                    .legalRegistrationIdentifier(v.get("legalRegistrationIdentifier"))
                    .vatIdentifier(v.get("vatIdentifier"))
                    .taxRegistrationIdentifier(v.get("taxRegistrationIdentifier"))
                    .additionalLegalInformation(v.get("additionalLegalInformation"))
                    .electronicAddress(v.get("electronicAddress"))
                    .postalAddress(v.get("postalAddress"))
                    .contact(v.get("contact"))
                    .build());

    static final Shape<Buyer> BUYER = Shape.<Buyer>named("Buyer", "BG-7", "Buyer")
            .string("name", "BT-44", "Buyer name", Buyer::name)
            .string("tradingName", "BT-45", "Buyer trading name", Buyer::tradingName)
            .object("identifier", "BT-46", "Buyer identifier", IDENTIFIER, Buyer::identifier)
            .object("legalRegistrationIdentifier", "BT-47", "Buyer legal registration identifier", IDENTIFIER,
                    Buyer::legalRegistrationIdentifier)
            .string("vatIdentifier", "BT-48", "Buyer VAT identifier", Buyer::vatIdentifier)
            .object("electronicAddress", "BT-49", "Buyer electronic address", ELECTRONIC_ADDRESS,
                    Buyer::electronicAddress)
            .object("postalAddress", "BG-8", "Buyer postal address", POSTAL_ADDRESS, Buyer::postalAddress)
            .object("contact", "BG-9", "Buyer contact", CONTACT, Buyer::contact)
            .build(v -> Buyer.builder()
                    .name(v.get("name"))
                    .tradingName(v.get("tradingName"))
                    .identifier(v.get("identifier"))
                    .legalRegistrationIdentifier(v.get("legalRegistrationIdentifier"))
                    .vatIdentifier(v.get("vatIdentifier"))
                    .electronicAddress(v.get("electronicAddress"))
                    .postalAddress(v.get("postalAddress"))
                    .contact(v.get("contact"))
                    .build());

    static final Shape<Payee> PAYEE = Shape.<Payee>named("Payee", "BG-10", "Payee")
            .string("name", "BT-59", "Payee name", Payee::name)
            .object("identifier", "BT-60", "Payee identifier", IDENTIFIER, Payee::identifier)
            .object("legalRegistrationIdentifier", "BT-61", "Payee legal registration identifier", IDENTIFIER,
                    Payee::legalRegistrationIdentifier)
            .build(v -> Payee.builder()
                    .name(v.get("name"))
                    .identifier(v.get("identifier"))
                    .legalRegistrationIdentifier(v.get("legalRegistrationIdentifier"))
                    .build());

    static final Shape<SellerTaxRepresentative> TAX_REPRESENTATIVE = Shape.<SellerTaxRepresentative>named(
            "SellerTaxRepresentative", "BG-11", "Seller tax representative party")
            .string("name", "BT-62", "Seller tax representative name", SellerTaxRepresentative::name)
            .string("vatIdentifier", "BT-63", "Seller tax representative VAT identifier",
                    SellerTaxRepresentative::vatIdentifier)
            .object("postalAddress", "BG-12", "Seller tax representative postal address", POSTAL_ADDRESS,
                    SellerTaxRepresentative::postalAddress)
            .build(v -> SellerTaxRepresentative.builder()
                    .name(v.get("name"))
                    .vatIdentifier(v.get("vatIdentifier"))
                    .postalAddress(v.get("postalAddress"))
                    .build());

    static final Shape<DeliveryInformation> DELIVERY = Shape.<DeliveryInformation>named("DeliveryInformation",
            "BG-13", "Delivery information")
            .string("deliverToPartyName", "BT-70", "Deliver to party name", DeliveryInformation::deliverToPartyName)
            .object("deliverToLocationIdentifier", "BT-71", "Deliver to location identifier", IDENTIFIER,
                    DeliveryInformation::deliverToLocationIdentifier)
            .date("actualDeliveryDate", "BT-72", "Actual delivery date", DeliveryInformation::actualDeliveryDate)
            .object("invoicingPeriod", "BG-14", "Invoicing period", PERIOD, DeliveryInformation::invoicingPeriod)
            .object("deliverToAddress", "BG-15", "Deliver to address", POSTAL_ADDRESS,
                    DeliveryInformation::deliverToAddress)
            .build(v -> DeliveryInformation.builder()
                    .deliverToPartyName(v.get("deliverToPartyName"))
                    .deliverToLocationIdentifier(v.get("deliverToLocationIdentifier"))
                    .actualDeliveryDate(v.get("actualDeliveryDate"))
                    .invoicingPeriod(v.get("invoicingPeriod"))
                    .deliverToAddress(v.get("deliverToAddress"))
                    .build());

    static final Shape<CreditTransfer> CREDIT_TRANSFER = Shape.<CreditTransfer>named("CreditTransfer", "BG-17",
            "Credit transfer")
            .string("accountIdentifier", "BT-84", "Payment account identifier, such as an IBAN",
                    CreditTransfer::accountIdentifier)
            .string("accountName", "BT-85", "Payment account name", CreditTransfer::accountName)
            .string("serviceProviderIdentifier", "BT-86", "Payment service provider identifier, such as a BIC",
                    CreditTransfer::serviceProviderIdentifier)
            .build(v -> CreditTransfer.builder()
                    .accountIdentifier(v.get("accountIdentifier"))
                    .accountName(v.get("accountName"))
                    .serviceProviderIdentifier(v.get("serviceProviderIdentifier"))
                    .build());

    static final Shape<PaymentCard> PAYMENT_CARD = Shape.<PaymentCard>named("PaymentCard", "BG-18",
            "Payment card information")
            .string("primaryAccountNumber", "BT-87", "Payment card primary account number, at most the first six "
                    + "and the last four digits", PaymentCard::primaryAccountNumber).required()
            .string("holderName", "BT-88", "Payment card holder name", PaymentCard::holderName)
            .build(v -> PaymentCard.of(v.get("primaryAccountNumber"), v.get("holderName")));

    static final Shape<DirectDebit> DIRECT_DEBIT = Shape.<DirectDebit>named("DirectDebit", "BG-19", "Direct debit")
            .string("mandateReference", "BT-89", "Mandate reference identifier", DirectDebit::mandateReference)
            .string("creditorIdentifier", "BT-90", "Bank assigned creditor identifier",
                    DirectDebit::creditorIdentifier)
            .string("debitedAccountIdentifier", "BT-91", "Debited account identifier",
                    DirectDebit::debitedAccountIdentifier)
            .build(v -> DirectDebit.builder()
                    .mandateReference(v.get("mandateReference"))
                    .creditorIdentifier(v.get("creditorIdentifier"))
                    .debitedAccountIdentifier(v.get("debitedAccountIdentifier"))
                    .build());

    static final Shape<PaymentInstructions> PAYMENT = Shape.<PaymentInstructions>named("PaymentInstructions",
            "BG-16", "Payment instructions")
            .string("paymentMeansTypeCode", "BT-81", "Payment means type code (UNTDID 4461)",
                    PaymentInstructions::paymentMeansTypeCode)
            .string("paymentMeansText", "BT-82", "Payment means text", PaymentInstructions::paymentMeansText)
            .string("remittanceInformation", "BT-83", "Remittance information",
                    PaymentInstructions::remittanceInformation)
            .list("creditTransfers", "BG-17", "Credit transfers", CREDIT_TRANSFER,
                    PaymentInstructions::creditTransfers)
            .object("paymentCard", "BG-18", "Payment card information", PAYMENT_CARD,
                    PaymentInstructions::paymentCard)
            .object("directDebit", "BG-19", "Direct debit", DIRECT_DEBIT, PaymentInstructions::directDebit)
            .build(v -> PaymentInstructions.builder()
                    .paymentMeansTypeCode(v.get("paymentMeansTypeCode"))
                    .paymentMeansText(v.get("paymentMeansText"))
                    .remittanceInformation(v.get("remittanceInformation"))
                    .creditTransfers(v.<CreditTransfer>list("creditTransfers"))
                    .paymentCard(v.get("paymentCard"))
                    .directDebit(v.get("directDebit"))
                    .build());

    static final Shape<DocumentAllowanceCharge> DOCUMENT_ALLOWANCE_CHARGE = Shape.<DocumentAllowanceCharge>named(
            "DocumentAllowanceCharge", "BG-20, BG-21", "Document level allowance or charge")
            .decimal("amount", "BT-92, BT-99", "Amount without VAT", DocumentAllowanceCharge::amount, Amount::of)
            .decimal("baseAmount", "BT-93, BT-100", "Base amount", DocumentAllowanceCharge::baseAmount, Amount::of)
            .decimal("percentage", "BT-94, BT-101", "Percentage", DocumentAllowanceCharge::percentage,
                    Percentage::of)
            .code("vatCategory", "BT-95, BT-102", "VAT category code (UNTDID 5305)",
                    DocumentAllowanceCharge::vatCategory, VatCategory::code, VatCategory::of)
            .decimal("vatRate", "BT-96, BT-103", "VAT rate", DocumentAllowanceCharge::vatRate, Percentage::of)
            .string("reason", "BT-97, BT-104", "Reason", DocumentAllowanceCharge::reason)
            .string("reasonCode", "BT-98, BT-105", "Reason code (UNTDID 5189 for allowances, UNTDID 7161 for "
                    + "charges)", DocumentAllowanceCharge::reasonCode)
            .string("vatExemptionReason", "BT-173, BT-175", "VAT exemption reason text (Factur-X EXTENDED only)",
                    DocumentAllowanceCharge::vatExemptionReason)
            .string("vatExemptionReasonCode", "BT-174, BT-176", "VAT exemption reason code (VATEX, Factur-X "
                    + "EXTENDED only)", DocumentAllowanceCharge::vatExemptionReasonCode)
            .build(v -> DocumentAllowanceCharge.builder()
                    .amount(v.get("amount"))
                    .baseAmount(v.get("baseAmount"))
                    .percentage(v.get("percentage"))
                    .vatCategory(v.get("vatCategory"))
                    .vatRate(v.get("vatRate"))
                    .reason(v.get("reason"))
                    .reasonCode(v.get("reasonCode"))
                    .vatExemptionReason(v.get("vatExemptionReason"))
                    .vatExemptionReasonCode(v.get("vatExemptionReasonCode"))
                    .build());

    static final Shape<DocumentTotals> TOTALS = Shape.<DocumentTotals>named("DocumentTotals", "BG-22",
            "Document totals")
            .decimal("sumOfLineNetAmounts", "BT-106", "Sum of invoice line net amounts",
                    DocumentTotals::sumOfLineNetAmounts, Amount::of)
            .decimal("sumOfAllowances", "BT-107", "Sum of allowances on document level",
                    DocumentTotals::sumOfAllowances, Amount::of)
            .decimal("sumOfCharges", "BT-108", "Sum of charges on document level", DocumentTotals::sumOfCharges,
                    Amount::of)
            .decimal("totalWithoutVat", "BT-109", "Invoice total amount without VAT",
                    DocumentTotals::totalWithoutVat, Amount::of)
            .decimal("totalVat", "BT-110", "Invoice total VAT amount", DocumentTotals::totalVat, Amount::of)
            .decimal("totalVatInAccountingCurrency", "BT-111", "Invoice total VAT amount in accounting currency",
                    DocumentTotals::totalVatInAccountingCurrency, Amount::of)
            .decimal("totalWithVat", "BT-112", "Invoice total amount with VAT", DocumentTotals::totalWithVat,
                    Amount::of)
            .decimal("paidAmount", "BT-113", "Paid amount", DocumentTotals::paidAmount, Amount::of)
            .decimal("roundingAmount", "BT-114", "Rounding amount", DocumentTotals::roundingAmount, Amount::of)
            .decimal("amountDueForPayment", "BT-115", "Amount due for payment",
                    DocumentTotals::amountDueForPayment, Amount::of)
            .build(v -> DocumentTotals.builder()
                    .sumOfLineNetAmounts(v.get("sumOfLineNetAmounts"))
                    .sumOfAllowances(v.get("sumOfAllowances"))
                    .sumOfCharges(v.get("sumOfCharges"))
                    .totalWithoutVat(v.get("totalWithoutVat"))
                    .totalVat(v.get("totalVat"))
                    .totalVatInAccountingCurrency(v.get("totalVatInAccountingCurrency"))
                    .totalWithVat(v.get("totalWithVat"))
                    .paidAmount(v.get("paidAmount"))
                    .roundingAmount(v.get("roundingAmount"))
                    .amountDueForPayment(v.get("amountDueForPayment"))
                    .build());

    static final Shape<VatBreakdown> VAT_BREAKDOWN = Shape.<VatBreakdown>named("VatBreakdown", "BG-23",
            "VAT breakdown")
            .decimal("taxableAmount", "BT-116", "VAT category taxable amount", VatBreakdown::taxableAmount,
                    Amount::of)
            .decimal("taxAmount", "BT-117", "VAT category tax amount", VatBreakdown::taxAmount, Amount::of)
            .code("category", "BT-118", "VAT category code (UNTDID 5305)", VatBreakdown::category,
                    VatCategory::code, VatCategory::of)
            .decimal("rate", "BT-119", "VAT category rate", VatBreakdown::rate, Percentage::of)
            .string("exemptionReason", "BT-120", "VAT exemption reason text", VatBreakdown::exemptionReason)
            .string("exemptionReasonCode", "BT-121", "VAT exemption reason code (VATEX)",
                    VatBreakdown::exemptionReasonCode)
            .build(v -> VatBreakdown.builder()
                    .taxableAmount(v.get("taxableAmount"))
                    .taxAmount(v.get("taxAmount"))
                    .category(v.get("category"))
                    .rate(v.get("rate"))
                    .exemptionReason(v.get("exemptionReason"))
                    .exemptionReasonCode(v.get("exemptionReasonCode"))
                    .build());

    static final Shape<Attachment> ATTACHMENT = Shape.<Attachment>named("Attachment", "BT-125",
            "Attached document")
            .binary("content", "BT-125", "The content of the document in Base64", Attachment::content).required()
            .code("mimeCode", "BT-125-1", "Attached document MIME code", Attachment::mimeCode, MimeCode::code,
                    MimeCode::of)
            .string("filename", "BT-125-2", "Attached document file name", Attachment::filename)
            .build(v -> Attachment.of(v.get("content"), v.get("mimeCode"), v.get("filename")));

    static final Shape<AdditionalDocument> ADDITIONAL_DOCUMENT = Shape.<AdditionalDocument>named(
            "AdditionalDocument", "BG-24", "Additional supporting document")
            .string("reference", "BT-122", "Supporting document reference", AdditionalDocument::reference)
            .string("description", "BT-123", "Supporting document description", AdditionalDocument::description)
            .string("externalLocation", "BT-124", "External document location", AdditionalDocument::externalLocation)
            .object("attachment", "BT-125", "Attached document", ATTACHMENT, AdditionalDocument::attachment)
            .build(v -> AdditionalDocument.builder()
                    .reference(v.get("reference"))
                    .description(v.get("description"))
                    .externalLocation(v.get("externalLocation"))
                    .attachment(v.get("attachment"))
                    .build());

    static final Shape<LineAllowanceCharge> LINE_ALLOWANCE_CHARGE = Shape.<LineAllowanceCharge>named(
            "LineAllowanceCharge", "BG-27, BG-28", "Invoice line allowance or charge")
            .decimal("amount", "BT-136, BT-141", "Amount without VAT", LineAllowanceCharge::amount, Amount::of)
            .decimal("baseAmount", "BT-137, BT-142", "Base amount", LineAllowanceCharge::baseAmount, Amount::of)
            .decimal("percentage", "BT-138, BT-143", "Percentage", LineAllowanceCharge::percentage, Percentage::of)
            .string("reason", "BT-139, BT-144", "Reason", LineAllowanceCharge::reason)
            .string("reasonCode", "BT-140, BT-145", "Reason code (UNTDID 5189 for allowances, UNTDID 7161 for "
                    + "charges)", LineAllowanceCharge::reasonCode)
            .build(v -> LineAllowanceCharge.builder()
                    .amount(v.get("amount"))
                    .baseAmount(v.get("baseAmount"))
                    .percentage(v.get("percentage"))
                    .reason(v.get("reason"))
                    .reasonCode(v.get("reasonCode"))
                    .build());

    static final Shape<PriceDetails> PRICE = Shape.<PriceDetails>named("PriceDetails", "BG-29", "Price details")
            .decimal("netPrice", "BT-146", "Item net price", PriceDetails::netPrice, UnitPrice::of)
            .decimal("discount", "BT-147", "Item price discount", PriceDetails::discount, UnitPrice::of)
            .decimal("grossPrice", "BT-148", "Item gross price", PriceDetails::grossPrice, UnitPrice::of)
            .decimal("baseQuantity", "BT-149", "Item price base quantity", PriceDetails::baseQuantity, Quantity::of)
            .string("baseQuantityUnitCode", "BT-150", "Item price base quantity unit of measure code",
                    PriceDetails::baseQuantityUnitCode)
            .build(v -> PriceDetails.builder()
                    .netPrice(v.get("netPrice"))
                    .discount(v.get("discount"))
                    .grossPrice(v.get("grossPrice"))
                    .baseQuantity(v.get("baseQuantity"))
                    .baseQuantityUnitCode(v.get("baseQuantityUnitCode"))
                    .build());

    static final Shape<LineVatInformation> LINE_VAT = Shape.<LineVatInformation>named("LineVatInformation", "BG-30",
            "Line VAT information")
            .code("category", "BT-151", "Invoiced item VAT category code (UNTDID 5305)",
                    LineVatInformation::category, VatCategory::code, VatCategory::of).required()
            .decimal("rate", "BT-152", "Invoiced item VAT rate", LineVatInformation::rate, Percentage::of)
            .string("exemptionReason", "BT-X-96", "VAT exemption reason text (Factur-X EXTENDED only)",
                    LineVatInformation::exemptionReason)
            .string("exemptionReasonCode", "BT-X-97", "VAT exemption reason code (VATEX, Factur-X EXTENDED only)",
                    LineVatInformation::exemptionReasonCode)
            .build(v -> {
                LineVatInformation vat = LineVatInformation.of(v.<VatCategory>get("category"),
                        v.<Percentage>get("rate"));
                String reason = v.get("exemptionReason");
                String code = v.get("exemptionReasonCode");
                return reason == null && code == null ? vat : vat.withExemption(reason, code);
            });

    static final Shape<ItemClassification> ITEM_CLASSIFICATION = Shape.<ItemClassification>named(
            "ItemClassification", "BT-158", "Item classification identifier")
            .string("code", "BT-158", "Item classification identifier", ItemClassification::code).required()
            .string("listId", "BT-158-1", "Scheme identifier (UNTDID 7143)", ItemClassification::listId)
            .string("listVersionId", "BT-158-2", "Scheme version identifier", ItemClassification::listVersionId)
            .build(v -> ItemClassification.of(v.get("code"), v.get("listId"), v.get("listVersionId")));

    static final Shape<ItemAttribute> ITEM_ATTRIBUTE = Shape.<ItemAttribute>named("ItemAttribute", "BG-32",
            "Item attribute")
            .string("name", "BT-160", "Item attribute name", ItemAttribute::name).required()
            .string("value", "BT-161", "Item attribute value", ItemAttribute::value)
            .string("typeCode", "BT-X-11", "Item attribute type code (UNTDID 6313 and the Factur-X extension of it, "
                    + "Factur-X EXTENDED only)", ItemAttribute::typeCode)
            .build(v -> {
                ItemAttribute attribute = ItemAttribute.of(v.get("name"), v.get("value"));
                String typeCode = v.get("typeCode");
                return typeCode == null ? attribute : attribute.withTypeCode(typeCode);
            });

    static final Shape<ItemInformation> ITEM = Shape.<ItemInformation>named("ItemInformation", "BG-31",
            "Item information")
            .string("name", "BT-153", "Item name", ItemInformation::name)
            .string("description", "BT-154", "Item description", ItemInformation::description)
            .string("sellersIdentifier", "BT-155", "Item seller's identifier", ItemInformation::sellersIdentifier)
            .string("buyersIdentifier", "BT-156", "Item buyer's identifier", ItemInformation::buyersIdentifier)
            .object("standardIdentifier", "BT-157", "Item standard identifier", IDENTIFIER,
                    ItemInformation::standardIdentifier)
            .list("classifications", "BT-158", "Item classification identifiers", ITEM_CLASSIFICATION,
                    ItemInformation::classifications)
            .string("originCountry", "BT-159", "Item country of origin (ISO 3166-1 alpha-2)",
                    ItemInformation::originCountry)
            .list("attributes", "BG-32", "Item attributes", ITEM_ATTRIBUTE, ItemInformation::attributes)
            .build(v -> ItemInformation.builder()
                    .name(v.get("name"))
                    .description(v.get("description"))
                    .sellersIdentifier(v.get("sellersIdentifier"))
                    .buyersIdentifier(v.get("buyersIdentifier"))
                    .standardIdentifier(v.get("standardIdentifier"))
                    .classifications(v.<ItemClassification>list("classifications"))
                    .originCountry(v.get("originCountry"))
                    .attributes(v.<ItemAttribute>list("attributes"))
                    .build());

    static final Shape<InvoiceLine> LINE = Shape.<InvoiceLine>named("InvoiceLine", "BG-25", "Invoice line")
            .string("identifier", "BT-126", "Invoice line identifier", InvoiceLine::identifier)
            .string("parentIdentifier", "BT-X-304", "Identifier of the parent line (Factur-X EXTENDED only)",
                    InvoiceLine::parentIdentifier)
            .code("subtype", "BT-X-8", "Line subtype (Factur-X EXTENDED only): DETAIL lines count in the totals, "
                    + "GROUP and INFORMATION lines do not", InvoiceLine::subtype, LineSubtype::code,
                    InvoiceShapes::lineSubtype, "DETAIL", "GROUP", "INFORMATION")
            .string("note", "BT-127", "Invoice line note", InvoiceLine::note)
            .string("noteContentCode", "BT-X-9", "Coded invoice line note (Factur-X EXTENDED only)",
                    InvoiceLine::noteContentCode)
            .string("noteSubjectCode", "BT-X-10", "Invoice line note subject code (UNTDID 4451, Factur-X EXTENDED "
                    + "only)", InvoiceLine::noteSubjectCode)
            .object("objectIdentifier", "BT-128", "Invoice line object identifier", IDENTIFIER,
                    InvoiceLine::objectIdentifier)
            .decimal("quantity", "BT-129", "Invoiced quantity", InvoiceLine::quantity, Quantity::of)
            .string("unitCode", "BT-130", "Invoiced quantity unit of measure code (UN/ECE Rec 20 or 21)",
                    InvoiceLine::unitCode)
            .decimal("netAmount", "BT-131", "Invoice line net amount", InvoiceLine::netAmount, Amount::of)
            .string("orderLineReference", "BT-132", "Referenced purchase order line reference",
                    InvoiceLine::orderLineReference)
            .string("buyerAccountingReference", "BT-133", "Invoice line buyer accounting reference",
                    InvoiceLine::buyerAccountingReference)
            .object("period", "BG-26", "Invoice line period", PERIOD, InvoiceLine::period)
            .list("allowances", "BG-27", "Invoice line allowances", LINE_ALLOWANCE_CHARGE, InvoiceLine::allowances)
            .list("charges", "BG-28", "Invoice line charges", LINE_ALLOWANCE_CHARGE, InvoiceLine::charges)
            .object("price", "BG-29", "Price details", PRICE, InvoiceLine::price)
            .object("vat", "BG-30", "Line VAT information", LINE_VAT, InvoiceLine::vat)
            .object("item", "BG-31", "Item information", ITEM, InvoiceLine::item)
            .build(v -> InvoiceLine.builder()
                    .identifier(v.get("identifier"))
                    .parentIdentifier(v.get("parentIdentifier"))
                    .subtype(v.get("subtype"))
                    .note(v.get("note"))
                    .noteContentCode(v.get("noteContentCode"))
                    .noteSubjectCode(v.get("noteSubjectCode"))
                    .objectIdentifier(v.get("objectIdentifier"))
                    .quantity(v.get("quantity"))
                    .unitCode(v.get("unitCode"))
                    .netAmount(v.get("netAmount"))
                    .orderLineReference(v.get("orderLineReference"))
                    .buyerAccountingReference(v.get("buyerAccountingReference"))
                    .period(v.get("period"))
                    .allowances(v.<LineAllowanceCharge>list("allowances"))
                    .charges(v.<LineAllowanceCharge>list("charges"))
                    .price(v.get("price"))
                    .vat(v.get("vat"))
                    .item(v.get("item"))
                    .build());

    static final Shape<LogisticsServiceCharge> LOGISTICS_SERVICE_CHARGE = Shape.<LogisticsServiceCharge>named(
            "LogisticsServiceCharge", "BT-X-271 to BT-X-274", "Logistics service charge (Factur-X EXTENDED only); "
                    + "it counts as a document level charge")
            .string("description", "BT-X-271", "Description of the service", LogisticsServiceCharge::description)
                    .required()
            .decimal("amount", "BT-X-272", "Amount without VAT", LogisticsServiceCharge::amount, Amount::of)
                    .required()
            .code("vatCategory", "BT-X-273", "VAT category code (UNTDID 5305)", LogisticsServiceCharge::vatCategory,
                    VatCategory::code, VatCategory::of).required()
            .decimal("vatRate", "BT-X-274", "VAT rate", LogisticsServiceCharge::vatRate, Percentage::of)
            .string("vatExemptionReason", "BT-X-591", "VAT exemption reason text",
                    LogisticsServiceCharge::vatExemptionReason)
            .string("vatExemptionReasonCode", "BT-X-592", "VAT exemption reason code (VATEX)",
                    LogisticsServiceCharge::vatExemptionReasonCode)
            .build(v -> {
                LogisticsServiceCharge charge = LogisticsServiceCharge.of(v.get("description"),
                        v.<Amount>get("amount"), v.<VatCategory>get("vatCategory"), v.<Percentage>get("vatRate"));
                String reason = v.get("vatExemptionReason");
                String code = v.get("vatExemptionReasonCode");
                return reason == null && code == null ? charge : charge.withVatExemption(reason, code);
            });

    static final Shape<ThirdPartyPayment> THIRD_PARTY_PAYMENT = Shape.<ThirdPartyPayment>named(
            "ThirdPartyPayment", "BG-DEX-09", "Third party payment (XRechnung extension, UBL only); its amount "
                    + "is added to the amount due for payment")
            .string("type", "BT-DEX-001", "Third party payment type", ThirdPartyPayment::type).required()
            .decimal("amount", "BT-DEX-002", "Third party payment amount", ThirdPartyPayment::amount, Amount::of)
                    .required()
            .string("description", "BT-DEX-003", "Third party payment description", ThirdPartyPayment::description)
                    .required()
            .build(v -> ThirdPartyPayment.of(v.get("type"), v.<Amount>get("amount"), v.get("description")));

    static final Shape<Invoice> INVOICE = Shape.<Invoice>named("Invoice", null, "An EN16931 invoice")
            .string("number", "BT-1", "Invoice number", Invoice::number)
            .date("issueDate", "BT-2", "Invoice issue date", Invoice::issueDate)
            .string("typeCode", "BT-3", "Invoice type code (UNTDID 1001), for example 380 for an invoice and 381 "
                    + "for a credit note", Invoice::typeCode)
            .code("currency", "BT-5", "Invoice currency code (ISO 4217)", Invoice::currency, CurrencyCode::code,
                    CurrencyCode::of)
            .code("vatAccountingCurrency", "BT-6", "VAT accounting currency code (ISO 4217)",
                    Invoice::vatAccountingCurrency, CurrencyCode::code, CurrencyCode::of)
            .date("vatPointDate", "BT-7", "Value added tax point date", Invoice::vatPointDate)
            .code("vatPointDateCode", "BT-8", "Value added tax point date code (UNTDID 2005): 3 invoice date, "
                    + "35 delivery date, 432 payment date", Invoice::vatPointDateCode,
                    VatPointDateCode::untdid2005Code, InvoiceShapes::vatPointDateCode, "3", "35", "432")
            .date("paymentDueDate", "BT-9", "Payment due date", Invoice::paymentDueDate)
            .string("buyerReference", "BT-10", "Buyer reference, such as the Leitweg-ID of a German public buyer",
                    Invoice::buyerReference)
            .string("projectReference", "BT-11", "Project reference", Invoice::projectReference)
            .string("contractReference", "BT-12", "Contract reference", Invoice::contractReference)
            .string("purchaseOrderReference", "BT-13", "Purchase order reference", Invoice::purchaseOrderReference)
            .string("salesOrderReference", "BT-14", "Sales order reference", Invoice::salesOrderReference)
            .string("receivingAdviceReference", "BT-15", "Receiving advice reference",
                    Invoice::receivingAdviceReference)
            .string("despatchAdviceReference", "BT-16", "Despatch advice reference",
                    Invoice::despatchAdviceReference)
            .string("tenderOrLotReference", "BT-17", "Tender or lot reference", Invoice::tenderOrLotReference)
            .object("invoicedObjectIdentifier", "BT-18", "Invoiced object identifier", IDENTIFIER,
                    Invoice::invoicedObjectIdentifier)
            .string("buyerAccountingReference", "BT-19", "Buyer accounting reference",
                    Invoice::buyerAccountingReference)
            .string("paymentTerms", "BT-20", "Payment terms", Invoice::paymentTerms)
            .list("notes", "BG-1", "Invoice notes", NOTE, Invoice::notes)
            .object("processControl", "BG-2", "Process control", PROCESS_CONTROL, Invoice::processControl)
            .list("precedingInvoices", "BG-3", "Preceding invoice references", PRECEDING_INVOICE,
                    Invoice::precedingInvoices)
            .object("seller", "BG-4", "Seller", SELLER, Invoice::seller)
            .object("buyer", "BG-7", "Buyer", BUYER, Invoice::buyer)
            .object("payee", "BG-10", "Payee", PAYEE, Invoice::payee)
            .object("sellerTaxRepresentative", "BG-11", "Seller tax representative party", TAX_REPRESENTATIVE,
                    Invoice::sellerTaxRepresentative)
            .object("delivery", "BG-13", "Delivery information", DELIVERY, Invoice::delivery)
            .object("paymentInstructions", "BG-16", "Payment instructions", PAYMENT, Invoice::paymentInstructions)
            .list("allowances", "BG-20", "Document level allowances", DOCUMENT_ALLOWANCE_CHARGE, Invoice::allowances)
            .list("charges", "BG-21", "Document level charges", DOCUMENT_ALLOWANCE_CHARGE, Invoice::charges)
            .list("logisticsServiceCharges", "BT-X-271 to BT-X-274", "Logistics service charges (Factur-X "
                    + "EXTENDED only)", LOGISTICS_SERVICE_CHARGE, Invoice::logisticsServiceCharges)
            .list("thirdPartyPayments", "BG-DEX-09", "Third party payments (XRechnung extension, UBL only)",
                    THIRD_PARTY_PAYMENT, Invoice::thirdPartyPayments)
            .object("totals", "BG-22", "Document totals", TOTALS, Invoice::totals)
            .list("vatBreakdowns", "BG-23", "VAT breakdown", VAT_BREAKDOWN, Invoice::vatBreakdowns)
            .list("additionalDocuments", "BG-24", "Additional supporting documents", ADDITIONAL_DOCUMENT,
                    Invoice::additionalDocuments)
            .list("lines", "BG-25", "Invoice lines", LINE, Invoice::lines)
            .build(v -> Invoice.builder()
                    .number(v.get("number"))
                    .issueDate(v.get("issueDate"))
                    .typeCode(v.get("typeCode"))
                    .currency(v.get("currency"))
                    .vatAccountingCurrency(v.get("vatAccountingCurrency"))
                    .vatPointDate(v.get("vatPointDate"))
                    .vatPointDateCode(v.get("vatPointDateCode"))
                    .paymentDueDate(v.get("paymentDueDate"))
                    .buyerReference(v.get("buyerReference"))
                    .projectReference(v.get("projectReference"))
                    .contractReference(v.get("contractReference"))
                    .purchaseOrderReference(v.get("purchaseOrderReference"))
                    .salesOrderReference(v.get("salesOrderReference"))
                    .receivingAdviceReference(v.get("receivingAdviceReference"))
                    .despatchAdviceReference(v.get("despatchAdviceReference"))
                    .tenderOrLotReference(v.get("tenderOrLotReference"))
                    .invoicedObjectIdentifier(v.get("invoicedObjectIdentifier"))
                    .buyerAccountingReference(v.get("buyerAccountingReference"))
                    .paymentTerms(v.get("paymentTerms"))
                    .notes(v.<InvoiceNote>list("notes"))
                    .processControl(v.get("processControl"))
                    .precedingInvoices(v.<PrecedingInvoiceReference>list("precedingInvoices"))
                    .seller(v.get("seller"))
                    .buyer(v.get("buyer"))
                    .payee(v.get("payee"))
                    .sellerTaxRepresentative(v.get("sellerTaxRepresentative"))
                    .delivery(v.get("delivery"))
                    .paymentInstructions(v.get("paymentInstructions"))
                    .allowances(v.<DocumentAllowanceCharge>list("allowances"))
                    .charges(v.<DocumentAllowanceCharge>list("charges"))
                    .logisticsServiceCharges(v.<LogisticsServiceCharge>list("logisticsServiceCharges"))
                    .thirdPartyPayments(v.<ThirdPartyPayment>list("thirdPartyPayments"))
                    .totals(v.get("totals"))
                    .vatBreakdowns(v.<VatBreakdown>list("vatBreakdowns"))
                    .additionalDocuments(v.<AdditionalDocument>list("additionalDocuments"))
                    .lines(v.<InvoiceLine>list("lines"))
                    .build());

    private static LineSubtype lineSubtype(String code) {
        LineSubtype subtype = LineSubtype.forCode(code);
        // forCode also takes the code with white space around it, which the schema does not allow.
        if (subtype == null || !subtype.name().equals(code)) {
            throw new IllegalArgumentException("unknown line subtype '" + code
                    + "', expected DETAIL, GROUP or INFORMATION");
        }
        return subtype;
    }

    private InvoiceShapes() {
    }

    private static VatPointDateCode vatPointDateCode(String code) {
        VatPointDateCode result = VatPointDateCode.fromUntdid2005(code);
        if (result == null) {
            throw new IllegalArgumentException("'" + code + "' is not one of the codes 3, 35 and 432");
        }
        return result;
    }
}
