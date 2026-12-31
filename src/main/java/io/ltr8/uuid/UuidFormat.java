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

import io.ltr8.unicode.units.CodePoints;
import io.ltr8.uuid.UuidConstraintException.Constraint;
import io.ltr8.uuid.UuidOptionRefusal.Option;
import io.ltr8.uuid.UuidOptionRefusal.Violation;
import io.ltr8.uuid.UuidSyntaxException.Reason;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Reads a UUID from one form of its text and writes one to it, under one set of options: made by {@link #builder()},
 * and {@link #STANDARD} where no option is set. Immutable, and safe to share between threads where its refusals are.
 *
 * <p>The form, {@link Form}, is the text read and written, and each has one length. {@link Form#HYPHENATED}, the
 * default, is RFC 9562's 36 characters: groups of 8, 4, 4, 4 and 12 hexadecimal digits separated by single hyphens.
 * {@link Form#COMPACT} is the same 32 digits with no hyphen, and {@link Form#BRACED} the 36 characters inside
 * <code>&#123;</code> and <code>&#125;</code>, 38 in all. A digit is {@code 0} to {@code 9}, {@code a} to {@code f} or
 * {@code A} to {@code F}, and the cases may be mixed. A format reads its own form and nothing else: no text of another
 * form, no {@code urn:uuid:} prefix, no space before or after, no group shorter or longer than its place, and no digit
 * of another script. {@link UUID#fromString} accepts some of those, {@code 1-2-3-4-5} among them. Each character is
 * judged, left to right, before the length, and a refusal names the first out of place.
 *
 * <p>A UUID read is judged against the options in the order {@link Constraint} declares: its variant must be one of
 * {@code variants} where that list is set, and, where {@code versions} is set, of the {@link UuidVariant#IETF}
 * variant, the only one in which a UUID has a version; then its version must be one of {@code versions}. So a
 * {@code versions} constraint refuses a UUID of any other variant whether or not {@code variants} is set,
 * {@link Uuids#NIL} and {@link Uuids#MAX} among them.
 *
 * <p>Each read is named for what it answers: {@link #readUuid}, a {@link UUID}; {@link #readString}, the text as
 * given; and {@link #readValue(CharSequence, UuidValue)}, what the caller's value function makes of the two halves,
 * given at the read. A refused read throws what the format's {@link ReadRefusal} answers. {@code tryRead} and its
 * siblings answer empty in place of refusing, and {@link #isValid} a boolean; neither calls the refusal, and neither
 * makes an exception. Each read takes a whole {@link CharSequence}, a range {@code [from, to)} of one, or a range of
 * the octets of a {@code byte[]}, as ASCII or UTF-8, read in place; a refusal's index is into the sequence or array
 * given, not into the range, and over octets counts octets.
 *
 * <p>A write appends to a {@link StringBuilder}, or sets into a {@code byte[]} from an offset, the text that a read of
 * this format gives back as the same value: the format's form in lower case, under {@link Form#HYPHENATED} the same as
 * {@link UUID#toString()}. It refuses a UUID the options refuse, through the format's {@link WriteRefusal}, and the
 * sink is then as it was. A write of a {@code String} appends it as given, where {@link #readString} reads it. The
 * value is the same whatever the form: {@link UUID#toString()} is the JDK's, and no form changes it.
 *
 * <p>Text is read in place by index: a read copies none of it, a {@code String} included, unless a refusal is thrown
 * or the read answers a {@code String}. The text must not change during a call, and nothing retains it after the call
 * returns.
 */
public final class UuidFormat {

    private static final int VERSIONS = 16;
    /** The value of each hexadecimal digit of ASCII, by its code; -1 for every other character. */
    private static final byte[] NIBBLES = new byte[128];
    private static final byte[] DIGITS = "0123456789abcdef".getBytes(StandardCharsets.US_ASCII);

    static {
        Arrays.fill(NIBBLES, (byte) -1);
        for (int digit = 0; digit < 16; digit++) {
            NIBBLES[Character.forDigit(digit, 16)] = (byte) digit;
            NIBBLES[Character.toUpperCase(Character.forDigit(digit, 16))] = (byte) digit;
        }
    }

    private static final UuidValue<UUID> UUID_VALUE = UUID::new;
    private static final UuidValue<Boolean> ADMITTED = (most, least) -> Boolean.TRUE;
    /** What a quiet read answers for a refusal: no value function answers it. */
    private static final Object REFUSED = new Object();
    /** A read throws what the read refusal answers, a quiet read answers {@link #REFUSED}, a write throws. */
    static final int READ = 0;
    private static final int QUIET = 1;
    private static final int WRITE = 2;

    /**
     * The format of every UUID in RFC 9562's text, {@link Form#HYPHENATED}: no option set, and the library's refusals.
     * Each form has one length, so a format has no option of a length, and this one no default bound.
     */
    public static final UuidFormat STANDARD = builder().build();

    /** The format of every UUID in {@link Form#COMPACT}, the 32 digits, and no other option set. */
    public static final UuidFormat COMPACT = builder().form(Form.COMPACT).build();

    /** The format of every UUID in {@link Form#BRACED}, the 36 characters inside braces, and no other option set. */
    public static final UuidFormat BRACED = builder().form(Form.BRACED).build();

    /**
     * The three texts of a UUID a format reads and writes. A choice between readings of one value, so the form is an
     * option of a format and not a format of its own. Each has one length, and in each place one class of character:
     * a digit, or the form's own character.
     */
    public enum Form {

        /**
         * RFC 9562's text, 36 characters: groups of 8, 4, 4, 4 and 12 hexadecimal digits, separated by a hyphen at
         * index 8, 13, 18 and 23, as {@code f81d4fae-7dec-11d0-a765-00a0c91e6bf6}.
         */
        HYPHENATED(36),

        /** The 32 hexadecimal digits of the same text with no hyphen, as {@code f81d4fae7dec11d0a76500a0c91e6bf6}. */
        COMPACT(32),

        /**
         * The 36 characters of {@link #HYPHENATED} inside <code>&#123;</code> at index 0 and <code>&#125;</code> at 37,
         * 38 in all, the hyphens at 9, 14, 19 and 24, as {@code {f81d4fae-7dec-11d0-a765-00a0c91e6bf6}}: the curly
         * braced GUID string of Microsoft's MS-DTYP, section 2.3.4.3. The octets are RFC 9562's whatever the form, the
         * most significant first, and not the little-endian fields of MS-DTYP's GUID packet.
         */
        BRACED(38);

        /** The characters of a text of this form. */
        final int length;

        Form(int length) {
            this.length = length;
        }
    }

    private final Form form;
    /** Each as the builder was given it, and null where it was not given. */
    private final List<UuidVariant> variants;
    private final List<Long> versions;
    /** The admitted variants as bits by ordinal, and the admitted versions as bits by value; 0 admits every one. */
    private final int variantBits;
    private final int versionBits;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;

    /** From a builder {@link Builder#validate} has found nothing wrong with, so every version is 0 to 15. */
    private UuidFormat(Builder builder) {
        this.form = builder.form;
        this.variants = builder.variants;
        this.versions = builder.versions;
        this.versionBits = versions == null ? 0 : bits(versions.stream().mapToInt(Long::intValue).toArray());
        this.variantBits = variants == null ? 0 : bits(variants.stream().mapToInt(UuidVariant::ordinal).toArray());
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
    }

    private static int bits(int[] values) {
        int bits = 0;
        for (int value : values) {
            bits |= 1 << value;
        }
        return bits;
    }

    /**
     * A builder of RFC 9562's text, {@link Form#HYPHENATED}, no option set, and the library's refusals. A format with no
     * option set admits every UUID, as {@link #STANDARD} does.
     */
    public static Builder builder() {
        return new Builder();
    }

    // The reads of a UUID.

    /** As {@link #readUuid(CharSequence, int, int)}, of the whole of {@code text}. */
    public UUID readUuid(CharSequence text) {
        return readUuid(text, 0, length(text));
    }

    /**
     * The UUID {@code [from, to)} of {@code text} names, if the options admit it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a {@link UuidSyntaxException}
     *         where the text is not of the format's form, naming the first character out of place, or the length
     *         where every character up to the form's last is as the form requires, and a
     *         {@link UuidConstraintException} where it is one and an option refuses it
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public UUID readUuid(CharSequence text, int from, int to) {
        return (UUID) read(checked(text, from, to), from, to, UUID_VALUE, READ);
    }

    /**
     * As {@link #readUuid(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, as ASCII or
     * UTF-8, read in place. A refusal's index counts octets into {@code text}; every octet before it is an ASCII
     * character, so it counts characters too. The refusal is handed the octets as a {@link CharSequence} whose every
     * character is the octet of its value.
     */
    public UUID readUuid(byte[] text, int from, int to) {
        return (UUID) read(checked(text, from, to), from, to, UUID_VALUE, READ);
    }

    /** As {@link #tryReadUuid(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<UUID> tryReadUuid(CharSequence text) {
        return tryReadUuid(text, 0, length(text));
    }

    /**
     * The UUID {@link #readUuid(CharSequence, int, int)} would answer, or empty where it would refuse the text. The
     * refusal is not called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<UUID> tryReadUuid(CharSequence text, int from, int to) {
        return optional(read(checked(text, from, to), from, to, UUID_VALUE, QUIET));
    }

    /** As {@link #tryReadUuid(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<UUID> tryReadUuid(byte[] text, int from, int to) {
        return optional(read(checked(text, from, to), from, to, UUID_VALUE, QUIET));
    }

    // The reads by a value function.

    /** As {@link #readValue(CharSequence, int, int, UuidValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, UuidValue<T> value) {
        return readValue(text, 0, length(text), value);
    }

    /**
     * What {@code value} makes of the halves of the UUID {@code [from, to)} of {@code text} names, if the options admit
     * it. The options are judged before {@code value} is called, once, so a refused UUID is never made; what it returns
     * is the read's, and what it throws goes to the caller. A value function may not answer null: every read through
     * it, {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or {@code value} returns null, with the
     *         message {@code "the value function answered null"}
     */
    @SuppressWarnings("unchecked")
    public <T> T readValue(CharSequence text, int from, int to, UuidValue<T> value) {
        return (T) read(checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), READ);
    }

    /** As {@link #readValue(CharSequence, int, int, UuidValue)}, of the octets {@code [from, to)} of {@code text}. */
    @SuppressWarnings("unchecked")
    public <T> T readValue(byte[] text, int from, int to, UuidValue<T> value) {
        return (T) read(checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), READ);
    }

    /** As {@link #tryReadValue(CharSequence, int, int, UuidValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, UuidValue<T> value) {
        return tryReadValue(text, 0, length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, UuidValue)} would answer, or empty where it would refuse the
     * text. The refusal is not called. A value function may not answer null: every read through it, {@code readValue}
     * and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is {@code the value function
     * answered null}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or {@code value} returns null, with the
     *         message {@code "the value function answered null"}
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, UuidValue<T> value) {
        return optional(read(checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), QUIET));
    }

    /** As {@link #tryReadValue(CharSequence, int, int, UuidValue)}, of the octets {@code [from, to)} of {@code text}. */
    public <T> Optional<T> tryReadValue(byte[] text, int from, int to, UuidValue<T> value) {
        return optional(read(checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), QUIET));
    }

    // The reads of the text as given.

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, if {@link #readUuid(CharSequence, int, int)} would read
     * it: judged by every option, and refused as that read refuses it. Its digits keep the case they were given in.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public String readString(CharSequence text, int from, int to) {
        read(checked(text, from, to), from, to, ADMITTED, READ);
        return string(text, from, to);
    }

    /** As {@link #readString(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public String readString(byte[] text, int from, int to) {
        read(checked(text, from, to), from, to, ADMITTED, READ);
        return string(text, from, to);
    }

    /** As {@link #tryReadString(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<String> tryReadString(CharSequence text) {
        return tryReadString(text, 0, length(text));
    }

    /**
     * What {@link #readString(CharSequence, int, int)} would answer, or empty where it would refuse the text. The
     * refusal is not called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<String> tryReadString(CharSequence text, int from, int to) {
        return read(checked(text, from, to), from, to, ADMITTED, QUIET) == REFUSED ? Optional.empty()
                : Optional.of(string(text, from, to));
    }

    /** As {@link #tryReadString(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<String> tryReadString(byte[] text, int from, int to) {
        return read(checked(text, from, to), from, to, ADMITTED, QUIET) == REFUSED ? Optional.empty()
                : Optional.of(string(text, from, to));
    }

    // The check.

    /** As {@link #isValid(CharSequence, int, int)}, of the whole of {@code text}. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, length(text));
    }

    /**
     * Whether a read of {@code [from, to)} of {@code text} would answer a UUID: no refusal is called, and no exception
     * made.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isValid(CharSequence text, int from, int to) {
        return read(checked(text, from, to), from, to, ADMITTED, QUIET) != REFUSED;
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public boolean isValid(byte[] text, int from, int to) {
        return read(checked(text, from, to), from, to, ADMITTED, QUIET) != REFUSED;
    }

    // The writes.

    /**
     * Appends the text of {@code uuid} to {@code sink}, which {@link #readUuid} reads back to an equal UUID: the
     * format's form in lower case, 36, 32 or 38 characters; under {@link Form#HYPHENATED} the same as
     * {@link UUID#toString()}. The builder grows as it does for any append.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link UuidConstraintException}, where the options refuse the UUID; nothing is appended
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, UUID uuid) {
        Objects.requireNonNull(sink, "sink");
        Objects.requireNonNull(uuid, "uuid");
        write(sink, uuid.getMostSignificantBits(), uuid.getLeastSignificantBits());
    }

    /**
     * Appends the text of the UUID whose halves are {@code most} and {@code least}, the halves a {@link UuidValue} is
     * handed, which {@link #readValue(CharSequence, UuidValue)} reads back to the same halves. Any two halves are a
     * UUID, so none is refused but by the options.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, as {@link #write(StringBuilder, UUID)}
     *         refuses
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, long most, long least) {
        Objects.requireNonNull(sink, "sink");
        Constraint broken = judge(most, least);
        if (broken != null) {
            throw refusedWrite(most, least, broken);
        }
        int at = sink.length();
        // Set in place rather than appended one at a time: each append checks the capacity again.
        sink.setLength(at + form.length);
        if (form == Form.COMPACT) {
            setDigits(least, 16, sink, setDigits(most, 16, sink, at));
            return;
        }
        if (form == Form.BRACED) {
            sink.setCharAt(at++, '{');
        }
        at = setDigits(most >>> 32, 8, sink, at);
        sink.setCharAt(at, '-');
        at = setDigits(most >>> 16, 4, sink, at + 1);
        sink.setCharAt(at, '-');
        at = setDigits(most, 4, sink, at + 1);
        sink.setCharAt(at, '-');
        at = setDigits(least >>> 48, 4, sink, at + 1);
        sink.setCharAt(at, '-');
        at = setDigits(least, 12, sink, at + 1);
        if (form == Form.BRACED) {
            sink.setCharAt(at, '}');
        }
    }

    /**
     * Appends {@code text} to {@code sink} as given, where {@link #readString} reads it; its digits keep their case.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text,
     *         with the reason and the index, or the constraint, the read gives; nothing is appended
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, String text) {
        Objects.requireNonNull(sink, "sink");
        read(Objects.requireNonNull(text, "text"), 0, text.length(), ADMITTED, WRITE);
        sink.append(text);
    }

    /**
     * Writes the text of {@code uuid} into {@code destination} from {@code offset}: an ASCII octet for each character
     * of the format's form, 36, 32 or 38, as {@link #write(StringBuilder, UUID)} writes it.
     *
     * @return the index after the last octet written: {@code offset} and the form's length
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, where the options refuse the UUID;
     *         nothing is written
     * @throws IndexOutOfBoundsException if {@code destination} holds fewer octets from {@code offset} than the form's
     *         length, before anything is written
     * @throws NullPointerException if an argument is null
     */
    public int write(byte[] destination, int offset, UUID uuid) {
        Objects.requireNonNull(destination, "destination");
        Objects.requireNonNull(uuid, "uuid");
        return write(destination, offset, uuid.getMostSignificantBits(), uuid.getLeastSignificantBits());
    }

    /**
     * Writes the text of the UUID whose halves are {@code most} and {@code least} into {@code destination} from
     * {@code offset}, as {@link #write(byte[], int, UUID)} writes it.
     *
     * @return the index after the last octet written: {@code offset} and the form's length
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, as {@link #write(byte[], int, UUID)}
     *         refuses
     * @throws IndexOutOfBoundsException if {@code destination} holds fewer octets from {@code offset} than the form's
     *         length, before anything is written or judged
     * @throws NullPointerException if {@code destination} is null
     */
    public int write(byte[] destination, int offset, long most, long least) {
        Objects.checkFromIndexSize(offset, form.length, Objects.requireNonNull(destination, "destination").length);
        Constraint broken = judge(most, least);
        if (broken != null) {
            throw refusedWrite(most, least, broken);
        }
        if (form == Form.COMPACT) {
            return writeDigits(least, 16, destination, writeDigits(most, 16, destination, offset));
        }
        int at = offset;
        if (form == Form.BRACED) {
            destination[at++] = '{';
        }
        at = writeDigits(most >>> 32, 8, destination, at);
        destination[at] = '-';
        at = writeDigits(most >>> 16, 4, destination, at + 1);
        destination[at] = '-';
        at = writeDigits(most, 4, destination, at + 1);
        destination[at] = '-';
        at = writeDigits(least >>> 48, 4, destination, at + 1);
        destination[at] = '-';
        at = writeDigits(least, 12, destination, at + 1);
        if (form == Form.BRACED) {
            destination[at++] = '}';
        }
        return at;
    }

    /** The last {@code count} digits of {@code value}, the most significant first; the index after them. */
    private static int writeDigits(long value, int count, byte[] destination, int at) {
        for (int i = at + count - 1; i >= at; i--) {
            destination[i] = DIGITS[(int) value & 0xF];
            value >>>= 4;
        }
        return at + count;
    }

    private static int setDigits(long value, int count, StringBuilder destination, int at) {
        for (int i = at + count - 1; i >= at; i--) {
            destination.setCharAt(i, (char) DIGITS[(int) value & 0xF]);
            value >>>= 4;
        }
        return at + count;
    }

    // The check of a write.

    /**
     * Whether a write of {@code uuid} would succeed: true exactly where every option admits it. It never throws but for
     * a null, calls neither refusal, makes no text and allocates nothing. Of a {@code String}, {@link #isValid} is the
     * check.
     *
     * @throws NullPointerException if {@code uuid} is null
     */
    public boolean isWritable(UUID uuid) {
        Objects.requireNonNull(uuid, "uuid");
        return judge(uuid.getMostSignificantBits(), uuid.getLeastSignificantBits()) == null;
    }

    /** Whether a write of the UUID of halves {@code most} and {@code least} would succeed, as {@link #isWritable(UUID)}. */
    public boolean isWritable(long most, long least) {
        return judge(most, least) == null;
    }

    /**
     * Whether a write of {@code text}, {@link #write(StringBuilder, String)}, would succeed: true exactly where
     * {@link #isValid(CharSequence)} is, since a text is written where it is read. It takes any {@code CharSequence},
     * as {@code isValid} does, though the write takes a {@code String}: a sequence is answered as a {@code String} of
     * its characters would be. No refusal is called, and no exception made.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isWritable(CharSequence text) {
        return isValid(text);
    }

    // The options.

    /** The form this format reads and writes: {@link Form#HYPHENATED} where none was given. */
    public Form form() {
        return form;
    }

    /** The variants admitted, as given to the builder; empty where none was given, and every variant is admitted. */
    public Optional<List<UuidVariant>> variants() {
        return Optional.ofNullable(variants);
    }

    /** The versions admitted, as given to the builder; empty where none was given, and every version is admitted. */
    public Optional<List<Long>> versions() {
        return Optional.ofNullable(versions);
    }

    // The one read behind every form.

    /**
     * The read behind every read and the write of a text, which differ only in the value function and the mode they
     * pass. The exact form is read first, and only admits: anything it does not take goes to {@link #scan}, which
     * alone says why, so a refusal's reason and index are the scan's. A quiet read answers the same whatever the
     * reason, so the text is not scanned for one. The other forms are read by a method of their own, so that this one
     * stays small enough for the compiler to inline into every read, as it is where there is one form.
     */
    Object read(CharSequence text, int from, int to, UuidValue<?> value, int mode) {
        if (form != Form.HYPHENATED) {
            return readOther(text, from, to, value, mode);
        }
        if (to - from == 36 && charAt(text, from + 8) == '-' && charAt(text, from + 13) == '-'
                && charAt(text, from + 18) == '-' && charAt(text, from + 23) == '-') {
            long first = digits(text, from, 8);
            long second = digits(text, from + 9, 4);
            long third = digits(text, from + 14, 4);
            long fourth = digits(text, from + 19, 4);
            long fifth = digits(text, from + 24, 12);
            if ((first | second | third | fourth | fifth) >= 0) {
                long most = first << 32 | second << 16 | third;
                long least = fourth << 48 | fifth;
                return judged(text, from, to, most, least, value, mode);
            }
        }
        return mode == QUIET ? REFUSED : scan(text, from, to, value, mode);
    }

    /**
     * {@link #read(CharSequence, int, int, UuidValue, int)} of {@link Form#COMPACT} and {@link Form#BRACED}. Each form's
     * groups are read in the widths of the hyphenated text's, so that no group holds more than 12 digits and a digit
     * refused leaves its group negative.
     */
    private Object readOther(CharSequence text, int from, int to, UuidValue<?> value, int mode) {
        int at;
        if (form == Form.COMPACT) {
            at = to - from == 32 ? from : -1;
        } else {
            at = to - from == 38 && charAt(text, from) == '{' && charAt(text, from + 9) == '-'
                    && charAt(text, from + 14) == '-' && charAt(text, from + 19) == '-'
                    && charAt(text, from + 24) == '-' && charAt(text, from + 37) == '}' ? from + 1 : -1;
        }
        if (at >= 0) {
            // The hyphens are skipped where the form has them: a step of 1 past each, and of none in the compact form.
            int step = form == Form.COMPACT ? 0 : 1;
            long first = digits(text, at, 8);
            long second = digits(text, at += 8 + step, 4);
            long third = digits(text, at += 4 + step, 4);
            long fourth = digits(text, at += 4 + step, 4);
            long fifth = digits(text, at + 4 + step, 12);
            if ((first | second | third | fourth | fifth) >= 0) {
                long most = first << 32 | second << 16 | third;
                long least = fourth << 48 | fifth;
                return judged(text, from, to, most, least, value, mode);
            }
        }
        return mode == QUIET ? REFUSED : scan(text, from, to, value, mode);
    }

    /**
     * {@link #read(CharSequence, int, int, UuidValue, int)} of octets, each the character of its value. A refusal is
     * handed the octets as a {@link CharSequence}, made only for it.
     */
    Object read(byte[] text, int from, int to, UuidValue<?> value, int mode) {
        if (form != Form.HYPHENATED) {
            return readOther(text, from, to, value, mode);
        }
        if (to - from == 36 && text[from + 8] == '-' && text[from + 13] == '-' && text[from + 18] == '-'
                && text[from + 23] == '-') {
            long first = digits(text, from, 8);
            long second = digits(text, from + 9, 4);
            long third = digits(text, from + 14, 4);
            long fourth = digits(text, from + 19, 4);
            long fifth = digits(text, from + 24, 12);
            if ((first | second | third | fourth | fifth) >= 0) {
                long most = first << 32 | second << 16 | third;
                long least = fourth << 48 | fifth;
                Constraint broken = judge(most, least);
                if (broken == null) {
                    return made(value, most, least);
                }
                return mode == QUIET ? REFUSED
                        : refused(new Octets(text), from, to, broken, most, least, mode);
            }
        }
        return mode == QUIET ? REFUSED : scan(new Octets(text), from, to, value, mode);
    }

    /** {@link #readOther(CharSequence, int, int, UuidValue, int)} of octets. */
    private Object readOther(byte[] text, int from, int to, UuidValue<?> value, int mode) {
        int at;
        if (form == Form.COMPACT) {
            at = to - from == 32 ? from : -1;
        } else {
            at = to - from == 38 && text[from] == '{' && text[from + 9] == '-' && text[from + 14] == '-'
                    && text[from + 19] == '-' && text[from + 24] == '-' && text[from + 37] == '}' ? from + 1 : -1;
        }
        if (at >= 0) {
            int step = form == Form.COMPACT ? 0 : 1;
            long first = digits(text, at, 8);
            long second = digits(text, at += 8 + step, 4);
            long third = digits(text, at += 4 + step, 4);
            long fourth = digits(text, at += 4 + step, 4);
            long fifth = digits(text, at + 4 + step, 12);
            if ((first | second | third | fourth | fifth) >= 0) {
                long most = first << 32 | second << 16 | third;
                long least = fourth << 48 | fifth;
                Constraint broken = judge(most, least);
                if (broken == null) {
                    return made(value, most, least);
                }
                return mode == QUIET ? REFUSED
                        : refused(new Octets(text), from, to, broken, most, least, mode);
            }
        }
        return mode == QUIET ? REFUSED : scan(new Octets(text), from, to, value, mode);
    }

    private Object judged(CharSequence text, int from, int to, long most, long least, UuidValue<?> value, int mode) {
        Constraint broken = judge(most, least);
        if (broken == null) {
            return made(value, most, least);
        }
        return mode == QUIET ? REFUSED : refused(text, from, to, broken, most, least, mode);
    }

    /** What the value function makes, which is never null, so that no answer of a read is null or taken for a refusal. */
    private static Object made(UuidValue<?> value, long most, long least) {
        return Objects.requireNonNull(value.of(most, least), "the value function answered null");
    }

    private Object refused(CharSequence text, int from, int to, Constraint broken, long most, long least, int mode) {
        throw mode == READ ? readRefusal.constraint(text, from, to, this, broken, Uuids.variant(least), version(most))
                : writeRefusal.constraint(text, this, broken, Uuids.variant(least), version(most));
    }

    /** The four version bits as written, 0 to 15, which a refusal is handed whatever the variant. */
    private static long version(long most) {
        return most >>> 12 & 0xF;
    }

    /** The refused value's text, for a write of a value, with the variant and version it was refused for. */
    private RuntimeException refusedWrite(long most, long least, Constraint broken) {
        Spelled spelled = form == Form.HYPHENATED ? new Hyphenated(most, least)
                : form == Form.COMPACT ? new Compact(most, least) : new Braced(most, least);
        return writeRefusal.constraint(spelled, this, broken, Uuids.variant(least), version(most));
    }

    private RuntimeException refused(CharSequence text, int from, int to, Reason reason, int index, int mode) {
        return mode == READ ? readRefusal.syntax(text, from, to, this, reason, index)
                : writeRefusal.syntax(text, this, reason, index);
    }

    /**
     * The value of the {@code count} hexadecimal digits from {@code at}, or a negative number where one is not a
     * digit: a -1 shifted left at most 44 places keeps its sign.
     */
    private static long digits(CharSequence text, int at, int count) {
        long digits = 0;
        for (int i = at, end = at + count; i < end; i++) {
            digits = digits << 4 | nibble(charAt(text, i));
        }
        return digits;
    }

    private static long digits(byte[] text, int at, int count) {
        long digits = 0;
        for (int i = at, end = at + count; i < end; i++) {
            digits = digits << 4 | nibble(text[i] & 0xFF);
        }
        return digits;
    }

    /** The digit's value, or -1: past U+007F, {@code 0x7F - c} is negative and its sign fills every bit. */
    private static int nibble(int c) {
        return NIBBLES[c & 0x7F] | (0x7F - c) >> 31;
    }

    /**
     * Reads one character at a time, stopping at the first out of place: the one judge of why a text is refused, and
     * the reading {@link #read} is proved against. It throws for a refusal, and is never called by a quiet read.
     */
    Object scan(CharSequence text, int from, int to, UuidValue<?> value, int mode) {
        int length = form.length;
        int end = to - from > length ? from + length : to;
        long most = 0;
        long least = 0;
        int digits = 0;
        // Each character is judged before the length, so that the refusal names the same index in every port, whose
        // strings count a character outside ASCII in units of their own.
        for (int i = from; i < end; i++) {
            char c = charAt(text, i);
            char own = place(form, i - from);
            if (own != 0) {
                if (c != own) {
                    throw refused(text, from, to, Reason.SEPARATOR, i, mode);
                }
                continue;
            }
            int digit = hexDigit(c);
            if (digit < 0) {
                throw refused(text, from, to, Reason.DIGIT, i, mode);
            }
            if (digits++ < 16) {
                most = most << 4 | digit;
            } else {
                least = least << 4 | digit;
            }
        }
        if (to - from != length) {
            throw refused(text, from, to, Reason.LENGTH, end, mode);
        }
        return judged(text, from, to, most, least, value, mode);
    }

    /**
     * The character {@code form} holds at {@code at}, from the start of its text, or 0 where the place holds a digit:
     * a {@link Reason#SEPARATOR} is a character other than this one.
     */
    static char place(Form form, int at) {
        if (form == Form.COMPACT) {
            return 0;
        }
        if (form == Form.BRACED) {
            if (at == 0) {
                return '{';
            }
            if (at == 37) {
                return '}';
            }
            at--;
        }
        return at == 8 || at == 13 || at == 18 || at == 23 ? '-' : 0;
    }

    /** {@link Character#digit} is not used: it takes the digits of every script, a fullwidth one among them. */
    private static int hexDigit(char c) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        }
        if (c >= 'a' && c <= 'f') {
            return c - 'a' + 10;
        }
        if (c >= 'A' && c <= 'F') {
            return c - 'A' + 10;
        }
        return -1;
    }

    /** Judged on the two halves, so that a UUID the options refuse is never made to be judged. */
    private Constraint judge(long most, long least) {
        UuidVariant variant = Uuids.variant(least);
        if (variantBits != 0 && (variantBits & 1 << variant.ordinal()) == 0) {
            return Constraint.VARIANTS;
        }
        if (versionBits == 0) {
            return null;
        }
        // A UUID of another variant has no version, so versions refuses it whatever its version bits hold.
        return variant == UuidVariant.IETF && (versionBits & 1 << (int) (most >>> 12 & 0xF)) != 0
                ? null : Constraint.VERSIONS;
    }

    /**
     * The character at {@code index}. Every read of one goes through here, and a {@code String} is asked as one, so that
     * its reads stay direct in a program that passes other sequences too, where a sequence's {@code charAt} is an
     * interface call.
     */
    static char charAt(CharSequence text, int index) {
        return text instanceof String string ? string.charAt(index) : text.charAt(index);
    }

    /**
     * The characters of a refused text; of octets, those UTF-8 decodes them to, each maximal subpart of an ill-formed
     * sequence one, the one U+FFFD a decoder substitutes for it.
     */
    static int codePoints(CharSequence text, int from, int to) {
        return text instanceof Octets octets ? CodePoints.length(octets.octets, from, to)
                : CodePoints.length(text, from, to);
    }

    private static int length(CharSequence text) {
        return Objects.requireNonNull(text, "text").length();
    }

    private static CharSequence checked(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        return text;
    }

    private static byte[] checked(byte[] text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length);
        return text;
    }

    /** The range as a {@code String}: a whole {@code String} is itself, and nothing is copied twice. */
    private static String string(CharSequence text, int from, int to) {
        if (text instanceof String string) {
            return string.substring(from, to);
        }
        return new StringBuilder(to - from).append(text, from, to).toString();
    }

    /** The range of octets a read admitted, every one an ASCII character. */
    private static String string(byte[] text, int from, int to) {
        return new String(text, from, to - from, StandardCharsets.ISO_8859_1);
    }

    /** What a quiet read answered, empty where it refused; no answer is null. */
    @SuppressWarnings("unchecked")
    private static <T> Optional<T> optional(Object answer) {
        return answer == REFUSED ? Optional.empty() : Optional.of((T) answer);
    }

    /**
     * The text a write of the UUID of these halves would write, spelled for a write's refusal: the format's form in
     * lower case, read from the halves one character at a time, so that nothing but this view is made where a refusal
     * does not ask for a {@code String}. A form is a subclass and not a field, so that each view holds the two halves
     * alone and costs what the hyphenated one does.
     */
    private abstract static class Spelled implements CharSequence {

        final long most;
        final long least;

        Spelled(long most, long least) {
            this.most = most;
            this.least = least;
        }

        /** The digit of place {@code digit} among the 32, the first the most significant. */
        final char digit(int digit) {
            long half = digit < 16 ? most : least;
            return (char) DIGITS[(int) (half >>> (60 - 4 * (digit & 15))) & 0xF];
        }

        /** The character of RFC 9562's text at {@code index}, which is within its 36. */
        final char hyphenated(int index) {
            if (index == 8 || index == 13 || index == 18 || index == 23) {
                return '-';
            }
            return digit(index - (index > 23 ? 4 : index > 18 ? 3 : index > 13 ? 2 : index > 8 ? 1 : 0));
        }

        @Override
        public final CharSequence subSequence(int start, int end) {
            return toString().substring(start, end);
        }

        @Override
        public final String toString() {
            StringBuilder text = new StringBuilder(length());
            for (int i = 0; i < length(); i++) {
                text.append(charAt(i));
            }
            return text.toString();
        }
    }

    private static final class Hyphenated extends Spelled {

        Hyphenated(long most, long least) {
            super(most, least);
        }

        @Override
        public int length() {
            return 36;
        }

        @Override
        public char charAt(int index) {
            return hyphenated(Objects.checkIndex(index, 36));
        }
    }

    private static final class Compact extends Spelled {

        Compact(long most, long least) {
            super(most, least);
        }

        @Override
        public int length() {
            return 32;
        }

        @Override
        public char charAt(int index) {
            return digit(Objects.checkIndex(index, 32));
        }
    }

    private static final class Braced extends Spelled {

        Braced(long most, long least) {
            super(most, least);
        }

        @Override
        public int length() {
            return 38;
        }

        @Override
        public char charAt(int index) {
            Objects.checkIndex(index, 38);
            return index == 0 ? '{' : index == 37 ? '}' : hyphenated(index - 1);
        }
    }

    /**
     * Octets read as text, each the character of its value, so that an index into it is an index into the array. A
     * view, made for a refusal: what it returns from {@code toString} and {@code subSequence} is a copy.
     */
    private static final class Octets implements CharSequence {

        private final byte[] octets;

        Octets(byte[] octets) {
            this.octets = octets;
        }

        @Override
        public int length() {
            return octets.length;
        }

        @Override
        public char charAt(int index) {
            return (char) (octets[index] & 0xFF);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            Objects.checkFromToIndex(start, end, octets.length);
            return new String(octets, start, end - start, StandardCharsets.ISO_8859_1);
        }

        @Override
        public String toString() {
            return new String(octets, StandardCharsets.ISO_8859_1);
        }
    }

    /**
     * What a read of a {@link UuidFormat} throws in place of a UUID it refuses: the format is built with one
     * ({@link UuidFormat.Builder#readRefusal}), and throws what it answers, so that the caller owns the refusal's type and
     * its wording. Each method is handed what was read, the sequence and the range, then the format that refused, so that
     * the caller reads its options back, then why it refused; it answers the exception to throw, and no value. It is
     * called only where a read refuses, and never by a {@code tryRead} or {@link UuidFormat#isValid}. Both methods are
     * required, with no default, so that a refusal answers each kind itself.
     *
     * <p>A read's refusal is handed the very sequence the read was given, the same reference, with the range, so a caller
     * may know its call by it. A read of octets hands a view of the caller's array, made for the refusal, whose every
     * character is the octet of its value, so that a range and an index into it are a range and an index into the array.
     * The sequence must not be retained past the call. An answer of null is thrown, and so is a
     * {@link NullPointerException}.
     */
    public interface ReadRefusal {

        /**
         * The exception for the text over {@code [from, to)} of {@code text}, which is not of the format's form.
         *
         * @param format the format whose read refused it
         * @param reason what was wrong, as {@link UuidSyntaxException#reason()} says it
         * @param index where, as {@link UuidSyntaxException#index()} says it: into {@code text} from its start, not into
         *        the range
         */
        RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason, int index);

        /**
         * The exception for a UUID the format's options refuse: the text over {@code [from, to)} of {@code text} is a
         * UUID's text of the format's form, and the UUID it names breaks {@code constraint}, the first option in judging
         * order it breaks. The text is all of the UUID, and a format of the same form with no other option makes it,
         * as {@code UuidFormat.builder().form(format.form()).build().readUuid(text, from, to)}. The variant and the
         * version found are handed whichever option refused, so that a refusal words what it found without reading the
         * text again.
         *
         * @param format the format whose read refused it, whose {@link UuidFormat#form()}, {@link UuidFormat#variants()}
         *        and {@link UuidFormat#versions()} say what it reads and admits
         * @param variant the UUID's variant, read from the first hexadecimal digit of the fourth group, at
         *        {@code from + 19} of {@code text}, {@code from + 16} under {@link Form#COMPACT} and {@code from + 20}
         *        under {@link Form#BRACED}, as {@link Uuids#variant(java.util.UUID)} answers it and
         *        {@link UuidFormat.Builder#variants} takes it; its ordinal is not {@link java.util.UUID#variant()}'s
         *        number (see {@link UuidVariant})
         * @param version the four version bits as written, 0 to 15, the first hexadecimal digit of the third group, at
         *        {@code from + 14} of {@code text}, {@code from + 12} under {@link Form#COMPACT} and {@code from + 15}
         *        under {@link Form#BRACED}, an index from the text's start as every index of a read is, as
         *        {@link UuidFormat.Builder#versions} takes a version: handed whatever the variant, and a version only where
         *        {@code variant} is {@link UuidVariant#IETF}, where {@link Uuids#version(java.util.UUID)} answers it;
         *        of another variant that answers none
         */
        RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format, Constraint constraint,
                UuidVariant variant, long version);

        /**
         * The refusal a format reads with where it is given none: a {@link UuidSyntaxException} for text not of the form
         * and a {@link UuidConstraintException} for a UUID the options refuse, each holding nothing of the text.
         *
         * <p>Called by a caller with what no format hands it, it answers as of {@link Form#HYPHENATED} where
         * {@code format} is null, and a {@link Reason#SEPARATOR} at an index where the form holds no character of its
         * own, a digit's place or a negative one, says {@code expected '-' at index} and the index. It throws nothing
         * of its own.
         */
        static ReadRefusal throwing() {
            return ThrowingRefusals.READ;
        }
    }

    /**
     * What a write of a {@link UuidFormat} throws in place of a value it refuses: the format is built with one
     * ({@link UuidFormat.Builder#writeRefusal}), and throws what it answers. A write refuses where the format's read would
     * refuse the text it would write: a UUID the options refuse, and a {@code String} that is not a UUID's form or names
     * one they refuse. Every 128 bits have a text, so no value is refused for want of one, and a value is never refused as
     * syntax. Each method is handed the text of what the write was asked to write, then the format that refused, then
     * why; it answers the exception to throw, and no value. A write of a {@code String} hands the caller's own text, the
     * same reference. A write of a {@link java.util.UUID} or of its halves hands the library's spelling of it, the text
     * its write would have written: the format's form in lower case, the same whatever the format's other options.
     * The spelling is made only when the refusal is to be called, and is a view of the two halves, so that no
     * {@code String} is made unless the caller makes one. It is called only where a write refuses, and the sink is then as
     * it was. Both methods are required, with no default. An answer of null is thrown, and so is a
     * {@link NullPointerException}.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, a {@code String} given to be written, which the format's read refuses for
         * {@code reason} at {@code index}, an index into {@code text}.
         *
         * @param format the format whose write refused it
         */
        RuntimeException syntax(CharSequence text, UuidFormat format, Reason reason, int index);

        /**
         * The exception for a UUID the format's options refuse, given to be written as a {@code String}, as a
         * {@link java.util.UUID} or as its halves, into a {@link StringBuilder} or a {@code byte[]}, which breaks
         * {@code constraint}, the first option in judging order it breaks. {@code text} is all of the UUID, of the
         * format's form, whether it is the caller's own or the library's spelling. The variant and the version found
         * are handed whichever option refused, as a read's refusal is handed them.
         *
         * @param format the format whose write refused it
         * @param variant the UUID's variant, as {@link Uuids#variant(java.util.UUID)} answers it and
         *        {@link UuidFormat.Builder#variants} takes it; its ordinal is not {@link java.util.UUID#variant()}'s
         *        number (see {@link UuidVariant})
         * @param version the four version bits as written, 0 to 15, the first hexadecimal digit of the third group, at
         *        index 14 of the text, 12 under {@link Form#COMPACT} and 15 under {@link Form#BRACED}, as
         *        {@link UuidFormat.Builder#versions} takes a version: handed whatever the variant, and a version only where
         *        {@code variant} is {@link UuidVariant#IETF}, where {@link Uuids#version(java.util.UUID)} answers it;
         *        of another variant that answers none
         */
        RuntimeException constraint(CharSequence text, UuidFormat format, Constraint constraint, UuidVariant variant,
                long version);

        /**
         * The refusal a format writes with where it is given none: a {@link UuidSyntaxException} or a
         * {@link UuidConstraintException}, holding nothing of the value or the text.
         *
         * <p>Called by a caller with what no format hands it, it answers as {@link ReadRefusal#throwing()} does: as of
         * {@link Form#HYPHENATED} where {@code format} is null, and {@code expected '-' at index} and the index for a
         * {@link Reason#SEPARATOR} where the form holds no character of its own.
         */
        static WriteRefusal throwing() {
            return ThrowingRefusals.WRITE;
        }
    }

    /**
     * The options of a {@link UuidFormat} and its refusals, each unset, the default form or the library's until given;
     * an option given
     * twice is the second. A list is the set it holds, so an empty one admits no UUID and is refused, where an unset
     * one admits every UUID.
     */
    public static final class Builder {

        private Form form = Form.HYPHENATED;
        /** Each null where unset. */
        private List<UuidVariant> variants;
        private List<Long> versions;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /**
         * The form read and written: {@link Form#HYPHENATED} unless it is given. Every form admits every UUID, so no
         * form conflicts with {@code variants} or {@code versions}, and {@link #validate} reports nothing of it.
         *
         * @throws NullPointerException if {@code form} is null, naming it
         */
        public Builder form(Form form) {
            this.form = Objects.requireNonNull(form, "form");
            return this;
        }

        /**
         * The variants admitted; unset, every variant is.
         *
         * @throws NullPointerException if {@code variants} is null or holds a null; its message is the JDK's, or
         *         there is none, so it may not name the argument
         */
        public Builder variants(Collection<UuidVariant> variants) {
            this.variants = List.copyOf(variants);
            return this;
        }

        /**
         * The variants admitted, as {@link #variants(Collection)} takes them.
         *
         * @throws NullPointerException as {@link #variants(Collection)} throws it
         */
        public Builder variants(UuidVariant... variants) {
            return variants(Arrays.asList(variants));
        }

        /**
         * The versions admitted, each 0 to 15; unset, every version is. Set, it admits only the
         * {@link UuidVariant#IETF} variant, the only one in which a UUID has a version. A {@code long}, so that a value
         * of any width is judged as given, never narrowed into the range on its way in.
         *
         * @throws NullPointerException if {@code versions} is null or holds a null; its message is the JDK's, or
         *         there is none, so it may not name the argument
         */
        public Builder versions(Collection<Long> versions) {
            this.versions = List.copyOf(versions);
            return this;
        }

        /**
         * The versions admitted, as {@link #versions(Collection)} takes them.
         *
         * @throws NullPointerException if {@code versions} is null; its message is the JDK's, so it may not name the
         *         argument
         */
        public Builder versions(long... versions) {
            this.versions = Arrays.stream(versions).boxed().toList();
            return this;
        }

        /** What a read throws in place of a UUID it refuses: {@link ReadRefusal#throwing()} until given. */
        public Builder readRefusal(ReadRefusal refusal) {
            readRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /** What a write throws in place of a value it refuses: {@link WriteRefusal#throwing()} until given. */
        public Builder writeRefusal(WriteRefusal refusal) {
            writeRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /**
         * Judges the options set so far and calls {@code refusal} once for each violation, in this order:
         * {@code variants}, then {@code versions}, set to an empty list, as {@code EMPTY}; each value of
         * {@code versions} outside 0 to 15, in the order given, as {@code VERSIONS} {@code OUT_OF_RANGE} with that
         * value; then {@code versions} set while {@code variants} is set without {@link UuidVariant#IETF}, as
         * {@code VERSIONS} {@code CONFLICT} with {@code VARIANTS}. Where either list is empty there is no
         * {@code CONFLICT}: the empty list is what is wrong, and is reported as {@code EMPTY}. Options a format can be
         * built with call it not at all. It builds nothing and throws nothing of its own: what {@code refusal} throws
         * ends it.
         *
         * @throws NullPointerException if {@code refusal} is null
         */
        public void validate(UuidOptionRefusal refusal) {
            Objects.requireNonNull(refusal, "refusal");
            if (variants != null && variants.isEmpty()) {
                refusal.refuse(Option.VARIANTS, Violation.EMPTY, null, 0);
            }
            if (versions == null) {
                return;
            }
            if (versions.isEmpty()) {
                refusal.refuse(Option.VERSIONS, Violation.EMPTY, null, 0);
            }
            for (long version : versions) {
                if (version < 0 || version >= VERSIONS) {
                    refusal.refuse(Option.VERSIONS, Violation.OUT_OF_RANGE, null, version);
                }
            }
            if (!versions.isEmpty() && variants != null && !variants.isEmpty()
                    && !variants.contains(UuidVariant.IETF)) {
                refusal.refuse(Option.VERSIONS, Violation.CONFLICT, Option.VARIANTS, 0);
            }
        }

        /**
         * The format of these options and refusals: {@link #validate} with a refusal that throws at the first
         * violation.
         *
         * @throws IllegalArgumentException naming the option, where {@code variants} or {@code versions} is empty,
         *         {@code versions} holds a value outside 0 to 15, or is set while {@code variants} is set without
         *         {@link UuidVariant#IETF}: each would admit nothing
         */
        public UuidFormat build() {
            validate(this::refuse);
            return new UuidFormat(this);
        }

        private void refuse(Option option, Violation violation, Option other, long value) {
            throw new IllegalArgumentException(switch (violation) {
                case EMPTY -> option.name().toLowerCase(Locale.ROOT) + " is empty, so the format would admit nothing";
                case OUT_OF_RANGE -> "versions holds " + value + ", outside 0-15, the versions a UUID can have";
                case CONFLICT -> "versions is set and variants " + variants + " does not hold IETF, the only "
                        + "variant in which a UUID has a version, so the format would admit nothing";
            });
        }
    }
}
