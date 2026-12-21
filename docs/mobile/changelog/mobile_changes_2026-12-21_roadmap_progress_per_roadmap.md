# Roadmap progress counts only the current roadmap (2026-12-21)

## No API change

Endpoints, fields and types are unchanged; the app needs no code change.

## Behaviour change

Roadmap progress (`GET /onboarding/roadmap/progress` and the roadmap items of Today Plan) now counts vocabulary, IPA phonemes and speaking scenarios only from the moment the current roadmap was generated. Reading, listening and grammar exercises still count from any time (the next roadmap does not repeat them).

Effect: a roadmap generated after the final test (or a placement retake) starts at 0%, even when it repeats words, phonemes or scenarios of the previous roadmap. Before, the first stage of such a roadmap could show ~96% before the student did anything.

- A word counts once it is answered right since the roadmap was made: a flashcard or review-session rating of FAIR or better, or a right answer in a mini-game round of that word.
- `doneCount`, `progressPercent`, `isCompleted`, `percentCompleted` and `remainingContentItemIds` follow the new rule.
- A word, phoneme or scenario practised in the previous roadmap appears again in `remainingContentItemIds` until it is practised in the new one.
- Progress still only grows within a roadmap; a module once completed stays completed.

## Data

Migration V179 removes the inherited progress rows of current, unfinished roadmaps that follow an earlier one; they are rebuilt on the next progress update. Students who see a lower percentage on such a roadmap are expected.
