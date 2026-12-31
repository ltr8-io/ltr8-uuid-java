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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import io.ltr8.uuid.UuidConstraintException.Constraint;
import io.ltr8.uuid.UuidFormat.Form;
import io.ltr8.uuid.UuidFormat.ReadRefusal;
import io.ltr8.uuid.UuidSyntaxException.Reason;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Every read agrees with {@link UuidFormat#scan}, the reading of one character at a time that judges every refusal,
 * under each {@link UuidFormat.Form}: the same value, the same refusal with the same reason, index, sequence and range,
 * over valid texts of each form, every single-character change of them, texts of the wrong length, texts of each form
 * under each other, ranges inside larger buffers, and every kind of input.
 * Octets are held against the scan of the same octets read as Latin-1, where each is a character at its own index,
 * and against the scan of the characters they encode as UTF-8, whose verdict, reason and index are the same.
 */
class ExactFormOracleTest {

    /** Of each form, the format of no other option and one of {@code versions(4, 7)}. */
    private static final List<UuidFormat> FORMATS = Arrays.stream(Form.values()).flatMap(form -> Stream.of(
            UuidFormat.builder().form(form).build(), UuidFormat.builder().form(form).versions(4, 7).build())).toList();

    /** Characters other than ASCII, some with a hexadecimal digit or a hyphen in their low seven or eight bits. */
    private static final String OTHERS = "\u00b0\u00c1\u00e1\u00ad\u0130\u0141\u0161\u012d\u2010\u2011\uff10\uff41"
            + "\u0660\ud835\udfcf\u00e9\uffff";
    /** Text before the range and after it: characters that would continue the form, and ones not ASCII. */
    private static final List<List<String>> PADDING = List.of(List.of("", ""), List.of("0", "0"),
            List.of("a-", "-f"), List.of("\u00e9", "\u00e9"), List.of("\"id\":\"", "\"}"));

    @Test
    void validTextsAndEverySingleCharacterChange() {
        for (Form form : Form.values()) {
            Random random = new Random(1294);
            for (String valid : valid(random, 6, form)) {
                agree(valid);
                for (int at = 0; at < valid.length(); at++) {
                    for (char c = 0; c <= 0xFF; c++) {
                        agree(form, valid.substring(0, at) + c + valid.substring(at + 1));
                    }
                    for (int i = 0; i < OTHERS.length(); i++) {
                        agree(form, valid.substring(0, at) + OTHERS.charAt(i) + valid.substring(at + 1));
                    }
                }
            }
        }
    }

    @Test
    void textsOfTheWrongLength() {
        for (Form form : Form.values()) {
            Random random = new Random(9562);
            for (String valid : valid(random, 6, form)) {
                for (int length = 0; length < valid.length(); length++) {
                    agree(form, valid.substring(0, length));
                    agree(form, valid.substring(valid.length() - length));
                }
                for (int at = 0; at < valid.length(); at++) {
                    agree(form, valid.substring(0, at) + valid.substring(at + 1));
                    for (String inserted : List.of("0", "f", "-", " ", "{", "}", "\u00e9", "\ud835\udfcf")) {
                        agree(form, valid.substring(0, at) + inserted + valid.substring(at));
                    }
                }
                for (String extra : List.of("0", "-", " ", "\n", "00", "\u00e9", "{", "}")) {
                    agree(valid + extra);
                    agree(extra + valid);
                }
            }
        }
    }

    @Test
    void randomTextsNearEachForm() {
        Random random = new Random(36);
        String alphabet = "0123456789abcdefABCDEF----{}g \u00e9\uff10";
        for (int n = 0; n < 20_000; n++) {
            Form form = Form.values()[n % 3];
            StringBuilder text = new StringBuilder();
            if (n % 2 == 0) {
                text.append(valid(random, 1, form).get(0));
                for (int changes = 1 + random.nextInt(3); changes > 0; changes--) {
                    text.setCharAt(random.nextInt(text.length()), alphabet.charAt(random.nextInt(alphabet.length())));
                }
            } else {
                for (int length = form.length - 2 + random.nextInt(5); length > 0; length--) {
                    text.append(alphabet.charAt(random.nextInt(alphabet.length())));
                }
            }
            agree(text.toString());
        }
    }

    /** {@link #valid(Random, int)}'s texts, in {@code form}. */
    private static List<String> valid(Random random, int count, Form form) {
        return valid(random, count).stream().map(text -> switch (form) {
            case HYPHENATED -> text;
            case COMPACT -> text.replace("-", "");
            case BRACED -> "{" + text + "}";
        }).toList();
    }

    /** Valid texts: random bits, the nil and max UUIDs, a version 1, in lower, upper and mixed case. */
    private static List<String> valid(Random random, int count) {
        List<String> texts = new ArrayList<>(List.of("00000000-0000-0000-0000-000000000000",
                "FFFFFFFF-FFFF-FFFF-FFFF-FFFFFFFFFFFF", "c232ab00-9414-11ec-b3c8-9f6bdeced846"));
        for (int i = 0; i < count; i++) {
            String text = new UUID(random.nextLong(), random.nextLong()).toString();
            StringBuilder mixed = new StringBuilder(text);
            for (int at = 0; at < mixed.length(); at++) {
                if (random.nextBoolean()) {
                    mixed.setCharAt(at, Character.toUpperCase(mixed.charAt(at)));
                }
            }
            texts.add(i % 3 == 0 ? text : i % 3 == 1 ? text.toUpperCase() : mixed.toString());
        }
        return texts;
    }

    /** Holds every read of every format of each form to the scan for {@code text} in every padding and input. */
    private static void agree(String text) {
        for (UuidFormat format : FORMATS) {
            for (List<String> padding : PADDING) {
                agree(format, text, padding.get(0), padding.get(1));
            }
        }
    }

    /** As {@link #agree(String)}, by the formats of {@code form} alone. */
    private static void agree(Form form, String text) {
        for (UuidFormat format : FORMATS) {
            if (format.form() == form) {
                for (List<String> padding : PADDING) {
                    agree(format, text, padding.get(0), padding.get(1));
                }
            }
        }
    }

    /** The format of {@code form} and no other option, which reads the UUID a constraint refusal refused. */
    private static UuidFormat plain(Form form) {
        return UuidFormat.builder().form(form).build();
    }

    private static void agree(UuidFormat format, String text, String before, String after) {
        String buffer = before + text + after;
        int from = before.length();
        int to = from + text.length();
        Recording scanned = new Recording(buffer, from, to);
        String expected = scanned.scan(format, buffer);
        Supplier<String> where = () -> "\"" + text + "\" in \"" + buffer + "\"";
        for (CharSequence sequence : List.of(buffer, new StringBuilder(buffer), CharBuffer.wrap(buffer.toCharArray()))) {
            Recording recording = new Recording(sequence, from, to);
            assertEquals(expected, recording.read(format, sequence),
                    () -> where.get() + " as " + sequence.getClass().getSimpleName());
        }
        // A thrown refusal is built from the scan's answer; its stack trace makes it the slowest form, checked once.
        boolean throwing = from == 0 && to == buffer.length();
        if (throwing) {
            assertEquals(expected, outcome(() -> format.readUuid(buffer),
                    () -> plain(format.form()).readUuid(buffer)), where);
        }
        assertEquals(expected.startsWith("value"), format.isValid(buffer, from, to), where);
        assertEquals(value(expected), format.tryReadUuid(buffer, from, to), where);

        agreeOnOctets(format, expected, before, text, after, StandardCharsets.UTF_8, throwing, where);
        if (StandardCharsets.ISO_8859_1.newEncoder().canEncode(buffer)) {
            agreeOnOctets(format, expected, before, text, after, StandardCharsets.ISO_8859_1, throwing, where);
        }
    }

    /**
     * The octets of the text in {@code charset}: UTF-8 for text as it is held, Latin-1 for every octet alone, those
     * from 0x80 among them, which UTF-8 puts only after another.
     */
    private static void agreeOnOctets(UuidFormat format, String expected, String before, String text, String after,
            Charset charset, boolean throwing, Supplier<String> where) {
        byte[] octets = (before + text + after).getBytes(charset);
        int from = before.length();
        int octetFrom = before.getBytes(charset).length;
        int octetTo = octetFrom + text.getBytes(charset).length;
        String latin1 = new String(octets, StandardCharsets.ISO_8859_1);
        Recording scannedLatin1 = new Recording(latin1, octetFrom, octetTo);
        String expectedOfOctets = scannedLatin1.scan(format, latin1);
        Recording recording = new Recording(octets, octetFrom, octetTo);
        assertEquals(expectedOfOctets, Answered.read(() -> ConfigurableFormatTest.options(format).readRefusal(recording)
                .build().readValue(octets, octetFrom, octetTo, recording)), where);
        if (throwing) {
            assertEquals(expectedOfOctets, outcome(() -> format.readUuid(octets, octetFrom, octetTo),
                    () -> plain(format.form()).readUuid(octets, octetFrom, octetTo)), where);
        }
        assertEquals(expectedOfOctets.startsWith("value"), format.isValid(octets, octetFrom, octetTo), where);
        assertEquals(value(expectedOfOctets), format.tryReadUuid(octets, octetFrom, octetTo), where);
        assertEquals(expected, shifted(expectedOfOctets, from - octetFrom), where);
    }

    /**
     * What a throwing read came to, in {@link Recording}'s words: a constraint refusal holds nothing of the text, so
     * the UUID it refused is {@code standard}'s.
     */
    private static String outcome(Supplier<UUID> parse, Supplier<UUID> standard) {
        try {
            UUID uuid = parse.get();
            return "value " + uuid.getMostSignificantBits() + " " + uuid.getLeastSignificantBits();
        } catch (UuidSyntaxException e) {
            return "syntax " + e.reason() + " at " + e.index();
        } catch (UuidConstraintException e) {
            UUID refused = standard.get();
            return "constraint " + e.constraint() + " " + refused.getMostSignificantBits() + " "
                    + refused.getLeastSignificantBits();
        }
    }

    private static Optional<UUID> value(String outcome) {
        if (!outcome.startsWith("value")) {
            return Optional.empty();
        }
        String[] halves = outcome.split(" ");
        return Optional.of(new UUID(Long.parseLong(halves[1]), Long.parseLong(halves[2])));
    }

    /** A syntax refusal's index moved by {@code by}: a padding before the text counts more octets than characters. */
    private static String shifted(String outcome, int by) {
        if (!outcome.startsWith("syntax")) {
            return outcome;
        }
        int at = outcome.lastIndexOf(' ');
        return outcome.substring(0, at + 1) + (Integer.parseInt(outcome.substring(at + 1)) + by);
    }

    /**
     * The value function and the refusal, answering in words what each was given, and failing the test unless the
     * refusal is handed the caller's own sequence and range, or for octets a sequence whose every character is the
     * octet of its value.
     */
    private record Recording(Object expected, int from, int to) implements UuidValue<String>, ReadRefusal {

        /** The scan alone of {@code text}, by a format of {@code options}'s options given this refusal. */
        String scan(UuidFormat options, CharSequence text) {
            UuidFormat format = ConfigurableFormatTest.options(options).readRefusal(this).build();
            return Answered.read(() -> (String) format.scan(text, from, to, this, UuidFormat.READ));
        }

        /** Every form's read of {@code text}, the exact form first, by a format of {@code options}'s options. */
        String read(UuidFormat options, CharSequence text) {
            UuidFormat format = ConfigurableFormatTest.options(options).readRefusal(this).build();
            return Answered.read(() -> format.readValue(text, from, to, this));
        }

        @Override
        public String of(long most, long least) {
            return "value " + most + " " + least;
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason, int index) {
            check(text, from, to);
            return new Answered("syntax " + reason + " at " + index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format,
                Constraint constraint, UuidVariant variant, long version) {
            UUID refused = plain(format.form()).readUuid(text, from, to);
            long most = refused.getMostSignificantBits();
            long least = refused.getLeastSignificantBits();
            check(text, from, to);
            return new Answered("constraint " + constraint + " " + most + " " + least);
        }

        private void check(CharSequence text, int from, int to) {
            if (from != this.from || to != this.to) {
                fail("the refusal was handed [" + from + ", " + to + ")");
            }
            if (expected instanceof byte[] octets) {
                assertEquals(octets.length, text.length());
                for (int i = 0; i < octets.length; i++) {
                    if (text.charAt(i) != (char) (octets[i] & 0xFF)) {
                        fail("the refusal's sequence holds another character at " + i);
                    }
                }
            } else if (text != expected) {
                fail("the refusal was handed another sequence");
            }
        }
    }
}
