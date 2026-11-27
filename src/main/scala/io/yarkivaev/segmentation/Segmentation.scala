package io.yarkivaev.segmentation

import io.yarkivaev.segmentation.Timeline.{Boundary, Event, Interval, Output}

final case class ReadingOverride(name: String, properties: Map[String, String])

/** Applies the live interval policy to ordered samples.
  * Class changes close at the next phase's first sample. A gap over twice
  * the machine's window splits equal phases without inventing downtime.
  */
final class Segmentation(overrideReading: Reading => Option[ReadingOverride] = _ => None):
  private val unclassified = "unclassified"

  def seed(initial: Option[SegmentCursor]): Option[Interval[Reading]] =
    initial.map: cursor =>
      Interval(cursor.name, Reading(cursor.start, Params(Map.empty)), Reading(cursor.end, Params(Map.empty)))

  def step(definitions: List[SegmentDef], windowSeconds: Int, open: Option[Interval[Reading]], reading: Reading)
      : Segmentation.Result =
    val classify = Timeline.classifier(definitions)
    val name = overrideReading(reading).map(_.name).orElse(classify(reading.params))
      .orElse(open.map(_.name)).getOrElse(unclassified)
    val continuous = open.exists(interval => !(reading.timestamp.minus(interval.end.timestamp) > windowSeconds.toDouble * 2.0))
    val result = Timeline.step(Boundary.Live, open, Event.Sample(reading, name, continuous))
    Segmentation.Result(result.open, result.outputs.flatMap(toEmission))

  private def toEmission(output: Output[Reading]): Option[Emission[Segment]] =
    def segment(interval: Interval[Reading], closed: Boolean): Segment =
      val start = interval.start.timestamp
      val end = interval.end.timestamp
      val duration = if closed then end.minus(start) else 0.0
      val properties = overrideReading(interval.end).fold(Map.empty[String, String])(_.properties)
      Segment(interval.name, start, end, duration, properties)

    output match
      case Output.Pending(interval) if interval.name != unclassified =>
        Some(Emission.Started(segment(interval, closed = false)))
      case Output.Closed(interval) if interval.name != unclassified =>
        Some(Emission.Emitted(segment(interval, closed = true)))
      case _ => None

object Segmentation:
  final case class Result(state: Option[Interval[Reading]], outputs: Vector[Emission[Segment]])

  def pending(name: String, start: Timestamp, end: Timestamp): TaggedSegment =
    TaggedSegment(Segment(name, start, end, 0.0), Nil, Nil, Map.empty)

  def extendPending(now: Timestamp, rows: List[TaggedSegment]): Option[TaggedSegment] =
    rows.filter(_.segment.duration == 0).maxByOption(_.segment.start) match
      case Some(open) =>
        Option.when(now.isAfter(open.segment.end))(open.copy(segment = open.segment.copy(end = now)))
      case None =>
        rows.maxByOption(_.segment.end).filter(last => now.isAfter(last.segment.end))
          .map(last => pending(last.segment.name, last.segment.end, now))
