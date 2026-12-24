package it.pccalcio.domain

import java.nio.file.Path

class ManagerFlow(private val opening: CareerOpening, directory: Path) {
    private val archive = CareerArchive(directory, opening.career)

    fun mainMenu(): MainMenu = MainMenu()

    fun showHub(hub: CareerTurn.Hub): Hub {
        require(hub.owner === opening.career)
        return Hub(hub)
    }

    fun continueAfter(report: CareerPlay.Report): Arrival = when (val next = opening.career.continueAfter(report)) {
        is CareerTurn.Hub -> arrive(next)
        is CareerTurn.Finished -> SeasonEnded(next)
    }

    fun continueAfter(handoff: CareerPlay.Handoff): Arrival {
        require(handoff.hub.owner === opening.career)
        return arrive(handoff.hub)
    }

    private fun arrive(hub: CareerTurn.Hub): Arrival =
        if (hub.televisionNotice) TelevisionNotice(hub) else afterTelevision(hub)

    private fun afterTelevision(hub: CareerTurn.Hub): Arrival {
        val players = defections(hub)
        return if (players.isEmpty()) Hub(hub) else DefectionsNotice(hub, players)
    }

    sealed interface Arrival

    class SeasonEnded internal constructor(val turn: CareerTurn.Finished) : Arrival

    inner class TelevisionNotice internal constructor(val turn: CareerTurn.Hub) : Arrival {
        val amount: Long get() = TelevisionRights.REVENUE
        fun acknowledge(): Arrival = afterTelevision(turn)
    }

    inner class DefectionsNotice internal constructor(val turn: CareerTurn.Hub, val players: List<Int>) : Arrival {
        fun acknowledge(): Hub = Hub(turn)
    }

    inner class MainMenu internal constructor() {
        fun enterManager(): Setup = Setup(opening.setup())
    }

    inner class Setup internal constructor(val registration: ManagerSetup) {
        fun edit(change: ManagerSetup.() -> ManagerSetup): Setup = Setup(registration.change())
        fun continueCareer(seed: UInt): CareerTurn = registration.continueCareer(seed)
        fun openLoadArchive(): LoadArchive = LoadArchive(this)
        fun returnToMainMenu(): MainMenu = mainMenu()
    }

    inner class Hub internal constructor(val turn: CareerTurn.Hub, val restoredDefections: List<Int> = emptyList()) : Arrival {
        fun openSaveArchive(): SaveArchive = SaveArchive(this)
        fun requestExit(): ExitConfirmation = ExitConfirmation(this)
    }

    inner class ExitConfirmation internal constructor(private val hub: Hub) {
        fun cancel(): Hub = hub
        fun confirm(): MainMenu = mainMenu()
    }

    enum class LoadFailure { EMPTY, DAMAGED, INCOMPATIBLE }

    sealed interface LoadStep

    inner class LoadArchive internal constructor(
        private val setup: Setup,
        val selectedSlot: Int? = null,
        val failure: LoadFailure? = null,
    ) : LoadStep {
        fun entries(): List<CareerArchiveEntry> = archive.entries()
        fun select(slot: Int): LoadArchive {
            require(slot in archive.slots)
            return LoadArchive(setup, slot)
        }

        fun requestLoad(): LoadConfirmation = LoadConfirmation(this, checkNotNull(selectedSlot))
        fun returnToSetup(): Setup = setup
    }

    inner class LoadConfirmation internal constructor(private val listing: LoadArchive, val slot: Int) {
        fun cancel(): LoadArchive = listing

        fun confirm(): LoadStep = when (val loaded = archive.load(slot)) {
            is CareerArchiveLoad.Loaded -> LoadAcknowledgement(loaded.hub)
            CareerArchiveLoad.Empty -> failed(LoadFailure.EMPTY)
            CareerArchiveLoad.Damaged -> failed(LoadFailure.DAMAGED)
            CareerArchiveLoad.Incompatible -> failed(LoadFailure.INCOMPATIBLE)
        }

        private fun failed(failure: LoadFailure): LoadArchive = LoadArchive(listing.returnToSetup(), slot, failure)
    }

    inner class LoadAcknowledgement internal constructor(private val restored: CareerTurn.Hub) : LoadStep {
        fun acknowledge(): Hub = Hub(restored, defections(restored))
    }

    private fun defections(hub: CareerTurn.Hub): List<Int> =
        (hub.squads.formation(hub.manager.clubId) as? FormationReadiness.Defections)?.players.orEmpty()

    sealed interface SaveStep

    inner class SaveArchive internal constructor(private val hub: Hub) : SaveStep {
        fun entries(): List<CareerArchiveEntry> = archive.entries()

        fun requestSave(slot: Int): SaveConfirmation {
            require(slot in archive.slots)
            return SaveConfirmation(this, slot, entries()[slot] != CareerArchiveEntry.Empty)
        }

        internal fun write(slot: Int, overwrite: Boolean): SaveStep = when (archive.save(slot, hub.turn, overwrite)) {
            CareerArchiveWrite.SAVED -> this
            CareerArchiveWrite.CONFIRM_OVERWRITE -> SaveConfirmation(this, slot, overwrite = true)
        }

        fun returnToHub(): Hub = hub
    }

    inner class SaveConfirmation internal constructor(private val listing: SaveArchive, val slot: Int, val overwrite: Boolean) :
        SaveStep {
        fun cancel(): SaveArchive = listing
        fun confirm(): SaveStep = listing.write(slot, overwrite)
    }
}
