package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.BikeCatalog
import io.github.nanunic9379.rideplan.profile.BikeModel
import io.github.nanunic9379.rideplan.profile.BikeModelUpdates
import io.github.nanunic9379.rideplan.profile.BikeModelsFile
import io.github.nanunic9379.rideplan.profile.BikeType
import io.github.nanunic9379.rideplan.profile.Cooling
import io.github.nanunic9379.rideplan.profile.Engine
import io.github.nanunic9379.rideplan.profile.EngineLayout
import io.github.nanunic9379.rideplan.profile.FinalDrive
import io.github.nanunic9379.rideplan.profile.IntervalSource
import io.github.nanunic9379.rideplan.profile.LastService
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.NewBikeOdometer
import io.github.nanunic9379.rideplan.profile.OdometerConsent
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.profile.followedRules
import io.github.nanunic9379.rideplan.profile.symbol
import io.github.nanunic9379.rideplan.profile.toKm
import io.github.nanunic9379.rideplan.profile.withFirstReminders
import io.github.nanunic9379.rideplan.resources.*
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** The pages of adding a bike (#1043). [BY_HAND] is the first step for a bike that is not in the catalogue. */
enum class AddBikeStep(val number: Int) { MODEL(1), BY_HAND(1), DISTANCE(2), CARE(3) }

/** What was answered so far while a bike is added. Distances are as typed, in the units of the settings. */
data class NewBike(
    val make: String = "",
    val model: String = "",
    val year: Int? = null,
    /** Null: the name of the model. */
    val name: String? = null,
    /** For a bike that is not in the catalogue: what the rider says of it. */
    val byHand: ByHand? = null,
    val odometer: String = "",
    val last: Last = Last.UNKNOWN,
    val lastAt: String = "",
) {
    enum class Last { AT, NEVER, UNKNOWN }

    data class ByHand(
        val type: BikeType = BikeType.NAKED,
        val engine: Engine = Engine.OVER_150,
        val finalDrive: FinalDrive = FinalDrive.UNKNOWN,
        val cooling: Cooling = Cooling.UNKNOWN,
        val moped: Boolean = false,
    )

    fun found(catalog: BikeCatalog): BikeModel? = year?.let { catalog.find(make, model, it) }

    /** The last service needs its distance, and the bike cannot have gone less than that. Null: nothing is asked. */
    val lastFits: Boolean?
        get() = if (last != Last.AT) null else lastAt.toIntOrNull()?.let { it <= (odometer.toIntOrNull() ?: -1) } ?: false

    val title: String get() = (name ?: model).trim()

    /** The bike as it will be saved, with no id yet. */
    fun bike(catalog: BikeCatalog, units: Units, now: Long): Bike {
        val found = found(catalog)
        val hand = found?.let { ByHand(it.type, it.engine, it.finalDrive, it.cooling, it.moped) } ?: byHand ?: ByHand()
        val odometerKm = odometer.toIntOrNull()?.let { units.toKm(it.toDouble()).roundToInt() } ?: 0
        val service = when (last) {
            Last.AT -> lastAt.toIntOrNull()?.let { LastService.AtKm(units.toKm(it.toDouble()).roundToInt()) } ?: LastService.Unknown
            Last.NEVER -> LastService.Never
            Last.UNKNOWN -> LastService.Unknown
        }
        return Bike(
            id = "",
            name = title,
            type = hand.type,
            engine = hand.engine,
            moped = hand.moped && hand.engine == Engine.UP_TO_150,
            finalDrive = hand.finalDrive,
            cooling = hand.cooling,
            cylinders = found?.cylinders.takeIf { hand.engine != Engine.ELECTRIC },
            layout = found?.layout?.takeIf { hand.engine != Engine.ELECTRIC } ?: EngineLayout.UNKNOWN,
            tankLitres = found?.tankLitres,
            reserveLitres = found?.reserveLitres,
            odometerKm = odometerKm,
            make = make,
            model = model,
            year = year,
            maintenanceStopped = if (found?.twoStroke == true) listOf(MaintenanceTask.ENGINE_OIL) else emptyList(),
        ).withFirstReminders(found?.limits, service, now)
    }
}

/** The makes shown first, when the catalogue has them. */
private val COMMON_MAKES = listOf("BMW", "Ducati", "Honda", "Kawasaki", "KTM", "Moto Guzzi", "Suzuki", "Yamaha")

@Composable
fun AddBikePage(
    store: ProfileStore,
    rides: RideScreenState,
    step: AddBikeStep,
    detection: RideDetectionActions? = null,
    updates: BikeModelUpdates? = null,
    catalog: BikeCatalog? = bikeCatalog(updates, store.data.settings.autoBikeModels),
) {
    val answers = rides.newBike
    val change = { new: NewBike -> rides.newBike = new }
    val next = { to: AddBikeStep -> Dest.AddBike(to).let { if (rides.stack.lastOrNull() != it) rides.open(it) } }
    SubPage(stringResource(Res.string.add_title), onBack = { rides.back() }) {
        StepHeader(step.number)
        // Nothing to answer before the models are read: a bike made without them would lose the limits of its manual.
        if (catalog != null) when (step) {
            AddBikeStep.MODEL -> ModelStep(answers, catalog, change, next)
            AddBikeStep.BY_HAND -> ByHandStep(answers, catalog, change, next)
            AddBikeStep.DISTANCE -> DistanceStep(answers, change, next)
            AddBikeStep.CARE -> CareStep(answers, catalog, store, rides, detection)
        }
    }
}

/** The models to choose from: the ones of the app, then the newer file when one has come. Null while they are read. */
@Composable
private fun bikeCatalog(updates: BikeModelUpdates?, auto: Boolean): BikeCatalog? {
    val builtIn by produceState(BikeModelsFile.shipped) { value = BikeModelsFile.builtIn() }
    LaunchedEffect(updates, auto) { if (auto) updates?.refresh() }
    val downloaded = updates?.downloaded
    return remember(builtIn, downloaded, auto) { builtIn?.let { BikeModelsFile.newest(it, downloaded, auto) } }
}

@Composable
private fun StepHeader(number: Int) {
    val said = stringResource(Res.string.add_step, number)
    Text(said, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    LinearProgressIndicator(progress = { number / 3f }, modifier = Modifier.fillMaxWidth().height(5.dp).semantics { contentDescription = said })
}

@Composable
private fun Question(text: String) =
    Text(text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun MainButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, shape = Radius.Control, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)) { Text(text) }
}

private enum class Picking { MAKE, MODEL, YEAR }

@Composable
private fun ModelStep(answers: NewBike, catalog: BikeCatalog, change: (NewBike) -> Unit, next: (AddBikeStep) -> Unit) {
    var picking by remember { mutableStateOf<Picking?>(null) }
    val found = answers.found(catalog)
    val choose = stringResource(Res.string.add_choose)
    Question(stringResource(Res.string.add_which))
    if (found == null) Hint(stringResource(Res.string.add_which_text))
    RowGroup {
        SettingRow(stringResource(Res.string.add_make), value = answers.make.ifEmpty { choose }, onClick = { picking = Picking.MAKE })
        SettingDivider()
        SettingRow(
            stringResource(Res.string.add_model),
            value = answers.model.ifEmpty { if (answers.make.isEmpty()) stringResource(Res.string.add_first_make) else choose },
            enabled = answers.make.isNotEmpty(),
            onClick = { picking = Picking.MODEL },
        )
        SettingDivider()
        SettingRow(
            stringResource(Res.string.add_year),
            value = answers.year?.toString() ?: if (answers.model.isEmpty()) stringResource(Res.string.add_first_model) else choose,
            enabled = answers.model.isNotEmpty(),
            onClick = { picking = Picking.YEAR },
        )
    }
    // Only for a bike that is not in the list. What was found of it, the make or the model, stays.
    val byHand = { change(answers.copy(year = null, byHand = answers.byHand ?: NewBike.ByHand())); next(AddBikeStep.BY_HAND) }
    if (found == null) {
        OutlinedButton(onClick = byHand, shape = Radius.Control, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)) {
            Text(stringResource(Res.string.add_not_listed), textAlign = TextAlign.Center)
        }
    } else {
        SectionLabel(stringResource(Res.string.add_filled), Modifier.padding(start = 4.dp))
        Facts(found)
        NameField(answers.name ?: answers.model) { change(answers.copy(name = it)) }
    }
    MainButton(stringResource(Res.string.add_next), enabled = found != null && answers.title.isNotEmpty()) { next(AddBikeStep.DISTANCE) }

    when (picking) {
        Picking.MAKE -> PickSheet(stringResource(Res.string.add_make), catalog.makes, answers.make, onDismiss = { picking = null }, common = COMMON_MAKES.filter { it in catalog.makes }) { make ->
            picking = Picking.MODEL
            if (make != answers.make) change(answers.copy(make = make, model = "", year = null, name = null, byHand = null))
        }
        Picking.MODEL -> {
            val manual = stringResource(Res.string.add_has_limits)
            val suggested = stringResource(Res.string.add_suggested)
            PickSheet(
                answers.make, catalog.models(answers.make), answers.model, onDismiss = { picking = null },
                note = { if (catalog.hasLimits(answers.make, it)) manual else suggested },
                missing = { picking = null; change(answers.copy(model = "", year = null, name = null, byHand = NewBike.ByHand())); next(AddBikeStep.BY_HAND) },
            ) { model ->
                val years = catalog.years(answers.make, model)
                // One year only: nothing to choose.
                picking = if (years.size > 1) Picking.YEAR else null
                if (model != answers.model) change(answers.copy(model = model, year = years.singleOrNull(), name = null, byHand = null))
                else if (answers.year == null) change(answers.copy(year = years.singleOrNull()))
            }
        }
        Picking.YEAR -> PickSheet(
            stringResource(Res.string.add_year), catalog.years(answers.make, answers.model).map { it.toString() }, answers.year?.toString().orEmpty(),
            onDismiss = { picking = null },
        ) { year ->
            picking = null
            change(answers.copy(year = year.toInt()))
        }
        null -> Unit
    }
}

/** One of a list, in a sheet: the most common first, a search when the list is long. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PickSheet(
    title: String,
    options: List<String>,
    chosen: String,
    onDismiss: () -> Unit,
    common: List<String> = emptyList(),
    note: @Composable (String) -> String? = { null },
    missing: (() -> Unit)? = null,
    onPick: (String) -> Unit,
) = LimitSheet(onDismiss) { PickList(title, options, chosen, common, note, missing, onPick) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PickList(
    title: String,
    options: List<String>,
    chosen: String,
    common: List<String>,
    note: @Composable (String) -> String?,
    missing: (() -> Unit)?,
    onPick: (String) -> Unit,
) {
    var search by remember(title) { mutableStateOf("") }
    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
    if (options.size > SEARCH_FROM) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it.take(40) },
            label = { Text(stringResource(Res.string.add_search)) },
            leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    // With few of them the list itself is short enough.
    if (search.isBlank() && common.isNotEmpty() && options.size > SEARCH_FROM) {
        SectionLabel(stringResource(Res.string.add_common), Modifier.padding(start = 4.dp))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 2) {
            common.forEach { PickTile(it, it == chosen, Modifier.weight(1f)) { onPick(it) } }
        }
        SectionLabel(stringResource(Res.string.add_all), Modifier.padding(start = 4.dp))
    }
    val shown = options.filter { it.contains(search.trim(), ignoreCase = true) }
    if (shown.isNotEmpty()) RowGroup {
        shown.forEachIndexed { i, option ->
            if (i > 0) SettingDivider()
            Row(
                Modifier.fillMaxWidth().selectable(option == chosen, role = Role.RadioButton) { onPick(option) }
                    .heightIn(min = Touch.Glove).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(option, style = MaterialTheme.typography.bodyLarge, fontWeight = if (option == chosen) FontWeight.Bold else null)
                    note(option)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                if (option == chosen) Icon(AppIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
    if (missing != null) OutlinedButton(onClick = missing, shape = Radius.Control, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)) {
        Text(stringResource(Res.string.add_no_model), textAlign = TextAlign.Center)
    }
}

private const val SEARCH_FROM = 8

@Composable
private fun PickTile(text: String, chosen: Boolean, modifier: Modifier = Modifier, picture: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = Radius.Control,
        border = if (chosen) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.heightIn(min = Touch.Glove).semantics { selected = chosen },
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
            picture?.invoke()
            Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Facts(found: BikeModel) {
    val fuel = LocalFuelUnits.current
    fun litres(l: Double) = "${decimalText(fuel.tankFromLitres(l))} ${fuel.tankSymbol}"
    val electric = found.engine == Engine.ELECTRIC
    RowGroup {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val facts = listOfNotNull(
                stringResource(Res.string.bike_type) to bikeTypeText(found.type),
                stringResource(Res.string.bike_engine) to if (electric) engineText(found.engine) else "${found.cc} cc",
                (stringResource(Res.string.bike_cylinders) to found.cylinders.toString()).takeIf { !electric },
                stringResource(Res.string.maintenance_drive) to driveText(found.finalDrive),
                (stringResource(Res.string.maintenance_cooling) to stringResource(
                    if (found.cooling == Cooling.AIR) Res.string.maintenance_air else Res.string.maintenance_liquid,
                )).takeIf { !electric },
                found.tankLitres?.let { tank ->
                    stringResource(Res.string.bike_tank) to
                        (found.reserveLitres?.let { stringResource(Res.string.add_tank, litres(tank), litres(it)) } ?: litres(tank))
                },
            )
            FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = 2, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                facts.forEach { (what, value) ->
                    Column(Modifier.weight(1f).widthIn(min = 120.dp)) {
                        Text(what, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(value, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun driveText(drive: FinalDrive): String = stringResource(when (drive) {
    FinalDrive.CHAIN -> Res.string.add_chain
    FinalDrive.BELT -> Res.string.add_belt
    FinalDrive.SHAFT -> Res.string.add_shaft
    else -> Res.string.maintenance_unknown
})

@Composable
private fun NameField(name: String, onName: (String) -> Unit) {
    OutlinedTextField(
        value = name,
        onValueChange = { onName(it.take(60)) },
        label = { Text(stringResource(Res.string.add_call)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ByHandStep(answers: NewBike, catalog: BikeCatalog, change: (NewBike) -> Unit, next: (AddBikeStep) -> Unit) {
    val hand = answers.byHand ?: NewBike.ByHand()
    fun set(new: NewBike.ByHand) = change(answers.copy(byHand = new))
    Question(stringResource(Res.string.add_which))
    NameField(answers.name ?: answers.model) { change(answers.copy(name = it)) }
    RowGroup {
        ChoiceSettingRow(stringResource(Res.string.bike_type), BikeType.entries.map { bikeTypeText(it) }, BikeType.entries.indexOf(hand.type)) {
            set(hand.copy(type = BikeType.entries[it]))
        }
        SettingDivider()
        ChoiceSettingRow(
            stringResource(Res.string.bike_engine), Engine.entries.map { engineText(it) }, Engine.entries.indexOf(hand.engine),
            note = if (hand.engine == Engine.UP_TO_150) stringResource(Res.string.bike_small_rule) else null,
        ) {
            val engine = Engine.entries[it]
            set(
                when {
                    engine == Engine.ELECTRIC -> hand.copy(engine = engine, finalDrive = FinalDrive.ELECTRIC, cooling = Cooling.ELECTRIC)
                    hand.engine == Engine.ELECTRIC -> hand.copy(engine = engine, finalDrive = FinalDrive.UNKNOWN, cooling = Cooling.UNKNOWN)
                    else -> hand.copy(engine = engine)
                },
            )
        }
        // The restricted zones have rules of their own for a 50 cc moped (#287).
        if (hand.engine == Engine.UP_TO_150) {
            SettingDivider()
            SettingRow(
                stringResource(Res.string.bike_moped),
                checked = hand.moped,
                onChecked = { set(hand.copy(moped = it)) },
                explanation = stringResource(Res.string.bike_moped_sub),
            )
        }
    }
    if (hand.engine != Engine.ELECTRIC) {
        SectionLabel(stringResource(Res.string.add_drive), Modifier.padding(start = 4.dp))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(FinalDrive.CHAIN, FinalDrive.BELT, FinalDrive.SHAFT).forEach { d ->
                PickTile(driveText(d), hand.finalDrive == d, Modifier.weight(1f).widthIn(min = 96.dp), picture = { DrivePicture(d) }) { set(hand.copy(finalDrive = d)) }
            }
        }
        SectionLabel(stringResource(Res.string.add_radiator), Modifier.padding(start = 4.dp))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Cooling.LIQUID to Res.string.add_yes, Cooling.AIR to Res.string.add_no, Cooling.UNKNOWN to Res.string.add_last_unknown).forEach { (c, text) ->
                PickTile(stringResource(text), hand.cooling == c, Modifier.weight(1f).widthIn(min = 96.dp)) { set(hand.copy(cooling = c)) }
            }
        }
        Hint(stringResource(Res.string.add_by_hand_text))
    }
    MainButton(stringResource(Res.string.add_next), enabled = answers.title.isNotEmpty()) { next(AddBikeStep.DISTANCE) }
}

/** The two wheels of a drive, joined by its chain, belt or shaft. */
@Composable
private fun DrivePicture(drive: FinalDrive) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(width = 64.dp, height = 36.dp)) {
        val u = size.width / 64f
        val line = Stroke(2.2f * u)
        drawCircle(ink, 11 * u, Offset(49 * u, 18 * u), style = line)
        if (drive == FinalDrive.SHAFT) {
            drawRect(ink, Offset(4 * u, 13 * u), Size(34 * u, 10 * u), style = line)
            for (x in listOf(12, 30)) drawLine(ink, Offset(x * u, 13 * u), Offset(x * u, 23 * u), 2.2f * u)
        } else {
            drawCircle(ink, 6 * u, Offset(15 * u, 18 * u), style = line)
            val links = if (drive == FinalDrive.CHAIN) PathEffect.dashPathEffect(floatArrayOf(4 * u, 3 * u)) else null
            val width = if (drive == FinalDrive.CHAIN) 2.2f * u else 3.4f * u
            drawLine(ink, Offset(15 * u, 12 * u), Offset(47 * u, 7 * u), width, pathEffect = links)
            drawLine(ink, Offset(15 * u, 24 * u), Offset(47 * u, 29 * u), width, pathEffect = links)
        }
    }
}

@Composable
private fun DistanceField(label: String, value: String, error: String? = null, onChange: (String) -> Unit) {
    val units = LocalUnits.current
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter(Char::isDigit).take(7)) },
        suffix = { Text(units.symbol) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        textStyle = MaterialTheme.typography.headlineSmall,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
    )
}

@Composable
private fun DistanceStep(answers: NewBike, change: (NewBike) -> Unit, next: (AddBikeStep) -> Unit) {
    val question = stringResource(Res.string.add_km)
    val lastQuestion = stringResource(Res.string.add_last)
    Question(question)
    DistanceField(question, answers.odometer) { change(answers.copy(odometer = it)) }
    Hint(stringResource(Res.string.add_km_text))
    Text(lastQuestion, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
    RowGroup {
        Column(Modifier.padding(vertical = 8.dp)) {
            listOf(NewBike.Last.AT to Res.string.add_last_at, NewBike.Last.NEVER to Res.string.add_last_never, NewBike.Last.UNKNOWN to Res.string.add_last_unknown).forEach { (choice, text) ->
                Row(
                    Modifier.fillMaxWidth().selectable(answers.last == choice, role = Role.RadioButton) { change(answers.copy(last = choice)) }
                        .heightIn(min = Touch.Glove).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(selected = answers.last == choice, onClick = null)
                    Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
                }
                if (choice == NewBike.Last.AT && answers.last == choice) {
                    Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                        val wrong = if (answers.lastAt.isNotEmpty() && answers.lastFits == false) stringResource(Res.string.add_last_wrong) else null
                        DistanceField(lastQuestion, answers.lastAt, wrong) { change(answers.copy(lastAt = it)) }
                    }
                }
            }
        }
    }
    MainButton(stringResource(Res.string.add_next), enabled = answers.lastFits != false) { next(AddBikeStep.CARE) }
}

/** What the bike will be reminded of, and Save. */
@Composable
private fun CareStep(answers: NewBike, catalog: BikeCatalog, store: ProfileStore, rides: RideScreenState, detection: RideDetectionActions?) {
    val units = LocalUnits.current
    val now = remember { store.time() }
    val bike = remember(answers, units, catalog) { answers.bike(catalog, units, now) }
    val source = answers.found(catalog)?.limits?.takeIf { bike.serviceJobs != null }
    var asking by remember { mutableStateOf(false) }
    var thenLimits by remember { mutableStateOf(false) }
    // Once only: a second tap lands here while the page slides out.
    val saveWith = saved@{ count: Boolean ->
        if (rides.stack.none { it is Dest.AddBike }) return@saved
        val isDefault = store.data.bikes.isEmpty()
        val id = ProfileData.newId()
        store.update { it.saveBike(bike.copy(id = id, odometerFromRides = count), isDefault) }
        // A new default bike that counts its rides starts the background count (consent was asked before).
        if (count && isDefault) detection?.odometerChanged(true)
        rides.stack = rides.stack.filterNot { it is Dest.AddBike }
        if (thenLimits) rides.open(Dest.MaintenanceList(id))
    }
    Question(stringResource(Res.string.add_care))
    val rules = bike.followedRules
    val service = rules.firstOrNull { it.task == MaintenanceTask.GENERAL_SERVICE }
    val jobs = bike.serviceJobs
    if (service != null) RowGroup {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(Res.string.add_service), style = MaterialTheme.typography.titleLarge)
            Text(ruleIntervalText(service, units), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            service.everyKm?.let { Text(stringResource(Res.string.add_service_next, kmText((service.lastKm ?: 0) + it, units)), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        jobs?.forEach { SettingDivider(); CareRow(jobName(it.job), everyServiceText(it.every)) }
    }
    val others = rules.filter { it.task != MaintenanceTask.GENERAL_SERVICE }
    if (others.isNotEmpty()) RowGroup {
        others.forEachIndexed { i, rule ->
            if (i > 0) SettingDivider()
            // The manual says nothing of it: not to be taken for a figure of the manufacturer.
            val note = if (source != null && rule.source != IntervalSource.MANUAL) stringResource(Res.string.add_suggested_one) else null
            CareRow(maintenanceTaskName(rule.task), ruleIntervalText(rule, units), note)
        }
    }
    Hint(
        if (source == null) stringResource(Res.string.add_generic)
        else listOfNotNull(
            source.source.edition?.let { stringResource(Res.string.add_source, answers.make, it.take(4), source.source.page) }
                ?: stringResource(Res.string.add_source_undated, answers.make, source.source.page),
            if (source.halvedWhenHard) stringResource(Res.string.add_hard) else null,
        ).joinToString(" "),
    )
    val save = { limits: Boolean ->
        thenLimits = limits
        // The km of the rides are counted for it: that asks for the consent of the background detection.
        if (detection != null && OdometerConsent.needsAsking(turningOn = true, consented = detection.consented)) asking = true
        else saveWith(NewBikeOdometer.initial(null))
    }
    MainButton(stringResource(Res.string.add_save)) { save(false) }
    TextButton(onClick = { save(true) }, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)) { Text(stringResource(Res.string.add_change_later)) }
    if (asking) OdometerConsentDialog(
        onConfirm = { asking = false; saveWith(NewBikeOdometer.saved(wanted = true, consented = false, consentGiven = true)) },
        onDismiss = { asking = false; saveWith(NewBikeOdometer.saved(wanted = true, consented = false, consentGiven = false)) },
    )
}

@Composable
private fun CareRow(what: String, how: String, note: String? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(what, style = MaterialTheme.typography.bodyLarge)
            note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Text(how, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}
