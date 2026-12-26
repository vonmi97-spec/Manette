package com.vonmi.manetteconfig

import android.app.AlertDialog
import android.content.Context
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.LinearLayout
import android.widget.TextView

/**
 * 12.0 : tous les sous-menus de l'appli, au même endroit. Chaque choix est une carte : le nom en grand, l'explication dessous, une coche orange sur celui en place.
 * Un menu ouvert depuis un autre reçoit un bouton « Retour » qui rouvre le précédent. Le contenu et l'effet des choix ne changent pas.
 */
internal object Menus {
    /** Nom et explication d'une ligne : après un retour à la ligne, « — », deux espaces ou « : » (fonction pure, testée). */
    fun decouper(s: String): Pair<String, String> {
        fun a(sep: String, debut: Int = 0): Pair<String, String>? { val i = s.indexOf(sep); if (i !in 1..34) return null; val g = s.substring(0, i).trim(); val d = s.substring(i + sep.length - debut).trim(); return if (g.isEmpty() || d.isEmpty()) null else g to d }
        if ('\n' in s) return s.substringBefore('\n').trim() to s.substringAfter('\n').trim()
        return a(" — ") ?: a("  (", 1) ?: a(" : ") ?: (s to "")
    }
    /** Toute une liste ; si couper donnait plusieurs fois le même nom, les lignes restent entières (fonction pure, testée). */
    fun lignes(l: List<String>): List<Pair<String, String>> { val c = l.map { decouper(it) }; return if (c.map { it.first }.distinct().size == l.distinct().size) c else l.map { if ('\n' in it) decouper(it) else it to "" } }
    /** Menu dont un choix est en train de s'ouvrir. */
    internal var ouvreur: MenuDialogue? = null
}

internal open class MenuDialogue(private val c: Context, private val visible: () -> Boolean) : AlertDialog.Builder(c) {
    private var titre: CharSequence? = null; private var negatif = ""; private var neutre = false; private var fermable = true
    var precedent: MenuDialogue? = null; private set
    private fun dp(v: Int) = (v * c.resources.displayMetrics.density).toInt()
    private fun arrondi(couleur: Int, r: Int) = GradientDrawable().apply { setColor(couleur); cornerRadius = dp(r).toFloat() }

    override fun setTitle(title: CharSequence?): AlertDialog.Builder { titre = title; return this }
    override fun setCancelable(cancelable: Boolean): AlertDialog.Builder { fermable = cancelable; return super.setCancelable(cancelable) }
    override fun setNegativeButton(text: CharSequence?, listener: DialogInterface.OnClickListener?): AlertDialog.Builder { negatif = text?.toString().orEmpty(); return super.setNegativeButton(text, listener) }
    override fun setNeutralButton(text: CharSequence?, listener: DialogInterface.OnClickListener?): AlertDialog.Builder { neutre = true; return super.setNeutralButton(text, listener) }
    override fun setItems(items: Array<out CharSequence>?, listener: DialogInterface.OnClickListener?): AlertDialog.Builder =
        super.setAdapter(Lignes(items.orEmpty().map { it.toString() }, -1, true)) { d, i -> depuisIci { listener?.onClick(d, i) } }
    override fun setSingleChoiceItems(items: Array<out CharSequence>?, checkedItem: Int, listener: DialogInterface.OnClickListener?): AlertDialog.Builder =
        super.setSingleChoiceItems(Lignes(items.orEmpty().map { it.toString() }, checkedItem, false), checkedItem) { d, i -> depuisIci { listener?.onClick(d, i) } }

    private fun depuisIci(f: () -> Unit) { val avant = Menus.ouvreur; Menus.ouvreur = this; try { f() } finally { Menus.ouvreur = avant } }

    override fun create(): AlertDialog {
        // Refait à chaque ouverture : une vue ne peut pas servir à deux fenêtres
        titre?.let { t -> super.setCustomTitle(TextView(c).apply { val s = t.toString(); setTextColor(TEXT); textSize = 19f; typeface = Typeface.DEFAULT_BOLD; setPadding(dp(22), dp(20), dp(22), dp(10))
            text = if ('\n' !in s) s else android.text.SpannableString(s).apply { val i = s.indexOf('\n'); setSpan(android.text.style.RelativeSizeSpan(0.74f), i, s.length, 0); setSpan(android.text.style.ForegroundColorSpan(MUTED), i, s.length, 0); setSpan(android.text.style.StyleSpan(Typeface.NORMAL), i, s.length, 0) } }) }
        val p = precedent; if (p != null && fermable && !neutre && !negatif.startsWith("Retour")) super.setNeutralButton("‹ Retour") { _, _ -> p.show() }
        return super.create()
    }

    override fun show(): AlertDialog {
        Menus.ouvreur?.let { if (it !== this) precedent = it }
        val d = create()
        if (visible()) try {
            d.show()
            d.window?.setBackgroundDrawable(InsetDrawable(arrondi(BG, 20).apply { setStroke(dp(1), CHIP) }, dp(14)))
            d.listView?.apply { divider = null; dividerHeight = 0; selector = ColorDrawable(Color.TRANSPARENT); clipToPadding = false; setPadding(dp(14), dp(2), dp(14), dp(6)) }
        } catch (_: android.view.WindowManager.BadTokenException) { } catch (_: IllegalStateException) { }
        return d
    }

    private inner class Lignes(l: List<String>, private val choisie: Int, private val ouvre: Boolean) : BaseAdapter() {
        private val textes = Menus.lignes(l)
        override fun getCount() = textes.size
        override fun getItem(i: Int): Any = textes[i].first
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, v: View?, parent: ViewGroup?): View {
            val (nom, aide) = textes[i]; val ici = i == choisie
            val mots = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL
                addView(TextView(c).apply { text = nom; textSize = 16f; setTextColor(if (ici) ACCENT2 else TEXT); typeface = Typeface.DEFAULT_BOLD })
                if (aide.isNotEmpty()) addView(TextView(c).apply { text = aide; textSize = 13.5f; setTextColor(if (ici) TEXT else 0xFFB4B7BE.toInt()); setPadding(0, dp(2), 0, 0) }) }
            val carte = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(52); setPadding(dp(14), dp(10), dp(12), dp(10)); isDuplicateParentStateEnabled = true
                background = RippleDrawable(ColorStateList.valueOf(0x55FF8A1F), arrondi(if (ici) 0xFF3A3128.toInt() else CARD, 12).apply { if (ici) setStroke(dp(2), ACCENT) }, null)
                addView(mots, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                if (ici || ouvre) addView(TextView(c).apply { text = if (ici) "✓" else "›"; textSize = if (ici) 18f else 20f; setTextColor(if (ici) ACCENT else MUTED); setPadding(dp(10), 0, 0, 0) }) }
            return LinearLayout(c).apply { setPadding(0, dp(4), 0, dp(4)); contentDescription = nom + (if (aide.isEmpty()) "" else ". $aide") + (if (ici) ". En place" else ""); addView(carte, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)) }
        }
    }
}
