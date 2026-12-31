# ltr8-uuid

ltr8-uuid is a Java library for UUIDs, the Universally Unique Identifiers of
[RFC 9562](https://www.rfc-editor.org/rfc/rfc9562): values of 128 bits, written as 32 hexadecimal digits in five
groups, whose version says how they were made.

It is the Java port of the ltr8-uuid project, one library in several languages, whose hub is
[ltr8-io/ltr8-uuid](https://github.com/ltr8-io/ltr8-uuid). The documentation of the ltr8 libraries is published at
https://ltr8.io.

The value is `java.util.UUID`, and this library defines no UUID type of its own. `UUID` is immutable, is equal by its
128 bits and holds any 128 bits, so a type of this library's would carry nothing more, and would cost a conversion
wherever it met code that uses `UUID`. The text is read and written by a `UuidFormat`: strictly, in RFC 9562's form or
in the compact or braced form a caller chooses, from a `CharSequence`, whole or over a range, or from a range of octets,
and into the caller's `StringBuilder` or `byte[]`. A format admits only the variants and versions it is given, and a
caller can decide what a read builds and what it throws for a refusal. What the library adds over `UUID` itself are
functions in the class `Uuids`, for what `UUID` lacks or answers otherwise: the 16 octets both ways; their order; the
variant as a family; the version where the variant gives one; and the time of every time-based version. It makes no
UUID: there is no clock, no randomness and no hashing here, so no version is generated (see [What is not
covered](#what-is-not-covered)).

## Requirements

- Java 21 or later: the jar is compiled with `--release 21`.
- JPMS module `io.ltr8.uuid`, exporting the package `io.ltr8.uuid`.
- One runtime dependency, [ltr8-unicode-units](https://github.com/ltr8-io/ltr8-unicode-units) 1.0.0
  (`io.ltr8:ltr8-unicode-units`, module `io.ltr8.unicode.units`), which counts a refused text's characters, and
  none outside the ltr8 libraries.
- Maven coordinates `io.ltr8:ltr8-uuid:1.0.0`, on Maven Central:

  ```kotlin
  implementation("io.ltr8:ltr8-uuid:1.0.0")
  ```

  ```xml
  <dependency>
      <groupId>io.ltr8</groupId>
      <artifactId>ltr8-uuid</artifactId>
      <version>1.0.0</version>
  </dependency>
  ```

## A first look

```java
UuidFormat format = UuidFormat.STANDARD;
UUID id = format.readUuid("017F22E2-79B0-7CC3-98C4-DC0C0C07398F");
id.toString();               // "017f22e2-79b0-7cc3-98c4-dc0c0c07398f": the JDK writes it in lower case
Uuids.variant(id);           // IETF
Uuids.version(id);           // OptionalInt[7]
Uuids.unixMillis(id);        // OptionalLong[1645557742000]
Uuids.timestampInstant(id);  // Optional[2022-02-22T19:22:22Z]
Uuids.toBytes(id);           // 16 octets: 0x01, 0x7f, 0x22, ...

Uuids.timestampInstant(format.readUuid("919108f7-52d1-4320-9bac-f847db4148a8"));  // Optional.empty: version 4 has no time

UUID other = format.readUuid("919108f7-52d1-4320-cbac-f847db4148a8");   // a Microsoft-compatible UUID
other.version();             // 4: the JDK answers the four bits whatever the variant
Uuids.version(other);        // OptionalInt.empty: outside the IETF variant they are no version

UUID high = format.readUuid("80000000-0000-0000-0000-000000000000");
UUID low = format.readUuid("7fffffff-ffff-ffff-ffff-ffffffffffff");
high.compareTo(low);                       // -1: the natural order compares the halves signed
Uuids.OCTET_ORDER.compare(high, low);      // 1: the order of the octets and of the text
new TreeSet<UUID>(Uuids.OCTET_ORDER);      // a set that iterates in that order
```

A format of the form `COMPACT` or `BRACED` reads and writes that form, and that alone:

```java
UuidFormat.COMPACT.readUuid("017F22E279B07CC398C4DC0C0C07398F");         // the same UUID as id above
UuidFormat.BRACED.readUuid("{017f22e2-79b0-7cc3-98c4-dc0c0c07398f}");    // and again
StringBuilder out = new StringBuilder();
UuidFormat.BRACED.write(out, id);        // {017f22e2-79b0-7cc3-98c4-dc0c0c07398f}
UuidFormat.BRACED.isValid("017f22e2-79b0-7cc3-98c4-dc0c0c07398f");    // false: a braced format reads braces
```

Text in any other form than the format's is refused when it is read, the braced text by `STANDARD` among it:

```java
try {
    UuidFormat.STANDARD.readUuid("{017f22e2-79b0-7cc3-98c4-dc0c0c07398f}");
} catch (UuidSyntaxException e) {
    e.reason();        // DIGIT
    e.index();         // 0
    e.getMessage();    // expected a hexadecimal digit at index 0
}
UuidFormat.STANDARD.tryReadUuid("{017f22e2-79b0-7cc3-98c4-dc0c0c07398f}");   // Optional.empty, and no exception made
UuidFormat.STANDARD.isValid("017f22e2-79b0-7cc3-98c4-dc0c0c07398f");         // true
```

## What it reads, and what it refuses

A format reads one form of the text, its option `form`, a `UuidFormat.Form`, and nothing else:

| Form | The text | Length | Example |
|---|---|---:|---|
| `HYPHENATED`, the default | RFC 9562's: groups of 8, 4, 4, 4 and 12 hexadecimal digits, separated by single hyphens | 36 | `f81d4fae-7dec-11d0-a765-00a0c91e6bf6` |
| `COMPACT` | the same 32 digits with no hyphen | 32 | `f81d4fae7dec11d0a76500a0c91e6bf6` |
| `BRACED` | the 36 characters inside `{` and `}`, Microsoft's curly braced GUID string (MS-DTYP section 2.3.4.3) | 38 | `{f81d4fae-7dec-11d0-a765-00a0c91e6bf6}` |

The digits are read in either case. A text of another form, a `urn:uuid:` prefix, a space before or after, a group
shorter or longer than its place, and a digit of another script are refused with a `UuidSyntaxException` naming the
first character out of place: `DIGIT` where a digit belongs, a hyphen or a brace among what is refused there, and
`SEPARATOR` where the form holds a hyphen or a brace and has something else. Under `COMPACT` every place holds a
digit, so it never refuses for `SEPARATOR`. A text whose every character up to the form's last is in place is
refused for `LENGTH`, at the end of a text that is short and at the form's length, 36, 32 or 38, of one that is long.
So the hyphenated format refuses the 32 digits for `SEPARATOR` at 8 and a braced text for `DIGIT` at 0; the compact
format refuses the 36 characters for `DIGIT` at 8; and the braced format refuses a text with no braces for
`SEPARATOR` at 0, one whose closing brace is missing for `LENGTH` at 37, and a 13th digit in the last group for
`SEPARATOR` at 37, the closing brace's place. The index counts from the start of the text, a brace included, so a
digit's index is one more under `BRACED` than under `HYPHENATED`. `UUID.fromString` accepts some of those texts,
`1-2-3-4-5` among them.

The value is the same `UUID` whatever form it was read from, and its own text, `UUID.toString()`, is the JDK's: the
hyphenated form in lower case. A form is of the text alone: the 16 octets are RFC 9562's under every form, the most
significant first, and a braced text does not make them the little-endian fields of MS-DTYP's GUID packet.

Every refusal of a read is a `UuidParserException`, a sealed class that permits `UuidSyntaxException`, for text not
of the form, and `UuidConstraintException`, for a UUID a format's options refuse. A caller catches the one type and
switches over it with no `default`, and the compiler checks that every kind is matched; or catches
`IllegalArgumentException`, which it extends. The name `UuidParserException` is the one released, and is kept:

```java
try {
    UuidFormat.builder().versions(7).build().readUuid(text);
} catch (UuidParserException e) {
    String why = switch (e) {
        case UuidSyntaxException s -> s.reason() + " at " + s.index();
        case UuidConstraintException c -> "refused by " + c.constraint();
    };
}
```

Refusals are not meant to be serialized; no serialized form is kept between versions.

Text is a `CharSequence`, read whole or over a range `[from, to)` of a larger one, or ASCII or UTF-8 octets, read over
a range `[from, to)` of a `byte[]`. Every index is into the caller's own buffer. Over octets an index counts octets;
every one before the refused character is ASCII, so it counts characters too.

The 16 octets are in RFC 9562's order, network order, the most significant first, the order of the text's digits.
Microsoft's mixed-endian GUID order, which reverses the octets of each of the first three groups, is not provided.

## The format

`UuidFormat` reads a UUID's text and writes it under one set of options, from one object. `UuidFormat.builder()`
takes the options `form`, `variants` and `versions`, and two refusals, `readRefusal` and `writeRefusal`, each of which
answers the exception to throw and never a value; the library's own are the default. `UuidFormat.STANDARD` is the
format of no option set, whose form is `HYPHENATED`; `UuidFormat.COMPACT` and `UuidFormat.BRACED` are the formats of
those forms and no other option. A format is immutable and not generic, and safe to share between threads where its two
refusals are, as the library's own are.

```java
UuidFormat v7 = UuidFormat.builder().versions(7).build();
UUID id = v7.readUuid("017F22E2-79B0-7CC3-98C4-DC0C0C07398F");     // UuidConstraintException for another version
String asGiven = v7.readString("017F22E2-79B0-7CC3-98C4-DC0C0C07398F");  // judged, and kept in upper case
Halves own = v7.readValue(text, Halves::new);                        // the caller's type, made from the two halves
Optional<UUID> maybe = v7.tryReadUuid(text);                         // empty in place of a refusal
boolean isOne = v7.isValid(buffer, from, to);                        // no refusal called, no exception made
UUID fromOctets = v7.readUuid(utf8, from, to);                       // a range of a byte[], read in place

StringBuilder out = new StringBuilder();
v7.write(out, id);                                                   // 017f22e2-79b0-7cc3-98c4-dc0c0c07398f
v7.write(out, most, least);                                          // the halves a value function is handed
v7.write(out, "017F22E2-79B0-7CC3-98C4-DC0C0C07398F");               // judged as readString judges it, as given
int end = v7.write(bytes, at, id);                                   // 36 octets at `at`, and the index after
v7.isWritable(id);                                                   // true: a write would not refuse

end = Uuids.toBytes(id, bytes, end);                                 // the 16 octets at `end`
UUID again = Uuids.ofBytes(bytes, end - 16);

UuidFormat braced = UuidFormat.builder().form(UuidFormat.Form.BRACED).versions(7).build();
braced.readUuid("{017F22E2-79B0-7CC3-98C4-DC0C0C07398F}");          // the same UUID as id
braced.write(out, id);                                               // {017f22e2-79b0-7cc3-98c4-dc0c0c07398f}
end = braced.write(bytes, at, id);                                   // 38 octets at `at`: end is at + 38
braced.form();                                                       // BRACED
```

The form is a named value, one of three, and `HYPHENATED` where it is not given; `form()` answers the form in force. A
null form is refused by the builder's `form` with a `NullPointerException` naming it. Every form admits every UUID, so
no form conflicts with `variants` or `versions`, and `validate` reports nothing of it. Every read and write of a format
is of its form: each read, quiet form and check, and each write, of a `UUID`, of its halves, of a `String` and into a
`byte[]`, whose length is the form's.

Each read is named for what it answers: `readUuid`, a `UUID`; `readString`, the text as given; and `readValue`, what
the caller's `UuidValue` makes of the two halves, given at the read and called once, after the options are judged, and
never for a text refused. A value function may not answer null: every read through it, `readValue` and
`tryReadValue` alike, throws a `NullPointerException` whose message is `the value function answered null`, so an empty
`tryReadValue` always means a refusal.
Each read takes a whole `CharSequence`, a range `(text, from, to)` of one, or a range of the octets of a `byte[]`, and
has a `tryRead` beside it that answers empty in place of refusing. `isValid` is true exactly where the read would
answer. Neither the quiet forms nor `isValid` call a refusal or make an exception.

A write appends the text that the same format's read gives back as the same value: its form in lower case, which under
`HYPHENATED` is what `UUID.toString()` writes. It refuses a UUID the options refuse, through the `WriteRefusal`, and
appends nothing then. `isWritable`, of a `UUID`, of its halves or of a text, is true exactly where a write would
succeed; it calls no refusal and allocates nothing. Of a text it is true exactly where `isValid` is, since a text is
written where it is read. A write of a `String` appends it as given where `readString` reads it, and refuses it with the
reason and index, or the constraint, that the read gives. Every 128 bits have a text, so no value is refused for want of
one. A write into a `byte[]` returns the index after what it wrote, and refuses an array too short from the offset with
an `IndexOutOfBoundsException` before judging or writing anything; a `StringBuilder` grows.

"The same value" is the same 128 bits: an equal `UUID`, the same two halves, or for a `String` the same text. The
one spelling a write chooses is lower case; the read takes either case, and a `String` written is kept in the case it
was given.

An option set is the set it holds: an unset `variants` or `versions` admits every UUID, and an empty one admits none,
so no format is built with it. A version is a `long`, given as `versions(long...)` or `versions(Collection<Long>)`, so
that a value of any width is judged as given. The accessors `variants()` and `versions()` answer the list given, or
empty where the option was not set. A refusal names the option that refused: `variants` first, then `versions`, which
refuses a UUID of a variant other than `IETF`, that variant alone having a version.

Options no format can be built with are judged without building: `validate` calls the caller's `UuidOptionRefusal`
once for each violation, with the option, what is wrong with it, the other option where two conflict, and the
version out of range, so the caller words its own refusal from the values it set. Every violation is reported: an
empty `variants`, then an empty `versions`, then a version outside 0 to 15, in the order given, then `versions` with
`variants` that lack `IETF`. That last is a conflict of two lists that each hold something: where either is empty, the
empty list is reported and no conflict is. `build()` is `validate` with a refusal that throws
`IllegalArgumentException` at the first.

```java
List<String> wrong = new ArrayList<>();
UuidFormat.builder().variants(UuidVariant.NCS_COMPATIBLE).versions(4, 16).validate((option, violation, other, value) ->
        wrong.add(switch (violation) {
            case EMPTY -> option + " admits nothing";
            case OUT_OF_RANGE -> "no UUID has version " + value;
            case CONFLICT -> option + " conflicts with " + other;
        }));
// [no UUID has version 16, VERSIONS conflicts with VARIANTS]
```

## The caller's refusals

The two refusals are interfaces nested in the format, `UuidFormat.ReadRefusal` and `UuidFormat.WriteRefusal`, so that
a class that implements the refusals of two ltr8 libraries imports both; the rest of this section names them short.
`UuidOptionRefusal`, the builder's, is the library's own name and stays where it is.

Each refusal is handed the text of what was read or written first, then the format that refused, so that one
refusal given to several formats reads their form and options back, then why. It is handed no value: a UUID's text is
all of it, in the format's form, and a format of that form with no other option,
`UuidFormat.builder().form(format.form()).build()`, reads the UUID from it where a caller wants one. A constraint
refusal is handed, after the constraint, what was found, whichever option refused: the variant, a `UuidVariant` as
`Uuids.variant` answers it and the builder's `variants` takes it, and the version, a `long` of the four version bits
as written, 0 to 15, as the builder's `versions` takes a version. The four bits are handed whatever the variant, and
are a version only where the variant is `IETF`, where `Uuids.version` answers them; of another variant it answers
none, and a caller tells the two apart by the variant. A variant's ordinal is not the number the JDK's
`UUID.variant()` answers: that is 0 for `NCS_COMPATIBLE`, 2 for `IETF`, 6 for `MICROSOFT_COMPATIBLE` and 7 for
`RESERVED_FUTURE`. Both are read from the bits already in hand, and cost nothing.
The library's own `UuidConstraintException` is not handed them, and holds the constraint alone.

| Interface | Method | Reached by | What a caller does with it |
|---|---|---|---|
| `UuidFormat.ReadRefusal` | `syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason, int index)` | every read of a text not of the form | names the place in its own buffer, by `index`, and words the refusal |
| `UuidFormat.ReadRefusal` | `constraint(CharSequence text, int from, int to, UuidFormat format, Constraint constraint, UuidVariant variant, long version)` | every read of a UUID the options refuse | quotes the text, and names the `variant` or `version` found against `format`'s `variants()` or `versions()` |
| `UuidFormat.WriteRefusal` | `syntax(CharSequence text, UuidFormat format, Reason reason, int index)` | `write(StringBuilder, String)` of a text not of the form | as the read's, of the caller's own `String` |
| `UuidFormat.WriteRefusal` | `constraint(CharSequence text, UuidFormat format, Constraint constraint, UuidVariant variant, long version)` | every write of a UUID the options refuse: of a `String`, a `UUID` or its halves, into a `StringBuilder` or a `byte[]` | as the read's; the text is the caller's `String`, or the library's spelling of the value |

A read's refusal is handed the very sequence the read was given, the same reference, with the range, so a caller may
know its call by it. A write of a `String` hands that `String`. A write of a `UUID` or of its halves hands the
library's spelling, the text the write would have written: the format's form in lower case, the same whatever its
other options, as a view of its 36, 32 or 38 characters over the two halves, made only when the refusal is to be
called. It costs 32 bytes under every form, and no `String` is made unless the caller asks one of it. A write's syntax
refusal of a `String` names the index the read gives into it.

An index is into the text from its start, not into the range. A read of octets hands a view of the caller's array, a
`CharSequence` whose every character is the octet of its value, so a range and an index into it are a range and an
index into the array. The view is made only for a refusal and only for the caller's own function. A value is never
refused as syntax: every 128 bits have a text. No method has a default. Each answers the exception the format throws,
and its answer is thrown as it is: a refusal that answers an exception it holds allocates nothing. A refusal that
answers null makes the format throw a `NullPointerException`. `ReadRefusal.throwing()` and `WriteRefusal.throwing()`
answer `UuidSyntaxException` and `UuidConstraintException`.

Use it to throw an exception of your own without the library's being built first, or to validate and keep why:

```java
// The caller's own exception: one exception per refusal, not two.
UuidFormat ids = UuidFormat.builder().versions(7).readRefusal(new UuidFormat.ReadRefusal() {
    public RuntimeException syntax(CharSequence text, int from, int to, UuidFormat format, Reason reason, int index) {
        return new BadRequest("not a UUID at " + index);
    }

    public RuntimeException constraint(CharSequence text, int from, int to, UuidFormat format, Constraint constraint,
            UuidVariant variant, long version) {
        String found = variant == UuidVariant.IETF ? "version " + version : "no version, being of " + variant;
        return new BadRequest("a UUID of " + found + ", not of the versions " + format.versions().orElseThrow());
    }
}).build();
UUID id = ids.readUuid(text);

// An interned value: the nil UUID is the instance held, and nothing is allocated for it.
UUID read = UuidFormat.STANDARD.readValue(text, (most, least) -> most == 0 && least == 0 ? Uuids.NIL
        : new UUID(most, least));
```

## The public types

| Task                                   | Member                                                                                     |
|----------------------------------------|--------------------------------------------------------------------------------------------|
| Read a UUID's text                     | `UuidFormat.readUuid`, throwing `UuidSyntaxException`; `tryReadUuid`, `isValid`             |
| Read and write the 32 digits, or braces | `UuidFormat.Builder.form(UuidFormat.Form)`; `UuidFormat.COMPACT`, `UuidFormat.BRACED`; `form()` |
| Read the text as given, judged         | `UuidFormat.readString`, `tryReadString`                                                   |
| Read into the caller's type            | `UuidFormat.readValue(text, UuidValue)`, `tryReadValue`                                    |
| Read a range, or octets                | each of those over `(CharSequence, from, to)` and over `(byte[], from, to)`                |
| Admit only some variants or versions   | `UuidFormat.builder()…build()`, throwing `UuidConstraintException`; `UuidFormat.STANDARD`  |
| Decide what a refusal throws           | `UuidFormat.Builder.readRefusal(UuidFormat.ReadRefusal)`, `writeRefusal(UuidFormat.WriteRefusal)` |
| Judge options without building         | `UuidFormat.Builder.validate(UuidOptionRefusal)`                                           |
| Write the text                         | `UuidFormat.write(StringBuilder, …)` of a `UUID`, its halves or a `String`; `write(byte[], offset, …)` |
| Whether a write would succeed          | `UuidFormat.isWritable(UUID)`, `isWritable(most, least)`, `isWritable(CharSequence)`        |
| To and from the 16 octets              | `Uuids.toBytes(UUID)`, `Uuids.ofBytes(byte[])`, and each at an offset of a `byte[]`        |
| The variant, as a family               | `Uuids.variant(UUID)`, a `UuidVariant`                                                     |
| The version, where the variant has one | `Uuids.version(UUID)`, an `OptionalInt`                                                    |
| The time a time-based UUID carries     | `Uuids.unixMillis`, `Uuids.timestampField`, `Uuids.timestampInstant`                       |
| Order by the octets                    | `Uuids.OCTET_ORDER`, a `Comparator<UUID>`                                                  |
| The all-zero and all-one UUIDs         | `Uuids.NIL`, `Uuids.MAX`                                                                   |
| Why and where text was refused         | `UuidSyntaxException.reason()`, a `UuidSyntaxException.Reason`; `index()`                  |
| Which option refused a UUID            | `UuidConstraintException.constraint()`, a `UuidConstraintException.Constraint`             |
| Catch every refusal of a read          | `UuidParserException`, sealed: a `UuidSyntaxException` or a `UuidConstraintException`      |
| Write the text as a `String`           | `UUID.toString()`, the JDK's                                                               |
| The two 64-bit halves                  | `getMostSignificantBits()`, `getLeastSignificantBits()`, `new UUID(long, long)`, the JDK's |

`Uuids` is a class of static members and is never instantiated. `UuidVariant` has one constant for each of the four
families a UUID's layout can belong to: `NCS_COMPATIBLE`, `IETF`, `MICROSOFT_COMPATIBLE` and `RESERVED_FUTURE`.
`UuidSyntaxException.Reason` has three: `LENGTH`, `SEPARATOR` and `DIGIT`. `UuidFormat.Form` has three:
`HYPHENATED`, `COMPACT` and `BRACED`. `UuidConstraintException.Constraint` has
two, `VARIANTS` and `VERSIONS`, and `UuidOptionRefusal` names an option (`Option`) and what is wrong with it
(`Violation`: `EMPTY`, `OUT_OF_RANGE`, `CONFLICT`). `UuidValue`, `UuidFormat.ReadRefusal`,
`UuidFormat.WriteRefusal` and `UuidOptionRefusal` are the caller's functions.
A minor version may add a reason or a constraint; a caller that matches every reason, or every
constraint, keeps a default arm. A new kind of refusal, a new subtype of `UuidParserException`, is a change a caller
sees: it breaks a switch over `UuidParserException` with no `default`.

## What was removed

The format replaces the parser, and every static function of `Uuids` that was a call on `UuidFormat.STANDARD`. Each
removed member, and what a caller writes in its place:

| Removed | In its place |
|---|---|
| `Uuids.parse(CharSequence)`, `(CharSequence, int, int)`, `(byte[], int, int)` | `UuidFormat.STANDARD.readUuid` of the same arguments |
| `Uuids.tryParse` of the same three | `UuidFormat.STANDARD.tryReadUuid` |
| `Uuids.isValid` of the same three | `UuidFormat.STANDARD.isValid` |
| `Uuids.writeText(long most, long least, byte[], int offset)` | `UuidFormat.STANDARD.write(byte[], offset, most, least)` |
| `Uuids.writeText(long most, long least, StringBuilder)` | `UuidFormat.STANDARD.write(StringBuilder, most, least)` |
| `Uuids.parser()`, a `UuidParser.Builder<UUID>` | `UuidFormat.builder()`, a `UuidFormat.Builder` |
| `UuidParser<T>` | `UuidFormat`, which is not generic |
| `UuidParser.ANY` | `UuidFormat.STANDARD` |
| `UuidParser.Builder.variants`, `versions(long...)`, `validate`, `build` | the same on `UuidFormat.Builder` |
| `UuidParser.Builder.versions(Collection<Integer>)` | `UuidFormat.Builder.versions(Collection<Long>)`, or `versions(long...)` |
| `UuidParser.Builder.reading(UuidValue<U>, UuidRefusal<U>)` | `UuidFormat.Builder.readRefusal(UuidFormat.ReadRefusal)`, and the `UuidValue` given at the read, `readValue(text, value)` |
| `UuidParser.parse` of the three inputs | `readUuid`, or `readValue(…, value)` for a value of the caller's |
| `UuidParser.tryParse` of the three inputs | `tryReadUuid`, or `tryReadValue(…, value)` |
| `UuidParser.isValid` | `UuidFormat.isValid` |
| `UuidParser.violation(UUID)`, an `Optional<Constraint>` | `UuidFormat.isWritable(UUID)`, a `boolean`; a caller who wants the constraint writes, and its `WriteRefusal` is handed it |
| `UuidParser.variants()`, a `List<UuidVariant>`, empty where unset | `UuidFormat.variants()`, an `Optional<List<UuidVariant>>`, empty where unset |
| `UuidParser.versions()`, a `List<Integer>`, empty where unset | `UuidFormat.versions()`, an `Optional<List<Long>>`, empty where unset |
| `UuidRefusal<T>`, whose `syntax` and `constraint` answer a value | `UuidFormat.ReadRefusal`, whose `syntax` and `constraint` answer the exception to throw, and are handed the format besides; `constraint` is handed the text and not the halves |
| `UuidRefusal.throwing()` | `UuidFormat.ReadRefusal.throwing()` |
| `UuidRefusal.of(SyntaxFunction, ConstraintFunction)`, `UuidRefusal.SyntaxFunction`, `UuidRefusal.ConstraintFunction` | none: a `UuidFormat.ReadRefusal` is a class of the caller's with both methods |

A refusal of the parser that answered a value in place of throwing has no equal: a format's read answers a value or
throws. A caller that wants a value for a refused text calls `tryReadValue` and supplies it, or catches what its
`ReadRefusal` answers.

## Conformance to RFC 9562

- **The text is the RFC's one form, by default.** 36 characters: groups of 8, 4, 4, 4 and 12 hexadecimal digits,
  separated by single hyphens, the digits in upper case, lower case or both. Nothing else is accepted by a format of
  no form given. `UUID.toString()` and `UuidFormat.write` write the same form in lower case. The forms `COMPACT` and
  `BRACED` are this library's own, which the RFC does not state: the 32 digits alone, and the 36 characters inside
  braces as MS-DTYP section 2.3.4.3 writes a GUID.
- **The octets are in network order**, the most significant first, which is the order the RFC sets for every field
  and the order of the digits in the text.
- **The variant is read from the leading bits of the ninth octet**, the first digit of the fourth group: `0` to `7`
  is `NCS_COMPATIBLE`, `8` to `b` is `IETF`, `c` and `d` are `MICROSOFT_COMPATIBLE`, `e` and `f` are
  `RESERVED_FUTURE`. The RFC defines the layouts of `IETF` alone.
- **The version is the first digit of the third group**, 0 to 15, and is a version only where the variant is
  `IETF`, so `Uuids.version` answers it there alone, as it is: 1 and 6 hold a time counted from 1582, 7 a time
  counted from 1970, 3 and 5 are made from a name by hashing, 4 is random, 8 is for a layout of the maker's own, 2 is
  kept for DCE security, and 0 and 9 to 15 are answered though the RFC gives them no meaning.
- **The time is read for versions 1, 6 and 7 of the variant `IETF`**, each from its own layout. Versions 1 and 6
  hold the same 60-bit count of 100-nanosecond intervals since 1582-10-15T00:00:00Z: version 1 its lowest 32 bits
  first, then the next 16, then the highest 12 after the version digit; version 6 its highest 48 first, then the
  lowest 12. Version 7 holds a count of milliseconds since 1970-01-01T00:00:00Z in its first 48 bits.
- **`NIL` and `MAX`** are the UUIDs the RFC sets aside with all 128 bits 0 and all 128 bits 1. Neither is of the
  variant `IETF`: `NIL` is `NCS_COMPATIBLE` and `MAX` is `RESERVED_FUTURE`.
- **`OCTET_ORDER` orders by the octets as unsigned numbers**, which is the order of the lower-case text, the order
  the RFC designs versions 6 and 7 to sort in by time.

## Rules a newcomer meets

- **Read with `UuidFormat`, never `UUID.fromString`.** `UUID.fromString` takes text the RFC does not:
  `UUID.fromString("1-2-3-4-5")` is `00000001-0002-0003-0004-000000000005`. `UuidFormat.readUuid` is strict: a text
  of another form than the format's, a `urn:uuid:` prefix, a space or line break before or after, and a group
  shorter or longer than its place are all refused. A digit is ASCII `0`-`9`, `a`-`f` or `A`-`F` and nothing else:
  FULLWIDTH DIGIT ONE (U+FF11) and ARABIC-INDIC DIGIT ONE (U+0661), which `Character.digit` takes as digits, are
  refused.
- **Refusals are unchecked.** `UuidSyntaxException` and `UuidConstraintException` extend `UuidParserException`, a sealed
  `IllegalArgumentException`. The characters are judged left to right, and the first one out of place is reported:
  `SEPARATOR` where a hyphen belongs (index 8, 13, 18 or 23 of the hyphenated form) or a brace, and something else is
  there, `DIGIT` where a hexadecimal digit belongs and something else, a hyphen or a brace included, is there. Only when
  every character up to the form's last is as required is the length judged, and refused as `LENGTH` at the end of a
  text that is short, or at the form's length, the character after its last, of a longer one. Every character before the
  index is ASCII, so the index is the same whether a language counts UTF-16 units, code points or UTF-8 octets, and the
  reason and index are the same in every port of this library. The message is for reading and may change.
- **A refusal holds nothing of the text, and is safe to log.** Its message states the reason, the index and the
  text's length, and quotes nothing; no accessor answers the text or the UUID it names, and it has no cause. A length
  refused is counted in code points, and of octets in the characters UTF-8 decodes them to, each maximal subpart of a
  sequence that is no UTF-8 (Unicode §3.9) one. A caller that wants to show the text it refused quotes it itself, with
  ltr8-unicode-units' `io.ltr8.unicode.units.Quote`, and one that wants the UUID an option refused gives the format a
  `ReadRefusal`, whose `constraint` is handed its text.
- **Write with `UUID.toString()`**, or with `UuidFormat.write` into a buffer of your own, which give the RFC's form in
  lower case whatever case was read; a format of another form writes that form, in lower case.
- **Order with `Uuids.OCTET_ORDER`.** `UUID.compareTo`, the natural order, compares each 64-bit half as a signed
  number, and cannot be changed: it puts `80000000-0000-0000-0000-000000000000` before
  `7fffffff-ffff-ffff-ffff-ffffffffffff`, where the text and the octets put it after. A sort, a `TreeMap`, a
  `TreeSet` or a `sorted()` that should follow the octets is given `OCTET_ORDER`; one given nothing follows the
  natural order.
- **Read the time with `Uuids`, never `UUID.timestamp()`.** `UUID.timestamp()` throws
  `UnsupportedOperationException` for every version but 1, and for version 1 returns the raw count of 100-nanosecond
  intervals since 1582. `Uuids.timestampField` answers that field, in its own unit, for versions 1, 6 and 7;
  `Uuids.timestampInstant` the time exactly, as an `Instant`; and `Uuids.unixMillis` the time in whole milliseconds
  since 1970, for versions 1 and 6 the millisecond the time falls in, rounded toward the past. Each is empty for
  every other version and every other variant.
- **Read the variant with `Uuids.variant`.** `UUID.variant()` returns a number (2 for the IETF's variant);
  `Uuids.variant` returns the family, a `UuidVariant`.
- **Read the version with `Uuids.version`, not `UUID.version()`.** A version says how a UUID was made only within
  the IETF variant. `UUID.version()` answers the same four bits whatever the variant, so a UUID of another family
  can report a version it does not have: `919108f7-52d1-4320-cbac-f847db4148a8` is Microsoft-compatible, and
  `UUID.version()` says 4. `Uuids.version` is empty for every variant but `IETF`, `NIL` and `MAX` among them.
- **Any 128 bits are a UUID.** Nothing checks that the bits follow a layout: a version 7 whose time is in the future,
  or a version 0, is read, converted and ordered like any other, unless a `UuidFormat` is told to admit only some
  versions.
- **The time is read as UTC.** RFC 9562 lets a maker of version 1 that has no UTC use its local time instead, which
  nothing in the UUID records. Version 7 is read to the millisecond: a finer fraction its maker may have put in the
  bits after the version is not read. Version 2, whose time the RFC does not lay out, has none here.
- **The halves are the JDK's.** `getMostSignificantBits()` is the first 8 octets and `getLeastSignificantBits()` the
  last 8, and `new UUID(most, least)` takes them in that order.
- **No array is shared.** `Uuids.toBytes(UUID)` returns a new array on each call, and `Uuids.ofBytes` reads the array
  it is given and keeps nothing of it.
- **`null` is refused** with a `NullPointerException` naming the argument. The options of a format are the exception: a
  null given to the builder's `variants` or `versions`, or a list that holds a null, is refused as it is given, with a
  `NullPointerException` whose message is the JDK's, or which has none, so it may not name the argument.

## What a read allocates

Bytes allocated per call, for `919108f7-52d1-4320-9bac-f847db4148a8`, refused with its last digit a `g`. **Beyond the
value** is what a successful call allocates and drops: its bytes less those of `new UUID(most, least)`. A
`tryRead`'s `Optional` (16 bytes) is counted beyond the value. For a form that returns a `boolean`, the figure is
everything it allocates. A thrown refusal is the exception, its message and its stack trace, most of it the stack
trace, which grows with the caller's stack: these were measured with the read called from a frame 103 deep.

The text is read by index and never copied short of a refusal, so a whole text, a range `[from, to)`, a
`CharSequence` that is not a `String` and a range of octets cost the same on success; each is measured.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `UuidFormat.STANDARD.readUuid` | `UUID` (32) | 0 | 2,880 | |
| `UuidFormat.STANDARD.tryReadUuid` | `Optional<UUID>` | 16: the `Optional` | | 0 |
| `UuidFormat.STANDARD.isValid` | `boolean` | 0 | | 0 |
| `versions(4, 7)` format, `.readUuid` | `UUID` (32) | 0 | 2,792, version 1's `c232ab00-9414-11ec-b3c8-9f6bdeced846` | |
| the same format, `.tryReadUuid` | `Optional<UUID>` | 16 | | 0 |
| the same format, `.isValid` | `boolean` | 0 | | 0 |
| `readUuid(byte[], from, to)`, either format | `UUID` (32) | 0 | 2,896; by a constraint 2,808 | |
| `tryReadUuid(byte[], from, to)`, either | `Optional<UUID>` | 16 | | 0 |
| `isValid(byte[], from, to)`, either | `boolean` | 0 | | 0 |
| `readValue`, a value function returning a held value | the value | 0; `tryReadValue` 16, the `Optional` | | 0 |
| `readString` of a whole `String` | the `String` itself | 0 | | 0 |

A refusal thrown over octets costs 16 bytes more, the `CharSequence` it is handed. A format's refusal that answers an
exception it holds allocates nothing, but the view of the octets over a `byte[]`, 16 bytes. A format's write allocates
nothing: of a `UUID`, of its halves or of a `String`, into a `StringBuilder` with room for the 36 characters or into a
`byte[]`. Each figure is the same under `COMPACT` and `BRACED`, of the same text in that form, and the test holds
each to it. A refused write of a `UUID` or of its halves makes the 32-byte spelling its refusal is handed: a refusal
that answers an exception it holds allocates that alone, and a thrown one 2,824. `toBytes(uuid, destination, offset)`
allocates nothing, and `ofBytes(octets, offset)` the `UUID` alone.

Measured on JDK 25.0.2 (Oracle HotSpot, 64-bit, arm64), with compressed oops and class pointers and without compact
object headers, **in the interpreter** (`-Xint`). The interpreter allocates exactly what the bytecode does, the same
on every run; compiled code only allocates less, because C2's escape analysis removes an object, such as the
`Optional` a `tryReadUuid` returns, at some call sites and not at others. So each figure is the most a call allocates,
a thrown refusal's at the depth of stack stated.

`UuidParseAllocationTest` holds these figures: exactly zero where the figure is zero,
exactly the bytes of the same objects built by the test where a call returns a value, the `UUID`, the `Optional`
around it or the view of the octets, and the figure as a ceiling for a thrown refusal, which fails the test only by
allocating more: a figure guards against a regression, and a JDK that allocates less has made none. A thrown refusal
is measured from a stack made up to the same depth whatever runs the test, and `parseAllocation` sets the object
layout the figures are of, which is every JDK's default from 21 to 26, so they come out the same on Java 21 to 27.
`./gradlew parseAllocation` runs it, and `test` runs it.

## Speed

Every read reads its format's exact form first: of `HYPHENATED` the four hyphens, of `BRACED` the braces and the
hyphens, then the 32 digits through a table of ASCII's hexadecimal digits. Anything that is not exactly that falls back
to the scan of one character at a time, which alone names a refusal's reason and index. `UUID.fromString` is not used:
it takes a `String` alone, it builds a `UUID` a caller's value function may not want, and off its own fast path it is
lenient, taking `+1234567-89ab-cdef-0123-456789abcdef`, so its answer is not this grammar's.

Nanoseconds a call, median of 14 timed runs over two JVMs, cycling through 1,024 distinct version-4 texts, JDK 25.0.2,
Apple M3 Max, JIT warmed, with the JDK's own call beside each where it has one. These were measured of 1.0.0's
`Uuids` and `UuidParser`, whose reading and writing the format's methods named here do in the same steps; the format
itself has not been timed:

| | ns | The JDK's |
|---|---|---|
| `readUuid`, a `String`, a range of one, or a `StringBuilder` | 25 | `UUID.fromString`: 18 |
| `tryReadUuid` | 41 | |
| `isValid` | 27 | |
| a `versions(4, 7)` format, `.readUuid` | 25 | |
| `readUuid(byte[], from, to)` / `isValid(byte[], from, to)` | 22 / 22 | |
| `write(byte[], offset, most, least)` | 6.1 | `UUID.toString()`: 7.9 |
| `write(StringBuilder, most, least)` | 25 | `append(uuid.toString())`: 9.6 |

The JDK writes a `UUID`'s text into a `String` of its own faster than a `StringBuilder` takes one character at a time,
so `append(uuid.toString())` is quicker where a `String` and the `UUID` it is written from are allocations the
caller can afford.

Timed the same way of the format, on JDK 25.0.2, a read or a write of `COMPACT` or of `BRACED` takes from as long as
the same call of `HYPHENATED` to 7 ns longer, and a call of `HYPHENATED` as long as it did before the forms.

## What is not covered

- **No UUID is generated**, of any version: no time-based version (1, 6, 7), no random version (4), no name-based
  version (3, 5) and no custom version (8). There is no clock, no source of randomness and no hashing.
- **No other text form** is read or written than the three: no `urn:uuid:`, no parentheses, no upper-case output,
  and no format that reads more than one form.
- **No other byte order.** Microsoft's GUIDs store their first three fields least significant octet first; the RFC
  leaves that outside its scope, and so does this library.
- **No field but the variant, the version and the time is read.** The clock sequence and node of versions 1 and 6,
  the random bits of versions 4 and 7, and the fields of version 2 and of the other variants are left in the bits.

## Building

```
scripts/fetch-suite.sh           # fetches the project's conformance suite, which the tests read
./gradlew build                  # compiles, generates the Javadoc and runs the tests
./gradlew parseAllocation        # what each read and write allocates, in the interpreter; `test` runs it too
./gradlew publishToMavenLocal    # installs io.ltr8:ltr8-uuid:1.0.1-SNAPSHOT in ~/.m2
```

The build compiles for Java 21 on whichever JDK runs it, 21 or later, and the tests run on that JDK. To test on
another, run the build with `JAVA_HOME` set to it.

The tests include the project's conformance suite, which `scripts/fetch-suite.sh` copies into `.suite/` at the hub
commit the file `SUITE_PIN` names: from a clone of the hub beside this repository, `../ltr8-uuid`, when it holds that
commit, and otherwise from GitHub. Without it the tests fail, saying to run the script.

## Issues and contributions

Every port of the project answers the same questions, and the ports agree on a version's `MAJOR.MINOR`, which means the
same answers in each, but for the
[differences the hub lists](https://github.com/ltr8-io/ltr8-uuid/blob/main/docs/differences.md). The patch is each
port's own: a fix to that port alone, which changes no answer the suite asks for and moves no other port's number. The
project's conformance suite at version `MAJOR.MINOR` is the hub at the tag `vMAJOR.MINOR.0`.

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
