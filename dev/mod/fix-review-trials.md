# Fix-review trials

One row per `/fix-review` or `/fix-review-design` batch, to judge whether the design step pays for its tokens. Effective tokens weight cache reads 0.1x, cache writes 2x and output 5x.

| date | mode | review files | fixed | rejected or dropped | design-review findings | code-review findings | ./check runs | Finish attempts | effective tokens | effective tokens per fix |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 2026-12-13 | design | reviews/Efficiency.md | 27 | 3 | 18–21 | 13–15 | ~4 | 2 | ~35.5M | ~1.3M |

The 2026-12-13 row predates the skills' logging and is counted afterward from its run folder (`tmp/review-batch-20261213-1713/`: design and code reviews, `token-log.md`, `report.md`); ranges and `~` mark counts the files do not settle exactly. Its design reviews found a pre-existing Forge item loss; two GameTest failures got past the design and code reviews, and fixing one exposed a same-tick bug the design review had missed.
