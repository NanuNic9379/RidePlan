package io.github.nanunic9379.rideplan.profile

/**
 * One official site the rider can open from the bike history page. [id] is stored in an
 * [OfficialCheck.source]; [name] is the site's own name (never translated); [url] is the page that
 * starts the check. RidePlan opens it in the browser and never reads it.
 */
data class OfficialSource(val id: String, val kind: OfficialCheckKind, val name: String, val url: String)

/**
 * The single list of official sites by country of registration (ISO 3166-1 alpha-2). A country with no
 * entry has no official section on the history page; adding a country is adding lines here.
 * Every URL was opened and checked before it was added.
 */
object OfficialSources {
    private val byCountry: Map<String, List<OfficialSource>> = mapOf(
        "IT" to listOf(
            OfficialSource("it-portale-revisioni", OfficialCheckKind.INSPECTION, "Portale dell'Automobilista", "https://www.ilportaledellautomobilista.it/web/portale-automobilista/verifica-revisioni-effettuate-ms"),
            OfficialSource("it-portale-rca", OfficialCheckKind.INSURANCE, "Portale dell'Automobilista (RCA)", "https://www.ilportaledellautomobilista.it/web/portale-automobilista/ext/verifica-copertura-rc"),
            OfficialSource("it-polizia-rubati", OfficialCheckKind.STOLEN_LIST, "Polizia di Stato (Crimnet)", "https://crimnet.dcpc.interno.gov.it/crimnet/ricerca-targhe-telai-rubati-smarriti"),
            OfficialSource("it-aci-bollo", OfficialCheckKind.ROAD_TAX, "ACI", "https://aci.gov.it/servizi/bollo-auto/"),
        ),
        "GB" to listOf(
            OfficialSource("gb-mot-history", OfficialCheckKind.INSPECTION, "GOV.UK MOT history", "https://www.gov.uk/check-mot-history"),
            OfficialSource("gb-askmid", OfficialCheckKind.INSURANCE, "askMID", "https://www.askmid.com"),
            OfficialSource("gb-vehicle-tax", OfficialCheckKind.ROAD_TAX, "GOV.UK vehicle tax", "https://www.gov.uk/check-vehicle-tax"),
        ),
        "FR" to listOf(
            OfficialSource("fr-histovec", OfficialCheckKind.INSPECTION, "HistoVec", "https://histovec.interieur.gouv.fr/histovec/"),
        ),
        "NL" to listOf(
            OfficialSource("nl-rdw", OfficialCheckKind.INSPECTION, "RDW Kentekencheck", "https://ovi.rdw.nl/"),
        ),
        "BE" to listOf(
            OfficialSource("be-carpass", OfficialCheckKind.INSPECTION, "Car-Pass", "https://www.car-pass.be/"),
        ),
        "ES" to listOf(
            OfficialSource("es-dgt-informe", OfficialCheckKind.INSPECTION, "DGT", "https://sede.dgt.gob.es/es/vehiculos/informacion-de-vehiculos/informe-de-un-vehiculo/"),
        ),
    )

    /** Countries that have official sites. */
    val countries: Set<String> get() = byCountry.keys

    /** The sites for a country code (any case, "UK" read as "GB"); empty when there are none: the section is hidden. */
    fun forCountry(code: String?): List<OfficialSource> {
        val c = code?.trim()?.uppercase().orEmpty().let { if (it == "UK") "GB" else it }
        return byCountry[c].orEmpty()
    }

    /** The site with this id, for the label of a saved check. */
    fun byId(id: String): OfficialSource? = byCountry.values.flatten().firstOrNull { it.id == id }
}

/** The country the bike's checks follow: where it is registered, else the phone's country. */
fun Bike.officialCountry(phoneCountry: String?): String? =
    registeredIn?.takeIf { it.isNotBlank() } ?: phoneCountry?.takeIf { it.isNotBlank() }

/** The newest check of a kind, or null when the rider never wrote one. */
fun Bike.lastCheck(kind: OfficialCheckKind): OfficialCheck? =
    officialChecks.filter { it.kind == kind }.maxByOrNull { it.checkedAt }

/** The history page is offered for a bike with at least one logbook entry or official check. */
val Bike.hasHistory: Boolean get() = maintenanceLog.isNotEmpty() || officialChecks.isNotEmpty()

/** Adds [check], or replaces the one with the same id. */
fun Bike.withCheck(check: OfficialCheck): Bike =
    copy(officialChecks = officialChecks.filterNot { it.id == check.id } + check)

fun Bike.withoutCheck(id: String): Bike = copy(officialChecks = officialChecks.filterNot { it.id == id })
