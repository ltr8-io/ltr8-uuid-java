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

/**
 * Makes the value of a UUID a read admits, from its two 64-bit halves: given to a read of a {@link UuidFormat},
 * {@link UuidFormat#readValue(CharSequence, UuidValue)}, in place of {@link java.util.UUID}'s constructor, so that the
 * caller decides what is built. {@code UUID::new} is one, and what {@link UuidFormat#readUuid(CharSequence)} reads
 * with. The format's options and refusals are on its builder; the value function is the one thing that varies from
 * one read to another.
 *
 * <p>A read calls it once for a text it admits, after the text is read and the format's options are judged, and
 * never for a text it refuses; {@code tryReadValue} calls it as {@code readValue} does, and {@code isValid} never. It
 * takes the halves and not the text, so it serves text and octets alike. A function that returns an instance it holds,
 * such as {@link Uuids#NIL} where both halves are 0, makes a read that allocates nothing. The writes of a format take
 * the same halves, {@link UuidFormat#write(StringBuilder, long, long)}, so a caller's own type goes both ways.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
public interface UuidValue<T> {

    /**
     * The value of the UUID whose most significant 64 bits are {@code most} and least significant {@code least}, as
     * {@link java.util.UUID#UUID(long, long)} takes them. What it returns is the read's result. A value function may
     * not answer null: every read through it, {@code readValue} and {@code tryReadValue} alike, throws a
     * {@link NullPointerException} whose message is {@code the value function answered null}, so an empty
     * {@code tryReadValue} always means a refusal.
     */
    T of(long most, long least);
}
