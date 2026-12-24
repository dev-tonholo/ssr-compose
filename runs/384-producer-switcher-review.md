# Review of 384-producer-switcher

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/384/producer-switcher:refs/remotes/origin/feat/384/producer-switcher crew/report-384-producer-switcher:refs/remotes/origin/crew/report-384-producer-switcher`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `384-producer-switcher.md`
   - work branch: `feat/384/producer-switcher`
   - head: 29f59e94eb397119357b657b75ef57193d9ab6e1
   - base: dd0199e9, a commit of the same branch (the reading of remote clicks, reviewed already; review only the two commits after it)
   - review name: `384-producer-switcher-review`, so your report branch is `crew/report-384-producer-switcher-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. The checks of `core` (`SwitcherChecks.kt`) must hold for every screen a server can write, or the screen stops with an exception. Try fractional sizes and densities (2.625, 2.975), nodes offset to the left or above the switcher, a variant of size zero, a variant with a scroll that is larger than the switcher, and a switcher inside a scroll and inside a slot of an app component.
2. `switcherIds` walks the whole tree once for each read of a screen. A screen of 1,000 rows is read about once a second and up to 60 times a second. Measure the time it adds for 1,000 rows with no switcher (a throwaway test with several thousand reads, base against head) and report the numbers.
3. `switchTo` on a node that also has `clickable`, `toggleable` or a second `switchTo`. The later change `refuse a node with more than one click modifier` (branch `feat/387/read-remote-clicks`, commit c223a77a) refuses more than one click modifier on one node. Say what happens to `switchTo` together with `clickable` once both are joined, and which rule should win. The brief asks that the local click wins.
4. State in a hidden variant stays when the selected one changes, when `variants` grows and when it shrinks. The worker gives each `variants` value a new token and clamps the selected variant.
5. A nested switcher, the same switcher in a list with `key`, and two switchers that change places: each click must name the right one.
6. `LocalSwitcher` and `LocalSwitcherScope` are public. Look at the names, the KDoc, what a developer can do wrong and what the error says.
7. A screen without a switcher sends the same document as before, byte for byte.
