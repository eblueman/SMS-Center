/*
 * Copyright (C) 2026 SMS-Center contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package com.eblueman.smscenter.mms.pdu.fuzz;

import android.net.Uri;
import android.util.SparseArray;

import com.eblueman.smscenter.mms.pdu.MmsPduParser;

/**
 * Standalone Jazzer entry point. The target deliberately invokes both public
 * parser entry points for every input and creates fresh parser state per call.
 */
public final class MmsPduFuzzTarget {
    private static final String FRAMEWORK_SMOKE_TEST = verifyFrameworkRuntime();

    private MmsPduFuzzTarget() {}

    private static String verifyFrameworkRuntime() {
        SparseArray<String> values = new SparseArray<>();
        values.put(7, "android-runtime-ok");
        if (!"android-runtime-ok".equals(values.get(7))) {
            throw new IllegalStateException("Android SparseArray runtime is not functional");
        }
        Uri uri = Uri.parse("content://sms-center.invalid/fuzz-runtime-check");
        if (uri == null || !"content://sms-center.invalid/fuzz-runtime-check".equals(uri.toString())) {
            throw new IllegalStateException("Android Uri runtime is not functional");
        }
        return "verified";
    }

    public static void fuzzerTestOneInput(byte[] input) {
        if (input == null || input.length == 0) return;
        // Notification-Ind has a stricter 64 KiB product limit. Retrieve-Conf
        // is independently bounded by MmsPduParser.MAX_PDU_BYTES.
        MmsPduParser parser = new MmsPduParser();
        parser.parseNotificationInd(input);
        parser.parseRetrieveConf(input);
    }
}
