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

import io.ltr8.uuid.UuidConstraintException.Constraint;
import io.ltr8.uuid.UuidFormat.ReadRefusal;
import io.ltr8.uuid.UuidFormat.WriteRefusal;
import io.ltr8.uuid.UuidSyntaxException.Reason;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * A format read with the caller's value function and given the caller's read refusal: with {@code UUID::new} and
 * {@link ReadRefusal#throwing()} it reads as the format does, each function receives what the library's exception
 * carries, over text and octets, whole and ranged, what a refusal answers is what the read throws, {@code tryReadValue}
 * calls the value function and never the refusal, and the forms that state a verdict call neither.
 */
class CallerFunctionsTest {

    private static final String V1 = "c232ab00-9414-11ec-b3c8-9f6bdeced846";
    private static final String V4 = "919108f7-52d1-4320-9bac-f847db4148a8";
    private static final String V7 = "017f22e2-79b0-7cc3-98c4-dc0c0c07398f";
    private static final String NCS = "919108f7-52d1-4320-1bac-f847db4148a8";
    private static final String NIL = "00000000-0000-0000-0000-000000000000";
    private static final String MAX = "ffffffff-ffff-ffff-ffff-ffffffffffff";

    /** Never called: a read that calls it fails the test. */
    private static final UuidValue<UUID> NOT_CALLED_VALUE = (most, least) -> {
        throw new AssertionError("value function called");
    };
    private static final ReadRefusal NOT_CALLED_REFUSAL = new ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason, int index) {
            throw new AssertionError("syntax refusal called");
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format,
                Constraint constraint, UuidVariant variant, long version) {
            throw new AssertionError("constraint refusal called");
        }
    };

    /** What a read came to, compared whole: the value, or the exception's type, codes and message. */
    private record Outcome(Object value, Class<?> type, Object code, int index, String message) {
    }

    /** Every format of {@link ConfigurableFormatTest}. */
    static Stream<Arguments> formats() {
        return ConfigurableFormatTest.verdicts().map(arguments -> arguments(arguments.get()[0], arguments.get()[1]));
    }

    private static UuidFormat v7Only(ReadRefusal refusal) {
        return UuidFormat.builder().versions(7).readRefusal(refusal).build();
    }

    private static UuidFormat any(ReadRefusal refusal) {
        return UuidFormat.builder().readRefusal(refusal).build();
    }

    /**
     * The tables' texts, and a fuzz: UUIDs with a character changed, inserted or removed, and texts of no form. Each
     * test loops over them, so that the fuzz is not counted as hundreds of tests.
     */
    private static final List<String> TEXTS = texts();

    private static List<String> texts() {
        List<String> texts = new ArrayList<>();
        ConfigurableFormatTest.texts().forEach(texts::add);
        Random random = new Random(1268);
        String alphabet = "0123456789abcdefABCDEFg-_ {}١１𝟏";
        for (int i = 0; i < 400; i++) {
            StringBuilder text = new StringBuilder(new UUID(random.nextLong(), random.nextLong()).toString());
            int at = random.nextInt(text.length());
            char c = alphabet.charAt(random.nextInt(alphabet.length()));
            switch (random.nextInt(4)) {
                case 0 -> text.setCharAt(at, c);
                case 1 -> text.insert(at, c);
                case 2 -> text.deleteCharAt(at);
                default -> {
                }
            }
            texts.add(text.toString());
        }
        for (int i = 0; i < 100; i++) {
            StringBuilder text = new StringBuilder();
            for (int n = random.nextInt(40); n > 0; n--) {
                text.append(alphabet.charAt(random.nextInt(alphabet.length())));
            }
            texts.add(text.toString());
        }
        return List.copyOf(texts);
    }


    @ParameterizedTest(name = "{0}")
    @MethodSource("formats")
    void withTheConstructorAndTheThrowingRefusalItReadsAsTheFormat(String written, UuidFormat format) {
        UuidFormat bound = ConfigurableFormatTest.options(format).readRefusal(ReadRefusal.throwing()).build();
        for (String text : TEXTS) {
            String buffer = "{" + text + "}";
            int to = text.length() + 1;
            byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
            int octetsTo = octets.length - 1;
            assertEquals(outcome(() -> format.readUuid(text)), outcome(() -> bound.readValue(text, UUID::new)), text);
            assertEquals(outcome(() -> format.readUuid(buffer, 1, to)), outcome(() -> bound.readValue(buffer, 1, to,
                    UUID::new)), text);
            assertEquals(outcome(() -> format.readUuid(octets, 1, octetsTo)), outcome(() -> bound.readValue(octets, 1,
                    octetsTo, UUID::new)), text);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("formats")
    void eachFunctionReceivesWhatTheExceptionCarries(String written, UuidFormat format) {
        Recording recording = new Recording();
        UuidFormat bound = ConfigurableFormatTest.options(format).readRefusal(recording).build();
        for (String text : TEXTS) {
            String buffer = "{" + text + "}";
            int to = text.length() + 1;
            recording.clear();
            Object answered = Answered.read(() -> bound.readValue(text, recording));
            assertEquals(List.of(expected(() -> format.readUuid(text), () -> UuidFormat.STANDARD.readUuid(text), 0,
                    text.length())), recording.calls, text);
            assertSame(recording.marker(), answered, text);
            assertTrue(recording.texts.stream().allMatch(seen -> seen == text), "the caller's own sequence");

            recording.clear();
            answered = Answered.read(() -> bound.readValue(buffer, 1, to, recording));
            assertEquals(List.of(expected(() -> format.readUuid(buffer, 1, to), () -> UuidFormat.STANDARD.readUuid(buffer,
                    1, to), 1, to)), recording.calls, text);
            assertSame(recording.marker(), answered, text);
            assertTrue(recording.texts.stream().allMatch(seen -> seen == buffer), "the caller's own sequence");

            byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
            int octetsTo = octets.length - 1;
            recording.clear();
            answered = Answered.read(() -> bound.readValue(octets, 1, octetsTo, recording));
            assertEquals(List.of(expected(() -> format.readUuid(octets, 1, octetsTo), () -> UuidFormat.STANDARD
                    .readUuid(octets, 1, octetsTo), 1, octetsTo)), recording.calls, text);
            assertSame(recording.marker(), answered, text);
            String asCharacters = new String(octets, StandardCharsets.ISO_8859_1);
            assertTrue(recording.texts.stream().allMatch(seen -> seen.length() == octets.length
                    && seen.toString().equals(asCharacters)), "the octets, each the character of its value");
        }
    }

    /**
     * The call {@link Recording} is to receive where the format answers as {@code read} does, and {@code standard}, of
     * no option, reads the UUID a constraint refuses.
     */
    private static String expected(Supplier<UUID> read, Supplier<UUID> standard, int from, int to) {
        try {
            UUID parsed = read.get();
            return "value " + parsed.getMostSignificantBits() + " " + parsed.getLeastSignificantBits();
        } catch (UuidSyntaxException e) {
            return "syntax " + from + " " + to + " " + e.reason() + " " + e.index();
        } catch (UuidConstraintException e) {
            UUID refused = standard.get();
            return "constraint " + from + " " + to + " " + e.constraint() + " " + refused.getMostSignificantBits()
                    + " " + refused.getLeastSignificantBits();
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("formats")
    void tryReadValueMakesItsValueWithTheFunctionAndNeverCallsTheRefusal(String written, UuidFormat format) {
        List<String> values = new ArrayList<>();
        UuidValue<String> making = (most, least) -> {
            values.add(new UUID(most, least).toString());
            return "made";
        };
        UuidFormat bound = ConfigurableFormatTest.options(format).readRefusal(NOT_CALLED_REFUSAL).build();
        for (String text : TEXTS) {
            String buffer = "{" + text + "}";
            byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
            Optional<UUID> admitted = format.tryReadUuid(text);
            Optional<String> made = admitted.map(uuid -> "made");
            List<String> made3 = admitted.map(uuid -> List.of(uuid.toString(), uuid.toString(), uuid.toString()))
                    .orElse(List.of());
            values.clear();
            assertEquals(made, bound.tryReadValue(text, making), text);
            assertEquals(made, bound.tryReadValue(buffer, 1, text.length() + 1, making), text);
            assertEquals(made, bound.tryReadValue(octets, 1, octets.length - 1, making), text);
            assertEquals(made3, values, text);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("formats")
    void theFormsThatStateAVerdictConsultNoCallersFunction(String written, UuidFormat format) {
        UuidFormat bound = ConfigurableFormatTest.options(format).readRefusal(NOT_CALLED_REFUSAL).build();
        for (String text : TEXTS) {
            String buffer = "{" + text + "}";
            byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
            boolean admitted = format.isValid(text);
            assertEquals(admitted, bound.isValid(text), text);
            assertEquals(admitted, bound.isValid(buffer, 1, text.length() + 1), text);
            assertEquals(admitted, bound.isValid(octets, 1, octets.length - 1), text);
            assertEquals(admitted, bound.tryReadString(text).isPresent(), text);
            assertEquals(admitted, bound.isWritable(text), text);
            if (UuidFormat.STANDARD.isValid(text)) {
                UUID uuid = UuidFormat.STANDARD.readUuid(text);
                assertEquals(format.isWritable(uuid), bound.isWritable(uuid), text);
                assertEquals(ConfigurableFormatTest.refusedFor(format, uuid), ConfigurableFormatTest.refusedFor(bound,
                        uuid), text);
            } else {
                assertEquals(Optional.empty(), bound.tryReadValue(text, NOT_CALLED_VALUE), text);
            }
        }
    }

    @Test
    void aValueFunctionReturningNullIsANullPointerExceptionToEveryReadAndNeverARefusal() {
        UuidFormat format = any(NOT_CALLED_REFUSAL);
        UuidValue<UUID> nothing = (most, least) -> null;
        byte[] octets = ("{" + V4 + "}").getBytes(StandardCharsets.US_ASCII);
        for (Supplier<Object> read : List.<Supplier<Object>>of(() -> format.readValue(V4, nothing),
                () -> format.readValue("{" + V4 + "}", 1, 37, nothing), () -> format.readValue(octets, 1, 37, nothing),
                () -> format.tryReadValue(V4, nothing), () -> format.tryReadValue("{" + V4 + "}", 1, 37, nothing),
                () -> format.tryReadValue(octets, 1, 37, nothing))) {
            assertEquals("the value function answered null",
                    assertThrows(NullPointerException.class, read::get).getMessage());
        }
        assertTrue(format.isValid(V4));
        assertEquals(Optional.empty(), format.tryReadValue("x", nothing), "a refused text calls no value function");
    }

    /** Each form's format, both reads of text and of octets: the same exception and message, and a refusal still empty. */
    @Test
    void aValueFunctionReturningNullIsTheSameNullPointerExceptionUnderEveryForm() {
        UuidValue<UUID> nothing = (most, least) -> null;
        for (UuidFormat.Form form : UuidFormat.Form.values()) {
            UuidFormat format = UuidFormat.builder().form(form).readRefusal(NOT_CALLED_REFUSAL).build();
            StringBuilder written = new StringBuilder();
            format.write(written, UUID.fromString(V4));
            String text = written.toString();
            byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
            for (Supplier<Object> read : List.<Supplier<Object>>of(() -> format.readValue(text, nothing),
                    () -> format.tryReadValue(text, nothing), () -> format.readValue(octets, 0, octets.length, nothing),
                    () -> format.tryReadValue(octets, 0, octets.length, nothing))) {
                NullPointerException thrown = assertThrows(NullPointerException.class, read::get, form.name());
                assertEquals("the value function answered null", thrown.getMessage(), form.name());
            }
            assertEquals(Optional.empty(), format.tryReadValue(text + "0", nothing), form.name());
            assertEquals(Optional.empty(), format.tryReadValue(octets, 1, octets.length, nothing), form.name());
        }
    }

    /** What a refusal answers is what the read throws, the same instance, whatever the read was given to answer. */
    @Test
    void aRefusalsAnswerIsWhatTheReadThrows() {
        RuntimeException held = new IllegalStateException("held");
        ReadRefusal answering = new Held(held);
        for (UuidFormat format : List.of(v7Only(answering), any(answering))) {
            assertSame(held, assertThrows(IllegalStateException.class, () -> format.readUuid("not a uuid")));
            assertSame(held, assertThrows(IllegalStateException.class, () -> format.readString("not a uuid")));
            assertSame(held, assertThrows(IllegalStateException.class, () -> format.readValue("not a uuid",
                    NOT_CALLED_VALUE)));
        }
        assertSame(held, assertThrows(IllegalStateException.class, () -> v7Only(answering).readUuid(V4)));
        assertSame(held, assertThrows(IllegalStateException.class, () -> v7Only(answering).readUuid(NCS)));
        assertEquals(UuidFormat.STANDARD.readUuid(V7), v7Only(answering).readUuid(V7));
    }

    @Test
    void aValueFunctionMayReturnAnInstanceItHolds() {
        UuidValue<UUID> interned = (most, least) -> most == 0 && least == 0 ? Uuids.NIL
                : most == -1 && least == -1 ? Uuids.MAX : new UUID(most, least);
        UuidFormat format = UuidFormat.STANDARD;
        assertSame(Uuids.NIL, format.readValue(NIL, interned));
        assertSame(Uuids.MAX, format.readValue(MAX.toUpperCase(), interned));
        assertSame(Uuids.MAX, format.readValue("<" + MAX + ">", 1, 37, interned));
        assertSame(Uuids.MAX, format.tryReadValue(MAX, interned).orElseThrow());
        assertEquals(UuidFormat.STANDARD.readUuid(V4), format.readValue(V4, interned));
        UuidValue<String> named = (most, least) -> most == 0 && least == 0 ? "nil" : "other";
        assertSame("nil", format.readValue(NIL, named));
        assertSame("refused", Answered.read(() -> any(Answered.of((text, from, to, reason, index) -> "refused",
                (text, from, to, constraint, most, least) -> "refused")).readValue("nil", named)));
    }

    @Test
    void theValueFunctionIsNotCalledWhereAConstraintRefuses() {
        RuntimeException held = new IllegalStateException("held");
        UuidFormat answering = v7Only(new Held(held));
        UuidFormat throwing = v7Only(ReadRefusal.throwing());
        for (String text : List.of(V4, V1, NCS)) {
            assertSame(held, assertThrows(IllegalStateException.class, () -> answering.readValue(text,
                    NOT_CALLED_VALUE)), text);
            assertEquals(Optional.empty(), answering.tryReadValue(text, NOT_CALLED_VALUE), text);
            assertThrows(UuidConstraintException.class, () -> throwing.readValue(text, NOT_CALLED_VALUE), text);
            byte[] octets = ("{" + text + "}").getBytes(StandardCharsets.US_ASCII);
            assertSame(held, assertThrows(IllegalStateException.class, () -> answering.readValue(octets, 1, 37,
                    NOT_CALLED_VALUE)), text);
            assertEquals(Optional.empty(), answering.tryReadValue(octets, 1, 37, NOT_CALLED_VALUE), text);
            assertThrows(UuidConstraintException.class, () -> throwing.readValue(octets, 1, 37, NOT_CALLED_VALUE),
                    text);
        }
    }

    @Test
    void aFormatIsImmutableByConstruction() {
        assertTrue(Modifier.isFinal(UuidFormat.class.getModifiers()));
        for (Field field : UuidFormat.class.getDeclaredFields()) {
            assertTrue(Modifier.isFinal(field.getModifiers()), field::toString);
            assertTrue(Modifier.isPrivate(field.getModifiers()) || Modifier.isStatic(field.getModifiers()),
                    field::toString);
        }
    }

    /** A builder changed after it built a format changes that format not at all. */
    @Test
    void aFormatBuiltIsNotChangedByItsBuilder() {
        UuidFormat.Builder options = UuidFormat.builder().versions(7);
        UuidFormat v7 = options.build();
        options.versions(4).variants(UuidVariant.IETF).readRefusal(NOT_CALLED_REFUSAL);
        assertEquals(Optional.of(List.of(7L)), v7.versions());
        assertEquals(Optional.empty(), v7.variants());
        assertThrows(UuidConstraintException.class, () -> v7.readUuid(V4));
        assertEquals(Optional.of(List.of(4L)), options.build().versions());
    }

    @Test
    void aNullTextOrFunctionIsRefusedWhateverTheFormat() {
        for (UuidFormat format : List.of(UuidFormat.STANDARD, v7Only(new Held(new IllegalStateException())))) {
            assertEquals("text", assertThrows(NullPointerException.class, () -> format.readUuid(null)).getMessage());
            assertEquals("text", assertThrows(NullPointerException.class,
                    () -> format.readUuid((CharSequence) null, 0, 0)).getMessage());
            assertEquals("text", assertThrows(NullPointerException.class,
                    () -> format.readUuid((byte[]) null, 0, 0)).getMessage());
            assertEquals("text", assertThrows(NullPointerException.class, () -> format.tryReadUuid(null))
                    .getMessage());
            assertEquals("text", assertThrows(NullPointerException.class,
                    () -> format.tryReadUuid((byte[]) null, 0, 0)).getMessage());
            assertEquals("text", assertThrows(NullPointerException.class, () -> format.isValid(null)).getMessage());
            assertEquals("value", assertThrows(NullPointerException.class, () -> format.readValue(V7, null))
                    .getMessage());
            assertEquals("value", assertThrows(NullPointerException.class, () -> format.tryReadValue(V7, null))
                    .getMessage());
            assertThrows(IndexOutOfBoundsException.class, () -> format.readUuid(V7, 3, 2));
            assertThrows(IndexOutOfBoundsException.class, () -> format.readUuid(V7, -1, 36));
        }
        assertEquals("refusal", assertThrows(NullPointerException.class, () -> UuidFormat.builder().readRefusal(null))
                .getMessage());
    }

    /** A refusal that answers an exception it holds answers it however long the text, and the read throws only it. */
    @Test
    void aRefusalOfTheCallersOwnAnswersALongTextAsAnyOther() {
        RuntimeException held = new IllegalStateException("held");
        String longText = V4 + "0".repeat(1 << 24);
        assertSame(held, assertThrows(IllegalStateException.class, () -> any(new Held(held)).readUuid(longText)));
        byte[] octets = longText.getBytes(StandardCharsets.US_ASCII);
        assertSame(held, assertThrows(IllegalStateException.class, () -> any(new Held(held)).readUuid(octets, 0,
                octets.length)));
    }

    @Test
    void theThrowingRefusalsAreOneInstanceEach() {
        assertSame(ReadRefusal.throwing(), ReadRefusal.throwing());
        assertSame(WriteRefusal.throwing(), WriteRefusal.throwing());
        UuidFormat format = any(ReadRefusal.throwing());
        UuidSyntaxException e = assertThrows(UuidSyntaxException.class, () -> format.readValue("1-2-3-4-5",
                (most, least) -> "a"));
        assertEquals(Reason.DIGIT + " 1", e.reason() + " " + e.index());
    }

    /**
     * The README's check that says why: a refusal that keeps the reason and index in a holder the caller owns, and
     * answers an exception it holds, so that a refused read allocates nothing.
     */
    @Test
    void aRefusalThatKeepsWhyValidatesAsIsValidDoes() {
        final class Why {
            Enum<?> code;
            int index = -1;
        }
        Why why = new Why();
        RuntimeException refused = new IllegalStateException("refused");
        UuidFormat v7 = v7Only(new ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason,
                    int index) {
                why.code = reason;
                why.index = index;
                return refused;
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format,
                    Constraint constraint, UuidVariant variant, long version) {
                why.code = constraint;
                why.index = -1;
                return refused;
            }
        });
        UuidValue<Boolean> valid = (most, least) -> Boolean.TRUE;
        assertSame(Boolean.TRUE, v7.readValue(V7, valid));
        assertSame(Boolean.TRUE, v7.readValue("<" + V7 + ">", 1, 37, valid));
        assertNull(why.code, "no refusal was called");
        assertThrows(IllegalStateException.class, () -> v7.readValue("<" + V7.replace('c', 'g') + ">", 1, 37, valid));
        assertEquals(Reason.DIGIT + " 16", why.code + " " + why.index);
        assertThrows(IllegalStateException.class, () -> v7.readValue(V7 + "0", valid));
        assertEquals(Reason.LENGTH + " 36", why.code + " " + why.index);
        assertThrows(IllegalStateException.class, () -> v7.readValue(V4, valid));
        assertSame(Constraint.VERSIONS, why.code);
        UuidFormat v7Only = UuidFormat.builder().versions(7).build();
        for (String text : TEXTS) {
            boolean read;
            try {
                read = v7.readValue(text, valid);
            } catch (IllegalStateException e) {
                read = false;
            }
            assertEquals(v7Only.isValid(text), read, text);
        }
    }

    private static Outcome outcome(Supplier<Object> read) {
        try {
            return new Outcome(read.get(), null, null, 0, null);
        } catch (UuidSyntaxException e) {
            return new Outcome(null, e.getClass(), e.reason(), e.index(), e.getMessage());
        } catch (UuidConstraintException e) {
            return new Outcome(null, e.getClass(), e.constraint(), 0, e.getMessage());
        }
    }

    /** A refusal that answers every refusal with the one exception it holds. */
    private record Held(RuntimeException answer) implements ReadRefusal {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason, int index) {
            return answer;
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format,
                Constraint constraint, UuidVariant variant, long version) {
            return answer;
        }
    }

    /** The value function and the refusal, recording each call's arguments and answering a marker of which was called. */
    private static final class Recording implements UuidValue<Object>, ReadRefusal {

        static final Object VALUE = new Object();
        static final Object SYNTAX = new Object();
        static final Object CONSTRAINT = new Object();

        final List<String> calls = new ArrayList<>();
        final List<CharSequence> texts = new ArrayList<>();
        private Object marker;

        void clear() {
            calls.clear();
            texts.clear();
            marker = null;
        }

        Object marker() {
            return marker;
        }

        @Override
        public Object of(long most, long least) {
            calls.add("value " + most + " " + least);
            return marker = VALUE;
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason, int index) {
            texts.add(text);
            calls.add("syntax " + from + " " + to + " " + reason + " " + index);
            return new Answered(marker = SYNTAX);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format,
                Constraint constraint, UuidVariant variant, long version) {
            UUID refused = UuidFormat.STANDARD.readUuid(text, from, to);
            long most = refused.getMostSignificantBits();
            long least = refused.getLeastSignificantBits();
            texts.add(text);
            calls.add("constraint " + from + " " + to + " " + constraint + " " + most + " " + least);
            return new Answered(marker = CONSTRAINT);
        }
    }
}
