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

import io.ltr8.uuid.UuidFormat.ReadRefusal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.CharBuffer;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@link UuidFormat#readUuid} over a {@link CharSequence} that is not a {@code String}, and over a range of a larger
 * buffer: the outcome the {@code String} has, a refusal's index into the caller's buffer, and no copy and no read
 * outside the range where the text is a UUID, nor by a form that does not throw, by a configured format, or by a read
 * given the caller's functions.
 */
class CharSequenceInputTest {

    private static final List<String> ACCEPTED = List.of("f81d4fae-7dec-11d0-a765-00a0c91e6bf6",
            "F81d4FAE-7dEc-11D0-a765-00A0c91E6bF6", "00000000-0000-0000-0000-000000000000",
            "ffffffff-ffff-ffff-ffff-ffffffffffff");

    /** Characters that would continue a UUID, or misplace a hyphen, if the range were not honoured. */
    private static final List<String[]> PADDING = List.of(new String[] {"", ""}, new String[] {"0", "0"},
            new String[] {"-ab", "f-"}, new String[] {"é{", "}١"});

    /** What a parse came to, a refusal's message included, so that two parses compare whole. */
    private record Outcome(Object value, UuidSyntaxException.Reason reason, int index, String message) {

        Outcome shifted(int by) {
            if (reason == null) {
                return this;
            }
            String at = " at index " + index;
            return new Outcome(null, reason, index + by, !message.endsWith(at) ? message
                    : message.substring(0, message.length() - at.length()) + " at index " + (index + by));
        }
    }

    static Stream<String> texts() {
        return Stream.concat(ACCEPTED.stream(), ParseTest.refusals().map(arguments -> (String) arguments.get()[0]));
    }

    static Stream<Arguments> textsAndPadding() {
        return texts().flatMap(text -> PADDING.stream().map(pad -> Arguments.of(text, pad[0], pad[1])));
    }

    @ParameterizedTest
    @MethodSource("texts")
    void aSequenceOtherThanAStringIsReadAsTheString(String text) {
        Outcome expected = outcome(() -> UuidFormat.STANDARD.readUuid(text));
        for (CharSequence sequence : List.of(new StringBuilder(text), CharBuffer.wrap(text),
                CharBuffer.wrap(text.toCharArray()), new Guarded(text, 0, text.length(), true))) {
            assertEquals(expected, outcome(() -> UuidFormat.STANDARD.readUuid(sequence)),
                    sequence.getClass().getSimpleName());
        }
    }

    @ParameterizedTest
    @MethodSource("textsAndPadding")
    void aRangeIsReadAsTheTextItHoldsAndARefusalIndexesTheBuffer(String text, String before, String after) {
        String buffer = before + text + after;
        int from = before.length();
        int to = from + text.length();
        assertEquals(outcome(() -> UuidFormat.STANDARD.readUuid(text)).shifted(from),
                outcome(() -> UuidFormat.STANDARD.readUuid(new Guarded(buffer, from, to, true), from, to)));
    }

    @ParameterizedTest
    @MethodSource("textsAndPadding")
    void aUuidIsReadWithoutACopy(String text, String before, String after) {
        Outcome whole = outcome(() -> UuidFormat.STANDARD.readUuid(text));
        if (whole.reason != null) {
            return;
        }
        String buffer = before + text + after;
        int from = before.length();
        int to = from + text.length();
        assertEquals(whole, outcome(() -> UuidFormat.STANDARD.readUuid(new Guarded(text, 0, text.length(), false))));
        assertEquals(whole, outcome(() -> UuidFormat.STANDARD.readUuid(new Guarded(buffer, from, to, false), from, to)));
    }

    /** The forms that do not throw copy no text, whether they admit it or not, and nor does a configured format. */
    @ParameterizedTest
    @MethodSource("textsAndPadding")
    void theFormsThatDoNotThrowAndAConfiguredFormatReadWithoutACopy(String text, String before, String after) {
        Outcome whole = outcome(() -> UuidFormat.STANDARD.readUuid(text));
        String buffer = before + text + after;
        int from = before.length();
        int to = from + text.length();
        CharSequence alone = new Guarded(text, 0, text.length(), false);
        CharSequence ranged = new Guarded(buffer, from, to, false);
        boolean admitted = whole.reason == null;
        assertEquals(admitted, UuidFormat.STANDARD.tryReadUuid(alone).isPresent());
        assertEquals(admitted, UuidFormat.STANDARD.isValid(alone));
        assertEquals(admitted, UuidFormat.STANDARD.tryReadUuid(ranged, from, to).isPresent());
        assertEquals(admitted, UuidFormat.STANDARD.isValid(ranged, from, to));
        UuidFormat ietf = UuidFormat.builder().variants(UuidVariant.IETF).build();
        boolean ietfAdmits = admitted && Uuids.variant((UUID) whole.value) == UuidVariant.IETF;
        assertEquals(ietfAdmits, ietf.tryReadUuid(alone).isPresent());
        assertEquals(ietfAdmits, ietf.isValid(alone));
        assertEquals(ietfAdmits, ietf.tryReadUuid(ranged, from, to).isPresent());
        assertEquals(ietfAdmits, ietf.isValid(ranged, from, to));
        if (admitted) {
            assertEquals(whole.value, UuidFormat.STANDARD.readUuid(alone));
            assertEquals(whole.value, UuidFormat.STANDARD.readUuid(ranged, from, to));
            if (ietfAdmits) {
                assertEquals(whole.value, ietf.readUuid(ranged, from, to));
            } else {
                assertThrows(UuidConstraintException.class, () -> ietf.readUuid(ranged, from, to));
            }
        }
    }

    /**
     * A format given the caller's refusal, read with the caller's value function, reads by index within the range and
     * copies nothing, whatever the outcome, and hands the refusal the caller's own sequence and range.
     */
    @ParameterizedTest
    @MethodSource("textsAndPadding")
    void theBoundFunctionsReadInPlaceAndAreHandedTheCallersSequenceAndRange(String text, String before, String after) {
        Outcome whole = outcome(() -> UuidFormat.STANDARD.readUuid(text));
        String buffer = before + text + after;
        int from = before.length();
        int to = from + text.length();
        UuidFormat ietf = UuidFormat.builder().variants(UuidVariant.IETF).build();
        for (UuidFormat.Builder options : List.of(UuidFormat.builder(), UuidFormat.builder()
                .variants(UuidVariant.IETF))) {
            Guarded alone = new Guarded(text, 0, text.length(), false);
            Guarded ranged = new Guarded(buffer, from, to, false);
            boolean any = options.build().variants().isEmpty();
            String expected = verdict(any ? UuidFormat.STANDARD : ietf, text);
            Checking wholly = new Checking(alone, 0, text.length());
            assertEquals(expected, Answered.read(() -> options.readRefusal(wholly).build().readValue(alone, wholly)));
            Checking inRange = new Checking(ranged, from, to);
            assertEquals(expected, Answered.read(() -> options.readRefusal(inRange).build().readValue(ranged, from, to,
                    inRange)));
            if (any) {
                assertEquals(whole.reason == null ? "value" : "syntax " + whole.reason, expected);
            }
        }
    }

    /** What {@link Checking} answers for {@code text}, from the throwing form. */
    private static String verdict(UuidFormat format, String text) {
        try {
            format.readUuid(text);
            return "value";
        } catch (UuidSyntaxException e) {
            return "syntax " + e.reason();
        } catch (UuidConstraintException e) {
            return "constraint " + e.constraint();
        }
    }

    /** The value function and the refusal, failing the test unless given the sequence and range the read was given. */
    private record Checking(CharSequence expected, int from, int to) implements UuidValue<String>, ReadRefusal {

        @Override
        public String of(long most, long least) {
            return "value";
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format,
                UuidSyntaxException.Reason reason, int index) {
            check(text, from, to);
            return new Answered("syntax " + reason);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format,
                UuidConstraintException.Constraint constraint, UuidVariant variant, long version) {
            check(text, from, to);
            return new Answered("constraint " + constraint);
        }

        private void check(CharSequence text, int from, int to) {
            if (text != expected || from != this.from || to != this.to) {
                throw new AssertionError("given another sequence or range: [" + from + ", " + to + ")");
            }
        }
    }

    @Test
    void anEmptyRangeIsRefusedAsTheEmptyTextAtItsPlaceInTheBuffer() {
        for (int at = 0; at <= 3; at++) {
            int from = at;
            assertEquals(outcome(() -> UuidFormat.STANDARD.readUuid("")).shifted(from),
                    outcome(() -> UuidFormat.STANDARD.readUuid("abc", from, from)));
        }
    }

    @Test
    void aRangeOutsideTheTextIsRefusedAtEntry() {
        String text = ACCEPTED.get(0);
        assertThrows(IndexOutOfBoundsException.class, () -> UuidFormat.STANDARD.readUuid(text, 3, 2));
        assertThrows(IndexOutOfBoundsException.class, () -> UuidFormat.STANDARD.readUuid(text, 0, text.length() + 1));
        assertThrows(IndexOutOfBoundsException.class, () -> UuidFormat.STANDARD.readUuid(text, -1, 35));
        assertEquals("text", assertThrows(NullPointerException.class,
                () -> UuidFormat.STANDARD.readUuid((CharSequence) null, 0, 0)).getMessage());
    }

    private static Outcome outcome(Supplier<Object> parse) {
        try {
            return new Outcome(parse.get(), null, -1, null);
        } catch (UuidSyntaxException e) {
            return new Outcome(null, e.reason(), e.index(), e.getMessage());
        }
    }

    /**
     * A sequence that fails the test where it is read outside {@code [from, to)}, or, unless {@code copyable},
     * copied by {@code toString()} or {@code subSequence()}.
     */
    private record Guarded(String backing, int from, int to, boolean copyable) implements CharSequence {

        @Override
        public int length() {
            return backing.length();
        }

        @Override
        public char charAt(int index) {
            if (index < from || index >= to) {
                throw new AssertionError("read index " + index + " outside [" + from + ", " + to + ")");
            }
            return backing.charAt(index);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            if (!copyable) {
                throw new AssertionError("subSequence(" + start + ", " + end + ")");
            }
            return backing.subSequence(start, end);
        }

        @Override
        public String toString() {
            if (!copyable) {
                throw new AssertionError("toString()");
            }
            return backing;
        }
    }
}
