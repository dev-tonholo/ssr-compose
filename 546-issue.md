When a screen with app components changes often, the app keeps showing the loading content for a long time before the first screen. With many rows it may never appear.

## What happens today

Moto G6 (Android 9) over Wi-Fi, server on another machine on the same network, `main` at 6e1eb651. Time from opening the screen to the first content:

| Screen of the sample server | First screen |
|---|---|
| Small home screen, one change per second | 1.0 to 1.8 s |
| Small home screen, ten changes per second | 4.8 to 9.8 s |
| 1,000 rows with a changing component on top, ten changes per second | not shown in 72 s |

## Cause

- The first documents of a screen are pending: the app measures the components off screen and shows the document when every size is the one the server used.
- The app composes off screen only the components the server asks a size for (`measured = false`). While nothing is on screen yet, a component whose size the server already knows is composed nowhere, so its size is dropped (`ComponentOwners.buildOffScreenComponents`).
- The check then finds a component without a size and never confirms the document, also when all sizes are right.
- So the screen appears only when a document arrives that is not pending. That needs one round trip in which nothing changes.

From reading the code only, not measured: a new component that enters a screen already shown can wait the same way while another one keeps changing.

## What a trial showed

The trial also composes off screen every component of the pending document that is not on screen. On the same phone:

- The small home screen with ten changes per second appeared after 1.4 to 1.9 s.
- The 1,000 rows appeared after 11.9 s (one run).

The trial walks all components of every pending document, so it is not the fix as it is.

## Done when

- A pending document whose sizes are all right is confirmed, also when the server asks for only some of its components, on the first screen and for a new component on a shown screen.
- A contract test with a real producer and a real app side shows it, with a component that changes, one that does not, and one with content in a slot.
- An update of a shown screen with 1,000 components does no more work than before.
- The two screens above are measured again on the Moto G6, and the results are in `measurements.md`.

## Related

- #346 made the app confirm a document by itself.
- SC-018 needs a large screen that changes fast, so the acceptance runs of #372 need this first.
