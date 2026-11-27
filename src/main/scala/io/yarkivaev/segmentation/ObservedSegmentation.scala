package io.yarkivaev.segmentation

import io.yarkivaev.segmentation.Timeline.{Boundary, Event, Interval, Output}

final case class HistoryRange(from: Long, until: Long)
final case class HistorySeed(time: Long, values: Map[String, Double], segment: Option[HistorySegment] = None)
final case class HistorySegment(name: String, start: Long, end: Long)
final case class HistoryState(position: Long, parameters: Map[String, (Long, Double)], segment: Option[HistorySegment])

/** Rule-based classification of ordered historical samples. */
final class ObservedSegmentation(definitions: List[SegmentDef], windowSeconds: Int, continuity: Vector[HistoryRange]):
  import ObservedSegmentation.*

  private val classify = Timeline.classifier(definitions)
  private val gap = windowSeconds.toLong * 2000

  def initial(seed: Option[HistorySeed]): State =
    val carried = seed.flatMap: value =>
      val stored = value.segment.filter(_.start <= value.time)
      val evaluated = classify(Params(value.values)) match
        case Some(name) => Some(stored.filter(_.name == name).getOrElse(HistorySegment(name, value.time, value.time)))
        case None => stored
      evaluated.map(row => Interval(row.name, row.start, row.end))
    State(seed.map(_.time), seedParameters(seed), carried)

  def step(state: State, sample: Sample): Result =
    val continuous = state.time.exists(connected(_, sample.time, gap, continuity))
    val parameters = carry(state.parameters, sample, continuous)
    val name = classify(Params(parameters.map((key, value) => key -> value._2)))
      .orElse(if continuous then state.segment.map(_.name) else None)
    val next = State(Some(sample.time), parameters, state.segment)
    name.fold(Result(next, Vector.empty)): classified =>
      val result = Timeline.step(Boundary.Observed, state.segment, Event.Sample(sample.time, classified, continuous))
      Result(next.copy(segment = result.open), result.outputs.collect { case Output.Closed(row) => segment(row) })

  def run(samples: Vector[Sample], seed: Option[HistorySeed]): Vector[HistorySegment] =
    val (terminal, closed) = samples.foldLeft((initial(seed), Vector.empty[HistorySegment])):
      case ((state, completed), sample) =>
        val next = step(state, sample)
        (next.state, completed ++ next.outputs)
    closed ++ terminal.segment.map(segment)

  def checkpoint(samples: Vector[Sample], result: Vector[HistorySegment], seed: Option[HistorySeed]): Option[HistoryState] =
    samples.lastOption.map: last =>
      val (_, parameters) = samples.foldLeft((seed.map(_.time), seedParameters(seed))):
        case ((previous, values), sample) =>
          val continuous = previous.exists(connected(_, sample.time, gap, continuity))
          (Some(sample.time), carry(values, sample, continuous))
      HistoryState(last.time, parameters, result.lastOption)

object ObservedSegmentation:
  final case class Sample(time: Long, values: Map[String, Double])
  final case class State(time: Option[Long], parameters: Map[String, (Long, Double)], segment: Option[Interval[Long]])
  final case class Result(state: State, outputs: Vector[HistorySegment])

  def segment(row: Interval[Long]): HistorySegment = HistorySegment(row.name, row.start, row.end)

  def connected(before: Long, after: Long, gap: Long, continuity: Vector[HistoryRange]): Boolean =
    before <= after && (BigInt(after) - BigInt(before) <= gap || continuity.exists(r => r.from <= before && r.until >= after))

  private def seedParameters(seed: Option[HistorySeed]): Map[String, (Long, Double)] =
    seed.fold(Map.empty[String, (Long, Double)])(value => value.values.map((key, reading) => key -> (value.time, reading)))

  private def carry(prior: Map[String, (Long, Double)], sample: Sample, continuous: Boolean): Map[String, (Long, Double)] =
    (if continuous then prior else Map.empty) ++ sample.values.map((key, value) => key -> (sample.time, value))
