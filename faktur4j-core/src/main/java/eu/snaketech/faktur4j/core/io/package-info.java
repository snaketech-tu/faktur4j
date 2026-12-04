/**
 * Support for the modules that read and write invoices: a small XML tree, a hardened XML reader
 * and writer, and the exception for input that cannot be read.
 *
 * <p>Applications normally use the syntax modules (CII, UBL, JSON) instead of this package. The
 * classes here are public so that those modules can share them; they may change between minor
 * versions.
 */
package eu.snaketech.faktur4j.core.io;
