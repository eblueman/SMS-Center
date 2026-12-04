package com.eblueman.smscenter.mms.pdu;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.util.Map;

import org.junit.Test;

public class MmsPduHostJvmTest {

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
