package io.ltr8.uuid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import io.ltr8.uuid.HubWrites.Answer;
import io.ltr8.uuid.HubWrites.Answering;
import io.ltr8.uuid.HubWrites.Judged;
import io.ltr8.uuid.HubWrites.Judgement;
import io.ltr8.uuid.HubWrites.Shape;
import io.ltr8.uuid.HubWrites.Tallies;
import io.ltr8.uuid.UuidConstraintException.Constraint;
import io.ltr8.uuid.UuidFormat.Form;
import io.ltr8.uuid.UuidFormat.ReadRefusal;
import io.ltr8.uuid.UuidSyntaxException.Reason;
import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Counts;
import io.ltr8.vectors.HubSuite.Format;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * The hub's conformance suite, at the commit {@code SUITE_PIN} names, at version 3 of the case format. Every case is
 * judged through each entry point of {@link UuidFormat} made with the form of its format ({@link #form}) and its
 * options, through each overload of its builder, and with the form and options it answers: text whole and over a
 * range, as a {@code String} and as a {@code CharBuffer}, its UTF-8 octets over a range of a {@code byte[]}, each
 * raising read through the library's refusal and a caller's, a text read held to the text as given, and every function
 * of {@link Uuids} over the value read. Every write of that format, of a {@code UUID}, of its halves, into a
 * {@code StringBuilder} and into a {@code byte[]}, and the check of each, through the library's refusal and a caller's,
 * writes an accepted case's value read, a {@code value}, and the value a text refused for an option reads again with
 * none, and gives the case's one answer: the text, or the refusal of the case's constraint with nothing appended or
 * written ({@link HubWrites}). The plain writes, {@code UUID.toString} and those of the constant of the case's form
 * ({@link #constant}), are asked of a case of no options alone. An accepted case's {@code written} is read back by the
 * format of its options, and by that constant where it has none, as the value read. Each text is written through the
 * write of a text, which appends it as given or refuses as its read does.
 */
class HubVectorsTest {

    /** The suite's formats, each a form of the one format type, with the same options and reasons. */
    private static final Map<String, Format> FORMATS = Map.of("uuid", format(), "uuid-compact", format(),
            "uuid-braced", format());

    private static Format format() {
        return new Format(Set.of("variants", "versions"), Map.of("LENGTH", true, "SEPARATOR", true, "DIGIT", true),
                Set.of("variants", "versions")).writer(Set.of(), Set.of());
    }

    /** The form of the case's format: {@code uuid}'s is the default, and each other names its own. */
    static Form form(Case c) {
        return switch (c.format()) {
            case "uuid" -> Form.HYPHENATED;
            case "uuid-compact" -> Form.COMPACT;
            case "uuid-braced" -> Form.BRACED;
            default -> throw new IllegalArgumentException("no form of the format " + c.format());
        };
    }

    /** The constant of the form, the format of it and no other option. */
    static UuidFormat constant(Form form) {
        return switch (form) {
            case HYPHENATED -> UuidFormat.STANDARD;
            case COMPACT -> UuidFormat.COMPACT;
            case BRACED -> UuidFormat.BRACED;
        };
    }

    // Text about a range, so that a refusal's index is seen to count from the start of the caller's buffer.
    private static final String BEFORE = "xyz";
    private static final String AFTER = "0-0";

    /** A syntax refusal as a caller's function receives it, so that the functions are judged as the exception is. */
    record Syntax(Reason reason, int index) {
    }

    /** What the suite at {@code SUITE_PIN} comes to: the cases asked, and none skipped. It changes with the pin. */
    static final Counts COUNTS = new Counts(5061, Map.of());

    /**
     * The cases of each shape in the suite at {@code SUITE_PIN}, which the per-case wrapper counts as it judges them:
     * a run that lost a shape on its way to the judge, or judged a case as another shape, fails. It changes with the
     * pin, as {@link #COUNTS} does.
     */
    static final Map<Shape, Integer> SHAPES = Map.of(Shape.OPTIONS, 12, Shape.VALUE, 552, Shape.ACCEPTED, 1514,
            Shape.CONSTRAINT, 210, Shape.REASON, 2773);

    @TestFactory
    List<DynamicTest> everyCaseOfTheHubsSuiteHolds() {
        return suite(HubSuite.casesDirectory("ltr8-uuid"), COUNTS, SHAPES);
    }

    /**
     * The tests of the suite in {@code cases}: a test a file, the totals, the wrapper's tallies held to
     * {@code counts} and {@code shapes}, and the order of the UUIDs accepted. The reader's own tests give it a planted
     * suite.
     */
    static List<DynamicTest> suite(Path cases, Counts counts, Map<Shape, Integer> shapes) {
        Tallies tallies = new Tallies();
        List<UUID> accepted = Collections.synchronizedList(new ArrayList<>());
        List<DynamicTest> tests = new ArrayList<>(HubSuite.tests(cases, "ltr8-uuid", FORMATS, c -> List.of(),
                Set.of(), counts, c -> HubWrites.judged(tallies, c, j -> judge(c, j, accepted))));
        tests.add(dynamicTest("the cases the wrapper judged, and their shapes", () -> {
            assertEquals(counts.run(), tallies.judged,
                    "fault of the reader: the cases judged through the wrapper, against the cases run");
            assertEquals(new TreeMap<>(shapes), tallies.shapes,
                    "fault of the reader: the cases of each shape, against the suite's at the pin");
        }));
        tests.add(dynamicTest("the order of the UUIDs the suite accepts", () -> {
            assertEquals(shapes.getOrDefault(Shape.ACCEPTED, 0), accepted.size(),
                    "fault of the reader: the UUIDs ordered, against the cases accepted");
            List<String> differences = order(accepted, Uuids.OCTET_ORDER);
            if (!differences.isEmpty()) {
                fail(String.join("\n", differences));
            }
        }));
        return tests;
    }

    /**
     * The README's own sections say that this library has no limit, no writer's reason and no writer's option, which
     * the runner's expected answers and {@link #FORMATS} assume.
     */
    @Test
    void theReadmesWritersReasonsOptionsAndLimitsAreNone() throws IOException {
        String readme = Files.readString(HubSuite.casesDirectory("ltr8-uuid").resolve("README.md"),
                StandardCharsets.UTF_8);
        assertTrue(paragraphs(readme, "The limits").contains("No refusal of this library is a limit."));
        assertTrue(paragraphs(readme, "The writer's reasons")
                .contains("No format of this library has a writer's reason."));
        assertTrue(paragraphs(readme, "The writer's options").contains("No option of this library is a writer's."));
    }

    /** The paragraphs of the README's section under {@code heading}, each as one line. */
    private static List<String> paragraphs(String readme, String heading) {
        int from = readme.indexOf("\n## " + heading + "\n");
        assertTrue(from >= 0, "the suite's README has no section " + heading);
        int to = readme.indexOf("\n## ", from + 1);
        String section = readme.substring(from + heading.length() + 5, to < 0 ? readme.length() : to).strip();
        return Arrays.stream(section.split("\n\n")).map(p -> p.strip().replace('\n', ' ')).toList();
    }

    /**
     * The README's order: by the 16 octets as unsigned numbers, which is the order of the lower-case text. Each
     * difference of {@code order} from it, empty where they agree.
     */
    static List<String> order(List<UUID> uuids, Comparator<UUID> order) {
        List<String> differences = new ArrayList<>();
        List<UUID> byOrder = new ArrayList<>(uuids);
        byOrder.sort(order);
        List<UUID> byText = new ArrayList<>(uuids);
        byText.sort(Comparator.comparing(HubVectorsTest::spelled));
        if (!byOrder.equals(byText)) {
            differences.add("the order does not order " + uuids.size() + " UUIDs as their lower-case text");
        }
        for (int i = 1; i < byOrder.size(); i++) {
            UUID a = byOrder.get(i - 1);
            UUID b = byOrder.get(i);
            int expected = new BigInteger(1, octets(a)).compareTo(new BigInteger(1, octets(b)));
            if (Integer.signum(order.compare(a, b)) != expected) {
                differences.add("the order orders " + a + " and " + b + " otherwise than their octets");
            }
        }
        return differences;
    }

    private static UuidFormat.Builder builder(Case c) {
        return builder(c, false);
    }

    /**
     * A builder given the case's form and options: the variants as a collection and the versions as an array, or, where
     * {@code other}, each through its other overload. The form of {@code uuid} is left unset, as its format has no form
     * given, and given where {@code other}, so that both make the default.
     */
    private static UuidFormat.Builder builder(Case c, boolean other) {
        UuidFormat.Builder builder = UuidFormat.builder();
        Form form = form(c);
        if (form != Form.HYPHENATED || other) {
            builder.form(form);
        }
        if (c.option("variants") instanceof List<?> names) {
            List<UuidVariant> variants = names.stream().map(n -> UuidVariant.valueOf((String) n)).toList();
            if (other) {
                builder.variants(variants.toArray(UuidVariant[]::new));
            } else {
                builder.variants(variants);
            }
        }
        if (c.option("versions") instanceof List<?> numbers) {
            long[] versions = numbers.stream().mapToLong(HubSuite::longValue).toArray();
            if (other) {
                builder.versions(Arrays.stream(versions).boxed().toList());
            } else {
                builder.versions(versions);
            }
        }
        return builder;
    }

    /**
     * The case through a format of its options: built and refused as the case says; a {@code value} written; a text
     * read by every read, its value read given to every function over it and written, {@code written} read back, and
     * the text written as given; and a text refused for an option read again with none, and that value written under
     * the options.
     */
    static void judge(Case c, Judgement j, List<UUID> accepted) {
        UuidFormat format = built(c, j);
        if (format == null) {
            return;
        }
        if (c.value() != null) {
            UUID uuid = uuidOf((Map<?, ?>) c.value());
            Answer expected = HubWrites.expected(c.written(), c.refused(), false);
            writes(j, "value", c, uuid, expected);
            if (c.options() == null) {
                plain(j, form(c), uuid, expected);
            }
            return;
        }
        Recorded recorded = new Recorded();
        // Built through the builder's other overloads, so that the format each builds is read, not only asked.
        UuidFormat answering = builder(c, true).readRefusal(recorded).build();
        if (c.input() != null) {
            textReads(c, j, format, answering, recorded);
            if (!HubWrites.lone(c.input())) {
                octetReads("read UTF-8", c.input().getBytes(StandardCharsets.UTF_8), c.input(), format, answering,
                        recorded, c, j);
            }
            text(c, j);
        } else {
            octetReads("read octets", c.octets(), null, format, answering, recorded, c, j);
        }
        if (c.accepted() != null) {
            UUID uuid = uuidOf((Map<?, ?>) c.accepted());
            values(j, (Map<?, ?>) c.accepted(), uuid);
            accepted.add(uuid);
            writes(j, "written", c, uuid, Answer.written(c.written()));
            readBack(j, "written: read back", builder(c).build(), c.written(), uuid);
            if (c.options() == null) {
                plain(j, form(c), uuid, Answer.written(c.written()));
                readBack(j, "plain: read back", constant(form(c)), c.written(), uuid);
            }
        } else if (c.refused().constraint() != null) {
            again(c, j);
        }
    }

    /**
     * The format of the case's options, or null where it is refused: built through each overload of the builder, each
     * build compared with the case's verdict, and the options each format answers with the case's.
     */
    private static UuidFormat built(Case c, Judgement j) {
        boolean refuses = c.refused() != null && c.refused().options();
        UuidFormat format = build(j, "options: build", builder(c), refuses);
        UuidFormat other = build(j, "options: build, the other overloads", builder(c, true), refuses);
        if (refuses || format == null) {
            return null;
        }
        accessors(j, "options: ", c, format);
        if (other != null) {
            accessors(j, "options: the other overloads, ", c, other);
        }
        return format;
    }

    /** The format {@code builder} builds, or null where it refuses; its build and its validate compared, as name. */
    private static UuidFormat build(Judgement j, String name, UuidFormat.Builder builder, boolean refuses) {
        List<String> violations = new ArrayList<>();
        builder.validate((option, violation, other, value) -> violations.add(option + " " + violation));
        UuidFormat format = null;
        String refusal = null;
        try {
            format = builder.build();
        } catch (IllegalArgumentException e) {
            refusal = e.getMessage();
        }
        j.compared(name, building(name, refuses, format, refusal, violations));
        return format;
    }

    /**
     * The difference of a build from the case's verdict on its options, else null: a format built, or refused with
     * {@code refusal}, and what validate reported, which is nothing exactly where the build succeeds.
     */
    static String building(String name, boolean refuses, UuidFormat format, String refusal, List<String> violations) {
        if (refuses) {
            return format != null ? name + ": the format was built, and the case refuses its options"
                    : violations.isEmpty() ? name + ": the build refused, and validate reported nothing" : null;
        }
        return format == null ? name + ": building the format was refused: " + refusal : violations.isEmpty() ? null
                : name + ": validate reported " + violations + " for options a format was built with";
    }

    /** The options a format answers, each held to the case's as given to the builder, or empty where it gives none. */
    static void accessors(Judgement j, String name, Case c, UuidFormat format) {
        Optional<List<UuidVariant>> variants = c.option("variants") instanceof List<?> names
                ? Optional.of(names.stream().map(n -> UuidVariant.valueOf((String) n)).toList()) : Optional.empty();
        Optional<List<Long>> versions = c.option("versions") instanceof List<?> numbers
                ? Optional.of(numbers.stream().map(n -> HubSuite.longValue(n)).toList()) : Optional.empty();
        j.compared(name + "variants()", variants.equals(format.variants()) ? null
                : HubSuite.differs(name + "variants()", variants, format.variants()));
        j.compared(name + "versions()", versions.equals(format.versions()) ? null
                : HubSuite.differs(name + "versions()", versions, format.versions()));
        j.compared(name + "form()", form(c) == format.form() ? null
                : HubSuite.differs(name + "form()", form(c), format.form()));
    }

    /**
     * Every write of the format of the case's options, of {@code uuid}, of its halves, into a {@code StringBuilder} and
     * into a {@code byte[]}, through the library's refusal and a caller's, and the check of each: each gives
     * {@code expected}.
     */
    static void writes(Judgement j, String stage, Case c, UUID uuid, Answer expected) {
        long most = uuid.getMostSignificantBits();
        long least = uuid.getLeastSignificantBits();
        UuidFormat thrown = builder(c).build();
        UuidFormat answering = builder(c).writeRefusal(new Answering(spelled(uuid, form(c)), uuid, form(c))).build();
        Judged w = new Judged(j, stage, expected);
        w.write("write(StringBuilder, UUID)", sink -> thrown.write(sink, uuid));
        w.write("write(StringBuilder, long, long)", sink -> thrown.write(sink, most, least));
        w.octets("write(byte[], int, UUID)", d -> thrown.write(d, HubWrites.AT, uuid));
        w.octets("write(byte[], int, long, long)", d -> thrown.write(d, HubWrites.AT, most, least));
        String by = "caller's refusal ";
        w.write(by + "write(StringBuilder, UUID)", sink -> HubWrites.byCaller(() -> answering.write(sink, uuid)));
        w.write(by + "write(StringBuilder, long, long)",
                sink -> HubWrites.byCaller(() -> answering.write(sink, most, least)));
        int[] end = new int[1];
        w.octets(by + "write(byte[], int, UUID)", d -> {
            HubWrites.byCaller(() -> end[0] = answering.write(d, HubWrites.AT, uuid));
            return end[0];
        });
        w.octets(by + "write(byte[], int, long, long)", d -> {
            HubWrites.byCaller(() -> end[0] = answering.write(d, HubWrites.AT, most, least));
            return end[0];
        });
        w.check("isWritable(UUID)", thrown.isWritable(uuid));
        w.check("isWritable(long, long)", thrown.isWritable(most, least));
    }

    /**
     * The plain writes of {@code uuid}, for a case of none: the writes of the form's constant, and {@code UUID.toString},
     * which writes the case's text under {@code uuid} and the JDK's own under every other form, the value being the
     * same whatever its form.
     */
    static void plain(Judgement j, Form form, UUID uuid, Answer expected) {
        long most = uuid.getMostSignificantBits();
        long least = uuid.getLeastSignificantBits();
        UuidFormat f = constant(form);
        String named = HubWrites.constantName(form);
        Judged p = new Judged(j, "plain", expected);
        if (form == Form.HYPHENATED) {
            p.write("UUID.toString", sink -> sink.append(uuid.toString()));
        } else {
            new Judged(j, "plain", Answer.written(spelled(uuid))).write("UUID.toString",
                    sink -> sink.append(uuid.toString()));
        }
        p.write(named + ".write(StringBuilder, UUID)", sink -> f.write(sink, uuid));
        p.write(named + ".write(StringBuilder, long, long)", sink -> f.write(sink, most, least));
        p.octets(named + ".write(byte[], int, UUID)", d -> f.write(d, HubWrites.AT, uuid));
        p.octets(named + ".write(byte[], int, long, long)", d -> f.write(d, HubWrites.AT, most, least));
        p.check(named + ".isWritable(UUID)", f.isWritable(uuid));
        p.check(named + ".isWritable(long, long)", f.isWritable(most, least));
    }

    /**
     * The read back of {@code written} by a format that writes it: the value read is {@code uuid}, the case's read. The
     * text written is not always a text the case reads, as the lower case of a text in upper case.
     */
    static void readBack(Judgement j, String name, UuidFormat format, String written, UUID uuid) {
        String difference;
        try {
            UUID back = format.readUuid(written);
            difference = back.equals(uuid) ? null : HubSuite.differs(name, spelled(uuid), spelled(back));
        } catch (RuntimeException e) {
            difference = name + " raised " + e + ", expected the UUID " + spelled(uuid);
        }
        j.compared(name, difference);
    }

    /**
     * The write of the case's text, through the library's refusal and a caller's, and its check: an accepted text is
     * appended as given; a refused one is refused as its read refuses it, of the reason at the index, or of the
     * constraint, with nothing appended.
     */
    static void text(Case c, Judgement j) {
        String input = c.input();
        UUID named = constant(form(c)).tryReadUuid(input).orElse(null);
        Answer expected = HubWrites.expected(c.accepted() != null ? input : null, c.refused(), true);
        UuidFormat thrown = builder(c).build();
        UuidFormat answering = builder(c).writeRefusal(new Answering(input, named, form(c))).build();
        Judged t = new Judged(j, "text", expected);
        t.text("write(StringBuilder, String)", input, sink -> thrown.write(sink, input));
        t.text("caller's refusal write(StringBuilder, String)", input,
                sink -> HubWrites.byCaller(() -> answering.write(sink, input)));
        t.check("isWritable(CharSequence)", thrown.isWritable(input));
    }

    /**
     * A text refused for an option: both options are constraints on the value, so it is read again with none, and its
     * value written through every write of the format of all the case's options, each refused for the case's
     * constraint.
     */
    static void again(Case c, Judgement j) {
        UUID again = null;
        String difference = null;
        try {
            UuidFormat none = UuidFormat.builder().form(form(c)).build();
            again = c.input() != null ? none.readUuid(c.input()) : none.readUuid(c.octets(), 0, c.octets().length);
        } catch (UuidParserException e) {
            difference = "again: the text refused for " + c.refused().constraint() + " is refused with no option: " + e;
        }
        j.compared("again: read with no option", difference);
        if (again != null) {
            writes(j, "again", c, again, HubWrites.expected(null, c.refused(), false));
        }
    }

    /**
     * A raising read of a format, over a range that starts at {@code offset}: it answers a UUID, or, where
     * {@code string}, the text read, which is held to the text as given.
     */
    record Raising(String name, int offset, boolean string, Function<UuidFormat, Object> call) {
    }

    /**
     * The text through every read of the format, whole and over a range: each raising read through the library's
     * refusal and a caller's, and each quiet read.
     */
    private static void textReads(Case c, Judgement j, UuidFormat format, UuidFormat answering, Recorded recorded) {
        String text = c.input();
        String buffer = BEFORE + text + AFTER;
        int from = BEFORE.length();
        int to = from + text.length();
        boolean accepts = c.accepted() != null;
        String stage = "read";
        raise(stage, List.of(new Raising("readUuid(String)", 0, false, f -> f.readUuid(text)),
                new Raising("readUuid(CharBuffer)", 0, false, f -> f.readUuid(CharBuffer.wrap(text))),
                new Raising("readUuid(String, from, to)", from, false, f -> f.readUuid(buffer, from, to)),
                new Raising("readValue(String)", 0, false, f -> f.readValue(text, UUID::new)),
                new Raising("readValue(StringBuilder, from, to)", from, false,
                        f -> f.readValue(new StringBuilder(buffer), from, to, UUID::new)),
                new Raising("readString(String)", 0, true, f -> f.readString(text)),
                new Raising("readString(String, from, to)", from, true, f -> f.readString(buffer, from, to))),
                text, text, false, format, answering, recorded, c, j);
        same(stage, "isValid(String)", format.isValid(text), accepts, j);
        same(stage, "isValid(String, from, to)", format.isValid(buffer, from, to), accepts, j);
        present(stage, "tryReadUuid(String)", format.tryReadUuid(text), null, c, j);
        present(stage, "tryReadUuid(String, from, to)", format.tryReadUuid(buffer, from, to), null, c, j);
        present(stage, "tryReadValue(String)", format.tryReadValue(text, UUID::new), null, c, j);
        present(stage, "tryReadValue(String, from, to)", format.tryReadValue(buffer, from, to, UUID::new), null, c, j);
        present(stage, "tryReadString(String)", format.tryReadString(text), text, c, j);
        present(stage, "tryReadString(String, from, to)", format.tryReadString(buffer, from, to), text, c, j);
    }

    /**
     * The octets through every read of the format of octets, whole and over a range of a larger array. {@code text}
     * is the text they encode, null where the case states octets; a text read is held to the octets as given.
     */
    private static void octetReads(String stage, byte[] octets, String text, UuidFormat format, UuidFormat answering,
                                   Recorded recorded, Case c, Judgement j) {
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
        // An accepted text is ASCII, so the octets as given are this text wherever a read is accepted.
        String given = text != null ? text : new String(octets, StandardCharsets.ISO_8859_1);
        raise(stage, List.of(
                new Raising("readUuid(byte[], 0, length)", 0, false, f -> f.readUuid(octets, 0, octets.length)),
                new Raising("readUuid(byte[], from, to)", from, false, f -> f.readUuid(buffer, from, to)),
                new Raising("readValue(byte[], from, to)", from, false, f -> f.readValue(buffer, from, to, UUID::new)),
                new Raising("readString(byte[], from, to)", from, true, f -> f.readString(buffer, from, to))),
                text, given, true, format, answering, recorded, c, j);
        same(stage, "isValid(byte[], from, to)", format.isValid(buffer, from, to), accepts, j);
        present(stage, "tryReadUuid(byte[], from, to)", format.tryReadUuid(buffer, from, to), null, c, j);
        present(stage, "tryReadValue(byte[], from, to)", format.tryReadValue(buffer, from, to, UUID::new), null, c, j);
        present(stage, "tryReadString(byte[], from, to)", format.tryReadString(buffer, from, to), given, c, j);
    }

    /**
     * Each raising read through the format of the library's refusal, under its name, and through the format of a
     * caller's, {@code recorded}, under {@code "readRefusal " + name}. A read of the text is held to {@code given}.
     */
    private static void raise(String stage, List<Raising> reads, String text, String given, boolean octets,
                              UuidFormat format, UuidFormat answering, Recorded recorded, Case c, Judgement j) {
        for (Raising read : reads) {
            String as = read.string() ? given : null;
            new Read(read.name(), text, read.offset(), octets, as, () -> read.call().apply(format)).judge(stage, c, j);
            recorded.judge(stage, "readRefusal " + read.name(), c, text, read.offset(), octets, as,
                    () -> read.call().apply(answering), j);
        }
    }

    /**
     * The difference of a read that answered, else null: the case accepts, and the answer is the text as given where
     * {@code given} is not null, and the case's UUID where it is.
     */
    static String readAs(String named, Case c, String given, Object answer) {
        if (c.accepted() == null) {
            return named + " accepted " + answer + ", expected " + expected(c);
        }
        Object wanted = given != null ? given : uuidOf((Map<?, ?>) c.accepted());
        return wanted.equals(answer) ? null : HubSuite.differs(named + " read", String.valueOf(wanted),
                String.valueOf(answer));
    }

    /**
     * A caller's read refusal that records what it is handed and answers an exception it holds. Its constraint is
     * handed the variant and the four version bits of the UUID the text names, which it checks against the runner's
     * own reading of the bits. The format it is handed is recorded, and held to the case's form.
     */
    static final class Recorded implements ReadRefusal {

        static final RuntimeException ANSWER = new IllegalStateException("recorded");
        Object got;
        Form handed;

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason, int index) {
            got = new Syntax(reason, index);
            handed = format.form();
            return ANSWER;
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format,
                Constraint constraint, UuidVariant variant, long version) {
            handed = format.form();
            UUID refused = constant(format.form()).readUuid(text, from, to);
            got = variant == HubWrites.variantOf(refused.getLeastSignificantBits())
                    && version == HubWrites.versionBits(refused.getMostSignificantBits()) ? constraint
                    : "handed " + variant + " and version " + version + " for " + refused;
            return ANSWER;
        }

        /** As {@link Read#judge}, through the format of this refusal: what it was handed, else what the read answered. */
        void judge(String stage, String name, Case c, String text, int offset, boolean octets, String given,
                   Supplier<?> read, Judgement j) {
            String named = stage + ": " + name;
            got = null;
            handed = null;
            Object answer = null;
            try {
                answer = read.get();
            } catch (IllegalStateException e) {
                if (e != ANSWER) {
                    throw e;
                }
            }
            String difference = null;
            if (got instanceof Syntax syntax) {
                String answered = answered(c, text, offset, octets, syntax);
                if (answered != null) {
                    difference = named + " refused " + answered + ", expected " + expected(c);
                }
            } else if (got instanceof Constraint constraint) {
                if (!named(constraint, c)) {
                    difference = named + " refused the constraint " + constraint + ", expected " + expected(c);
                }
            } else if (got instanceof String handed) {
                difference = named + " " + handed;
            } else {
                difference = readAs(named, c, given, answer);
            }
            if (difference == null && got != null && handed != form(c)) {
                difference = named + " handed a format of the form " + handed + ", expected " + form(c);
            }
            j.compared(named, difference);
        }
    }

    /**
     * One raising entry point. {@code text} is the text the case reads, whose code-point index the port's is turned
     * into, or null where the read is of octets, whose index the case states as it is. {@code given} is the text a
     * read of the text answers as given, null where the read answers a UUID.
     */
    record Read(String name, String text, int offset, boolean octets, String given, Supplier<?> call) {

        void judge(String stage, Case c, Judgement j) {
            String named = stage + ": " + name;
            j.compared(named, difference(named, c));
        }

        private String difference(String named, Case c) {
            Object answer;
            try {
                answer = call.get();
            } catch (UuidParserException e) {
                // No default, so this compiles only while the base permits exactly these two kinds; and every
                // refusal of every case through every entry point is caught here as the base.
                return switch (e) {
                    case UuidSyntaxException s -> {
                        String answered = answered(c, text, offset, octets, new Syntax(s.reason(), s.index()));
                        yield answered == null ? null : named + " refused " + answered + ", expected " + expected(c);
                    }
                    case UuidConstraintException k -> named(k.constraint(), c) && HubWrites.asReleased(k).isEmpty()
                            ? null : named + " refused the constraint " + k.constraint() + HubWrites.asReleased(k)
                            + ", expected " + expected(c);
                };
            } catch (RuntimeException e) {
                return named + " raised " + e + ", expected " + expected(c);
            }
            return readAs(named, c, given, answer);
        }
    }

    /**
     * The refusal worded for a report where it is not the case's, else null. A read of characters is held to the case's
     * code-point index; a read of octets to the octet index of it, which for a case of {@code octets} is the case's.
     */
    static String answered(Case c, String text, int offset, boolean octets, Syntax refused) {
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
    static boolean named(Constraint constraint, Case c) {
        return c.refused() != null && c.refused().constraint() != null
                && constraint.name().equals(c.refused().constraint().toUpperCase(Locale.ROOT));
    }

    /** Every function over the value read: the variant, version and time, and the octets both ways. */
    static void values(Judgement j, Map<?, ?> value, UUID uuid) {
        String stage = "value read: ";
        j.compared(stage + "Uuids.variant", Uuids.variant(uuid).name().equals(value.get("variant")) ? null
                : HubSuite.differs("Uuids.variant", value.get("variant"), Uuids.variant(uuid).name()));
        OptionalInt version = Uuids.version(uuid);
        OptionalInt expectedVersion = value.containsKey("version") ? OptionalInt.of(HubSuite.integer(
                value.get("version"))) : OptionalInt.empty();
        j.compared(stage + "Uuids.version", version.equals(expectedVersion) ? null
                : HubSuite.differs("Uuids.version", expectedVersion, version));
        OptionalLong field = Uuids.timestampField(uuid);
        OptionalLong expectedField = value.containsKey("timestamp")
                ? OptionalLong.of(Long.parseLong((String) value.get("timestamp"))) : OptionalLong.empty();
        j.compared(stage + "Uuids.timestampField", field.equals(expectedField) ? null
                : HubSuite.differs("Uuids.timestampField", expectedField, field));
        OptionalLong millis = Uuids.unixMillis(uuid);
        OptionalLong expectedMillis = value.containsKey("unix_millis")
                ? OptionalLong.of(HubSuite.longValue(value.get("unix_millis"))) : OptionalLong.empty();
        j.compared(stage + "Uuids.unixMillis", millis.equals(expectedMillis) ? null
                : HubSuite.differs("Uuids.unixMillis", expectedMillis, millis));
        Optional<Instant> instant = Uuids.timestampInstant(uuid);
        Optional<Instant> expectedInstant = value.get("instant") instanceof String nanos
                ? Optional.of(instant(new BigInteger(nanos))) : Optional.empty();
        j.compared(stage + "Uuids.timestampInstant", instant.equals(expectedInstant) ? null
                : HubSuite.differs("Uuids.timestampInstant", expectedInstant, instant));
        byte[] octets = HexFormat.of().parseHex((String) value.get("octets"));
        j.compared(stage + "Uuids.toBytes", Arrays.equals(Uuids.toBytes(uuid), octets) ? null
                : HubSuite.differs("Uuids.toBytes", HexFormat.of().formatHex(octets),
                        HexFormat.of().formatHex(Uuids.toBytes(uuid))));
        byte[] into = new byte[20];
        j.compared(stage + "Uuids.toBytes(uuid, destination, 3)", Uuids.toBytes(uuid, into, 3) == 19
                && Arrays.equals(Arrays.copyOfRange(into, 3, 19), octets) ? null
                : "Uuids.toBytes(uuid, destination, 3) wrote " + HexFormat.of().formatHex(into));
        byte[] around = new byte[20];
        System.arraycopy(octets, 0, around, 3, 16);
        j.compared(stage + "Uuids.ofBytes", Uuids.ofBytes(octets).equals(uuid) && Uuids.ofBytes(around, 3).equals(uuid)
                ? null : "Uuids.ofBytes did not read " + HexFormat.of().formatHex(octets) + " as " + uuid);
    }

    /** The UUID of a value's {@code octets}, read here by the JDK so that the module's own conversion is judged. */
    static UUID uuidOf(Map<?, ?> value) {
        String octets = (String) value.get("octets");
        return new UUID(Long.parseUnsignedLong(octets.substring(0, 16), 16),
                Long.parseUnsignedLong(octets.substring(16), 16));
    }

    /** The UUID's 16 octets, the first the most significant, by the runner's own arithmetic. */
    private static byte[] octets(UUID uuid) {
        byte[] octets = new byte[16];
        for (int i = 0; i < 8; i++) {
            octets[i] = (byte) (uuid.getMostSignificantBits() >>> 56 - 8 * i);
            octets[8 + i] = (byte) (uuid.getLeastSignificantBits() >>> 56 - 8 * i);
        }
        return octets;
    }

    /** RFC 9562's form of the UUID in lower case, spelled by the runner from its octets and not by the library. */
    static String spelled(UUID uuid) {
        String hex = HexFormat.of().formatHex(octets(uuid));
        return hex.substring(0, 8) + "-" + hex.substring(8, 12) + "-" + hex.substring(12, 16) + "-"
                + hex.substring(16, 20) + "-" + hex.substring(20);
    }

    /** The UUID in {@code form}, in lower case, spelled by the runner from its octets and not by the library. */
    static String spelled(UUID uuid, Form form) {
        return switch (form) {
            case HYPHENATED -> spelled(uuid);
            case COMPACT -> HexFormat.of().formatHex(octets(uuid));
            case BRACED -> "{" + spelled(uuid) + "}";
        };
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

    /**
     * A quiet read: empty exactly where the case refuses, and otherwise as {@link #readAs} holds a read, the text as
     * given where {@code given} is not null, and the case's UUID where it is.
     */
    static void present(String stage, String name, Optional<?> read, String given, Case c, Judgement j) {
        String named = stage + ": " + name;
        j.compared(named, read.isPresent() ? readAs(named, c, given, read.get())
                : c.accepted() != null ? named + " refused, expected " + expected(c) : null);
    }

    static void same(String stage, String name, boolean answered, boolean expected, Judgement j) {
        String named = stage + ": " + name;
        j.compared(named, answered == expected ? null : named + " answered " + answered);
    }

    /** The cases of each shape, for a planted suite's figures. */
    static Map<Shape, Integer> shapes(int options, int value, int accepted, int constraint, int reason) {
        Map<Shape, Integer> shapes = new EnumMap<>(Shape.class);
        shapes.put(Shape.OPTIONS, options);
        shapes.put(Shape.VALUE, value);
        shapes.put(Shape.ACCEPTED, accepted);
        shapes.put(Shape.CONSTRAINT, constraint);
        shapes.put(Shape.REASON, reason);
        shapes.values().removeIf(n -> n == 0);
        return shapes;
    }
}
