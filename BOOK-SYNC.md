# Book-to-code synchronization

Reference: Mastering Java Concurrency by Building Your Own Web Server, revised 446-page digital editorial draft, Mohamed Ali Bannour, 2026.

Reference PDF SHA-256: `4b9fd142b9bd85d2a8303c48cda5b074c5c57be9f3c7b8cdd3ecfeb2e4c31d2d`.

The PDF is not published here. The original source package is required to establish exact listing correspondence; PDF excerpts alone are not sufficient.

## Release gate

- [ ] Import the authoritative source archive, preserving the original files and provenance.
- [ ] Reconcile the source/ and src/main naming discrepancy in the manuscript with the actual archive layout.
- [ ] Import all chapter01 through chapter26 steps and verification records (115 programs, 162 transcripts as reported).
- [ ] Import scripts/run-tests.sh and scripts/record-chapter01.sh through scripts/record-chapter26.sh.
- [ ] Import version-specific Java 21 and 25 examples, test suites, and benchmark sources.
- [ ] Compare generated book listings with the actual source and recorded line ranges/checksums.
- [ ] Execute Java 21 and 25 CI and review logs; reconcile test and observation totals with Appendix D.
- [ ] Review reconstructed classes and intentionally incomplete examples.
- [ ] Confirm licensing and author approval before tagging the book companion release.

## CI configuration

The workflow uses Linux and Temurin JDK 21 and 25. Its source layout is based on the manuscript's `source/*.java` and script commands. Confirm the paths and script dependencies against the authoritative archive after import. A failing missing-source gate is intentional until the archive arrives.

The book's reported test totals are not independently reproduced by this repository update. No license change is made.
