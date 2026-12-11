# jcstress-lab — optional JCStress examples for Chapter 17

**Not compiled and not executed for this edition.** Maven and JCStress were not installed in the
authoring environment, and no JCStress measurements are claimed. These files are deliberately outside
the `source/*.java` set: `scripts/run-tests.sh`, `scripts/compile-chapter.sh` and the CI workflow do not
compile them, because they need the JCStress harness on the class path.

| File | Status |
|---|---|
| `SplitUpdate.java` | The book's listing (Chapter 17, "SplitUpdate.java — requires the JCStress harness; not executed for this edition"), verbatim. |
| `AtomicUpdate.java` | Written for this edition from the chapter's description: the same test with `incrementAndGet`. Author review required. |

## Outcomes and what they mean

Both actors add one to a counter that starts at 0; the arbiter reads the result.

- `SplitUpdate` (`counter.set(counter.get() + 1)`): `1` is a legal outcome of this code under the Java
  memory model, but it is forbidden by the counter's contract, so the test marks it `FORBIDDEN`. `2` is
  acceptable. A run that observes only `2` does not establish that the split update is correct.
- `AtomicUpdate` (`incrementAndGet`): only `2` should ever be observed.

## Setting it up (unverified)

1. Install a JDK (21 or later) and Apache Maven.
2. Generate a standalone JCStress project with the official archetype, following the instructions in
   the JCStress repository (<https://github.com/openjdk/jcstress>). At the time of writing the command
   has this form; check the repository for the current archetype version:

   ```text
   mvn archetype:generate -DinteractiveMode=false \
     -DarchetypeGroupId=org.openjdk.jcstress \
     -DarchetypeArtifactId=jcstress-java-test-archetype \
     -DgroupId=loomlab -DartifactId=loomlab-jcstress -Dversion=1.0
   ```

3. Copy both classes into the generated project's `src/main/java/loomlab/` (delete the archetype's
   sample test if you like).
4. Build and run only these tests:

   ```text
   cd loomlab-jcstress
   mvn clean verify
   java -jar target/jcstress.jar -t loomlab
   ```

5. Read the report: for `SplitUpdate`, any count for outcome `1` is the lost update the chapter
   describes; for `AtomicUpdate`, every result should be `2`.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
