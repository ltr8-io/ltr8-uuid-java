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
import io.ltr8.uuid.UuidSyntaxException.Reason;

/**
 * What a write of a {@link UuidFormat} throws in place of a value it refuses: the format is built with one
 * ({@link UuidFormat.Builder#writeRefusal}), and throws what it answers. A write refuses where the format's read would
 * refuse the text it would write: a UUID the options refuse, and a {@code String} that is not a UUID's form or names
 * one they refuse. Every 128 bits have a text, so no value is refused for want of one, and a value is never refused as
 * syntax. Each method is handed what the write was asked to write, the text or the two halves, then the format that
 * refused, then why; it answers the exception to throw, and no value. It is called only where a write refuses, and
 * the sink is then as it was. Every method is required, with no default. An answer of null is thrown, and so is a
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
     * The exception for {@code text}, a {@code String} given to be written, which is a UUID's form and names the UUID
     * whose halves are {@code most} and {@code least}, which breaks {@code constraint}, the first option in judging
     * order it breaks.
     *
     * @param format the format whose write refused it
     */
    RuntimeException constraint(CharSequence text, UuidFormat format, Constraint constraint, long most, long least);

    /**
     * The exception for the UUID whose halves are {@code most} and {@code least}, given as a {@link java.util.UUID} or
     * as its halves, into a {@link StringBuilder} or a {@code byte[]}, which breaks {@code constraint}, the first
     * option in judging order it breaks. A {@code UUID} is handed as its halves, which are the whole of it, so that one
     * method serves both writes.
     *
     * @param format the format whose write refused it
     */
    RuntimeException constraint(long most, long least, UuidFormat format, Constraint constraint);

    /**
     * The refusal a format writes with where it is given none: a {@link UuidSyntaxException} or a
     * {@link UuidConstraintException}, holding nothing of the value or the text.
     */
    static WriteRefusal throwing() {
        return ThrowingRefusals.WRITE;
    }
}
