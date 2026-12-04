/**
 * Invoices in the UN/CEFACT Cross Industry Invoice syntax (CII, D16B), the XML of ZUGFeRD,
 * Factur-X and XRechnung-CII.
 *
 * <p>{@link eu.snaketech.faktur4j.cii.CiiWriter} turns an
 * {@link eu.snaketech.faktur4j.core.model.Invoice} into XML and
 * {@link eu.snaketech.faktur4j.cii.CiiReader} reads it back. Both follow the syntax binding of
 * CEN/TS 16931-3-3 and cover every business term of the EN16931 core invoice model.
 *
 * <pre>{@code
 * byte[] xml = CiiWriter.create().toBytes(invoice);
 * Invoice read = CiiReader.create().read(xml);
 * }</pre>
 *
 * <p>Which flavour is written depends only on the specification identifier (BT-24) of the invoice,
 * see {@link eu.snaketech.faktur4j.core.model.Specification}: the EN 16931 profile of ZUGFeRD and
 * Factur-X and XRechnung use the same elements.
 */
package eu.snaketech.faktur4j.cii;
