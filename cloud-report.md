UNFINISHED

# Review of feat/49/catalog-check-and-dump, head 413ce8c9, base fb75ea90

So far:

- `./gradlew :tooling:test :tooling:detekt` on the head, exit 0.
- Font steps: old and new code gave the same exception, message, cause and files on 192 probe cases.
- No blocking finding yet. Breaks, commit builds and the full check are still to run.
