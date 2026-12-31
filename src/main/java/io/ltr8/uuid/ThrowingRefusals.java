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
import io.ltr8.uuid.UuidFormat.ReadRefusal;
import io.ltr8.uuid.UuidFormat.WriteRefusal;
import io.ltr8.uuid.UuidSyntaxException.Reason;

/**
 * {@link ReadRefusal#throwing()} and {@link WriteRefusal#throwing()}: the one place a format's default exceptions are
 * built, so that their constructors stay out of the public surface and a caller wanting them binds these.
 */
final class ThrowingRefusals {

    static final ReadRefusal READ = new ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason,
                int index) {
            return new UuidSyntaxException(reason, index, reason == Reason.LENGTH
                    ? UuidFormat.codePoints(text, from, to) : 0, form(format), index - from);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format,
                Constraint constraint, UuidVariant variant, long version) {
            return new UuidConstraintException(constraint);
        }
    };

    static final WriteRefusal WRITE = new WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, UuidFormat format, Reason reason, int index) {
            return new UuidSyntaxException(reason, index, reason == Reason.LENGTH
                    ? CodePoints.length(text, 0, text.length()) : 0, form(format), index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, UuidFormat format, Constraint constraint,
                UuidVariant variant, long version) {
            return new UuidConstraintException(constraint);
        }
    };

    private ThrowingRefusals() {
    }

    /**
     * The form of a refusal's message: the format's, or {@link UuidFormat.Form#HYPHENATED} where a caller hands no
     * format, as the message was before there were forms.
     */
    private static UuidFormat.Form form(UuidFormat format) {
        return format == null ? UuidFormat.Form.HYPHENATED : format.form();
    }
}
