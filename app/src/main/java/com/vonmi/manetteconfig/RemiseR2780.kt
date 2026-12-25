package com.vonmi.manetteconfig

import android.content.Context

/** 7.8 : R2 dans FC 24. « Tout régler » (6.4) effaçait ses deux boutons, ou l'arrêt automatique enlevait R1 : une seule fois, ils reviennent. */
internal object RemiseR2 {
    val FACES = listOf("P1" to "Rond", "P2" to "Croix", "P3" to "Carré", "P4" to "Triangle")
    /** Les règles à écrire : celles du joueur si elles ne servent qu'avec R1, les quatre palettes s'il n'y a rien ; null : ne pas y toucher (fonction pure, testée). */
    fun regles(actuelles: List<RegleL2>, tenu: Int, codes: Map<String, Int>, actions: Map<String, Int>): List<RegleL2>? { if (tenu > 0) return null; val f = FACES.mapNotNull { actions[it.second] }; if (f.size < 4) return null
        if (actuelles.isNotEmpty()) return actuelles.takeIf { l -> l.all { it.action in f } }
        return FACES.mapNotNull { (k, b) -> codes[k]?.let { RegleL2(it, actions.getValue(b)) } }.takeIf { it.size == 4 } }
}
internal fun MainActivity.remettreR2Fc() { val p = getSharedPreferences("etat", Context.MODE_PRIVATE); if (p.contains("r2Fc780")) return; val r1 = stdCode("R1") ?: return; val n = RemiseR2.regles(reglesDuJeu(1, "fc24"), p.getInt(cleTenu(1, "fc24"), 0), physMap(), nomsBoutons())
    val e = p.edit().putBoolean("r2Fc780", true); if (n != null) e.putString(cleRegles(1, "fc24"), ToucheL2.ecrireTout(n)).putInt(cleTenu(1, "fc24"), r1); e.apply()
    noterJournal("Boutons", "R2 dans FC 24", if (n == null) "déjà réglée, rien changé" else "deux boutons remis : R1 + " + n.joinToString(", ") { outName(it.action) }, false) }
