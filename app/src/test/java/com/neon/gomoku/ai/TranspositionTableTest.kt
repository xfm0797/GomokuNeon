package com.neon.gomoku.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 置换表：深度门槛、三态标记与分代淘汰 */
class TranspositionTableTest {

    @Test
    fun `精确条目可直接命中`() {
        val tt = TranspositionTable()
        tt.put(1L, 4, 100L, TranspositionTable.Flag.EXACT, 42)
        val entry = tt.get(1L, 4)!!
        assertEquals(100L, entry.score)
        assertEquals(42, entry.move)
        assertEquals(TranspositionTable.Flag.EXACT, entry.flag)
    }

    @Test
    fun `缓存深度不足时不复用`() {
        val tt = TranspositionTable()
        tt.put(1L, 3, 100L, TranspositionTable.Flag.EXACT, 42)
        assertNull(tt.get(1L, 4))
        assertEquals(100L, tt.get(1L, 3)!!.score)
    }

    @Test
    fun `更深结果覆盖浅结果 浅结果不覆盖深结果`() {
        val tt = TranspositionTable()
        tt.put(1L, 5, 200L, TranspositionTable.Flag.EXACT, 7)
        tt.put(1L, 2, 50L, TranspositionTable.Flag.UPPER, 9)
        assertEquals(200L, tt.get(1L, 5)!!.score)
        assertEquals(7, tt.get(1L, 5)!!.move)
    }

    @Test
    fun `三态标记各自保留`() {
        val tt = TranspositionTable()
        tt.put(1L, 1, 10L, TranspositionTable.Flag.LOWER, 1)
        tt.put(2L, 1, 20L, TranspositionTable.Flag.UPPER, 2)
        tt.put(3L, 1, 30L, TranspositionTable.Flag.EXACT, 3)
        assertEquals(TranspositionTable.Flag.LOWER, tt.get(1L, 1)!!.flag)
        assertEquals(TranspositionTable.Flag.UPPER, tt.get(2L, 1)!!.flag)
        assertEquals(TranspositionTable.Flag.EXACT, tt.get(3L, 1)!!.flag)
    }

    @Test
    fun `分代推进后同深度新结果覆盖旧代`() {
        val tt = TranspositionTable()
        tt.put(1L, 3, 100L, TranspositionTable.Flag.EXACT, 7)
        tt.nextGeneration()
        tt.put(1L, 3, 200L, TranspositionTable.Flag.EXACT, 9)
        assertEquals(200L, tt.get(1L, 3)!!.score)
        assertEquals(9, tt.get(1L, 3)!!.move)
    }

    @Test
    fun `满表时优先淘汰旧代浅层而保留深层`() {
        val tt = TranspositionTable(maxEntries = 8)
        for (i in 1L..4L) tt.put(i, 5, 100L, TranspositionTable.Flag.EXACT, i.toInt())
        for (i in 5L..8L) tt.put(i, 1, 100L, TranspositionTable.Flag.EXACT, i.toInt())
        tt.nextGeneration()
        tt.put(9L, 3, 300L, TranspositionTable.Flag.EXACT, 9)

        assertEquals(8, tt.size)
        for (i in 1L..4L) assertNotNull("深层条目 $i 应保留", tt.get(i, 5))
        val remainingShallow = (5L..8L).count { tt.get(it, 1) != null }
        assertTrue("浅层旧代条目应被淘汰，剩余=$remainingShallow", remainingShallow < 4)
    }
}
