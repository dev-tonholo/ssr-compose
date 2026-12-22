UNFINISHED

# Validation: #346 slice 3, measure on arrival

First results, on `6d4a512`:

- Question 1 is reproduced: with a host that stopped measuring, a card that grows from 40 to 60 in its first effect is reported with 40 and taken as shown. A fix is being tried.
- Question 2 is wider than slots: a changed component that uses `BoxWithConstraints`, a vector painter, an infinite transition, a scroll or a lazy list does not take the arrival path either.
