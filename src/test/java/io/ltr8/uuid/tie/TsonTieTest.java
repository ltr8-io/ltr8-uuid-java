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
package io.ltr8.uuid.tie;

import static java.lang.invoke.MethodType.methodType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.uuid.UuidConstraintException;
import io.ltr8.uuid.UuidConstraintException.Constraint;
import io.ltr8.uuid.UuidFormat;
import io.ltr8.uuid.UuidFormat.ReadRefusal;
import io.ltr8.uuid.UuidFormat.WriteRefusal;
import io.ltr8.uuid.UuidSyntaxException;
import io.ltr8.uuid.UuidSyntaxException.Reason;
import io.ltr8.uuid.UuidValue;
import io.ltr8.uuid.UuidVariant;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * A caller shaped as TSON's tie: a type's facets, as TSON's {@code UuidType} holds them, made into one configured
 * format, and a field's Java type bound to method handles on it, {@code (CharSequence)T} and
 * {@code (StringBuilder,T)void}, by signature and with no table or name: the read is the one public method of shape
 * {@code (CharSequence)T}, and the write the one of shape {@code (StringBuilder,T)void}, as TSON's tie finds them. None
 * is a fault, and so are two. A type of the caller's own is read through the one method that takes a text and the
 * value function the caller gives, inserted when the tie is made, and written through the write of shape
 * {@code (StringBuilder, parts...)void}, its parts the record's components, in order. No part of it is the library's;
 * the record copies the shape of TSON's, but for its type chain, and nothing of TSON is used.
 */
class TsonTieTest {

    /** The facets, as TSON's {@code UuidType} holds them: {@code version}, a count, admitting one version. */
    record UuidType(Optional<Long> version) {
    }

    /** The facets made into one configured format. */
    static UuidFormat configure(UuidType facets) {
        UuidFormat.Builder builder = UuidFormat.builder();
        facets.version().ifPresent(builder::versions);
        return builder.build();
    }

    record Tie(MethodHandle read, MethodHandle write) {
    }

    private static final MethodHandles.Lookup PUBLIC = MethodHandles.publicLookup();

    /** The one public method of the format of this shape; none, or two, is a fault the tie refuses. */
    static Method byShape(Class<?> returns, Class<?>... parameters) throws NoSuchMethodException {
        Method found = null;
        for (Method method : UuidFormat.class.getMethods()) {
            if (!Modifier.isStatic(method.getModifiers()) && method.getReturnType() == returns
                    && Arrays.equals(method.getParameterTypes(), parameters)) {
                if (found != null) {
                    throw new IllegalStateException("two methods of one shape: " + found + " and " + method);
                }
                found = method;
            }
        }
        if (found == null) {
            throw new NoSuchMethodException("no method " + returns.getSimpleName() + Arrays.toString(parameters));
        }
        return found;
    }

    /** The read and the write of {@code type}, found by shape alone; a type with no read or no write is refused here. */
    static Tie tie(UuidFormat format, Class<?> type) throws ReflectiveOperationException {
        MethodHandle read = PUBLIC.unreflect(byShape(type, CharSequence.class)).bindTo(format);
        MethodHandle write = PUBLIC.unreflect(byShape(void.class, StringBuilder.class, type)).bindTo(format);
        return new Tie(read, write);
    }

    /**
     * The read and the write of a record of the caller's own: the one read that takes a text and a function
     * {@code value} is an instance of, {@code value} inserted here, and the write of the record's components, in
     * order, as the value function is handed them.
     */
    static Tie tieRecord(UuidFormat format, Class<? extends Record> type, Object value, MethodHandles.Lookup lookup)
            throws ReflectiveOperationException {
        Method readValue = null;
        for (Method method : UuidFormat.class.getMethods()) {
            Class<?>[] parameters = method.getParameterTypes();
            if (parameters.length == 2 && parameters[0] == CharSequence.class && parameters[1].isInterface()
                    && parameters[1].isInstance(value) && method.getReturnType() == Object.class) {
                if (readValue != null) {
                    throw new IllegalStateException("two reads take " + value + ": " + readValue + " and " + method);
                }
                readValue = method;
            }
        }
        if (readValue == null) {
            throw new NoSuchMethodException("no read takes " + value);
        }
        MethodHandle read = MethodHandles.insertArguments(PUBLIC.unreflect(readValue).bindTo(format), 1, value)
                .asType(methodType(type, CharSequence.class));
        RecordComponent[] components = type.getRecordComponents();
        Class<?>[] parts = new Class<?>[components.length + 1];
        parts[0] = StringBuilder.class;
        MethodHandle[] accessors = new MethodHandle[components.length];
        int[] reorder = new int[components.length + 1];
        for (int i = 0; i < components.length; i++) {
            parts[i + 1] = components[i].getType();
            accessors[i] = lookup.unreflect(components[i].getAccessor());
            reorder[i + 1] = 1;
        }
        MethodHandle byParts = PUBLIC.unreflect(byShape(void.class, parts)).bindTo(format);
        MethodHandle write = MethodHandles.permuteArguments(MethodHandles.filterArguments(byParts, 1, accessors),
                methodType(void.class, StringBuilder.class, type), reorder);
        return new Tie(read, write);
    }

    private static final String V4 = "919108f7-52d1-4320-9bac-f847db4148a8";
    private static final String V7 = "017f22e2-79b0-7cc3-98c4-dc0c0c07398f";
    /** Of the variant NCS_COMPATIBLE, whose four bits where a version would be hold 4, which are no version. */
    private static final String NCS = "919108f7-52d1-4320-7bac-f847db4148a8";
    private static final UuidType ANY = new UuidType(Optional.empty());
    private static final UuidType VERSION_7 = new UuidType(Optional.of(7L));

    @Test
    void eachHandleIsOfTheExactTypeAndATypeNotReadIsRefusedAtConfiguration() throws ReflectiveOperationException {
        for (Class<?> type : new Class<?>[] {UUID.class, String.class}) {
            Tie tie = tie(configure(ANY), type);
            assertEquals(methodType(type, CharSequence.class), tie.read().type());
            assertEquals(methodType(void.class, StringBuilder.class, type), tie.write().type());
        }
        assertThrows(NoSuchMethodException.class, () -> tie(configure(ANY), long.class));
        assertThrows(NoSuchMethodException.class, () -> tie(configure(ANY), CharSequence.class));
        assertThrows(IllegalStateException.class, () -> tie(configure(ANY), boolean.class),
                "isValid and isWritable of a text have one shape, a read of boolean");
        assertThrows(IllegalStateException.class, () -> tie(configure(ANY), Optional.class),
                "tryReadUuid and tryReadString have one erased shape");
    }

    @Test
    void aUuidFieldReadsAndWritesAUuidUnderItsVersion() throws Throwable {
        Tie tie = tie(configure(VERSION_7), UUID.class);
        UUID read = (UUID) tie.read().invokeExact((CharSequence) V7.toUpperCase(java.util.Locale.ROOT));
        assertEquals(UUID.fromString(V7), read);
        StringBuilder sink = new StringBuilder();
        tie.write().invokeExact(sink, read);
        assertEquals(V7, sink.toString(), "written in lower case");
        UuidConstraintException refused = assertThrows(UuidConstraintException.class, () -> {
            UUID unused = (UUID) tie.read().invokeExact((CharSequence) V4);
        });
        assertEquals(Constraint.VERSIONS, refused.constraint());
        StringBuilder untouched = new StringBuilder("x");
        assertThrows(UuidConstraintException.class, () -> {
            tie.write().invokeExact(untouched, UUID.fromString(V4));
        });
        assertEquals("x", untouched.toString(), "a refused write appends nothing");
    }

    /** A {@code String} field keeps the text as given: every option judges it, and its write appends it. */
    @Test
    void aStringFieldIsJudgedByEveryOptionAndKeptAsGiven() throws Throwable {
        Tie text = tie(configure(VERSION_7), String.class);
        String mixed = "017F22E2-79b0-7cc3-98c4-DC0C0C07398F";
        String read = (String) text.read().invokeExact((CharSequence) mixed);
        assertEquals(mixed, read);
        StringBuilder sink = new StringBuilder();
        text.write().invokeExact(sink, read);
        assertEquals(mixed, sink.toString());
        UuidSyntaxException refused = assertThrows(UuidSyntaxException.class, () -> {
            text.write().invokeExact(sink, "{" + V7 + "}");
        });
        assertEquals(Reason.DIGIT, refused.reason());
        assertEquals(0, refused.index());
        assertThrows(UuidConstraintException.class, () -> {
            text.write().invokeExact(sink, V4);
        });
        assertEquals(mixed, sink.toString());
    }

    /** A UUID of the caller's own, held as its two halves, and one that keeps the version it was read with. */
    record Halves(long most, long least) {
    }

    @Test
    void aTypeOfTheCallersOwnIsReadThroughItsValueFunctionAndWrittenByItsParts() throws Throwable {
        Tie halves = tieRecord(configure(VERSION_7), Halves.class, (UuidValue<Halves>) Halves::new,
                MethodHandles.lookup());
        assertEquals(methodType(Halves.class, CharSequence.class), halves.read().type());
        assertEquals(methodType(void.class, StringBuilder.class, Halves.class), halves.write().type());
        Halves read = (Halves) halves.read().invokeExact((CharSequence) V7);
        UUID uuid = UUID.fromString(V7);
        assertEquals(new Halves(uuid.getMostSignificantBits(), uuid.getLeastSignificantBits()), read);
        StringBuilder sink = new StringBuilder();
        halves.write().invokeExact(sink, read);
        assertEquals(V7, sink.toString());
        assertThrows(UuidConstraintException.class, () -> {
            halves.write().invokeExact(new StringBuilder(), new Halves(0, 0));
        }, "the halves are judged by the options as the value is");
        assertThrows(NoSuchMethodException.class, () -> tieRecord(configure(ANY), Halves.class, "not a function",
                MethodHandles.lookup()), "a value function the format does not take is refused at configuration");
    }

    /**
     * TSON words its own refusals, and quotes the text and names the version found and the one expected: a read refusal
     * and a write refusal given to the format are handed what that takes, the text, the caller's own on a read and the
     * library's spelling of the value on a write, the variant and the version found, so that the text is not read
     * again, and the format, from which the version expected is read back, so that one refusal serves every format it
     * is given to. A refused read builds the caller's exception alone.
     */
    @Test
    void theCallersDiagnosticsComeThroughTheRefusalsItGives() throws Throwable {
        final class AtomException extends RuntimeException {
            AtomException(String message) {
                super(message);
            }
        }
        UuidFormat format = UuidFormat.builder().versions(7).readRefusal(new ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason,
                    int index) {
                return new AtomException(text.subSequence(from, to) + " is not a valid UUID");
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format,
                    Constraint constraint, UuidVariant variant, long version) {
                return new AtomException(text.subSequence(from, to) + found(variant, version) + ", expected version "
                        + expected(format));
            }
        }).writeRefusal(new WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, UuidFormat format, Reason reason, int index) {
                return new AtomException(text + " is not a UUID's text");
            }

            @Override
            public RuntimeException constraint(CharSequence text, UuidFormat format, Constraint constraint,
                    UuidVariant variant, long version) {
                return new AtomException(text + found(variant, version) + ", expected version " + expected(format));
            }
        }).build();
        Tie tie = tie(format, UUID.class);
        assertEquals(V4 + " is version 4, expected version 7", assertThrows(AtomException.class, () -> {
            UUID unused = (UUID) tie.read().invokeExact((CharSequence) V4);
        }).getMessage());
        assertEquals("x is not a valid UUID", assertThrows(AtomException.class, () -> {
            UUID unused = (UUID) tie.read().invokeExact((CharSequence) "x");
        }).getMessage());
        assertEquals(NCS + " has no version, expected version 7", assertThrows(AtomException.class, () -> {
            UUID unused = (UUID) tie.read().invokeExact((CharSequence) NCS);
        }).getMessage(), "the four bits of another variant are no version");
        assertEquals(V4 + " is version 4, expected version 7", assertThrows(AtomException.class, () -> {
            tie.write().invokeExact(new StringBuilder(), UUID.fromString(V4.toUpperCase(java.util.Locale.ROOT)));
        }).getMessage(), "the library spells a refused UUID in lower case");
        Tie text = tie(format, String.class);
        assertEquals(V4 + " is version 4, expected version 7", assertThrows(AtomException.class, () -> {
            text.write().invokeExact(new StringBuilder(), V4);
        }).getMessage());
        assertEquals("x is not a UUID's text", assertThrows(AtomException.class, () -> {
            text.write().invokeExact(new StringBuilder(), "x");
        }).getMessage());
    }

    /** The version found, which is one only in RFC 9562's variant: the refusal is handed both. */
    private static String found(UuidVariant variant, long version) {
        return variant != UuidVariant.IETF ? " has no version" : " is version " + version;
    }

    /** The version a format of one version admits, read back from the format the refusal is handed. */
    private static long expected(UuidFormat format) {
        return format.versions().orElseThrow().get(0);
    }
}
