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
import io.ltr8.uuid.UuidFormat.ReadRefusal;
import io.ltr8.uuid.UuidSyntaxException.Reason;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * What a caller's read refusal answered, carried out of the read: the format throws what a {@link ReadRefusal}
 * answers, so a test whose refusal stands for a result answers this, holding it, and {@link #read} takes it back. It
 * has no stack trace, so that a refusal answered with one it holds allocates nothing.
 */
final class Answered extends RuntimeException {

    private final Object answer;

    Answered(Object answer) {
        super("answered", null, false, false);
        this.answer = answer;
    }

    Object answer() {
        return answer;
    }

    /** A refusal of a syntax refusal, given what a {@link ReadRefusal} is, that answers a result. */
    @FunctionalInterface
    interface SyntaxAnswer {
        Object syntax(CharSequence text, int from, int to, Reason reason, int index);
    }

    /** A refusal of a constraint refusal, given what a {@link ReadRefusal} is, that answers a result. */
    @FunctionalInterface
    interface ConstraintAnswer {
        Object constraint(CharSequence text, int from, int to, Constraint constraint, long most, long least);
    }

    /** The read refusal that answers each kind with what its function returns, carried in an {@code Answered}. */
    static ReadRefusal of(SyntaxAnswer syntax, ConstraintAnswer constraint) {
        return new ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason,
                    int index) {
                return new Answered(syntax.syntax(text, from, to, reason, index));
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format,
                    Constraint broken, UuidVariant variant, long version) {
                UUID refused = UuidFormat.STANDARD.readUuid(text, from, to);
                long most = refused.getMostSignificantBits();
                long least = refused.getLeastSignificantBits();
                return new Answered(constraint.constraint(text, from, to, broken, most, least));
            }
        };
    }

    /** What {@code read} answers, or what its refusal answered where it refused through {@link #of}. */
    @SuppressWarnings("unchecked")
    static <T> T read(Supplier<T> read) {
        try {
            return read.get();
        } catch (Answered answered) {
            return (T) answered.answer();
        }
    }
}
