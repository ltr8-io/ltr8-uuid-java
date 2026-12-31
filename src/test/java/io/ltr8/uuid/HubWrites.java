package io.ltr8.uuid;

import io.ltr8.uuid.UuidConstraintException.Constraint;
import io.ltr8.uuid.UuidSyntaxException.Reason;
import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Refusal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

/**
 * A write as the suite's runner judges it, by the contract's rule of a write and its kind of a write's refusal: the text
 * it appended, or the kind of its refusal and the reason or constraint it names, and the index of a write of a text.
 * A write is asked through the library's own refusal, which throws its exceptions, and through a caller's,
 * {@link Answering}, which answers what it is handed; each gives the case's one answer.
 *
 * <p>Every comparison of a case is told to its {@link Judgement} by name as it is made, and the per-case wrapper,
 * {@link #judged}, holds the names to the questions the case's shape asks ({@link #required}), so that a runner which
 * leaves a question out fails, and counts each shape over the suite ({@link Tallies}).
 */
final class HubWrites {

    /** What a sink holds before a write, which a refused write leaves as it was. */
    static final String BEFORE = "ab";
    /** Where a write into a {@code byte[]} begins, after octets it must leave alone. */
    static final int AT = 3;

    /** The kinds of a write's refusal: a reason of a read with the syntax refusal, a constraint with its refusal. */
    enum Kind { SYNTAX, CONSTRAINT }

    /**
     * What one write answered: the text it appended, or a refusal of a kind, named, with the index of a write of a text
     * in code points, null where none is compared.
     */
    record Answer(String text, Kind kind, String name, Integer index) {

        static Answer written(String text) {
            return new Answer(Objects.requireNonNull(text, "text"), null, null, null);
        }

        static Answer refused(Kind kind, String name, Integer index) {
            return new Answer(null, Objects.requireNonNull(kind, "kind"), Objects.requireNonNull(name, "name"), index);
        }

        boolean isWritten() {
            return text != null;
        }

        @Override
        public String toString() {
            return text != null ? HubSuite.show(text) : kind.name().toLowerCase(Locale.ROOT) + " " + name
                    + (index == null ? "" : " at " + index);
        }
    }

    /** Thrown by a caller's write refusal of the runner, holding what it was handed as an answer. */
    static final class Answered extends RuntimeException {
        final Answer answer;

        Answered(Answer answer) {
            super(null, null, false, false);
            this.answer = answer;
        }
    }

    private HubWrites() {
    }

    /**
     * The answer the contract asks of a write a case states: its text, or of a refusal a reason with the syntax
     * refusal, at the case's index where {@code indexed}, the write of a text, and a constraint, named in upper case as
     * the port names it, with the constraint refusal. This library has no writer's reason and no limit, which the
     * suite's README is held to ({@code HubVectorsTest.theReadmesWritersReasonsOptionsAndLimitsAreNone}).
     */
    static Answer expected(String written, Refusal refused, boolean indexed) {
        if (written != null) {
            return Answer.written(written);
        }
        if (refused.reason() != null) {
            return Answer.refused(Kind.SYNTAX, refused.reason(), indexed ? refused.index() : null);
        }
        return Answer.refused(Kind.CONSTRAINT, refused.constraint().toUpperCase(Locale.ROOT), null);
    }

    /** The variant of the low half's top four bits, by RFC 9562's Table 1: the runner's own, not the library's. */
    static UuidVariant variantOf(long least) {
        int top = (int) (least >>> 60);
        return top <= 0b0111 ? UuidVariant.NCS_COMPATIBLE : top <= 0b1011 ? UuidVariant.IETF
                : top <= 0b1101 ? UuidVariant.MICROSOFT_COMPATIBLE : UuidVariant.RESERVED_FUTURE;
    }

    /** The four version bits as written, whatever the variant. */
    static long versionBits(long most) {
        return most >>> 12 & 0xF;
    }

    /** One case's judgement: what differed, and each question asked of the port, named as it was compared. */
    static final class Judgement {
        final List<String> differences = new ArrayList<>();
        final Set<String> asked = new LinkedHashSet<>();

        /** Tells that {@code name} was compared, and adds {@code difference} where it is not null. */
        void compared(String name, String difference) {
            asked.add(name);
            if (difference != null) {
                differences.add(difference);
            }
        }
    }

    /**
     * The writes asked of one value, or of one text, in one stage of a case, each judged as it is asked against
     * {@link #expected}, and told to the judgement under {@code stage + ": " + name}.
     */
    static final class Judged {
        final Judgement judgement;
        final String stage;
        final Answer expected;

        Judged(Judgement judgement, String stage, Answer expected) {
            this.judgement = judgement;
            this.stage = stage;
            this.expected = Objects.requireNonNull(expected, "expected");
        }

        /** A write to a sink that holds {@link #BEFORE}. */
        void write(String name, Consumer<StringBuilder> write) {
            text(name, null, write);
        }

        /**
         * A write to a sink that holds {@link #BEFORE}, whose refusal's index, into {@code text}, is the case's index
         * in code points; null where the write is of a value and names no index.
         */
        void text(String name, String text, Consumer<StringBuilder> write) {
            StringBuilder sink = new StringBuilder(BEFORE);
            Answer answer = answer(() -> write.accept(sink));
            String appended = null;
            if (answer == null) {
                answer = sink.toString().startsWith(BEFORE) ? Answer.written(sink.substring(BEFORE.length()))
                        : Answer.written("the sink's own text changed: " + sink);
            } else {
                if (!sink.toString().equals(BEFORE)) {
                    appended = stage + ": " + name + " refused, " + answer + ", and appended "
                            + HubSuite.show(sink.substring(Math.min(BEFORE.length(), sink.length())));
                }
                if (text != null && answer.index() != null) {
                    answer = inCodePoints(answer, text);
                }
            }
            judge(name, answer, appended);
        }

        /** A write into a {@code byte[]} at {@link #AT}, answering the index after it. */
        void octets(String name, ToIntFunction<byte[]> write) {
            byte[] destination = new byte[AT + 40];
            Arrays.fill(destination, (byte) '#');
            int[] end = {-1};
            Answer answer = answer(() -> end[0] = write.applyAsInt(destination));
            String outside = null;
            if (answer == null) {
                answer = end[0] < AT || end[0] > destination.length ? Answer.written("the end answered, " + end[0])
                        : Answer.written(new String(destination, AT, end[0] - AT, StandardCharsets.US_ASCII));
                for (int i = 0; i < destination.length; i++) {
                    if ((i < AT || i >= end[0]) && destination[i] != '#') {
                        outside = stage + ": " + name + " wrote outside the text it answered, at " + i;
                        break;
                    }
                }
            } else {
                for (byte b : destination) {
                    if (b != '#') {
                        outside = stage + ": " + name + " refused, " + answer + ", and wrote into the destination";
                        break;
                    }
                }
            }
            judge(name, answer, outside);
        }

        /** The check of a write, true exactly where the write succeeds. */
        void check(String name, boolean writable) {
            judgement.compared(stage + ": " + name, writable == expected.isWritten() ? null
                    : HubSuite.differs(stage + ": " + name, expected.isWritten(), writable));
        }

        private void judge(String name, Answer answer, String besides) {
            String named = stage + ": " + name;
            String difference;
            if (expected.isWritten()) {
                difference = !answer.isWritten() ? named + " refused, " + answer + ", expected " + expected
                        : answer.text().equals(expected.text()) ? null
                        : HubSuite.differs(named, expected.text(), answer.text());
            } else if (answer.isWritten()) {
                difference = named + " wrote " + answer + ", expected " + expected;
            } else {
                difference = answer.kind() != expected.kind() || !answer.name().equals(expected.name())
                        || expected.index() != null && !expected.index().equals(answer.index())
                        ? named + " refused, " + answer + ", expected " + expected : null;
            }
            judgement.compared(named, difference);
            if (besides != null) {
                judgement.differences.add(besides);
            }
        }
    }

    /** The answer with its UTF-16 index into {@code text} as code points, or named for an index no text holds. */
    private static Answer inCodePoints(Answer answer, String text) {
        try {
            return Answer.refused(answer.kind(), answer.name(), Case.codePoints(text, answer.index()));
        } catch (IllegalArgumentException e) {
            return Answer.refused(answer.kind(), answer.name() + " at no index of the text, " + answer.index(), null);
        }
    }

    /**
     * What {@code write} was refused for, by the library's exception or by a caller's refusal of {@link Answering},
     * or null where it wrote. Anything else it throws is the case's failure, and is thrown. The library's constraint
     * refusal is named for what it differs in where it is not as the release made it: of its class alone, with no
     * cause, and its message.
     */
    static Answer answer(Runnable write) {
        try {
            write.run();
            return null;
        } catch (Answered e) {
            return e.answer;
        } catch (UuidParserException e) {
            return switch (e) {
                case UuidSyntaxException s -> Answer.refused(Kind.SYNTAX, s.reason().name(), s.index());
                case UuidConstraintException k -> Answer.refused(Kind.CONSTRAINT, k.constraint().name()
                        + asReleased(k), null);
            };
        }
    }

    /** Empty where the library's own constraint refusal is as released, and otherwise what it differs in. */
    static String asReleased(UuidConstraintException e) {
        String message = switch (e.constraint()) {
            case VARIANTS -> "expected a UUID of a variant the format admits";
            case VERSIONS -> "expected a UUID of a version the format admits";
        };
        return e.getClass() == UuidConstraintException.class && message.equals(e.getMessage()) && e.getCause() == null
                ? "" : " (not the library's own refusal as released: " + e + ", cause " + e.getCause() + ")";
    }

    /**
     * A caller's write refusal, which answers, as an {@link Answered}, the kind it is and what it is handed. Its
     * constraint is held to what it is handed besides: the text, {@code text}, and the variant by Table 1 and the four
     * version bits of {@code uuid}, the value the write was given. Where they differ, the answer is named for it, and
     * fails the write.
     */
    static final class Answering implements UuidFormat.WriteRefusal {
        private final String text;
        private final UUID uuid;
        private final UuidFormat.Form form;

        /** Of the text a refusal is to be handed, the value it names, and the form of the format that writes it. */
        Answering(String text, UUID uuid, UuidFormat.Form form) {
            this.text = text;
            this.uuid = uuid;
            this.form = form;
        }

        @Override
        public RuntimeException syntax(CharSequence text, UuidFormat format, Reason reason, int index) {
            return new Answered(Answer.refused(Kind.SYNTAX, reason.name() + ofForm(format), index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, UuidFormat format, Constraint constraint,
                UuidVariant variant, long version) {
            return new Answered(Answer.refused(Kind.CONSTRAINT, constraint.name() + handed(text, variant, version)
                    + ofForm(format), null));
        }

        /** Empty where the refusal is handed a format of the form, else what it was. */
        private String ofForm(UuidFormat format) {
            return format.form() == form ? "" : " (handed a format of the form " + format.form() + ", expected "
                    + form + ")";
        }

        /** Empty where the refusal is handed the text and the value's variant and version bits, else what it was. */
        String handed(CharSequence handed, UuidVariant variant, long version) {
            UuidVariant expectedVariant = uuid == null ? null : variantOf(uuid.getLeastSignificantBits());
            long expectedVersion = uuid == null ? -1 : versionBits(uuid.getMostSignificantBits());
            return text != null && text.contentEquals(handed) && variant == expectedVariant
                    && version == expectedVersion ? "" : " (handed " + HubSuite.show(handed.toString()) + ", "
                    + variant + " and the bits " + version + ", expected " + HubSuite.show(String.valueOf(text))
                    + ", " + expectedVariant + " and " + expectedVersion + ")";
        }
    }

    /**
     * {@code write}, through a format given a caller's refusal: the library's own refusal thrown from it is named for
     * that, so that a format the runner built without the caller's refusal fails where it refuses.
     */
    static void byCaller(Runnable write) {
        try {
            write.run();
        } catch (UuidParserException e) {
            throw new Answered(Answer.refused(Kind.CONSTRAINT, "the library's own refusal, "
                    + e.getClass().getSimpleName() + ", from a format given a caller's", null));
        }
    }

    // The per-case wrapper.

    /** The shapes of a case, by which the wrapper requires its questions, each counted over the suite. */
    enum Shape { OPTIONS, VALUE, ACCEPTED, CONSTRAINT, REASON }

    /** What the wrapper counts over a run of the suite: the cases judged, and the cases of each shape. */
    static final class Tallies {
        int judged;
        final Map<Shape, Integer> shapes = new TreeMap<>();
    }

    /** The shape of a case, as the contract's Judging a case tells its answers apart. */
    static Shape shape(Case c) {
        Refusal refused = c.refused();
        if (refused != null && refused.options()) {
            return Shape.OPTIONS;
        }
        if (c.value() != null) {
            return Shape.VALUE;
        }
        if (c.accepted() != null) {
            return Shape.ACCEPTED;
        }
        return refused.constraint() != null ? Shape.CONSTRAINT : Shape.REASON;
    }

    /** The writes of a format of each refusal, the library's and a caller's, and the checks of a value's write. */
    static final List<String> WRITES = List.of("write(StringBuilder, UUID)", "write(StringBuilder, long, long)",
            "write(byte[], int, UUID)", "write(byte[], int, long, long)", "caller's refusal write(StringBuilder, UUID)",
            "caller's refusal write(StringBuilder, long, long)", "caller's refusal write(byte[], int, UUID)",
            "caller's refusal write(byte[], int, long, long)", "isWritable(UUID)", "isWritable(long, long)");

    /**
     * The plain writes asked of a case of no options, of {@code UUID.toString} and of the constant of the case's form,
     * named with the constant's name in place of {@code STANDARD}.
     */
    static final List<String> PLAIN = List.of("UUID.toString", "STANDARD.write(StringBuilder, UUID)",
            "STANDARD.write(StringBuilder, long, long)", "STANDARD.write(byte[], int, UUID)",
            "STANDARD.write(byte[], int, long, long)", "STANDARD.isWritable(UUID)", "STANDARD.isWritable(long, long)");

    /** The name of the constant of {@code form}: the format of it and no other option. */
    static String constantName(UuidFormat.Form form) {
        return form == UuidFormat.Form.HYPHENATED ? "STANDARD" : form.name();
    }

    /** {@link #PLAIN}, of the constant of the case's form. */
    private static List<String> plain(Case c) {
        String name = constantName(HubVectorsTest.form(c));
        return PLAIN.stream().map(n -> n.replace("STANDARD", name)).toList();
    }

    /** The write of a text, through each refusal, and its check. */
    static final List<String> TEXT = List.of("write(StringBuilder, String)",
            "caller's refusal write(StringBuilder, String)", "isWritable(CharSequence)");

    /** The raising reads of a text, each asked through the library's refusal and a caller's. */
    static final List<String> RAISING_TEXT_READS = List.of("readUuid(String)", "readUuid(CharBuffer)",
            "readUuid(String, from, to)", "readValue(String)", "readValue(StringBuilder, from, to)",
            "readString(String)", "readString(String, from, to)");

    /** The reads of a text, each a comparison of the verdict and the answer. */
    static final List<String> TEXT_READS = reads(RAISING_TEXT_READS, "isValid(String)", "isValid(String, from, to)",
            "tryReadUuid(String)", "tryReadUuid(String, from, to)", "tryReadValue(String)",
            "tryReadValue(String, from, to)", "tryReadString(String)", "tryReadString(String, from, to)");

    /** The raising reads of octets, each asked through the library's refusal and a caller's. */
    static final List<String> RAISING_OCTET_READS = List.of("readUuid(byte[], 0, length)",
            "readUuid(byte[], from, to)", "readValue(byte[], from, to)", "readString(byte[], from, to)");

    /** The reads of octets, each a comparison of the verdict and the answer, of the octets a case states or UTF-8's. */
    static final List<String> OCTET_READS = reads(RAISING_OCTET_READS, "isValid(byte[], from, to)",
            "tryReadUuid(byte[], from, to)", "tryReadValue(byte[], from, to)", "tryReadString(byte[], from, to)");

    /** Each raising read, then each through a caller's refusal, then the quiet reads. */
    private static List<String> reads(List<String> raising, String... quiet) {
        List<String> names = new ArrayList<>(raising);
        raising.forEach(n -> names.add("readRefusal " + n));
        names.addAll(List.of(quiet));
        return List.copyOf(names);
    }

    /** The builds of a case's format, through each overload of the builder. */
    static final List<String> BUILDS = List.of("build", "build, the other overloads");

    /** The options each format built answers. */
    static final List<String> ACCESSORS = List.of("variants()", "versions()", "form()",
            "the other overloads, variants()", "the other overloads, versions()", "the other overloads, form()");

    /** The functions of {@link Uuids} over a value read, each compared with a member of {@code accepted}. */
    static final List<String> VALUES = List.of("Uuids.variant", "Uuids.version", "Uuids.timestampField",
            "Uuids.unixMillis", "Uuids.timestampInstant", "Uuids.toBytes", "Uuids.toBytes(uuid, destination, 3)",
            "Uuids.ofBytes");

    /**
     * Every question the contract asks of a case of this shape, named as the runner tells it to the judgement: the
     * build, the reads of its text and of its octets, the functions over the value read, the writes of the value read
     * or stated or read again, with the plain ones where it holds no options, the read back of an accepted case's
     * {@code written} by each format that writes it, and the write of its text.
     */
    static List<String> required(Case c) {
        Shape shape = shape(c);
        List<String> names = new ArrayList<>();
        BUILDS.forEach(n -> names.add("options: " + n));
        if (shape == Shape.OPTIONS) {
            return names;
        }
        ACCESSORS.forEach(n -> names.add("options: " + n));
        if (shape == Shape.VALUE) {
            WRITES.forEach(n -> names.add("value: " + n));
            if (c.options() == null) {
                plain(c).forEach(n -> names.add("plain: " + n));
            }
            return names;
        }
        if (c.input() != null) {
            TEXT_READS.forEach(n -> names.add("read: " + n));
            if (!lone(c.input())) {
                OCTET_READS.forEach(n -> names.add("read UTF-8: " + n));
            }
            TEXT.forEach(n -> names.add("text: " + n));
        } else {
            OCTET_READS.forEach(n -> names.add("read octets: " + n));
        }
        if (shape == Shape.ACCEPTED) {
            VALUES.forEach(n -> names.add("value read: " + n));
            WRITES.forEach(n -> names.add("written: " + n));
            names.add("written: read back");
            if (c.options() == null) {
                plain(c).forEach(n -> names.add("plain: " + n));
                names.add("plain: read back");
            }
        } else if (shape == Shape.CONSTRAINT) {
            names.add("again: read with no option");
            WRITES.forEach(n -> names.add("again: " + n));
        }
        return names;
    }

    /**
     * A case's judgement, with the reader's own faults added: each question the case's shape asks that the runner did
     * not compare. It counts the case, and its shape, in {@code tallies}.
     */
    static List<String> judged(Tallies tallies, Case c, Consumer<Judgement> judge) {
        tallies.judged++;
        tallies.shapes.merge(shape(c), 1, Integer::sum);
        Judgement judgement = new Judgement();
        judge.accept(judgement);
        List<String> differences = new ArrayList<>(judgement.differences);
        for (String name : required(c)) {
            if (!judgement.asked.contains(name)) {
                differences.add("fault of the reader: it asked no " + name);
            }
        }
        return differences;
    }

    /** Whether the text holds a lone surrogate, which no UTF-8 encodes. */
    static boolean lone(String text) {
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
