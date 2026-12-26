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

/**
 * Thrown by {@link Uuids#parse}, by {@link UuidRefusal#throwing()} in any parse given it, and by
 * {@link ReadRefusal#throwing()} and {@link WriteRefusal#throwing()} in any {@link UuidFormat} given them, when the
 * text is not a UUID's 36-character form, and by nothing else.
 * {@link #reason()} and {@link #index()} say what was wrong and where, and are the same in every port of this
 * library; the message is for reading, and may change. <b>A refusal holds nothing of the text, and is safe to
 * log</b>: its message states the reason, the index and the text's length, counted in code points, each maximal
 * subpart of octets that are no UTF-8 one, and quotes nothing. A caller that wants to show the text quotes it
 * itself, with ltr8-unicode-units' {@code io.ltr8.unicode.units.Quote}.
 */
public final class UuidSyntaxException extends UuidParserException {

    /**
     * What was wrong with the text. A minor version may add a reason; a caller that matches every reason keeps a
     * default arm. A new kind of refusal, a new subtype of {@link UuidParserException}, is a change a caller sees: it
     * breaks a switch over that type with no {@code default}.
     */
    public enum Reason {

        /**
         * Every character the text has, up to the 36th, is as the form requires, but there are fewer than 36 or
         * more. The index is of the 37th character where there are more, and the end of the text where there are
         * fewer, both into the sequence given.
         */
        LENGTH,

        /**
         * A character other than a hyphen where a hyphen belongs: the text's 9th, 14th, 19th or 24th character. Every
         * character before it is as the form requires.
         */
        SEPARATOR,

        /**
         * A character where a hexadecimal digit belongs that is not one of {@code 0}-{@code 9}, {@code a}-{@code f}
         * or {@code A}-{@code F}: a hyphen out of place, and a digit of any other script, are refused as this. Every
         * character before it is as the form requires.
         */
        DIGIT
    }

    private final Reason reason;
    private final int index;

    UuidSyntaxException(Reason reason, int index, CharSequence text, int from, int to) {
        super(message(reason, index, text, from, to));
        this.reason = reason;
        this.index = index;
    }

    /** Of a text of {@code length} code points, a count {@link Reason#LENGTH} alone words. */
    UuidSyntaxException(Reason reason, int index, int length) {
        super(message(reason, index, length));
        this.reason = reason;
        this.index = index;
    }

    /** Why the text was refused. */
    public Reason reason() {
        return reason;
    }

    /**
     * The index, from 0, of the character refused, or the one {@link Reason#LENGTH} names. It counts from the start of
     * the sequence given, so where a range of it was read the index is into the caller's own buffer. Every character
     * of the text before it is in the range U+0021 to U+007E, so its offset into the text is the same counted in
     * UTF-16 units, in code points or in UTF-8 octets.
     */
    public int index() {
        return index;
    }

    private static String message(Reason reason, int index, CharSequence text, int from, int to) {
        return switch (reason) {
            case SEPARATOR -> "expected '-' at index " + index;
            case DIGIT -> "expected a hexadecimal digit at index " + index;
            case LENGTH -> "expected 36 characters, found " + UuidParser.codePoints(text, from, to);
        };
    }

    private static String message(Reason reason, int index, int length) {
        return switch (reason) {
            case SEPARATOR -> "expected '-' at index " + index;
            case DIGIT -> "expected a hexadecimal digit at index " + index;
            case LENGTH -> "expected 36 characters, found " + length;
        };
    }
}
