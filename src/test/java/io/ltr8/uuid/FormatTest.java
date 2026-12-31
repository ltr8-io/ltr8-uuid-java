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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.uuid.UuidConstraintException.Constraint;
import io.ltr8.uuid.UuidFormat.ReadRefusal;
import io.ltr8.uuid.UuidFormat.WriteRefusal;
import io.ltr8.uuid.UuidSyntaxException.Reason;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * A format reads what it writes and refuses what it would not read: every write, over generated UUIDs and several
 * formats, is read back by the same format to the same value, by each read; a UUID the options refuse is refused by
 * every write, through the write refusal, with the sink as it was. Then each read's own rule: the refusals it is handed
 * and throws, the value function at the read, the text as given, the quiet forms, and the octets.
 */
class FormatTest {

    private static final String V1 = "c232ab00-9414-11ec-b3c8-9f6bdeced846";
    private static final String V4 = "919108f7-52d1-4320-9bac-f847db4148a8";
    private static final String V7 = "017f22e2-79b0-7cc3-98c4-dc0c0c07398f";
    private static final String NCS = "919108f7-52d1-4320-1bac-f847db4148a8";

    /** Formats of each kind of option: none, a version, a variant, both, and variants without the RFC's own. */
    private static final List<UuidFormat> FORMATS = List.of(UuidFormat.STANDARD,
            UuidFormat.builder().versions(4, 7).build(), UuidFormat.builder().variants(UuidVariant.IETF).build(),
            UuidFormat.builder().variants(UuidVariant.IETF, UuidVariant.RESERVED_FUTURE).versions(1, 6, 7).build(),
            UuidFormat.builder().variants(UuidVariant.NCS_COMPATIBLE, UuidVariant.MICROSOFT_COMPATIBLE).build(),
            UuidFormat.builder().versions(0, 15).build());

    /** Random bits, each variant digit with each version digit, and the edges of each half. */
    private static List<UUID> uuids() {
        List<UUID> uuids = new ArrayList<>(List.of(Uuids.NIL, Uuids.MAX, UUID.fromString(V1), UUID.fromString(V4),
                UUID.fromString(V7), new UUID(Long.MIN_VALUE, Long.MIN_VALUE), new UUID(Long.MAX_VALUE,
                        Long.MAX_VALUE), new UUID(1, -1), new UUID(-1, 1)));
        Random random = new Random(9562);
        for (int i = 0; i < 400; i++) {
            long most = random.nextLong();
            long least = random.nextLong();
            if (i < 256) {
                most = most & ~0xF000L | (long) (i & 0xF) << 12;
                least = least & 0x0FFFFFFFFFFFFFFFL | (long) (i >>> 4) << 60;
            }
            uuids.add(new UUID(most, least));
        }
        return uuids;
    }

    private record Halves(long most, long least) {
    }

    @Test
    void everyWriteIsReadBackToTheSameValueByEveryRead() {
        for (UuidFormat format : FORMATS) {
            for (UUID uuid : uuids()) {
                long most = uuid.getMostSignificantBits();
                long least = uuid.getLeastSignificantBits();
                Optional<Constraint> broken = ConfigurableFormatTest.refusedFor(format, uuid);
                if (broken.isPresent()) {
                    continue;
                }
                StringBuilder sink = new StringBuilder("ab");
                format.write(sink, uuid);
                String text = sink.substring(2);
                assertEquals(uuid.toString(), text, "the text is UUID.toString()'s");
                sink.setLength(2);
                format.write(sink, most, least);
                assertEquals("ab" + text, sink.toString());
                byte[] octets = new byte[40];
                assertEquals(39, format.write(octets, 3, uuid));
                assertEquals(text, new String(octets, 3, 36, StandardCharsets.US_ASCII));
                byte[] byHalves = new byte[40];
                assertEquals(38, format.write(byHalves, 2, most, least));
                assertEquals(text, new String(byHalves, 2, 36, StandardCharsets.US_ASCII));

                assertEquals(uuid, format.readUuid(text));
                assertEquals(uuid, format.readUuid(CharBuffer.wrap("x" + text + "y"), 1, 37));
                assertEquals(uuid, format.readUuid(octets, 3, 39));
                assertEquals(Optional.of(uuid), format.tryReadUuid(text));
                assertEquals(new Halves(most, least), format.readValue(text, Halves::new));
                assertEquals(new Halves(most, least), format.readValue(byHalves, 2, 38, Halves::new));
                assertEquals(text, format.readString(text));
                assertTrue(format.isValid(text));
                assertTrue(format.isValid(octets, 3, 39));

                String upper = text.toUpperCase(Locale.ROOT);
                sink.setLength(0);
                format.write(sink, upper);
                assertEquals(upper, sink.toString(), "a String is written as given");
                assertEquals(upper, format.readString(sink));
                assertEquals(uuid, format.readUuid(upper));
            }
        }
    }

    /**
     * The write rule from the other side: every text a format reads, of generated digits in either case and of every
     * variant and version digit, answers a value that format's write writes, and the text written reads back to it.
     * A text the format refuses is one its write of a {@code String} refuses.
     */
    @Test
    void everyValueAReadAnswersIsOneTheSameFormatWrites() {
        Random random = new Random(3339);
        String digits = "0123456789abcdefABCDEF";
        int read = 0;
        for (int n = 0; n < 4000; n++) {
            StringBuilder text = new StringBuilder(36);
            for (int i = 0; i < 36; i++) {
                text.append(i == 8 || i == 13 || i == 18 || i == 23 ? '-' : digits.charAt(random.nextInt(22)));
            }
            for (UuidFormat format : FORMATS) {
                Optional<UUID> answered = format.tryReadUuid(text);
                Optional<String> asGiven = format.tryReadString(text);
                assertEquals(answered.isPresent(), asGiven.isPresent(), text::toString);
                assertEquals(answered.isPresent(), format.isWritable(text), text::toString);
                if (answered.isEmpty()) {
                    assertThrows(UuidConstraintException.class, () -> format.write(new StringBuilder(),
                            text.toString()), text::toString);
                    continue;
                }
                read++;
                UUID uuid = answered.get();
                assertTrue(format.isWritable(uuid), text::toString);
                assertTrue(format.isWritable(uuid.getMostSignificantBits(), uuid.getLeastSignificantBits()),
                        text::toString);
                StringBuilder sink = new StringBuilder();
                format.write(sink, uuid);
                assertEquals(text.toString().toLowerCase(Locale.ROOT), sink.toString());
                assertEquals(uuid, format.readUuid(sink));
                StringBuilder kept = new StringBuilder();
                format.write(kept, asGiven.get());
                assertEquals(text.toString(), kept.toString());
            }
        }
        assertTrue(read > 4000, "every format read some: " + read);
        for (String refused : List.of("", "x", V4 + " ", "{" + V4 + "}", V4.replace('-', '_'))) {
            for (UuidFormat format : FORMATS) {
                assertFalse(format.isWritable(refused), refused);
                assertThrows(UuidSyntaxException.class, () -> format.write(new StringBuilder(), refused), refused);
            }
        }
    }

    @Test
    void aUuidTheOptionsRefuseIsRefusedByEveryWriteAndEveryReadOfItsText() {
        int refused = 0;
        for (UuidFormat format : FORMATS) {
            for (UUID uuid : uuids()) {
                Optional<Constraint> broken = ConfigurableFormatTest.refusedFor(format, uuid);
                if (broken.isEmpty()) {
                    continue;
                }
                refused++;
                Constraint constraint = broken.get();
                String text = uuid.toString();
                StringBuilder sink = new StringBuilder("kept");
                assertEquals(constraint, assertThrows(UuidConstraintException.class, () -> format.write(sink, uuid))
                        .constraint());
                assertEquals(constraint, assertThrows(UuidConstraintException.class, () -> format.write(sink,
                        uuid.getMostSignificantBits(), uuid.getLeastSignificantBits())).constraint());
                assertEquals(constraint, assertThrows(UuidConstraintException.class, () -> format.write(sink, text))
                        .constraint());
                assertEquals("kept", sink.toString(), "a refused write appends nothing");
                byte[] octets = new byte[36];
                assertEquals(constraint, assertThrows(UuidConstraintException.class, () -> format.write(octets, 0,
                        uuid)).constraint());
                assertArrayEquals(new byte[36], octets, "a refused write sets nothing");
                assertEquals(constraint, assertThrows(UuidConstraintException.class, () -> format.readUuid(text))
                        .constraint());
                assertEquals(constraint, assertThrows(UuidConstraintException.class, () -> format.readString(text))
                        .constraint());
                assertFalse(format.isValid(text));
                assertEquals(Optional.empty(), format.tryReadUuid(text));
                assertEquals(Optional.empty(), format.tryReadString(text));
            }
        }
        assertTrue(refused > 1000, "the formats refuse " + refused);
    }

    /** A {@code String} written is judged as its read judges it: the same reason and index, from the text's start. */
    @Test
    void aStringWrittenIsRefusedWithTheReasonAndIndexOfItsRead() {
        for (String text : List.of("", "919108f7", V4 + "0", "{" + V4 + "}", V4.replace('-', '_'), "1-2-3-4-5",
                V4.substring(0, 35) + "g", V4.substring(0, 35) + "\ud835\udfcf", "919108f7-52d1-4320-9bac-f847db4148a")) {
            UuidSyntaxException read = assertThrows(UuidSyntaxException.class, () -> UuidFormat.STANDARD.readUuid(
                    text));
            StringBuilder sink = new StringBuilder("kept");
            UuidSyntaxException written = assertThrows(UuidSyntaxException.class, () -> UuidFormat.STANDARD.write(
                    sink, text));
            assertEquals(read.reason() + " " + read.index(), written.reason() + " " + written.index(), text);
            assertEquals(read.getMessage(), written.getMessage(), text);
            assertEquals("kept", sink.toString());
        }
    }

    /**
     * A write's refusal is handed the text of what it was asked to write, then the format, then why: a {@code String}'s
     * own text, the same reference, and for a {@code UUID} or its halves the library's spelling, the text the write
     * would have written, in lower case whatever case the UUID was read in.
     */
    @Test
    void theWriteRefusalIsHandedWhatWasWrittenAsTextThenTheFormatAndItsAnswerIsThrown() {
        List<Object> handed = new ArrayList<>();
        List<CharSequence> texts = new ArrayList<>();
        RuntimeException answer = new IllegalStateException("the caller's");
        UuidFormat format = UuidFormat.builder().versions(7).writeRefusal(new WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, UuidFormat refusing, Reason reason, int index) {
                texts.add(text);
                handed.add(List.of(text.toString(), refusing, reason, index));
                return answer;
            }

            @Override
            public RuntimeException constraint(CharSequence text, UuidFormat refusing, Constraint constraint,
                    UuidVariant variant, long version) {
                texts.add(text);
                handed.add(List.of(text.toString(), refusing, constraint));
                return answer;
            }
        }).build();
        StringBuilder sink = new StringBuilder();
        String notOne = "x" + V7;
        String upper = V4.toUpperCase(Locale.ROOT);
        UUID v1 = UUID.fromString(V1);
        UUID ncs = UUID.fromString(NCS);
        assertSame(answer, assertThrows(IllegalStateException.class, () -> format.write(sink, notOne)));
        assertSame(answer, assertThrows(IllegalStateException.class, () -> format.write(sink, upper)));
        assertSame(answer, assertThrows(IllegalStateException.class, () -> format.write(sink, v1)));
        assertSame(answer, assertThrows(IllegalStateException.class, () -> format.write(sink,
                v1.getMostSignificantBits(), v1.getLeastSignificantBits())));
        assertSame(answer, assertThrows(IllegalStateException.class, () -> format.write(new byte[36], 0, ncs)));
        assertSame(answer, assertThrows(IllegalStateException.class, () -> format.write(new byte[36], 0,
                ncs.getMostSignificantBits(), ncs.getLeastSignificantBits())));
        assertEquals(List.of(List.of(notOne, format, Reason.DIGIT, 0), List.of(upper, format, Constraint.VERSIONS),
                List.of(V1, format, Constraint.VERSIONS), List.of(V1, format, Constraint.VERSIONS),
                List.of(NCS, format, Constraint.VERSIONS), List.of(NCS, format, Constraint.VERSIONS)), handed);
        assertSame(notOne, texts.get(0), "a String's own text");
        assertSame(upper, texts.get(1), "a String's own text, in the case it was given");
        assertEquals("", sink.toString());
        format.write(sink, V7.toUpperCase(Locale.ROOT));
        assertEquals(V7.toUpperCase(Locale.ROOT), sink.toString());
    }

    /**
     * The spelling of a refused UUID is its text in lower case, character by character, as a sequence of 36: its
     * {@code charAt}, its {@code toString} and its {@code subSequence} of every range agree with
     * {@link UUID#toString()}, and an index or a range outside the 36 throws.
     */
    @Test
    void theSpellingOfARefusedUuidIsItsLowerCaseText() {
        List<CharSequence> spelled = new ArrayList<>();
        UuidFormat refusesAll = UuidFormat.builder().variants(UuidVariant.RESERVED_FUTURE).writeRefusal(
                new WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, UuidFormat format, Reason reason, int index) {
                        throw new AssertionError(reason);
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, UuidFormat format, Constraint constraint,
                            UuidVariant variant, long version) {
                        spelled.add(text);
                        return new IllegalStateException();
                    }
                }).build();
        for (UUID uuid : uuids()) {
            if (refusesAll.isWritable(uuid)) {
                continue;
            }
            spelled.clear();
            assertThrows(IllegalStateException.class, () -> refusesAll.write(new StringBuilder(), uuid));
            CharSequence text = spelled.get(0);
            String expected = uuid.toString();
            assertEquals(36, text.length());
            for (int i = 0; i < 36; i++) {
                assertEquals(expected.charAt(i), text.charAt(i), expected);
            }
            assertEquals(expected, text.toString());
            for (int start = 0; start <= 36; start++) {
                for (int end = start; end <= 36; end++) {
                    CharSequence part = text.subSequence(start, end);
                    assertEquals(end - start, part.length(), expected);
                    assertEquals(expected.substring(start, end), part.toString(), expected);
                }
            }
            assertThrows(IndexOutOfBoundsException.class, () -> text.charAt(36));
            assertThrows(IndexOutOfBoundsException.class, () -> text.charAt(-1));
            assertThrows(IndexOutOfBoundsException.class, () -> text.subSequence(-1, 4));
            assertThrows(IndexOutOfBoundsException.class, () -> text.subSequence(0, 37));
            assertThrows(IndexOutOfBoundsException.class, () -> text.subSequence(5, 4));
            assertEquals(uuid, UuidFormat.STANDARD.readUuid(text));
        }
    }

    /**
     * A read's refusal is handed the very sequence the read was given, the same reference, with the range: a
     * {@code String}, a {@code StringBuilder} and a {@code CharBuffer}, whole and ranged, for each kind of refusal. A read
     * of octets hands a view of the caller's array, made for the refusal.
     */
    @Test
    void aReadsRefusalIsHandedTheVerySequenceTheReadWasGiven() {
        List<CharSequence> handed = new ArrayList<>();
        RuntimeException answer = new IllegalStateException();
        UuidFormat format = UuidFormat.builder().versions(7).readRefusal(new ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat refusing, Reason reason,
                    int index) {
                handed.add(text);
                return answer;
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat refusing,
                    Constraint constraint, UuidVariant variant, long version) {
                handed.add(text);
                return answer;
            }
        }).build();
        for (String refused : List.of("<" + V4 + ">", "<" + V7 + "x>")) {
            int to = refused.length() - 1;
            for (CharSequence text : List.of(refused, new StringBuilder(refused), CharBuffer.wrap(refused))) {
                handed.clear();
                assertThrows(IllegalStateException.class, () -> format.readUuid(text));
                assertThrows(IllegalStateException.class, () -> format.readUuid(text, 1, to));
                assertThrows(IllegalStateException.class, () -> format.readString(text, 1, to));
                assertThrows(IllegalStateException.class, () -> format.readValue(text, 1, to, Halves::new));
                assertEquals(4, handed.size());
                for (CharSequence seen : handed) {
                    assertSame(text, seen, () -> text.getClass().getSimpleName());
                }
            }
        }
    }

    @Test
    void theReadRefusalIsHandedWhatTheReadWasAndItsAnswerIsThrown() {
        List<Object> handed = new ArrayList<>();
        RuntimeException answer = new IllegalStateException("the caller's");
        UuidFormat format = UuidFormat.builder().versions(7).readRefusal(new ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat refusing, Reason reason,
                    int index) {
                handed.add(List.of(text.toString(), from, to, refusing, reason, index));
                return answer;
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat refusing,
                    Constraint constraint, UuidVariant variant, long version) {
                UUID refused = UuidFormat.STANDARD.readUuid(text, from, to);
                long most = refused.getMostSignificantBits();
                long least = refused.getLeastSignificantBits();
                handed.add(List.of(text.toString(), from, to, refusing, constraint, new UUID(most, least)));
                return answer;
            }
        }).build();
        String buffer = "id=" + V4 + ";";
        assertSame(answer, assertThrows(IllegalStateException.class, () -> format.readUuid(buffer, 3, 39)));
        assertSame(answer, assertThrows(IllegalStateException.class, () -> format.readUuid(buffer, 2, 39)));
        assertSame(answer, assertThrows(IllegalStateException.class, () -> format.readValue(buffer, 3, 40,
                Halves::new)));
        assertSame(answer, assertThrows(IllegalStateException.class, () -> format.readString(buffer
                .getBytes(StandardCharsets.US_ASCII), 3, 39)));
        assertEquals(List.of(List.of(buffer, 3, 39, format, Constraint.VERSIONS, UUID.fromString(V4)),
                List.of(buffer, 2, 39, format, Reason.DIGIT, 2), List.of(buffer, 3, 40, format, Reason.LENGTH, 39),
                List.of(buffer, 3, 39, format, Constraint.VERSIONS, UUID.fromString(V4))), handed);
    }

    @Test
    void aRefusalsNullAnswerIsThrownAsANullPointerException() {
        UuidFormat format = UuidFormat.builder().readRefusal(new ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason,
                    int index) {
                return null;
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format,
                    Constraint constraint, UuidVariant variant, long version) {
                return null;
            }
        }).build();
        assertThrows(NullPointerException.class, () -> format.readUuid("x"));
    }

    @Test
    void theQuietFormsCallNeitherRefusalAndMakeNoException() {
        ReadRefusal never = new ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason,
                    int index) {
                throw new AssertionError("syntax refusal called");
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format,
                    Constraint constraint, UuidVariant variant, long version) {
                throw new AssertionError("constraint refusal called");
            }
        };
        UuidFormat format = UuidFormat.builder().versions(4).readRefusal(never).build();
        byte[] octets = (V1 + "x").getBytes(StandardCharsets.US_ASCII);
        for (String text : List.of(V1, V4 + "0", "x", "", NCS)) {
            assertFalse(format.isValid(text));
            assertEquals(Optional.empty(), format.tryReadUuid(text));
            assertEquals(Optional.empty(), format.tryReadString(text));
            assertEquals(Optional.empty(), format.tryReadValue(text, (most, least) -> {
                throw new AssertionError("value function called for a text refused");
            }));
        }
        assertFalse(format.isValid(octets, 0, 36));
        assertFalse(format.isValid(octets, 0, 37));
        assertEquals(Optional.empty(), format.tryReadUuid(octets, 0, 36));
        assertEquals(Optional.empty(), format.tryReadString(octets, 1, 37));
        byte[] inside = ("[" + V4.toUpperCase(Locale.ROOT) + "]").getBytes(StandardCharsets.US_ASCII);
        assertEquals(Optional.of(V4.toUpperCase(Locale.ROOT)), format.tryReadString(inside, 1, 37),
                "the range read, and not the array");
        assertEquals(V4.toUpperCase(Locale.ROOT), format.readString(inside, 1, 37), "the range read, and not the array");
        assertEquals(Optional.of(UUID.fromString(V4)), format.tryReadUuid(V4));
        assertEquals(Optional.of(V4), format.tryReadString(V4));
    }

    @Test
    void theValueFunctionIsCalledOnceAfterTheOptionsAndItsNullIsThrownByEveryRead() {
        int[] calls = new int[1];
        UuidValue<Halves> counted = (most, least) -> {
            calls[0]++;
            return new Halves(most, least);
        };
        UuidFormat format = UuidFormat.builder().versions(4).build();
        assertEquals(new Halves(0x919108f752d14320L, 0x9bacf847db4148a8L), format.readValue(V4, counted));
        assertEquals(1, calls[0]);
        assertThrows(UuidConstraintException.class, () -> format.readValue(V7, counted));
        assertThrows(UuidSyntaxException.class, () -> format.readValue(V4 + " ", counted));
        assertEquals(1, calls[0], "a refused UUID is never made");
        assertEquals("the value function answered null", assertThrows(NullPointerException.class,
                () -> format.readValue(V4, (most, least) -> null)).getMessage());
        assertEquals("the value function answered null", assertThrows(NullPointerException.class,
                () -> format.tryReadValue(V4, (most, least) -> null)).getMessage());
        assertEquals(Optional.of(Uuids.NIL), UuidFormat.STANDARD.tryReadValue(V4, (most, least) -> Uuids.NIL));
        assertThrows(NullPointerException.class, () -> format.readValue(V4, null));
        assertThrows(NullPointerException.class, () -> format.tryReadValue(V4, null));
    }

    @Test
    void readStringAnswersTheTextAsGivenAndAWholeStringIsItself() {
        String mixed = "919108F7-52d1-4320-9BAC-f847db4148a8";
        assertSame(mixed, UuidFormat.STANDARD.readString(mixed));
        assertEquals(mixed, UuidFormat.STANDARD.readString(new StringBuilder(mixed)));
        assertEquals(mixed, UuidFormat.STANDARD.readString("[" + mixed + "]", 1, 37));
        assertEquals(mixed, UuidFormat.STANDARD.readString(("[" + mixed + "]").getBytes(StandardCharsets.UTF_8), 1,
                37));
        assertEquals(Optional.of(mixed), UuidFormat.STANDARD.tryReadString(CharBuffer.wrap(mixed)));
    }

    @Test
    void aWriteIntoABufferTooShortIsRefusedBeforeAnythingIsWrittenOrJudged() {
        UuidFormat v7 = UuidFormat.builder().versions(7).build();
        byte[] destination = new byte[40];
        assertThrows(IndexOutOfBoundsException.class, () -> v7.write(destination, 5, UUID.fromString(V1)));
        assertThrows(IndexOutOfBoundsException.class, () -> v7.write(destination, -1, 0, 0));
        assertArrayEquals(new byte[40], destination);
        assertEquals(40, v7.write(destination, 4, UUID.fromString(V7)));
        assertThrows(NullPointerException.class, () -> v7.write((byte[]) null, 0, UUID.fromString(V7)));
        assertThrows(NullPointerException.class, () -> v7.write(destination, 0, (UUID) null));
        assertThrows(NullPointerException.class, () -> v7.write((StringBuilder) null, UUID.fromString(V7)));
        assertThrows(NullPointerException.class, () -> v7.write(new StringBuilder(), (String) null));
        assertThrows(NullPointerException.class, () -> v7.write(new StringBuilder(), (UUID) null));
    }

    @Test
    void theOptionsAreRefusedAtBuildAsValidateReportsThemAndReadableAsGiven() {
        assertThrows(IllegalArgumentException.class, () -> UuidFormat.builder().versions().build());
        assertThrows(IllegalArgumentException.class, () -> UuidFormat.builder().variants().build());
        assertThrows(IllegalArgumentException.class, () -> UuidFormat.builder().versions(16).build());
        assertThrows(IllegalArgumentException.class, () -> UuidFormat.builder().versions(4)
                .variants(UuidVariant.NCS_COMPATIBLE).build());
        List<String> reported = new ArrayList<>();
        UuidFormat.builder().variants().versions(-1, 4, 16).validate((option, violation, other, value) -> reported
                .add(option + " " + violation + " " + other + " " + value));
        assertEquals(List.of("VARIANTS EMPTY null 0", "VERSIONS OUT_OF_RANGE null -1", "VERSIONS OUT_OF_RANGE null 16"),
                reported);
        UuidFormat format = UuidFormat.builder().variants(UuidVariant.IETF).versions(List.of(7L, 4L)).build();
        assertEquals(Optional.of(List.of(UuidVariant.IETF)), format.variants());
        assertEquals(Optional.of(List.of(7L, 4L)), format.versions());
        assertEquals(Optional.empty(), UuidFormat.STANDARD.variants());
        assertEquals(Optional.empty(), UuidFormat.STANDARD.versions());
        assertThrows(UnsupportedOperationException.class, () -> format.versions().orElseThrow().add(1L));
        assertThrows(NullPointerException.class, () -> UuidFormat.builder().readRefusal(null));
        assertThrows(NullPointerException.class, () -> UuidFormat.builder().writeRefusal(null));
    }

    @Test
    void theDefaultRefusalsAreTheLibrarysExceptionsHoldingNothingOfTheText() {
        UuidSyntaxException syntax = assertThrows(UuidSyntaxException.class, () -> UuidFormat.STANDARD.readUuid(
                "\u00e9" + V4));
        assertEquals(Reason.DIGIT, syntax.reason());
        assertEquals("expected a hexadecimal digit at index 0", syntax.getMessage());
        UuidSyntaxException length = assertThrows(UuidSyntaxException.class, () -> UuidFormat.STANDARD.readUuid(
                "919108f7-52d1-4320-9bac-f847db4148a".getBytes(StandardCharsets.UTF_8), 0, 35));
        assertEquals("expected 36 characters, found 35", length.getMessage());
        UuidSyntaxException written = assertThrows(UuidSyntaxException.class, () -> UuidFormat.STANDARD.write(
                new StringBuilder(), "0\ud835\udfcf"));
        assertEquals(Reason.DIGIT, written.reason());
        UuidConstraintException constraint = assertThrows(UuidConstraintException.class, () -> UuidFormat.builder()
                .versions(4).build().write(new StringBuilder(), UUID.fromString(V1)));
        assertEquals(Constraint.VERSIONS, constraint.constraint());
        assertSame(ReadRefusal.throwing(), ReadRefusal.throwing());
        assertSame(WriteRefusal.throwing(), WriteRefusal.throwing());
    }
}
