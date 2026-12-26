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
     * The exception for the text over {@code [from, to)} of {@code text}, which is not a UUID's 36-character form.
     *
     * @param format the format whose read refused it
     * @param reason what was wrong, as {@link UuidSyntaxException#reason()} says it
     * @param index where, as {@link UuidSyntaxException#index()} says it: into {@code text} from its start, not into
     *        the range
     */
    RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason, int index);

    /**
     * The exception for a UUID the format's options refuse: the text over {@code [from, to)} of {@code text} is a
     * UUID's form, and the UUID it names breaks {@code constraint}, the first option in judging order it breaks. The
     * text is all of the UUID: its version is the digit at {@code from + 14}, its variant read from the one at
     * {@code from + 19}, and {@code UuidFormat.STANDARD.readUuid(text, from, to)} makes it.
     *
     * @param format the format whose read refused it, whose {@link UuidFormat#variants()} and
     *        {@link UuidFormat#versions()} say what it admits
     */
    RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format, Constraint constraint);

    /**
     * The refusal a format reads with where it is given none: a {@link UuidSyntaxException} for text not of the form
     * and a {@link UuidConstraintException} for a UUID the options refuse, each holding nothing of the text.
     */
    static ReadRefusal throwing() {
        return ThrowingRefusals.READ;
    }
}
