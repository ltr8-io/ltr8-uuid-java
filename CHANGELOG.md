# Changelog

What each version of `ltr8-uuid` changed. Its `MAJOR.MINOR` is the project's, the same in every port; its patch is
this port's own.

## Unreleased

An experiment for ltr8-io/ltr8-io-standards#99, not for release.

- `UuidFormat` reads RFC 9562's text and writes it under one set of options, built by `UuidFormat.builder()`, with
  `UuidFormat.STANDARD` the format of none. Its builder takes `variants` and `versions` as the parser's does, and a
  `ReadRefusal` and a `WriteRefusal`, each answering the exception to throw. The reads are `readUuid`, `readValue`
  with a `UuidValue` given at the read, and `readString`, each over a `CharSequence`, a range of one or a range of a
  `byte[]`, with a `tryRead` beside each and `isValid`. The writes append a `UUID`, its two halves or a `String` to a
  `StringBuilder`, or set a `UUID` or its halves into a `byte[]`, and refuse what the format's read would refuse.
- The format replaces the parser. Removed: `UuidParser` and its builder, `UuidParser.ANY` and the builder's
  `reading`; `UuidRefusal`, whose functions answered a value, with `UuidRefusal.of` and its two function types; and
  the static functions of `Uuids` that were a call on `UuidFormat.STANDARD`: `parse`, `tryParse` and `isValid` of
  each input, `parser()` and `writeText`. The README's "What was removed" names what replaces each. A caller who
  answered a refusal with a value calls `tryReadValue`, or catches what its `ReadRefusal` answers.
- The refusals keep their reasons and indexes. `UuidParserException` keeps its name. A constraint refusal's message
  now says "the format admits" where it said "the parser admits"; the message is not part of the contract.
- Aligned with the other Java formats, each a break of a released name or type:
  - every method of `ReadRefusal` and `WriteRefusal` is handed the format that refused, after what was read or
    written and before the reason or constraint, so that a refusal reads the options back;
  - a `WriteRefusal` is handed what it was asked to write first: the text of a `String`, or the halves of a `UUID`
    or of the halves written. A `String` refused by a constraint has a method of its own, handed the text and the
    halves it names;
  - `violation(UUID)` and `violation(long, long)` are `isWritable(UUID)` and `isWritable(long, long)`, a `boolean`;
  - `variants()` and `versions()` answer an `Optional`, empty where the option was not set, and `versions()` a list
    of `Long`; the builder's `versions(Collection<Integer>)` is `versions(Collection<Long>)`, beside
    `versions(long...)`;
  - a value function that returns null makes every read through it throw a `NullPointerException`, `tryReadValue`
    too, where `readValue` returned null and `tryReadValue` answered empty.
- The refusals are handed text, and no value:
  - `ReadRefusal.constraint` is handed the text, its range, the format and the constraint, and no longer the two
    halves; the text is all of the UUID, and `UuidFormat.STANDARD.readUuid` of it makes it;
  - `WriteRefusal` has two methods, `syntax` and `constraint`, each handed the text of what was written. A write of a
    `String` hands the caller's own text; a write of a `UUID` or of its halves hands the library's spelling of it,
    its lower-case text, made only when the refusal is to be called. The two `constraint` methods of the halves are
    one;
  - `isWritable(CharSequence)` is true exactly where a write of the text would succeed.
- `ReadRefusal` and `WriteRefusal` are nested in the format, as `UuidFormat.ReadRefusal` and
  `UuidFormat.WriteRefusal`, and the top-level interfaces are removed, so that a class that implements the refusals of
  two ltr8 libraries imports both. Their methods are unchanged.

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
