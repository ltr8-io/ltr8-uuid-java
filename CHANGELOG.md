# Changelog

What each version of `ltr8-uuid` changed. Its `MAJOR.MINOR` is the project's, the same in every port; its patch is
this port's own.

## 1.1.0 - YYYY-MM-DD

What changes for a caller of 1.0.0 (ltr8-io/ltr8-io-standards#99):

- Removed: `UuidParser`, with `UuidParser.ANY` and `UuidParser.Builder`; `UuidRefusal`, with `of`, `throwing`,
  `SyntaxFunction` and `ConstraintFunction`; and the functions of `Uuids` that read or wrote the text: `parse`,
  `tryParse` and `isValid` of each input, both `writeText` and `parser()`. The table at the end of this section names
  what replaces each.
- What a caller changes:
  - `Uuids.parse`, `tryParse` and `isValid`, and `UuidParser.ANY`'s, are `UuidFormat.STANDARD`'s `readUuid`,
    `tryReadUuid` and `isValid`. `Uuids.writeText(most, least, out)` is `UuidFormat.STANDARD.write(out, most, least)`,
    and `writeText(most, least, bytes, offset)` is `write(bytes, offset, most, least)`.
  - `Uuids.parser()` is `UuidFormat.builder()`. A parser built with `reading(value, refusal)` is a format whose read
    is handed the value, `readValue(text, value)`, and whose `readRefusal` answers the exception to throw. A caller
    who answered a refusal with a value calls `tryReadValue`, or catches what its refusal answers.
  - A constraint refusal is handed the text of the UUID and its variant and version, and not its two halves;
    `UuidFormat.STANDARD.readUuid` of the text makes it.
  - `violation(UUID)`, an `Optional<Constraint>`, is `isWritable(UUID)`, a `boolean`. A caller who wants the
    constraint writes, and its `WriteRefusal` is handed it.
  - `variants()` and `versions()` answer an `Optional`, empty where the option was not set, where they answered an
    empty list. `versions()` is a list of `Long`, where it was of `Integer`, and the builder's
    `versions(Collection<Integer>)` is `versions(Collection<Long>)`; `versions(long...)` is kept.
  - A value function that returns null makes every read through it throw a `NullPointerException`, `tryReadValue`
    too, where `parse` returned null and `tryParse` answered empty. Its message is `the value function answered
    null`, the same in every Java library of the family (ltr8-io/ltr8-io-standards#118).
- Added: `UuidFormat`, which reads RFC 9562's text and writes it under one set of options. `UuidFormat.STANDARD` is
  the format of none, and `UuidFormat.builder()` takes `variants`, `versions`, a `readRefusal` and a `writeRefusal`,
  with `validate` and `build` as the parser's builder had them.
  - The reads are `readUuid`, `readValue`, with a `UuidValue` given at the read, and `readString`, the text as given.
    Each reads a `CharSequence`, a range of one or a range of a `byte[]`, and has a `tryRead` beside it. `isValid` is
    true exactly where a read would answer.
  - The writes append a `UUID`, its two halves or a `String` to a `StringBuilder`, or set a `UUID` or its halves into
    a `byte[]` and return the index after them. A write refuses what the format's read would refuse. `isWritable`, of
    a `UUID`, of its halves or of a text, is true exactly where a write would succeed.
  - `UuidFormat.ReadRefusal` and `UuidFormat.WriteRefusal`, given to the builder, answer the exception the format
    throws, and never a value. Each has `syntax`, handed the text, the format, the reason and the index, and
    `constraint`, handed the text, the format, the constraint, and the variant and the version found: a `UuidVariant`,
    and a `long` of the four version bits as written, 0 to 15, handed whatever the variant and a version only in the
    variant `IETF`. A read's are handed the range besides. A write of a `UUID` or of its halves hands its lower-case
    text. `throwing()` answers the library's own exceptions, the default, which hold nothing of the UUID.
- Added: the option `form` of `UuidFormat`, a `UuidFormat.Form`, which picks the text a format reads and writes:
  `HYPHENATED`, RFC 9562's 36 characters, where it is not given; `COMPACT`, the same 32 digits with no hyphen; and
  `BRACED`, the 36 characters inside `{` and `}`, 38 in all (ltr8-io/ltr8-uuid#62). `UuidFormat.Builder.form` sets
  it, and refuses a null; `form()` answers the form in force; `UuidFormat.COMPACT` and `UuidFormat.BRACED` are the
  formats of those forms and no other option.
  - A format reads its own form alone, the digits in either case, and writes it in lower case. Every read, quiet
    form, check and write is of the form: a write into a `byte[]` writes 32, 36 or 38 octets and answers the index
    after them, and a refused write of a value hands its refusal the form's text.
  - No reason is added. `SEPARATOR` is widened to a character other than the form's own in any place that holds no
    digit: under `BRACED`, a character other than `{` at 0 or `}` at 37 too. Under `COMPACT` no text is refused for
    it. `LENGTH` is at the end of a shorter text and at 32, 36 or 38 of a longer one, so under `BRACED` a missing
    closing brace is `LENGTH` at 37.
  - The format of no option, `UuidFormat.STANDARD` among them, answers every text as before, and the value and its
    own text, `UUID.toString()`, are the same whatever form a UUID was read from.
- Kept: `UuidParserException`, its name, and its two kinds with their reasons and indexes; `UuidOptionRefusal`,
  `UuidValue`, `UuidVariant`, and the other functions of `Uuids`. A constraint refusal's message says "the format
  admits" where it said "the parser admits"; the message is not part of the contract.

Each removed member, and what a caller writes in its place:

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

## 1.0.0 - 2026-12-17

The first release. It reads, writes and inspects the UUIDs of RFC 9562, and makes none. The value is
`java.util.UUID`, and `Uuids` holds static functions over it
([ltr8-io/ltr8-uuid#2](https://github.com/ltr8-io/ltr8-uuid/issues/2)):

- `parse`, `tryParse` and `isValid` read RFC 9562's 36-character text and no other form, from a `CharSequence`, whole
  or over a range, or from a range of a `byte[]`. A text not of the form is refused with a `UuidSyntaxException`,
  whose `reason`, `LENGTH`, `SEPARATOR` or `DIGIT`, and `index` are the same in every port of the project.
- `writeText` writes the text from the two halves into a `byte[]` or a `StringBuilder`; `toBytes` and `ofBytes`
  convert the 16 octets; `OCTET_ORDER` orders by them; `NIL` and `MAX` are the two UUIDs the RFC sets aside.
- `variant` answers a `UuidVariant`; `version` answers the version in the variant `IETF` alone; and
  `timestampField`, `unixMillis` and `timestampInstant` answer the time of versions 1, 6 and 7.
- `Uuids.parser()` builds a `UuidParser` that admits only the variants and versions it is given, and refuses the rest
  with a `UuidConstraintException` naming the option. Its builder's `validate` reports every violation of its options
  to a `UuidOptionRefusal`. The parser is generic in what a parse returns: `reading(value, refusal)` binds a
  `UuidValue` and a `UuidRefusal`, which decide what a parse builds and what a refusal answers. Both of a
  `UuidRefusal`'s methods are required, and `UuidRefusal.of` takes one function for each
  ([ltr8-io/ltr8-uuid#41](https://github.com/ltr8-io/ltr8-uuid/issues/41)).
- Every refusal of a parse is a `UuidParserException`, a sealed `IllegalArgumentException` that permits
  `UuidSyntaxException` and `UuidConstraintException` alone, so a switch over it needs no `default`. A later kind of
  refusal is a change a caller sees: it breaks such a switch
  ([ltr8-io/ltr8-uuid#45](https://github.com/ltr8-io/ltr8-uuid/issues/45)).
- A refusal holds nothing of the input, and is safe to log: its message states the reason, the index and, for
  `LENGTH`, the text's length in code points, and no refusal has a cause. A caller that shows its text quotes it
  itself, with ltr8-unicode-units' `io.ltr8.unicode.units.Quote`
  ([ltr8-io/ltr8-uuid#35](https://github.com/ltr8-io/ltr8-uuid/issues/35)).
- Refusals are not meant to be serialized, and no serialized form is kept between versions
  (ltr8-io/ltr8-io-standards#77).

It needs Java 21, and depends on ltr8-unicode-units 1.0.0, by which it counts a refused text's characters, those of
octets that are no UTF-8 one a maximal subpart
([ltr8-io/ltr8-uuid#32](https://github.com/ltr8-io/ltr8-uuid/issues/32)).
