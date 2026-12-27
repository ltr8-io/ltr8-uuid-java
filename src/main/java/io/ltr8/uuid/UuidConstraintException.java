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
 * Thrown by {@link UuidFormat.ReadRefusal#throwing()} and {@link UuidFormat.WriteRefusal#throwing()}, a
 * {@link UuidFormat}'s refusals unless it is given others, when the text, or a value written, is a UUID and the
 * format's options refuse it: a different type from {@link UuidSyntaxException} so that text not of the form and a
 * UUID outside the options are told apart. {@link #constraint()} names the option; the message is for reading, and
 * may change. It holds nothing of the text, the UUID among it, and is safe to log: a caller that must have the UUID
 * gives a {@link UuidFormat.ReadRefusal}, whose {@link UuidFormat.ReadRefusal#constraint} is handed its text, or a
 * {@link UuidFormat.WriteRefusal}.
 */
public final class UuidConstraintException extends UuidParserException {

    /**
     * The option that refused the UUID, in the order a format judges them. A minor version may add a constraint; a
     * caller that matches every constraint keeps a default arm. A new kind of refusal, a new subtype of
     * {@link UuidParserException}, is a change a caller sees: it breaks a switch over that type with no {@code default}.
     */
    public enum Constraint {

        /** The UUID's {@link Uuids#variant} is not one {@code variants} admits. */
        VARIANTS,

        /**
         * The UUID's {@link Uuids#version} is not one {@code versions} admits, or it has none, being of a variant other
         * than {@link UuidVariant#IETF}.
         */
        VERSIONS
    }

    private final Constraint constraint;

    UuidConstraintException(Constraint constraint) {
        super(switch (constraint) {
            case VARIANTS -> "expected a UUID of a variant the format admits";
            case VERSIONS -> "expected a UUID of a version the format admits";
        });
        this.constraint = constraint;
    }

    /** The option that refused the UUID. */
    public Constraint constraint() {
        return constraint;
    }
}
