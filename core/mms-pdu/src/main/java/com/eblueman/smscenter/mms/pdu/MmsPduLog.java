package com.eblueman.smscenter.mms.pdu;

/**
 * Deliberately inert logging adapter for imported MMS PDU code.
 *
 * PDU headers and decoded strings can contain phone numbers, URLs, subjects,
 * filenames and message content. This adapter must remain a no-op.
 */
final class MmsPduLog {
    private MmsPduLog() {}

    static void verbose(String tag, String message) {}
    static void verbose(String tag, String message, Throwable error) {}
    static void info(String tag, String message) {}
    static void info(String tag, String message, Throwable error) {}
    static void warning(String tag, String message) {}
    static void warning(String tag, String message, Throwable error) {}
    static void error(String tag, String message) {}
    static void error(String tag, String message, Throwable error) {}
}
