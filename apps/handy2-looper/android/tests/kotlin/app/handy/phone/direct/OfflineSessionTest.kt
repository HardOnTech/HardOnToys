package app.handy.phone.direct

import org.junit.Test

class OfflineSessionTest {
    @Test
    fun isolatedClockFeedbackAndFault() {
        val lab = OfflineSession()
        lab.example(0)
        repeat(150) { lab.step() }
        check(lab.clock == 3000 && lab.history.measurements().isNotEmpty())
        lab.stop()
        check(lab.state == "Paused")
        lab.play()
        lab.step()
        lab.stop("Link lost")
        lab.example(1)
        lab.step()
        check(lab.clock == 0 && !lab.playing)
        check(OfflineSession().state == "Ready")
    }

    @Test
    fun recordingsAndSettingsAreDisposable() {
        val lab = OfflineSession()
        lab.range.setPercent(75)
        repeat(11) {
            lab.touch(0.3)
            lab.step()
            lab.touch(0.6)
            lab.step()
            lab.lift()
            lab.step()
        }
        check(lab.unsaved && lab.free == -1)
        lab.stop()
        lab.clear(2)
        lab.slot(2)
        check(!lab.unsaved && lab.free == -1 && !lab.playing)
        lab.shuffle(true)
        repeat(100) { lab.step() }
        check(lab.playing)
        val clean = OfflineSession()
        check(clean.free == 0 && clean.range.percent() == 100)
    }

    @Test
    fun simulatedFinishStopsAndRequiresAnotherAction() {
        val lab = OfflineSession()
        lab.example(2)
        lab.effect(false, 5..5, 50)
        repeat(351) { lab.step() }
        check(lab.motion.loopSpeedPercent() == 50)
        lab.effect(false, 5..5, 50)
        check(lab.motion.loopSpeedPercent() == 100)
        lab.effect(true, 5..5, 25)
        repeat(202) { lab.step() }
        check(!lab.playing && lab.clock == 0 && lab.motion.loopSpeedPercent() == 25)
    }
}
