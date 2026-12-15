package com.vonmi.manetteconfig

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class Curve(val label: String) {
    LINEAR("Linéaire"),
    DYNAMIC("Dynamique"),
    EXPO("Exponentielle"),
    SMOOTH("Douce"),
    AGGRESSIVE("Agressive"),
    SINUSOIDAL("Sinusoïdale"),
    LOGARITHMIC("Logarithmique"),
    STEPPED("Par paliers"),
    // Essais : formes non publiées par Coda, choisies pour tester. Ne pas considérer comme identiques.
    ENHANCED("Enhanced"),
    ENHANCED_PLUS("Enhanced +"),
    ENHANCED_PRO("Enhanced Pro"),
    CODA("Coda"),
    XBOX_DELAYED("Xbox Delayed"),
    XBOX_INSTANT("Xbox Instant"),
    // Ajoutées en fin de liste : l'ordre sert de numéro enregistré, ne pas réordonner.
    QUARTIQUE("Quartique"),
    RACINE_CUBIQUE("Racine cubique"),
    SMOOTHERSTEP("Smootherstep"),
    // Essais 3.273 : quart de cercle, hyperbole et caténaire (formes d'essai, à valider sur la manette).
    QUART_CERCLE("Quart de cercle"),
    HYPERBOLE("Hyperbole"),
    CATENAIRE("Caténaire"),
    // Essais 3.276 : sigmoïde logistique, Rayleigh et Gauss cumulée, normalisées de 0 à 1.
    LOGISTIQUE("Logistique"),
    RAYLEIGH("Rayleigh"),
    GAUSS_CUMULEE("Gauss cumulée");

    fun apply(x: Float): Float = when (this) {
        LINEAR -> x
        DYNAMIC -> x * x * (3f - 2f * x)
        EXPO -> x * x
        SMOOTH -> x * x * x
        AGGRESSIVE -> sqrt(x)
        SINUSOIDAL -> sin(x * PI.toFloat() / 2f)
        LOGARITHMIC -> ln(1f + LOG_K * x) / ln(1f + LOG_K)
        STEPPED -> floor(x * STEPS) / STEPS
        ENHANCED -> x * sqrt(x)
        ENHANCED_PLUS -> x * x * sqrt(x)
        ENHANCED_PRO -> 0.5f * x + 0.5f * x.toDouble().pow(2.5).toFloat()
        CODA -> 0.5f * x + 0.5f * x * x * (3f - 2f * x)
        XBOX_DELAYED -> x.toDouble().pow(1.8).toFloat()
        XBOX_INSTANT -> minOf(1f, x * 1.5f)
        QUARTIQUE -> x * x * x * x
        RACINE_CUBIQUE -> x.toDouble().pow(1.0 / 3.0).toFloat()
        SMOOTHERSTEP -> x * x * x * (x * (6f * x - 15f) + 10f)
        QUART_CERCLE -> 1f - sqrt(1f - x * x)
        HYPERBOLE -> 1.5f * x / (x + 0.5f)
        CATENAIRE -> (cosh(2.0 * x.toDouble()) - 1.0).toFloat() / 2.7622f
        LOGISTIQUE -> (1f / (1f + exp(-8f * (x - 0.5f))) - 0.0179862f) / 0.9640276f
        RAYLEIGH -> (1f - exp(-2f * x * x)) / 0.8646647f
        GAUSS_CUMULEE -> erfApprox(x / (0.3f * sqrt(2f))) / erfApprox(1f / (0.3f * sqrt(2f)))
    }

    private companion object {
        /** Fonction d'erreur (approximation d'Abramowitz et Stegun, précision ~1e-7). */
        fun erfApprox(z: Float): Float {
            val t = 1.0 / (1.0 + 0.3275911 * kotlin.math.abs(z))
            val poly = t * (0.254829592 + t * (-0.284496736 + t * (1.421413741 + t * (-1.453152027 + t * 1.061405429))))
            val r = (1.0 - poly * exp(-(z * z).toDouble())).toFloat()
            return if (z < 0f) -r else r
        }
        const val LOG_K = 9f
        const val STEPS = 5f
    }
}

enum class TriggerMode(val label: String) {
    FULL("Course complète"),
    SHORT("Course courte (comme gâchette bloquée)"),
    HAIR("Déclenchement instantané");
}

/** Palettes et boutons supplémentaires de la manette. */
val PADDLES = linkedMapOf(
    "P1" to "Palette 1 (arrière gauche ext.)",
    "P2" to "Palette 2 (arrière gauche int.)",
    "P3" to "Palette 3 (arrière droite int.)",
    "P4" to "Palette 4 (arrière droite ext.)",
    "SAXL" to "SAX gauche",
    "SAXR" to "SAX droit",
    "G1" to "Touche G1",
    "G2" to "Touche G2"
)

val TARGETS = listOf(
    "Aucune", "Croix", "Rond", "Carré", "Triangle",
    "L1", "R1", "L2", "R2", "L3", "R3",
    "Haut", "Bas", "Gauche", "Droite", "Options", "Create"
)

data class Profile(
    var name: String,
    var leftDeadzone: Int = 8,
    var rightDeadzone: Int = 8,
    var leftAxial: Boolean = false,
    var rightAxial: Boolean = false,
    var leftPenta: Boolean = false,
    var rightPenta: Boolean = false,
    var leftSensitivity: Int = 100,
    var rightSensitivity: Int = 100,
    var leftCurve: Curve = Curve.LINEAR,
    var rightCurve: Curve = Curve.LINEAR,
    var invertLeftY: Boolean = false,
    var invertRightY: Boolean = false,
    var l2Mode: TriggerMode = TriggerMode.FULL,
    var r2Mode: TriggerMode = TriggerMode.FULL,
    var l2Threshold: Int = 5,
    var r2Threshold: Int = 5,
    var vibration: Int = 100,
    val paddles: MutableMap<String, String> = PADDLES.keys.associateWith { "Aucune" }.toMutableMap()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("leftDeadzone", leftDeadzone); put("rightDeadzone", rightDeadzone)
        put("leftAxial", leftAxial); put("rightAxial", rightAxial)
        put("leftPenta", leftPenta); put("rightPenta", rightPenta)
        put("leftSensitivity", leftSensitivity); put("rightSensitivity", rightSensitivity)
        put("leftCurve", leftCurve.name); put("rightCurve", rightCurve.name)
        put("invertLeftY", invertLeftY); put("invertRightY", invertRightY)
        put("l2Mode", l2Mode.name); put("r2Mode", r2Mode.name)
        put("l2Threshold", l2Threshold); put("r2Threshold", r2Threshold)
        put("vibration", vibration)
        put("paddles", JSONObject(paddles.toMap()))
    }

    fun copyAs(newName: String): Profile = fromJson(toJson()).also { it.name = newName }

    companion object {
        fun fromJson(o: JSONObject): Profile {
            val p = Profile(o.optString("name", "Profil"))
            p.leftDeadzone = o.optInt("leftDeadzone", 8)
            p.rightDeadzone = o.optInt("rightDeadzone", 8)
            p.leftAxial = o.optBoolean("leftAxial", false); p.rightAxial = o.optBoolean("rightAxial", false)
            p.leftPenta = o.optBoolean("leftPenta", false); p.rightPenta = o.optBoolean("rightPenta", false)
            p.leftSensitivity = o.optInt("leftSensitivity", 100)
            p.rightSensitivity = o.optInt("rightSensitivity", 100)
            p.leftCurve = enumOr(o.optString("leftCurve"), Curve.LINEAR)
            p.rightCurve = enumOr(o.optString("rightCurve"), Curve.LINEAR)
            p.invertLeftY = o.optBoolean("invertLeftY")
            p.invertRightY = o.optBoolean("invertRightY")
            p.l2Mode = enumOr(o.optString("l2Mode"), TriggerMode.FULL)
            p.r2Mode = enumOr(o.optString("r2Mode"), TriggerMode.FULL)
            p.l2Threshold = o.optInt("l2Threshold", 5)
            p.r2Threshold = o.optInt("r2Threshold", 5)
            p.vibration = o.optInt("vibration", 100)
            o.optJSONObject("paddles")?.let { pj ->
                for (k in PADDLES.keys) {
                    val v = pj.optString(k, "Aucune")
                    p.paddles[k] = if (v in TARGETS) v else "Aucune"
                }
            }
            return p
        }

        private inline fun <reified T : Enum<T>> enumOr(name: String, def: T): T =
            enumValues<T>().firstOrNull { it.name == name } ?: def
    }
}

/** Calcul de la sortie d'un joystick selon zone morte / courbe / sensibilité. */
fun processStick(x: Float, y: Float, deadzonePct: Int, sensPct: Int, curve: Curve, invertY: Boolean): Pair<Float, Float> {
    val yy = if (invertY) -y else y
    val mag = hypot(x, yy).coerceAtMost(1f)
    val dz = deadzonePct / 100f
    if (mag <= dz || mag == 0f) return 0f to 0f
    val n = ((mag - dz) / (1f - dz)).coerceIn(0f, 1f)
    val out = (curve.apply(n) * sensPct / 100f).coerceIn(0f, 1f)
    return (x / mag * out) to (yy / mag * out)
}

/** Zone morte axiale : chaque axe est traité séparément (haut-bas, gauche-droite). Ne passe pas par la manette, seulement par le calcul de l'appli. */
fun axialDeadzone(v: Float, deadzonePct: Int): Float {
    val dz = deadzonePct / 100f
    val a = kotlin.math.abs(v)
    if (a <= dz) return 0f
    val n = ((a - dz) / (1f - dz)).coerceIn(0f, 1f)
    return if (v < 0f) -n else n
}

/** Stick avec zone morte axiale, puis courbe radiale. */
fun processStickAxial(x: Float, y: Float, deadzonePct: Int, sensPct: Int, curve: Curve, invertY: Boolean): Pair<Float, Float> {
    val yy = if (invertY) -y else y
    val ax = axialDeadzone(x, deadzonePct)
    val ay = axialDeadzone(yy, deadzonePct)
    val mag = hypot(ax, ay).coerceAtMost(1f)
    if (mag == 0f) return 0f to 0f
    val out = (curve.apply(mag) * sensPct / 100f).coerceIn(0f, 1f)
    return (ax / mag * out) to (ay / mag * out)
}

/** Zone morte en forme de pentagone (sommets à la distance de la zone morte). Calcul de l'appli seulement. */
fun processStickPenta(x: Float, y: Float, deadzonePct: Int, sensPct: Int, curve: Curve, invertY: Boolean): Pair<Float, Float> {
    val yy = if (invertY) -y else y
    val mag = hypot(x, yy).coerceAtMost(1f)
    if (mag == 0f) return 0f to 0f
    val dz = deadzonePct / 100f
    val theta = atan2(yy, x).toDouble()
    val step = 2.0 * PI / 5.0
    val tm = ((theta % step) + step) % step
    val t = tm - step / 2.0
    // Distance du bord du pentagone dans cette direction : au milieu d'un côté, plus près que le sommet
    val bord = (dz * kotlin.math.cos(PI / 5.0) / kotlin.math.cos(t)).toFloat()
    if (mag <= bord) return 0f to 0f
    val n = ((mag - bord) / (1f - bord)).coerceIn(0f, 1f)
    val out = (curve.apply(n) * sensPct / 100f).coerceIn(0f, 1f)
    return (cos(theta).toFloat() * out) to (kotlin.math.sin(theta).toFloat() * out)
}

fun curveValue(n: Float, deadzonePct: Int, sensPct: Int, curve: Curve): Float {
    val dz = deadzonePct / 100f
    if (n <= dz) return 0f
    val v = ((n - dz) / (1f - dz)).coerceIn(0f, 1f)
    return (curve.apply(v) * sensPct / 100f).coerceIn(0f, 1f)
}

fun processTrigger(v: Float, mode: TriggerMode, thresholdPct: Int): Float {
    val t = thresholdPct / 100f
    if (v <= t) return 0f
    return when (mode) {
        TriggerMode.FULL -> ((v - t) / (1f - t)).coerceIn(0f, 1f)
        TriggerMode.SHORT -> ((v - t) / (0.5f - t).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
        TriggerMode.HAIR -> 1f
    }
}

/** Préréglages par type de jeu. */
fun presets(): List<Profile> = listOf(
    Profile("FPS (Call of Duty, Battlefield)",
        leftDeadzone = 5, rightDeadzone = 4, rightSensitivity = 110,
        leftCurve = Curve.LINEAR, rightCurve = Curve.DYNAMIC,
        l2Mode = TriggerMode.SHORT, r2Mode = TriggerMode.HAIR, r2Threshold = 3
    ).apply {
        paddles["P1"] = "Croix"; paddles["P2"] = "Rond"; paddles["P3"] = "Carré"; paddles["P4"] = "R3"
    },
    Profile("Battle Royale (Fortnite, Warzone)",
        leftDeadzone = 6, rightDeadzone = 5, rightSensitivity = 105,
        rightCurve = Curve.EXPO, l2Mode = TriggerMode.SHORT, r2Mode = TriggerMode.SHORT
    ).apply {
        paddles["P1"] = "Croix"; paddles["P2"] = "Rond"; paddles["P3"] = "Triangle"; paddles["P4"] = "Carré"
    },
    Profile("Basket / Sport (NBA 2K, EA FC)",
        leftDeadzone = 10, rightDeadzone = 10,
        leftCurve = Curve.LINEAR, rightCurve = Curve.LINEAR
    ).apply {
        paddles["P1"] = "Carré"; paddles["P2"] = "Croix"; paddles["P3"] = "Rond"; paddles["P4"] = "Triangle"
    },
    Profile("Course (Gran Turismo, F1)",
        leftDeadzone = 3, leftCurve = Curve.SMOOTH, leftSensitivity = 100,
        l2Threshold = 0, r2Threshold = 0, vibration = 80
    ).apply {
        paddles["P1"] = "L1"; paddles["P2"] = "Carré"; paddles["P3"] = "Rond"; paddles["P4"] = "R1"
    },
    Profile("Combat (Street Fighter, Tekken)",
        leftDeadzone = 12, leftCurve = Curve.AGGRESSIVE,
        l2Mode = TriggerMode.HAIR, r2Mode = TriggerMode.HAIR
    ).apply {
        paddles["P1"] = "L1"; paddles["P2"] = "L2"; paddles["P3"] = "R2"; paddles["P4"] = "R1"
    }
)

class ProfileStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("profiles", Context.MODE_PRIVATE)
    val profiles = mutableListOf<Profile>()
    var activeIndex = 0

    init {
        val raw = prefs.getString("list", null)
        if (raw != null) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) profiles.add(Profile.fromJson(arr.getJSONObject(i)))
            } catch (_: Exception) { }
        }
        if (profiles.isEmpty()) profiles.add(Profile("Profil 1"))
        activeIndex = prefs.getInt("active", 0).coerceIn(0, profiles.size - 1)
    }

    val active: Profile get() = profiles[activeIndex]

    fun save() {
        val arr = JSONArray()
        profiles.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("list", arr.toString()).putInt("active", activeIndex).apply()
    }
}
