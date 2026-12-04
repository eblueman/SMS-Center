/*
 * Copyright (C) 2026 The Android Open Source Project
 * Copyright (C) 2026 OpenAI
 *
 * Adapted by SMS-Center project; see core/mms-pdu/NOTICE.md for framework test-fixture attribution.
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.eblueman.smscenter.mms.pdu;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.net.Uri;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.eblueman.smscenter.mms.ContentType;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

@RunWith(AndroidJUnit4.class)
public class MmsPduParserHardeningTest {

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    private static Context targetContext() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    private static NotificationInd createNotification() throws Exception {
        NotificationInd notification = new NotificationInd();
        notification.setTransactionId(ascii("tx-2026-01"));
        notification.setMmsVersion(PduHeaders.MMS_VERSION_1_2);
        notification.setFrom(new EncodedStringValue(ascii("+15551234567")));
        notification.setMessageClass(ascii(PduHeaders.MESSAGE_CLASS_PERSONAL_STR));
        notification.setMessageSize(4096);
        notification.setExpiry(3600);
        notification.setContentLocation(ascii("https://mmsc.example.invalid/mms/opaque"));
        return notification;
    }

    private static SendReq createSendRequest(int partCount, String prefix) throws Exception {
        SendReq request = new SendReq();
        request.setTo(new EncodedStringValue[] {
                new EncodedStringValue(ascii("+15557654321"))
        });
        PduBody body = new PduBody();
        for (int i = 0; i < partCount; i++) {
            PduPart part = new PduPart();
            part.setContentType(ascii(i % 2 == 0 ? "text/plain" : "application/octet-stream"));
            part.setContentId(ascii("<" + prefix + "-" + i + ">"));
            part.setContentLocation(ascii(prefix + "-" + i + ".bin"));
            part.setData(ascii("part-" + i));
            body.addPart(part);
        }
        request.setBody(body);
        return request;
    }

    private static SendReq createSendRequest(
            int partCount, String prefix, String contentType) throws Exception {
        SendReq request = createSendRequest(partCount, prefix);
        request.setContentType(ascii(contentType));
        request.getPduHeaders().setTextString(ascii(prefix + "-message-id"), PduHeaders.MESSAGE_ID);
        request.setDate(1_700_000_000L);
        return request;
    }

    /**
     * PduComposer currently serializes MESSAGE_SIZE through its EXPIRY value-length
     * path. MESSAGE_SIZE is a Long-Integer on the wire, so normalize that one
     * composer-only field in this parser fixture rather than weakening the
     * parser assertion or testing a non-conforming PDU.
     */
    private static byte[] toWireValidNotificationPdu(byte[] composerPdu) {
        byte[] composerEncoding = new byte[] {
                (byte) PduHeaders.MESSAGE_SIZE,
                (byte) 0x04,
                (byte) PduHeaders.VALUE_RELATIVE_TOKEN,
                (byte) 0x02,
                (byte) 0x10,
                (byte) 0x00
        };
        byte[] wireEncoding = new byte[] {
                (byte) PduHeaders.MESSAGE_SIZE,
                (byte) 0x02,
                (byte) 0x10,
                (byte) 0x00
        };
        int offset = -1;
        for (int i = 0; i <= composerPdu.length - composerEncoding.length; i++) {
            boolean matches = true;
            for (int j = 0; j < composerEncoding.length; j++) {
                if (composerPdu[i + j] != composerEncoding[j]) {
                    matches = false;
                    break;
                }
            }
            if (matches) {
                if (offset >= 0) {
                    throw new IllegalArgumentException("Ambiguous MESSAGE_SIZE in test fixture");
                }
                offset = i;
            }
        }
        if (offset < 0) {
            throw new IllegalArgumentException("Composer MESSAGE_SIZE encoding not found");
        }

        byte[] normalized = new byte[composerPdu.length
                - composerEncoding.length + wireEncoding.length];
        System.arraycopy(composerPdu, 0, normalized, 0, offset);
        System.arraycopy(wireEncoding, 0, normalized, offset, wireEncoding.length);
        System.arraycopy(
                composerPdu,
                offset + composerEncoding.length,
                normalized,
                offset + wireEncoding.length,
                composerPdu.length - offset - composerEncoding.length);
        return normalized;
    }

    @Test
    public void parsesValidNotificationInd() throws Exception {
        NotificationInd input = createNotification();
        byte[] encoded = new PduComposer(targetContext(), input).make();
        assertNotNull(encoded);
        encoded = toWireValidNotificationPdu(encoded);

        long parseStartedAtSeconds = System.currentTimeMillis() / 1000;
        NotificationInd parsed = new MmsPduParser().parseNotificationInd(encoded);
        long parseFinishedAtSeconds = System.currentTimeMillis() / 1000;
        assertNotNull(parsed);
        assertArrayEquals(input.getTransactionId(), parsed.getTransactionId());
        assertArrayEquals(input.getContentLocation(), parsed.getContentLocation());
        assertEquals(input.getMessageSize(), parsed.getMessageSize());
        // EXPIRY is encoded as a relative Delta-seconds value. The parser
        // normalizes VALUE_RELATIVE_TOKEN to an absolute Unix timestamp.
        assertTrue("Relative expiry must be converted to an absolute timestamp",
                parsed.getExpiry() >= parseStartedAtSeconds + input.getExpiry());
        assertTrue("Expiry must remain within the encoded relative interval",
                parsed.getExpiry() <= parseFinishedAtSeconds + input.getExpiry());
    }

    @Test
    public void composerSerializesUriBackedPartWithoutChangingData() throws Exception {
        byte[] expected = ascii("uri-backed-mms-payload");
        File source = File.createTempFile("mms-uri-part-", ".bin", targetContext().getCacheDir());
        try {
            try (FileOutputStream output = new FileOutputStream(source)) {
                output.write(expected);
            }

            SendReq input = createSendRequest(1, "uri-backed");
            PduPart part = input.getBody().getPart(0);
            part.setData(null);
            part.setDataUri(Uri.fromFile(source));

            byte[] encoded = new PduComposer(targetContext(), input).make();
            assertNotNull("Composer must serialize a URI-backed part", encoded);
            assertTrue("Serialized PDU must contain the exact URI-backed part bytes",
                    containsBytes(encoded, expected));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            source.delete();
        }
    }

    private static boolean containsBytes(byte[] haystack, byte[] needle) {
        if (needle.length == 0 || haystack.length < needle.length) return false;
        for (int i = 0; i <= haystack.length - needle.length; i++) {
            boolean matches = true;
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    matches = false;
                    break;
                }
            }
            if (matches) return true;
        }
        return false;
    }

    @Test
    public void parsesMultipartBodyAndPreservesPartCount() throws Exception {
        SendReq input = createSendRequest(2, "roundtrip");
        byte[] encoded = new PduComposer(targetContext(), input).make();
        assertNotNull(encoded);

        GenericPdu parsed = new PduParser(encoded, false).parse();
        assertTrue(parsed instanceof SendReq);
        assertNotNull(((SendReq) parsed).getBody());
        assertEquals(2, ((SendReq) parsed).getBody().getPartsNum());
    }

    @Test
    public void parsesRetrieveConfMultipartRelatedWithAllParts() throws Exception {
        SendReq input = createSendRequest(
                2, "retrieve-related", ContentType.MMS_MULTIPART_RELATED);
        byte[] encoded = new PduComposer(targetContext(), input).make();
        assertNotNull(encoded);
        assertEquals((byte) 0x8C, encoded[0]);
        assertEquals((byte) PduHeaders.MESSAGE_TYPE_SEND_REQ, encoded[1]);
        encoded[1] = (byte) PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF;

        RetrieveConf parsed = new MmsPduParser().parseRetrieveConf(encoded);
        assertNotNull(parsed);
        assertNotNull(parsed.getBody());
        assertEquals(2, parsed.getBody().getPartsNum());
    }

    @Test
    public void parsesRetrieveConfMultipartAlternativeKeepingFirstPart() throws Exception {
        SendReq input = createSendRequest(
                2, "retrieve-alternative", ContentType.MMS_MULTIPART_ALTERNATIVE);
        byte[] encoded = new PduComposer(targetContext(), input).make();
        assertNotNull(encoded);
        assertEquals((byte) 0x8C, encoded[0]);
        assertEquals((byte) PduHeaders.MESSAGE_TYPE_SEND_REQ, encoded[1]);
        encoded[1] = (byte) PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF;

        RetrieveConf parsed = new MmsPduParser().parseRetrieveConf(encoded);
        assertNotNull(parsed);
        assertNotNull(parsed.getBody());
        assertEquals(1, parsed.getBody().getPartsNum());
    }

    @Test
    public void rejectsPartCountAboveProductLimit() throws Exception {
        SendReq input = createSendRequest(65, "too-many");
        byte[] encoded = new PduComposer(targetContext(), input).make();
        assertNotNull(encoded);
        assertNull(new PduParser(encoded, false).parse());
    }

    @Test
    public void rejectsNotificationIndAboveDedicatedLimit() throws Exception {
        byte[] valid = new PduComposer(targetContext(), createNotification()).make();
        assertNotNull(valid);
        assertTrue(valid.length <= MmsPduParser.MAX_NOTIFICATION_PDU_BYTES);

        byte[] oversized = Arrays.copyOf(
                valid, MmsPduParser.MAX_NOTIFICATION_PDU_BYTES + 1);
        assertNull(new MmsPduParser().parseNotificationInd(oversized));
    }

    @Test
    public void rejectsRetrieveConfAboveHardByteLimit() {
        byte[] oversized = new byte[MmsPduParser.MAX_PDU_BYTES + 1];
        assertNull(new MmsPduParser().parseRetrieveConf(oversized));
    }

    @Test
    public void rejectsMalformedHugePartHeaderWithoutAllocation() {
        byte[] pduData = new byte[] {
                (byte) 0x8C, (byte) 0x80,
                (byte) 0x98, (byte) '1', (byte) '2', (byte) '3', (byte) 0x00,
                (byte) 0x8D, (byte) 0x90,
                (byte) 0x89, (byte) 0x01, (byte) 0x81,
                (byte) 0x84, (byte) 0xA3,
                (byte) 0x01,
                (byte) 0x87, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0x7F,
                (byte) 0x00,
                (byte) 0x83
        };
        assertNull(new PduParser(pduData, false).parse());
    }

    @Test
    public void rejectsInvalidContentTypeIndexWithoutArrayBoundsFailure() {
        byte[] invalidWellKnownType = new byte[] {(byte) 0xFF};
        assertNull(PduParser.parseContentType(
                new ByteArrayInputStream(invalidWellKnownType),
                new android.util.SparseArray<>()));
    }

    @Test
    public void malformedElementDescriptorDoesNotThrowNullPointer() {
        byte[] pduData = new byte[] {
                (byte) 0x8C, (byte) 0x80,
                (byte) 0x98, (byte) '1', (byte) '2', (byte) '3', (byte) 0x00,
                (byte) 0x8D, (byte) 0x90,
                (byte) 0x89, (byte) 0x01, (byte) 0x81,
                (byte) 0x84, (byte) 0xA3,
                (byte) 0xB2, (byte) 0x03, (byte) 0xA3, (byte) 0x83, (byte) 0x80
        };
        try {
            new PduParser(pduData, false).parse();
        } catch (NullPointerException error) {
            fail("Malformed element descriptor must not escape as NullPointerException");
        }
    }

    @Test
    public void emptyCharsetDoesNotThrowNullPointer() {
        byte[] pduData = new byte[] {
                (byte) 0x8C, (byte) 0x80,
                (byte) 0x98, (byte) '1', (byte) '2', (byte) '3', (byte) 0x00,
                (byte) 0x8D, (byte) 0x90,
                (byte) 0x89, (byte) 0x01, (byte) 0x81,
                (byte) 0x84, (byte) 0x03, (byte) 0xA3, (byte) 0x81, (byte) 0x00
        };
        try {
            new PduParser(pduData, false).parse();
        } catch (NullPointerException error) {
            fail("Empty charset must not escape as NullPointerException");
        }
    }

    @Test
    public void negativeContentTypeLengthDoesNotCauseOutOfMemory() {
        byte[] pdu = new byte[] {
                (byte) 0x84, (byte) 0x1F, (byte) 0x88, (byte) 0x80,
                (byte) 0x80, (byte) 0x80, (byte) 0x00, (byte) 0x83
        };
        try {
            new PduParser(pdu, false).parse();
        } catch (OutOfMemoryError error) {
            fail("Negative content type length must not cause allocation");
        }
    }

    @Test
    public void parserInstancesDoNotShareMutableContentTypeState() throws Exception {
        byte[] first = new PduComposer(targetContext(), createSendRequest(2, "first")).make();
        byte[] second = new PduComposer(targetContext(), createSendRequest(3, "second")).make();
        assertNotNull(first);
        assertNotNull(second);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Boolean>> tasks = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                final boolean useFirst = (i % 2 == 0);
                tasks.add(() -> {
                    byte[] source = useFirst ? first : second;
                    GenericPdu parsed = new PduParser(source, false).parse();
                    if (!(parsed instanceof SendReq)) return false;
                    int expected = useFirst ? 2 : 3;
                    return ((SendReq) parsed).getBody().getPartsNum() == expected;
                });
            }
            for (Future<Boolean> result : executor.invokeAll(tasks)) {
                assertTrue(result.get());
            }
        } finally {
            executor.shutdownNow();
        }
    }
    @Test
    public void rejectsOverlongWapHeaderString() throws Exception {
        NotificationInd input = createNotification();
        byte[] longLocation = new byte[4097];
        Arrays.fill(longLocation, (byte) 'x');
        input.setContentLocation(longLocation);

        byte[] encoded = new PduComposer(targetContext(), input).make();
        assertNotNull(encoded);
        assertNull(new MmsPduParser().parseNotificationInd(encoded));
    }

    @Test
    public void rejectsContentTypeParameterThatExceedsDeclaredLength() {
        // The Content-Type declares two bytes after its media type, but the
        // parameter's WAP text string consumes three bytes (including NUL).
        // The parser must reject it instead of accepting a type after crossing
        // the declared parameter boundary.
        byte[] malformed = new byte[] {
                (byte) 0x02,
                (byte) 0x80,
                (byte) PduPart.P_TYPE,
                (byte) 'x',
                (byte) 0x00
        };

        assertNull(PduParser.parseContentType(
                new java.io.ByteArrayInputStream(malformed),
                new android.util.SparseArray<>()));
    }

    @Test
    public void rejectsUintvarLongerThanFiveOctets() {
        byte[] overlong = new byte[] {
                (byte) 0x80, (byte) 0x80, (byte) 0x80,
                (byte) 0x80, (byte) 0x80, (byte) 0x00
        };
        assertEquals(-1, PduParser.parseUnsignedInt(new ByteArrayInputStream(overlong)));
    }

    @Test
    public void enforcesUintvarProductSizeBoundary() {
        byte[] atLimit = new byte[] {
                (byte) 0x84, (byte) 0x80, (byte) 0x80, (byte) 0x00
        };
        byte[] aboveLimit = new byte[] {
                (byte) 0x84, (byte) 0x80, (byte) 0x80, (byte) 0x01
        };
        assertEquals(MmsPduParser.MAX_PDU_BYTES,
                PduParser.parseUnsignedInt(new ByteArrayInputStream(atLimit)));
        assertEquals(-1,
                PduParser.parseUnsignedInt(new ByteArrayInputStream(aboveLimit)));
    }

    @Test
    public void acceptsLongIntegerMaximumAndRejectsOverflow() {
        byte[] maximum = new byte[] {
                (byte) 0x08, (byte) 0x7F, (byte) 0xFF, (byte) 0xFF,
                (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF
        };
        assertEquals(Long.MAX_VALUE,
                PduParser.parseLongInteger(new ByteArrayInputStream(maximum)));

        byte[] overflow = new byte[] {
                (byte) 0x08, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF,
                (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF
        };
        try {
            PduParser.parseLongInteger(new ByteArrayInputStream(overflow));
            fail("Eight-octet unsigned value above Long.MAX_VALUE must be rejected");
        } catch (IllegalArgumentException expected) {
            // Expected: parser rejects signed-long overflow.
        }
    }

    @Test
    public void rejectsTruncatedCharsetParameter() {
        byte[] truncated = new byte[] {(byte) PduPart.P_CHARSET, (byte) 'x'};
        try {
            PduParser.parseContentTypeParams(
                    new ByteArrayInputStream(truncated),
                    new android.util.SparseArray<>(),
                    truncated.length);
            fail("Truncated charset text-string must be rejected");
        } catch (IllegalArgumentException expected) {
            // Expected: WAP text-string has no terminating NUL.
        }
    }


    private static byte[] mutateSeed(byte[] seed, Random random) {
        int operation = random.nextInt(6);
        if (operation == 0) {
            return Arrays.copyOf(seed, random.nextInt(seed.length + 1));
        }

        if (operation == 1) {
            byte[] mutated = seed.clone();
            int flips = 1 + random.nextInt(4);
            for (int i = 0; i < flips; i++) {
                int offset = random.nextInt(mutated.length);
                mutated[offset] ^= (byte) (1 << random.nextInt(8));
            }
            return mutated;
        }

        if (operation == 2) {
            byte[] mutated = seed.clone();
            int offset = random.nextInt(mutated.length);
            int count = 1 + random.nextInt(Math.min(8, mutated.length - offset));
            System.arraycopy(seed, 0, mutated, 0, seed.length);
            for (int i = 0; i < count; i++) {
                mutated[offset + i] = (byte) random.nextInt(256);
            }
            return mutated;
        }

        if (operation == 3) {
            int offset = random.nextInt(seed.length + 1);
            int count = 1 + random.nextInt(8);
            byte[] mutated = new byte[seed.length + count];
            System.arraycopy(seed, 0, mutated, 0, offset);
            byte[] inserted = new byte[count];
            random.nextBytes(inserted);
            System.arraycopy(inserted, 0, mutated, offset, count);
            System.arraycopy(seed, offset, mutated, offset + count, seed.length - offset);
            return mutated;
        }

        if (operation == 4) {
            int start = random.nextInt(seed.length);
            int count = 1 + random.nextInt(Math.min(16, seed.length - start));
            int insertion = random.nextInt(seed.length + 1);
            byte[] mutated = new byte[seed.length + count];
            System.arraycopy(seed, 0, mutated, 0, insertion);
            System.arraycopy(seed, start, mutated, insertion, count);
            System.arraycopy(seed, insertion, mutated, insertion + count, seed.length - insertion);
            return mutated;
        }

        byte[] mutated = seed.clone();
        int offset = random.nextInt(mutated.length);
        int[] boundaries = new int[] {0x00, 0x01, 0x7F, 0x80, 0xFE, 0xFF};
        mutated[offset] = (byte) boundaries[random.nextInt(boundaries.length)];
        return mutated;
    }

    @Test
    public void seededMutationFuzzingOfValidPduSeedsDoesNotCrashOrExhaustMemory()
            throws Exception {
        byte[] notification = toWireValidNotificationPdu(
                new PduComposer(targetContext(), createNotification()).make());

        SendReq retrieveSeed = createSendRequest(
                3, "mutation-fuzz", ContentType.MMS_MULTIPART_RELATED);
        byte[] retrieveConf = new PduComposer(targetContext(), retrieveSeed).make();
        assertNotNull(retrieveConf);
        assertEquals((byte) PduHeaders.MESSAGE_TYPE_SEND_REQ, retrieveConf[1]);
        retrieveConf[1] = (byte) PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF;

        byte[][] seeds = new byte[][] {notification, retrieveConf};
        Random random = new Random(0x4D4D5346);
        MmsPduParser parser = new MmsPduParser();
        int executions = 0;

        for (byte[] seed : seeds) {
            for (int i = 0; i < 2048; i++) {
                byte[] mutated = mutateSeed(seed, random);
                try {
                    parser.parseNotificationInd(mutated);
                    parser.parseRetrieveConf(mutated);
                    executions += 2;
                } catch (OutOfMemoryError error) {
                    fail("Mutated PDU exceeded parser allocation bounds at case " + i);
                } catch (StackOverflowError error) {
                    fail("Mutated PDU exceeded parser recursion bounds at case " + i);
                }
            }
        }

        assertEquals(8192, executions);
    }

    @Test
    public void deterministicMalformedInputStressDoesNotCrashOrExhaustMemory() {
        Random random = new Random(0x51A5C0DE);
        MmsPduParser parser = new MmsPduParser();
        assertNull(parser.parseNotificationInd(null));
        assertNull(parser.parseNotificationInd(new byte[0]));

        for (int i = 0; i < 1000; i++) {
            byte[] input = new byte[random.nextInt(2049)];
            random.nextBytes(input);
            try {
                parser.parseNotificationInd(input);
            } catch (OutOfMemoryError error) {
                fail("Malformed PDU corpus must remain within configured allocation bounds");
            }
        }
    }

}
