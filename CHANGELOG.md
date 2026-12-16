# Changelog

What each version of `ltr8-uuid` changed. Its `MAJOR.MINOR` is the project's, the same in every port; its patch is
this port's own.

## Unreleased

**What changes** (ltr8-io/ltr8-io-standards#77):

- **No refusal declares a `serialVersionUID`.** Refusals are not meant to be serialized; no serialized form is kept
  between versions.

**What is added** (ltr8-io/ltr8-uuid#45):

- **`UuidParserException`, a sealed base of every refusal of a parse.** It extends `IllegalArgumentException` and
  permits `UuidSyntaxException` and `UuidConstraintException`, which now extend it, so a caller catches one type and
  switches over it with no `default`. Their names, accessors and messages are as they were, and a catch of
  `IllegalArgumentException` still catches both. A new kind of refusal is a change a caller sees: it breaks such a
  switch.

**What breaks** (ltr8-io/ltr8-uuid#41):

- **A parser's builder binds its value function and refusal; the reader and the per-call overloads go.**
  `UuidParser` and its `Builder` are generic in what a parse returns, and `Builder.reading(value, refusal)` gives a
  builder of the same options whose parser answers through those two. `parse`, of text, a range and octets, answers
  through the pair bound; `tryParse` makes its value with the value function and answers a refusal empty, never
  calling the refusal; `isValid` and `violation` call neither. Removed: `UuidReader`, `UuidParser.reader`, and every
  `parse` that took a `UuidValue` and a `UuidRefusal`, on `UuidParser` and on `Uuids`. `Uuids.parser()` is a
  `UuidParser.Builder<UUID>`, and `UuidParser.ANY` a `UuidParser<UUID>`; `Uuids.parse`, `tryParse` and `isValid` are
  as they were.

  ```java
  // Before
  UuidParser parser = Uuids.parser().versions(7).build();
  UUID id = parser.parse(text, UUID::new, refusal);
  UuidReader<UUID> reader = parser.reader(UUID::new, refusal);
  UUID read = reader.read(octets, from, to);
  String named = Uuids.parse(text, value, stringRefusal);

  // After
  UuidParser<UUID> parser = Uuids.parser().versions(7).reading(UUID::new, refusal).build();
  UUID id = parser.parse(text);
  UUID read = parser.parse(octets, from, to);
  String named = Uuids.parser().reading(value, stringRefusal).build().parse(text);
  ```

**What breaks** (ltr8-io/ltr8-uuid#35):

- **A refusal holds nothing of the text, and is safe to log.** A `UuidSyntaxException`'s message no longer quotes
  the text: it states the reason, the index and the text's length. A `UuidConstraintException` holds nothing of the
  UUID it refused. Removed: `UuidConstraintException.uuid()`, and the UUID from its message. A caller that wants the
  text quotes it itself, with ltr8-unicode-units' `io.ltr8.unicode.units.Quote`; one that wants the UUID an option
  refused gives a `UuidRefusal`, whose `constraint` is handed its two halves.
- **Every method of a refusal is required.** `UuidRefusal.constraint` has no default, and `UuidRefusal` is no
  longer a functional interface, since a lambda of `syntax` alone threw `UuidConstraintException` for a UUID a
  parser's options refuse. Compile again, and where a lambda was given as a `UuidRefusal`, give
  `UuidRefusal.of(syntax, constraint)`, which takes one function for each; a class that implements `UuidRefusal`
  implements `constraint`. `UuidRefusal.of`, `UuidRefusal.SyntaxFunction` and `UuidRefusal.ConstraintFunction` are
  added.

The first release. It reads and writes the UUIDs of RFC 9562. It depends on ltr8-unicode-units 1.0.0, by which it
counts a refused text's characters, those of octets that are no UTF-8 one a maximal subpart.
