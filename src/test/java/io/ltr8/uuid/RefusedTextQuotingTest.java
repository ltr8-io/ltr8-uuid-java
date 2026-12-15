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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.unicode.units.Quote;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A refusal's message holds nothing of the text but its quotation by ltr8-unicode-units' {@link Quote#of}, 40 code
 * points at most, by every path: a {@code String}, another {@code CharSequence}, a range, octets and a caller's
 * {@link UuidRefusal#throwing()}.
 */
class RefusedTextQuotingTest {

    /**
     * Controls (U+0007, U+0085), a format character beyond the Basic Multilingual Plane (U+E0001) and in it
     * (U+200B), the separators, a lone high and a lone low surrogate, and the Hangul fillers, which are default
     * ignorable: each escaped. U+00E9 is written as it is.
     */
    private static final String MIXED = "\u0007\u0085​󠀁  \uD800ᅟㅤﾠ"
            + "\uDC00é";

    private static final String QUOTED = "\"\\u0007\\u0085\\u200B\\u{E0001}\\u2028\\u2029\\uD800\\u115F\\u3164"
            + "\\uFFA0\\uDC00é\"";

    private static final String LONG = "\u0007" + "a".repeat(1 << 20);

    private static final String VALID = "f81d4fae-7dec-11d0-a765-00a0c91e6bf6";

    @Test
    void aRefusedTextIsQuotedByTheUnitsQuotation() {
        assertEquals(QUOTED, Quote.of(MIXED));
        for (String message : messages(MIXED)) {
            assertTrue(message.endsWith(" in " + QUOTED), message);
        }
    }

    @Test
    void aLongRefusedTextIsQuotedToItsBound() {
        for (String message : messages(LONG)) {
            assertTrue(message.endsWith(" in \"\\u0007" + "a".repeat(39) + "...\""), message);
            assertTrue(message.length() < 400, message);
        }
    }

    /** The range ends between the halves of U+1D7CF, so the half within it is lone, and the other is not read. */
    @Test
    void aRangeThatEndsInsideAPairQuotesNothingPastItsEnd() {
        assertEquals("expected a hexadecimal digit at index 0 in \"g\\uD835\"",
                assertThrows(UuidSyntaxException.class, () -> Uuids.parse("g𝟏", 0, 2)).getMessage());
    }

    /** Forty-two octets of U+00E9 are twenty-one characters of the text, each quoted as itself. */
    @Test
    void octetsAreQuotedAsTheTextUtf8DecodesThemTo() {
        byte[] accented = "é".repeat(21).getBytes(StandardCharsets.UTF_8);
        assertEquals("expected a hexadecimal digit at index 0 in \"" + "é".repeat(21) + "\"",
                assertThrows(UuidSyntaxException.class, () -> Uuids.parse(accented, 0, accented.length)).getMessage());
        byte[] cut = {'f', '8', (byte) 0xE2, (byte) 0x82, '1', 'd'};
        assertEquals("expected a hexadecimal digit at index 2 in \"f8�1d\"",
                assertThrows(UuidSyntaxException.class, () -> Uuids.parse(cut, 0, cut.length)).getMessage());
    }

    /**
     * The characters after 36 in place are counted in code points: a pair one, and of octets each character one and
     * each maximal subpart of a sequence that is no UTF-8 one.
     */
    @Test
    void theLengthCountsTheCharactersInCodePoints() {
        assertEquals(37, found(() -> Uuids.parse(VALID + "😀")));
        assertEquals(37, found(() -> Uuids.parse(new StringBuilder(VALID + "😀"))));
        byte[] accented = (VALID + "é").getBytes(StandardCharsets.UTF_8);
        assertEquals(37, found(() -> Uuids.parse(accented, 0, accented.length)));
        byte[] cut = (VALID + "\u0000\u0000").getBytes(StandardCharsets.US_ASCII);
        cut[36] = (byte) 0xE2;
        cut[37] = (byte) 0x82;
        assertEquals(37, found(() -> Uuids.parse(cut, 0, cut.length)));
        byte[] surrogate = (VALID + "\u0000\u0000\u0000").getBytes(StandardCharsets.US_ASCII);
        surrogate[36] = (byte) 0xED;
        surrogate[37] = (byte) 0xA0;
        surrogate[38] = (byte) 0x80;
        assertEquals(39, found(() -> Uuids.parse(surrogate, 0, surrogate.length)));
    }

    /**
     * The text is refused at its 37th character and holds others after its 40th: the message names the count and the
     * quotation, and none of those characters, by every path.
     */
    @Test
    void aMessageHoldsNothingOfTheTextBeyondTheQuotation() {
        String text = VALID + "0".repeat(8) + "*-_~";
        byte[] octets = ("[" + text + "]").getBytes(StandardCharsets.US_ASCII);
        List<String> messages = new ArrayList<>();
        for (Executable parse : List.<Executable>of(
                () -> Uuids.parse(text),
                () -> Uuids.parse(new StringBuilder(text)),
                () -> Uuids.parse(CharBuffer.wrap(text)),
                () -> Uuids.parse("[" + text + "]", 1, text.length() + 1),
                () -> Uuids.parse(octets, 1, octets.length - 1),
                () -> Uuids.parse(text, UUID::new, UuidRefusal.throwing()),
                () -> UuidParser.ANY.reader(UUID::new, UuidRefusal.throwing()).read(octets, 1, octets.length - 1))) {
            messages.add(assertThrows(UuidSyntaxException.class, parse).getMessage());
        }
        for (String message : messages) {
            assertEquals("expected 36 characters, found 48 in \"" + VALID + "0000...\"", message);
            for (char c : "*_~[]".toCharArray()) {
                assertFalse(message.indexOf(c) >= 0, message);
            }
        }
    }

    private static int found(Executable parse) {
        String message = assertThrows(UuidSyntaxException.class, parse).getMessage();
        String prefix = "expected 36 characters, found ";
        assertTrue(message.startsWith(prefix), message);
        return Integer.parseInt(message.substring(prefix.length(), message.indexOf(' ', prefix.length())));
    }

    private static List<String> messages(String text) {
        return List.of(assertThrows(UuidSyntaxException.class, () -> Uuids.parse(text)).getMessage(),
                assertThrows(UuidSyntaxException.class, () -> Uuids.parse(CharBuffer.wrap(text))).getMessage(),
                assertThrows(UuidSyntaxException.class,
                        () -> Uuids.parse(CharBuffer.wrap("xy" + text + "z"), 2, 2 + text.length())).getMessage());
    }
}
