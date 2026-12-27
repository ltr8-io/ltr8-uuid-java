package io.ltr8.vectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The suite's entry point over a planted suite: that it calls each check of the whole suite, and not only that each
 * check, called alone, holds. Each planted fault fails the run, and the suite as planted passes.
 */
class HubSuiteEntryTest {

    private static final Map<String, HubSuite.Format> FORMATS = Map.of("uuid", new HubSuite.Format(
            Set.of("variants"), Map.of("DIGIT", true, "LENGTH", true), Set.of("variants")).writer(Set.of(), Set.of()));

    private static final String README = """
            # A planted suite

            The cases are written to version %d of the case format.

            <!-- common: begin -->
            <!-- common: end -->

            ## The capabilities

            | Capability | Cases | What |
            |---|---|---|
            | `octets` | %d | its read takes no octets |
            | `write_reasons` | 0 | its write's refusal carries no reason |
            | `count` | 0 | its length refusal carries no count |
            """;

    private static final String OCTETS = "{\"id\": \"fam.1\", \"format\": \"uuid\", \"octets\": \"30ff\", \"refused\":"
            + " {\"reason\": \"DIGIT\", \"index\": 1}}";

    private static Path suite(Path dir, int version, int octets, String... cases) throws IOException {
        Files.writeString(dir.resolve("README.md"), README.formatted(version, octets), StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("fam.json"), "{\"family\": \"fam\", \"about\": \"A test.\", \"cases\": [\n"
                + String.join(",\n", cases) + "\n]}\n", StandardCharsets.US_ASCII);
        return dir;
    }

    /** The failure of each test the entry point makes, in order, null where it passes. */
    private static List<String> run(Path cases, Set<String> lacks, HubSuite.Counts counts, HubSuite.Judge judge) {
        List<String> failures = new ArrayList<>();
        for (DynamicTest test : HubSuite.tests(cases, "planted", FORMATS, c -> List.of(), lacks, counts, judge)) {
            try {
                test.getExecutable().execute();
                failures.add(null);
            } catch (Throwable e) {
                failures.add(test.getDisplayName() + ": " + e.getMessage());
            }
        }
        return failures;
    }

    private static List<String> run(Path cases) {
        return run(cases, Set.of(), new HubSuite.Counts(1, Map.of()), c -> List.of());
    }

    private static final List<String> PASSING = java.util.Arrays.asList(null, null);

    private static void failsWith(List<String> failures, String words) {
        assertTrue(failures.stream().anyMatch(f -> f != null && f.contains(words)), words + " in " + failures);
    }

    @Test
    void theEntryPointHoldsTheReadmesCapabilitiesToTheMarks(@TempDir Path dir) throws IOException {
        assertEquals(PASSING, run(suite(dir, 3, 1, OCTETS)));
        failsWith(run(suite(dir, 3, 5, OCTETS)), "the README's capabilities say octets marks 5 cases");
        failsWith(run(suite(dir, 3, 0, OCTETS)), "the README's capabilities say octets marks 0 cases");
    }

    /** The entry point reads version 3 alone, and of a suite of another version judges no case. */
    @Test
    void theEntryPointRefusesASuiteOfAnotherVersion(@TempDir Path dir) throws IOException {
        List<String> failures = run(suite(dir, 2, 1, OCTETS));
        assertEquals(1, failures.size(), "no case of it is judged");
        failsWith(failures, "it is written to version 2 of the case format; this reader reads version 3");
    }

    /** The entry point holds the cases run to the figure at the pin, and a declaration to a case it marks. */
    @Test
    void theEntryPointHoldsTheCountsAndTheDeclarations(@TempDir Path dir) throws IOException {
        Path cases = suite(dir, 3, 1, OCTETS);
        failsWith(run(cases, Set.of(), new HubSuite.Counts(2, Map.of()), c -> List.of()),
                "the suite at the pin comes to");
        failsWith(run(cases, Set.of("lone_surrogates"), new HubSuite.Counts(1, Map.of()), c -> List.of()),
                "which marks no case of the suite");
        assertEquals(PASSING, run(cases, Set.of("write_reasons", "count"), new HubSuite.Counts(1, Map.of()),
                c -> List.of()), "a capability of an answer skips nothing and marks no case it must");
        assertEquals(PASSING.subList(0, 1), run(cases, Set.of("octets"), new HubSuite.Counts(0, Map.of("octets", 1)),
                c -> List.of("judged a case its port declares it cannot ask")).subList(0, 1),
                "a case a declaration marks is skipped, and its file passes");
    }

    /** A case's difference, a fault of a case and a skip no declaration covers each fail the run. */
    @Test
    void theEntryPointFailsACaseAndAFault(@TempDir Path dir) throws IOException {
        Path cases = suite(dir, 3, 1, OCTETS);
        failsWith(run(cases, Set.of(), new HubSuite.Counts(1, Map.of()), c -> List.of("a difference")),
                "fam.1: a difference");
        failsWith(run(cases, Set.of(), new HubSuite.Counts(1, Map.of()), c -> {
            throw new HubSuite.Skip("octets");
        }), "skipped for want of octets");
        failsWith(run(suite(dir, 3, 1, OCTETS.replace("\"index\": 1}", "\"index\": 1, \"count\": 2}"))),
                "holds a count beside no constraint that bounds a length");
    }
}
