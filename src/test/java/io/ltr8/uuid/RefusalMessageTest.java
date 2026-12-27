/*
 * Copyright (c) 2026, Litterat Pty Ltd. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.ltr8.uuid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** A refusal's message names the fault, the index and the text's length, whatever the text. */
class RefusalMessageTest {

    private static final String VALID = "f81d4fae-7dec-11d0-a765-00a0c91e6bf6";

    static Stream<Arguments> messages() {
        return Stream.of(
                arguments("f81d4fae7dec-11d0-a765-00a0c91e6bf6", "expected '-' at index 8"),
                arguments("{f81d4fae-7dec-11d0-a765-00a0c91e6bf6}", "expected a hexadecimal digit at index 0"),
                arguments("f81d4fae", "expected 36 characters, found 8"),
                arguments("", "expected 36 characters, found 0"),
                arguments(VALID + "0".repeat(1000), "expected 36 characters, found 1036"),
                arguments("f81d4fae\n[INFO] forged", "expected '-' at index 8"),
                arguments("\u202Ef81d4fae", "expected a hexadecimal digit at index 0"),
                arguments("\uD835\uDFCF", "expected a hexadecimal digit at index 0"));
    }

    @ParameterizedTest
    @MethodSource("messages")
    void theMessageNamesTheFaultAndTheIndexOrLength(String text, String message) {
        assertEquals(message, assertThrows(UuidSyntaxException.class,
                () -> UuidFormat.STANDARD.readUuid(text)).getMessage());
    }

    /**
     * The characters after 36 in place are counted in code points: a pair one, and of octets each character one and
     * each maximal subpart of a sequence that is no UTF-8 one.
     */
    @Test
    void theLengthCountsTheCharactersInCodePoints() {
        assertEquals(37, found(() -> UuidFormat.STANDARD.readUuid(VALID + "\uD83D\uDE00")));
        assertEquals(37, found(() -> UuidFormat.STANDARD.readUuid(new StringBuilder(VALID + "\uD83D\uDE00"))));
        byte[] accented = (VALID + "\u00E9").getBytes(StandardCharsets.UTF_8);
        assertEquals(37, found(() -> UuidFormat.STANDARD.readUuid(accented, 0, accented.length)));
        byte[] cut = (VALID + "\u0000\u0000").getBytes(StandardCharsets.US_ASCII);
        cut[36] = (byte) 0xE2;
        cut[37] = (byte) 0x82;
        assertEquals(37, found(() -> UuidFormat.STANDARD.readUuid(cut, 0, cut.length)));
        byte[] surrogate = (VALID + "\u0000\u0000\u0000").getBytes(StandardCharsets.US_ASCII);
        surrogate[36] = (byte) 0xED;
        surrogate[37] = (byte) 0xA0;
        surrogate[38] = (byte) 0x80;
        assertEquals(39, found(() -> UuidFormat.STANDARD.readUuid(surrogate, 0, surrogate.length)));
    }

    private static int found(Executable parse) {
        String message = assertThrows(UuidSyntaxException.class, parse).getMessage();
        String prefix = "expected 36 characters, found ";
        assertEquals(prefix, message.substring(0, prefix.length()), message);
        return Integer.parseInt(message.substring(prefix.length()));
    }
}
