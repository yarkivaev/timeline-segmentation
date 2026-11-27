package io.yarkivaev.segmentation

import io.yarkivaev.segmentation.ObservedSegmentation.Sample
import munit.FunSuite

class PoliciesSpec extends FunSuite:
  private val rules = List(
    SegmentDef("heat", Condition.Above("power", 1.0)),
    SegmentDef("idle", Condition.Below("power", 1.0))
  )

  test("live transitions keep the next timestamp and endpoint override"):
    val classifier = Segmentation(reading =>
      Option.when(reading.params.value("override").contains(1.0))(ReadingOverride("maintenance", Map("source" -> "override"))))
    val initial = classifier.step(rules, 1, None, Reading(Timestamp(1), Params(Map("power" -> 9.0))))
    val after = classifier.step(rules, 1, initial.state,
      Reading(Timestamp(2), Params(Map("power" -> 9.0, "override" -> 1.0))))
    assertEquals(after.outputs.map(_.value), Vector(
      Segment("heat", Timestamp(1), Timestamp(2), 1.0, Map("source" -> "override")),
      Segment("maintenance", Timestamp(2), Timestamp(2), 0.0, Map("source" -> "override"))
    ))

  test("observed continuity carries sparse parameters and restores the checkpoint"):
    val start = 1700000000000001L
    val samples = Vector(Sample(start, Map("power" -> 2.0)), Sample(start + 4000, Map("temperature" -> 20.0)),
      Sample(start + 5000, Map("power" -> 0.0)))
    val classifier = ObservedSegmentation(rules, 1, Vector(HistoryRange(start, start + 4000)))
    val expected = Vector(HistorySegment("heat", start, start + 4000), HistorySegment("idle", start + 5000, start + 5000))
    assertEquals(classifier.run(samples, None), expected)
    val first = classifier.step(classifier.initial(None), samples.head)
    val second = classifier.step(first.state, samples(1))
    val finalStep = classifier.step(second.state, samples(2))
    assertEquals(finalStep.outputs, expected.take(1))
    assertEquals(classifier.checkpoint(samples, expected, None).map(_.parameters),
      Some(Map("power" -> (start + 5000, 0.0), "temperature" -> (start + 4000, 20.0))))

  test("observed gaps discard sparse parameter state without shifting the interval"):
    val samples = Vector(Sample(1000, Map("power" -> 2.0)), Sample(5000, Map("temperature" -> 20.0)))
    val classifier = ObservedSegmentation(rules, 1, Vector.empty)
    val expected = Vector(HistorySegment("heat", 1000, 1000))
    assertEquals(classifier.run(samples, None), expected)
    assertEquals(classifier.checkpoint(samples, expected, None).map(_.parameters),
      Some(Map("temperature" -> (5000L, 20.0))))
