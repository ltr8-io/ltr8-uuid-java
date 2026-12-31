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

import static io.ltr8.uuid.AllocationProbe.sink;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.ltr8.uuid.UuidConstraintException.Constraint;
import io.ltr8.uuid.UuidFormat.ReadRefusal;
import io.ltr8.uuid.UuidFormat.WriteRefusal;
import io.ltr8.uuid.UuidSyntaxException.Reason;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a format's reads and writes allocate: a read what it answers and nothing else, a quiet form nothing where it
 * refuses, a write into a sink with room nothing, and a refusal answered with an exception the caller holds nothing,
 * but for the view of the octets it is handed over a {@code byte[]}; and the octets of a UUID into and out of the
 * caller's array. Each is held against the same objects built here, exactly, or to the README's figure, as a ceiling.
 * A thrown refusal is mostly the JDK's own stack trace, so it is measured from a stack made up to a fixed depth
 * ({@link AllocationProbe#CALLER_DEPTH}), in the one object layout the build's {@code parseAllocation} sets.
 */
class UuidParseAllocationTest {

    private static final String V4 = "919108f7-52d1-4320-9bac-f847db4148a8";
    private static final long MOST = 0x919108f752d14320L;
    private static final long LEAST = 0x9bacf847db4148a8L;
    private static final String IN_BUFFER = "id=" + V4 + ";";
    private static final int FROM = 3;
    private static final int TO = 39;
    private static final StringBuilder BUILDER = new StringBuilder(V4);
    private static final String REFUSED = "919108f7-52d1-4320-9bac-f847db4148ag";
    private static final String V1 = "c232ab00-9414-11ec-b3c8-9f6bdeced846";
    private static final byte[] IN_OCTETS = IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final byte[] REFUSED_OCTETS = ("id=" + REFUSED + ";").getBytes(StandardCharsets.US_ASCII);
    private static final byte[] V1_OCTETS = ("id=" + V1 + ";").getBytes(StandardCharsets.US_ASCII);
    private static final byte[] WRITTEN = new byte[40];
    private static final StringBuilder WRITTEN_BUILDER = new StringBuilder(80);
    private static final UUID V4_HELD = new UUID(MOST, LEAST);
    private static final UuidValue<UUID> HELD = (most, least) -> V4_HELD;

    private static final UuidFormat V4_OR_V7 = UuidFormat.builder().versions(4, 7).build();
    /** An exception held, of no stack trace, so that a refusal answered with it allocates nothing. */
    private static final RuntimeException ANSWER = new RuntimeException("held", null, false, false) {
    };
    private static final ReadRefusal HELD_READ = new ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason, int index) {
            return ANSWER;
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format,
                Constraint constraint, UuidVariant variant, long version) {
            return ANSWER;
        }
    };
    private static final WriteRefusal HELD_WRITE = new WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, UuidFormat format, Reason reason, int index) {
            return ANSWER;
        }

        @Override
        public RuntimeException constraint(CharSequence text, UuidFormat format, Constraint constraint,
                UuidVariant variant, long version) {
            return ANSWER;
        }
    };
    private static final UuidFormat ANSWERED = UuidFormat.builder().versions(4, 7).readRefusal(HELD_READ)
            .writeRefusal(HELD_WRITE).build();

    /** An object of one reference, as the view of octets a caller's refusal is handed is, so of its size on any JDK. */
    private record View(byte[] octets) {
    }

    /** An object of two {@code long}s, as the spelling of a refused UUID a write's refusal is handed is. */
    private record Spelling(long most, long least) {
    }

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    @Test
    void reads() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("UuidFormat, reads");
        Runnable value = () -> sink = new UUID(MOST, LEAST);
        Runnable present = () -> sink = Optional.of(new UUID(MOST, LEAST));
        for (UuidFormat format : new UuidFormat[] {UuidFormat.STANDARD, V4_OR_V7}) {
            String name = format == UuidFormat.STANDARD ? "STANDARD" : "versions(4, 7)";
            ledger.noneBeyond(name + " .readUuid", () -> sink = format.readUuid(V4), value);
            ledger.noneBeyond(name + " .readUuid ranged", () -> sink = format.readUuid(IN_BUFFER, FROM, TO), value);
            ledger.noneBeyond(name + " .readUuid StringBuilder", () -> sink = format.readUuid(BUILDER), value);
            ledger.noneBeyond(name + " .readUuid byte[]", () -> sink = format.readUuid(IN_OCTETS, FROM, TO), value);
            ledger.noneBeyond(name + " .tryReadUuid", () -> sink = format.tryReadUuid(V4), present);
            ledger.none(name + " .readValue, a held value", () -> sink = format.readValue(V4, HELD));
            ledger.none(name + " .readValue byte[], a held value", () -> sink = format.readValue(IN_OCTETS, FROM, TO,
                    HELD));
            ledger.noneBeyond(name + " .tryReadValue, a held value", () -> sink = format.tryReadValue(V4, HELD),
                    () -> sink = Optional.of(V4_HELD));
            ledger.none(name + " .readString of a whole String", () -> sink = format.readString(V4));
            ledger.none(name + " .isValid", () -> sink = format.isValid(V4));
            ledger.none(name + " .isValid ranged", () -> sink = format.isValid(IN_BUFFER, FROM, TO));
            ledger.none(name + " .isValid byte[]", () -> sink = format.isValid(IN_OCTETS, FROM, TO));
            ledger.none(name + " .isValid refused", () -> sink = format.isValid(REFUSED));
            ledger.none(name + " .isValid byte[] refused", () -> sink = format.isValid(REFUSED_OCTETS, FROM, TO));
            ledger.none(name + " .tryReadUuid refused", () -> sink = format.tryReadUuid(REFUSED));
            ledger.none(name + " .tryReadString refused", () -> sink = format.tryReadString(REFUSED));
            ledger.none(name + " .tryReadValue byte[] refused", () -> sink = format.tryReadValue(REFUSED_OCTETS, FROM,
                    TO, HELD));
        }
        ledger.none("versions(4, 7) .isValid constraint refused", () -> sink = V4_OR_V7.isValid(V1));
        ledger.none("versions(4, 7) .tryReadUuid constraint refused", () -> sink = V4_OR_V7.tryReadUuid(V1));
        ledger.none("versions(4, 7) .isValid byte[] constraint refused",
                () -> sink = V4_OR_V7.isValid(V1_OCTETS, FROM, TO));
    }

    @Test
    void refusals() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("UuidFormat, refusals");
        ledger.none("answered .readUuid refused, a held exception", () -> refuse(() -> ANSWERED.readUuid(REFUSED)));
        ledger.none("answered .readUuid constraint refused, a held exception",
                () -> refuse(() -> ANSWERED.readUuid(V1)));
        Runnable view = () -> sink = new View(REFUSED_OCTETS);
        ledger.noneBeyond("answered .readUuid byte[] refused, a held exception",
                () -> refuse(() -> ANSWERED.readUuid(REFUSED_OCTETS, FROM, TO)), view);
        ledger.noneBeyond("answered .readUuid byte[] constraint refused, a held exception",
                () -> refuse(() -> ANSWERED.readUuid(V1_OCTETS, FROM, TO)), view);
        ledger.noneBeyond("answered .write constraint refused, a held exception, the spelling",
                () -> refuse(() -> ANSWERED.write(WRITTEN_BUILDER, 0L, 0L)), () -> sink = new Spelling(0L, 0L));
        ledger.noneBeyond("answered .write byte[] constraint refused, a held exception, the spelling",
                () -> refuse(() -> ANSWERED.write(WRITTEN, 2, 0L, 0L)), () -> sink = new Spelling(0L, 0L));
        ledger.none("answered .write String refused, a held exception",
                () -> refuse(() -> ANSWERED.write(WRITTEN_BUILDER, REFUSED)));
        ledger.none("answered .write String constraint refused, a held exception, handed what was found",
                () -> refuse(() -> ANSWERED.write(WRITTEN_BUILDER, V1)));
        ledger.throwsAtMost("STANDARD .readUuid refused", UuidSyntaxException.class,
                () -> sink = UuidFormat.STANDARD.readUuid(REFUSED), 2880);
        ledger.throwsAtMost("versions(4, 7) .readUuid constraint refused", UuidConstraintException.class,
                () -> sink = V4_OR_V7.readUuid(V1), 2792);
        ledger.throwsAtMost("STANDARD .readUuid byte[] refused", UuidSyntaxException.class,
                () -> sink = UuidFormat.STANDARD.readUuid(REFUSED_OCTETS, FROM, TO), 2896);
        ledger.throwsAtMost("versions(4, 7) .readUuid byte[] constraint refused", UuidConstraintException.class,
                () -> sink = V4_OR_V7.readUuid(V1_OCTETS, FROM, TO), 2808);
        ledger.throwsAtMost("versions(4, 7) .write constraint refused", UuidConstraintException.class,
                () -> V4_OR_V7.write(WRITTEN_BUILDER, 0L, 0L), 2792 + 32);
    }

    @Test
    void writes() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("UuidFormat, writes");
        for (UuidFormat format : new UuidFormat[] {UuidFormat.STANDARD, V4_OR_V7}) {
            String name = format == UuidFormat.STANDARD ? "STANDARD" : "versions(4, 7)";
            ledger.none(name + " .write UUID into a StringBuilder with room", () -> {
                WRITTEN_BUILDER.setLength(0);
                format.write(WRITTEN_BUILDER, V4_HELD);
            });
            ledger.none(name + " .write halves into a StringBuilder with room", () -> {
                WRITTEN_BUILDER.setLength(0);
                format.write(WRITTEN_BUILDER, MOST, LEAST);
            });
            ledger.none(name + " .write String into a StringBuilder with room", () -> {
                WRITTEN_BUILDER.setLength(0);
                format.write(WRITTEN_BUILDER, V4);
            });
            ledger.none(name + " .write UUID into a byte[]", () -> sink = format.write(WRITTEN, 2, V4_HELD));
            ledger.none(name + " .write halves into a byte[]", () -> sink = format.write(WRITTEN, 2, MOST, LEAST));
            ledger.none(name + " .isWritable", () -> sink = format.isWritable(MOST, LEAST));
            ledger.none(name + " .isWritable of a UUID", () -> sink = format.isWritable(V4_HELD));
        }
    }

    /**
     * Each other form allocates what {@link UuidFormat.Form#HYPHENATED} does, in every row {@link #reads},
     * {@link #refusals} and {@link #writes} hold of it, to the same objects and the same ceilings: its text in its
     * form, in a buffer, in a {@code StringBuilder}, as octets, refused for a digit and for a constraint.
     */
    @Test
    void eachOtherFormAsTheHyphenated() {
        for (UuidFormat.Form form : List.of(UuidFormat.Form.COMPACT, UuidFormat.Form.BRACED)) {
            AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("UuidFormat, " + form);
            String text = in(form, V4);
            String inBuffer = "id=" + text + ";";
            int to = FROM + text.length();
            StringBuilder builder = new StringBuilder(text);
            byte[] inOctets = inBuffer.getBytes(StandardCharsets.US_ASCII);
            String refused = in(form, REFUSED);
            byte[] refusedOctets = ("id=" + refused + ";").getBytes(StandardCharsets.US_ASCII);
            String v1 = in(form, V1);
            byte[] v1Octets = ("id=" + v1 + ";").getBytes(StandardCharsets.US_ASCII);
            Runnable value = () -> sink = new UUID(MOST, LEAST);
            Runnable present = () -> sink = Optional.of(new UUID(MOST, LEAST));
            UuidFormat plain = UuidFormat.builder().form(form).build();
            UuidFormat v4OrV7 = UuidFormat.builder().form(form).versions(4, 7).build();
            for (UuidFormat format : new UuidFormat[] {plain, v4OrV7}) {
                String name = form + (format == plain ? "" : " versions(4, 7)");
                ledger.noneBeyond(name + " .readUuid", () -> sink = format.readUuid(text), value);
                ledger.noneBeyond(name + " .readUuid ranged", () -> sink = format.readUuid(inBuffer, FROM, to), value);
                ledger.noneBeyond(name + " .readUuid StringBuilder", () -> sink = format.readUuid(builder), value);
                ledger.noneBeyond(name + " .readUuid byte[]", () -> sink = format.readUuid(inOctets, FROM, to), value);
                ledger.noneBeyond(name + " .tryReadUuid", () -> sink = format.tryReadUuid(text), present);
                ledger.none(name + " .readValue, a held value", () -> sink = format.readValue(text, HELD));
                ledger.none(name + " .readValue byte[], a held value", () -> sink = format.readValue(inOctets, FROM, to,
                        HELD));
                ledger.noneBeyond(name + " .tryReadValue, a held value", () -> sink = format.tryReadValue(text, HELD),
                        () -> sink = Optional.of(V4_HELD));
                ledger.none(name + " .readString of a whole String", () -> sink = format.readString(text));
                ledger.none(name + " .isValid", () -> sink = format.isValid(text));
                ledger.none(name + " .isValid ranged", () -> sink = format.isValid(inBuffer, FROM, to));
                ledger.none(name + " .isValid byte[]", () -> sink = format.isValid(inOctets, FROM, to));
                ledger.none(name + " .isValid refused", () -> sink = format.isValid(refused));
                ledger.none(name + " .isValid byte[] refused", () -> sink = format.isValid(refusedOctets, FROM, to));
                ledger.none(name + " .tryReadUuid refused", () -> sink = format.tryReadUuid(refused));
                ledger.none(name + " .tryReadString refused", () -> sink = format.tryReadString(refused));
                ledger.none(name + " .tryReadValue byte[] refused", () -> sink = format.tryReadValue(refusedOctets,
                        FROM, to, HELD));
                ledger.none(name + " .write UUID into a StringBuilder with room", () -> {
                    WRITTEN_BUILDER.setLength(0);
                    format.write(WRITTEN_BUILDER, V4_HELD);
                });
                ledger.none(name + " .write halves into a StringBuilder with room", () -> {
                    WRITTEN_BUILDER.setLength(0);
                    format.write(WRITTEN_BUILDER, MOST, LEAST);
                });
                ledger.none(name + " .write String into a StringBuilder with room", () -> {
                    WRITTEN_BUILDER.setLength(0);
                    format.write(WRITTEN_BUILDER, text);
                });
                ledger.none(name + " .write UUID into a byte[]", () -> sink = format.write(WRITTEN, 2, V4_HELD));
                ledger.none(name + " .write halves into a byte[]", () -> sink = format.write(WRITTEN, 2, MOST, LEAST));
                ledger.none(name + " .isWritable", () -> sink = format.isWritable(MOST, LEAST));
                ledger.none(name + " .isWritable of a UUID", () -> sink = format.isWritable(V4_HELD));
            }
            ledger.none(form + " versions(4, 7) .isValid constraint refused", () -> sink = v4OrV7.isValid(v1));
            ledger.none(form + " versions(4, 7) .tryReadUuid constraint refused", () -> sink = v4OrV7.tryReadUuid(v1));
            ledger.none(form + " versions(4, 7) .isValid byte[] constraint refused",
                    () -> sink = v4OrV7.isValid(v1Octets, FROM, to));
            UuidFormat answered = ConfigurableFormatTest.options(ANSWERED).form(form).readRefusal(HELD_READ)
                    .writeRefusal(HELD_WRITE).build();
            // Each call made once, outside the measure, since a lambda that captures is made anew where it is written.
            Runnable readRefused = () -> answered.readUuid(refused);
            Runnable readConstraint = () -> answered.readUuid(v1);
            Runnable readOctets = () -> answered.readUuid(refusedOctets, FROM, to);
            Runnable readOctetsConstraint = () -> answered.readUuid(v1Octets, FROM, to);
            Runnable writeConstraint = () -> answered.write(WRITTEN_BUILDER, 0L, 0L);
            Runnable writeOctetsConstraint = () -> answered.write(WRITTEN, 2, 0L, 0L);
            Runnable writeRefused = () -> answered.write(WRITTEN_BUILDER, refused);
            Runnable writeText = () -> answered.write(WRITTEN_BUILDER, v1);
            Runnable view = () -> sink = new View(refusedOctets);
            Runnable spelling = () -> sink = new Spelling(0L, 0L);
            ledger.none(form + " answered .readUuid refused, a held exception", () -> refuse(readRefused));
            ledger.none(form + " answered .readUuid constraint refused, a held exception", () -> refuse(readConstraint));
            ledger.noneBeyond(form + " answered .readUuid byte[] refused, a held exception", () -> refuse(readOctets),
                    view);
            ledger.noneBeyond(form + " answered .readUuid byte[] constraint refused, a held exception",
                    () -> refuse(readOctetsConstraint), view);
            ledger.noneBeyond(form + " answered .write constraint refused, a held exception, the spelling",
                    () -> refuse(writeConstraint), spelling);
            ledger.noneBeyond(form + " answered .write byte[] constraint refused, a held exception, the spelling",
                    () -> refuse(writeOctetsConstraint), spelling);
            ledger.none(form + " answered .write String refused, a held exception", () -> refuse(writeRefused));
            ledger.none(form + " answered .write String constraint refused, a held exception, handed what was found",
                    () -> refuse(writeText));
            ledger.throwsAtMost(form + " .readUuid refused", UuidSyntaxException.class,
                    () -> sink = plain.readUuid(refused), 2880);
            ledger.throwsAtMost(form + " versions(4, 7) .readUuid constraint refused", UuidConstraintException.class,
                    () -> sink = v4OrV7.readUuid(v1), 2792);
            ledger.throwsAtMost(form + " .readUuid byte[] refused", UuidSyntaxException.class,
                    () -> sink = plain.readUuid(refusedOctets, FROM, to), 2896);
            ledger.throwsAtMost(form + " versions(4, 7) .readUuid byte[] constraint refused",
                    UuidConstraintException.class, () -> sink = v4OrV7.readUuid(v1Octets, FROM, to), 2808);
            ledger.throwsAtMost(form + " versions(4, 7) .write constraint refused", UuidConstraintException.class,
                    () -> v4OrV7.write(WRITTEN_BUILDER, 0L, 0L), 2792 + 32);
        }
    }

    /** The hyphenated {@code text} in {@code form}. */
    private static String in(UuidFormat.Form form, String text) {
        return form == UuidFormat.Form.COMPACT ? text.replace("-", "") : "{" + text + "}";
    }

    /** The 16 octets written into the caller's array, and read from it, allocate nothing but the {@code UUID}. */
    @Test
    void octetsAtAnOffset() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("UUID, octets at an offset");
        ledger.none("Uuids.toBytes into an array", () -> sink = Uuids.toBytes(V4_HELD, WRITTEN, 3));
        ledger.noneBeyond("Uuids.ofBytes at an offset", () -> sink = Uuids.ofBytes(WRITTEN, 3),
                () -> sink = new UUID(MOST, LEAST));
    }

    private static void refuse(Runnable call) {
        try {
            call.run();
        } catch (RuntimeException e) {
            sink = e;
        }
    }
}
