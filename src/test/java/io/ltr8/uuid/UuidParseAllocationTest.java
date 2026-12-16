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

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a parse of a UUID allocates: on success, beyond the value it returns; on a refusal, by the throwing form and by
 * the forms that do not throw. Each is held against the same objects built here, exactly, or to the README's figure,
 * as a ceiling. A thrown refusal is mostly the JDK's own stack trace, so it is measured from a stack made up to a fixed
 * depth ({@link AllocationProbe#CALLER_DEPTH}), in the one object layout the build's {@code parseAllocation} sets.
 *
 * <p>The text is read in place, so a {@code String}, another {@link CharSequence} and a range of a larger buffer cost
 * the same, and each is measured.
 */
class UuidParseAllocationTest {

    private static final String V4 = "919108f7-52d1-4320-9bac-f847db4148a8";
    private static final long MOST = 0x919108f752d14320L;
    private static final long LEAST = 0x9bacf847db4148a8L;
    private static final String IN_BUFFER = "id=919108f7-52d1-4320-9bac-f847db4148a8;";
    private static final int FROM = IN_BUFFER.indexOf('=') + 1;
    private static final int TO = IN_BUFFER.indexOf(';');
    private static final StringBuilder BUILDER = new StringBuilder(V4);
    private static final String REFUSED = "919108f7-52d1-4320-9bac-f847db4148ag";
    private static final UuidParser<UUID> V4_OR_V7 = Uuids.parser().versions(4, 7).build();
    private static final String V1 = "c232ab00-9414-11ec-b3c8-9f6bdeced846";
    private static final String REFUSED_IN_BUFFER = "id=" + REFUSED + ";";
    private static final StringBuilder REFUSED_BUILDER = new StringBuilder(REFUSED);
    private static final String V1_IN_BUFFER = "id=" + V1 + ";";
    private static final StringBuilder V1_BUILDER = new StringBuilder(V1);
    private static final byte[] IN_OCTETS = IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final byte[] REFUSED_OCTETS = REFUSED_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final byte[] V1_OCTETS = V1_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final byte[] WRITTEN = new byte[40];
    private static final StringBuilder WRITTEN_BUILDER = new StringBuilder(40);

    private static final UUID V4_HELD = new UUID(MOST, LEAST);
    /** A value function that returns the instance it holds for the one UUID it knows. */
    private static final UuidValue<UUID> HELD = (most, least) -> most == MOST && least == LEAST ? V4_HELD
            : new UUID(most, least);
    /** A refusal function that answers every refusal with a sentinel it holds. */
    private static final UuidRefusal<UUID> SENTINEL = new UuidRefusal<>() {
        @Override
        public UUID syntax(CharSequence text, int from, int to, UuidSyntaxException.Reason reason, int index) {
            return Uuids.NIL;
        }

        @Override
        public UUID constraint(CharSequence text, int from, int to, UuidConstraintException.Constraint constraint,
                long most, long least) {
            return Uuids.NIL;
        }
    };
    /** An object of one reference, as the view of octets a caller's refusal is handed is, so of its size on any JDK. */
    private record View(byte[] octets) {
    }

    private static final UuidParser<UUID> THROWING = Uuids.parser().versions(4, 7)
            .reading(UUID::new, UuidRefusal.throwing()).build();
    private static final UuidParser<UUID> HELD_ANY = Uuids.parser().reading(HELD, SENTINEL).build();
    private static final UuidParser<UUID> HELD_PARSER = Uuids.parser().versions(4, 7).reading(HELD, SENTINEL).build();

    /** Where {@link #VALID}'s refusal keeps why, so that it records without allocating. */
    private static Enum<?> whyCode;
    private static int whyIndex;
    /** A validating parser: {@code Boolean.TRUE} where it admits, and a refusal that records why and answers false. */
    private static final UuidParser<Boolean> VALID = Uuids.parser().versions(4, 7).reading(
            (most, least) -> Boolean.TRUE, UuidRefusal.of((text, from, to, reason, index) -> {
                whyCode = reason;
                whyIndex = index;
                return Boolean.FALSE;
            }, (text, from, to, constraint, most, least) -> {
                whyCode = constraint;
                whyIndex = -1;
                return Boolean.FALSE;
            })).build();

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    @Test
    void uuid() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("UUID");
        Runnable value = () -> sink = new UUID(MOST, LEAST);
        Runnable present = () -> sink = Optional.of(new UUID(MOST, LEAST));
        ledger.noneBeyond("Uuids.parse \"" + V4 + "\"", () -> sink = Uuids.parse(V4), value);
        ledger.noneBeyond("Uuids.parse ranged", () -> sink = Uuids.parse(IN_BUFFER, FROM, TO), value);
        ledger.noneBeyond("Uuids.parse StringBuilder", () -> sink = Uuids.parse(BUILDER), value);
        ledger.noneBeyond("Uuids.tryParse", () -> sink = Uuids.tryParse(V4), present);
        ledger.noneBeyond("Uuids.tryParse ranged", () -> sink = Uuids.tryParse(IN_BUFFER, FROM, TO), present);
        ledger.none("Uuids.isValid", () -> sink = Uuids.isValid(V4));
        ledger.none("Uuids.isValid ranged", () -> sink = Uuids.isValid(IN_BUFFER, FROM, TO));
        ledger.throwsAtMost("Uuids.parse refused \"" + REFUSED + "\"", UuidSyntaxException.class,
                () -> sink = Uuids.parse(REFUSED), 2880);
        ledger.none("Uuids.tryParse refused", () -> sink = Uuids.tryParse(REFUSED));
        ledger.none("Uuids.isValid refused", () -> sink = Uuids.isValid(REFUSED));

        ledger.noneBeyond("UuidParser.ANY.parse", () -> sink = UuidParser.ANY.parse(V4), value);
        ledger.noneBeyond("UuidParser.ANY.parse ranged", () -> sink = UuidParser.ANY.parse(IN_BUFFER, FROM, TO),
                value);
        ledger.noneBeyond("UuidParser.ANY.tryParse", () -> sink = UuidParser.ANY.tryParse(V4), present);
        ledger.none("UuidParser.ANY.isValid", () -> sink = UuidParser.ANY.isValid(V4));
        ledger.throwsAtMost("UuidParser.ANY.parse refused", UuidSyntaxException.class,
                () -> sink = UuidParser.ANY.parse(REFUSED), 2880);
        ledger.none("UuidParser.ANY.tryParse refused", () -> sink = UuidParser.ANY.tryParse(REFUSED));
        ledger.none("UuidParser.ANY.isValid refused", () -> sink = UuidParser.ANY.isValid(REFUSED));

        ledger.noneBeyond("versions(4, 7) parser .parse", () -> sink = V4_OR_V7.parse(V4), value);
        ledger.noneBeyond("versions(4, 7) parser .parse ranged", () -> sink = V4_OR_V7.parse(IN_BUFFER, FROM, TO),
                value);
        ledger.noneBeyond("versions(4, 7) parser .tryParse", () -> sink = V4_OR_V7.tryParse(V4), present);
        ledger.none("versions(4, 7) parser .isValid", () -> sink = V4_OR_V7.isValid(V4));
        ledger.throwsAtMost("versions(4, 7) parser .parse refused \"" + V1 + "\"", UuidConstraintException.class,
                () -> sink = V4_OR_V7.parse(V1), 2792);
        ledger.none("versions(4, 7) parser .tryParse refused", () -> sink = V4_OR_V7.tryParse(V1));
        ledger.none("versions(4, 7) parser .isValid refused", () -> sink = V4_OR_V7.isValid(V1));
    }

    /** Octets are read in place as a {@link CharSequence} is; a thrown refusal is handed them as one. */
    @Test
    void octets() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("UUID, octets");
        Runnable value = () -> sink = new UUID(MOST, LEAST);
        Runnable present = () -> sink = Optional.of(new UUID(MOST, LEAST));
        ledger.noneBeyond("Uuids.parse byte[]", () -> sink = Uuids.parse(IN_OCTETS, FROM, TO), value);
        ledger.noneBeyond("Uuids.tryParse byte[]", () -> sink = Uuids.tryParse(IN_OCTETS, FROM, TO), present);
        ledger.none("Uuids.isValid byte[]", () -> sink = Uuids.isValid(IN_OCTETS, FROM, TO));
        ledger.throwsAtMost("Uuids.parse byte[] refused", UuidSyntaxException.class,
                () -> sink = Uuids.parse(REFUSED_OCTETS, FROM, TO), 2896);
        ledger.none("Uuids.tryParse byte[] refused", () -> sink = Uuids.tryParse(REFUSED_OCTETS, FROM, TO));
        ledger.none("Uuids.isValid byte[] refused", () -> sink = Uuids.isValid(REFUSED_OCTETS, FROM, TO));

        ledger.noneBeyond("versions(4, 7) parser .parse byte[]", () -> sink = V4_OR_V7.parse(IN_OCTETS, FROM, TO),
                value);
        ledger.noneBeyond("versions(4, 7) parser .tryParse byte[]",
                () -> sink = V4_OR_V7.tryParse(IN_OCTETS, FROM, TO), present);
        ledger.none("versions(4, 7) parser .isValid byte[]", () -> sink = V4_OR_V7.isValid(IN_OCTETS, FROM, TO));
        ledger.throwsAtMost("versions(4, 7) parser .parse byte[] constraint refused", UuidConstraintException.class,
                () -> sink = V4_OR_V7.parse(V1_OCTETS, FROM, TO), 2808);
        ledger.none("versions(4, 7) parser .tryParse byte[] constraint refused",
                () -> sink = V4_OR_V7.tryParse(V1_OCTETS, FROM, TO));
        ledger.none("versions(4, 7) parser .isValid byte[] constraint refused",
                () -> sink = V4_OR_V7.isValid(V1_OCTETS, FROM, TO));

        ledger.noneBeyond("bound parser .parse byte[], UUID::new", () -> sink = THROWING.parse(IN_OCTETS, FROM, TO),
                value);
        ledger.none("bound parser .parse byte[], a held value", () -> sink = HELD_PARSER.parse(IN_OCTETS, FROM, TO));
        ledger.noneBeyond("bound parser .tryParse byte[], a held value",
                () -> sink = HELD_PARSER.tryParse(IN_OCTETS, FROM, TO), () -> sink = Optional.of(V4_HELD));
        Runnable view = () -> sink = new View(REFUSED_OCTETS);
        ledger.noneBeyond("bound parser .parse byte[] refused, a held sentinel",
                () -> sink = HELD_PARSER.parse(REFUSED_OCTETS, FROM, TO), view);
        ledger.noneBeyond("bound parser .parse byte[] constraint refused, a held sentinel",
                () -> sink = HELD_PARSER.parse(V1_OCTETS, FROM, TO), view);
        ledger.none("bound parser .tryParse byte[] refused, a held sentinel",
                () -> sink = HELD_PARSER.tryParse(REFUSED_OCTETS, FROM, TO));
        ledger.throwsAtMost("bound parser .parse byte[] refused, throwing()", UuidSyntaxException.class,
                () -> sink = THROWING.parse(REFUSED_OCTETS, FROM, TO), 2896);
        ledger.throwsAtMost("bound parser .parse byte[] constraint refused, throwing()", UuidConstraintException.class,
                () -> sink = THROWING.parse(V1_OCTETS, FROM, TO), 2808);
        ledger.none("validating parser .parse byte[]", () -> sink = VALID.parse(IN_OCTETS, FROM, TO));
        ledger.noneBeyond("validating parser .parse byte[] refused", () -> sink = VALID.parse(REFUSED_OCTETS, FROM, TO),
                view);
    }

    /** The text and the octets written into the caller's buffer, and the octets read from it, allocate nothing. */
    @Test
    void writersAndOctetsAtAnOffset() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("UUID, written");
        ledger.none("Uuids.writeText byte[]", () -> sink = Uuids.writeText(MOST, LEAST, WRITTEN, 2));
        ledger.none("Uuids.writeText StringBuilder with room", () -> {
            WRITTEN_BUILDER.setLength(0);
            Uuids.writeText(MOST, LEAST, WRITTEN_BUILDER);
        });
        ledger.none("Uuids.toBytes into an array", () -> sink = Uuids.toBytes(V4_HELD, WRITTEN, 3));
        ledger.noneBeyond("Uuids.ofBytes at an offset", () -> sink = Uuids.ofBytes(WRITTEN, 3),
                () -> sink = new UUID(MOST, LEAST));
    }

    /**
     * A parser built with the caller's functions: with {@code UUID::new}, the {@code UUID} and nothing else; with
     * functions that return an instance they hold, nothing on success and nothing on either refusal, and
     * {@code tryParse} the {@link Optional} alone; a validating parser nothing either way; with
     * {@link UuidRefusal#throwing()}, what {@code parse} costs.
     */
    @Test
    void callerFunctions() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("UUID, the caller's functions");
        Runnable value = () -> sink = new UUID(MOST, LEAST);

        ledger.noneBeyond("bound parser .parse, UUID::new", () -> sink = THROWING.parse(V4), value);
        ledger.noneBeyond("bound parser .parse ranged, UUID::new", () -> sink = THROWING.parse(IN_BUFFER, FROM, TO),
                value);
        ledger.noneBeyond("bound parser .parse StringBuilder, UUID::new", () -> sink = THROWING.parse(BUILDER), value);

        for (UuidParser<UUID> held : List.of(HELD_ANY, HELD_PARSER)) {
            String name = held == HELD_ANY ? "bound parser" : "bound versions(4, 7) parser";
            ledger.none(name + " .parse, a held value", () -> sink = held.parse(V4));
            ledger.none(name + " .parse ranged, a held value", () -> sink = held.parse(IN_BUFFER, FROM, TO));
            ledger.none(name + " .parse StringBuilder, a held value", () -> sink = held.parse(BUILDER));
            ledger.noneBeyond(name + " .tryParse, a held value", () -> sink = held.tryParse(V4),
                    () -> sink = Optional.of(V4_HELD));
            ledger.noneBeyond(name + " .tryParse ranged, a held value", () -> sink = held.tryParse(IN_BUFFER, FROM, TO),
                    () -> sink = Optional.of(V4_HELD));
            ledger.none(name + " .isValid, a held value", () -> sink = held.isValid(V4));

            ledger.none(name + " .parse refused, a held sentinel", () -> sink = held.parse(REFUSED));
            ledger.none(name + " .parse ranged refused, a held sentinel",
                    () -> sink = held.parse(REFUSED_IN_BUFFER, FROM, TO));
            ledger.none(name + " .parse StringBuilder refused, a held sentinel",
                    () -> sink = held.parse(REFUSED_BUILDER));
            ledger.none(name + " .tryParse refused", () -> sink = held.tryParse(REFUSED));
            ledger.none(name + " .isValid refused", () -> sink = held.isValid(REFUSED));
        }

        ledger.none("bound versions(4, 7) parser .parse constraint refused, a held sentinel",
                () -> sink = HELD_PARSER.parse(V1));
        ledger.none("bound versions(4, 7) parser .parse ranged constraint refused, a held sentinel",
                () -> sink = HELD_PARSER.parse(V1_IN_BUFFER, FROM, TO));
        ledger.none("bound versions(4, 7) parser .parse StringBuilder constraint refused, a held sentinel",
                () -> sink = HELD_PARSER.parse(V1_BUILDER));
        ledger.none("bound versions(4, 7) parser .tryParse constraint refused", () -> sink = HELD_PARSER.tryParse(V1));

        ledger.none("validating parser .parse", () -> sink = VALID.parse(V4));
        ledger.none("validating parser .parse ranged", () -> sink = VALID.parse(IN_BUFFER, FROM, TO));
        ledger.none("validating parser .parse StringBuilder", () -> sink = VALID.parse(BUILDER));
        ledger.none("validating parser .parse refused", () -> sink = VALID.parse(REFUSED));
        ledger.none("validating parser .parse ranged refused", () -> sink = VALID.parse(REFUSED_IN_BUFFER, FROM, TO));
        ledger.none("validating parser .parse StringBuilder refused", () -> sink = VALID.parse(REFUSED_BUILDER));
        ledger.none("validating parser .parse constraint refused", () -> sink = VALID.parse(V1));

        ledger.throwsAtMost("bound parser .parse refused, throwing()", UuidSyntaxException.class,
                () -> sink = THROWING.parse(REFUSED), 2880);
        ledger.throwsAtMost("bound parser .parse ranged refused, throwing()", UuidSyntaxException.class,
                () -> sink = THROWING.parse(REFUSED_IN_BUFFER, FROM, TO), 2880);
        ledger.throwsAtMost("bound parser .parse constraint refused, throwing()", UuidConstraintException.class,
                () -> sink = THROWING.parse(V1), 2792);
    }
}
