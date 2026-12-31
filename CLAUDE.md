# ltr8-uuid — RFC 9562 UUIDs

A Java library, `io.ltr8.uuid`, for UUIDs, the Universally Unique Identifiers of RFC 9562. Its runtime
dependencies are of the ltr8 family alone: it may depend on another ltr8 library, and on nothing outside the family.
It has one, ltr8-unicode-units 1.0.0 (`io.ltr8:ltr8-unicode-units`, module `io.ltr8.unicode.units`): a
refused text's length in code points is that library's, and this one holds no copy of it. Where the JDK answers that
question alike and faster, ltr8-unicode-units takes the JDK's answer itself; this library does not go round it.

The value is `java.util.UUID`; the library defines no value type. `UuidFormat`, built by `UuidFormat.builder()`, with
`UuidFormat.STANDARD` the format of no option, reads one form of a UUID's text and nothing else, from a `CharSequence`,
whole or over a range, or from the octets of a range of a `byte[]` (`readUuid`, `readValue`, `readString`, a `tryRead`
beside each, and `isValid`), and writes it into the caller's `StringBuilder` or `byte[]` (`write`). The form is its
option `form`, a `UuidFormat.Form`: `HYPHENATED`, RFC 9562's 36 characters, where none is given; `COMPACT`, the 32
digits; or `BRACED`, the 36 characters inside braces. `UuidFormat.COMPACT` and `UuidFormat.BRACED` are the formats of
those forms and no other option. It admits only the variants and versions it is given, and refuses the rest with
`UuidConstraintException`; its builder's `validate` reports every violation of its options to the caller's
`UuidOptionRefusal`. A format is not generic: the caller's `UuidValue` is given at the read, to `readValue`, and its
builder takes a `UuidFormat.ReadRefusal` and a `UuidFormat.WriteRefusal`, interfaces nested in it, which answer the
exception to throw. `Uuids` holds static functions over `UUID` for what it lacks: `toBytes` and `ofBytes` convert the 16
octets; `OCTET_ORDER` orders by them; `variant` names the family; `version` reads the version where the variant has one;
and `unixMillis`, `timestampField` and `timestampInstant` read the time of versions 1, 6 and 7. No function of `Uuids`
reads or writes the text. `UuidVariant` names the four variant ranges, and `UuidSyntaxException`, with its `Reason`, is
thrown for text that is not of the form. The two exceptions are every subtype of the sealed `UuidParserException`, so a
caller's switch over it needs no default. The scope is parse, format and inspect: no version is generated, so there is
no clock, no randomness and no hashing, and adding any is a change of scope that starts at the hub.

`README.md` is the account a consumer reads. Outstanding work is the hub's issues, and this repository keeps no list
of its own.

This repository is the Java port of the ltr8-uuid project, one library in several languages, managed from its hub,
`../ltr8-uuid` (`ltr8-io/ltr8-uuid`). The hub holds what every port shares: the issues, the conformance suite
(`conformance/`), each question's name in each language (`docs/surface.md`), the differences that are deliberate
(`docs/differences.md`) and the rules of a release (`docs/releasing.md`).

- **No port is the reference.** Two ports that differ are settled by RFC 9562, and never by what another port
  answers.
- **A change starts from an issue at the hub**, which commits and pull requests reference as
  `Refs ltr8-io/ltr8-uuid#N` and never close: an issue that names ports is closed at the hub, when its fix is released
  in every port it names. No issue is opened in this repository, and no pull request is taken from outside the
  project: a change is made across every port at once.
- **The ports agree on `MAJOR.MINOR`, and the patch is this port's own**. Every port at `X.Y` gives the answers of the
  conformance suite at `X.Y`, which is the hub at the tag `vX.Y.0`, but for the differences `docs/differences.md`
  lists. A minor or major version changes what a caller sees, and is released in every port together. A patch fixes
  this port alone: a defect against the suite, the cost, the build, or packaging that Java alone needs and that breaks
  no dependent. It changes no answer the suite asks for, and moves no other port's number. A prerelease, `-SNAPSHOT`,
  is this port's own and claims no alignment.

The library is written for TSON, whose Java implementation (`litterat/ltr8-io-tson-java`) reads UUIDs in its module
`tson-atom`. A commit imported from there carries an `Imported-from:` trailer naming the original, and an issue or
pull request such a message names is that repository's (`litterat/ltr8-io-tson-java#N`).

## Build

```
scripts/fetch-suite.sh           # the conformance suite at the hub commit SUITE_PIN names, into .suite/
./gradlew build                  # compiles, generates the Javadoc (doclint) and runs the tests
./gradlew test --tests "io.ltr8.uuid.<a test class>"
./gradlew parseAllocation        # what each parse allocates, in the interpreter (-Xint); `test` depends on it
./gradlew publishToMavenLocal    # unsigned, and needs no key
scripts/check-line-length.sh     # lines this working tree adds over 125 characters
```

The tests include the project's conformance suite, which `HubVectorsTest` reads through `io.ltr8.vectors.HubSuite`, the
reader every ltr8 library's Java shares, from `.suite/cases/`: the hub's `conformance/cases/` at the commit `SUITE_PIN`
names, whose `README.md` is the contract the reader is written to. `scripts/fetch-suite.sh` fetches it, from the sibling
`../ltr8-uuid` when that holds the commit and otherwise from GitHub, replaces a `.suite/` at another commit and leaves
one at the pin alone. CI runs it before the build. Without `.suite/`, or with `.suite/PIN` other than `SUITE_PIN`, the
reader fails and says to run the script; it never skips. `.suite/` is ignored by git and is in no jar. A change to the
suite reaches this port by moving the pin, which is a change of its own, and its report gives the count of cases run,
which `HubVectorsTest` asserts with the cases of each shape the per-case wrapper counts.

The suite is written to version 3 of the case format, the one version the reader reads. The port declares no
capability, so no case is skipped. The reader proves each comparison it makes by its own tests, not by the suite:
`HubRunnerTest` gives each comparison a planted wrong answer and runs the entry point over a planted suite, and
`io.ltr8.vectors`' `HubSuiteCaseFaultsTest`, `HubSuiteCapabilitiesTest` and `HubSuiteEntryTest` plant faults of a case,
of the README's table of capabilities and of a whole suite. Each form of `UuidFormat` and of its builder is asked, and
each answer it gives is compared: a value, a text, an `Optional`, an end index, a boolean, a refusal and what a
caller's refusal is handed. A change to the reader keeps each of them failing where a comparison of it is turned off.
A line that tells a question's name without asking it, or asks another form under its name, is no test's to see, and
is the review's.

The build compiles for Java 21 on whichever JDK runs it. The tests run on that JDK, so a change is tested on Java 21
and on the latest by running the build under each (`JAVA_HOME`).

JDKs on the development machine are installed with SDKMAN, one directory a version under
`~/.sdkman/candidates/java/` (list it for what is there): `JAVA_HOME=~/.sdkman/candidates/java/<version> ./gradlew build`.

## A change

All work goes through a pull request: a branch off `main`, a pull request against `main`, and nothing committed to
`main` directly. A commit to a branch waits for nothing.

A pull request of code is assessed by an agent that did not write it, one given this repository and the pull request
and nothing else, and its assessment is a comment on the pull request. Code is everything but prose: sources, tests,
the build, the workflow and the scripts. A pull request of documentation alone, the Markdown files, needs no
assessment. The hub's manager merges, as a merge commit, when the assessment is clean and CI is green for the head
commit. A finding goes back to the writer, and the pull request is assessed again.

Whoever writes a change does not assess it and does not merge it.

### Before a pull request

Run these and report the results; fix what fails.

1. **Tests for the area, then `./gradlew build`, on Java 21 and on the latest Java installed.** The build compiles for
   21 whichever JDK runs it, and the tests run on that JDK: `JAVA_HOME=<jdk> ./gradlew build` for each. `build` runs
   javadoc, so a dangling `{@link}` fails here. Count the tests that ran from `build/test-results`, not the last line.
2. **A fix's test fails without the fix.** Undo the main-code change in the working tree, rerun the new test, watch it
   fail, restore. Say in the report that you did. A test that passes either way guards nothing.
3. **`scripts/check-line-length.sh main`**: lines the branch adds over 125 *characters*. Long lines already in a
   touched file are not this change's to fix.
4. **Comments in every edited class say why, never what**: the ones the edit made untrue or unnecessary are deleted,
   and none was added to describe the change (Conventions).
5. **`README.md` says what the library now does.** A change a caller can see changes the README in the same pull
   request.
6. **This file's invariants are updated only if an invariant changed**, and each still names the test that holds it.
7. **Check the hub's open issues**, which are the outstanding work (`gh issue list -R ltr8-io/ltr8-uuid`). Ask of
   *each* "does this branch settle it, or make it false?", not only the issue the work started from, and name each
   one that it does in the report, for the manager. Closing an issue is the hub's.

### The pull request

1. The issue at the hub that the work starts from (`gh issue view <n> -R ltr8-io/ltr8-uuid`): the defect or the goal,
   with the reproduction, and the durable record of *why*. It exists before the work does. No issue is opened in this
   repository; where the work has none at the hub, say so and wait for it.
2. One commit, or the cadence the manager set; the message ends `Refs ltr8-io/ltr8-uuid#N`, then the co-author line.
   Never a closing keyword (`Closes`, `Fixes`), in the commit or in the pull request: it would close the hub issue at
   the merge, and an issue that names ports closes when its fix is released in every port it names.
3. `git push -u origin <branch>`, then `gh pr create --base main`.
4. CI, matched to the head commit: `gh pr checks --watch` can return at once with the *previous* commit's finished
   run.

   ```
   SHA=$(git rev-parse HEAD)
   gh run list --commit "$SHA" --json databaseId,status,conclusion
   gh run watch <id> --exit-status        # never piped: a pipe reports the last command's status
   ```

   Report the pull request's link and the conclusion for that SHA. Then stop: the assessment and the merge are not
   the writer's.

## Releasing

A release waits for the owner's word for that version, and it is the one thing here that does. It goes to Maven
Central as one signed archive, and once published it is permanent. A minor or major version is the project's: every
port releases it together, each by its own steps, under the rules of the hub's `docs/releasing.md`, and a port with
nothing to change still releases the number. A patch is this port's own: it is released here alone, by the same steps,
and moves no other port's number. Only Gradle's own plugins take part; the upload is `curl`.

1. A pull request sets `version` in `build.gradle.kts` to the release, gives the changelog's `## Unreleased` section
   the version and the day, `## <version> - <YYYY-MM-DD>`, and has the README's Requirements name the coordinates
   released in place of "Nothing is released yet" and the snapshot. Once CI is green for its merge commit on `main`,
   matched by SHA, that commit is tagged `v<version>`. Where Maven Central publishes on another day, a pull request
   corrects the day.
2. `./gradlew centralBundle`, on that tag, makes `build/central/ltr8-uuid-<version>-central-bundle.zip`: the jars, the
   POM and the module metadata, each with its signature and checksums. It refuses a snapshot. The signer is the `gpg`
   on the path, with its default key or the one `signing.gnupg.keyName` names in `~/.gradle/gradle.properties`. A
   machine with no keyring passes the private key, ascii-armoured, in `ORG_GRADLE_PROJECT_signingKey` and its
   passphrase in `ORG_GRADLE_PROJECT_signingPassword`.
3. `scripts/upload-central-bundle.sh <the zip>` uploads it, with a Central Portal user token in
   `CENTRAL_TOKEN_USERNAME` and `CENTRAL_TOKEN_PASSWORD`. Maven Central validates the bundle and holds it.
4. The owner publishes the held deployment in the Central Portal. Nothing else publishes it.
5. A pull request sets `version` to the next snapshot, and the README's line of `publishToMavenLocal` names it.

## Conventions

- Java 21, and no runtime dependency outside the ltr8 libraries; JUnit (Jupiter) for tests only.
- **A comment says why, never what.** The code says what it does and a test's name says what must hold. A comment
  earns its place with the invariant a reader would break or the reason the obvious alternative is wrong. Present
  tense, current contract: no dates, no "used to", no "no longer". An edit deletes the comments it makes untrue.
- Public API (the exported package) is the one place a comment says what: what a caller may pass and what comes back.
  Javadoc and the README describe RFC 9562 in words that read without the RFC.
- A behaviour is pinned by a test that asserts results exactly, and a fix's test is shown to fail without the fix.
- Lines are at most 125 characters, comments and code.
- No literal control, BOM, NEL, LS or PS character and no lone surrogate in source or tests: `\uXXXX` escapes.
- Every jar carries `LICENSE` and `NOTICE` in its `META-INF`. `LICENSE` is the one every ltr8 repository carries.

## Invariants

Each is easy to break silently; the test that holds it is named. The hub's suite holds every answer the ports share
(`HubVectorsTest`); these are the ones a change here could break without a case of it failing first.

- The value is `java.util.UUID`, and the library defines no type of its own to hold one. `UUID` is immutable, is
  equal by its 128 bits and holds any 128 bits, so a type of the library's carried no invariant `UUID` lacks, and
  cost a conversion at every boundary with code that uses `UUID`. So what `UUID` answers correctly is left to it,
  with no member here: the text as a `String` (`toString`) and the halves. `JdkAnswersTest` pins each of those
  answers, and the ones the README warns against (`version` answering the raw four bits in every variant,
  `timestamp`, `variant`, `fromString`), so a JDK that changed them fails here.
- `Uuids.version` is present only in the variant `IETF`, where it is the field as it is, 0 to 15, even where the
  RFC gives the value no meaning; `UUID.version()` answers the four bits whatever the variant, and in another family
  they are no version (`VersionTest`, every variant digit with every version digit). `NIL` and `MAX` are of other
  variants and have none (`VersionTest` `nilHasNoVersion` and `maxHasNoVersion`).
- `variant` answers `NCS_COMPATIBLE` for a first digit of the fourth group from `0` to `7`, whose bits are `0xxx`.
  RFC 9562's Table 1 prints that variant's range as `1-7` and says in the same row that it includes the Nil UUID,
  whose digit is `0`; the range read as printed leaves `0`, and `NIL`, in no variant (`FieldTest`, the digit `0` of
  `theVariantIsReadFromTheFirstDigitOfTheFourthGroup` and of `theVariantIgnoresEveryOtherBit`, and
  `nilIsOfTheNcsCompatibleVariant`).
- The public types and their public members are exactly those `PublicSurfaceTest` lists; `Uuids` has static members
  alone and a private constructor, and the format, its builder and the exceptions have no public or protected
  constructor. No public method of `Uuids` reads or writes the text or takes a `UuidValue`, and there is no parser,
  refusal that answers a value, or reader type
  (`PublicSurfaceTest.uuidsNeitherReadsNorWritesTheTextAndNoParserIsLeft`). The module `io.ltr8.uuid` exports the
  one package of that name and requires `java.base` and `io.ltr8.unicode.units` alone, neither transitively
  (`PublicSurfaceTest.theModuleExportsTheOnePackageAndRequiresTheBaseAndUnicodeUnitsAlone`).
- A read takes ASCII hexadecimal digits alone, `0` to `9`, `a` to `f` and `A` to `F`, and never calls
  `Character.digit`, which takes the digits of every script (`ParseTest`, the U+FF11, U+0661 and U+FF41 cases). The
  character next to each range is refused: `:`, `@`, U+0060, `g` and `G` (`ParseTest`, the cases not hexadecimal).
- A read judges each character, left to right, before the length, and reports the first out of place. `LENGTH`
  only when every character up to the form's last is as required, at the end of a text that is short and at the
  form's length, 36, 32 or 38, of one that is long. So `1-2-3-4-5` is `DIGIT` at index 1, and text that starts with a
  brace or with `urn:uuid:` is `DIGIT` at index 0 under `HYPHENATED` (`ParseTest`, the cases of forms other software
  writes and of the length); under `BRACED` a text with its closing brace missing is `LENGTH` at 37
  (`FormTest.eachFormRefusesTheTextOfEachOther`).
  Every character before the index is ASCII, so the reason and index agree with a port whose strings count code
  points or octets. Judging the length first would make 35 ASCII characters and one outside the Basic Multilingual
  Plane, 37 chars and 36 code points, `LENGTH` here and `DIGIT` in such a port
  (`ParseTest.thirtyFiveCharactersThenOneOutsideTheBasicMultilingualPlaneAreRefusedForTheDigit`, and the
  surrogate-pair cases). Over octets the index counts octets, and the length is refused at the 37th octet
  (`ByteInputTest.theLengthIsRefusedAtTheEndOfAShortTextOrThe37thOctetOfALongOne`).
- An index is into the caller's own buffer: a range `[from, to)` is read in place and a refusal names its index from
  the start of the sequence or array given, not of the range (`CharSequenceInputTest`
  `aRangeIsReadAsTheTextItHoldsAndARefusalIndexesTheBuffer`, `HubVectorsTest`, which reads every case inside a larger
  buffer).
- A hyphen or a brace where a digit belongs is `DIGIT`, and anything but the form's own character in a place that
  holds no digit is `SEPARATOR`: anything but a hyphen at index 8, 13, 18 or 23 of `HYPHENATED`, a digit there and
  U+2010 HYPHEN included, and anything but `{` at 0, a hyphen at 9, 14, 19 or 24, or `}` at 37 of `BRACED`. Every
  place of `COMPACT` holds a digit, so it never refuses for `SEPARATOR`. So a group short or long is refused at the
  hyphen or digit found where the other belongs (`ParseTest`, the cases of a hyphen missing or elsewhere and of a group
  short or long; `FormTest.eachFormRefusesTheTextOfEachOther`), and a text of one form is refused by a format of
  another (the suite's `uuid-compact` and `uuid-braced` cases).
- Every read takes its format's exact form on a fast path, and anything else falls to the scan of one character at a
  time, which alone names a refusal. The two must agree on every input under every form: the same value, or the same
  reason and index (`ExactFormOracleTest`, every single-character change of valid texts of each form, wrong lengths,
  texts of each form under each other, ranges and every kind of input). The hyphenated text is read in the one read as
  it is where it is the only form, and the other two by a method of their own, so that the read stays small enough for
  the compiler to inline into each entry point. `UUID.fromString` is never the fast path: off its own fast path it is
  lenient.
- A character of a text is read by `UuidFormat.charAt`, never by the sequence's own method, which is an interface call in
  a program that passes sequences of several types, and several times as slow for a `String` (`CharacterReadTest`, over
  the sources).
- A read copies none of the text unless it throws a refusal (`CharSequenceInputTest.aUuidIsReadWithoutACopy` and
  the tests beside it). In the interpreter a read allocates what it returns and nothing else on success, and nothing
  where it refuses without throwing, but for the view of the octets where a caller's own refusal is handed octets:
  each is held exactly, against the same objects built by the test, and a thrown refusal to the README's figure as a
  ceiling, since a figure guards against a regression and a JDK that allocates less has made none
  (`UuidParseAllocationTest`, run by `parseAllocation`; the README's table and the test change together). Each other
  form allocates what `HYPHENATED` does for the same read, write and refusal
  (`UuidParseAllocationTest.eachOtherFormAsTheHyphenated`). The
  figures are of one object layout, which `parseAllocation` sets, since JDK 27's default is compact object headers and
  24 takes the flag only as experimental; and a thrown refusal's of a stack made up to a fixed depth
  (`AllocationProbe.CALLER_DEPTH`), since its stack trace grows with the caller's and the runner's differs. A
  refusal's message is built by concatenation, not `String.format`, whose `Formatter` allocates otherwise on each
  JDK.
- The reason and index of a refusal are the contract across ports; the message is not. **A refusal holds nothing of
  the text, and is safe to log**, as every port's does: no message, accessor or cause holds a character of the text
  or a value made from it, the UUID a constraint refused among them, and it has no cause and no suppressed exception
  (`RefusalHoldsNothingOfTheTextTest`, `RefusalMessageTest`). A length refused is counted in code points, of octets
  each maximal subpart of a sequence that is no UTF-8 one, as ltr8-unicode-units counts them; the JDK's UTF-8 decoder
  is not alike, since it writes one U+FFFD for the three octets of an encoded surrogate, `ED A0 80`
  (`RefusalMessageTest.theLengthCountsTheCharactersInCodePoints`).
- **A refusal of a format answers the exception to throw, and never a value**, and the format throws what it answers,
  the same instance; every method of `ReadRefusal` and `WriteRefusal` is required, and is handed the text of what was
  read or written, then the format that refused, then why, and no value (`FormatSurfaceTest`,
  `CallerFunctionsTest.aRefusalsAnswerIsWhatTheReadThrows`, `FormatTest`
  `theWriteRefusalIsHandedWhatWasWrittenAsTextThenTheFormatAndItsAnswerIsThrown`). A read's refusal is handed the very
  sequence the read was given (`FormatTest.aReadsRefusalIsHandedTheVerySequenceTheReadWasGiven`); a refused write of
  a value hands the library's spelling of it, its lower-case text in the format's form, made only then
  (`FormatTest.theSpellingOfARefusedUuidIsItsLowerCaseText`, `FormTest`
  `theSpellingHandedIsTheFormsTextCharacterByCharacter`, `UuidParseAllocationTest`). The spelling of each form is a
  subclass holding the two halves alone, so that every form's costs what the hyphenated one does.
- **A caller's constraint refusal is handed the variant and the version found**, after the constraint and whichever
  option refused: a `UuidVariant`, and a `long` of the four version bits as written, 0 to 15, handed whatever the
  variant and a version only in `IETF`. Both are read from the halves in hand, so a refused read or write allocates
  nothing more for them. The library's own `UuidConstraintException` is not handed them, and is as it was: its
  class, its constraint and its message, and no cause (`RefusalHandedWhatWasFoundTest`, against arithmetic on the
  UUID for every form, every variant and every value of the four bits, a version listed of another variant among
  them; `HubVectorsTest`, over the suite, for every write of a value).
- A value function may not answer null: every read through it, `readValue` and `tryReadValue` alike, throws a
  `NullPointerException` whose message is `the value function answered null`, so an empty `tryReadValue` always
  means a refusal (`CallerFunctionsTest`
  `aValueFunctionReturningNullIsANullPointerExceptionToEveryReadAndNeverARefusal`).
- A value a format reads is one that format writes, and `isWritable` is true exactly where a write succeeds
  (`FormatTest.everyValueAReadAnswersIsOneTheSameFormatWrites`, `HubVectorsTest`). An accessor answers the option as
  given, and empty where it was not set
  (`ConfigurableFormatTest.theAccessorsAnswerTheOptionsAsGivenEmptyWhereUnsetAndUnmodifiable`); `form()`, whose option
  has a default, answers the form in force, `HYPHENATED` where none was given, and a null form is refused by the
  builder (`FormTest.theAccessorAnswersTheFormInForceAndEachConstantIsOfItsForm`,
  `aNullFormIsRefusedAtTheBuilderNamingItAndTheBuilderKeepsItsForm`). The format of no option answers every text as
  the format of `HYPHENATED` does (`FormTest.theFormatOfNoOptionIsTheHyphenatedOne`), and a value's own text,
  `UUID.toString()`, is the JDK's whatever form it was read from
  (`FormTest.eachFormReadsToTheSameValueWhoseOwnTextIsTheJdksAndWritesItsOwnForm`). Each host type has
  one read and one write in each plain shape a tie finds by signature
  (`FormatSurfaceTest.eachHostTypeHasOneReadAndOneWriteInEachPlainShape`).
- A configured format judges the variant before the version, and `versions` refuses every UUID of a variant other
  than `IETF`, which alone has a version (`ConfigurableFormatTest.theVariantIsJudgedBeforeTheVersion` and
  `versionsIsWhatRefusesEveryOtherVariantWhetherOrNotVariantsIsSet`). `validate` reports every violation in its
  order, a conflict only between two lists that each hold something, since an empty one is reported as `EMPTY`; and
  `build()` refuses exactly where it reports, with the first (`OptionRefusalTest`).
- The read refusal receives what the exception carries, and the text, which no exception holds; the options are
  judged before the value function is called, so a refused UUID is never built (`CallerFunctionsTest`
  `eachFunctionReceivesWhatTheExceptionCarries`, `theValueFunctionIsNotCalledWhereAConstraintRefuses`, over text and
  over octets).
- **`tryReadValue` makes its value with the caller's value function and never calls the refusal**, which might throw;
  `isValid` and `isWritable` call neither (`CallerFunctionsTest`
  `tryReadValueMakesItsValueWithTheFunctionAndNeverCallsTheRefusal` and
  `theFormsThatStateAVerdictConsultNoCallersFunction`, `UuidParseAllocationTest`).
- A format built is not changed by its builder, which may go on to build others
  (`CallerFunctionsTest.aFormatBuiltIsNotChangedByItsBuilder`).
- `OCTET_ORDER` is by the octets, unsigned, the first most significant, which is the order of the lower-case text;
  `UUID.compareTo`, the natural order, compares the halves signed and cannot be changed, and the tests hold a pair
  the two order differently (`OrderingTest`).
- Version 1 holds its time's lowest 32 bits first, then the middle 16, then the highest 12 after the version, as
  RFC 9562's test vector A.1 and its field names say. The RFC's prose calls version 1's last 12 bits the *least*
  significant, which contradicts the vector; reading it that way fails
  `TimestampTest.versionOneHoldsTheLowestBitsFirstThenTheMiddleThenTheHighest` and `TestVectorTest`.
- The time is present only for versions 1, 6 and 7 of the variant `IETF` (`TimestampTest`
  `everyOtherVersionCarriesNoTime` and `noOtherVariantCarriesTheTime`).
- The time is read as UTC, from the epoch of its layout: versions 1 and 6 count 100-nanosecond intervals from
  1582-10-15T00:00:00Z, and version 7 counts milliseconds from 1970-01-01T00:00:00Z
  (`TimestampTest.theGregorianStartIsTheMillisecondTheTimeCountsFrom` and
  `eachLayoutAtTheEdgesOfItsRangeAndAroundEachEpoch`, and
  `TestVectorTest.theTimeBasedVectorsOfAppendixACarryTheTimeTheRfcStates`). Version 7 is read to the millisecond: a
  finer fraction its maker may have put in the bits after the version is not read
  (`TimestampTest.theBitsAfterTheVersionSevenTimeAreNotRead`).
- `unixMillis` of versions 1 and 6 is the millisecond the time falls in, rounded toward the past, so a time before
  1970 is never rounded up to the millisecond after it, and it is the `Instant`'s `toEpochMilli()`
  (`TimestampTest.anInstantsMillisecondsAreFlooredBeforeTheUnixEpoch` and
  `theInstantsMillisecondsAreTheUnixMilliseconds`).
- `toBytes(UUID)` returns a new array each call and `ofBytes` keeps nothing of the array it is given
  (`ConversionTest`). A writer into a `byte[]` refuses an array too short from the offset before it writes anything
  (`WriteTextTest.aBufferTooShortFromTheOffsetIsRefusedBeforeAnythingIsWritten`,
  `ConversionTest.anArrayTooShortFromTheOffsetIsRefusedAndNothingIsWritten`).
- Every case of the hub's suite runs through `UuidFormat`'s reads and writes (`HubVectorsTest`): a `value`, the value
  read and the value a text refused for an option reads again with none, each through every write and check of the
  format of the case's form and options, with the library's refusal and a caller's, and the plain writes,
  `UUID.toString` and those of the constant of the case's form, `UuidFormat.STANDARD`, `COMPACT` or `BRACED`, of a case
  of no options alone; an accepted case's `written` read back as the value read, by the format of its options and by the
  constant of its form where it has none; each text through every read, a read of the text held to the text as given;
  and the options and the form each format built answers, and the form each caller's refusal is handed. Every question a
  case's shape asks is told to its judgement by name, and a question left out is the reader's fault (`HubRunnerTest`).
  Its write appends the text its read gives back as the same value, and refuses what that read would refuse, appending
  nothing then (`FormatTest`). `isValid` and each `tryRead` call neither refusal (`FormatTest`
  `theQuietFormsCallNeitherRefusalAndMakeNoException`). Its surface is the one its rule makes (`FormatSurfaceTest`), and
  a caller outside the package binds a field's type to exact method handles on it by signature (`tie.TsonTieTest`).
- Java 21: no language feature or API newer than 21. The build compiles with `--release 21`, which enforces it.
