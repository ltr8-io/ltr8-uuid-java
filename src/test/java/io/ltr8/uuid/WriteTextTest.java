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
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The text written from the two halves into the caller's buffer is {@link UUID#toString()}'s, lower case and
 * hyphenated, reads back to the same UUID, and touches nothing outside its 36 places.
 */
class WriteTextTest {

    static Stream<UUID> uuids() {
        Random random = new Random(9562);
        return Stream.concat(Stream.of(Uuids.NIL, Uuids.MAX,
                UuidFormat.STANDARD.readUuid("01234567-89AB-CDEF-FEDC-BA9876543210")),
                Stream.generate(() -> new UUID(random.nextLong(), random.nextLong())).limit(200));
    }

    @ParameterizedTest
    @MethodSource("uuids")
    void theOctetsWrittenAreTheTextOfUuidToStringAndNothingElseChanges(UUID uuid) {
        byte[] buffer = new byte[44];
        Arrays.fill(buffer, (byte) '*');
        assertEquals(41, UuidFormat.STANDARD.write(buffer, 5, uuid.getMostSignificantBits(),
                uuid.getLeastSignificantBits()));
        assertEquals("*****" + uuid + "***", new String(buffer, StandardCharsets.US_ASCII));
        assertEquals(uuid, UuidFormat.STANDARD.readUuid(buffer, 5, 41));
    }

    @ParameterizedTest
    @MethodSource("uuids")
    void theTextAppendedIsTheTextOfUuidToString(UUID uuid) {
        StringBuilder builder = new StringBuilder("id=");
        UuidFormat.STANDARD.write(builder, uuid.getMostSignificantBits(), uuid.getLeastSignificantBits());
        assertEquals("id=" + uuid, builder.toString());
        assertEquals(uuid, UuidFormat.STANDARD.readUuid(builder, 3, 39));
    }

    @Test
    void aBufferTooShortFromTheOffsetIsRefusedBeforeAnythingIsWritten() {
        byte[] buffer = new byte[40];
        assertThrows(IndexOutOfBoundsException.class, () -> UuidFormat.STANDARD.write(buffer, 5, -1L, -1L));
        assertThrows(IndexOutOfBoundsException.class, () -> UuidFormat.STANDARD.write(buffer, -1, -1L, -1L));
        assertThrows(IndexOutOfBoundsException.class, () -> UuidFormat.STANDARD.write(new byte[35], 0, -1L, -1L));
        assertArrayEquals(new byte[40], buffer);
        assertEquals(40, UuidFormat.STANDARD.write(buffer, 4, -1L, -1L));
    }

    @Test
    void aNullDestinationIsRefusedNamingIt() {
        assertEquals("destination", assertThrows(NullPointerException.class,
                () -> UuidFormat.STANDARD.write((byte[]) null, 0, 0L, 0L)).getMessage());
        assertEquals("sink", assertThrows(NullPointerException.class,
                () -> UuidFormat.STANDARD.write((StringBuilder) null, 0L, 0L)).getMessage());
    }
}
