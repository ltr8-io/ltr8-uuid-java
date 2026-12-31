package io.ltr8.uuid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.uuid.HubWrites.Answer;
import io.ltr8.uuid.HubWrites.Answered;
import io.ltr8.uuid.HubWrites.Answering;
import io.ltr8.uuid.HubWrites.Judged;
import io.ltr8.uuid.HubWrites.Judgement;
import io.ltr8.uuid.HubWrites.Kind;
import io.ltr8.uuid.HubWrites.Shape;
import io.ltr8.uuid.HubWrites.Tallies;
import io.ltr8.uuid.UuidConstraintException.Constraint;
import io.ltr8.uuid.UuidSyntaxException.Reason;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Counts;
import io.ltr8.vectors.HubSuite.Refusal;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The suite's runner, judged by answers planted in it: each answer a port could give wrongly gives a difference, and
 * the right one none. The suite passing shows a right port agrees with the runner; this shows the runner sees a wrong
 * one, comparison by comparison, which no tally of the runner's own can, since a comparison turned off still counts.
 * It holds besides the runner's expected answers, its wrapper's questions and tallies, and its entry point, run over a
 * planted suite.
 *
 * <p>No case of this library's suite holds a {@code count}, and no refusal of the library carries one or a bound: the
 * runner compares neither, and the shared reader faults a case that holds a count beside a constraint that bounds no
 * length ({@code io.ltr8.vectors.HubSuiteCaseFaultsTest}), which is every constraint of this library.
 */
class HubRunnerTest {

    private static final String TEXT = "01234567-89ab-4def-8123-456789abcdef";
    private static final UUID UUID_OF_TEXT = UUID.fromString(TEXT);
    private static final Answer VARIANTS = Answer.refused(Kind.CONSTRAINT, "VARIANTS", null);

    private static Judgement judgement() {
        return new Judgement();
    }

    /** The differences of one write to a sink, judged against {@code expected}. */
    private static List<String> write(Answer expected, Consumer<StringBuilder> write) {
        Judgement j = judgement();
        new Judged(j, "s", expected).write("w", write);
        assertEquals(List.of("s: w"), List.copyOf(j.asked), "the write is told to the judgement by its name");
        return j.differences;
    }

    private static Consumer<StringBuilder> refusing(Answer answer) {
        return sink -> {
            throw new Answered(answer);
        };
    }

    // The writes.

    @Test
    void aWriteJudgedAgainstItsTextSeesEveryWrongAnswer() {
        Answer expected = Answer.written(TEXT);
        assertEquals(List.of(), write(expected, sink -> sink.append(TEXT)));
        assertFalse(write(expected, sink -> sink.append(TEXT.toUpperCase())).isEmpty(), "another text");
        assertFalse(write(expected, sink -> sink.append(TEXT).append('0')).isEmpty(), "a longer text");
        assertFalse(write(expected, sink -> sink.setLength(0)).isEmpty(), "the sink's own text changed");
        assertFalse(write(expected, refusing(VARIANTS)).isEmpty(), "a refusal for a text written");
        Judgement j = judgement();
        new Judged(j, "s", expected).check("c", false);
        assertFalse(j.differences.isEmpty(), "a check that answers false of a text written");
        assertEquals(List.of("s: c"), List.copyOf(j.asked));
    }

    @Test
    void aRefusedWriteSeesEveryWrongAnswer() {
        assertEquals(List.of(), write(VARIANTS, refusing(VARIANTS)));
        List<String> wrote = write(VARIANTS, sink -> sink.append(TEXT));
        assertTrue(wrote.size() == 1 && wrote.get(0).startsWith("s: w wrote "), "a text written for a refusal, named"
                + " as written: " + wrote);
        assertFalse(write(VARIANTS, refusing(Answer.refused(Kind.SYNTAX, "VARIANTS", null))).isEmpty(),
                "another kind");
        assertFalse(write(VARIANTS, refusing(Answer.refused(Kind.CONSTRAINT, "VERSIONS", null))).isEmpty(),
                "another constraint");
        assertFalse(write(VARIANTS, sink -> {
            sink.append('0');
            throw new Answered(VARIANTS);
        }).isEmpty(), "a sink appended to before the refusal");
        Judgement j = judgement();
        new Judged(j, "s", VARIANTS).check("c", true);
        assertFalse(j.differences.isEmpty(), "a check that answers true of a refusal");
    }

    @Test
    void aWriteIntoOctetsSeesEveryWrongAnswer() {
        Answer expected = Answer.written(TEXT);
        byte[] text = TEXT.getBytes(StandardCharsets.US_ASCII);
        assertEquals(List.of(), octets(expected, d -> {
            System.arraycopy(text, 0, d, HubWrites.AT, 36);
            return HubWrites.AT + 36;
        }));
        assertFalse(octets(expected, d -> {
            System.arraycopy(text, 0, d, HubWrites.AT, 36);
            return HubWrites.AT + 35;
        }).isEmpty(), "an end one short");
        assertFalse(octets(expected, d -> {
            System.arraycopy(text, 0, d, HubWrites.AT, 36);
            return HubWrites.AT + 37;
        }).isEmpty(), "an end one long, inside the destination");
        assertFalse(octets(expected, d -> {
            System.arraycopy(text, 0, d, HubWrites.AT, 36);
            d[HubWrites.AT + 36] = '0';
            return HubWrites.AT + 36;
        }).isEmpty(), "an octet written past the end answered");
        assertFalse(octets(expected, d -> {
            System.arraycopy(text, 0, d, HubWrites.AT, 36);
            d[0] = '0';
            return HubWrites.AT + 36;
        }).isEmpty(), "an octet written before the offset");
        assertFalse(octets(expected, d -> 99).isEmpty(), "an end past the destination");
        assertEquals(List.of(), octets(VARIANTS, d -> {
            throw new Answered(VARIANTS);
        }));
        assertFalse(octets(VARIANTS, d -> {
            d[HubWrites.AT] = '0';
            throw new Answered(VARIANTS);
        }).isEmpty(), "a destination written to before the refusal");
        assertFalse(octets(VARIANTS, d -> HubWrites.AT + 36).isEmpty(), "a write where the case refuses");
    }

    private static List<String> octets(Answer expected, java.util.function.ToIntFunction<byte[]> write) {
        Judgement j = judgement();
        new Judged(j, "s", expected).octets("o", write);
        assertEquals(List.of("s: o"), List.copyOf(j.asked));
        return j.differences;
    }

    /** A write of a text is held to the case's index, in code points, which the port's UTF-16 index is turned into. */
    @Test
    void aWriteOfATextIsHeldToTheIndexInCodePoints() {
        String text = "\uD83D\uDE00" + TEXT.substring(1);
        Answer expected = Answer.refused(Kind.SYNTAX, "DIGIT", 0);
        assertEquals(List.of(), text(expected, text, refusing(Answer.refused(Kind.SYNTAX, "DIGIT", 0))));
        Answer later = Answer.refused(Kind.SYNTAX, "DIGIT", 1);
        assertEquals(List.of(), text(later, "0" + text, refusing(Answer.refused(Kind.SYNTAX, "DIGIT", 1))));
        Answer after = Answer.refused(Kind.SYNTAX, "LENGTH", 2);
        assertEquals(List.of(), text(after, "\uD83D\uDE000-", refusing(Answer.refused(Kind.SYNTAX, "LENGTH", 3))),
                "three UTF-16 units are two code points");
        assertFalse(text(after, "\uD83D\uDE000-", refusing(Answer.refused(Kind.SYNTAX, "LENGTH", 2))).isEmpty(),
                "an index left in UTF-16 units");
        assertFalse(text(later, "0" + text, refusing(Answer.refused(Kind.SYNTAX, "DIGIT", 2))).isEmpty(),
                "another index");
        assertFalse(text(later, "0" + text, refusing(Answer.refused(Kind.SYNTAX, "SEPARATOR", 1))).isEmpty(),
                "another reason");
        assertFalse(text(later, "0" + text, refusing(Answer.refused(Kind.SYNTAX, "DIGIT", 99))).isEmpty(),
                "an index outside the text");
        assertFalse(text(later, "0" + text, refusing(Answer.refused(Kind.SYNTAX, "DIGIT", null))).isEmpty(),
                "no index");
        assertEquals(List.of(), text(Answer.written(TEXT.toUpperCase()), TEXT.toUpperCase(),
                sink -> sink.append(TEXT.toUpperCase())));
        assertFalse(text(Answer.written(TEXT.toUpperCase()), TEXT.toUpperCase(), sink -> sink.append(TEXT)).isEmpty(),
                "a text written otherwise than given");
    }

    private static List<String> text(Answer expected, String text, Consumer<StringBuilder> write) {
        Judgement j = judgement();
        new Judged(j, "s", expected).text("t", text, write);
        return j.differences;
    }

    /** What a write's refusal is: the library's exception, and a caller's, each mapped to its kind and name. */
    @Test
    void aRefusalIsAnsweredAsItsKindAndName() {
        assertNull(HubWrites.answer(() -> { }));
        assertEquals(Answer.refused(Kind.SYNTAX, "DIGIT", 4),
                HubWrites.answer(() -> UuidFormat.STANDARD.readUuid("0123g567-89ab-4def-8123-456789abcdef")));
        UuidFormat versions = UuidFormat.builder().versions(7).build();
        assertEquals(Answer.refused(Kind.CONSTRAINT, "VERSIONS", null),
                HubWrites.answer(() -> versions.write(new StringBuilder(), UUID_OF_TEXT)));
        assertSame(VARIANTS, HubWrites.answer(() -> {
            throw new Answered(VARIANTS);
        }));
        IllegalStateException other = new IllegalStateException();
        assertSame(other, assertThrows(IllegalStateException.class, () -> HubWrites.answer(() -> {
            throw other;
        })));
        UuidConstraintException caused = new UuidConstraintException(Constraint.VARIANTS);
        caused.initCause(new IllegalStateException());
        assertEquals("", HubWrites.asReleased(new UuidConstraintException(Constraint.VARIANTS)));
        assertFalse(HubWrites.asReleased(caused).isEmpty(), "a refusal with a cause");
        assertFalse(write(VARIANTS, sink -> {
            throw caused;
        }).isEmpty(), "the library's refusal not as released");
    }

    /**
     * A caller's write refusal is held to what it is handed: the text, and the variant by Table 1 and the four version
     * bits of the value written. A wrong one names the answer for it, and fails the write.
     */
    @Test
    void aCallersWriteRefusalIsHeldToWhatItIsHanded() {
        Answering answering = new Answering(TEXT, UUID_OF_TEXT, UuidFormat.Form.HYPHENATED);
        assertEquals(VARIANTS, ((Answered) answering.constraint(TEXT, UuidFormat.STANDARD, Constraint.VARIANTS,
                UuidVariant.IETF, 4)).answer);
        assertFalse(VARIANTS.equals(((Answered) answering.constraint(TEXT, UuidFormat.STANDARD, Constraint.VARIANTS,
                UuidVariant.NCS_COMPATIBLE, 4)).answer), "another variant");
        assertFalse(VARIANTS.equals(((Answered) answering.constraint(TEXT, UuidFormat.STANDARD, Constraint.VARIANTS,
                UuidVariant.IETF, 5)).answer), "another version");
        assertFalse(VARIANTS.equals(((Answered) answering.constraint(TEXT.toUpperCase(), UuidFormat.STANDARD,
                Constraint.VARIANTS, UuidVariant.IETF, 4)).answer), "another text");
        assertEquals(Answer.refused(Kind.SYNTAX, "DIGIT", 3),
                ((Answered) answering.syntax(TEXT, UuidFormat.STANDARD, Reason.DIGIT, 3)).answer);
        assertFalse(VARIANTS.equals(((Answered) answering.constraint(TEXT, UuidFormat.BRACED, Constraint.VARIANTS,
                UuidVariant.IETF, 4)).answer), "a format of another form");
        assertFalse(Answer.refused(Kind.SYNTAX, "DIGIT", 3).equals(((Answered) answering.syntax(TEXT,
                UuidFormat.COMPACT, Reason.DIGIT, 3)).answer), "a format of another form");
        assertEquals(UuidVariant.NCS_COMPATIBLE, HubWrites.variantOf(0x7FFF_FFFF_FFFF_FFFFL));
        assertEquals(UuidVariant.IETF, HubWrites.variantOf(0x8000_0000_0000_0000L));
        assertEquals(UuidVariant.IETF, HubWrites.variantOf(0xBFFF_FFFF_FFFF_FFFFL));
        assertEquals(UuidVariant.MICROSOFT_COMPATIBLE, HubWrites.variantOf(0xC000_0000_0000_0000L));
        assertEquals(UuidVariant.MICROSOFT_COMPATIBLE, HubWrites.variantOf(0xDFFF_FFFF_FFFF_FFFFL));
        assertEquals(UuidVariant.RESERVED_FUTURE, HubWrites.variantOf(0xE000_0000_0000_0000L));
        assertEquals(4, HubWrites.versionBits(UUID_OF_TEXT.getMostSignificantBits()));
        assertEquals(15, HubWrites.versionBits(-1L));
    }

    /** A format given a caller's refusal that throws the library's own fails the write, refused or not. */
    @Test
    void aWriteGivenACallersRefusalThatThrowsTheLibrarysFails() {
        UuidFormat ncs = UuidFormat.builder().variants(UuidVariant.NCS_COMPATIBLE).build();
        assertFalse(write(VARIANTS, sink -> HubWrites.byCaller(() -> ncs.write(sink, UUID_OF_TEXT))).isEmpty(),
                "the library's refusal where the caller's was given");
        UuidFormat answering = UuidFormat.builder().variants(UuidVariant.NCS_COMPATIBLE)
                .writeRefusal(new Answering(TEXT, UUID_OF_TEXT, UuidFormat.Form.HYPHENATED)).build();
        assertEquals(List.of(), write(VARIANTS, sink -> HubWrites.byCaller(() -> answering.write(sink, UUID_OF_TEXT))));
        assertEquals(List.of(), write(Answer.written(TEXT), sink -> HubWrites.byCaller(() -> UuidFormat.STANDARD
                .write(sink, UUID_OF_TEXT))));
    }

    /** The answer a case's write is held to is the runner's own work, through {@code expected}. */
    @Test
    void theExpectedAnswerOfAWriteIsTheCases() {
        assertEquals(Answer.written(TEXT), HubWrites.expected(TEXT, null, false));
        Refusal digit = new Refusal("DIGIT", 5, null, false);
        assertEquals(Answer.refused(Kind.SYNTAX, "DIGIT", 5), HubWrites.expected(null, digit, true));
        assertEquals(Answer.refused(Kind.SYNTAX, "DIGIT", null), HubWrites.expected(null, digit, false));
        assertEquals(VARIANTS, HubWrites.expected(null, new Refusal(null, null, "variants", false), true));
        assertEquals(Answer.refused(Kind.CONSTRAINT, "VERSIONS", null),
                HubWrites.expected(null, new Refusal(null, null, "versions", false), false));
        assertEquals(TEXT, HubVectorsTest.spelled(UUID_OF_TEXT));
        assertEquals("ffffffff-ffff-ffff-ffff-ffffffffffff", HubVectorsTest.spelled(new UUID(-1, -1)));
        assertEquals(UUID_OF_TEXT, HubVectorsTest.uuidOf(Map.of("octets", "0123456789ab4def8123456789abcdef")));
    }

    /** The differences of one read back of {@code written}, which is told to the judgement by its name. */
    private static List<String> readBack(UuidFormat format, String written, UUID uuid) {
        Judgement j = judgement();
        HubVectorsTest.readBack(j, "s: b", format, written, uuid);
        assertEquals(List.of("s: b"), List.copyOf(j.asked));
        return j.differences;
    }

    /**
     * The read back of a text written is held to the value read: another value read back, or a refusal of it, is a
     * difference.
     */
    @Test
    void aReadBackSeesAnotherValueAndARefusal() {
        assertEquals(List.of(), readBack(UuidFormat.STANDARD, TEXT, UUID_OF_TEXT));
        assertEquals(List.of(), readBack(UuidFormat.STANDARD, TEXT.toUpperCase(), UUID_OF_TEXT));
        assertFalse(readBack(UuidFormat.STANDARD, TEXT, new UUID(UUID_OF_TEXT.getMostSignificantBits(),
                UUID_OF_TEXT.getLeastSignificantBits() ^ 1)).isEmpty(), "another value read back");
        assertFalse(readBack(UuidFormat.STANDARD, "0123456g-89ab-4def-8123-456789abcdef", UUID_OF_TEXT).isEmpty(),
                "a syntax refusal of the text written");
        assertFalse(readBack(UuidFormat.builder().versions(7).build(), TEXT, UUID_OF_TEXT).isEmpty(),
                "a constraint refusal of the text written");
    }

    // The wrapper.

    private static Case accepted(Map<String, Object> options, String input) {
        UUID uuid = UUID.fromString(input);
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("octets", input.replace("-", "").toLowerCase());
        value.put("variant", Uuids.variant(uuid).name());
        Uuids.version(uuid).ifPresent(v -> value.put("version", BigInteger.valueOf(v)));
        return new Case("t.1", "uuid", options, input, null, null, null, value, input.toLowerCase());
    }

    private static Case refused(Map<String, Object> options, String input, Refusal refusal) {
        return new Case("t.2", "uuid", options, input, null, null, refusal, null, null);
    }

    private static Case value(Map<String, Object> options, String octets, String written, Refusal refusal) {
        return new Case("t.3", "uuid", options, null, null, Map.of("octets", octets), refusal, null, written);
    }

    private static final Map<String, Object> IETF = Map.of("variants", List.of("IETF"));

    /** The questions of each shape, by number: a list cut short would let the runner leave one out unseen. */
    @Test
    void eachShapeRequiresItsQuestions() {
        // The two builds, the six options answered, the 7 raising reads of a text twice and its 8 quiet reads, the
        // 4 raising reads of octets twice and their 4 quiet reads.
        int built = 2 + 6;
        int text = 7 * 2 + 8;
        int octets = 4 * 2 + 4;
        assertEquals(List.of("options: build", "options: build, the other overloads"), HubWrites.required(new Case(
                "t.4", "uuid", IETF, null, null, null, new Refusal(null, null, null, true), null, null)));
        assertEquals(built + 10 + 7, HubWrites.required(value(null, "0123456789ab4def8123456789abcdef", TEXT, null))
                .size());
        assertEquals(built + 10, HubWrites.required(value(IETF, "0123456789ab4def8123456789abcdef", TEXT, null))
                .size());
        assertEquals(built + text + octets + 3 + 8 + 10 + 1 + 7 + 1, HubWrites.required(accepted(null, TEXT)).size());
        assertEquals(built + text + octets + 3 + 8 + 10 + 1, HubWrites.required(accepted(IETF, TEXT)).size());
        Map<String, Object> ncs = Map.of("variants", List.of("NCS_COMPATIBLE"));
        assertEquals(built + text + octets + 3 + 1 + 10, HubWrites.required(refused(ncs, TEXT,
                new Refusal(null, null, "variants", false))).size());
        assertEquals(built + text + octets + 3, HubWrites.required(refused(null, "0",
                new Refusal("LENGTH", 1, null, false))).size());
        assertEquals(built + text + 3, HubWrites.required(refused(null, "\uD800",
                new Refusal("DIGIT", 0, null, false))).size(), "no read of UTF-8 of a lone surrogate");
        assertEquals(built + octets, HubWrites.required(new Case("t.5", "uuid", null, null,
                new byte[] {(byte) 0xff}, null, new Refusal("DIGIT", 0, null, false), null, null)).size());
    }

    /**
     * The wrapper faults a case whose runner left a question of its shape out, and counts the case and its shape. Each
     * question of a real case's judgement, left out alone, is a fault.
     */
    @Test
    void aQuestionLeftUnaskedIsAFaultOfTheReader() {
        List<Case> cases = List.of(accepted(null, TEXT), accepted(IETF, TEXT),
                value(null, "0123456789ab4def8123456789abcdef", TEXT, null),
                value(Map.of("variants", List.of("NCS_COMPATIBLE")), "0123456789ab4def8123456789abcdef", null,
                        new Refusal(null, null, "variants", false)),
                refused(Map.of("versions", List.of(BigInteger.valueOf(7))), TEXT,
                        new Refusal(null, null, "versions", false)),
                refused(null, "0", new Refusal("LENGTH", 1, null, false)));
        Tallies tallies = new Tallies();
        for (Case c : cases) {
            List<UUID> accepted = new ArrayList<>();
            assertEquals(List.of(), HubWrites.judged(tallies, c, j -> HubVectorsTest.judge(c, j, accepted)), c::toString);
            Judgement full = new Judgement();
            HubVectorsTest.judge(c, full, accepted);
            assertEquals(HubWrites.required(c).size(), full.asked.size(), c::toString);
            for (String left : HubWrites.required(c)) {
                List<String> differences = HubWrites.judged(new Tallies(), c, j -> {
                    HubVectorsTest.judge(c, j, new ArrayList<>());
                    j.asked.remove(left);
                });
                assertEquals(List.of("fault of the reader: it asked no " + left), differences);
            }
        }
        assertEquals(cases.size(), tallies.judged);
        assertEquals(Map.of(Shape.ACCEPTED, 2, Shape.VALUE, 2, Shape.CONSTRAINT, 1, Shape.REASON, 1), tallies.shapes);
        assertEquals(List.of("a difference"), HubWrites.judged(new Tallies(), cases.get(5), j -> {
            HubVectorsTest.judge(cases.get(5), j, new ArrayList<>());
            j.differences.add("a difference");
        }), "the judge's own differences are the wrapper's");
    }

    // The reads.

    private static List<String> read(Case c, java.util.function.Supplier<?> call) {
        return read(c, null, call);
    }

    /** The differences of one raising read, of a text answered as given where {@code given} is not null. */
    private static List<String> read(Case c, String given, java.util.function.Supplier<?> call) {
        Judgement j = judgement();
        new HubVectorsTest.Read("r", c.input(), 0, false, given, call).judge("s", c, j);
        assertEquals(List.of("s: r"), List.copyOf(j.asked));
        return j.differences;
    }

    @Test
    void aReadSeesEveryWrongAnswer() {
        UuidFormat f = UuidFormat.STANDARD;
        String g = "0123456g-89ab-4def-8123-456789abcdef";
        Case digit = refused(null, g, new Refusal("DIGIT", 7, null, false));
        assertEquals(List.of(), read(digit, () -> f.readUuid(g)));
        assertFalse(read(digit, () -> f.readUuid("012345g7-89ab-4def-8123-456789abcdef")).isEmpty(), "another index");
        assertFalse(read(digit, () -> f.readUuid("0123456")).isEmpty(), "another reason at the index");
        assertFalse(read(digit, () -> f.readUuid(TEXT)).isEmpty(), "a text accepted for a refusal");
        assertFalse(read(digit, () -> UuidFormat.builder().variants(UuidVariant.NCS_COMPATIBLE).build()
                .readUuid(TEXT)).isEmpty(), "a constraint for a reason");
        assertFalse(read(digit, () -> {
            throw new IllegalStateException();
        }).isEmpty(), "another exception");
        Case variants = refused(Map.of("variants", List.of("NCS_COMPATIBLE")), TEXT,
                new Refusal(null, null, "variants", false));
        UuidFormat ncs = UuidFormat.builder().variants(UuidVariant.NCS_COMPATIBLE).build();
        assertEquals(List.of(), read(variants, () -> ncs.readUuid(TEXT)));
        assertFalse(read(variants, () -> UuidFormat.builder().versions(7).build().readUuid(TEXT)).isEmpty(),
                "another constraint");
        assertFalse(read(variants, () -> f.readUuid(g)).isEmpty(), "a reason for a constraint");
        UuidConstraintException caused = new UuidConstraintException(Constraint.VARIANTS);
        caused.initCause(new IllegalStateException());
        assertFalse(read(variants, () -> {
            throw caused;
        }).isEmpty(), "the library's refusal not as released");
        Case accepted = accepted(null, TEXT);
        assertEquals(List.of(), read(accepted, () -> f.readUuid(TEXT)));
        assertFalse(read(accepted, () -> f.readUuid("01234567-89ab-4def-8123-456789abcdee")).isEmpty(),
                "another value read");
        assertFalse(read(accepted, () -> f.readUuid(g)).isEmpty(), "a refusal of a text accepted");
    }

    /**
     * A read over a range is held to the case's index counted from the range's start, which the port counts from the
     * start of the caller's buffer: through the library's refusal and a caller's.
     */
    @Test
    void aReadOverARangeIsHeldToTheIndexFromItsStart() {
        String g = "0123456g-89ab-4def-8123-456789abcdef";
        String buffer = "xyz" + g + "0-0";
        Case digit = refused(null, g, new Refusal("DIGIT", 7, null, false));
        UuidFormat f = UuidFormat.STANDARD;
        Judgement j = judgement();
        new HubVectorsTest.Read("r", g, 3, false, null, () -> f.readUuid(buffer, 3, 39)).judge("s", digit, j);
        assertEquals(List.of(), j.differences);
        j = judgement();
        new HubVectorsTest.Read("r", g, 3, false, null, () -> f.readUuid(g)).judge("s", digit, j);
        assertNamed(j.differences, "s: r refused DIGIT at 4");
        HubVectorsTest.Recorded recorded = new HubVectorsTest.Recorded();
        UuidFormat answering = UuidFormat.builder().readRefusal(recorded).build();
        j = judgement();
        recorded.judge("s", "r", digit, g, 3, false, null, () -> answering.readUuid(buffer, 3, 39), j);
        assertEquals(List.of(), j.differences);
        j = judgement();
        recorded.judge("s", "r", digit, g, 3, false, null, () -> answering.readUuid(g), j);
        assertNamed(j.differences, "s: r refused DIGIT at 4");
    }

    /**
     * A read that answers a text is held to the text as given, which keeps the case of its digits: through the
     * library's refusal, a caller's, and quietly. Each wrong answer is named for the read.
     */
    @Test
    void aReadOfTheTextIsHeldToTheTextAsGiven() {
        String upper = TEXT.toUpperCase();
        Case accepted = accepted(null, upper);
        Case digit = refused(null, "0", new Refusal("LENGTH", 1, null, false));
        UuidFormat f = UuidFormat.STANDARD;
        assertEquals(List.of(), read(accepted, upper, () -> f.readString(upper)));
        assertNamed(read(accepted, upper, () -> TEXT), "s: r read");
        assertNamed(read(accepted, upper, () -> UUID_OF_TEXT), "s: r read");
        assertNamed(read(digit, "0", () -> "0"), "s: r accepted");
        assertEquals(List.of(), recorded(accepted, upper, r -> UuidFormat.builder().readRefusal(r).build()
                .readString(upper)));
        assertNamed(recorded(accepted, upper, r -> TEXT), "s: r read");
        assertNamed(recorded(digit, "0", r -> "0"), "s: r accepted");
        assertEquals(List.of(), present(accepted, upper, f.tryReadString(upper)));
        assertNamed(present(accepted, upper, java.util.Optional.of(TEXT)), "s: p read");
        assertNamed(present(accepted, upper, java.util.Optional.empty()), "s: p refused");
        assertEquals(List.of(), present(digit, "0", java.util.Optional.empty()));
        assertNamed(present(digit, "0", java.util.Optional.of("0")), "s: p accepted");
    }

    /** A read of octets is held to the octet index of the case's code-point index. */
    @Test
    void aReadOfOctetsIsHeldToTheOctetIndex() {
        String text = "\u00e9" + TEXT.substring(1);
        Case digit = refused(null, text, new Refusal("DIGIT", 0, null, false));
        byte[] octets = text.getBytes(StandardCharsets.UTF_8);
        Judgement j = judgement();
        new HubVectorsTest.Read("r", text, 0, true, null, () -> UuidFormat.STANDARD.readUuid(octets, 0, octets.length))
                .judge("s", digit, j);
        assertEquals(List.of(), j.differences);
        String later = "0\u00e9" + TEXT.substring(2);
        Case second = refused(null, later, new Refusal("DIGIT", 1, null, false));
        byte[] laterOctets = later.getBytes(StandardCharsets.UTF_8);
        j = judgement();
        new HubVectorsTest.Read("r", later, 0, true, null,
                () -> UuidFormat.STANDARD.readUuid(laterOctets, 0, laterOctets.length)).judge("s", second, j);
        assertEquals(List.of(), j.differences);
        j = judgement();
        new HubVectorsTest.Read("r", later, 0, true, null,
                () -> UuidFormat.STANDARD.readUuid(octets, 0, octets.length))
                .judge("s", second, j);
        assertFalse(j.differences.isEmpty(), "another octet index");
        // No refusal of this library follows a character beyond ASCII, so one is planted: code point 1 is octet 2.
        Case after = refused(null, text, new Refusal("DIGIT", 1, null, false));
        j = judgement();
        new HubVectorsTest.Read("r", text, 0, true, null, () -> {
            throw new UuidSyntaxException(Reason.DIGIT, 2, 1, UuidFormat.Form.HYPHENATED, 2);
        }).judge("s", after, j);
        assertEquals(List.of(), j.differences);
        j = judgement();
        new HubVectorsTest.Read("r", text, 0, true, null, () -> {
            throw new UuidSyntaxException(Reason.DIGIT, 1, 1, UuidFormat.Form.HYPHENATED, 1);
        }).judge("s", after, j);
        assertFalse(j.differences.isEmpty(), "the code-point index taken for the octet index");
    }

    private static List<String> recorded(Case c, java.util.function.Function<UuidFormat.ReadRefusal, ?> read) {
        return recorded(c, null, read);
    }

    private static List<String> recorded(Case c, String given,
                                         java.util.function.Function<UuidFormat.ReadRefusal, ?> read) {
        HubVectorsTest.Recorded recorded = new HubVectorsTest.Recorded();
        Judgement j = judgement();
        recorded.judge("s", "r", c, c.input(), 0, false, given, () -> read.apply(recorded), j);
        assertEquals(List.of("s: r"), List.copyOf(j.asked));
        return j.differences;
    }

    @Test
    void aCallersReadRefusalSeesEveryWrongAnswer() {
        String g = "0123456g-89ab-4def-8123-456789abcdef";
        Case digit = refused(null, g, new Refusal("DIGIT", 7, null, false));
        assertEquals(List.of(), recorded(digit, r -> UuidFormat.builder().readRefusal(r).build().readUuid(g)));
        assertFalse(recorded(digit, r -> UuidFormat.builder().readRefusal(r).build()
                .readUuid("012345g7-89ab-4def-8123-456789abcdef")).isEmpty(), "another index");
        assertFalse(recorded(digit, r -> UuidFormat.builder().readRefusal(r).build().readUuid("0123456")).isEmpty(),
                "another reason at the index");
        assertFalse(recorded(digit, r -> UuidFormat.builder().readRefusal(r).build().readUuid(TEXT)).isEmpty(),
                "a text accepted for a refusal");
        Case variants = refused(Map.of("variants", List.of("NCS_COMPATIBLE")), TEXT,
                new Refusal(null, null, "variants", false));
        assertEquals(List.of(), recorded(variants, r -> UuidFormat.builder().variants(UuidVariant.NCS_COMPATIBLE)
                .readRefusal(r).build().readUuid(TEXT)));
        assertFalse(recorded(variants, r -> UuidFormat.builder().versions(7).readRefusal(r).build().readUuid(TEXT))
                .isEmpty(), "another constraint");
        assertFalse(recorded(variants, r -> {
            throw r.constraint(TEXT, 0, 36, UuidFormat.STANDARD, Constraint.VARIANTS, UuidVariant.NCS_COMPATIBLE, 4);
        }).isEmpty(), "another variant handed");
        assertFalse(recorded(variants, r -> {
            throw r.constraint(TEXT, 0, 36, UuidFormat.STANDARD, Constraint.VARIANTS, UuidVariant.IETF, 5);
        }).isEmpty(), "another version handed");
        assertEquals(List.of(), recorded(variants, r -> {
            throw r.constraint(TEXT, 0, 36, UuidFormat.STANDARD, Constraint.VARIANTS, UuidVariant.IETF, 4);
        }));
        assertEquals(List.of(), recorded(variants, r -> {
            throw r.constraint(TEXT, 0, 36, UuidFormat.builder().form(UuidFormat.Form.HYPHENATED).build(),
                    Constraint.VARIANTS, UuidVariant.IETF, 4);
        }), "a format given the form the case's is");
        assertFalse(recorded(digit, r -> UuidFormat.builder().form(UuidFormat.Form.BRACED).readRefusal(r).build()
                .readUuid("{012345g")).isEmpty(), "a format of another form handed, at the case's reason and index");
        Case accepted = accepted(null, TEXT);
        assertEquals(List.of(), recorded(accepted, r -> UuidFormat.builder().readRefusal(r).build().readUuid(TEXT)));
        assertFalse(recorded(accepted, r -> UUID.randomUUID()).isEmpty(), "another value read");
        assertFalse(recorded(accepted, r -> UuidFormat.builder().readRefusal(r).build().readUuid(g)).isEmpty(),
                "a refusal of a text accepted");
    }

    @Test
    void theQuietReadsSeeEveryWrongAnswer() {
        Case accepted = accepted(null, TEXT);
        Case digit = refused(null, "0", new Refusal("LENGTH", 1, null, false));
        assertEquals(List.of(), present(accepted, java.util.Optional.of(UUID_OF_TEXT)));
        assertFalse(present(accepted, java.util.Optional.of(new UUID(0, 0))).isEmpty(), "another value read");
        assertFalse(present(accepted, java.util.Optional.empty()).isEmpty(), "a refusal of a text accepted");
        assertEquals(List.of(), present(digit, java.util.Optional.empty()));
        assertFalse(present(digit, java.util.Optional.of(UUID_OF_TEXT)).isEmpty(), "a value read of a text refused");
        Judgement j = judgement();
        HubVectorsTest.same("s", "v", true, true, j);
        assertEquals(List.of(), j.differences);
        HubVectorsTest.same("s", "v", true, false, j);
        assertFalse(j.differences.isEmpty(), "another verdict");
        assertEquals(List.of("s: v"), List.copyOf(j.asked));
    }

    private static List<String> present(Case c, java.util.Optional<?> read) {
        return present(c, null, read);
    }

    private static List<String> present(Case c, String given, java.util.Optional<?> read) {
        Judgement j = judgement();
        HubVectorsTest.present("s", "p", read, given, c, j);
        assertEquals(List.of("s: p"), List.copyOf(j.asked));
        return j.differences;
    }

    /** Each function over the value read is compared with its member: one planted wrong is named by its function. */
    @Test
    void eachFunctionOverTheValueReadIsCompared() {
        Map<String, Object> v7 = new HashMap<>(Map.of("octets", "017f22e279b07cc398c4dc0c0c07398f", "variant", "IETF",
                "version", BigInteger.valueOf(7), "timestamp", "1645557742000", "unix_millis",
                BigInteger.valueOf(1645557742000L), "instant", "1645557742000000000"));
        UUID uuid = HubVectorsTest.uuidOf(v7);
        assertEquals(List.of(), values(v7, uuid));
        assertNamed(values(with(v7, "variant", "NCS_COMPATIBLE"), uuid), "Uuids.variant");
        assertNamed(values(with(v7, "version", BigInteger.valueOf(6)), uuid), "Uuids.version");
        assertNamed(values(with(v7, "timestamp", "1645557742001"), uuid), "Uuids.timestampField");
        assertNamed(values(with(v7, "unix_millis", BigInteger.valueOf(1645557742001L)), uuid), "Uuids.unixMillis");
        assertNamed(values(with(v7, "instant", "1645557742000000001"), uuid), "Uuids.timestampInstant");
        List<String> octets = values(with(v7, "octets", "017f22e279b07cc398c4dc0c0c07398e"), uuid);
        assertNamed(octets, "Uuids.toBytes ");
        assertNamed(octets, "Uuids.toBytes(uuid, destination, 3)");
        assertNamed(octets, "Uuids.ofBytes");
        Judgement j = judgement();
        HubVectorsTest.values(j, v7, uuid);
        assertEquals(HubWrites.VALUES.stream().map(n -> "value read: " + n).toList(), List.copyOf(j.asked));
    }

    private static Map<String, Object> with(Map<String, Object> value, String key, Object changed) {
        Map<String, Object> copy = new HashMap<>(value);
        copy.put(key, changed);
        return copy;
    }

    private static List<String> values(Map<String, Object> value, UUID uuid) {
        Judgement j = judgement();
        HubVectorsTest.values(j, value, uuid);
        return j.differences;
    }

    private static void assertNamed(List<String> differences, String name) {
        assertTrue(differences.stream().anyMatch(d -> d.startsWith(name)), name + " in " + differences);
    }

    @Test
    void theOrderIsHeldToTheOctets() {
        UUID low = UUID.fromString("7fffffff-0000-0000-0000-000000000000");
        UUID high = UUID.fromString("80000000-0000-0000-0000-000000000000");
        assertEquals(List.of(), HubVectorsTest.order(List.of(high, low), Uuids.OCTET_ORDER));
        List<String> signed = HubVectorsTest.order(List.of(high, low), UUID::compareTo);
        assertNamed(signed, "the order does not order 2 UUIDs as their lower-case text");
        assertNamed(signed, "the order orders " + high + " and " + low + " otherwise than their octets");
    }

    /** Each wrong answer of a build is a difference: built, refused, and what validate reported. */
    @Test
    void aBuildSeesEveryWrongAnswer() {
        UuidFormat f = UuidFormat.STANDARD;
        assertNull(HubVectorsTest.building("b", true, null, "refused", List.of("VARIANTS EMPTY")));
        assertNull(HubVectorsTest.building("b", false, f, null, List.of()));
        assertNamed(List.of(HubVectorsTest.building("b", true, f, null, List.of())), "b: the format was built");
        assertNamed(List.of(HubVectorsTest.building("b", true, null, "refused", List.of())),
                "b: the build refused, and validate reported nothing");
        assertNamed(List.of(HubVectorsTest.building("b", false, null, "refused", List.of())),
                "b: building the format was refused");
        assertNamed(List.of(HubVectorsTest.building("b", false, f, null, List.of("VARIANTS EMPTY"))),
                "b: validate reported");
    }

    /** The options a format answers are held to the case's, as given to the builder, and empty where none is. */
    @Test
    void theOptionsAFormatAnswersAreHeldToTheCases() {
        Map<String, Object> options = Map.of("variants", List.of("IETF", "IETF"), "versions",
                List.of(BigInteger.valueOf(7), BigInteger.valueOf(4)));
        Case c = accepted(options, TEXT);
        UuidFormat given = UuidFormat.builder().variants(UuidVariant.IETF, UuidVariant.IETF).versions(7, 4).build();
        assertEquals(List.of(), accessors(c, given));
        List<String> none = accessors(c, UuidFormat.STANDARD);
        assertNamed(none, "o: variants()");
        assertNamed(none, "o: versions()");
        assertEquals(1, accessors(c, UuidFormat.builder().variants(UuidVariant.IETF).versions(7, 4).build()).size(),
                "a variant named twice, kept once");
        assertEquals(1, accessors(c, UuidFormat.builder().variants(UuidVariant.IETF, UuidVariant.IETF).versions(4, 7)
                .build()).size(), "the versions in another order");
        List<String> some = accessors(accepted(null, TEXT), given);
        assertNamed(some, "o: variants()");
        assertNamed(some, "o: versions()");
        Judgement j = judgement();
        HubVectorsTest.accessors(j, "o: ", c, given);
        assertEquals(List.of("o: variants()", "o: versions()", "o: form()"), List.copyOf(j.asked));
    }

    private static List<String> accessors(Case c, UuidFormat format) {
        Judgement j = judgement();
        HubVectorsTest.accessors(j, "o: ", c, format);
        return j.differences;
    }

    /** The build of a case's format is compared with the case's verdict on its options. */
    @Test
    void theBuildIsHeldToTheVerdictOnTheOptions() {
        Case refuses = new Case("t.6", "uuid", Map.of("variants", List.of()), null, null, null,
                new Refusal(null, null, null, true), null, null);
        Judgement j = judgement();
        HubVectorsTest.judge(refuses, j, new ArrayList<>());
        assertEquals(List.of(), j.differences);
        Case builds = new Case("t.7", "uuid", IETF, null, null, null, new Refusal(null, null, null, true), null, null);
        j = judgement();
        HubVectorsTest.judge(builds, j, new ArrayList<>());
        assertFalse(j.differences.isEmpty(), "a format built where the case refuses its options");
        Case built = accepted(Map.of("variants", List.of()), TEXT);
        j = judgement();
        HubVectorsTest.judge(built, j, new ArrayList<>());
        assertFalse(j.differences.isEmpty(), "a format refused where the case reads a text");
    }

    // The entry point, over a planted suite.

    private static final String README = """
            # A planted suite

            The cases are written to version 3 of the case format.

            <!-- common: begin -->
            <!-- common: end -->

            ## The capabilities

            | Capability | Cases | What |
            |---|---|---|
            | `write_options` | 2 | its write takes no options |
            | `write_reasons` | 1 | its write's refusal carries no reason |
            | `count` | 0 | its length refusal carries no count |
            """;

    private static final String ACCEPTED = "{\"id\": \"fam.1\", \"format\": \"uuid\", \"input\": \"" + TEXT
            + "\", \"accepted\": {\"octets\": \"0123456789ab4def8123456789abcdef\", \"variant\": \"IETF\","
            + " \"version\": 4}, \"written\": \"" + TEXT + "\"}";
    private static final String WRITTEN = "{\"id\": \"fam.2\", \"format\": \"uuid\", \"options\": {\"variants\":"
            + " [\"IETF\"]}, \"value\": {\"octets\": \"0123456789ab4def8123456789abcdef\"}, \"written\": \"" + TEXT
            + "\"}";
    private static final String REFUSED = "{\"id\": \"fam.3\", \"format\": \"uuid\", \"options\": {\"variants\":"
            + " [\"NCS_COMPATIBLE\"]}, \"value\": {\"octets\": \"0123456789ab4def8123456789abcdef\"}, \"refused\":"
            + " {\"constraint\": \"variants\"}}";
    private static final String AGAIN = "{\"id\": \"fam.4\", \"format\": \"uuid\", \"options\": {\"versions\": [7]},"
            + " \"input\": \"" + TEXT + "\", \"refused\": {\"constraint\": \"versions\"}}";
    private static final String SHORT = "{\"id\": \"fam.5\", \"format\": \"uuid\", \"input\": \"0\", \"refused\":"
            + " {\"reason\": \"LENGTH\", \"index\": 1}}";

    private static Path suite(Path dir, String... cases) throws IOException {
        Files.writeString(dir.resolve("README.md"), README, StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("fam.json"), "{\"family\": \"fam\", \"about\": \"A test.\", \"cases\": [\n"
                + String.join(",\n", cases) + "\n]}\n", StandardCharsets.US_ASCII);
        return dir;
    }

    /** The name of each test of the entry point that fails, over the planted suite. */
    private static List<String> failing(Path cases, Counts counts, Map<Shape, Integer> shapes) {
        List<String> failing = new ArrayList<>();
        for (DynamicTest test : HubVectorsTest.suite(cases, counts, shapes)) {
            try {
                test.getExecutable().execute();
            } catch (Throwable e) {
                failing.add(test.getDisplayName());
            }
        }
        return failing;
    }

    private static final Map<Shape, Integer> PLANTED = HubVectorsTest.shapes(0, 2, 1, 1, 1);

    /** A case that fails fails its file's test, and the totals'. */
    private static final List<String> FAILED = List.of("fam.json", "ltr8-uuid's suite");

    /**
     * The entry point judges every case through the wrapper and holds its tallies: the planted suite passes with its
     * own figures, and fails with any other, with a wrong answer in a case, and with a case lost.
     */
    @Test
    void theEntryPointJudgesThroughTheWrapperAndHoldsItsTallies(@TempDir Path dir) throws IOException {
        Path cases = suite(dir, ACCEPTED, WRITTEN, REFUSED, AGAIN, SHORT);
        Counts five = new Counts(5, Map.of());
        assertEquals(List.of(), failing(cases, five, PLANTED));
        assertEquals(List.of("the cases the wrapper judged, and their shapes"),
                failing(cases, five, HubVectorsTest.shapes(0, 2, 1, 0, 2)), "a shape miscounted");
        assertEquals(List.of("the cases the wrapper judged, and their shapes",
                "the order of the UUIDs the suite accepts"), failing(cases, five, HubVectorsTest.shapes(0, 2, 2, 1, 1)),
                "the accepted miscounted");
        assertEquals(List.of("ltr8-uuid's suite", "the cases the wrapper judged, and their shapes"),
                failing(cases, new Counts(4, Map.of()), PLANTED), "the cases run miscounted");
        assertEquals(FAILED, failing(suite(dir, ACCEPTED.replace("\"written\": \"0123", "\"written\":"
                + " \"1123"), WRITTEN, REFUSED, AGAIN, SHORT), five, PLANTED), "another text written");
        assertEquals(FAILED, failing(suite(dir, ACCEPTED, WRITTEN.replace("IETF", "NCS_COMPATIBLE"),
                REFUSED, AGAIN, SHORT), five, PLANTED), "a written value refused");
        assertEquals(FAILED, failing(suite(dir, ACCEPTED, WRITTEN, REFUSED.replace("[\"NCS_COMPATIBLE\"]}",
                "[\"NCS_COMPATIBLE\", \"IETF\"], \"versions\": [7]}"), AGAIN, SHORT), five, PLANTED), "another constraint");
        assertEquals(FAILED, failing(suite(dir, ACCEPTED, WRITTEN, REFUSED, AGAIN.replace("[7]", "[4]"),
                SHORT), five, PLANTED), "a text refused that is accepted");
    }
}
