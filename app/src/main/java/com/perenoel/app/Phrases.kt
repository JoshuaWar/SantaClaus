package com.perenoel.app

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.random.Random

/** Phrases festives, blagues et petites histoires dites quand on touche le visage. */
object Phrases {

    private val base = listOf(
        "Ho ho ho ! Bonjour {nom} ! Je suis tellement content de te voir !",
        "Tu sais ce que mange un bonhomme de neige au petit déjeuner ? Des flocons d'avoine ! Ho ho ho !",
        "Mes lutins m'ont dit que tu étais quelqu'un de très gentil, {nom}. Continue comme ça !",
        "Pourquoi les rennes n'ont jamais froid ? Parce qu'ils ont un gros manteau de poils, et des chaussettes tricotées par la Mère Noël !",
        "Ce matin, le lutin Pistache est tombé dans un chaudron de chocolat chaud. Il en est ressorti avec une moustache de crème, comme la mienne ! Ho ho ho !",
        "Au pôle Nord, il n'y a pas de pingouins ! Ils habitent tout en bas, au pôle Sud. Mais nous, on a des ours blancs très polis.",
        "La Mère Noël prépare des biscuits à la cannelle. Hmm, ça sent bon jusque dans mon atelier !",
        "Mon renne Comète adore les carottes. Si tu en laisses une près du sapin, il sera ravi !",
        "Est-ce que tu as déjà décoré ton sapin, {nom} ? Moi, j'adore les boules qui brillent !",
        "Tu sais quoi ? Les lutins chantent en emballant les cadeaux. Ça rend les paquets encore plus jolis !",
        "Que dit un sapin quand on lui met trop de guirlandes ? Arrêtez, ça chatouille ! Ho ho ho !",
        "Le plat préféré des lutins, ce sont les crêpes. Ils en mangent une pile aussi haute que mon traîneau !",
        "Chaque matin, les lutins lavent mon traîneau avec de la neige toute fraîche. Il brille comme une étoile !",
        "Quand tu fais une bonne action, une petite étoile s'allume au-dessus du pôle Nord. J'en vois beaucoup pour toi, {nom} !",
        "Pourquoi le bonhomme de neige est-il toujours de bonne humeur ? Parce qu'il est super cool ! Ho ho ho !",
        "Le lutin Noisette a voulu essayer une toupie. Elle a tourné si vite qu'il a eu le tournis toute la matinée !",
        "N'oublie pas de faire un gros câlin à ta famille aujourd'hui. Les câlins, c'est la meilleure magie de Noël !",
        "Tu préfères la neige ou le chocolat chaud ? Moi, je n'arrive jamais à choisir !",
        "Mes rennes s'entraînent tous les soirs pour la grande nuit. Hier, Tonnerre a fait trois loopings !",
        "Sais-tu pourquoi j'ai une grande barbe blanche ? Pour garder mon menton bien au chaud quand je vole dans le ciel !",
        "Le soir, au pôle Nord, le ciel danse avec des lumières vertes et violettes. On appelle ça des aurores boréales. C'est magnifique !",
        "Un lutin m'a demandé pourquoi la Lune ne mange jamais de bûche de Noël. Parce qu'elle est déjà pleine ! Ho ho ho !",
        "Ranger ses jouets, c'est un peu comme aider les lutins. Tu es un super assistant, {nom} !",
        "Il était une fois un petit sapin qui se trouvait trop petit. Un soir de neige, un oiseau est venu s'abriter dans ses branches. Et le petit sapin a compris qu'on n'a pas besoin d'être grand pour être important.",
        "Tu veux savoir comment je passe dans toutes les maisons en une seule nuit ? C'est la magie de Noël… et beaucoup de chocolat chaud !",
        "Cette nuit, j'ai rêvé que je glissais sur un arc-en-ciel avec mes rennes. Quelle balade !",
        "Pourquoi les lutins sont-ils si doués ? Parce qu'ils ont la tête dans les étoiles et les mains dans les paquets !",
        "Quel est ton chant de Noël préféré, {nom} ? Moi, quand je chante, même les rennes tapent du sabot !",
        "Il était une fois un flocon de neige qui avait peur de tomber. Ses amis lui ont dit : viens avec nous ! Et ensemble, ils ont fait le plus beau bonhomme de neige du monde.",
        "La Mère Noël dit que je ronfle comme un traîneau à moteur. Mais je suis sûr que ce n'est pas vrai ! Ho ho ho !",
        "Dire merci et s'il te plaît, c'est une formule magique qui marche toute l'année !"
    )

    private val elfArrives = listOf(
        "Oh ! Regarde qui vient te faire coucou : c'est le lutin Pistache !",
        "Tiens, voilà Pistache ! Il a quitté l'atelier une minute pour te dire bonjour, {nom} !",
        "Ho ho ho ! Pistache, tu ne devrais pas être en train d'emballer des cadeaux ?",
        "Coucou Pistache ! Dis bonjour à {nom}, mon petit lutin !"
    )
    private val elfTapped = listOf(
        "Pistache te fait un grand signe ! Il dit que tu es super, {nom} !",
        "Pistache est le lutin le plus rapide de l'atelier. Il emballe dix cadeaux à la minute !",
        "Attention, Pistache est chatouilleux ! Il rit encore plus fort que moi ! Ho ho ho !",
        "Pistache adore les chansons de Noël. Il chante même en dormant !"
    )
    private val reindeerArrives = listOf(
        "Oh, voilà Comète, mon renne ! Il est venu voir si tu étais sage.",
        "Coucou Comète ! Tu t'entraînes pour la grande nuit de Noël ?",
        "Regarde, {nom}, c'est Comète ! Il adore les carottes et les câlins.",
        "Tiens, Comète passe la tête ! Il a dû sentir les biscuits de la Mère Noël."
    )
    private val reindeerTapped = listOf(
        "Comète est tout content ! Il te dit merci pour la caresse.",
        "Comète vole plus vite qu'une étoile filante ! Enfin, presque. Ho ho ho !",
        "Regarde, quand Comète est heureux, ses oreilles bougent toutes seules !",
        "Comète t'aime bien, {nom}. Il dit que tu as un beau sourire !"
    )

    /** Ce que dit le Père Noël quand un visiteur arrive, ou quand on le touche. */
    fun visitor(v: SantaView.Visitor, tapped: Boolean, p: Prefs): String {
        val list = when (v) {
            SantaView.Visitor.ELF -> if (tapped) elfTapped else elfArrives
            SantaView.Visitor.REINDEER -> if (tapped) reindeerTapped else reindeerArrives
        }
        return fill(list[Random.nextInt(list.size)], p)
    }

    /** Premier réveil : il se présente. */
    fun wakeFirst(p: Prefs): String = fill(
        listOf(
            "Hein ? Quoi ? Oh ! Ho ho ho ! Bonjour {nom} ! Tu m'as réveillé, je faisais une petite sieste. ",
            "Ron… pfff… Oh ! Bonjour {nom} ! Ho ho ho ! Je rêvais de biscuits au chocolat. "
        ).random() + countdown() + " Touche mon visage pour une surprise, ou appuie sur le micro pour me parler !",
        p
    )

    /** Réveils suivants : plus court. */
    fun wakeAgain(p: Prefs): String = fill(
        listOf(
            "Oh ! Re-bonjour {nom} ! Je m'étais un peu assoupi. Ho ho ho !",
            "Hein ? Ah, c'est toi {nom} ! Ho ho ho ! Me voilà tout réveillé !",
            "Oh là, je dormais comme un ours blanc ! Bonjour {nom} !"
        ).random(),
        p
    )

    /** Avant de s'endormir. */
    fun tired(p: Prefs): String = fill(
        listOf(
            "Oh là là… je suis un peu fatigué, {nom}. Préparer Noël, ça demande beaucoup d'énergie ! Je vais faire une petite sieste. Si tu veux me parler, touche mon visage pour me réveiller.",
            "Hum… mes paupières deviennent toutes lourdes. Je vais me reposer un peu avant de retourner à l'atelier. Touche mon visage quand tu veux me réveiller, {nom}.",
            "Ho… ho… ho… Je suis tout fatigué ! Même le Père Noël a besoin d'une petite sieste. À tout à l'heure, {nom} ! Touche mon visage pour me réveiller."
        ).random(),
        p
    )

    /** Quand le traîneau passe dans le ciel. */
    fun sleigh(p: Prefs): String = fill(
        listOf(
            "Oh, regarde dans le ciel ! Les lutins font un tour de traîneau pour s'entraîner !",
            "Tu as vu passer le traîneau, {nom} ? Mes rennes révisent leur route pour la nuit de Noël !",
            "Ho ho ho ! Le traîneau est passé ! Les lutins vérifient qu'il vole bien avant le grand jour.",
            "Regarde là-haut ! C'est mon traîneau ! J'espère que les lutins n'ont pas oublié de freiner !"
        ).random(),
        p
    )

    private var last = ""

    fun greeting(p: Prefs): String =
        fill("Ho ho ho ! Bonjour {nom} ! C'est le Père Noël ! ", p) + countdown() +
            " Touche mon visage pour une surprise, ou appuie sur le micro pour me parler !"

    fun random(p: Prefs): String {
        val custom = p.customPhrases.lines().map { it.trim() }.filter { it.isNotEmpty() }
        // Les phrases personnalisées des parents sortent plus souvent.
        val pool = base + custom + custom + countdown()
        var pick = pool[Random.nextInt(pool.size)]
        if (pick == last && pool.size > 1) pick = pool[Random.nextInt(pool.size)]
        last = pick
        return fill(pick, p)
    }

    fun daysUntilChristmas(): Long {
        val today = LocalDate.now()
        var christmas = LocalDate.of(today.year, 12, 25)
        if (today.isAfter(christmas)) christmas = christmas.plusYears(1)
        return ChronoUnit.DAYS.between(today, christmas)
    }

    fun countdown(): String = when (val d = daysUntilChristmas()) {
        0L -> "C'est Noël aujourd'hui ! Joyeux Noël !"
        1L -> "Plus qu'un seul dodo avant Noël ! Mes rennes sont tout excités !"
        else -> "Plus que $d dodos avant Noël !"
    }

    private fun fill(s: String, p: Prefs): String =
        s.replace("{nom}", p.childName.trim().ifEmpty { "mon petit lutin" })
}
