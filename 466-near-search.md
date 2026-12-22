Crew role: worker · Dispatched by: engineering-manager · Item: #343, T151, pull request #466, comment of a review bot

# Goal and why

A scroll places only its children near the viewport. To find them it had two sorted arrays over the document order. A bot showed that it still looked at every child when the first and the last child of the document are near and the ones between them are far, and that it did so twice per scroll step. Make the search skip far children in any order, and run it once per placement pass.

# What was done

- `ScrollIndex.childrenBetween(start, end)` returns the positions of the children that end after `start` and start before `end`, in dp, in document order. It is an interval tree in arrays: the children ordered by their start, and the latest end of each range at the middle of that range.
- `NearBand` asks it once and keeps the positions. `forEachChild` still checks each one with the same `roundToPx` numbers the child is placed with, so rounding decides at the edges as before.
- `childCount` is gone, because the index and the boxes come from the same children.
- The reconciler builds the index off the main thread for a new or changed scroll.

# Rules that must hold

- The same children are placed, at the same places and in the same order, as when every child is checked.
- No child is missed because of rounding between dp and px at any density. The stretch is one px wider on each side.
- A scroll step stays cheap for 10,000 children. A document allows positions up to 100,000 dp.
- An update that changes one row runs no placement and no search.
- The rules of the project on comments: code explains itself, API documentation is short, and only logic that cannot be made simpler gets a comment.
