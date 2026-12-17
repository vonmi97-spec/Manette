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
        return Math.round(atLisseD(p, x.toDouble())).toInt().coerceIn(0, 100)
    }

    /** Comme [atLisse], sans arrondir et pour une entrée continue : sert à empiler des couches avant d'arrondir une seule fois. */
    fun atLisseD(p: List<Pair<Int, Int>>, x: Double): Double {
        if (p.size < 2) return p.firstOrNull()?.second?.toDouble() ?: 0.0
        if (x <= p.first().first) return p.first().second.toDouble()
        if (x >= p.last().first) return p.last().second.toDouble()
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
        return (2 * t3 - 3 * t2 + 1) * ys[i] + (t3 - 2 * t2 + t) * h * m[i] +
            (-2 * t3 + 3 * t2) * ys[i + 1] + (t3 - t2) * h * m[i + 1]
    }

    /** Comme [at], sans arrondir et pour une entrée continue (segments droits entre les points). */
    fun atD(p: List<Pair<Int, Int>>, x: Double): Double {
        if (p.size < 2) return p.firstOrNull()?.second?.toDouble() ?: 0.0
        if (x <= p.first().first) return p.first().second.toDouble()
        if (x >= p.last().first) return p.last().second.toDouble()
        val b = p.indexOfFirst { it.first >= x }.coerceAtLeast(1)
        val (x0, y0) = p[b - 1]
        val (x1, y1) = p[b]
        return if (x1 == x0) y1.toDouble() else y0 + (y1 - y0) * (x - x0) / (x1 - x0)
    }

    /** Courbe continue de plusieurs couches empilées : chaque couche (lissée ou en droites) s'applique à la sortie de la précédente. */
    fun courbeContinue(couches: List<List<Pair<Int, Int>>>, lisse: Boolean): (Double) -> Double = { x ->
        couches.fold(x) { v, c -> (if (lisse) atLisseD(c, v) else atD(c, v)).coerceIn(0.0, 100.0) }
    }

    /** Écart maximal, en points de %, entre la courbe [f] et les segments droits qui relient [pts] (ce que la manette fait vraiment). */
    fun ecartMax(f: (Double) -> Double, pts: List<Pair<Int, Int>>): Double =
        (0..100).maxOf { x -> Math.abs(atD(pts, x.toDouble()) - f(x.toDouble())) }

    /** Points d'entrée donnés, sorties lues sur la courbe [f] : extrémités à 0 et 100, sorties jamais décroissantes. */
    private fun echantillonner(f: (Double) -> Double, xs: List<Int>): List<Pair<Int, Int>> {
        var dernier = 0
        return xs.mapIndexed { i, x ->
            dernier = if (i == 0) 0 else if (i == xs.size - 1) 100 else maxOf(dernier, Math.round(f(x.toDouble())).toInt().coerceIn(0, 100))
            x to dernier
        }
    }

    /**
     * Les 11 entrées (0 et 100 compris) qui rapprochent le plus la manette de la courbe [f] une fois les points reliés par des droites.
     * On cherche d'abord le plus petit écart maximal possible avec 10 segments, puis, parmi les placements qui restent à 0,05 point de cet écart,
     * celui qui colle le mieux à la courbe (moindres carrés). Null si rien ne tient en 11 points.
     */
    private fun entreesOptimales(f: (Double) -> Double): List<Int>? {
        val v = DoubleArray(101) { f(it.toDouble()) }
        val y = IntArray(101) { Math.round(v[it]).toInt().coerceIn(0, 100) }
        y[0] = 0; y[100] = 100
        // Pour chaque segment possible i → j : pire écart avec la courbe, et somme des carrés des écarts
        val pire = Array(101) { DoubleArray(101) }
        val carres = Array(101) { DoubleArray(101) }
        for (i in 0 until 100) for (j in i + 1..100) {
            var m = 0.0
            var s = 0.0
            val dy = (y[j] - y[i]).toDouble()
            val h = (j - i).toDouble()
            for (x in i..j) {
                val e = y[i] + dy * (x - i) / h - v[x]
                val a = Math.abs(e)
                if (a > m) m = a
                s += e * e
            }
            pire[i][j] = m
            carres[i][j] = s
        }
        val inf = Double.MAX_VALUE
        // 1) plus petit pire écart possible avec 10 segments
        var avant = DoubleArray(101) { inf }
        avant[0] = 0.0
        for (k in 1..10) {
            val ici = DoubleArray(101) { inf }
            for (j in k..100) for (i in k - 1 until j) {
                if (avant[i] < inf) {
                    val c = maxOf(avant[i], pire[i][j])
                    if (c < ici[j]) ici[j] = c
                }
            }
            avant = ici
        }
        if (avant[100] >= inf) return null
        val limite = avant[100] + 0.05
        // 2) parmi les placements sous cette limite, le plus proche de la courbe en moyenne
        var cout = DoubleArray(101) { inf }
        cout[0] = 0.0
        val pred = Array(11) { IntArray(101) { -1 } }
        for (k in 1..10) {
            val ici = DoubleArray(101) { inf }
            for (j in k..100) for (i in k - 1 until j) {
                if (cout[i] < inf && pire[i][j] <= limite) {
                    val c = cout[i] + carres[i][j]
                    if (c < ici[j]) { ici[j] = c; pred[k][j] = i }
                }
            }
            cout = ici
        }
        if (cout[100] >= inf) return null
        val xs = ArrayList<Int>()
        var j = 100
        xs.add(j)
        for (k in 10 downTo 1) { j = pred[k][j]; if (j < 0) return null; xs.add(j) }
        xs.reverse()
        return xs.takeIf { l -> l.size == 11 && l.first() == 0 && l.zipWithNext().all { (a, b) -> b > a } }
    }

    /** Réglage « Placement automatique des points » (Réglages) : lu au démarrage de l'appli, actif par défaut. */
    @Volatile var placementAuto = true

    /**
     * 11 points pour la courbe continue [f] : ceux de [base] (tous les 10 %, comme avant), ou placés au mieux, plus serrés là où la courbe se plie.
     * Les points placés ne sont gardés que s'ils rapprochent la manette de la courbe d'au moins 0,2 point de % ; sinon [base] reste tel quel (de même si [base] ne va pas de 0 à 100).
     */
    fun adapter(f: (Double) -> Double, base: List<Pair<Int, Int>> = echantillonner(f, EVEN)): List<Pair<Int, Int>> {
        if (!placementAuto) return base
        // Une courbe qui ne part pas de 0 ou n'arrive pas à 100 (départ relevé, essai) garde ses points tels quels
        if (base.size != 11 || base.first() != 0 to 0 || base.last() != 100 to 100) return base
        val xs = entreesOptimales(f) ?: return base
        val adaptes = clean(echantillonner(f, xs)) ?: return base
        return if (ecartMax(f, adaptes) <= ecartMax(f, base) - 0.2) adaptes else base
    }

    /**
     * Courbe réglable « Doux ← → Raide » pour une intensité [t] (−1000 doux … +1000 départ raide, jusqu'à 39000) ; null si 0.
     * Raide : points déjà rapprochés au départ ; au-delà de 25000 le départ est relevé (les points restent alors tels quels).
     * Les points sont replacés sur la vraie courbe quand la manette la suit ainsi de plus près.
     */
    fun intensite(t: Int): List<Pair<Int, Int>>? = when {
        t > 0 -> {
            val decal = if (t > 25000) ((t - 25000) / 39000.0 * 50.0).toInt().coerceIn(0, 90) else 0
            val p = 1.0 + minOf(t, 25000) / 100.0 * 3.0
            val base = listOf(0, 1, 2, 3, 5, 8, 12, 20, 40, 70, 100).map { x ->
                x to maxOf(decal, Math.round(100.0 * (1.0 - Math.pow(1.0 - x / 100.0, p))).toInt().coerceIn(0, 100))
            }
            adapter({ x -> 100.0 * (1.0 - Math.pow(1.0 - x / 100.0, p)) }, base)
        }
        t < 0 -> {
            val p = 1.0 + (-t) / 100.0 * 1.5
            val base = EVEN.map { x -> x to (Math.pow(x / 100.0, p) * 100).toInt().coerceIn(0, 100) }
            adapter({ x -> 100.0 * Math.pow(x / 100.0, p) }, base)
        }
        else -> null
    }

    /** Comme [compose], avec interpolation lissée. */
    fun composeLisse(first: List<Pair<Int, Int>>, second: List<Pair<Int, Int>>) =
        first.map { (x, y) -> x to atLisse(second, y) }

    /** Comme [even], avec interpolation lissée. */
    fun evenLisse(p: List<Pair<Int, Int>>): List<Pair<Int, Int>> = EVEN.map { x -> x to atLisse(p, x) }

    /** Applique [second] à la sortie de [first]. */
    fun compose(first: List<Pair<Int, Int>>, second: List<Pair<Int, Int>>) =
        first.map { (x, y) -> x to at(second, y) }

    /** Remet les points tous les 10 % en gardant la forme de la courbe. */
    fun even(p: List<Pair<Int, Int>>): List<Pair<Int, Int>> = EVEN.map { x ->
        val b = p.indexOfFirst { it.first >= x }.coerceAtLeast(1)
        val (x0, y0) = p[b - 1]
        val (x1, y1) = p[b]
        x to Math.round(y0 + (y1 - y0) * (x - x0).toFloat() / (x1 - x0))
    }
}

