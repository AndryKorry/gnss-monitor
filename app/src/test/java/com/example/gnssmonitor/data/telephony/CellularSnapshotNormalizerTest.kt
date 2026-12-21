package com.example.gnssmonitor.data.telephony

import com.example.gnssmonitor.domain.model.CellInfoSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CellularSnapshotNormalizerTest {

    private fun cell(cellId: String, registered: Boolean, rsrp: Int = -85) = CellInfoSnapshot(
        cellType = "LTE (4G)",
        isRegistered = registered,
        mcc = "255",
        mnc = "01",
        cellId = cellId,
        areaCode = "100",
        pci = "10",
        arfcn = "1250",
        dbm = -80,
        rsrp = rsrp,
        rsrq = -10,
        rssnr = 15,
        timingAdvance = 1
    )

    @Test
    fun testSanitizeIntLongAndString() {
        assertNull(CellularSnapshotNormalizer.sanitizeInt(null))
        assertNull(CellularSnapshotNormalizer.sanitizeInt(Int.MAX_VALUE))
        assertEquals(-95, CellularSnapshotNormalizer.sanitizeInt(-95))

        assertNull(CellularSnapshotNormalizer.sanitizeLong(null))
        assertNull(CellularSnapshotNormalizer.sanitizeLong(Long.MAX_VALUE))
        assertEquals(123456789012L, CellularSnapshotNormalizer.sanitizeLong(123456789012L))

        assertNull(CellularSnapshotNormalizer.sanitizeString(null))
        assertNull(CellularSnapshotNormalizer.sanitizeString(""))
        assertNull(CellularSnapshotNormalizer.sanitizeString("   "))
        assertNull(CellularSnapshotNormalizer.sanitizeString("null"))
        assertEquals("255", CellularSnapshotNormalizer.sanitizeString(" 255 "))
    }

    @Test
    fun testBuildStateDeduplicatesAndSelectsRegistered() {
        val state = CellularSnapshotNormalizer.buildState(
            hasPermission = true,
            parsedCells = listOf(
                cell("N1", registered = false),
                cell("REG", registered = true, rsrp = -82),
                cell("REG", registered = true, rsrp = -90), // duplicate key
                cell("N2", registered = false)
            )
        )

        assertTrue(state.hasPermission)
        assertEquals("REG", state.registeredCell?.cellId)
        assertEquals(listOf("N1", "N2"), state.neighboringCells.map { it.cellId })
        assertEquals(3, state.cells.size)
    }

    @Test
    fun testBuildStateFallsBackToFirstCellAndHandlesEmpty() {
        val noRegistered = CellularSnapshotNormalizer.buildState(
            hasPermission = true,
            parsedCells = listOf(cell("C1", registered = false), cell("C2", registered = false))
        )
        assertEquals("C1", noRegistered.registeredCell?.cellId)
        assertEquals(listOf("C2"), noRegistered.neighboringCells.map { it.cellId })

        val empty = CellularSnapshotNormalizer.buildState(hasPermission = false, parsedCells = emptyList())
        assertNull(empty.registeredCell)
        assertTrue(empty.neighboringCells.isEmpty())
        assertTrue(empty.cells.isEmpty())
    }
}
