/*
 * Copyright (C) 2026 SMS-Center contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package com.eblueman.smscenter.mms.pdu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import android.content.Context;
import android.net.Uri;
import android.util.SparseArray;

import com.eblueman.smscenter.mms.ContentType;

import com.code_intelligence.jazzer.junit.FuzzTest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.junit.jupiter.RobolectricExtension;

/**
 * Jazzer target executed in Robolectric's instrumented Android framework sandbox.
 *
 * API 36 framework bytecode is exercised here under Robolectric; ART/device validation remains
 * the responsibility of the separate AndroidJUnit4 instrumentation workflow.
 */
@ExtendWith(RobolectricExtension.class)
@Config(sdk = 36, manifest = Config.NONE)
public final class MmsPduFuzzTest {
    private byte[] notificationIndSeed;
    private byte[] retrieveConfRelatedSeed;
    private byte[] retrieveConfAlternativeSeed;

    @BeforeEach
    void verifyFrameworkAndPrepareValidCorpus() throws Exception {
        SparseArray<String> values = new SparseArray<>();
        values.put(7, "android-framework-ok");
        assertEquals("android-framework-ok", values.get(7));

        Uri uri = Uri.parse("content://sms-center.invalid/fuzz-runtime-check");
        assertNotNull(uri);
        assertEquals("content://sms-center.invalid/fuzz-runtime-check", uri.toString());

        Context context = RuntimeEnvironment.getApplication();

        notificationIndSeed = toWireValidNotificationPdu(
                new PduComposer(context, createNotification()).make());
        retrieveConfRelatedSeed = createRetrieveConfSeed(
                context, "retrieve-related", ContentType.MMS_MULTIPART_RELATED);
        retrieveConfAlternativeSeed = createRetrieveConfSeed(
                context, "retrieve-alternative", ContentType.MMS_MULTIPART_ALTERNATIVE);

        String artifactDirectory = System.getenv("MMS_FUZZ_ARTIFACT_DIR");
        if (artifactDirectory != null && !artifactDirectory.isBlank()) {
            Path corpus = Path.of(artifactDirectory, "corpus");
            Files.createDirectories(corpus);
            Files.write(corpus.resolve("notification-ind-valid.bin"), notificationIndSeed);
            Files.write(corpus.resolve("retrieve-conf-related-valid.bin"), retrieveConfRelatedSeed);
            Files.write(corpus.resolve("retrieve-conf-alternative-valid.bin"), retrieveConfAlternativeSeed);
        }
    }

    @Test
    void generatedValidSeedsAreAcceptedByTheParser() {
        assertNotNull(new MmsPduParser().parseNotificationInd(notificationIndSeed));
        assertNotNull(new MmsPduParser().parseRetrieveConf(retrieveConfRelatedSeed));
        assertNotNull(new MmsPduParser().parseRetrieveConf(retrieveConfAlternativeSeed));
    }

    @ArgumentsSource(HexCorpusArgumentsProvider.class)
    @FuzzTest(maxDuration = "10m", maxExecutions = 10000)
    void fuzzMmsPdu(byte[] input) {
        if (input == null || input.length == 0) {
            return;
        }

        // Use independent parser instances so one entry point cannot affect the other.
        new MmsPduParser().parseNotificationInd(input.clone());
        new MmsPduParser().parseRetrieveConf(input.clone());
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

    private static byte[] createRetrieveConfSeed(
            Context context, String prefix, String contentType) throws Exception {
        SendReq request = new SendReq();
        request.setTo(new EncodedStringValue[] {
                new EncodedStringValue(ascii("+15557654321"))
        });

        PduBody body = new PduBody();
        for (int i = 0; i < 2; i++) {
            PduPart part = new PduPart();
            part.setContentType(ascii(i % 2 == 0 ? "text/plain" : "application/octet-stream"));
            part.setContentId(ascii("<" + prefix + "-" + i + ">"));
            part.setContentLocation(ascii(prefix + "-" + i + ".bin"));
            part.setData(ascii("part-" + i));
            body.addPart(part);
        }
        request.setBody(body);
        request.setContentType(ascii(contentType));
        request.getPduHeaders().setTextString(ascii(prefix + "-message-id"), PduHeaders.MESSAGE_ID);
        request.setDate(1_700_000_000L);

        byte[] encoded = new PduComposer(context, request).make();
        if (encoded == null || encoded.length < 2
                || encoded[0] != (byte) 0x8C
                || encoded[1] != (byte) PduHeaders.MESSAGE_TYPE_SEND_REQ) {
            throw new IllegalStateException("PduComposer did not produce the expected SendReq fixture");
        }
        encoded[1] = (byte) PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF;
        return encoded;
    }

    /**
     * PduComposer currently serializes MESSAGE_SIZE through its EXPIRY value-length
     * path. Normalize that composer-only field in this synthetic fixture rather
     * than weakening the parser assertion or fuzzing a non-conforming PDU.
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
            if (Arrays.equals(
                    Arrays.copyOfRange(composerPdu, i, i + composerEncoding.length),
                    composerEncoding)) {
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

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }
}
