package com.vonmi.manetteconfig

/** Courbes de 11 points (entrée → sortie, en %) dont les positions d'entrée sont libres. */
object CurvePoints {
    val EVEN = (0..10).map { it * 10 }

    /** Extrémités fixées à 0 et 100, entrées strictement croissantes, sorties jamais décroissantes. */
    fun clean(p: List<Pair<Int, Int>>): List<Pair<Int, Int>>? {
        if (p.size != 11) return null
        var lastY = 0
        val out = p.mapIndexed { i, (x, y) ->
            lastY = if (i == 0) 0 else if (i == 10) 100 else y.coerceIn(lastY, 100)
            (if (i == 0) 0 else if (i == 10) 100 else x) to lastY
        }
        return out.takeIf { l -> l.zipWithNext().all { (a, b) -> b.first > a.first } }
    }

    /** Déplace le point [i] (1 à 9) sans qu'il dépasse ses voisins ; les autres sorties suivent si besoin. */
    fun move(p: List<Pair<Int, Int>>, i: Int, x: Int, y: Int): List<Pair<Int, Int>> {
        if (i !in 1..9) return p
        val nx = x.coerceIn(p[i - 1].first + 1, p[i + 1].first - 1)
        val ny = y.coerceIn(0, 100)
        return p.mapIndexed { k, (px, py) ->
            when {
                k == i -> nx to ny
                k == 0 || k == 10 -> px to py
                k < i -> px to minOf(py, ny)
                else -> px to maxOf(py, ny)
            }
        }
    }

    /** Gâchette qui monte linéairement et donne 100 % à [end] % de la course (1 à 100). */
    fun travel(end: Int): List<Pair<Int, Int>> {
        val e = end.coerceIn(1, 100)
        if (e == 100) return EVEN.map { it to it }
        // Sous 5 %, pas assez d'entrées entières avant e : un point par 1 %.
        if (e < 5) return (0..10).map { i -> (if (i == 10) 100 else i) to minOf(100, i * 100 / e) }
        return (0..10).map { i ->
            if (i <= 5) e * i / 5 to i * 20 else e + (100 - e) * (i - 5) / 5 to 100
        }
    }

    /** Fin de course du réglage « Gâchette longue », en % ; sert aussi à l'identifier. */
    const val LONGUE = 90

    /** Gâchette longue : 30 % dès le premier pour cent de course, puis montée jusqu'à 100 % à [LONGUE] %. */
    fun longue(): List<Pair<Int, Int>> = listOf(0 to 0, 1 to 30, 5 to 38, 10 to 45, 20 to 52, 30 to 60,
        45 to 70, 60 to 80, 75 to 90, LONGUE to 100, 100 to 100)

    /** Anneau de précision : réponse vive dès 2 % de course, 100 % à [end] % (60 à 90). */
    fun anneau(end: Int): List<Pair<Int, Int>> {
        fun x(part: Double) = Math.round(end * part).toInt()
        return listOf(0 to 0, 2 to 15, x(0.1) to 30, x(0.2) to 40, x(0.35) to 55, x(0.5) to 68,
            x(0.65) to 80, x(0.8) to 90, end to 100, (end + 100) / 2 to 100, 100 to 100)
    }

    /** Valeur qui identifie « Gâchette ultra longue » (ce n'est pas un pourcentage : 100 % est au fond). */
    const val ULTRA_LONGUE = 99

    /** Ultra longue : réaction dès 1 %, puis dosage sur toute la course, 100 % seulement tout au fond. */
    fun ultraLongue(): List<Pair<Int, Int>> = listOf(0 to 0, 1 to 30, 5 to 33, 10 to 37, 20 to 44, 30 to 51,
        45 to 62, 60 to 72, 75 to 83, 90 to 93, 100 to 100)

    /** Droite multipliée par [percent] % (même calcul que le curseur Sensibilité). */
    fun sensitivity(percent: Int): List<Pair<Int, Int>> = EVEN.map { x ->
        x to (if (x == 0) 0 else if (x == 100) 100 else (x * percent / 100).coerceIn(0, 100))
    }

    /** Stick lent : sortie en x puissance [expo], 100 % seulement à fond. */
    fun slow(expo: Double): List<Pair<Int, Int>> = EVEN.map { x ->
        x to (if (x == 0) 0 else maxOf(1, Math.round(100 * Math.pow(x / 100.0, expo)).toInt()))
    }

    /** Sortie de la courbe [p] pour une entrée [x], par interpolation. */
    fun at(p: List<Pair<Int, Int>>, x: Int): Int {
        val b = p.indexOfFirst { it.first >= x }.coerceAtLeast(1)
        val (x0, y0) = p[b - 1]
        val (x1, y1) = p[b]
        return Math.round(y0 + (y1 - y0) * (x - x0).toFloat() / (x1 - x0))
    }

    /** Sortie lissée pour une entrée [x] : courbe monotone (Fritsch-Carlson) qui passe par chaque point sans le dépasser. */
    fun atLisse(p: List<Pair<Int, Int>>, x: Int): Int {
        if (p.size < 2) return p.firstOrNull()?.second ?: 0
        if (x <= p.first().first) return p.first().second
        if (x >= p.last().first) return p.last().second
        val n = p.size
        val xs = DoubleArray(n) { p[it].first.toDouble() }
        val ys = DoubleArray(n) { p[it].second.toDouble() }
        val d = DoubleArray(n - 1) { (ys[it + 1] - ys[it]) / (xs[it + 1] - xs[it]) }
        val m = DoubleArray(n)
        m[0] = d[0]; m[n - 1] = d[n - 2]
        for (k in 1 until n - 1) m[k] = if (d[k - 1] * d[k] <= 0) 0.0 else (d[k - 1] + d[k]) / 2
        for (k in 0 until n - 1) {
            if (d[k] == 0.0) { m[k] = 0.0; m[k + 1] = 0.0 } else {
                val a = m[k] / d[k]; val b = m[k + 1] / d[k]; val s = a * a + b * b
                if (s > 9) { val t = 3 / Math.sqrt(s); m[k] = t * a * d[k]; m[k + 1] = t * b * d[k] }
            }
        }
        var i = 0
        while (i < n - 2 && x > xs[i + 1]) i++
        val h = xs[i + 1] - xs[i]
        val t = (x - xs[i]) / h
        val t2 = t * t; val t3 = t2 * t
        val y = (2 * t3 - 3 * t2 + 1) * ys[i] + (t3 - 2 * t2 + t) * h * m[i] +
            (-2 * t3 + 3 * t2) * ys[i + 1] + (t3 - t2) * h * m[i + 1]
        return Math.round(y).toInt().coerceIn(0, 100)
    }

    /** Comme [compose], avec interpolation lissée. */
    fun composeLisse(first: List<Pair<Int, Int>>, second: List<Pair<Int, Int>>) =
        first.map { (x, y) -> x to atLisse(second, y) }

    /** Comme [even], avec interpolation lissée. */
    fun evenLisse(p: List<Pair<Int, Int>>): List<Pair<Int, Int>> = EVEN.map { x -> x to atLisse(p, x) }

    /** Applique [second] à la sortie de [first]. */
    fun compose(first: List<Pair<Int, Int>>, second: List<Pair<Int, Int>>) =
        first.map { (x, y) -> x to at(second, y) }

    /** Courbe finale quand plusieurs modes sont actifs ; null si aucun ne l'est. */
    fun layered(ultra: Int?, vararg layers: List<Pair<Int, Int>>?): List<Pair<Int, Int>>? =
        if (ultra != null) travel(ultra) else layers.filterNotNull().reduceOrNull { a, b -> compose(a, b) }

    /** Remet les points tous les 10 % en gardant la forme de la courbe. */
    fun even(p: List<Pair<Int, Int>>): List<Pair<Int, Int>> = EVEN.map { x ->
        val b = p.indexOfFirst { it.first >= x }.coerceAtLeast(1)
        val (x0, y0) = p[b - 1]
        val (x1, y1) = p[b]
        x to Math.round(y0 + (y1 - y0) * (x - x0).toFloat() / (x1 - x0))
    }
}

/** Zones mortes quand plusieurs modes sont actifs : octet 1 = minimale, octet 3 = maximale. */
object Zones {
    private fun u(b: Byte) = b.toInt() and 0xFF

    /** [game] = (min, max) du jeu ; [height] = (min au plus, max) ; [assistMin] = min mesurée par l'assistant. */
    fun stick(base: ByteArray, game: Pair<Int, Int>?, height: Pair<Int, Int>?, boost: Int?, assistMin: Int?): ByteArray {
        val d = base.copyOf()
        if (d.size < 4) return d
        if (game != null) { d[1] = game.first.toByte(); d[3] = game.second.toByte() }
        if (height != null) { d[1] = minOf(u(d[1]), height.first).toByte(); d[3] = height.second.toByte() }
        if (boost != null) d[3] = (if (game != null || height != null) maxOf(u(d[3]), boost) else boost).toByte()
        if (assistMin != null) d[1] = assistMin.toByte()
        return d
    }

    fun trigger(base: ByteArray, game: Pair<Int, Int>?, boost: Int?): ByteArray {
        val d = base.copyOf()
        if (d.size < 4) return d
        if (game != null) { d[1] = game.first.toByte(); d[3] = game.second.toByte() }
        if (boost != null) d[3] = (if (game != null) maxOf(u(d[3]), boost) else boost).toByte()
        return d
    }
}

/** Choix des sticks et gâchettes d'un mode : « code:côté » (99 = stick, 101 = gâchette ; 0 = gauche). */
object Cotes {
    val TOUS = listOf("99:0", "99:1", "101:0", "101:1")

    /** Lit la liste mémorisée ; un code sans côté (ancien format) vaut pour les deux côtés. */
    fun lire(raw: String?): Set<String> = (raw ?: "").split(",").flatMap { e ->
        if (":" in e) listOf(e) else listOf("$e:0", "$e:1")
    }.filter { it in TOUS }.toSet()

    /** Ancien réglage du Boost : 0 = tout, 1 = sticks, 2 = gâchettes. */
    fun depuisCible(cible: Int): Set<String> = TOUS.filter {
        if (it.startsWith("99:")) cible != 2 else cible != 1
    }.toSet()
}
