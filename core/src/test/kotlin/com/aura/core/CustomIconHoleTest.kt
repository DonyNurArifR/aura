package com.aura.core

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CustomIconHoleTest {
    @Test fun aDrawingOfOnlyHolesIsRejected() {
        assertNull(CustomIcon.parse("hole 54 54 20"))
    }

    @Test fun aHoleInsideARealShapeIsKept() {
        assertNotNull(CustomIcon.parse("circle 54 54 30\nhole 54 54 10"))
    }
}
