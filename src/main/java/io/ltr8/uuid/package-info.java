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
/**
 * UUIDs, the Universally Unique Identifiers of RFC 9562: values of 128 bits, written as 32 hexadecimal digits in five
 * groups separated by hyphens. The value is {@link java.util.UUID}. {@link io.ltr8.uuid.UuidFormat} reads its text
 * strictly and writes it, under one set of options, and {@link io.ltr8.uuid.Uuids} holds the other functions it
 * lacks: the 16 octets both ways, their order, the variant as a family, the version where the variant gives it one and
 * the time a time-based UUID carries.
 *
 * <h2>Conformance to RFC 9562</h2>
 *
 * <p><b>The text is the format's one form and nothing else.</b> By default {@link io.ltr8.uuid.UuidFormat} reads
 * the RFC's form, exactly 36 characters: groups of 8, 4, 4, 4 and 12 hexadecimal digits, in upper or lower case,
 * separated by single hyphens. Its option {@link io.ltr8.uuid.UuidFormat.Form} picks instead the 32 digits with no
 * hyphen or the 36 characters inside braces, which the RFC does not state; a format reads its own form alone. Texts of
 * another form, with a {@code urn:uuid:} prefix or with short groups, are refused with
 * {@link io.ltr8.uuid.UuidSyntaxException}. A format writes its form in lower case, and under the RFC's form writes
 * what {@link java.util.UUID#toString} does.
 *
 * <p><b>The octets are in network order</b>, the most significant first, which is the order the RFC sets for every
 * field. The text and the octets name the same 128 bits in the same order, so {@link io.ltr8.uuid.Uuids#OCTET_ORDER}
 * is the order of both.
 *
 * <p><b>The bits are read, never generated.</b> This package makes no UUID of any version: it has no clock, no
 * source of randomness and no hashing. It reads the variant of a UUID made elsewhere, its version where the variant
 * gives it one and the time a time-based UUID carries, and takes any 128 bits, whether or not they follow a layout the
 * RFC defines.
 */
package io.ltr8.uuid;
