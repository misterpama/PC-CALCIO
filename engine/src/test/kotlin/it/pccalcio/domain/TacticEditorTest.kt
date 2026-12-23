package it.pccalcio.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assume.assumeTrue
import org.junit.Test

class TacticEditorTest {
    @Test
    fun `moving a marker changes only its coordinates and Termina clears selection`() {
        val originalWords = List(88) { 0 }
        val matrix = TacticMatrix(originalWords)
        val starting = Tactic("Home", matrix)
        val selected = TacticEditor(starting).selectStarter(2).selectPhase(TacticalPhase.ATTACK)
        val finished = selected.moveSelectedTo(TacticalPosition(6, 4)).finishSelection()

        assertNull(finished.selectedStarter)
        assertEquals(listOf(14 to 6, 15 to 4), finished.current.matrix.words().mapIndexedNotNull { i, value ->
            (i to value).takeIf { value != originalWords[i] }
        })
        assertEquals(TacticalPosition(0, 0), finished.current.matrix.position(2, TacticalPhase.DEFENCE))
        assertThrows(IllegalStateException::class.java) {
            finished.moveSelectedTo(TacticalPosition(3, 5))
        }
    }

    @Test
    fun `loading restores the named custom tactic after choosing a preset`() {
        val matrix = TacticMatrix(List(88) { 0 })
        val starting = Tactic("Home", matrix)
        val selected = TacticEditor(starting).selectStarter(2).moveSelectedTo(TacticalPosition(4, 3)).finishSelection()
        val archived = selected.archive("REF")
        val preset = Tactic("Preset", matrix)
        val loaded = selected.choosePreset(preset).load(archived)

        assertEquals("REF", archived.managerName)
        assertEquals(selected.current, loaded.current)
    }

    @Test
    fun `stock tactic edits match the original archived matrices`() {
        val fixture = System.getProperty("pcCalcio.tacticReferenceFixture")
        assumeTrue("Set -PtacticReferenceFixture to the output of the tactic reference verifier", fixture != null)
        val matrices = File(requireNotNull(fixture)).readLines().associate { line ->
            val fields = line.split('\t')
            fields.first() to TacticMatrix(fields.drop(1).map(String::toInt))
        }
        val editor = TacticEditor(Tactic("JUVENTUS", matrices.getValue("initial")))
        val defence = editor.selectStarter(2).selectPhase(TacticalPhase.DEFENCE)
            .moveSelectedTo(TacticalPosition(4, 3)).finishSelection()
        val attack = TacticEditor(defence.current).selectStarter(2).selectPhase(TacticalPhase.ATTACK)
            .moveSelectedTo(TacticalPosition(6, 4)).finishSelection()

        assertEquals(matrices.getValue("defence"), defence.current.matrix)
        assertEquals(matrices.getValue("attack"), attack.current.matrix)
        val reopened = TacticEditor(attack.current)
        assertEquals(matrices.getValue("cancel"), reopened.choosePreset(Tactic("Preset", editor.current.matrix))
            .confirmCancelChanges().current.matrix)
    }
}
