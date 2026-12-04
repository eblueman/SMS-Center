package com.eblueman.smscenter.mms.pdu;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.util.Map;
import java.nio.charset.StandardCharsets;

import org.junit.Test;

public class MmsPduHostJvmTest {

    private static byte[] notificationIndFixture() {
        return new byte[] {
                (byte) 0x8C, (byte) 0x82,             // Message-Type: Notification-Ind
                (byte) 0x8D, (byte) 0x92,             // MMS-Version: 1.2
                (byte) 0x98, 't', 'x', 0,             // Transaction-Id
                (byte) 0x83, 'h', 't', 't', 'p', ':', '/', '/',
                'e', 'x', 'a', 'm', 'p', 'l', 'e', '.', 'i', 'n', 'v', 'a', 'l', 'i', 'd', '/', 'm', 0,
                (byte) 0x88, 0x03, (byte) 0x80, 0x01, 0x3C, // Expiry: relative 60 seconds
                (byte) 0x8A, (byte) 0x80,             // Message-Class: personal
                (byte) 0x8E, 0x01, 0x10              // Message-Size: 16
        };
    }

    private static byte[] retrieveConfErrorFixture() {
        byte[] contentType = "application/vnd.wap.multipart.mixed".getBytes(StandardCharsets.US_ASCII);
        byte[] pdu = new byte[2 + 2 + 5 + 2 + 1 + contentType.length + 1];
        int offset = 0;
        pdu[offset++] = (byte) 0x8C; pdu[offset++] = (byte) 0x84; // Message-Type: Retrieve-Conf
        pdu[offset++] = (byte) 0x8D; pdu[offset++] = (byte) 0x92; // MMS-Version: 1.2
        pdu[offset++] = (byte) 0x85; pdu[offset++] = 0x04;       // Date: long-integer
        pdu[offset++] = 0x65; pdu[offset++] = 0x53; pdu[offset++] = (byte) 0xF1; pdu[offset++] = 0x00;
        pdu[offset++] = (byte) 0x99; pdu[offset++] = (byte) 0xC0; // Retrieve-Status: transient failure
        pdu[offset++] = (byte) 0x84;                              // Content-Type
        System.arraycopy(contentType, 0, pdu, offset, contentType.length);
        offset += contentType.length;
        pdu[offset] = 0;
        return pdu;
    }

    @Test
    public void actualParserEntryPointsLoadAndExecuteWithoutAndroidRuntime() {
        assertNull(ClassLoader.getSystemClassLoader().getResource("android/util/SparseArray.class"));
        try {
            Class.forName("android.util.SparseArray");
            throw new AssertionError("Android framework unexpectedly present on host runtime classpath");
        } catch (ClassNotFoundException expected) {
            // The Android SDK is compile-only for this source set.
        }

        try {
            Class.forName("android.net.Uri");
            throw new AssertionError("Android Uri unexpectedly present on host runtime classpath");
        } catch (ClassNotFoundException expected) {
            // Public Uri descriptors are retained, but Android runtime classes are not.
        }

        MmsPduParser parser = new MmsPduParser();
        assertNotNull("Valid synthetic Notification-Ind must parse on a plain JVM",
                parser.parseNotificationInd(notificationIndFixture()));
        assertNotNull("Valid synthetic error Retrieve-Conf must parse on a plain JVM",
                parser.parseRetrieveConf(retrieveConfErrorFixture()));
        assertNull(parser.parseNotificationInd(new byte[] {
                (byte) PduHeaders.MESSAGE_TYPE, (byte) PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND
        }));
        assertNull(parser.parseRetrieveConf(new byte[] {
                (byte) PduHeaders.MESSAGE_TYPE, (byte) PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF
        }));
    }

    @Test
    public void headerMapPreservesPresenceOverwriteAndNullSemantics() throws Exception {
        PduHeaders headers = new PduHeaders();
        assertFalse(headers.hasHeader(PduHeaders.MESSAGE_TYPE));

        headers.setOctet(PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND, PduHeaders.MESSAGE_TYPE);
        headers.setOctet(PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF, PduHeaders.MESSAGE_TYPE);
        assertTrue(headers.hasHeader(PduHeaders.MESSAGE_TYPE));
        assertEquals(PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF, headers.getOctet(PduHeaders.MESSAGE_TYPE));

        Field field = PduHeaders.class.getDeclaredField("mHeaderMap");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<Integer, Object> values = (Map<Integer, Object>) field.get(headers);
        values.put(PduHeaders.MESSAGE_TYPE, null);
        assertFalse("hasHeader must continue to mean non-null value, not key presence",
                headers.hasHeader(PduHeaders.MESSAGE_TYPE));
    }

    @Test
    public void partHeaderMapPreservesOverwriteAndTypedAccessors() throws Exception {
        PduPart part = new PduPart();
        part.setContentId("first".getBytes());
        part.setContentId("second".getBytes());
        assertArrayEquals("<second>".getBytes(), part.getContentId());

        part.setCharset(CharacterSets.getMibEnumValue(CharacterSets.MIMENAME_UTF_8));
        assertEquals(CharacterSets.getMibEnumValue(CharacterSets.MIMENAME_UTF_8), part.getCharset());
        part.setData(new byte[] {1, 2, 3});
        assertArrayEquals(new byte[] {1, 2, 3}, part.getData());
    }

    @Test
    public void charsetMapRetainsUtf8AndUnsupportedValueBehavior() throws Exception {
        int utf8 = CharacterSets.getMibEnumValue(CharacterSets.MIMENAME_UTF_8);
        assertEquals(CharacterSets.MIMENAME_UTF_8, CharacterSets.getMimeName(utf8));
        try {
            CharacterSets.getMimeName(Integer.MIN_VALUE);
            throw new AssertionError("Unknown MIBenum must remain unsupported");
        } catch (java.io.UnsupportedEncodingException expected) {
            // Existing API behavior.
        }
    }
}
