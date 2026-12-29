package com.aura.desktop

import com.aura.core.DesktopOs
import com.aura.core.UpdateFeed
import com.aura.core.UpdateResult
import org.junit.jupiter.api.Assumptions.assumeTrue
import kotlin.test.Test

/** Off unless run with `-PliveUpdateCheck`. One read-only GET to the real address; nothing is downloaded or installed. */
class UpdateLiveCheckTest {
    @Test fun theRealAddressAnswersAndTheAnswerIsUnderstood() {
        assumeTrue(System.getProperty("aura.liveUpdateCheck") == "true")
        val engine = UpdateEngine(HttpsNetwork(UpdateFeed.userAgent(AURA_VERSION)), AURA_VERSION, DesktopOs.of(System.getProperty("os.name")))
        val result = engine.check()
        println("LIVE UPDATE CHECK (running $AURA_VERSION): $result")
        check(result !is UpdateResult.Failed) { "the live check failed: $result" }
        println("LIVE INSTALL GATE: ${engine.installGate()}")
    }
}
