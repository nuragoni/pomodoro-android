package com.pomodorostudy.app

import org.junit.Assert.assertEquals
import org.junit.Test

class CoreTest {
    @Test fun allCoreChecksPass() = assertEquals("failed core checks", 0, CoreChecks.runAll())
}
