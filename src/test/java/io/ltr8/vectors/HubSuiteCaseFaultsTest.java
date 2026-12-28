package io.ltr8.vectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The reader's faults of a case, judged by planted files: what it must find before any port is asked the case. The
 * format {@code uuid} is this library's; {@code bounded} is a format of a length and a writer's reason, which this
 * library has not, so that the reader's reading of a {@code count} and of a writer's reason is held all the same.
 */
class HubSuiteCaseFaultsTest {

    private static final Map<String, HubSuite.Format> FORMATS = Map.of(
            "uuid", new HubSuite.Format(Set.of("variants", "versions"), Map.of("DIGIT", true, "LENGTH", true),
                    Set.of("variants", "versions")).writer(Set.of(), Set.of()),
            "bounded", new HubSuite.Format(Set.of("max_length"), Map.of("DIGIT", true), Set.of("max_length"))
                    .writer(Set.of("YEAR"), Set.of()));

    /** The faults of a file of one case, of the keys after its id. */
    private static List<String> faults(Path dir, String keys) throws IOException {
        Path file = dir.resolve("fam.json");
        Files.writeString(file, "{\"family\": \"fam\", \"about\": \"A test.\", \"cases\": [\n"
                + "{\"id\": \"fam.1\", " + keys + "}\n"
                + "]}\n", StandardCharsets.US_ASCII);
        return HubSuite.read(file, FORMATS, c -> List.of(), new HashMap<>()).faults();
    }

    private static final String VALUE = "\"format\": \"uuid\", \"options\": {\"variants\": [\"NCS_COMPATIBLE\"]},"
            + " \"value\": {\"octets\": \"0123456789ab4def8123456789abcdef\"}, \"refused\": ";

    /**
     * A count beside a constraint of this library, which bounds no length, is a fault: no case of its suite holds one.
     * Of a format with a length, a count is read beside its refusal for the length alone, and always there.
     */
    @Test
    void aCountIsAFaultBesideEveryConstraintOfThisLibrary(@TempDir Path dir) throws IOException {
        assertEquals(List.of(), faults(dir, VALUE + "{\"constraint\": \"variants\"}"));
        assertEquals(1, faults(dir, VALUE + "{\"constraint\": \"variants\", \"count\": 36}").size(),
                "a count beside variants");
        assertEquals(1, faults(dir, "\"format\": \"uuid\", \"input\": \"0\", \"refused\": {\"reason\": \"LENGTH\","
                + " \"index\": 1, \"count\": 1}").size(), "a count beside a reason");
        String bounded = "\"format\": \"bounded\", \"options\": {\"max_length\": 2}, \"input\": \"123\", \"refused\": ";
        assertEquals(List.of(), faults(dir, bounded + "{\"constraint\": \"max_length\", \"count\": 3}"));
        assertEquals(1, faults(dir, bounded + "{\"constraint\": \"max_length\"}").size(), "a length with no count");
        assertEquals(1, faults(dir, bounded + "{\"constraint\": \"max_length\", \"count\": -1}").size(),
                "a negative count");
    }

    /** A writer's reason is no reason of a read: beside a text it is a fault, and beside a value it is read. */
    @Test
    void aWritersReasonIsHeldToAValue(@TempDir Path dir) throws IOException {
        assertEquals(1, faults(dir, "\"format\": \"bounded\", \"input\": \"1\", \"refused\": {\"reason\": \"YEAR\"}")
                .size(), "a writer's reason beside a text read");
        assertEquals(List.of(), faults(dir, "\"format\": \"bounded\", \"value\": \"1\", \"refused\": {\"reason\":"
                + " \"YEAR\"}"));
        assertEquals(1, faults(dir, "\"format\": \"uuid\", \"value\": {\"octets\": \"00\"}, \"refused\":"
                + " {\"reason\": \"YEAR\"}").size(), "a reason of no format of this library");
    }

    /** An index counts the text's code points and its end is its length: an index past it is the case's fault. */
    @Test
    void anIndexPastTheEndOfItsTextIsAFaultOfTheCase(@TempDir Path dir) throws IOException {
        String text = "\"format\": \"uuid\", \"input\": \"0\\ud83d\\ude00\", \"refused\": ";
        assertEquals(List.of(), faults(dir, text + "{\"reason\": \"DIGIT\", \"index\": 2}"));
        List<String> past = faults(dir, text + "{\"reason\": \"DIGIT\", \"index\": 3}");
        assertTrue(past.size() == 1 && past.get(0).contains("past the end of its text"), past.toString());
    }

    /** The marks of version 3: an option beside a value, a value refused, and a count. */
    @Test
    void aValueIsMarkedForItsOptionsAndItsRefusal(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("fam.json");
        Files.writeString(file, "{\"family\": \"fam\", \"about\": \"A test.\", \"cases\": [\n"
                + "{\"id\": \"fam.1\", " + VALUE + "{\"constraint\": \"variants\"}},\n"
                + "{\"id\": \"fam.2\", \"format\": \"uuid\", \"value\": {\"octets\": \"00\"}, \"written\": \"x\"},\n"
                + "{\"id\": \"fam.3\", \"format\": \"bounded\", \"options\": {\"max_length\": 2}, \"input\": \"123\","
                + " \"refused\": {\"constraint\": \"max_length\", \"count\": 3}}\n"
                + "]}\n", StandardCharsets.US_ASCII);
        HubSuite.SuiteFile read = HubSuite.read(file, FORMATS, c -> List.of(), new HashMap<>());
        assertEquals(List.of(), read.faults());
        assertEquals(List.of(List.of("write_options", "write_reasons"), List.of(), List.of("count")),
                read.cases().stream().map(HubSuite.Marked::marks).toList());
    }
}
