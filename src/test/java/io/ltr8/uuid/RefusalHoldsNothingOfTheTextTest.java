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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.uuid.UuidConstraintException.Constraint;
import io.ltr8.uuid.UuidSyntaxException.Reason;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A refusal holds nothing of the text, and is safe to log: its message states the reason, the index and the text's
 * length; no accessor answers anything made from the text, the UUID among it; and it has no cause and no suppressed
 * exception. Every path is taken: text and octets, whole and ranged, the throwing refusal and a reader, by the form
 * and by a constraint.
 */
class RefusalHoldsNothingOfTheTextTest {

    private static final UuidParser V7_ONLY = Uuids.parser().versions(7).build();

    private static final UuidParser IETF = Uuids.parser().variants(UuidVariant.IETF).build();

    /** Refused texts and the parser that refuses each, by every reason and every constraint. */
    private static final Map<String, UuidParser> REFUSED = Map.of(
            "919108f7x52d1-4320-9bac-f847db4148a8", UuidParser.ANY,
            "919108f7-52d1-4320-9bac-f847db4148ag", UuidParser.ANY,
            "919108f7-52d\u00E9-4320-9bac-f847db4148a8", UuidParser.ANY,
            "919108f7-52d1", UuidParser.ANY,
            "919108f7-52d1-4320-9bac-f847db4148a8abc", UuidParser.ANY,
            "919108f7-52d1-4320-9bac-f847db4148a8", V7_ONLY,
            "919108F7-52D1-4320-9BAC-F847DB4148A8", V7_ONLY,
            "919108f7-52d1-4320-1bac-f847db4148a8", IETF);

    @Test
    void noRefusalHoldsAPieceOfTheTextOrACause() throws Exception {
        Set<Reason> reasons = EnumSet.noneOf(Reason.class);
        Set<Constraint> constraints = EnumSet.noneOf(Constraint.class);
        int refusals = 0;
        for (Map.Entry<String, UuidParser> entry : REFUSED.entrySet()) {
            String text = entry.getKey();
            for (RuntimeException refused : refusals(entry.getValue(), text)) {
                assertNull(refused.getCause(), refused::getMessage);
                assertEquals(0, refused.getSuppressed().length, refused::getMessage);
                String message = refused.getMessage();
                for (String piece : pieces(text)) {
                    assertFalse(message.contains(piece), () -> text + ": " + message);
                }
                for (Method accessor : refused.getClass().getDeclaredMethods()) {
                    if (Modifier.isPublic(accessor.getModifiers()) && !Modifier.isStatic(accessor.getModifiers())) {
                        Object answer = accessor.invoke(refused);
                        assertTrue(answer instanceof Enum<?> || answer instanceof Integer, accessor::toString);
                    }
                }
                if (refused instanceof UuidSyntaxException syntax) {
                    reasons.add(syntax.reason());
                } else {
                    constraints.add(((UuidConstraintException) refused).constraint());
                }
                refusals++;
            }
        }
        assertEquals(EnumSet.allOf(Reason.class), reasons);
        assertEquals(EnumSet.allOf(Constraint.class), constraints);
        assertEquals(8 * 12, refusals);
    }

    /** Every piece of three characters of the text, in either case, so that a UUID written another way is caught. */
    private static List<String> pieces(String text) {
        List<String> pieces = new ArrayList<>();
        for (String cased : List.of(text, text.toLowerCase(Locale.ROOT), text.toUpperCase(Locale.ROOT))) {
            for (int i = 0; i + 3 <= cased.length(); i++) {
                pieces.add(cased.substring(i, i + 3));
            }
        }
        return pieces;
    }

    /** {@code text} refused by every path: text and octets, whole and ranged, thrown by a parse and by a reader. */
    private static List<RuntimeException> refusals(UuidParser parser, String text) {
        String buffer = "xy" + text + "z";
        int to = 2 + text.length();
        byte[] octets = text.getBytes(StandardCharsets.UTF_8);
        byte[] octetsBuffer = buffer.getBytes(StandardCharsets.UTF_8);
        int octetsTo = octetsBuffer.length - 1;
        UuidReader<UUID> reader = parser.reader(UUID::new, UuidRefusal.throwing());
        List<RuntimeException> refused = new ArrayList<>();
        for (Executable parse : List.<Executable>of(
                () -> parser.parse(text),
                () -> parser.parse(new StringBuilder(text)),
                () -> parser.parse(CharBuffer.wrap(text)),
                () -> parser.parse(buffer, 2, to),
                () -> parser.parse(octets, 0, octets.length),
                () -> parser.parse(octetsBuffer, 2, octetsTo),
                () -> parser.parse(text, UUID::new, UuidRefusal.throwing()),
                () -> parser.parse(new StringBuilder(buffer), 2, to, UUID::new, UuidRefusal.throwing()),
                () -> parser.parse(octetsBuffer, 2, octetsTo, UUID::new, UuidRefusal.throwing()),
                () -> reader.read(text),
                () -> reader.read(CharBuffer.wrap(buffer), 2, to),
                () -> reader.read(octetsBuffer, 2, octetsTo))) {
            refused.add(assertThrows(RuntimeException.class, parse, () -> text + " was not refused"));
        }
        return refused;
    }
}
