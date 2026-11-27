package io.yarkivaev.segmentation

/**
 * One piece of an operator split. `tag` may be empty when the
 * operator does not know the reason. `open` marks the live tail.
 *
 * {{{
 * SplitEntry(Timestamp(100.0), Timestamp(160.0), "maintenance")
 * }}}
 */
final case class SplitEntry(start: Timestamp, end: Timestamp, tag: String, open: Boolean = false):
  def tagged: TaggedSegment = SplitPieces.row(start, this)
