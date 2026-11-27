# Timeline Segmentation

Pure Scala 3 functions for constructing labeled intervals from ordered samples.
Callers supply coordinates, rules and continuity information. The library
returns updated state and ordered changes to the timeline.

- `Timeline.step` applies a boundary policy to classified events.
- `Segmentation.step` classifies live samples and returns segment changes.
- `ObservedSegmentation` classifies batches of historical samples and
  preserves the state needed to continue at a later input position.
- `Tagging`, `CyclePhases` and `SplitPieces` apply labeling and operator rules.

## Build and release

Run `sbt test package makePom` with JDK 21. CI runs the same checks on pull
requests and `main`. Update `version` in `build.sbt` to release a version. A
successful build on `main` publishes the exact JAR, POM and SHA-256 digest to
[GitHub Releases](https://github.com/yarkivaev/timeline-segmentation/releases).
