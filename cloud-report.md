UNFINISHED. The full design follows in a later push of this branch.

# Design of the message that sends only what changed (#345, T143 and T144)

Base: `main` at `0f7722c84b52efcb3db8cfb0a0e788ea550db36f`.

First result, on a desktop with a throwaway prototype: a change of one text in a 1,000-row screen is a patch of 209 bytes against 352,288 bytes for the whole screen. 16,793 random changes, encoded, decoded and applied, each gave the same document as the whole screen.
