package io.ltr8.uuid;

import io.ltr8.uuid.UuidConstraintException.Constraint;
import io.ltr8.uuid.UuidFormat.ReadRefusal;
import io.ltr8.uuid.UuidSyntaxException.Reason;
import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Counts;
import io.ltr8.vectors.HubSuite.Format;
import java.math.BigInteger;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

/**
 * The hub's conformance suite, at the commit {@code SUITE_PIN} names, every case judged through each entry point of
 * {@link UuidFormat}: text whole and over a range, as a {@code String} and as a {@code CharBuffer}, its UTF-8 octets
 * over a range of a {@code byte[]}, the caller's functions, each write of a format, and every function of
 * {@link Uuids} over the value read.
 */
class HubVectorsTest {

    private static final Map<String, Format> FORMATS = Map.of("uuid", new Format(Set.of("variants", "versions"),
            Map.of("LENGTH", true, "SEPARATOR", true, "DIGIT", true), Set.of("variants", "versions")));

    // Text about a range, so that a refusal's index is seen to count from the start of the caller's buffer.
    private static final String BEFORE = "xyz";
    private static final String AFTER = "0-0";

    /** A syntax refusal as a caller's function receives it, so that the functions are judged as the exception is. */
    private record Syntax(Reason reason, int index) {
    }

    /** Every UUID the suite accepts, for the order, which no single case states. */
    private final List<UUID> accepted = Collections.synchronizedList(new ArrayList<>());

    /** What the suite at {@code SUITE_PIN} comes to: the cases asked, and none skipped. It changes with the pin. */
    private static final Counts COUNTS = new Counts(1813, Map.of());

    @TestFactory
    List<DynamicTest> everyCaseOfTheHubsSuiteHolds() {
        List<DynamicTest> tests = new ArrayList<>(HubSuite.tests("ltr8-uuid", FORMATS, Set.of(), COUNTS, this::judge));
        tests.add(dynamicTest("the order of the UUIDs the suite accepts", this::order));
        return tests;
    }

    /** The README's order: by the 16 octets as unsigned numbers, which is the order of the lower-case text. */
    private void order() {
        List<UUID> byOctets = new ArrayList<>(accepted);
        byOctets.sort(Uuids.OCTET_ORDER);
        List<UUID> byText = new ArrayList<>(accepted);
        byText.sort(Comparator.comparing(UUID::toString));
        if (!byOctets.equals(byText)) {
            fail("Uuids.OCTET_ORDER does not order " + accepted.size() + " UUIDs as their lower-case text");
        }
        for (int i = 1; i < byOctets.size(); i++) {
            UUID a = byOctets.get(i - 1);
            UUID b = byOctets.get(i);
            int expected = new BigInteger(1, Uuids.toBytes(a)).compareTo(new BigInteger(1, Uuids.toBytes(b)));
            if (Integer.signum(Uuids.OCTET_ORDER.compare(a, b)) != expected) {
                fail("Uuids.OCTET_ORDER orders " + a + " and " + b + " otherwise than their octets");
            }
        }
    }

    /**
     * The case through a format of its options: built and refused as the case says, every read of each input, the
     * read refusal and the value function handed what the exception carries, the quiet forms, and each write: of the
     * value, of its halves and of the text, read back by the same format, and refused where its read refuses.
     */
    private List<String> judge(Case c) {
        UuidFormat.Builder builder = UuidFormat.builder();
        if (c.option("variants") instanceof List<?> names) {
            builder.variants(names.stream().map(n -> UuidVariant.valueOf((String) n)).toList());
        }
        if (c.option("versions") instanceof List<?> numbers) {
            builder.versions(numbers.stream().mapToLong(HubSuite::longValue).toArray());
        }
        List<String> violations = new ArrayList<>();
        builder.validate((option, violation, other, value) -> violations.add(option + " " + violation));
        UuidFormat format;
        try {
            format = builder.build();
        } catch (IllegalArgumentException e) {
            if (c.refused() != null && c.refused().options()) {
                return violations.isEmpty() ? List.of("format build refused, and validate reported nothing")
                        : List.of();
            }
            return List.of("building the format was refused: " + e.getMessage());
        }
        if (c.refused() != null && c.refused().options()) {
            return List.of("the format was built, and the case refuses its options");
        }
        if (!violations.isEmpty()) {
            return List.of("format validate reported " + violations + " for options a format was built with");
        }
        List<String> differences = new ArrayList<>();
        if (c.value() != null) {
            UUID uuid = uuidOf((Map<?, ?>) c.value());
            formatWritten(format, uuid, c.written(), differences);
            if (!uuid.toString().equals(c.written())) {
                differences.add(HubSuite.differs("UUID.toString", c.written(), uuid.toString()));
            }
            return differences;
        }
        Recorded recorded = new Recorded();
        UuidFormat answering = builder.readRefusal(recorded).build();
        List<Read> reads = new ArrayList<>();
        boolean accepts = c.accepted() != null;
        if (c.input() != null) {
            String text = c.input();
            String buffer = BEFORE + text + AFTER;
            int from = BEFORE.length();
            int to = from + text.length();
            reads.add(new Read("format.readUuid(String)", text, 0, false, () -> format.readUuid(text)));
            reads.add(new Read("format.readUuid(CharBuffer)", text, 0, false,
                    () -> format.readUuid(CharBuffer.wrap(text))));
            reads.add(new Read("format.readUuid(String, from, to)", text, from, false,
                    () -> format.readUuid(buffer, from, to)));
            // The text answered is read by the JDK, so that a refused text answered as it was is seen accepted.
            reads.add(new Read("format.readString(String)", text, 0, false, () -> {
                String read = format.readString(text);
                return read == text ? UUID.fromString(read) : Uuids.NIL;
            }));
            reads.add(new Read("format.readValue(StringBuilder, from, to)", text, from, false,
                    () -> format.readValue(new StringBuilder(buffer), from, to, UUID::new)));
            same("format.isValid", format.isValid(text), accepts, differences);
            same("format.isValid(from, to)", format.isValid(buffer, from, to), accepts, differences);
            present("format.tryReadUuid", format.tryReadUuid(text), c, differences);
            present("format.tryReadUuid(from, to)", format.tryReadUuid(buffer, from, to), c, differences);
            present("format.tryReadValue", format.tryReadValue(text, UUID::new), c, differences);
            if (format.tryReadString(buffer, from, to).map(read -> !read.equals(text)).orElse(accepts)) {
                differences.add("format.tryReadString(from, to) answered " + format.tryReadString(buffer, from, to));
            }
            recorded.judge("format readRefusal(recorded).readValue of text", c, text, 0, false,
                    () -> answering.readValue(text, UUID::new), differences);
            recorded.judge("format readRefusal(recorded).readUuid of text, from, to", c, text, from, false,
                    () -> answering.readUuid(buffer, from, to), differences);
            StringBuilder sink = new StringBuilder("ab");
            reads.add(new Read("format.write(StringBuilder, String)", text, 0, false, () -> {
                format.write(sink, text);
                return sink.toString().equals("ab" + text) ? format.readUuid(sink, 2, sink.length()) : null;
            }));
            if (!lone(text)) {
                formatOctets("UTF-8", text.getBytes(StandardCharsets.UTF_8), text, format, answering, recorded, c,
                        reads, differences);
            }
        } else {
            formatOctets("octets", c.octets(), null, format, answering, recorded, c, reads, differences);
        }
        for (Read read : reads) {
            read.judge(c, differences);
        }
        if (accepts) {
            values(c, differences);
            UUID uuid = uuidOf((Map<?, ?>) c.accepted());
            if (!format.isWritable(uuid) || !format.isWritable(uuid.getMostSignificantBits(),
                    uuid.getLeastSignificantBits())) {
                differences.add("format.isWritable is false of a UUID the format reads");
            }
            formatWritten(format, uuid, c.written(), differences);
        } else if (c.refused().constraint() != null) {
            UUID uuid = UuidFormat.STANDARD.readUuid(c.input() != null ? c.input()
                    : new String(c.octets(), StandardCharsets.UTF_8));
            if (format.isWritable(uuid) || format.isWritable(uuid.getMostSignificantBits(),
                    uuid.getLeastSignificantBits())) {
                differences.add("format.isWritable is true of a UUID the options refuse");
            }
            StringBuilder sink = new StringBuilder("kept");
            for (Runnable write : List.<Runnable>of(() -> format.write(sink, uuid), () -> format.write(sink,
                    uuid.getMostSignificantBits(), uuid.getLeastSignificantBits()), () -> format.write(new byte[36], 0,
                    uuid))) {
                try {
                    write.run();
                    differences.add("a format write of " + uuid + " was not refused, expected " + expected(c));
                } catch (UuidConstraintException e) {
                    if (!named(e.constraint(), c)) {
                        differences.add("a format write refused the constraint " + e.constraint() + ", expected "
                                + expected(c));
                    }
                    defaultsAsReleased("a format write", e, differences);
                }
            }
            if (!sink.toString().equals("kept")) {
                differences.add("a refused format write appended " + sink);
            }
        }
        return differences;
    }

    /** The octets through a format, whole and over a range of a larger array. */
    private static void formatOctets(String kind, byte[] octets, String text, UuidFormat format, UuidFormat answering,
                                     Recorded recorded, Case c, List<Read> reads, List<String> differences) {
        byte[] buffer = new byte[octets.length + 5];
        buffer[0] = 'x';
        buffer[1] = 'y';
        System.arraycopy(octets, 0, buffer, 2, octets.length);
        buffer[buffer.length - 3] = '0';
        buffer[buffer.length - 2] = '-';
        buffer[buffer.length - 1] = '0';
        int from = 2;
        int to = from + octets.length;
        boolean accepts = c.accepted() != null;
        reads.add(new Read("format.readUuid(byte[] " + kind + ", 0, length)", text, 0, true,
                () -> format.readUuid(octets, 0, octets.length)));
        reads.add(new Read("format.readUuid(byte[] " + kind + ", from, to)", text, from, true,
                () -> format.readUuid(buffer, from, to)));
        reads.add(new Read("format.readValue(byte[] " + kind + ", from, to)", text, from, true,
                () -> format.readValue(buffer, from, to, UUID::new)));
        reads.add(new Read("format.readString(byte[] " + kind + ", from, to)", text, from, true,
                () -> UUID.fromString(format.readString(buffer, from, to))));
        same("format.isValid(byte[] " + kind + ")", format.isValid(buffer, from, to), accepts, differences);
        present("format.tryReadUuid(byte[] " + kind + ")", format.tryReadUuid(buffer, from, to), c, differences);
        present("format.tryReadValue(byte[] " + kind + ")", format.tryReadValue(buffer, from, to, UUID::new), c,
                differences);
        if (format.tryReadString(buffer, from, to).isPresent() != accepts) {
            differences.add("format.tryReadString(byte[] " + kind + ") answered " + format.tryReadString(buffer,
                    from, to));
        }
        recorded.judge("format readRefusal(recorded).readUuid of byte[] " + kind, c, text, from, true,
                () -> answering.readUuid(buffer, from, to), differences);
    }

    /**
     * Each write of a format of the UUID, which must be {@code expected}, and read back by the format; and of
     * {@link UuidFormat#STANDARD}, which every UUID is written by.
     */
    private static void formatWritten(UuidFormat format, UUID uuid, String expected, List<String> differences) {
        long most = uuid.getMostSignificantBits();
        long least = uuid.getLeastSignificantBits();
        for (UuidFormat each : format == UuidFormat.STANDARD ? List.of(format) : List.of(format,
                UuidFormat.STANDARD)) {
            StringBuilder sink = new StringBuilder("ab");
            each.write(sink, uuid);
            if (!sink.toString().equals("ab" + expected)) {
                differences.add(HubSuite.differs("format.write(StringBuilder, UUID)", "ab" + expected, sink));
            }
            sink.setLength(2);
            each.write(sink, most, least);
            if (!sink.toString().equals("ab" + expected)) {
                differences.add(HubSuite.differs("format.write(StringBuilder, long, long)", "ab" + expected, sink));
            }
            if (!uuid.equals(each.readUuid(sink, 2, sink.length()))) {
                differences.add("format.readUuid did not read back the text written of " + uuid);
            }
            byte[] destination = new byte[40];
            int end = each.write(destination, 2, uuid);
            String inArray = new String(destination, 2, end - 2, StandardCharsets.US_ASCII);
            if (end != 38 || !inArray.equals(expected)) {
                differences.add(HubSuite.differs("format.write(byte[], int, UUID)", expected, inArray));
            }
            byte[] byHalves = new byte[40];
            if (each.write(byHalves, 2, most, least) != 38 || !Arrays.equals(byHalves, destination)) {
                differences.add("format.write(byte[], int, long, long) differs from the write of the UUID");
            }
        }
    }

    /**
     * The library's own constraint refusal is as 1.0.0 made it, whatever a caller's refusal is handed: of its class
     * alone, with no cause, and with 1.0.0's message but for the word "format".
     */
    private static void defaultsAsReleased(String name, UuidConstraintException e, List<String> differences) {
        String message = switch (e.constraint()) {
            case VARIANTS -> "expected a UUID of a variant the format admits";
            case VERSIONS -> "expected a UUID of a version the format admits";
        };
        if (e.getClass() != UuidConstraintException.class || !message.equals(e.getMessage()) || e.getCause() != null) {
            differences.add(name + " refused with " + e + ", expected the library's own refusal: " + message);
        }
    }

    /**
     * A caller's read refusal that records what it is handed and answers an exception it holds. Its constraint is
     * handed the variant and the four version bits of the UUID the text names, which it checks against the text.
     */
    private static final class Recorded implements ReadRefusal {

        private static final RuntimeException ANSWER = new IllegalStateException("recorded");
        private Object got;

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason, int index) {
            got = new Syntax(reason, index);
            return ANSWER;
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format,
                Constraint constraint, UuidVariant variant, long version) {
            UUID refused = UuidFormat.STANDARD.readUuid(text, from, to);
            got = variant == Uuids.variant(refused) && version == refused.version() ? constraint
                    : "handed " + variant + " and version " + version + " for " + refused;
            return ANSWER;
        }

        void judge(String name, Case c, String text, int offset, boolean octets, Supplier<UUID> read,
                   List<String> differences) {
            got = null;
            UUID uuid = null;
            try {
                uuid = read.get();
            } catch (IllegalStateException e) {
                if (e != ANSWER) {
                    throw e;
                }
            }
            if (got instanceof Syntax syntax) {
                String answered = answered(c, text, offset, octets, syntax);
                if (answered != null) {
                    differences.add(name + " refused " + answered + ", expected " + expected(c));
                }
            } else if (got instanceof Constraint constraint) {
                if (!named(constraint, c)) {
                    differences.add(name + " refused the constraint " + constraint + ", expected " + expected(c));
                }
            } else if (got instanceof String handed) {
                differences.add(name + " " + handed);
            } else if (c.accepted() == null) {
                differences.add(name + " accepted " + uuid + ", expected " + expected(c));
            } else if (!Objects.equals(uuid, uuidOf((Map<?, ?>) c.accepted()))) {
                differences.add(HubSuite.differs(name + " read", expectedUuid(c), String.valueOf(uuid)));
            }
        }
    }

    /**
     * One raising entry point. {@code text} is the text the case reads, whose code-point index the port's is turned
     * into, or null where the read is of octets, whose index the case states as it is.
     */
    private record Read(String name, String text, int offset, boolean octets, Supplier<UUID> call) {

        void judge(Case c, List<String> differences) {
            UUID uuid;
            try {
                uuid = call.get();
            } catch (UuidParserException e) {
                // No default, so this compiles only while the base permits exactly these two kinds; and every
                // refusal of every case through every entry point is caught here as the base.
                switch (e) {
                    case UuidSyntaxException s -> {
                        String answered = answered(c, text, offset, octets, new Syntax(s.reason(), s.index()));
                        if (answered != null) {
                            differences.add(name + " refused " + answered + ", expected " + expected(c));
                        }
                    }
                    case UuidConstraintException k -> {
                        if (!named(k.constraint(), c)) {
                            differences.add(name + " refused the constraint " + k.constraint() + ", expected "
                                    + expected(c));
                        }
                        defaultsAsReleased(name, k, differences);
                    }
                }
                return;
            } catch (RuntimeException e) {
                differences.add(name + " raised " + e + ", expected " + expected(c));
                return;
            }
            if (c.accepted() == null) {
                differences.add(name + " accepted " + uuid + ", expected " + expected(c));
            } else if (!uuid.equals(uuidOf((Map<?, ?>) c.accepted()))) {
                differences.add(HubSuite.differs(name + " read", expectedUuid(c), uuid.toString()));
            }
        }
    }

    /**
     * The refusal worded for a report where it is not the case's, else null. A read of characters is held to the case's
     * code-point index; a read of octets to the octet index of it, which for a case of {@code octets} is the case's.
     */
    private static String answered(Case c, String text, int offset, boolean octets, Syntax refused) {
        HubSuite.Refusal expected = c.refused();
        int at = refused.index() - offset;
        int index = octets ? at : Case.codePoints(text, at);
        Integer wanted = expected == null || expected.index() == null ? null
                : octets && text != null ? Integer.valueOf(Case.utf8(text, expected.index())) : expected.index();
        if (expected != null && refused.reason().name().equals(expected.reason()) && Objects.equals(index, wanted)) {
            return null;
        }
        return refused.reason() + " at " + (octets ? "octet " : "") + index;
    }

    /** Whether the constraint is the case's: a port names it as its option, in the port's own casing. */
    private static boolean named(Constraint constraint, Case c) {
        return c.refused() != null && c.refused().constraint() != null
                && constraint.name().equals(c.refused().constraint().toUpperCase(Locale.ROOT));
    }

    /** Every function over the value read: the variant, version and time, the octets both ways, the text written. */
    private void values(Case c, List<String> differences) {
        Map<?, ?> value = (Map<?, ?>) c.accepted();
        UUID uuid = uuidOf(value);
        accepted.add(uuid);
        if (!Uuids.variant(uuid).name().equals(value.get("variant"))) {
            differences.add(HubSuite.differs("Uuids.variant", value.get("variant"), Uuids.variant(uuid).name()));
        }
        OptionalInt version = Uuids.version(uuid);
        OptionalInt expectedVersion = value.containsKey("version") ? OptionalInt.of(HubSuite.integer(
                value.get("version"))) : OptionalInt.empty();
        if (!version.equals(expectedVersion)) {
            differences.add(HubSuite.differs("Uuids.version", expectedVersion, version));
        }
        OptionalLong field = Uuids.timestampField(uuid);
        OptionalLong expectedField = value.containsKey("timestamp")
                ? OptionalLong.of(Long.parseLong((String) value.get("timestamp"))) : OptionalLong.empty();
        if (!field.equals(expectedField)) {
            differences.add(HubSuite.differs("Uuids.timestampField", expectedField, field));
        }
        OptionalLong millis = Uuids.unixMillis(uuid);
        OptionalLong expectedMillis = value.containsKey("unix_millis")
                ? OptionalLong.of(HubSuite.longValue(value.get("unix_millis"))) : OptionalLong.empty();
        if (!millis.equals(expectedMillis)) {
            differences.add(HubSuite.differs("Uuids.unixMillis", expectedMillis, millis));
        }
        Optional<Instant> instant = Uuids.timestampInstant(uuid);
        Optional<Instant> expectedInstant = value.get("instant") instanceof String nanos
                ? Optional.of(instant(new BigInteger(nanos))) : Optional.empty();
        if (!instant.equals(expectedInstant)) {
            differences.add(HubSuite.differs("Uuids.timestampInstant", expectedInstant, instant));
        }
        byte[] octets = HexFormat.of().parseHex((String) value.get("octets"));
        if (!Arrays.equals(Uuids.toBytes(uuid), octets)) {
            differences.add(HubSuite.differs("Uuids.toBytes", HexFormat.of().formatHex(octets),
                    HexFormat.of().formatHex(Uuids.toBytes(uuid))));
        }
        byte[] into = new byte[20];
        if (Uuids.toBytes(uuid, into, 3) != 19 || !Arrays.equals(Arrays.copyOfRange(into, 3, 19), octets)) {
            differences.add("Uuids.toBytes(uuid, destination, 3) wrote " + HexFormat.of().formatHex(into));
        }
        if (!Uuids.ofBytes(octets).equals(uuid) || !Uuids.ofBytes(into, 3).equals(uuid)) {
            differences.add("Uuids.ofBytes did not read " + HexFormat.of().formatHex(octets) + " as " + uuid);
        }
        if (!uuid.toString().equals(c.written())) {
            differences.add(HubSuite.differs("UUID.toString", c.written(), uuid.toString()));
        }
    }

    private static String expectedUuid(Case c) {
        return uuidOf((Map<?, ?>) c.accepted()).toString();
    }

    /** The UUID of a value's {@code octets}, read here by the JDK so that the module's own conversion is judged. */
    private static UUID uuidOf(Map<?, ?> value) {
        String octets = (String) value.get("octets");
        return new UUID(Long.parseUnsignedLong(octets.substring(0, 16), 16),
                Long.parseUnsignedLong(octets.substring(16), 16));
    }

    /** The instant of a count of nanoseconds since 1970, which for versions 1 and 6 can be more than a long holds. */
    private static Instant instant(BigInteger nanos) {
        BigInteger[] split = nanos.divideAndRemainder(BigInteger.valueOf(1_000_000_000));
        if (split[1].signum() < 0) {
            split[0] = split[0].subtract(BigInteger.ONE);
            split[1] = split[1].add(BigInteger.valueOf(1_000_000_000));
        }
        return Instant.ofEpochSecond(split[0].longValueExact(), split[1].longValueExact());
    }

    private static String expected(Case c) {
        return c.accepted() != null ? "the UUID " + c.written() : HubSuite.expected(c.refused());
    }

    private static void present(String name, Optional<UUID> read, Case c, List<String> differences) {
        if (read.isPresent() != (c.accepted() != null)) {
            differences.add(name + (read.isPresent() ? " accepted" : " refused") + ", expected " + expected(c));
        } else if (read.isPresent() && !read.get().equals(uuidOf((Map<?, ?>) c.accepted()))) {
            differences.add(HubSuite.differs(name + " read", expectedUuid(c), read.get().toString()));
        }
    }

    private static void same(String name, boolean answered, boolean expected, List<String> differences) {
        if (answered != expected) {
            differences.add(name + " answered " + answered);
        }
    }

    /** Whether the text holds a lone surrogate, which no UTF-8 encodes. */
    private static boolean lone(String text) {
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Character.isHighSurrogate(ch) && i + 1 < text.length() && Character.isLowSurrogate(text.charAt(i + 1))) {
                i++;
            } else if (Character.isSurrogate(ch)) {
                return true;
            }
        }
        return false;
    }
}
