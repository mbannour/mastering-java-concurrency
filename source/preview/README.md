# Version-specific examples (Chapters 23 and 24)

These programs use APIs that are preview or final only in one release, so they are kept out of the main
`source/` tree, which uses only APIs final in Java 21. Each compiles only on its own JDK.

| File | JDK | Chapter |
|---|---|---|
| `java21/Preview21.java` | 21, `--enable-preview` (StructuredTaskScope, JEP 453) | 23 |
| `java21/Context21.java` | 21, `--enable-preview` (ScopedValue, JEP 446, and StructuredTaskScope) | 24 |
| `java25/Preview25.java` | 25, `--enable-preview` (StructuredTaskScope, JEP 505) | 23 |
| `java25/ScopedStable25.java` | 25, no flag (ScopedValue final, JEP 506) | 24 |

From the repository root:

```text
javac --enable-preview --release 21 -d out21 source/preview/java21/Preview21.java source/preview/java21/Context21.java
java --enable-preview -cp out21 Preview21
java --enable-preview -cp out21 Context21

javac --enable-preview --release 25 -d out25 source/preview/java25/Preview25.java
java --enable-preview -cp out25 Preview25
javac --release 25 -d out25 source/preview/java25/ScopedStable25.java
java -cp out25 ScopedStable25
```

The CI workflow runs exactly these commands on the matching JDK. `scripts/record-chapter23.sh` and
`scripts/record-chapter24.sh` record them too (JDK 25 through `JAVA25_HOME` when `java` is JDK 21).
