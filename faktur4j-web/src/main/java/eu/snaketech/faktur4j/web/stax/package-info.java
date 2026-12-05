/**
 * The part of StAX ({@code javax.xml.stream}) that faktur4j uses, for the browser.
 *
 * <p>TeaVM has no StAX. {@link eu.snaketech.faktur4j.web.StaxSubstitution} makes it take these
 * classes in place of {@code javax.xml.stream}, so that {@code XmlIo} of faktur4j-core runs
 * unchanged on top of the XML parser of the browser.
 */
package eu.snaketech.faktur4j.web.stax;
