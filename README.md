# ltr8-uuid

ltr8-uuid is a Java library for UUIDs, the Universally Unique Identifiers of
[RFC 9562](https://www.rfc-editor.org/rfc/rfc9562): values of 128 bits, written as 32 hexadecimal digits in five
groups, whose version says how they were made.

It is the Java port of the ltr8-uuid project, one library in several languages, whose hub is
[ltr8-io/ltr8-uuid](https://github.com/ltr8-io/ltr8-uuid). The documentation of the ltr8 libraries is published at
https://ltr8.io.

The repository holds the build and no implementation yet, and nothing is released.

## Requirements

- Java 21 or later.
- No dependencies.

The coordinates are `io.ltr8:ltr8-uuid`, and the module is `io.ltr8.uuid`.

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
