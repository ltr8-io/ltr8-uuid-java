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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * A configured {@link UuidFormat}: its options, the order they are judged in, what each refuses, and the forms that do
 * not throw agreeing with {@link UuidFormat#readUuid}.
 */
class ConfigurableFormatTest {

    private static final String NIL = "00000000-0000-0000-0000-000000000000";
    private static final String MAX = "ffffffff-ffff-ffff-ffff-ffffffffffff";
    private static final String V1 = "c232ab00-9414-11ec-b3c8-9f6bdeced846";
    private static final String V4 = "919108f7-52d1-4320-9bac-f847db4148a8";
    private static final String V6 = "1ec9414c-232a-6b00-b3c8-9f6bdeced846";
    private static final String V7 = "017f22e2-79b0-7cc3-98c4-dc0c0c07398f";
    /** Version digit 4 in each of the three other variants, where it is no version. */
    private static final String NCS = "919108f7-52d1-4320-1bac-f847db4148a8";
    private static final String MICROSOFT = "919108f7-52d1-4320-cbac-f847db4148a8";
    private static final String RESERVED = "919108f7-52d1-4320-ebac-f847db4148a8";
    /** Version 15, which RFC 9562 gives no meaning, in the IETF variant. */
    private static final String V15 = "919108f7-52d1-f320-9bac-f847db4148a8";

    private static final List<String> UUIDS = List.of(NIL, MAX, V1, V4, V6, V7, NCS, MICROSOFT, RESERVED, V15);

    private static final UuidFormat IETF = UuidFormat.builder().variants(UuidVariant.IETF).build();
    private static final UuidFormat TIME_BASED = UuidFormat.builder().versions(1, 6, 7).build();
    private static final UuidFormat V7_ONLY = UuidFormat.builder().versions(7).build();
    private static final UuidFormat MICROSOFT_ONLY =
            UuidFormat.builder().variants(UuidVariant.MICROSOFT_COMPATIBLE).build();

    /** A builder of {@code format}'s options, to give other refusals with them. */
    static UuidFormat.Builder options(UuidFormat format) {
        UuidFormat.Builder options = UuidFormat.builder().form(format.form());
        format.variants().ifPresent(options::variants);
        format.versions().ifPresent(options::versions);
        return options;
    }

    /**
     * The constraint a write of {@code uuid} is refused for, through the library's own write refusal, or empty where it
     * is written; and {@link UuidFormat#isWritable} of the UUID and of its halves agrees.
     */
    static Optional<Constraint> refusedFor(UuidFormat format, UUID uuid) {
        boolean writable = format.isWritable(uuid);
        assertEquals(writable, format.isWritable(uuid.getMostSignificantBits(), uuid.getLeastSignificantBits()));
        try {
            options(format).build().write(new StringBuilder(), uuid);
            assertTrue(writable, () -> "isWritable is false of " + uuid + ", which is written");
            return Optional.empty();
        } catch (UuidConstraintException e) {
            assertFalse(writable, () -> "isWritable is true of " + uuid + ", which is refused");
            return Optional.of(e.constraint());
        }
    }

    /** What a developer writes, and the verdict on each UUID: null where it is admitted. */
    static Stream<Arguments> verdicts() {
        Constraint variant = Constraint.VARIANTS;
        Constraint version = Constraint.VERSIONS;
        return Stream.of(
                arguments("any", UuidFormat.STANDARD, new Constraint[] {null, null, null, null, null, null, null, null,
                        null, null}),
                arguments("variants(IETF)", IETF, new Constraint[] {variant, variant, null, null, null, null,
                        variant, variant, variant, null}),
                arguments("versions(1, 6, 7)", TIME_BASED, new Constraint[] {version, version, null, version, null,
                        null, version, version, version, version}),
                arguments("versions(7)", V7_ONLY, new Constraint[] {version, version, version, version, version,
                        null, version, version, version, version}),
                arguments("variants(MICROSOFT_COMPATIBLE)", MICROSOFT_ONLY, new Constraint[] {variant, variant,
                        variant, variant, variant, variant, variant, null, variant, variant}));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("verdicts")
    void eachFormatAdmitsAndRefusesAsWritten(String written, UuidFormat format, Constraint[] verdicts) {
        List<String> expected = new ArrayList<>();
        List<String> actual = new ArrayList<>();
        for (int i = 0; i < UUIDS.size(); i++) {
            String text = UUIDS.get(i);
            expected.add(text + " " + verdicts[i]);
            actual.add(text + " " + verdict(format, text));
        }
        assertEquals(expected, actual);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("verdicts")
    void violationJudgesAValueAsParseJudgesItsText(String written, UuidFormat format, Constraint[] verdicts) {
        for (int i = 0; i < UUIDS.size(); i++) {
            assertEquals(Optional.ofNullable(verdicts[i]),
                    refusedFor(format, UuidFormat.STANDARD.readUuid(UUIDS.get(i))), UUIDS.get(i));
        }
    }

    @Test
    void theVariantIsJudgedBeforeTheVersion() {
        UuidFormat format = UuidFormat.builder().variants(UuidVariant.IETF, UuidVariant.NCS_COMPATIBLE).versions(7).build();
        assertEquals(Optional.of(Constraint.VARIANTS), refusedFor(format, UuidFormat.STANDARD.readUuid(MICROSOFT)));
        assertEquals(Optional.of(Constraint.VERSIONS), refusedFor(format, UuidFormat.STANDARD.readUuid(NCS)),
                "variants admits it");
        assertEquals(Optional.of(Constraint.VERSIONS), refusedFor(format, UuidFormat.STANDARD.readUuid(V4)));
        assertEquals(Optional.empty(), refusedFor(format, UuidFormat.STANDARD.readUuid(V7)));
    }

    @Test
    void versionsIsWhatRefusesEveryOtherVariantWhetherOrNotVariantsIsSet() {
        UuidFormat withVariants = UuidFormat.builder().variants(UuidVariant.values()).versions(4).build();
        for (String text : List.of(NIL, MAX, NCS, MICROSOFT, RESERVED)) {
            assertEquals(Optional.of(Constraint.VERSIONS), refusedFor(V7_ONLY, UuidFormat.STANDARD.readUuid(text)), text);
            assertEquals(Optional.of(Constraint.VERSIONS), refusedFor(withVariants,
                    UuidFormat.STANDARD.readUuid(text)), text);
        }
        assertTrue(withVariants.isValid(V4));
    }

    @Test
    void anEmptyListAdmitsNoUuidAndBuildsNoFormat() {
        assertEquals("variants is empty, so the format would admit nothing",
                assertThrows(IllegalArgumentException.class, () -> UuidFormat.builder().variants(List.of()).build())
                        .getMessage());
        assertEquals("versions is empty, so the format would admit nothing",
                assertThrows(IllegalArgumentException.class, () -> UuidFormat.builder().versions().build()).getMessage());
        assertThrows(IllegalArgumentException.class, () -> UuidFormat.builder().variants().build());
        assertThrows(IllegalArgumentException.class, () -> UuidFormat.builder().versions(List.of()).build());
    }

    @Test
    void anOptionGivenTwiceIsTheSecond() {
        UuidFormat format = UuidFormat.builder().versions(4).versions(7).variants(UuidVariant.NCS_COMPATIBLE)
                .variants(UuidVariant.IETF).build();
        assertEquals(Optional.of(List.of(7L)), format.versions());
        assertEquals(Optional.of(List.of(UuidVariant.IETF)), format.variants());
    }

    @Test
    void theAccessorsAnswerTheOptionsAsGivenEmptyWhereUnsetAndUnmodifiable() {
        assertEquals(Optional.of(List.of(1L, 6L, 7L)), TIME_BASED.versions());
        assertEquals(Optional.empty(), TIME_BASED.variants(), "unset, and not an empty list standing for unset");
        assertEquals(Optional.of(List.of(UuidVariant.IETF)), IETF.variants());
        assertEquals(Optional.empty(), IETF.versions());
        assertEquals(Optional.of(List.of(7L, 1L, 7L)), UuidFormat.builder().versions(List.of(7L, 1L, 7L)).build()
                .versions());
        assertThrows(UnsupportedOperationException.class, () -> TIME_BASED.versions().orElseThrow().add(4L));
        assertThrows(UnsupportedOperationException.class, () -> IETF.variants().orElseThrow().clear());
    }

    @Test
    void theOptionsAreCopiedWhenGiven() {
        List<Long> versions = new ArrayList<>(List.of(4L));
        UuidFormat.Builder builder = UuidFormat.builder().versions(versions);
        versions.add(7L);
        UuidFormat format = builder.build();
        assertEquals(Optional.of(List.of(4L)), format.versions());
        assertFalse(format.isValid(V7));

        List<UuidVariant> variants = new ArrayList<>(List.of(UuidVariant.MICROSOFT_COMPATIBLE));
        builder = UuidFormat.builder().variants(variants);
        variants.add(UuidVariant.IETF);
        format = builder.build();
        assertEquals(Optional.of(List.of(UuidVariant.MICROSOFT_COMPATIBLE)), format.variants());
        assertFalse(format.isValid(V7));
    }

    @Test
    void standardIsAFormatWithNoOptionSet() {
        assertEquals(Optional.empty(), UuidFormat.STANDARD.variants());
        assertEquals(Optional.empty(), UuidFormat.STANDARD.versions());
        for (String text : UUIDS) {
            assertEquals(UuidFormat.builder().build().readUuid(text), UuidFormat.STANDARD.readUuid(text));
        }
    }

    @Test
    void aVersionOutsideTheFieldIsRefusedNamingTheOption() {
        for (int version : new int[] {-1, 16, 99}) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> UuidFormat.builder().versions(4, version).build());
            assertEquals("versions holds " + version + ", outside 0-15, the versions a UUID can have",
                    e.getMessage());
        }
        assertTrue(UuidFormat.builder().versions(0, 15).build().isValid("919108f7-52d1-0320-9bac-f847db4148a8"));
    }

    @Test
    void versionsWithVariantsThatLackIetfAreRefusedNamingBothOptions() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> UuidFormat.builder().variants(UuidVariant.NCS_COMPATIBLE).versions(4).build());
        assertEquals("versions is set and variants [NCS_COMPATIBLE] does not hold IETF, the only variant in which a "
                + "UUID has a version, so the format would admit nothing", e.getMessage());
    }

    @Test
    void aNullOptionIsRefusedWhenGiven() {
        assertThrows(NullPointerException.class, () -> UuidFormat.builder().variants((List<UuidVariant>) null));
        assertThrows(NullPointerException.class, () -> UuidFormat.builder().variants(UuidVariant.IETF, null));
        assertThrows(NullPointerException.class, () -> UuidFormat.builder().variants((UuidVariant[]) null));
        assertThrows(NullPointerException.class, () -> UuidFormat.builder().versions((List<Long>) null));
        assertThrows(NullPointerException.class, () -> UuidFormat.builder().versions((long[]) null));
        assertThrows(NullPointerException.class, () -> UuidFormat.builder().versions(Arrays.asList(4L, null)));
        assertEquals("uuid", assertThrows(NullPointerException.class, () -> IETF.isWritable((UUID) null))
                .getMessage());
        assertEquals("text", assertThrows(NullPointerException.class, () -> IETF.isWritable((CharSequence) null))
                .getMessage());
        assertEquals("text", assertThrows(NullPointerException.class, () -> IETF.readUuid(null)).getMessage());
        assertEquals("text", assertThrows(NullPointerException.class, () -> IETF.tryReadUuid(null)).getMessage());
        assertEquals("text", assertThrows(NullPointerException.class, () -> IETF.isValid(null)).getMessage());
    }

    @Test
    void aRefusalCarriesTheConstraintAndNothingOfTheUuid() {
        UuidConstraintException variant = assertThrows(UuidConstraintException.class, () -> IETF.readUuid(NIL));
        assertEquals(Constraint.VARIANTS, variant.constraint());
        assertEquals("expected a UUID of a variant the format admits", variant.getMessage());
        UuidConstraintException versionless = assertThrows(UuidConstraintException.class, () -> V7_ONLY.readUuid(NIL));
        assertEquals(Constraint.VERSIONS, versionless.constraint());
        assertEquals("expected a UUID of a version the format admits", versionless.getMessage());
        UuidConstraintException version = assertThrows(UuidConstraintException.class,
                () -> V7_ONLY.readUuid(V4.toUpperCase()));
        assertEquals(Constraint.VERSIONS, version.constraint());
        assertEquals("expected a UUID of a version the format admits", version.getMessage());
        assertTrue(version instanceof IllegalArgumentException);
    }

    @Test
    void textNotOfTheFormIsASyntaxRefusalWhateverTheOptions() {
        UuidSyntaxException e = assertThrows(UuidSyntaxException.class, () -> V7_ONLY.readUuid("1-2-3-4-5"));
        assertEquals(UuidSyntaxException.Reason.DIGIT + " 1", e.reason() + " " + e.index());
    }

    /** The texts the non-throwing forms are held to {@code parse} over: each kind of refusal and of acceptance. */
    static Stream<String> texts() {
        return Stream.concat(UUIDS.stream(), ParseTest.refusals().map(arguments -> (String) arguments.get()[0]));
    }

    /** {@link UuidFormat#STANDARD}'s forms first, then each configured format's. */
    static Stream<Arguments> textsAndFormats() {
        return texts().flatMap(text -> Stream.concat(Stream.of(arguments(text, null)),
                verdicts().map(verdict -> arguments(text, verdict.get()[1]))));
    }

    @ParameterizedTest
    @MethodSource("textsAndFormats")
    void theFormsThatDoNotThrowAgreeWithParse(String text, UuidFormat format) {
        Optional<UUID> parsed = parsed(format, text, 0, text.length());
        String buffer = "{" + text + "}";
        int to = text.length() + 1;
        if (format == null) {
            assertEquals(parsed, UuidFormat.STANDARD.tryReadUuid(text));
            assertEquals(parsed.isPresent(), UuidFormat.STANDARD.isValid(text));
            assertEquals(parsed, UuidFormat.STANDARD.tryReadUuid(buffer, 1, to));
            assertEquals(parsed.isPresent(), UuidFormat.STANDARD.isValid(buffer, 1, to));
            assertEquals(parsed, parsed(null, buffer, 1, to));
        } else {
            assertEquals(parsed, format.tryReadUuid(text));
            assertEquals(parsed.isPresent(), format.isValid(text));
            assertEquals(parsed, format.tryReadUuid(buffer, 1, to));
            assertEquals(parsed.isPresent(), format.isValid(buffer, 1, to));
            assertEquals(parsed, parsed(format, buffer, 1, to));
        }
    }

    @Test
    void aRangeOutsideTheTextIsRefusedAtEntryByEveryForm() {
        assertThrows(IndexOutOfBoundsException.class, () -> UuidFormat.STANDARD.tryReadUuid(V4, 3, 2));
        assertThrows(IndexOutOfBoundsException.class, () -> UuidFormat.STANDARD.isValid(V4, 0, V4.length() + 1));
        assertThrows(IndexOutOfBoundsException.class, () -> IETF.readUuid(V4, -1, 35));
        assertThrows(IndexOutOfBoundsException.class, () -> IETF.tryReadUuid(V4, 3, 2));
        assertThrows(IndexOutOfBoundsException.class, () -> IETF.isValid(V4, 0, V4.length() + 1));
        assertEquals("text", assertThrows(NullPointerException.class,
                () -> UuidFormat.STANDARD.tryReadUuid((CharSequence) null, 0, 0)).getMessage());
        assertEquals("text", assertThrows(NullPointerException.class,
                () -> UuidFormat.STANDARD.tryReadUuid((byte[]) null, 0, 0)).getMessage());
        assertEquals("text", assertThrows(NullPointerException.class, () -> UuidFormat.STANDARD.isValid(null)).getMessage());
    }

    /** What the throwing form answers, as the non-throwing forms would: empty for either refusal. */
    private static Optional<UUID> parsed(UuidFormat format, CharSequence text, int from, int to) {
        try {
            return Optional.of(format == null ? UuidFormat.STANDARD.readUuid(text, from, to) : format.readUuid(text,
                    from, to));
        } catch (UuidParserException e) {
            return Optional.empty();
        }
    }

    private static Constraint verdict(UuidFormat format, String text) {
        try {
            assertEquals(UuidFormat.STANDARD.readUuid(text), format.readUuid(text));
            return null;
        } catch (UuidConstraintException e) {
            return e.constraint();
        }
    }
}
