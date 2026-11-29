package sightreading.shared

class PracticeSuite extends munit.FunSuite {

  private def note(pitch: Int, start: Int) = SongNote(pitch, start, start + 100, 0)
  private val chords = Vector(Chord(0, Set(60)), Chord(480, Set(62, 65)))
  private def fresh = Practice.start(chords, 480, 0)

  test("chords group notes that start together and keep order") {
    val cs = Practice.chords(Seq(note(64, 480), note(60, 0), note(48, 0), note(65, 485), note(67, 960)), 480)
    assertEquals(
      cs,
      Vector(
        Chord(0, Set(60, 48), Map(60 -> 0, 48 -> 0)),
        Chord(480, Set(64, 65), Map(64 -> 0, 65 -> 0)),
        Chord(960, Set(67), Map(67 -> 0))
      )
    )
  }

  test("a close but distinct onset (triplet) is its own chord") {
    val cs = Practice.chords(Seq(note(60, 0), note(62, 160)), 480)
    assertEquals(cs.size, 2)
  }

  test("position stops at the next chord until it is played") {
    val p = fresh.advance(10000)
    assertEquals(p.position, 0.0)
    val (done, outcome) = p.press(60)
    assertEquals(outcome, PracticeOutcome.ChordDone)
    assertEquals(done.advance(10000).position, 480.0)
  }

  test("a chord needs every note, in any order") {
    val p = fresh.press(60)._1.advance(480)
    val (p1, o1) = p.press(65)
    assertEquals(o1, PracticeOutcome.Hit)
    val (p2, o2) = p1.press(62)
    assertEquals(o2, PracticeOutcome.ChordDone)
    assert(p2.finished)
  }

  test("a note outside the chord is wrong and changes nothing") {
    val (p, o) = fresh.press(61)
    assertEquals(o, PracticeOutcome.Wrong)
    assertEquals(p, fresh)
  }

  test("an early press inside the window counts, outside it is ignored") {
    val start = Practice.start(chords, 480, 1000)
    assertEquals(start.press(60)._2, PracticeOutcome.Ignored)
    assertEquals(start.advance(800).press(60)._2, PracticeOutcome.ChordDone) // 200 ticks before, window is 240
  }

  test("after the last chord the song keeps moving and presses are ignored") {
    val done = fresh.press(60)._1.advance(480).press(62)._1.press(65)._1
    assert(done.finished)
    assertEquals(done.advance(100).position, done.position + 100)
    assertEquals(done.press(60)._2, PracticeOutcome.Ignored)
  }

  test("starting at a position counts the chords before it as done") {
    val chords = Vector(Chord(0, Set(60)), Chord(480, Set(62)), Chord(960, Set(64)))
    val p = Practice.at(chords, 480, 500.0)
    assertEquals((p.index, p.position, p.current.map(_.tick)), (2, 500.0, Some(960)))
    assertEquals(Practice.at(chords, 480, 480.0).index, 1) // a chord exactly at the position is still to play
    assert(Practice.at(chords, 480, 5000.0).finished)
  }

  test("easy mode: one needed note finishes the chord, a wrong note still does not") {
    val chords = Vector(Chord(0, Set(60, 64, 67)), Chord(480, Set(62)))
    val easy = Practice.startAt(chords, 480, 0.0, easy = true)
    assertEquals(easy.press(61)._2, PracticeOutcome.Wrong)
    val (next, outcome) = easy.press(64)
    assertEquals((outcome, next.index, next.hits), (PracticeOutcome.ChordDone, 1, Set.empty[Int]))
    val normal = Practice.startAt(chords, 480, 0.0)
    assertEquals(normal.press(64)._2, PracticeOutcome.Hit)
  }

  test("easy mode keeps the early-press window") {
    val easy = Practice.startAt(Vector(Chord(2000, Set(60, 64))), 480, 0.0, easy = true)
    assertEquals(easy.press(60)._2, PracticeOutcome.Ignored) // far too early
    assertEquals(easy.copy(position = 1900).press(60)._2, PracticeOutcome.ChordDone)
  }
}

class ControlKeysSuite extends munit.FunSuite {
  test("the three lowest white keys together restart, two do not") {
    assert(ControlKeys.isRestart(Set(21, 23, 24)))
    assert(ControlKeys.isRestart(Set(21, 23, 24, 60)))
    assert(!ControlKeys.isRestart(Set(21, 23)))
    assert(!ControlKeys.isRestart(Set(23, 24, 60)))
  }

  test("the keys are controls only when the song does not play them") {
    def song(pitch: Int) = Song(480, Vector(SongTrack(0, "t", Vector(SongNote(pitch, 0, 480, 0)))), 120, 4, 480)
    assert(ControlKeys.available(song(60)))
    assert(!ControlKeys.available(song(23)))
  }
}
