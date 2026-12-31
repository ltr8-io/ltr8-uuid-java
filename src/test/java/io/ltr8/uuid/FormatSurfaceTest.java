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
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.uuid.UuidFormat.ReadRefusal;
import io.ltr8.uuid.UuidFormat.WriteRefusal;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The format's surface is the one its rule makes: each read in three inputs, a whole sequence, a range of one and a
 * range of octets, each with a {@code tryRead} beside it; a write of each type into a {@link StringBuilder}, and of
 * the value and its halves into a {@code byte[]}; the options as accessors; and two refusals that answer an exception.
 * Nothing answers a value from a refusal, and nothing takes a value function but a read.
 */
class FormatSurfaceTest {

    @Test
    void theFormatHasExactlyTheMembersItsRuleMakes() {
        assertEquals(Set.of("field STANDARD", "field COMPACT", "field BRACED", "builder()",
                "readUuid(CharSequence)", "readUuid(CharSequence,int,int)", "readUuid(byte[],int,int)",
                "tryReadUuid(CharSequence)", "tryReadUuid(CharSequence,int,int)", "tryReadUuid(byte[],int,int)",
                "readValue(CharSequence,UuidValue)", "readValue(CharSequence,int,int,UuidValue)",
                "readValue(byte[],int,int,UuidValue)", "tryReadValue(CharSequence,UuidValue)",
                "tryReadValue(CharSequence,int,int,UuidValue)", "tryReadValue(byte[],int,int,UuidValue)",
                "readString(CharSequence)", "readString(CharSequence,int,int)", "readString(byte[],int,int)",
                "tryReadString(CharSequence)", "tryReadString(CharSequence,int,int)", "tryReadString(byte[],int,int)",
                "isValid(CharSequence)", "isValid(CharSequence,int,int)", "isValid(byte[],int,int)",
                "write(StringBuilder,UUID)", "write(StringBuilder,long,long)", "write(StringBuilder,String)",
                "write(byte[],int,UUID)", "write(byte[],int,long,long)", "isWritable(UUID)", "isWritable(long,long)",
                "isWritable(CharSequence)",
                "form()", "variants()", "versions()"), PublicSurfaceTest.publicMembers(UuidFormat.class));
        assertEquals(Set.of("form(Form)", "variants(Collection)", "variants(UuidVariant[])", "versions(Collection)",
                "versions(long[])", "readRefusal(ReadRefusal)", "writeRefusal(WriteRefusal)",
                "validate(UuidOptionRefusal)", "build()"), PublicSurfaceTest.publicMembers(UuidFormat.Builder.class));
    }

    @Test
    void eachReadIsNamedForWhatItAnswersAndEachTryReadIsItsOptional() throws NoSuchMethodException {
        for (Method method : UuidFormat.class.getMethods()) {
            String name = method.getName();
            if (name.startsWith("read")) {
                Class<?> answers = method.getReturnType();
                if (name.equals("readValue")) {
                    assertEquals(Object.class, answers, method::toString);
                } else {
                    assertEquals("read" + (answers == UUID.class ? "Uuid" : answers.getSimpleName()), name);
                }
                Method tried = UuidFormat.class.getMethod("try" + Character.toUpperCase(name.charAt(0))
                        + name.substring(1), method.getParameterTypes());
                assertEquals(Optional.class, tried.getReturnType(), tried::toString);
            }
        }
    }

    @Test
    void theRefusalsAnswerAnExceptionAndHaveNoDefault() {
        assertEquals(Set.of("syntax(CharSequence,int,int,UuidFormat,Reason,int)",
                "constraint(CharSequence,int,int,UuidFormat,Constraint,UuidVariant,long)", "throwing()"),
                PublicSurfaceTest.publicMembers(ReadRefusal.class));
        assertEquals(Set.of("syntax(CharSequence,UuidFormat,Reason,int)",
                "constraint(CharSequence,UuidFormat,Constraint,UuidVariant,long)",
                "throwing()"), PublicSurfaceTest.publicMembers(WriteRefusal.class));
        for (Class<?> refusal : new Class<?>[] {ReadRefusal.class, WriteRefusal.class}) {
            assertEquals(UuidFormat.class, refusal.getEnclosingClass(), "nested in the format, so that a class that "
                    + "implements two libraries' refusals imports both");
            assertTrue(refusal.isInterface() && Modifier.isPublic(refusal.getModifiers()), refusal::toString);
            assertFalse(refusal.isAnnotationPresent(FunctionalInterface.class));
            for (Method method : refusal.getMethods()) {
                if (!Modifier.isStatic(method.getModifiers())) {
                    assertTrue(Modifier.isAbstract(method.getModifiers()), method::toString);
                    assertEquals(RuntimeException.class, method.getReturnType(), method::toString);
                }
            }
        }
    }

    /**
     * Each host type has one read and one write in each plain shape a tie finds by signature, {@code (CharSequence)T},
     * {@code (CharSequence,int,int)T} and {@code (StringBuilder,T)void}: a {@code UUID} and a {@code String}, and no
     * other type has a write. A tie that finds a read by its erased shape alone also finds {@code isValid} and
     * {@code isWritable} of a text as two reads of {@code boolean}, and both {@code tryReadUuid} and
     * {@code tryReadString} as a read of {@code Optional}; none of those has a write, so a tie that needs both binds
     * neither. {@code isWritable} has no ranged form, since the write of a text takes none.
     */
    @Test
    void eachHostTypeHasOneReadAndOneWriteInEachPlainShape() {
        Map<Class<?>, List<String>> whole = new HashMap<>();
        Map<Class<?>, List<String>> ranged = new HashMap<>();
        Map<Class<?>, List<String>> written = new HashMap<>();
        for (Method method : UuidFormat.class.getMethods()) {
            if (Modifier.isStatic(method.getModifiers())) {
                continue;
            }
            Class<?>[] parameters = method.getParameterTypes();
            if (Arrays.equals(parameters, new Class<?>[] {CharSequence.class})) {
                whole.computeIfAbsent(method.getReturnType(), type -> new ArrayList<>()).add(method.getName());
            } else if (Arrays.equals(parameters, new Class<?>[] {CharSequence.class, int.class, int.class})) {
                ranged.computeIfAbsent(method.getReturnType(), type -> new ArrayList<>()).add(method.getName());
            } else if (parameters.length == 2 && parameters[0] == StringBuilder.class
                    && method.getReturnType() == void.class) {
                written.computeIfAbsent(parameters[1], type -> new ArrayList<>()).add(method.getName());
            }
        }
        whole.values().forEach(names -> names.sort(null));
        ranged.values().forEach(names -> names.sort(null));
        assertEquals(Map.of(UUID.class, List.of("readUuid"), String.class, List.of("readString"), boolean.class,
                List.of("isValid", "isWritable"), Optional.class, List.of("tryReadString", "tryReadUuid")), whole);
        assertEquals(Map.of(UUID.class, List.of("readUuid"), String.class, List.of("readString"), boolean.class,
                List.of("isValid"), Optional.class, List.of("tryReadString", "tryReadUuid")), ranged);
        assertEquals(Map.of(UUID.class, List.of("write"), String.class, List.of("write")), written);
    }

    @Test
    void theFormatAndItsBuilderAreFinalAndMadeOnlyByTheLibrary() {
        for (Class<?> type : new Class<?>[] {UuidFormat.class, UuidFormat.Builder.class}) {
            assertTrue(Modifier.isFinal(type.getModifiers()), type::toString);
            for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                assertFalse(Modifier.isPublic(constructor.getModifiers())
                        || Modifier.isProtected(constructor.getModifiers()), constructor::toString);
            }
        }
        assertEquals(0, UuidFormat.class.getTypeParameters().length, "a format is not generic in a host type");
    }

    @Test
    void onlyAReadTakesAValueFunction() {
        for (Method method : UuidFormat.class.getMethods()) {
            for (Class<?> parameter : method.getParameterTypes()) {
                if (parameter == UuidValue.class) {
                    assertTrue(method.getName().startsWith("readValue") || method.getName().startsWith("tryReadValue"),
                            method::toString);
                }
            }
        }
        for (Method method : UuidFormat.Builder.class.getMethods()) {
            for (Class<?> parameter : method.getParameterTypes()) {
                assertFalse(parameter == UuidValue.class, method::toString);
            }
        }
    }
}
