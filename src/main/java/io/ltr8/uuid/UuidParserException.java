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
 * A refusal of a read or a write of a {@link UuidFormat}, by its default refusals: {@link UuidSyntaxException} for
 * text that is not a UUID's 36-character form, and {@link UuidConstraintException} for a UUID a format's options
 * refuse. These two are every kind there is, so a caller catches this one type and switches over it with no
 * {@code default}, the compiler checking that every kind is matched; or catches {@link IllegalArgumentException},
 * which this extends. Its name is the one released, a parse's, kept so that a caller's {@code catch} still compiles.
 *
 * <pre>{@code
 * try {
 *     format.readUuid(text);
 * } catch (UuidParserException e) {
 *     switch (e) {
 *         case UuidSyntaxException s -> ... s.reason(), s.index() ...
 *         case UuidConstraintException c -> ... c.constraint() ...
 *     }
 * }
 * }</pre>
 *
 * <p>A minor version may add a kind, a new permitted subtype, and that is a change a caller sees: it breaks a switch
 * with no {@code default}, which no longer compiles until the kind is matched.
 *
 * <p>Refusals are not meant to be serialized; no serialized form is kept between versions.
 */
public sealed abstract class UuidParserException extends IllegalArgumentException
        permits UuidSyntaxException, UuidConstraintException {

    UuidParserException(String message) {
        super(message);
    }
}
