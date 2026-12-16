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
 * A parser built with the caller's value function and refusal: with {@code UUID::new} and
 * {@link UuidRefusal#throwing()} it is the default parser exactly, each function receives what the library's exception
 * carries, over text and octets, whole and ranged, what a function returns is the parse's result, {@code tryParse}
 * calls the value function and never the refusal, and the forms that state a verdict call neither.
 */
class CallerFunctionsTest {

    private static final String V1 = "c232ab00-9414-11ec-b3c8-9f6bdeced846";
    private static final String V4 = "919108f7-52d1-4320-9bac-f847db4148a8";
    private static final String V7 = "017f22e2-79b0-7cc3-98c4-dc0c0c07398f";
    private static final String NCS = "919108f7-52d1-4320-1bac-f847db4148a8";
    private static final String NIL = "00000000-0000-0000-0000-000000000000";
    private static final String MAX = "ffffffff-ffff-ffff-ffff-ffffffffffff";

    /** Never called: a parse that calls it fails the test. */
    private static final UuidValue<UUID> NOT_CALLED_VALUE = (most, least) -> {
        throw new AssertionError("value function called");
    };
    private static final UuidRefusal<UUID> NOT_CALLED_REFUSAL = new UuidRefusal<>() {
        @Override
        public UUID syntax(CharSequence text, int from, int to, Reason reason, int index) {
            throw new AssertionError("syntax refusal called");
        }

        @Override
        public UUID constraint(CharSequence text, int from, int to, Constraint constraint, long most, long least) {
            throw new AssertionError("constraint refusal called");
        }
    };

    /** What a parse came to, compared whole: the value, or the exception's type, codes, message and UUID. */
    private record Outcome(Object value, Class<?> type, Object code, int index, String message) {
    }

    /** Every parser of {@link ConfigurableParserTest}, and the one {@link Uuids}' forms stand for. */
    static Stream<Arguments> parsers() {
        return ConfigurableParserTest.verdicts().map(arguments -> arguments(arguments.get()[0], arguments.get()[1]));
    }

    /** A builder of {@code parser}'s options, to bind other functions to them. */
    static UuidParser.Builder<UUID> options(UuidParser<?> parser) {
        UuidParser.Builder<UUID> options = Uuids.parser();
        if (!parser.variants().isEmpty()) {
            options.variants(parser.variants());
        }
        if (!parser.versions().isEmpty()) {
            options.versions(parser.versions());
        }
        return options;
    }

    private static UuidParser<UUID> v7Only(UuidValue<UUID> value, UuidRefusal<UUID> refusal) {
        return Uuids.parser().versions(7).reading(value, refusal).build();
    }

    private static <T> UuidParser<T> any(UuidValue<T> value, UuidRefusal<T> refusal) {
        return Uuids.parser().reading(value, refusal).build();
    }

    /**
     * The tables' texts, and a fuzz: UUIDs with a character changed, inserted or removed, and texts of no form. Each
     * test loops over them, so that the fuzz is not counted as hundreds of tests.
     */
    private static final List<String> TEXTS = texts();

    private static List<String> texts() {
        List<String> texts = new ArrayList<>();
        ConfigurableParserTest.texts().forEach(texts::add);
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
    @MethodSource("parsers")
    void withTheConstructorAndTheThrowingRefusalItIsTheDefaultParser(String written, UuidParser<UUID> parser) {
        UuidParser<UUID> bound = options(parser).reading(UUID::new, UuidRefusal.throwing()).build();
        for (String text : TEXTS) {
            String buffer = "{" + text + "}";
            int to = text.length() + 1;
            byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
            int octetsTo = octets.length - 1;
            assertEquals(outcome(() -> parser.parse(text)), outcome(() -> bound.parse(text)), text);
            assertEquals(outcome(() -> parser.parse(buffer, 1, to)), outcome(() -> bound.parse(buffer, 1, to)), text);
            assertEquals(outcome(() -> parser.parse(octets, 1, octetsTo)), outcome(() -> bound.parse(octets, 1,
                    octetsTo)), text);
            if (parser == UuidParser.ANY) {
                assertEquals(outcome(() -> Uuids.parse(text)), outcome(() -> bound.parse(text)), text);
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("parsers")
    void eachFunctionReceivesWhatTheExceptionCarries(String written, UuidParser<UUID> parser) {
        Recording recording = new Recording();
        UuidParser<Object> bound = options(parser).reading(recording, recording).build();
        for (String text : TEXTS) {
            String buffer = "{" + text + "}";
            int to = text.length() + 1;
            recording.clear();
            Object answered = bound.parse(text);
            assertEquals(List.of(expected(() -> parser.parse(text), () -> Uuids.parse(text), 0, text.length())),
                    recording.calls, text);
            assertSame(recording.marker(), answered, text);
            assertTrue(recording.texts.stream().allMatch(seen -> seen == text), "the caller's own sequence");

            recording.clear();
            answered = bound.parse(buffer, 1, to);
            assertEquals(List.of(expected(() -> parser.parse(buffer, 1, to), () -> Uuids.parse(buffer, 1, to), 1, to)),
                    recording.calls, text);
            assertSame(recording.marker(), answered, text);
            assertTrue(recording.texts.stream().allMatch(seen -> seen == buffer), "the caller's own sequence");

            byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
            int octetsTo = octets.length - 1;
            recording.clear();
            answered = bound.parse(octets, 1, octetsTo);
            assertEquals(List.of(expected(() -> parser.parse(octets, 1, octetsTo), () -> Uuids.parse(octets, 1, octetsTo),
                    1, octetsTo)), recording.calls, text);
            assertSame(recording.marker(), answered, text);
            String asCharacters = new String(octets, StandardCharsets.ISO_8859_1);
            assertTrue(recording.texts.stream().allMatch(seen -> seen.length() == octets.length
                    && seen.toString().equals(asCharacters)), "the octets, each the character of its value");
        }
    }

    /**
     * The call {@link Recording} is to receive where the default parser answers as {@code parse} does, and
     * {@code any}, of no option, reads the UUID a constraint refuses.
     */
    private static String expected(Supplier<UUID> parse, Supplier<UUID> any, int from, int to) {
        try {
            UUID parsed = parse.get();
            return "value " + parsed.getMostSignificantBits() + " " + parsed.getLeastSignificantBits();
        } catch (UuidSyntaxException e) {
            return "syntax " + from + " " + to + " " + e.reason() + " " + e.index();
        } catch (UuidConstraintException e) {
            UUID refused = any.get();
            return "constraint " + from + " " + to + " " + e.constraint() + " " + refused.getMostSignificantBits()
                    + " " + refused.getLeastSignificantBits();
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("parsers")
    void tryParseMakesItsValueWithTheBoundFunctionAndNeverCallsTheBoundRefusal(String written,
            UuidParser<UUID> parser) {
        List<String> values = new ArrayList<>();
        UuidParser<String> bound = options(parser).reading((most, least) -> {
            values.add(new UUID(most, least).toString());
            return "made";
        }, UuidRefusal.<String>of((text, from, to, reason, index) -> {
            throw new AssertionError("syntax refusal called");
        }, (text, from, to, constraint, most, least) -> {
            throw new AssertionError("constraint refusal called");
        })).build();
        for (String text : TEXTS) {
            String buffer = "{" + text + "}";
            byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
            Optional<UUID> admitted = parser.tryParse(text);
            Optional<String> made = admitted.map(uuid -> "made");
            List<String> made3 = admitted.map(uuid -> List.of(uuid.toString(), uuid.toString(), uuid.toString()))
                    .orElse(List.of());
            values.clear();
            assertEquals(made, bound.tryParse(text), text);
            assertEquals(made, bound.tryParse(buffer, 1, text.length() + 1), text);
            assertEquals(made, bound.tryParse(octets, 1, octets.length - 1), text);
            assertEquals(made3, values, text);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("parsers")
    void theFormsThatStateAVerdictConsultNoCallersFunction(String written, UuidParser<UUID> parser) {
        UuidParser<UUID> bound = options(parser).reading(NOT_CALLED_VALUE, NOT_CALLED_REFUSAL).build();
        for (String text : TEXTS) {
            String buffer = "{" + text + "}";
            byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
            boolean admitted = parser.isValid(text);
            assertEquals(admitted, bound.isValid(text), text);
            assertEquals(admitted, bound.isValid(buffer, 1, text.length() + 1), text);
            assertEquals(admitted, bound.isValid(octets, 1, octets.length - 1), text);
            if (Uuids.isValid(text)) {
                assertEquals(parser.violation(Uuids.parse(text)), bound.violation(Uuids.parse(text)), text);
            } else {
                assertEquals(Optional.empty(), bound.tryParse(text), text);
            }
        }
    }

    @Test
    void aValueFunctionReturningNullIsNullToParseAndEmptyToTryParse() {
        UuidParser<UUID> nothing = any((most, least) -> null, NOT_CALLED_REFUSAL);
        assertNull(nothing.parse(V4));
        assertNull(nothing.parse("{" + V4 + "}", 1, 37));
        assertNull(nothing.parse(("{" + V4 + "}").getBytes(StandardCharsets.US_ASCII), 1, 37));
        assertEquals(Optional.empty(), nothing.tryParse(V4));
        assertEquals(Optional.empty(), nothing.tryParse("{" + V4 + "}", 1, 37));
        assertEquals(Optional.empty(), nothing.tryParse(("{" + V4 + "}").getBytes(StandardCharsets.US_ASCII), 1, 37));
        assertTrue(nothing.isValid(V4));
    }

    @Test
    void aConstraintRefusalMayAcceptTheValue() {
        UuidRefusal<UUID> accepting = new UuidRefusal<>() {
            @Override
            public UUID syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw new AssertionError(reason);
            }

            @Override
            public UUID constraint(CharSequence text, int from, int to, Constraint constraint, long most, long least) {
                return new UUID(most, least);
            }
        };
        UuidParser<UUID> v7Only = v7Only(UUID::new, accepting);
        assertEquals(Uuids.parse(V4), v7Only.parse(V4));
        assertEquals(Uuids.parse(NCS), v7Only.parse(NCS));
    }

    @Test
    void aRefusalsReturnIsTheResultAndIsNotJudged() {
        UuidRefusal<UUID> replacing = new Sentinel<>(Uuids.NIL);
        assertSame(Uuids.NIL, v7Only(UUID::new, replacing).parse(V4));
        assertSame(Uuids.NIL, v7Only(UUID::new, replacing).parse("not a uuid"));
        assertSame(Uuids.NIL, any(UUID::new, replacing).parse("not a uuid"));
        UuidParser<UUID> nothing = v7Only(UUID::new, new Sentinel<>(null));
        assertNull(nothing.parse(V4));
        assertNull(nothing.parse("{" + V7 + "}"));
        assertEquals(Optional.of(Constraint.VERSIONS), nothing.violation(Uuids.NIL), "what was returned was refused");
    }

    @Test
    void aValueFunctionMayReturnAnInstanceItHolds() {
        UuidValue<UUID> interned = (most, least) -> most == 0 && least == 0 ? Uuids.NIL
                : most == -1 && least == -1 ? Uuids.MAX : new UUID(most, least);
        UuidParser<UUID> parser = any(interned, UuidRefusal.throwing());
        assertSame(Uuids.NIL, parser.parse(NIL));
        assertSame(Uuids.MAX, parser.parse(MAX.toUpperCase()));
        assertSame(Uuids.MAX, parser.parse("<" + MAX + ">", 1, 37));
        assertSame(Uuids.MAX, parser.tryParse(MAX).orElseThrow());
        assertEquals(Uuids.parse(V4), parser.parse(V4));
        UuidParser<String> named = any((most, least) -> most == 0 && least == 0 ? "nil" : "other",
                new Sentinel<>("refused"));
        assertSame("nil", named.parse(NIL));
        assertSame("refused", named.parse("nil"));
    }

    @Test
    void theValueFunctionIsNotCalledWhereAConstraintRefuses() {
        UuidParser<UUID> sentinel = v7Only(NOT_CALLED_VALUE, new Sentinel<>(Uuids.MAX));
        UuidParser<UUID> throwing = v7Only(NOT_CALLED_VALUE, UuidRefusal.throwing());
        for (String text : List.of(V4, V1, NCS)) {
            assertSame(Uuids.MAX, sentinel.parse(text), text);
            assertEquals(Optional.empty(), sentinel.tryParse(text), text);
            assertThrows(UuidConstraintException.class, () -> throwing.parse(text), text);
            byte[] octets = ("{" + text + "}").getBytes(StandardCharsets.US_ASCII);
            assertSame(Uuids.MAX, sentinel.parse(octets, 1, 37), text);
            assertEquals(Optional.empty(), sentinel.tryParse(octets, 1, 37), text);
            assertThrows(UuidConstraintException.class, () -> throwing.parse(octets, 1, 37), text);
        }
    }

    @Test
    void aParserIsImmutableByConstruction() {
        assertTrue(Modifier.isFinal(UuidParser.class.getModifiers()));
        for (Field field : UuidParser.class.getDeclaredFields()) {
            assertTrue(Modifier.isFinal(field.getModifiers()), field::toString);
            assertTrue(Modifier.isPrivate(field.getModifiers()) || Modifier.isStatic(field.getModifiers()),
                    field::toString);
        }
    }

    @Test
    void readingLeavesTheBuilderItIsCalledOnAsItWas() {
        UuidParser.Builder<UUID> options = Uuids.parser().versions(7);
        UuidParser.Builder<String> reading = options.reading((most, least) -> "read", new Sentinel<>("refused"));
        options.versions(4);
        UuidParser<UUID> uuids = options.build();
        assertEquals(Uuids.parse(V4), uuids.parse(V4));
        assertThrows(UuidConstraintException.class, () -> uuids.parse(V7));

        UuidParser<String> strings = reading.build();
        assertEquals(List.of(7), strings.versions(), "the options given before it are kept");
        assertEquals("read", strings.parse(V7));
        assertEquals("refused", strings.parse(V4));

        reading.variants(UuidVariant.IETF);
        assertEquals(List.of(), options.build().variants(), "an option given the new builder is its own");
        assertEquals(List.of(UuidVariant.IETF), reading.build().variants());
        assertEquals(List.of(), strings.variants(), "a parser built is not changed by its builder");
    }

    @Test
    void readingTakesNoNullFunction() {
        UuidParser.Builder<UUID> options = Uuids.parser();
        UuidRefusal<UUID> throwing = UuidRefusal.throwing();
        assertEquals("value", assertThrows(NullPointerException.class,
                () -> options.reading(null, throwing)).getMessage());
        assertEquals("refusal", assertThrows(NullPointerException.class,
                () -> options.reading(UUID::new, null)).getMessage());
        assertEquals("value", assertThrows(NullPointerException.class,
                () -> options.reading(null, null)).getMessage());
    }

    @Test
    void aNullTextIsRefusedWhateverTheParser() {
        for (UuidParser<?> parser : List.of(UuidParser.ANY, v7Only(UUID::new, new Sentinel<>(Uuids.NIL)))) {
            assertEquals("text", assertThrows(NullPointerException.class, () -> parser.parse(null)).getMessage());
            assertEquals("text", assertThrows(NullPointerException.class,
                    () -> parser.parse((CharSequence) null, 0, 0)).getMessage());
            assertEquals("text", assertThrows(NullPointerException.class,
                    () -> parser.parse((byte[]) null, 0, 0)).getMessage());
            assertEquals("text", assertThrows(NullPointerException.class, () -> parser.tryParse(null)).getMessage());
            assertEquals("text", assertThrows(NullPointerException.class,
                    () -> parser.tryParse((byte[]) null, 0, 0)).getMessage());
            assertEquals("text", assertThrows(NullPointerException.class, () -> parser.isValid(null)).getMessage());
            assertThrows(IndexOutOfBoundsException.class, () -> parser.parse(V7, 3, 2));
            assertThrows(IndexOutOfBoundsException.class, () -> parser.parse(V7, -1, 36));
        }
    }

    @Test
    void ofRoutesEachKindToItsOwnFunction() {
        UuidRefusal<String> routed = UuidRefusal.of((text, from, to, reason, index) -> "syntax " + reason + " " + index,
                (text, from, to, constraint, most, least) -> "constraint " + constraint + " " + new UUID(most, least));
        UuidValue<String> value = (most, least) -> "value";
        assertEquals("syntax " + Reason.DIGIT + " 0", any(value, routed).parse("not a uuid"));
        assertEquals("syntax " + Reason.LENGTH + " 36", any(value, routed).parse(V4 + "0"));
        assertEquals("constraint " + Constraint.VERSIONS + " " + V4,
                Uuids.parser().versions(7).reading(value, routed).build().parse(V4));
        assertEquals("constraint " + Constraint.VARIANTS + " " + NIL,
                Uuids.parser().variants(UuidVariant.IETF).reading(value, routed).build().parse(NIL));
    }

    /** A refusal made by {@code of} answers every refusal as it says, never throwing, however long the text. */
    @Test
    void aRefusalMadeByOfNeverThrows() {
        UuidRefusal<UUID> nil = UuidRefusal.of((text, from, to, reason, index) -> Uuids.NIL,
                (text, from, to, constraint, most, least) -> Uuids.NIL);
        String longText = V4 + "0".repeat(1 << 24);
        assertSame(Uuids.NIL, any(UUID::new, nil).parse(longText));
        byte[] octets = longText.getBytes(StandardCharsets.US_ASCII);
        assertSame(Uuids.NIL, any(UUID::new, nil).parse(octets, 0, octets.length));
        assertSame(Uuids.NIL, v7Only(UUID::new, nil).parse(V4));
        assertSame(Uuids.NIL, v7Only(UUID::new, nil).parse(NCS));
    }

    @Test
    void theThrowingRefusalIsOneInstanceForEveryValue() {
        UuidRefusal<UUID> uuids = UuidRefusal.throwing();
        UuidRefusal<String> strings = UuidRefusal.throwing();
        assertSame(uuids, strings);
        UuidParser<String> parser = any((most, least) -> "a", strings);
        UuidSyntaxException e = assertThrows(UuidSyntaxException.class, () -> parser.parse("1-2-3-4-5"));
        assertEquals(Reason.DIGIT + " 1", e.reason() + " " + e.index());
    }

    /**
     * The README's validating parser: it answers {@code Boolean.TRUE} where {@code isValid} answers true and
     * {@code Boolean.FALSE} where it answers false, and its refusal keeps why in a holder the caller owns.
     */
    @Test
    void aBooleanParserValidatesAndItsRefusalKeepsTheReasonAndIndex() {
        final class Why {
            Enum<?> code;
            int index = -1;
        }
        Why why = new Why();
        UuidParser<Boolean> valid = Uuids.parser().versions(7).reading((most, least) -> Boolean.TRUE,
                UuidRefusal.of((text, from, to, reason, index) -> {
                    why.code = reason;
                    why.index = index;
                    return Boolean.FALSE;
                }, (text, from, to, constraint, most, least) -> {
                    why.code = constraint;
                    why.index = -1;
                    return Boolean.FALSE;
                })).build();
        assertSame(Boolean.TRUE, valid.parse(V7));
        assertSame(Boolean.TRUE, valid.parse("<" + V7 + ">", 1, 37));
        assertSame(Boolean.TRUE, valid.parse(("<" + V7 + ">").getBytes(StandardCharsets.US_ASCII), 1, 37));
        assertNull(why.code, "no refusal was called");

        assertSame(Boolean.FALSE, valid.parse("<" + V7.replace('c', 'g') + ">", 1, 37));
        assertEquals(Reason.DIGIT + " 16", why.code + " " + why.index);
        assertSame(Boolean.FALSE, valid.parse(V7 + "0"));
        assertEquals(Reason.LENGTH + " 36", why.code + " " + why.index);
        assertSame(Boolean.FALSE, valid.parse(V4));
        assertSame(Constraint.VERSIONS, why.code);

        UuidParser<UUID> v7Only = Uuids.parser().versions(7).build();
        for (String text : TEXTS) {
            assertEquals(v7Only.isValid(text), valid.parse(text), text);
        }
    }

    private static Outcome outcome(Supplier<Object> parse) {
        try {
            return new Outcome(parse.get(), null, null, 0, null);
        } catch (UuidSyntaxException e) {
            return new Outcome(null, e.getClass(), e.reason(), e.index(), e.getMessage());
        } catch (UuidConstraintException e) {
            return new Outcome(null, e.getClass(), e.constraint(), 0, e.getMessage());
        }
    }

    /** A refusal that answers every refusal with the one value it holds. */
    private record Sentinel<T>(T answer) implements UuidRefusal<T> {

        @Override
        public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
            return answer;
        }

        @Override
        public T constraint(CharSequence text, int from, int to, Constraint constraint, long most, long least) {
            return answer;
        }
    }

    /** Both functions, recording each call's arguments and answering with a marker of which was called. */
    private static final class Recording implements UuidValue<Object>, UuidRefusal<Object> {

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
        public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
            texts.add(text);
            calls.add("syntax " + from + " " + to + " " + reason + " " + index);
            return marker = SYNTAX;
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, Constraint constraint, long most, long least) {
            texts.add(text);
            calls.add("constraint " + from + " " + to + " " + constraint + " " + most + " " + least);
            return marker = CONSTRAINT;
        }
    }
}
