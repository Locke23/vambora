package br.vambora.watch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalcTest {
    private val m = 60_000L

    @Test fun `junta despertar curto e descarta cochilo`() = assertEquals(listOf(Calc.Span(0, 400 * m)),
        Calc.sleep(listOf(0L to true, 100 * m to false, 110 * m to true, 400 * m to false, 600 * m to true, 605 * m to false), 0, 1000 * m))
    @Test fun `sono em andamento respeita a janela`() = assertEquals(listOf(Calc.Span(30 * m, 90 * m)), Calc.sleep(listOf(0L to true), 30 * m, 90 * m))
    @Test fun `rmssd exige amostra suficiente`() {
        assertEquals(40.0, Calc.rmssd(List(60) { if (it % 2 == 0) 1000 else 1040 })!!, .01)
        assertNull(Calc.rmssd(listOf(1000, 1010)))
    }
    @Test fun `zonas pelo percentual do máximo`() = assertEquals(listOf(0, 0, 1, 2, 3, 4, 4), listOf(60, 113, 114, 138, 153, 172, 200).map { Calc.zone(it, 190) })
    @Test fun `janelas de 5 min e repouso`() {
        val f = Calc.fiveMin(List(288) { it * 5 * m to 50.0 + it % 100 }, 0)
        assertEquals(288, f.size); assertEquals(51, f[1]); assertNull(Calc.resting(f.take(10)))
    }
}
