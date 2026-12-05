/*
 * Copyright (C) 2026 OpenAI
 *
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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.os.Debug;
import android.util.SparseArray;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.HashMap;
import java.util.Map;

/**
 * Non-gating ART microbenchmark for the parser's integer-keyed storage pattern.
 *
 * Reports create + put + get latency and ART allocation volume. The allocation
 * counter is process-wide and approximate; it is not a retained-heap measurement.
 * Run on both configured emulators and repeat on representative physical devices
 * before drawing product-level conclusions.
 */
@RunWith(AndroidJUnit4.class)
public class PduCollectionStorageBenchmarkTest {
    private static final String TAG = "PduStorageBenchmark";
    private static final int[] SIZES = {4, 8, 16, 32, 64};
    private static final int WARMUP_ITERATIONS = 100;
    private static final int MEASURE_ITERATIONS = 300;
    private static final int SAMPLES = 5;

    private static volatile Object collectionSink;

    @Test
    public void compareSparseArrayAndHashMapAllocationAndLatency() {
        assertNotNull("ART allocation statistics must be available",
                Debug.getRuntimeStat("art.gc.bytes-allocated"));

        for (int size : SIZES) {
            final int[] keys = new int[size];
            final Object[] values = new Object[size];
            for (int i = 0; i < size; i++) {
                // Non-sequential header-like keys; values exceed Integer cache range.
                keys[i] = 0x80 + ((i * 13) % size);
                values[i] = new Object();
            }

            runSparseArray(keys, values, WARMUP_ITERATIONS);
            runHashMap(keys, values, WARMUP_ITERATIONS);

            long[] sparseTimes = new long[SAMPLES];
            long[] mapTimes = new long[SAMPLES];
            for (int sample = 0; sample < SAMPLES; sample++) {
                if ((sample & 1) == 0) {
                    sparseTimes[sample] = timeSparseArray(keys, values);
                    mapTimes[sample] = timeHashMap(keys, values);
                } else {
                    mapTimes[sample] = timeHashMap(keys, values);
                    sparseTimes[sample] = timeSparseArray(keys, values);
                }
            }

            long sparseAllocated = allocatedBytesPerRun(
                    () -> runSparseArray(keys, values, MEASURE_ITERATIONS),
                    MEASURE_ITERATIONS);
            long mapAllocated = allocatedBytesPerRun(
                    () -> runHashMap(keys, values, MEASURE_ITERATIONS),
                    MEASURE_ITERATIONS);

            double sparseMedianMicros = median(sparseTimes) / 1_000.0 / MEASURE_ITERATIONS;
            double mapMedianMicros = median(mapTimes) / 1_000.0 / MEASURE_ITERATIONS;

            Log.i(TAG, "size=" + size
                    + " sparseArray_median_us_per_cycle=" + sparseMedianMicros
                    + " hashMap_median_us_per_cycle=" + mapMedianMicros
                    + " sparseArray_allocated_bytes_per_cycle=" + sparseAllocated
                    + " hashMap_allocated_bytes_per_cycle=" + mapAllocated);

            assertTrue("SparseArray benchmark must execute", sparseMedianMicros > 0);
            assertTrue("HashMap benchmark must execute", mapMedianMicros > 0);
            assertTrue("SparseArray allocation counter must advance", sparseAllocated > 0);
            assertTrue("HashMap allocation counter must advance", mapAllocated > 0);
        }
    }

    private static long timeSparseArray(int[] keys, Object[] values) {
        long started = System.nanoTime();
        long checksum = runSparseArray(keys, values, MEASURE_ITERATIONS);
        long elapsed = System.nanoTime() - started;
        assertEquals((long) MEASURE_ITERATIONS * keys.length, checksum);
        return elapsed;
    }

    private static long timeHashMap(int[] keys, Object[] values) {
        long started = System.nanoTime();
        long checksum = runHashMap(keys, values, MEASURE_ITERATIONS);
        long elapsed = System.nanoTime() - started;
        assertEquals((long) MEASURE_ITERATIONS * keys.length, checksum);
        return elapsed;
    }

    private static long runSparseArray(int[] keys, Object[] values, int iterations) {
        long checksum = 0;
        for (int iteration = 0; iteration < iterations; iteration++) {
            SparseArray<Object> storage = new SparseArray<>();
            for (int i = 0; i < keys.length; i++) {
                storage.put(keys[i], values[i]);
            }
            for (int i = 0; i < keys.length; i++) {
                if (storage.get(keys[i]) == values[i]) checksum++;
            }
            collectionSink = storage;
        }
        return checksum;
    }

    private static long runHashMap(int[] keys, Object[] values, int iterations) {
        long checksum = 0;
        for (int iteration = 0; iteration < iterations; iteration++) {
            Map<Integer, Object> storage = new HashMap<>();
            for (int i = 0; i < keys.length; i++) {
                storage.put(keys[i], values[i]);
            }
            for (int i = 0; i < keys.length; i++) {
                if (storage.get(keys[i]) == values[i]) checksum++;
            }
            collectionSink = storage;
        }
        return checksum;
    }

    private static long allocatedBytesPerRun(Runnable action, int iterations) {
        long before = runtimeAllocatedBytes();
        action.run();
        long after = runtimeAllocatedBytes();
        return Math.max(0, after - before) / iterations;
    }

    private static long runtimeAllocatedBytes() {
        String value = Debug.getRuntimeStat("art.gc.bytes-allocated");
        assertNotNull("ART allocation statistic disappeared", value);
        return Long.parseLong(value);
    }

    private static long median(long[] values) {
        long[] sorted = values.clone();
        java.util.Arrays.sort(sorted);
        return sorted[sorted.length / 2];
    }
}
