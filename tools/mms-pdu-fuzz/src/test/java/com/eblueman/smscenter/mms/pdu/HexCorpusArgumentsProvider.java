/*
 * Copyright (C) 2026 SMS-Center contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package com.eblueman.smscenter.mms.pdu;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;

/** Loads synthetic hexadecimal regression seeds as raw byte[] Jazzer inputs. */
public final class HexCorpusArgumentsProvider implements ArgumentsProvider {
    @Override
    public Stream<? extends Arguments> provideArguments(ExtensionContext context) throws IOException {
        String corpusPath = System.getProperty("mms.fuzz.corpus");
        if (corpusPath == null || corpusPath.isBlank()) {
            return Stream.empty();
        }

        Path corpus = Path.of(corpusPath);
        if (!Files.isDirectory(corpus)) {
            return Stream.empty();
        }

        List<Arguments> arguments = new ArrayList<>();
        try (Stream<Path> paths = Files.list(corpus)) {
            for (Path path : paths
                    .filter(file -> file.getFileName().toString().endsWith(".hex"))
                    .sorted()
                    .toList()) {
                String encoded = Files.readString(path, StandardCharsets.US_ASCII)
                        .replaceAll("\\s+", "");
                try {
                    arguments.add(Arguments.of((Object) HexFormat.of().parseHex(encoded)));
                } catch (IllegalArgumentException invalidHex) {
                    throw new IOException("Invalid hexadecimal corpus seed: " + path, invalidHex);
                }
            }
        }
        return arguments.stream();
    }
}
