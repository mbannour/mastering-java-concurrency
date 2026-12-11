# Book-to-code synchronization

Reference: *Mastering Java Concurrency by Building Your Own Web Server*, revised 446-page digital editorial draft,
Mohamed Ali Bannour, 2026.

Reference PDF SHA-256: `4b9fd142b9bd85d2a8303c48cda5b074c5c57be9f3c7b8cdd3ecfeb2e4c31d2d`.

The PDF is not published here.

## How this companion was produced

The original source archive was not available, so the repository was rebuilt from the book:

- Every complete class the book prints is reproduced verbatim. That includes Appendix G's LoomServer, Router,
  ResourceRoutes and ServerTest, which were compared token for token.
- Every excerpt-only class carries its printed listings at the stated line numbers and has the stated line count.
  The rest was reconstructed from the chapter text.
- Every chapter has its `steps/` programs (115, Appendix D's count), a recording script, transcripts and a
  `VERIFICATION.md`.
- The regression suite reproduces Appendix D's 86 PASS groups, with the same text, on Java 21 and Java 25.

[docs/SOURCE_CHANGES.md](docs/SOURCE_CHANGES.md) gives the provenance of every source file and the known
differences from the book.

## Release gate

- [x] `source/` tree compiling with `-Xlint:all -Werror` on JDK 21 and 25 (`--release 21` and `--release 25`).
- [x] `chapter01`–`chapter26` steps and verification records; `scripts/record-chapter01.sh`–`26.sh`.
- [x] `scripts/run-tests.sh`: 86 PASS groups on Java 21 and 25.
- [x] Version-specific Java 21 and 25 examples (`source/preview/`), and the JCStress sources (`source/jcstress-lab/`).
- [x] Printed listings compared with the source at their stated line ranges.
- [x] Java 21 and 25 CI.
- [ ] Author review of every file marked "Author review required" (see docs/SOURCE_CHANGES.md).
- [ ] Author decisions on the known differences between the book and the code (docs/SOURCE_CHANGES.md, chapter
      READMEs). Appendix D's transcript and observation totals (162 / 337) differ from this repository's (223 / 424).
- [ ] Confirm licensing and author approval before tagging the book companion release.

No JMH benchmark or JCStress run is included or claimed, as in the book. No license change is made.
