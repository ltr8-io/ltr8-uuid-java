# ltr8-uuid

ltr8-uuid is a Java library for UUIDs, the Universally Unique Identifiers of
[RFC 9562](https://www.rfc-editor.org/rfc/rfc9562): values of 128 bits, written as 32 hexadecimal digits in five
groups, whose version says how they were made.

It is the Java port of the ltr8-uuid project, one library in several languages, whose hub is
[ltr8-io/ltr8-uuid](https://github.com/ltr8-io/ltr8-uuid). The documentation of the ltr8 libraries is published at
https://ltr8.io.

The value is `java.util.UUID`, and this library defines no UUID type of its own. `UUID` is immutable, is equal by
its 128 bits and holds any 128 bits, so a type of this library's would carry nothing more, and would cost a conversion
wherever it met code that uses `UUID`. What the library adds are functions over `UUID`, in the class `Uuids`, for
what `UUID` lacks or answers otherwise: text read strictly to the RFC, the 16 octets both ways, their order, the
variant as a family, the version where the variant gives one, and the time of every time-based version. It makes no
UUID: there is no clock, no randomness and no hashing here, so no version is generated (see
[What is not covered](#what-is-not-covered)).

## Requirements

- Java 21 or later.
- JPMS module `io.ltr8.uuid`, exporting the package `io.ltr8.uuid`.
- No dependencies.
- Maven coordinates `io.ltr8:ltr8-uuid`. Nothing is released yet; `./gradlew publishToMavenLocal` installs
  `io.ltr8:ltr8-uuid:1.0.0-SNAPSHOT` in `~/.m2`:

  ```kotlin
  implementation("io.ltr8:ltr8-uuid:1.0.0-SNAPSHOT")
  ```

## A first look

```java
UUID id = Uuids.parse("017F22E2-79B0-7CC3-98C4-DC0C0C07398F");
id.toString();            // "017f22e2-79b0-7cc3-98c4-dc0c0c07398f": the JDK writes it in lower case
Uuids.variant(id);        // RFC_9562
Uuids.version(id);        // OptionalInt[7]
Uuids.timestamp(id);      // Optional[2022-02-22T19:22:22Z]
Uuids.toBytes(id);        // 16 octets: 0x01, 0x7f, 0x22, ...

Uuids.timestamp(Uuids.parse("919108f7-52d1-4320-9bac-f847db4148a8"));   // Optional.empty: version 4 has no time

UUID other = Uuids.parse("919108f7-52d1-4320-cbac-f847db4148a8");        // a Microsoft-compatible UUID
other.version();          // 4: the JDK answers the four bits whatever the variant
Uuids.version(other);     // OptionalInt.empty: outside the RFC's variant they are no version

UUID high = Uuids.parse("80000000-0000-0000-0000-000000000000");
UUID low = Uuids.parse("7fffffff-ffff-ffff-ffff-ffffffffffff");
high.compareTo(low);                       // -1: the natural order compares the halves signed
Uuids.OCTET_ORDER.compare(high, low);      // 1: the order of the octets and of the text
new TreeSet<UUID>(Uuids.OCTET_ORDER);      // a set that iterates in that order
```

Text in any other form is refused when it is parsed:

```java
try {
    Uuids.parse("{017f22e2-79b0-7cc3-98c4-dc0c0c07398f}");
} catch (UuidSyntaxException e) {
    e.reason();        // DIGIT
    e.index();         // 0
    e.getMessage();    // expected a hexadecimal digit at index 0 in "{017f22e2-79b0-7cc3-98c4-dc0c0c07398f}"
}
```

## The public types

| Task                                   | Member                                                                                     |
|----------------------------------------|--------------------------------------------------------------------------------------------|
| Read a UUID's text                     | `Uuids.parse(String)`, throwing `UuidSyntaxException`                                      |
| To and from the 16 octets              | `Uuids.toBytes(UUID)`, `Uuids.ofBytes(byte[])`                                             |
| The variant, as a family               | `Uuids.variant(UUID)`, a `UuidVariant`                                                     |
| The version, where the variant has one | `Uuids.version(UUID)`, an `OptionalInt`                                                    |
| The time a time-based UUID carries     | `Uuids.timestamp(UUID)`, an `Optional<Instant>`                                            |
| Order by the octets                    | `Uuids.OCTET_ORDER`, a `Comparator<UUID>`                                                  |
| The all-zero and all-one UUIDs         | `Uuids.NIL`, `Uuids.MAX`                                                                   |
| Why and where text was refused         | `UuidSyntaxException.reason()`, a `UuidSyntaxException.Reason`; `index()`                  |
| Write the text                         | `UUID.toString()`, the JDK's                                                               |
| The two 64-bit halves                  | `getMostSignificantBits()`, `getLeastSignificantBits()`, `new UUID(long, long)`, the JDK's |

`Uuids` is a class of static members and is never instantiated. `UuidVariant` has one constant for each of the four
families a UUID's layout can belong to: `NCS_COMPATIBLE`, `RFC_9562`, `MICROSOFT_COMPATIBLE` and `RESERVED_FUTURE`.
`UuidSyntaxException.Reason` has three: `LENGTH`, `SEPARATOR` and `DIGIT`. Those are the only public types.

## Conformance to RFC 9562

- **The text is the RFC's one form.** 36 characters: groups of 8, 4, 4, 4 and 12 hexadecimal digits, separated by
  single hyphens, the digits in upper case, lower case or both. Nothing else is accepted. `UUID.toString()` writes
  the same form in lower case.
- **The octets are in network order**, the most significant first, which is the order the RFC sets for every field
  and the order of the digits in the text.
- **The variant is read from the leading bits of the ninth octet**, the first digit of the fourth group: `0` to `7`
  is `NCS_COMPATIBLE`, `8` to `b` is `RFC_9562`, `c` and `d` are `MICROSOFT_COMPATIBLE`, `e` and `f` are
  `RESERVED_FUTURE`. The RFC defines the layouts of `RFC_9562` alone.
- **The version is the first digit of the third group**, 0 to 15, and is a version only where the variant is
  `RFC_9562`, so `Uuids.version` answers it there alone, as it is: 1 and 6 hold a time counted from 1582, 7 a time
  counted from 1970, 3 and 5 are made from a name by hashing, 4 is random, 8 is for a layout of the maker's own, 2 is
  kept for DCE security, and 0 and 9 to 15 are answered though the RFC gives them no meaning.
- **The time is read for versions 1, 6 and 7 of the variant `RFC_9562`**, each from its own layout. Versions 1 and 6
  hold the same 60-bit count of 100-nanosecond intervals since 1582-10-15T00:00:00Z: version 1 its lowest 32 bits
  first, then the next 16, then the highest 12 after the version digit; version 6 its highest 48 first, then the
  lowest 12. Version 7 holds a count of milliseconds since 1970-01-01T00:00:00Z in its first 48 bits.
- **`NIL` and `MAX`** are the UUIDs the RFC sets aside with all 128 bits 0 and all 128 bits 1. Neither is of the
  variant `RFC_9562`: `NIL` is `NCS_COMPATIBLE` and `MAX` is `RESERVED_FUTURE`.
- **`OCTET_ORDER` orders by the octets as unsigned numbers**, which is the order of the lower-case text, the order
  the RFC designs versions 6 and 7 to sort in by time.

## Rules a newcomer meets

- **Parse with `Uuids.parse`, never `UUID.fromString`.** `UUID.fromString` takes text the RFC does not:
  `UUID.fromString("1-2-3-4-5")` is `00000001-0002-0003-0004-000000000005`. `Uuids.parse` is strict: braces
  (`{...}`), a `urn:uuid:` prefix, the 32 digits without hyphens, a space or line break before or after, and a group
  shorter or longer than its place are all refused. A digit is ASCII `0`-`9`, `a`-`f` or `A`-`F` and nothing else:
  FULLWIDTH DIGIT ONE (U+FF11) and ARABIC-INDIC DIGIT ONE (U+0661), which `Character.digit` takes as digits, are
  refused.
- **Errors are unchecked, and come only from `parse`.** `UuidSyntaxException` extends `IllegalArgumentException`.
  The characters are judged left to right, and the first one out of place is reported: `SEPARATOR` where a hyphen
  belongs (index 8, 13, 18 or 23) and something else is there, `DIGIT` where a hexadecimal digit belongs and
  something else, a hyphen included, is there. Only when every character up to the 36th is as required is the length
  judged, and refused as `LENGTH` with index -1. Every character before the index is ASCII, so the index is the same
  whether a language counts UTF-16 units, code points or UTF-8 octets, and the reason and index are the same in every
  port of this library. The message is for reading and may change.
- **A refusal's message can be logged whatever the text.** It quotes at most the first 40 characters, and shows
  each character outside printable ASCII, and `"` and `\`, as `\uXXXX`, so the text cannot break, forge or reorder a
  line of a log.
- **Write with `UUID.toString()`**, which gives the RFC's form in lower case whatever case was read. The library
  has no function of its own for it.
- **Order with `Uuids.OCTET_ORDER`.** `UUID.compareTo`, the natural order, compares each 64-bit half as a signed
  number, and cannot be changed: it puts `80000000-0000-0000-0000-000000000000` before
  `7fffffff-ffff-ffff-ffff-ffffffffffff`, where the text and the octets put it after. A sort, a `TreeMap`, a
  `TreeSet` or a `sorted()` that should follow the octets is given `OCTET_ORDER`; one given nothing follows the
  natural order.
- **Read the time with `Uuids.timestamp`, never `UUID.timestamp()`.** `UUID.timestamp()` throws
  `UnsupportedOperationException` for every version but 1, and for version 1 returns the raw count of 100-nanosecond
  intervals since 1582. `Uuids.timestamp` answers an `Instant` for versions 1, 6 and 7, and is empty for every other.
- **Read the variant with `Uuids.variant`.** `UUID.variant()` returns a number (2 for the RFC's own variant);
  `Uuids.variant` returns the family, a `UuidVariant`.
- **Read the version with `Uuids.version`, not `UUID.version()`.** A version says how a UUID was made only within
  the RFC's own variant. `UUID.version()` answers the same four bits whatever the variant, so a UUID of another family
  can report a version it does not have: `919108f7-52d1-4320-cbac-f847db4148a8` is Microsoft-compatible, and
  `UUID.version()` says 4. `Uuids.version` is empty for every variant but `RFC_9562`, `NIL` and `MAX` among them.
- **Any 128 bits are a UUID.** Nothing checks that the bits follow a layout: a version 7 whose time is in the future,
  or a version 0, is parsed, converted and ordered like any other.
- **The time is read as UTC.** RFC 9562 lets a maker of version 1 that has no UTC use its local time instead, which
  nothing in the UUID records. Version 7 is read to the millisecond: a finer fraction its maker may have put in the
  bits after the version is not read. Version 2, whose time the RFC does not lay out, has none here.
- **The halves are the JDK's.** `getMostSignificantBits()` is the first 8 octets and `getLeastSignificantBits()` the
  last 8, and `new UUID(most, least)` takes them in that order.
- **No array is shared.** `Uuids.toBytes` returns a new array on each call, and `Uuids.ofBytes` copies from the
  array it is given and keeps nothing of it.
- **`null` is refused** with a `NullPointerException` naming the argument.

## What is not covered

- **No UUID is generated**, of any version: no time-based version (1, 6, 7), no random version (4), no name-based
  version (3, 5) and no custom version (8). There is no clock, no source of randomness and no hashing.
- **No other text form** is read or written: braces, `urn:uuid:`, the 32-digit form, upper-case output.
- **No other byte order.** Microsoft's GUIDs store their first three fields least significant octet first; the RFC
  leaves that outside its scope, and so does this library.
- **No field but the variant, the version and the time is read.** The clock sequence and node of versions 1 and 6, the random
  bits of versions 4 and 7, and the fields of version 2 and of the other variants are left in the bits.

## Building

```
./gradlew build                  # compiles, generates the Javadoc and runs the tests
./gradlew publishToMavenLocal    # installs io.ltr8:ltr8-uuid:1.0.0-SNAPSHOT in ~/.m2
```

The build compiles for Java 21 on whichever JDK runs it, 21 or later, and the tests run on that JDK. To test on
another, run the build with `JAVA_HOME` set to it.

## Issues and contributions

Every port of the project answers the same questions, and the same version number means the same answers in each, but
for the [differences the hub lists](https://github.com/ltr8-io/ltr8-uuid/blob/main/docs/differences.md).

A problem with this library, or with the project, is reported at the hub's
[issues](https://github.com/ltr8-io/ltr8-uuid/issues), whichever port it concerns. Pull requests are not accepted
here: the ports must answer alike, so a change is made by the project across every port at once, from an issue at the
hub, which a pull request to one port cannot do. The hub's
[CONTRIBUTING.md](https://github.com/ltr8-io/ltr8-uuid/blob/main/CONTRIBUTING.md) gives the policy in full.

## Origin

ltr8-uuid is written for [TSON](https://tson.io) (Typed Schema Object Notation), whose values include UUIDs. It knows
nothing of TSON and is useful without it.

## Licence

Copyright (c) 2026, [Litterat Pty Ltd](https://litterat.io).

Apache License 2.0; see [LICENSE](LICENSE).
