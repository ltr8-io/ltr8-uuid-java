# Changelog

What each version of `ltr8-uuid` changed. The versions are the project's, the same in every port.

## Unreleased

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
