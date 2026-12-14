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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/** {@link Quoting}'s rule, held through the messages of this library's refusals. */
class RefusedTextQuotingTest {

    /**
     * One character of each escaped category -- Cc (U+0007, U+0085), Cf (U+200B, U+E0001), Zl, Zp, and Cs (a lone
     * high and a lone low surrogate) -- then the Hangul fillers, which are Lo, and U+00E9.
     */
    private static final String MIXED = "\u0007\u0085\u200B\uDB40\uDC01\u2028\u2029\uD800\u115F\u3164\uFFA0"
            + "\uDC00\u00E9";

    private static final String QUOTED = "\"\\u0007\\u0085\\u200B\\u{E0001}\\u2028\\u2029\\uD800\u115F\u3164\uFFA0"
            + "\\uDC00\u00E9\"";

    private static final String LONG = "\u0007" + "a".repeat(1 << 20);

    @Test
    void aRefusedTextIsQuotedWithEachControlFormatSeparatorAndSurrogateEscaped() {
        for (String message : messages(MIXED)) {
            assertTrue(message.contains(QUOTED), message);
            assertTrue(message.codePoints().noneMatch(RefusedTextQuotingTest::escapedCategory), message);
        }
    }

    @Test
    void aLongRefusedTextIsQuotedToItsBound() {
        for (String message : messages(LONG)) {
            assertTrue(message.contains("\"\\u0007" + "a".repeat(Quoting.BOUND - 1) + "...\""), message);
            assertTrue(message.length() < 400, message);
        }
    }

    @Test
    void theBoundCountsCodePointsAndCutsNoPair() {
        assertEquals("\"" + "a".repeat(40) + "\"", Quoting.quote("a".repeat(40)));
        assertEquals("\"" + "a".repeat(39) + "\uD83D\uDE00...\"", Quoting.quote("a".repeat(39) + "\uD83D\uDE00b"));
        assertEquals("\"\\u0022\\u005C'\"", Quoting.quote("\"\\'"));
    }

    /** The range ends between the halves of U+1D7CF, so the half within it is lone, and the other is not read. */
    @Test
    void aRangeThatEndsInsideAPairQuotesNothingPastItsEnd() {
        assertEquals("expected a hexadecimal digit at index 0 in \"g\\uD835\"",
                assertThrows(UuidSyntaxException.class, () -> Uuids.parse("g\uD835\uDFCF", 0, 2)).getMessage());
    }

    /** Forty octets of U+00E9 are twenty characters of the text, and each is quoted as the character of its value. */
    @Test
    void overOctetsTheBoundCountsOctetsAndEachIsQuotedAsTheCharacterOfItsValue() {
        byte[] octets = "\u00E9".repeat(21).getBytes(StandardCharsets.UTF_8);
        assertEquals("expected a hexadecimal digit at index 0 in \"" + "\u00C3\u00A9".repeat(20) + "...\"",
                assertThrows(UuidSyntaxException.class, () -> Uuids.parse(octets, 0, octets.length)).getMessage());
    }

    private static boolean escapedCategory(int codePoint) {
        return switch (Character.getType(codePoint)) {
            case Character.CONTROL, Character.FORMAT, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR,
                    Character.SURROGATE -> true;
            default -> false;
        };
    }

    private static List<String> messages(String text) {
        return List.of(assertThrows(UuidSyntaxException.class, () -> Uuids.parse(text)).getMessage());
    }
}
