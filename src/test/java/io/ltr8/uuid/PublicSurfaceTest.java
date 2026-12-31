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

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.lang.module.ModuleDescriptor;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The public surface is exactly the one the project settled, so that nothing is added to it unnoticed. */
class PublicSurfaceTest {

    @Test
    void theOnlyPublicTypesAreTheSettled() throws Exception {
        Path root = Path.of(Uuids.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        String packageName = Uuids.class.getPackageName();
        Path dir = root.resolve(packageName.replace('.', '/'));
        Set<String> exported = new TreeSet<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                String name = file.getFileName().toString();
                if (!name.endsWith(".class") || name.equals("package-info.class")) {
                    continue;
                }
                String binary = packageName + "." + name.substring(0, name.length() - ".class".length());
                Class<?> type = Class.forName(binary);
                if (accessible(type)) {
                    exported.add(binary.substring(packageName.length() + 1));
                }
            }
        }
        assertEquals(Set.of("Uuids", "UuidParserException", "UuidSyntaxException", "UuidSyntaxException$Reason",
                "UuidVariant", "UuidConstraintException", "UuidConstraintException$Constraint", "UuidValue",
                "UuidOptionRefusal", "UuidOptionRefusal$Option", "UuidOptionRefusal$Violation", "UuidFormat",
                "UuidFormat$Builder", "UuidFormat$Form", "UuidFormat$ReadRefusal", "UuidFormat$WriteRefusal"), exported);
    }

    @Test
    void theFormIsOneOfThreeInOrderTheDefaultFirst() {
        assertEquals(Set.of("field HYPHENATED", "field COMPACT", "field BRACED", "values()", "valueOf(String)"),
                publicMembers(UuidFormat.Form.class));
        assertEquals(List.of(UuidFormat.Form.HYPHENATED, UuidFormat.Form.COMPACT, UuidFormat.Form.BRACED),
                List.of(UuidFormat.Form.values()));
    }

    @Test
    void uuidsHasExactlyTheSettledMembers() {
        assertEquals(Set.of("field NIL", "field MAX", "field OCTET_ORDER", "ofBytes(byte[])", "ofBytes(byte[],int)",
                "toBytes(UUID)", "toBytes(UUID,byte[],int)", "variant(UUID)", "version(UUID)", "unixMillis(UUID)",
                "timestampField(UUID)", "timestampInstant(UUID)"), publicMembers(Uuids.class));
    }

    /**
     * The text is the format's: no function of {@code Uuids} reads or writes it or takes a value function, and there is
     * no parser, refusal of a value, or reader type.
     */
    @Test
    void uuidsNeitherReadsNorWritesTheTextAndNoParserIsLeft() {
        for (Method method : Uuids.class.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers())) {
                for (Class<?> parameter : method.getParameterTypes()) {
                    assertFalse(parameter == UuidValue.class || parameter == CharSequence.class, method::toString);
                }
            }
        }
        for (String removed : List.of("UuidParser", "UuidRefusal", "UuidReader", "ThrowingRefusal", "ReadRefusal",
                "WriteRefusal")) {
            assertThrows(ClassNotFoundException.class, () -> Class.forName("io.ltr8.uuid." + removed), removed);
        }
    }

    @Test
    void theValueFunctionIsOneOfTwoHalves() {
        assertEquals(Set.of("of(long,long)"), publicMembers(UuidValue.class));
        assertTrue(UuidValue.class.isAnnotationPresent(FunctionalInterface.class));
        for (Method method : UuidValue.class.getMethods()) {
            assertFalse(method.isDefault(), method::toString);
        }
    }

    @Test
    void theOptionRefusalIsOneFunctionOfTheOptionTheViolationTheOtherAndTheValue() {
        assertEquals(Set.of("refuse(Option,Violation,Option,long)"), publicMembers(UuidOptionRefusal.class));
        assertTrue(UuidOptionRefusal.class.isAnnotationPresent(FunctionalInterface.class));
        assertEquals(Set.of("field VARIANTS", "field VERSIONS", "values()", "valueOf(String)"),
                publicMembers(UuidOptionRefusal.Option.class));
        assertEquals(List.of(UuidOptionRefusal.Option.VARIANTS, UuidOptionRefusal.Option.VERSIONS),
                List.of(UuidOptionRefusal.Option.values()));
        assertEquals(Set.of("field EMPTY", "field OUT_OF_RANGE", "field CONFLICT", "values()", "valueOf(String)"),
                publicMembers(UuidOptionRefusal.Violation.class));
        assertEquals(List.of(UuidOptionRefusal.Violation.EMPTY, UuidOptionRefusal.Violation.OUT_OF_RANGE,
                UuidOptionRefusal.Violation.CONFLICT), List.of(UuidOptionRefusal.Violation.values()));
    }

    @Test
    void theFormatItsBuilderAndTheExceptionsCannotBeMadeOutsideThePackage() {
        for (Class<?> type : List.of(UuidFormat.class, UuidFormat.Builder.class, UuidParserException.class,
                UuidConstraintException.class, UuidSyntaxException.class)) {
            for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                assertFalse(Modifier.isPublic(constructor.getModifiers()) || Modifier.isProtected(
                        constructor.getModifiers()), constructor::toString);
            }
        }
    }

    @Test
    void uuidsHoldsOnlyStaticMembers() {
        for (Method method : Uuids.class.getDeclaredMethods()) {
            assertTrue(Modifier.isStatic(method.getModifiers()), method::toString);
        }
    }

    @Test
    void uuidsCannotBeMade() {
        for (Constructor<?> constructor : Uuids.class.getDeclaredConstructors()) {
            assertTrue(Modifier.isPrivate(constructor.getModifiers()), constructor::toString);
        }
    }

    @Test
    void theModuleExportsTheOnePackageAndRequiresTheBaseAndUnicodeUnitsAlone() throws Exception {
        Path root = Path.of(Uuids.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        ModuleDescriptor module;
        try (InputStream in = Files.newInputStream(root.resolve("module-info.class"))) {
            module = ModuleDescriptor.read(in);
        }
        assertEquals("io.ltr8.uuid " + Set.of("io.ltr8.uuid"), module.name() + " "
                + module.exports().stream().map(ModuleDescriptor.Exports::source).collect(Collectors.toSet()));
        // An export to modules it names compiles here, and in no module of a caller's.
        assertTrue(module.exports().stream().noneMatch(ModuleDescriptor.Exports::isQualified),
                () -> module.exports().toString());
        assertEquals(Set.of("java.base", "io.ltr8.unicode.units"),
                module.requires().stream().map(ModuleDescriptor.Requires::name).collect(Collectors.toSet()));
        // No type of ltr8-unicode-units is in this surface, so a caller is not handed the module.
        assertTrue(module.requires().stream().noneMatch(r -> r.modifiers().contains(ModuleDescriptor.Requires.Modifier
                .TRANSITIVE)));
    }

    @Test
    void theExceptionHasExactlyTheSettledMembers() {
        assertEquals(Set.of("reason()", "index()"), publicMembers(UuidSyntaxException.class));
    }

    @Test
    void theBaseIsASealedIllegalArgumentExceptionOfTheTwoKindsAndNoMemberOfItsOwn() {
        assertEquals(IllegalArgumentException.class, UuidParserException.class.getSuperclass());
        assertTrue(UuidParserException.class.isSealed());
        assertTrue(Modifier.isAbstract(UuidParserException.class.getModifiers()));
        assertEquals(List.of(UuidSyntaxException.class, UuidConstraintException.class),
                List.of(UuidParserException.class.getPermittedSubclasses()));
        assertEquals(Set.of(), publicMembers(UuidParserException.class));
    }

    @Test
    void theExceptionIsAUuidParserException() {
        assertEquals(UuidParserException.class, UuidSyntaxException.class.getSuperclass());
    }

    @Test
    void theConstraintExceptionHasExactlyTheSettledMembers() {
        assertEquals(Set.of("constraint()"), publicMembers(UuidConstraintException.class));
        assertEquals(UuidParserException.class, UuidConstraintException.class.getSuperclass());
    }

    @Test
    void theConstraintsAreTheTwoCodesInJudgingOrder() {
        assertEquals(Set.of("field VARIANTS", "field VERSIONS", "values()", "valueOf(String)"),
                publicMembers(UuidConstraintException.Constraint.class));
        assertEquals(List.of(UuidConstraintException.Constraint.VARIANTS, UuidConstraintException.Constraint.VERSIONS),
                List.of(UuidConstraintException.Constraint.values()));
    }

    @Test
    void theReasonsAreTheThreeCodes() {
        assertEquals(Set.of("field LENGTH", "field SEPARATOR", "field DIGIT", "values()", "valueOf(String)"),
                publicMembers(UuidSyntaxException.Reason.class));
    }

    @Test
    void theVariantsAreTheFourRanges() {
        assertEquals(Set.of("field NCS_COMPATIBLE", "field IETF", "field MICROSOFT_COMPATIBLE",
                "field RESERVED_FUTURE", "values()", "valueOf(String)"), publicMembers(UuidVariant.class));
    }

    @Test
    void thePublicClassesAreFinal() {
        for (Class<?> type : List.of(Uuids.class, UuidSyntaxException.class, UuidFormat.class, UuidFormat.Builder.class,
                UuidConstraintException.class)) {
            assertTrue(Modifier.isFinal(type.getModifiers()), type::toString);
        }
    }

    /** Public, and public all the way out, so that code outside the package can name it. */
    private static boolean accessible(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getEnclosingClass()) {
            if (!Modifier.isPublic(c.getModifiers())) {
                return false;
            }
        }
        return true;
    }

    /**
     * The public members {@code type} declares, constructors and fields included, as name and parameter types. A field
     * is a constant, {@code static} and {@code final}, and one a caller could assign is named with its modifiers.
     */
    static Set<String> publicMembers(Class<?> type) {
        Set<String> members = new TreeSet<>();
        for (Method method : type.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers()) && !method.isSynthetic() && !method.isBridge()) {
                StringJoiner parameters = new StringJoiner(",", method.getName() + "(", ")");
                for (Class<?> parameter : method.getParameterTypes()) {
                    parameters.add(parameter.getSimpleName());
                }
                members.add(parameters.toString());
            }
        }
        for (Constructor<?> constructor : type.getDeclaredConstructors()) {
            if (Modifier.isPublic(constructor.getModifiers())) {
                members.add("new " + constructor);
            }
        }
        for (Field field : type.getDeclaredFields()) {
            if (Modifier.isPublic(field.getModifiers())) {
                boolean constant = Modifier.isStatic(field.getModifiers()) && Modifier.isFinal(field.getModifiers());
                members.add((constant ? "" : Modifier.toString(field.getModifiers()) + " ") + "field " + field.getName());
            }
        }
        return members;
    }
}
