package com.eblueman.smscenter.mms.pdu;

/**
 * Stateless entry point for bounded MMS PDU parsing.
 *
 * A fresh parser instance is created for each message. The parser is not shared
 * across threads or messages.
 */
public final class MmsPduParser {
    public static final int MAX_PDU_BYTES = 8 * 1024 * 1024;
    public static final int MAX_NOTIFICATION_PDU_BYTES = 64 * 1024;

    public NotificationInd parseNotificationInd(byte[] pdu) {
        if (pdu == null || pdu.length == 0 || pdu.length > MAX_NOTIFICATION_PDU_BYTES) {
            return null;
        }
        GenericPdu parsed = parse(pdu, false);
        return parsed instanceof NotificationInd ? (NotificationInd) parsed : null;
    }

    public RetrieveConf parseRetrieveConf(byte[] pdu) {
        GenericPdu parsed = parse(pdu, true);
        return parsed instanceof RetrieveConf ? (RetrieveConf) parsed : null;
    }

    private GenericPdu parse(byte[] pdu, boolean parseContentDisposition) {
        if (pdu == null || pdu.length == 0 || pdu.length > MAX_PDU_BYTES) return null;
        try {
            return new PduParser(pdu, parseContentDisposition).parse();
        } catch (RuntimeException malformedPdu) {
            return null;
        }
    }
}
