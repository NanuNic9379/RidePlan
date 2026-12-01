package io.github.nanunic9379.rideplan.log

import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The validation bench of the lean analysis on recordings (#296 A6). How to use it:
 * docs/handbook/lean-validation.md.
 *
 * Every `<name>.rec` in the fixtures folder is analysed again and compared with `<name>.expected.json`
 * (status, curve count, sides in order, each curve's start and max lean within the tolerances in
 * that file). A `<name>.reference.csv` next to it (see [LeanReference]) is compared too and its
 * report printed.
 *
 * Gradle properties, forwarded as system properties by shared/build.gradle.kts:
 * - `-PleanFixtures.regenerate=true`: writes every expected file from today's analysis instead of
 *   checking it. Never done without the flag; a missing expected file fails.
 * - `-PleanFixtures.import=<path to last-ride.rec>` and `-PleanFixtures.name=<name>`: anonymizes the
 *   recording ([RecordingAnonymizer]) and adds it as `<name>.rec`.
 * - `-PleanFixtures.synthetic=true`: writes the synthetic fixture again from [RideSimulation].
 */
class LeanFixtureBenchTest {
    private val dir = File(System.getProperty("rideplan.leanFixtures") ?: "src/androidHostTest/fixtures/lean")
    private fun flag(name: String): String? = System.getProperty("rideplan.leanFixtures.$name")?.takeIf { it.isNotBlank() }
    private val regenerate = flag("regenerate")?.toBoolean() == true

    @Test
    fun everyFixtureGivesItsExpectedResults() {
        val recordings = dir.listFiles { f -> f.isFile && f.name.endsWith(".rec") }.orEmpty().sortedBy { it.name }
        if (recordings.isEmpty()) {
            println("Lean bench: no fixtures in ${dir.absolutePath}, nothing to check.")
            return
        }
        val failures = ArrayList<String>()
        for (rec in recordings) {
            val name = rec.name.removeSuffix(".rec")
            val data = RecordingCodec.decode(rec.readBytes())
            if (data == null) { failures += "$name: not a recording file"; continue }
            val result = LeanAnalysis.analyze(data.motion, data.fixes)
            val summary = result.summary
            val sidecar = File(dir, "$name.expected.json")
            val previous = sidecar.takeIf { it.exists() }?.let { LeanExpectation.json.decodeFromString(LeanExpectation.serializer(), it.readText()) }
            println("Lean bench: $name: ${summary.status}, ${summary.curves.size} curves, sides ${summary.curves.joinToString("") { if (it.right) "R" else "L" }}, max lean ${summary.curves.map { it.maxLean }}")
            if (regenerate) {
                sidecar.writeText(LeanExpectation.json.encodeToString(LeanExpectation.serializer(), LeanExpectation.of(summary, previous)) + "\n")
                println("Lean bench: $name: wrote ${sidecar.name}")
            } else if (previous == null) {
                failures += "$name: no ${sidecar.name}; write it with -PleanFixtures.regenerate=true and review it before committing"
                continue
            } else {
                LeanBench.compare(previous, summary).forEach { failures += "$name: $it" }
            }
            val csv = File(dir, "$name.reference.csv")
            if (csv.exists() && data.fixes.isNotEmpty()) {
                val reference = LeanReference.parse(csv.readText())
                val report = LeanReference.compare(summary, reference)
                println("Lean bench: $name against ${csv.name}:\n$report")
                LeanReference.bestOffsetS(result, data.fixes.first().timeMs, reference)?.let { off ->
                    if (kotlin.math.abs(off) >= 0.5) println("Lean bench: $name: the reference lines up best shifted by $off s; check its time zero")
                }
                val min = previous?.referenceMinWithin
                val share = report.withinShare
                if (!regenerate && min != null && (share == null || share < min)) {
                    failures += "$name: ${share?.let { "${(it * 100).toInt()} %" } ?: "no"} curves within ±${LeanReference.WITHIN_DEG.toInt()}° of the reference, expected at least ${(min * 100).toInt()} %"
                }
            }
        }
        if (failures.isNotEmpty()) fail("Lean bench:\n" + failures.joinToString("\n"))
    }

    /** `-PleanFixtures.import=<last-ride.rec> -PleanFixtures.name=<name>`; does nothing without them. */
    @Test
    fun importARecording() {
        val path = flag("import") ?: return
        val name = assertNotNull(flag("name"), "give the fixture a name: -PleanFixtures.name=<name>")
        require(Regex("[a-z0-9][a-z0-9-]*").matches(name)) { "fixture name: lower case letters, digits and dashes" }
        val source = File(path)
        assertTrue(source.isFile, "no file $path")
        val data = assertNotNull(RecordingCodec.decode(source.readBytes()), "$path is not a RidePlan recording")
        val target = File(dir, "$name.rec")
        assertTrue(!target.exists(), "${target.absolutePath} exists already; pick another name or delete it")
        dir.mkdirs()
        target.writeBytes(RecordingCodec.encode(RecordingAnonymizer.anonymize(data)))
        println(
            "Lean bench: anonymized ${data.fixes.size} fixes and ${data.motion.size} samples" +
                (if (data.complete) "" else " (the file was cut short)") + " into ${target.absolutePath}." +
                " Now write its expected results with -PleanFixtures.regenerate=true and review them.",
        )
    }

    /** `-PleanFixtures.synthetic=true`: the synthetic fixture and its reference, from [RideSimulation]. */
    @Test
    fun writeTheSyntheticFixture() {
        if (flag("synthetic")?.toBoolean() != true) return
        dir.mkdirs()
        val sim = RideSimulation.simulate(11)
        val data = RecordingAnonymizer.anonymize(RecordedData(sim.fixes, sim.samples, complete = true), Random(296))
        File(dir, "$SYNTHETIC.rec").writeBytes(RecordingCodec.encode(data))
        // The true lean at 10 Hz from the first fix: what a perfect datalogger would give.
        val csv = buildString {
            appendLine("# The simulated ride's true lean (RideSimulation), 10 Hz, seconds from the first GPS fix.")
            appendLine("time_s,lean_deg")
            for (k in 0..(RideSimulation.total * 10).toInt()) {
                val t = k / 10.0
                appendLine("$t,${(RideSimulation.trueLeanDeg(t) * 100).toLong() / 100.0}")
            }
        }
        File(dir, "$SYNTHETIC.reference.csv").writeText(csv)
        println("Lean bench: wrote $SYNTHETIC into ${dir.absolutePath}")
    }

    private companion object {
        const val SYNTHETIC = "synthetic-three-curves"
    }
}
