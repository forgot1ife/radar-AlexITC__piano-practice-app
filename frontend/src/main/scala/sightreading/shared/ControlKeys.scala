package sightreading.shared

/**
 * The three lowest white keys of an 88-key piano (A0, B0, C1), pressed together, restart the loop. They are
 * rarely played, so they double as a remote control while the hands are at the piano.
 */
object ControlKeys {

  val Restart: Set[Int] = Set(21, 23, 24)

  /** The gesture is complete once all three are held. */
  def isRestart(held: Set[Int]): Boolean = Restart.subsetOf(held)

  /** The keys act as controls only when the song does not use them. */
  def available(song: Song): Boolean = !song.tracks.exists(_.notes.exists(n => Restart(n.pitch)))
}
