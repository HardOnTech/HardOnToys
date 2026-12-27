package app.handy.phone.direct

import org.junit.Test

class OfflineSessionTest {
    @Test
    fun earlyPauseAndResume() {
        val ease = LoopEase()
        ease.begin(100, 500)
        check(ease.rate(100) == 0.0 && ease.rate(350) == 0.5)
        ease.pause(350, 500)
        check(ease.rate(350) == 0.5 && ease.rate(600) == 0.25)
        check(!ease.complete(849) && ease.complete(850) && ease.rate(900) == 0.0)
        ease.begin(900, 0)
        check(ease.rate(900) == 1.0 && !ease.pausing)

        val lab = OfflineSession()
        lab.motion.easeMs = 500
        lab.example(0)
        repeat(100) { lab.step() }
        lab.motion.pauseLoop()
        repeat(20) { lab.step() }
        check(lab.playing)
        repeat(6) { lab.step() }
        check(!lab.playing && lab.canPlay)
        lab.play()
        check(lab.playing && !lab.motion.ease.pausing)
        lab.stop()
        check(!lab.playing)
    }

    @Test
    fun controlsFollowPlaybackAndFaults() {
        val lab = OfflineSession()
        check(!lab.canPlay && !lab.canSlow && !lab.canStep)
        lab.touch(0.5)
        check(!lab.canSelect && !lab.canSlow)
        lab.step()
        lab.lift()
        check(lab.canSlow && !lab.canPlay)
        lab.frozen = true
        check(!lab.canSlow && lab.canStep)
        lab.frozen = false
        lab.effect(true, 5..15, 25)
        check(!lab.canSlow && !lab.canSelect)
        lab.stop()
        check(lab.canPlay && !lab.canSlow)
        lab.play()
        lab.stop("Link lost")
        check(!lab.canSelect && !lab.canPlay && !lab.canStep && !lab.canSlow)
    }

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
