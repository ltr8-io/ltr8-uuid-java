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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.uuid.UuidConstraintException.Constraint;
import io.ltr8.uuid.UuidFormat.Form;
import io.ltr8.uuid.UuidFormat.ReadRefusal;
import io.ltr8.uuid.UuidFormat.WriteRefusal;
import io.ltr8.uuid.UuidOptionRefusal.Option;
import io.ltr8.uuid.UuidOptionRefusal.Violation;
import io.ltr8.uuid.UuidSyntaxException.Reason;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The option {@code form}, as the suite cannot state it: the accessor and the constants, a form refused at the making,
 * the format of no option the same as {@link Form#HYPHENATED}, the value and its own text the same under every form, a
 * ranged read's index, what a caller's refusals are handed, the write into octets, and the options judged under a
 * form.
 */
class FormTest {

    private static final UUID RFC = UUID.fromString("f81d4fae-7dec-11d0-a765-00a0c91e6bf6");
    private static final Map<Form, String> TEXTS = Map.of(Form.HYPHENATED, "f81d4fae-7dec-11d0-a765-00a0c91e6bf6",
            Form.COMPACT, "f81d4fae7dec11d0a76500a0c91e6bf6", Form.BRACED, "{f81d4fae-7dec-11d0-a765-00a0c91e6bf6}");

    private static UuidFormat of(Form form) {
        return UuidFormat.builder().form(form).build();
    }

    @Test
    void theAccessorAnswersTheFormInForceAndEachConstantIsOfItsForm() {
        assertEquals(Form.HYPHENATED, UuidFormat.STANDARD.form());
        assertEquals(Form.HYPHENATED, UuidFormat.builder().build().form());
        assertEquals(Form.HYPHENATED, UuidFormat.builder().versions(4).build().form());
        assertEquals(Form.COMPACT, UuidFormat.COMPACT.form());
        assertEquals(Form.BRACED, UuidFormat.BRACED.form());
        for (Form form : Form.values()) {
            assertEquals(form, of(form).form());
            assertEquals(form, UuidFormat.builder().form(Form.COMPACT).form(form).build().form(), "the second given");
        }
        for (UuidFormat constant : List.of(UuidFormat.STANDARD, UuidFormat.COMPACT, UuidFormat.BRACED)) {
            assertEquals(Optional.empty(), constant.variants());
            assertEquals(Optional.empty(), constant.versions());
        }
    }

    @Test
    void aNullFormIsRefusedAtTheBuilderNamingItAndTheBuilderKeepsItsForm() {
        UuidFormat.Builder builder = UuidFormat.builder().form(Form.BRACED);
        NullPointerException e = assertThrows(NullPointerException.class, () -> builder.form(null));
        assertEquals("form", e.getMessage());
        assertEquals(Form.BRACED, builder.build().form());
    }

    @Test
    void aFormatBuiltKeepsItsFormWhenItsBuilderIsGivenAnother() {
        UuidFormat.Builder builder = UuidFormat.builder().form(Form.COMPACT);
        UuidFormat compact = builder.build();
        builder.form(Form.BRACED);
        assertEquals(Form.COMPACT, compact.form());
        assertEquals(Form.BRACED, builder.build().form());
    }

    /** Every form admits every UUID, so no form makes a conflict, and the options are judged as they are without one. */
    @Test
    void validateAndBuildJudgeTheOtherOptionsAsTheyDoUnderEveryForm() {
        for (Form form : Form.values()) {
            List<String> reported = new ArrayList<>();
            UuidFormat.builder().form(form).variants(UuidVariant.IETF).versions(4, 7)
                    .validate((option, violation, other, value) -> reported.add(option + " " + violation));
            assertEquals(List.of(), reported, form::name);
            UuidFormat.builder().form(form).variants(List.of()).versions(16)
                    .validate((option, violation, other, value) -> reported.add(option + " " + violation + " " + value));
            assertEquals(List.of("VARIANTS EMPTY 0", "VERSIONS OUT_OF_RANGE 16"), reported, form::name);
            reported.clear();
            UuidFormat.builder().form(form).variants(UuidVariant.MICROSOFT_COMPATIBLE).versions(4)
                    .validate((option, violation, other, value) -> reported.add(option + " " + violation + " " + other));
            assertEquals(List.of(Option.VERSIONS + " " + Violation.CONFLICT + " " + Option.VARIANTS), reported);
            assertThrows(IllegalArgumentException.class, () -> UuidFormat.builder().form(form).versions().build());
        }
    }

    /**
     * The format of no option, the format given {@link Form#HYPHENATED} and {@link UuidFormat#STANDARD} answer every
     * text alike: the value, or the same reason and index.
     */
    @Test
    void theFormatOfNoOptionIsTheHyphenatedOne() {
        UuidFormat given = of(Form.HYPHENATED);
        UuidFormat none = UuidFormat.builder().build();
        Random random = new Random(62);
        List<String> texts = new ArrayList<>(TEXTS.values());
        String alphabet = "0123456789abcdefABCDEF-{}g ";
        for (int n = 0; n < 20_000; n++) {
            StringBuilder text = new StringBuilder(n % 2 == 0 ? new UUID(random.nextLong(), random.nextLong())
                    .toString() : "");
            if (n % 2 == 0) {
                text.setCharAt(random.nextInt(36), alphabet.charAt(random.nextInt(alphabet.length())));
            } else {
                for (int length = random.nextInt(40); length > 0; length--) {
                    text.append(alphabet.charAt(random.nextInt(alphabet.length())));
                }
            }
            texts.add(text.toString());
        }
        for (String text : texts) {
            String expected = answer(UuidFormat.STANDARD, text);
            assertEquals(expected, answer(given, text), text);
            assertEquals(expected, answer(none, text), text);
        }
    }

    private static String answer(UuidFormat format, String text) {
        try {
            return "value " + format.readUuid(text);
        } catch (UuidSyntaxException e) {
            return e.reason() + " at " + e.index();
        }
    }

    @Test
    void eachFormReadsToTheSameValueWhoseOwnTextIsTheJdksAndWritesItsOwnForm() {
        for (Form form : Form.values()) {
            UuidFormat format = of(form);
            String text = TEXTS.get(form);
            UUID read = format.readUuid(text);
            assertEquals(RFC, read);
            assertEquals("f81d4fae-7dec-11d0-a765-00a0c91e6bf6", read.toString(), "the value's own text");
            assertEquals(RFC, format.readUuid(text.toUpperCase()), "a digit in upper case");
            StringBuilder sink = new StringBuilder("x");
            format.write(sink, read);
            assertEquals("x" + text, sink.toString());
            sink.setLength(1);
            format.write(sink, RFC.getMostSignificantBits(), RFC.getLeastSignificantBits());
            assertEquals("x" + text, sink.toString());
            sink.setLength(1);
            format.write(sink, text.toUpperCase());
            assertEquals("x" + text.toUpperCase(), sink.toString(), "a text written as given");
            assertEquals(text.toUpperCase(), format.readString(text.toUpperCase()));
        }
    }

    /** Each form reads its own text alone. */
    @Test
    void eachFormRefusesTheTextOfEachOther() {
        assertRefused(UuidFormat.STANDARD, TEXTS.get(Form.COMPACT), Reason.SEPARATOR, 8);
        assertRefused(UuidFormat.STANDARD, TEXTS.get(Form.BRACED), Reason.DIGIT, 0);
        assertRefused(UuidFormat.COMPACT, TEXTS.get(Form.HYPHENATED), Reason.DIGIT, 8);
        assertRefused(UuidFormat.COMPACT, TEXTS.get(Form.BRACED), Reason.DIGIT, 0);
        assertRefused(UuidFormat.BRACED, TEXTS.get(Form.HYPHENATED), Reason.SEPARATOR, 0);
        assertRefused(UuidFormat.BRACED, TEXTS.get(Form.COMPACT), Reason.SEPARATOR, 0);
        assertRefused(UuidFormat.BRACED, "{f81d4fae-7dec-11d0-a765-00a0c91e6bf6", Reason.LENGTH, 37);
        assertRefused(UuidFormat.BRACED, "{f81d4fae-7dec-11d0-a765-00a0c91e6bf60}", Reason.SEPARATOR, 37);
        assertRefused(UuidFormat.BRACED, "{f81d4fae-7dec-11d0-a765-00a0c91e6bf}", Reason.DIGIT, 36);
        assertRefused(UuidFormat.BRACED, "{f81d4fae{7dec-11d0-a765-00a0c91e6bf6}", Reason.SEPARATOR, 9);
        assertRefused(UuidFormat.BRACED, "{f81d4fae-7dec-11d0-a765-00a0c91e6bf6}}", Reason.LENGTH, 38);
        assertRefused(UuidFormat.COMPACT, "f81d4fae7dec11d0a76500a0c91e6bf60", Reason.LENGTH, 32);
        for (UuidFormat format : List.of(UuidFormat.STANDARD, UuidFormat.COMPACT, UuidFormat.BRACED)) {
            assertFalse(format.isValid("urn:uuid:" + TEXTS.get(Form.HYPHENATED)));
        }
    }

    private static void assertRefused(UuidFormat format, String text, Reason reason, int index) {
        UuidSyntaxException e = assertThrows(UuidSyntaxException.class, () -> format.readUuid(text));
        assertEquals(reason + " at " + index, e.reason() + " at " + e.index(), text);
        assertFalse(format.isValid(text));
        assertFalse(format.isWritable(text));
    }

    /** The library's message names the form's own character and length, and holds nothing of the text. */
    @Test
    void theMessageNamesWhatTheFormHoldsThere() {
        assertEquals("expected '{' at index 0", message(UuidFormat.BRACED, TEXTS.get(Form.HYPHENATED)));
        assertEquals("expected '}' at index 37", message(UuidFormat.BRACED, "{f81d4fae-7dec-11d0-a765-00a0c91e6bf60}"));
        assertEquals("expected '-' at index 9", message(UuidFormat.BRACED, "{f81d4fae07dec-11d0-a765-00a0c91e6bf6}"));
        assertEquals("expected '-' at index 8", message(UuidFormat.STANDARD, TEXTS.get(Form.COMPACT)));
        assertEquals("expected 38 characters, found 37", message(UuidFormat.BRACED, "{" + TEXTS.get(Form.HYPHENATED)));
        assertEquals("expected 32 characters, found 33", message(UuidFormat.COMPACT, TEXTS.get(Form.COMPACT) + "0"));
        assertEquals("expected 36 characters, found 35", message(UuidFormat.STANDARD, TEXTS.get(Form.HYPHENATED)
                .substring(0, 35)));
        String inBuffer = "id=" + TEXTS.get(Form.HYPHENATED) + ";";
        UuidSyntaxException ranged = assertThrows(UuidSyntaxException.class,
                () -> UuidFormat.BRACED.readUuid(inBuffer, 3, 39));
        assertEquals("expected '{' at index 3", ranged.getMessage(), "the place counted from the range's start");
        UuidSyntaxException written = assertThrows(UuidSyntaxException.class,
                () -> UuidFormat.BRACED.write(new StringBuilder(), "{f81d4fae-7dec-11d0-a765-00a0c91e6bf6)"));
        assertEquals("expected '}' at index 37", written.getMessage());
    }

    private static String message(UuidFormat format, String text) {
        return assertThrows(UuidSyntaxException.class, () -> format.readUuid(text)).getMessage();
    }

    /**
     * The refusal a format throws by default, called by a caller with no format: it answers as of the hyphenated
     * form, the messages {@code main} gave before there were forms, and throws nothing of its own.
     */
    @Test
    void theThrowingRefusalsTakeNoFormatAsTheHyphenated() {
        String text = TEXTS.get(Form.HYPHENATED);
        for (Reason reason : Reason.values()) {
            for (int index : new int[] {8, 13, 18, 23, 3, -1}) {
                String expected = hyphenated(reason, index, 36);
                UuidSyntaxException read = (UuidSyntaxException) ReadRefusal.throwing().syntax(text, 0, 36, null,
                        reason, index);
                assertEquals(List.of(reason, index, expected), List.of(read.reason(), read.index(),
                        read.getMessage()), "read " + reason + " at " + index);
                UuidSyntaxException written = (UuidSyntaxException) WriteRefusal.throwing().syntax(text, null, reason,
                        index);
                assertEquals(List.of(reason, index, expected), List.of(written.reason(), written.index(),
                        written.getMessage()), "write " + reason + " at " + index);
            }
        }
        assertEquals("expected 36 characters, found 35", ReadRefusal.throwing().syntax(text, 1, 36, null,
                Reason.LENGTH, 36).getMessage());
        assertTrue(ReadRefusal.throwing().constraint(text, 0, 36, null, Constraint.VERSIONS, UuidVariant.IETF, 1)
                instanceof UuidConstraintException);
        assertTrue(WriteRefusal.throwing().constraint(text, null, Constraint.VARIANTS, UuidVariant.IETF, 1)
                instanceof UuidConstraintException);
    }

    /**
     * A {@link Reason#SEPARATOR} a caller builds at a place where the form holds no character of its own, a digit's
     * place or no place, says the hyphen, as the message did before there were forms; and of the hyphenated form every
     * message is the one {@code main} gave, byte for byte.
     */
    @Test
    void aSeparatorWhereTheFormHoldsNoCharacterSaysTheHyphen() {
        for (Form form : Form.values()) {
            UuidFormat format = of(form);
            String text = TEXTS.get(form);
            for (int index : new int[] {3, 1, 31, -1}) {
                assertEquals("expected '-' at index " + index, ReadRefusal.throwing().syntax(text, 0, text.length(),
                        format, Reason.SEPARATOR, index).getMessage(), form + " read at " + index);
                assertEquals("expected '-' at index " + index, WriteRefusal.throwing().syntax(text, format,
                        Reason.SEPARATOR, index).getMessage(), form + " write at " + index);
            }
            String buffer = "ab" + text;
            assertEquals("expected '-' at index -1", ReadRefusal.throwing().syntax(buffer, 2, buffer.length(),
                    format, Reason.SEPARATOR, -1).getMessage(), form + " ranged at -1");
        }
        String text = TEXTS.get(Form.HYPHENATED);
        for (Reason reason : Reason.values()) {
            for (int index = -1; index <= 37; index++) {
                String expected = hyphenated(reason, index, 35);
                assertEquals(expected, ReadRefusal.throwing().syntax(text.substring(1), 0, 35, UuidFormat.STANDARD,
                        reason, index).getMessage(), "read " + reason + " at " + index);
                assertEquals(expected, WriteRefusal.throwing().syntax(text.substring(1), UuidFormat.STANDARD, reason,
                        index).getMessage(), "write " + reason + " at " + index);
            }
        }
    }

    /** The message {@code main} gave for {@code reason} at {@code index} of a text of {@code length} code points. */
    private static String hyphenated(Reason reason, int index, int length) {
        return switch (reason) {
            case SEPARATOR -> "expected '-' at index " + index;
            case DIGIT -> "expected a hexadecimal digit at index " + index;
            case LENGTH -> "expected 36 characters, found " + length;
        };
    }

    /**
     * A text of the compact or the braced form in octets, of a UUID the variant or the version options refuse, is
     * refused for that constraint by every read and answered as refused by every quiet read, and a caller's refusal is
     * handed the octets, the range, the format and why.
     */
    @Test
    void octetsOfTheOtherFormsAreRefusedForTheirConstraints() {
        for (Form form : new Form[] {Form.COMPACT, Form.BRACED}) {
            byte[] octets = ("id=" + TEXTS.get(form) + ";").getBytes(StandardCharsets.US_ASCII);
            int from = 3;
            int to = 3 + TEXTS.get(form).length();
            Map<Constraint, UuidFormat.Builder> refusing = Map.of(
                    Constraint.VERSIONS, UuidFormat.builder().form(form).versions(4, 7),
                    Constraint.VARIANTS, UuidFormat.builder().form(form).variants(UuidVariant.NCS_COMPATIBLE));
            for (Map.Entry<Constraint, UuidFormat.Builder> entry : refusing.entrySet()) {
                Constraint constraint = entry.getKey();
                UuidFormat format = entry.getValue().build();
                String what = form + " " + constraint;
                assertEquals(constraint, assertThrows(UuidConstraintException.class,
                        () -> format.readUuid(octets, from, to), what).constraint());
                assertEquals(constraint, assertThrows(UuidConstraintException.class,
                        () -> format.readValue(octets, from, to, UUID::new), what).constraint());
                assertEquals(constraint, assertThrows(UuidConstraintException.class,
                        () -> format.readString(octets, from, to), what).constraint());
                assertEquals(Optional.empty(), format.tryReadUuid(octets, from, to), what);
                assertEquals(Optional.empty(), format.tryReadValue(octets, from, to, UUID::new), what);
                assertEquals(Optional.empty(), format.tryReadString(octets, from, to), what);
                assertFalse(format.isValid(octets, from, to), what);
                Handed handed = new Handed();
                UuidFormat handing = entry.getValue().readRefusal(handed).build();
                assertSame(Handed.ANSWER, assertThrows(RuntimeException.class,
                        () -> handing.readUuid(octets, from, to)), what);
                assertEquals(new String(octets, StandardCharsets.US_ASCII), handed.text.toString(), what);
                assertEquals(List.of(from, to), List.of(handed.from, handed.to), what);
                assertSame(handing, handed.format, what);
                assertEquals("constraint " + constraint + " IETF 1", handed.why, what);
                UuidFormat admitting = UuidFormat.builder().form(form).versions(1).variants(UuidVariant.IETF).build();
                assertEquals(RFC, admitting.readUuid(octets, from, to), form + " admitted");
                assertTrue(admitting.isValid(octets, from, to), form + " admitted");
            }
        }
    }

    /** A ranged read counts its index from the start of the buffer, a brace included, of characters and of octets. */
    @Test
    void aRangedReadIndexesTheBufferUnderEachForm() {
        String before = "id=\"";
        String after = "\"-0}";
        for (Form form : Form.values()) {
            UuidFormat format = of(form);
            String text = TEXTS.get(form);
            int first = form == Form.BRACED ? 1 : 0;
            String digit = text.substring(0, first + 2) + "g" + text.substring(first + 3);
            assertRanged(format, before, digit, after, Reason.DIGIT, before.length() + first + 2);
            String shorter = text.substring(0, text.length() - 1);
            assertRanged(format, before, shorter, after, Reason.LENGTH, before.length() + shorter.length());
            assertRanged(format, before, text + "0", after, Reason.LENGTH, before.length() + form.length);
            if (form != Form.COMPACT) {
                String hyphen = text.substring(0, first + 8) + "_" + text.substring(first + 9);
                assertRanged(format, before, hyphen, after, Reason.SEPARATOR, before.length() + first + 8);
            }
            if (form == Form.BRACED) {
                assertRanged(format, before, "(" + text.substring(1), after, Reason.SEPARATOR, before.length());
                assertRanged(format, before, text.substring(0, 37) + ")", after, Reason.SEPARATOR,
                        before.length() + 37);
            }
            String buffer = before + text + after;
            int from = before.length();
            int to = from + text.length();
            assertEquals(RFC, format.readUuid(buffer, from, to));
            assertEquals(text, format.readString(buffer, from, to));
            assertEquals(RFC, format.readUuid(buffer.getBytes(StandardCharsets.US_ASCII), from, to));
        }
    }

    private static void assertRanged(UuidFormat format, String before, String text, String after, Reason reason,
            int index) {
        String buffer = before + text + after;
        int from = before.length();
        int to = from + text.length();
        UuidSyntaxException e = assertThrows(UuidSyntaxException.class, () -> format.readUuid(buffer, from, to));
        assertEquals(reason + " at " + index, e.reason() + " at " + e.index(), format.form() + " " + text);
        byte[] octets = buffer.getBytes(StandardCharsets.US_ASCII);
        e = assertThrows(UuidSyntaxException.class, () -> format.readUuid(octets, from, to));
        assertEquals(reason + " at " + index, e.reason() + " at " + e.index(), format.form() + " octets " + text);
    }

    /** What a caller's read refusal is handed under each form: the very sequence, the range, the format, why. */
    @Test
    void aCallersReadRefusalIsHandedTheTextTheFormatTheReasonAndTheIndex() {
        for (Form form : Form.values()) {
            Handed handed = new Handed();
            UuidFormat format = UuidFormat.builder().form(form).versions(4).readRefusal(handed).build();
            String text = TEXTS.get(form);
            String buffer = "ab" + text + "cd";
            String wrong = "ab" + text.substring(0, text.length() - 2) + "g" + text.substring(text.length() - 1)
                    + "cd";
            assertSame(Handed.ANSWER, assertThrows(RuntimeException.class, () -> format.readUuid(wrong, 2,
                    2 + text.length())));
            assertSame(wrong, handed.text);
            assertEquals(List.of(2, 2 + text.length()), List.of(handed.from, handed.to));
            assertSame(format, handed.format);
            assertEquals("syntax DIGIT at " + (text.length() - 2 + 2), handed.why);
            assertSame(Handed.ANSWER, assertThrows(RuntimeException.class, () -> format.readUuid(buffer, 2,
                    2 + text.length())));
            assertSame(buffer, handed.text);
            assertSame(format, handed.format);
            assertEquals("constraint VERSIONS IETF 1", handed.why);
            assertEquals(RFC, UuidFormat.builder().form(handed.format.form()).build().readUuid(buffer, 2,
                    2 + text.length()), "the text handed, read by a format of the form handed");
        }
    }

    /**
     * What a caller's write refusal is handed under each form: the caller's own text, or of a value the form's
     * lower-case text, with the format, the reason and the index the read gives into it, or the constraint.
     */
    @Test
    void aCallersWriteRefusalIsHandedTheFormsTextTheFormatAndWhy() {
        for (Form form : Form.values()) {
            Handed handed = new Handed();
            UuidFormat format = UuidFormat.builder().form(form).versions(4).writeRefusal(handed).build();
            String text = TEXTS.get(form);
            StringBuilder sink = new StringBuilder("ab");
            assertSame(Handed.ANSWER, assertThrows(RuntimeException.class, () -> format.write(sink, RFC)));
            assertEquals(text, handed.text.toString());
            assertEquals(text.length(), handed.text.length());
            assertEquals(text.substring(1, 5), handed.text.subSequence(1, 5).toString());
            assertSame(format, handed.format);
            assertEquals("constraint VERSIONS IETF 1", handed.why);
            assertEquals("ab", sink.toString());
            byte[] destination = new byte[45];
            assertSame(Handed.ANSWER, assertThrows(RuntimeException.class, () -> format.write(destination, 3,
                    RFC.getMostSignificantBits(), RFC.getLeastSignificantBits())));
            assertEquals(text, handed.text.toString());
            assertArrayEquals(new byte[45], destination);
            String upper = text.toUpperCase();
            assertSame(Handed.ANSWER, assertThrows(RuntimeException.class, () -> format.write(sink, upper)));
            assertSame(upper, handed.text);
            assertEquals("constraint VERSIONS IETF 1", handed.why);
            String wrong = text.substring(0, 3) + "g" + text.substring(4);
            assertSame(Handed.ANSWER, assertThrows(RuntimeException.class, () -> format.write(sink, wrong)));
            assertSame(wrong, handed.text);
            assertSame(format, handed.format);
            assertEquals("syntax DIGIT at 3", handed.why);
            assertEquals("ab", sink.toString());
        }
    }

    /** Each character of the spelling a write's refusal is handed, by index, and an index outside it refused. */
    @Test
    void theSpellingHandedIsTheFormsTextCharacterByCharacter() {
        Random random = new Random(38);
        for (Form form : Form.values()) {
            for (int n = 0; n < 200; n++) {
                UUID uuid = new UUID(random.nextLong(), random.nextLong());
                Handed handed = new Handed();
                UuidFormat format = UuidFormat.builder().form(form).variants(UuidVariant.NCS_COMPATIBLE)
                        .writeRefusal(handed).build();
                UUID refused = new UUID(uuid.getMostSignificantBits(), uuid.getLeastSignificantBits() | 1L << 63);
                assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), refused));
                String expected = switch (form) {
                    case HYPHENATED -> refused.toString();
                    case COMPACT -> refused.toString().replace("-", "");
                    case BRACED -> "{" + refused + "}";
                };
                CharSequence spelled = handed.text;
                StringBuilder read = new StringBuilder();
                for (int i = 0; i < spelled.length(); i++) {
                    read.append(spelled.charAt(i));
                }
                assertEquals(expected, read.toString());
                assertThrows(IndexOutOfBoundsException.class, () -> spelled.charAt(spelled.length()));
                assertThrows(IndexOutOfBoundsException.class, () -> spelled.charAt(-1));
            }
        }
    }

    /** The write into octets answers the index after the form's characters, and refuses a short array first. */
    @Test
    void theWriteIntoOctetsAnswersTheIndexAfterTheFormsLength() {
        for (Form form : Form.values()) {
            UuidFormat format = of(form);
            String text = TEXTS.get(form);
            byte[] destination = new byte[3 + form.length + 2];
            Arrays.fill(destination, (byte) '#');
            assertEquals(3 + form.length, format.write(destination, 3, RFC));
            assertEquals("###" + text + "##", new String(destination, StandardCharsets.US_ASCII));
            Arrays.fill(destination, (byte) '#');
            assertEquals(3 + form.length, format.write(destination, 3, RFC.getMostSignificantBits(),
                    RFC.getLeastSignificantBits()));
            assertEquals("###" + text + "##", new String(destination, StandardCharsets.US_ASCII));
            byte[] tooShort = new byte[3 + form.length - 1];
            assertThrows(IndexOutOfBoundsException.class, () -> format.write(tooShort, 3, RFC));
            assertArrayEquals(new byte[tooShort.length], tooShort);
            assertEquals(form.length, format.write(new byte[form.length], 0, RFC));
        }
    }

    /** The variant and version options judge the value, whatever the form it was read from. */
    @Test
    void theVariantAndVersionOptionsAreJudgedOnceTheTextIsOfTheForm() {
        for (Form form : Form.values()) {
            UuidFormat v4 = UuidFormat.builder().form(form).versions(4).build();
            UuidConstraintException e = assertThrows(UuidConstraintException.class, () -> v4.readUuid(TEXTS.get(form)));
            assertEquals(Constraint.VERSIONS, e.constraint());
            String notOfTheForm = TEXTS.get(form).substring(1);
            assertThrows(UuidSyntaxException.class, () -> v4.readUuid(notOfTheForm), "the form judged first");
            assertFalse(v4.isWritable(RFC));
            assertTrue(UuidFormat.builder().form(form).versions(1).build().isWritable(RFC));
        }
    }

    /** A refusal of each kind records what it is handed, and answers an exception it holds. */
    private static final class Handed implements ReadRefusal, WriteRefusal {
        static final RuntimeException ANSWER = new IllegalStateException("handed");
        CharSequence text;
        int from;
        int to;
        UuidFormat format;
        String why;

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason,
                int index) {
            this.from = from;
            this.to = to;
            return syntax(text, format, reason, index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format,
                Constraint constraint, UuidVariant variant, long version) {
            this.from = from;
            this.to = to;
            return constraint(text, format, constraint, variant, version);
        }

        @Override
        public RuntimeException syntax(CharSequence text, UuidFormat format, Reason reason, int index) {
            this.text = text;
            this.format = format;
            why = "syntax " + reason + " at " + index;
            return ANSWER;
        }

        @Override
        public RuntimeException constraint(CharSequence text, UuidFormat format, Constraint constraint,
                UuidVariant variant, long version) {
            this.text = text;
            this.format = format;
            why = "constraint " + constraint + " " + variant + " " + version;
            return ANSWER;
        }
    }
}
