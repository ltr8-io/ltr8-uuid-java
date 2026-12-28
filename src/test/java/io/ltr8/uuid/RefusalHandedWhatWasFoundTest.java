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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.uuid.UuidConstraintException.Constraint;
import io.ltr8.uuid.UuidFormat.ReadRefusal;
import io.ltr8.uuid.UuidFormat.WriteRefusal;
import io.ltr8.uuid.UuidSyntaxException.Reason;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/**
 * A caller's constraint refusal is handed the variant and the version found, read from the UUID's bits: for each
 * constraint, through every read and every write, for every variant and every value of the four version bits, those of
 * a variant with no version among them. What it is handed is set against arithmetic on the UUID done here, and not
 * against the library's own functions; and the library's own refusal is unchanged by it.
 */
class RefusalHandedWhatWasFoundTest {

    /** What one refusal was handed, for one call. */
    private record Handed(Constraint constraint, UuidVariant variant, long version) {
    }

    private static final RuntimeException ANSWER = new IllegalStateException("handed");

    /** A refusal of each kind that records what its constraint is handed; a syntax refusal fails the test. */
    private static final class Recording implements ReadRefusal, WriteRefusal {

        final List<Handed> handed = new ArrayList<>();

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason,
                int index) {
            throw new AssertionError(reason + " at " + index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format,
                Constraint constraint, UuidVariant variant, long version) {
            handed.add(new Handed(constraint, variant, version));
            return ANSWER;
        }

        @Override
        public RuntimeException syntax(CharSequence text, UuidFormat format, Reason reason, int index) {
            throw new AssertionError(reason + " at " + index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, UuidFormat format, Constraint constraint,
                UuidVariant variant, long version) {
            handed.add(new Handed(constraint, variant, version));
            return ANSWER;
        }
    }

    /** The variant of the top four bits of the low half, by RFC 9562's table, section 4.1. */
    private static UuidVariant variantOf(long least) {
        int top = (int) (least >>> 60);
        return top <= 0b0111 ? UuidVariant.NCS_COMPATIBLE : top <= 0b1011 ? UuidVariant.IETF
                : top <= 0b1101 ? UuidVariant.MICROSOFT_COMPATIBLE : UuidVariant.RESERVED_FUTURE;
    }

    /** Every value of the variant's four bits and of the version's, each with random bits beside them. */
    private static List<UUID> uuids() {
        List<UUID> uuids = new ArrayList<>();
        Random random = new Random(9562);
        for (int variantBits = 0; variantBits < 16; variantBits++) {
            for (int versionBits = 0; versionBits < 16; versionBits++) {
                for (int i = 0; i < 4; i++) {
                    long most = random.nextLong() & ~0xF000L | (long) versionBits << 12;
                    long least = random.nextLong() & 0x0FFFFFFFFFFFFFFFL | (long) variantBits << 60;
                    uuids.add(new UUID(most, least));
                }
            }
        }
        return uuids;
    }

    /** Every read and every write of {@code uuid} by {@code format}, each of which refuses it. */
    private static List<Consumer<UuidFormat>> forms(UUID uuid) {
        String lower = uuid.toString();
        String upper = lower.toUpperCase(Locale.ROOT);
        String padded = "xy" + upper + "z";
        byte[] octets = padded.getBytes(StandardCharsets.US_ASCII);
        long most = uuid.getMostSignificantBits();
        long least = uuid.getLeastSignificantBits();
        UuidValue<Object> value = (m, l) -> {
            throw new AssertionError("value function called for a UUID refused");
        };
        return List.of(
                f -> f.readUuid(lower),
                f -> f.readUuid(new StringBuilder(upper)),
                f -> f.readUuid(CharBuffer.wrap(padded), 2, 38),
                f -> f.readUuid(octets, 2, 38),
                f -> f.readValue(lower, value),
                f -> f.readValue(padded, 2, 38, value),
                f -> f.readValue(octets, 2, 38, value),
                f -> f.readString(upper),
                f -> f.readString(padded, 2, 38),
                f -> f.readString(octets, 2, 38),
                f -> f.scan(padded, 2, 38, value, UuidFormat.READ),
                f -> f.write(new StringBuilder(), uuid),
                f -> f.write(new StringBuilder(), most, least),
                f -> f.write(new StringBuilder(), lower),
                f -> f.write(new StringBuilder(), upper),
                f -> f.write(new byte[40], 2, uuid),
                f -> f.write(new byte[36], 0, most, least));
    }

    @Test
    void everyFormOfEachConstraintIsHandedTheVariantAndTheVersionFound() {
        EnumSet<UuidVariant> variants = EnumSet.noneOf(UuidVariant.class);
        boolean[][] versions = new boolean[UuidVariant.values().length][16];
        int calls = 0;
        for (UUID uuid : uuids()) {
            UuidVariant variant = variantOf(uuid.getLeastSignificantBits());
            long version = uuid.getMostSignificantBits() >>> 12 & 0xF;
            EnumSet<UuidVariant> others = EnumSet.complementOf(EnumSet.of(variant));
            List<Long> otherVersions = new ArrayList<>();
            for (long v = 0; v < 16; v++) {
                if (v != version) {
                    otherVersions.add(v);
                }
            }
            for (Constraint constraint : Constraint.values()) {
                Recording refusal = new Recording();
                UuidFormat.Builder builder = UuidFormat.builder().readRefusal(refusal).writeRefusal(refusal);
                // A UUID of another variant than IETF has no version, so versions refuses it whatever its four bits.
                UuidFormat format = (constraint == Constraint.VARIANTS ? builder.variants(others)
                        : builder.versions(otherVersions)).build();
                List<Consumer<UuidFormat>> forms = forms(uuid);
                for (Consumer<UuidFormat> form : forms) {
                    assertSame(ANSWER, assertThrows(IllegalStateException.class, () -> form.accept(format)),
                            uuid::toString);
                }
                assertEquals(forms.size(), refusal.handed.size(), uuid::toString);
                for (Handed handed : refusal.handed) {
                    assertEquals(new Handed(constraint, variant, version), handed, uuid::toString);
                }
                calls += refusal.handed.size();
            }
            variants.add(variant);
            versions[variant.ordinal()][(int) version] = true;
        }
        assertEquals(EnumSet.allOf(UuidVariant.class), variants);
        for (boolean[] each : versions) {
            for (boolean seen : each) {
                assertEquals(true, seen, "every value of the four bits in every variant");
            }
        }
        assertEquals(16 * 16 * 4 * 2 * 17, calls);
    }

    /**
     * A UUID of a variant other than IETF whose four bits are a version listed is refused for {@code versions}, since it
     * has no version, and is handed the four bits as written, the listed one, through every read and every write.
     * Beside it, the IETF UUID of the same bits is admitted by every write.
     */
    @Test
    void aVersionListedOfAnotherVariantIsHandedItsBits() {
        int calls = 0;
        for (UUID uuid : uuids()) {
            UuidVariant variant = variantOf(uuid.getLeastSignificantBits());
            long version = uuid.getMostSignificantBits() >>> 12 & 0xF;
            Recording refusal = new Recording();
            UuidFormat format = UuidFormat.builder().versions(version).readRefusal(refusal).writeRefusal(refusal)
                    .build();
            if (variant == UuidVariant.IETF) {
                assertEquals(true, format.isWritable(uuid), uuid::toString);
                StringBuilder sink = new StringBuilder();
                format.write(sink, uuid);
                assertEquals(uuid.toString(), sink.toString());
                continue;
            }
            assertEquals(false, format.isWritable(uuid), uuid::toString);
            List<Consumer<UuidFormat>> forms = forms(uuid);
            for (Consumer<UuidFormat> form : forms) {
                assertSame(ANSWER, assertThrows(IllegalStateException.class, () -> form.accept(format)),
                        uuid::toString);
            }
            assertEquals(forms.size(), refusal.handed.size(), uuid::toString);
            for (Handed handed : refusal.handed) {
                assertEquals(new Handed(Constraint.VERSIONS, variant, version), handed, uuid::toString);
            }
            calls += refusal.handed.size();
        }
        assertEquals(16 * 12 * 4 * 17, calls, "every value of the four bits in each of the three other variants");
    }

    /**
     * The four bits are handed whatever the variant, and are the version {@link Uuids#version} answers where the
     * variant is IETF; of another it answers none, and the refusal tells them apart by the variant it is handed.
     */
    @Test
    void theVersionHandedIsTheFourBitsAndAVersionInTheIetfVariantAlone() {
        for (UUID uuid : uuids()) {
            Recording refusal = new Recording();
            UuidFormat format = UuidFormat.builder().versions(16 - 1 - uuid.version() & 0xF).readRefusal(refusal)
                    .build();
            if (format.isValid(uuid.toString())) {
                continue;
            }
            assertThrows(IllegalStateException.class, () -> format.readUuid(uuid.toString()));
            Handed handed = refusal.handed.get(0);
            assertEquals(uuid.version(), handed.version(), "the JDK's four bits");
            assertEquals(Uuids.variant(uuid), handed.variant());
            OptionalInt version = Uuids.version(uuid);
            assertEquals(version.isPresent(), handed.variant() == UuidVariant.IETF, uuid::toString);
            if (version.isPresent()) {
                assertEquals(version.getAsInt(), handed.version(), uuid::toString);
                assertEquals(false, format.versions().orElseThrow().contains(handed.version()),
                        "comparable with the format's own versions, with no conversion");
            }
        }
    }

    /**
     * A format given both options, through every form. Where {@code versions} is set, {@code variants} holds
     * {@code IETF}, so a variant it refuses has no version and no UUID breaks the variant alone: two UUIDs that break
     * both are refused for the variant, which is judged first; one of an admitted variant with no version, and one of
     * {@code IETF} of a version not admitted, are refused for the version. Each is handed the variant and the four bits
     * found.
     */
    @Test
    void aFormatOfBothOptionsHandsTheFirstBrokenWithWhatWasFound() {
        Recording refusal = new Recording();
        UuidFormat format = UuidFormat.builder().variants(UuidVariant.IETF, UuidVariant.MICROSOFT_COMPATIBLE)
                .versions(4, 7).readRefusal(refusal).writeRefusal(refusal).build();
        // An NCS UUID whose bits read 5: it breaks both, and is refused for the variant.
        UUID both = UUID.fromString("919108f7-52d1-5320-7bac-f847db4148a8");
        // A Microsoft-compatible UUID whose bits read 6: the variant admitted, and no version, so it breaks the version
        // alone.
        UUID versionless = UUID.fromString("919108f7-52d1-6320-cbac-f847db4148a8");
        // A reserved UUID whose bits read 4, a version admitted had it one: it has no version, so it breaks both, and is
        // refused for the variant.
        UUID variantAlone = UUID.fromString("919108f7-52d1-4320-ebac-f847db4148a8");
        // An IETF UUID of version 1: it breaks the version alone.
        UUID versionAlone = UUID.fromString("919108f7-52d1-1320-9bac-f847db4148a8");
        List<Handed> expected = List.of(new Handed(Constraint.VARIANTS, UuidVariant.NCS_COMPATIBLE, 5),
                new Handed(Constraint.VERSIONS, UuidVariant.MICROSOFT_COMPATIBLE, 6),
                new Handed(Constraint.VARIANTS, UuidVariant.RESERVED_FUTURE, 4),
                new Handed(Constraint.VERSIONS, UuidVariant.IETF, 1));
        List<UUID> uuids = List.of(both, versionless, variantAlone, versionAlone);
        for (int i = 0; i < uuids.size(); i++) {
            UUID uuid = uuids.get(i);
            refusal.handed.clear();
            List<Consumer<UuidFormat>> forms = forms(uuid);
            for (Consumer<UuidFormat> form : forms) {
                assertSame(ANSWER, assertThrows(IllegalStateException.class, () -> form.accept(format)),
                        uuid::toString);
            }
            assertEquals(forms.size(), refusal.handed.size(), uuid::toString);
            for (Handed handed : refusal.handed) {
                assertEquals(expected.get(i), handed, uuid::toString);
            }
        }
        assertEquals(true, format.isWritable(UUID.fromString("919108f7-52d1-7320-9bac-f847db4148a8")));
    }

    /** A variant's ordinal is not the JDK's number for it, as {@link UuidVariant}'s Javadoc says. */
    @Test
    void theJdksVariantNumberIsNotTheOrdinal() {
        int[] jdk = {0, 2, 6, 7};
        for (UUID uuid : uuids()) {
            UuidVariant variant = variantOf(uuid.getLeastSignificantBits());
            assertEquals(jdk[variant.ordinal()], uuid.variant(), uuid::toString);
        }
        assertEquals(List.of(0, 1, 2, 3), List.of(UuidVariant.NCS_COMPATIBLE.ordinal(), UuidVariant.IETF.ordinal(),
                UuidVariant.MICROSOFT_COMPATIBLE.ordinal(), UuidVariant.RESERVED_FUTURE.ordinal()));
    }

    /**
     * The library's own refusal is unchanged: of its class alone, holding the constraint and nothing of the UUID, with
     * no cause, and the message it had, through every form.
     */
    @Test
    void theLibrarysOwnRefusalIsAsItWas() {
        for (UUID uuid : uuids()) {
            UuidVariant variant = variantOf(uuid.getLeastSignificantBits());
            for (Constraint constraint : Constraint.values()) {
                UuidFormat format = constraint == Constraint.VARIANTS
                        ? UuidFormat.builder().variants(EnumSet.complementOf(EnumSet.of(variant))).build()
                        : UuidFormat.builder().versions((uuid.version() + 1) & 0xF).build();
                String message = constraint == Constraint.VARIANTS ? "expected a UUID of a variant the format admits"
                        : "expected a UUID of a version the format admits";
                for (Consumer<UuidFormat> form : forms(uuid)) {
                    UuidConstraintException refused = assertThrows(UuidConstraintException.class,
                            () -> form.accept(format), uuid::toString);
                    assertEquals(UuidConstraintException.class, refused.getClass());
                    assertEquals(constraint, refused.constraint());
                    assertEquals(message, refused.getMessage());
                    assertNull(refused.getCause());
                }
            }
        }
    }
}
