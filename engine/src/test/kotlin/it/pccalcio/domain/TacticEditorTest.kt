package it.pccalcio.domain

import java.io.File
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TacticEditorTest {
    @get:Rule val folder = TemporaryFolder()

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
        val preset = selected.adjustTraining(TrainingArea.DEFENCE, -1).selectStarter(3)
            .choosePreset(TacticPreset.THREE_FOUR_THREE)
        assertNull(preset.selectedStarter)
        assertEquals("Tattica 3-4-3", preset.current.name)
        assertEquals(TacticalPosition(4, 7), preset.current.matrix.position(2, TacticalPhase.ATTACK))
        val loaded = preset.load(archived)

        assertEquals("REF", archived.managerName)
        assertEquals(selected.current, loaded.current)
        assertEquals(24, loaded.training.defence)
    }

    @Test
    fun `original edits, tactic reload and cancellation preserve matrix and training independently`() {
        val fixture = System.getProperty("pcCalcio.tacticReferenceFixture")
        assumeTrue("Set -PtacticReferenceFixture to the output of the tactic reference verifier", fixture != null)
        val reference = File(requireNotNull(fixture)).readLines().associate { line ->
            val fields = line.split('\t')
            val words = fields.drop(1).map(String::toInt)
            val (defence, midfield, attack) = words.drop(TacticMatrix.WORD_COUNT)
            fields.first() to (TacticMatrix(words.take(TacticMatrix.WORD_COUNT)) to TrainingFocus(defence, midfield, attack))
        }
        val (originalMatrix, originalTraining) = reference.getValue("initial")
        val originalTactic = Tactic("JUVENTUS", originalMatrix)
        val manager = CareerManager("REF", 1)
        val league = RegularSeason(mapOf(0 to "Home", 1 to "Away"), listOf(LeagueFixture(1, 0, 1)))
        val formation = ComputerFormation { _, _, _ -> emptyMap() }
        val squads = SeasonSquads(league.clubNames.keys.associateWith { listOf(SeasonPlayer(0, 1, 70, goalkeeper = true)) })
        val career = ManagerCareer(league, "tactics-reference", formation)
        val start = career.start(listOf(CareerParticipant(manager, originalTactic, originalTraining)), 1u, squads) as CareerTurn.Hub
        val directory = folder.newFolder().toPath()
        val clock = Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC)
        val tactics = TacticArchive(directory, clock)
        val championship = CareerArchive(directory, career)

        val defence = career.openTactics(start).edit {
            selectStarter(2).selectPhase(TacticalPhase.DEFENCE).moveSelectedTo(TacticalPosition(4, 3)).finishSelection()
        }
        assertEquals(reference.getValue("defence"), defence.editor.current.matrix to defence.editor.training)
        val saved = tactics.save(defence.draftForArchive()) as TacticArchiveWrite.Saved
        val beforePreset = career.leaveTactics(defence)
        assertEquals(defence.editor.current, beforePreset.tactic)
        assertEquals(CareerArchiveLoad.Empty, championship.load(0))

        val restart = ManagerCareer(league, "tactics-reference", formation)
        val restartArchives = CareerArchive(directory, restart)
        val loadedTactic = TacticArchive(directory).load(saved.slot) as TacticArchiveEntry.Saved
        assertEquals(ArchivedTactic(defence.editor.current, manager.name), loadedTactic.tactic)
        assertEquals(clock.instant(), loadedTactic.savedAt)
        val presetNames = reference.keys.filter { it.startsWith("Tattica ") }
        val stockPresets = TacticPreset.entries.map { preset -> defence.edit { choosePreset(preset) }.editor }
        assertEquals(presetNames, stockPresets.map { it.current.name })
        stockPresets.forEach { editor ->
            assertEquals(reference.getValue(editor.current.name), editor.current.matrix to editor.training)
        }
        val afterPreset = defence.edit { choosePreset(TacticPreset.THREE_FOUR_THREE).load(loadedTactic.tactic) }
        assertEquals(defence.editor.current, afterPreset.editor.current)
        championship.save(0, career.leaveTactics(afterPreset))
        val loadedCareer = (restartArchives.load(0) as CareerArchiveLoad.Loaded).hub
        assertEquals(reference.getValue("defence"), loadedCareer.tactic.matrix to loadedCareer.training)

        val attack = restart.openTactics(loadedCareer).edit {
            adjustTraining(TrainingArea.DEFENCE, -1).selectStarter(2).selectPhase(TacticalPhase.ATTACK)
                .moveSelectedTo(TacticalPosition(6, 4)).finishSelection()
        }
        assertEquals(reference.getValue("attack"), attack.editor.current.matrix to attack.editor.training)
        val file = directory.resolve("tactic-${saved.slot}.pct")
        val savedBytes = Files.readAllBytes(file)
        assertEquals(TacticArchiveWrite.ConfirmOverwrite(saved.slot), tactics.save(attack.draftForArchive()))
        assertArrayEquals(savedBytes, Files.readAllBytes(file))
        assertEquals(saved, tactics.save(attack.draftForArchive(), overwrite = true))
        val attackHub = restart.leaveTactics(attack)
        restartArchives.save(0, attackHub, overwrite = true)

        val cancelled = restart.leaveTactics(restart.openTactics(attackHub).edit {
            adjustTraining(TrainingArea.DEFENCE, -1).choosePreset(TacticPreset.THREE_FOUR_THREE).confirmCancelChanges()
        })
        restartArchives.save(1, cancelled)
        val restored = (restartArchives.load(1) as CareerArchiveLoad.Loaded).hub
        assertEquals(reference.getValue("cancel"), restored.tactic.matrix to restored.training)
        assertEquals(attack.editor.current, (tactics.load(saved.slot) as TacticArchiveEntry.Saved).tactic.tactic)
        assertEquals(attackHub.training, (restartArchives.load(0) as CareerArchiveLoad.Loaded).hub.training)
    }

    @Test
    fun `bounded training controls change only the chosen area`() {
        val start = TrainingFocus(defence = 12, midfield = 25, attack = 43)
        assertEquals(start, start.adjust(TrainingArea.DEFENCE, -1))
        assertEquals(start, start.adjust(TrainingArea.ATTACK, 1))
        assertEquals(TrainingFocus(12, 26, 43), start.adjust(TrainingArea.MIDFIELD, 1))
    }

    @Test
    fun `a damaged tactic is reported and not silently recycled on a new save`() {
        val directory = folder.newFolder().toPath()
        val archive = TacticArchive(directory)
        val tactic = ArchivedTactic(Tactic("Home", TacticMatrix(List(TacticMatrix.WORD_COUNT) { 0 })), "REF")
        val saved = archive.save(tactic) as TacticArchiveWrite.Saved
        val path = directory.resolve("tactic-${saved.slot}.pct")
        val damaged = byteArrayOf(1, 2, 3)
        Files.write(path, damaged)
        assertEquals(TacticArchiveEntry.Damaged, archive.load(saved.slot))
        assertEquals(TacticArchiveWrite.Saved(1), archive.save(tactic))
        assertArrayEquals(damaged, Files.readAllBytes(path))
    }
}
