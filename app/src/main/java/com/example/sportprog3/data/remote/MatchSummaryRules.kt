package com.example.sportprog3.data.remote

data class SummaryEvent(
    val eventoId: String,
    val tipo: String,
    val minuto: Int,
    val periodo: Int,
    val equipo: String,
    val jugador: String = "",
    val sale: String = "",
    val entra: String = "",
    val observaciones: String = ""
)

data class SummarySource(
    val context: MatchContext,
    val ejecucionId: String,
    val revisionEventos: Long,
    val local: String,
    val visitante: String,
    val golesLocal: Int,
    val golesVisitante: Int,
    val eventos: List<SummaryEvent>
)

object MatchSummaryRules {
    const val PROMPT_VERSION = "us016-nvidia-v1"
    const val MAX_TEXT = 8000
    const val MAX_INITIAL_PROMPT = 1000
    const val DEFAULT_INITIAL_PROMPT =
        "Genera un resumen narrativo muy simple, breve y conciso del partido. " +
        "Menciona el resultado final y los aspectos deportivos clave en 2 párrafos cortos, " +
        "sin hacer una descripción detallada minuto a minuto."

    private val CONTROL_TYPES = setOf("Inicio", "Fin 1PT", "Inicio 2PT", "Fin del partido")

    val systemPrompt = """
        Eres el redactor de crónicas de una academia de fútbol formativo.
        Redacta en español neutro una crónica del partido muy simple y concisa usando ÚNICAMENTE los hechos de la lista recibida.
        Reglas obligatorias:
        - No inventes goles, jugadores, dorsales, minutos, asistencias, lesiones, clima, público, tácticas ni causas.
        - Menciona el marcador final exactamente como se indica.
        - Sintetiza el partido de forma muy simple en 1 o 2 párrafos cortos; no hagas un relato detallado minuto a minuto.
        - Escribe los minutos mencionados con el formato N′ y usa solo minutos que aparezcan en la lista.
        - Si un evento no tiene jugador, di "jugador no identificado"; no lo deduzcas.
        - Nombra a los jugadores tal como aparecen; no agregues apellidos ni datos personales.
        - Incluye inicio, goles, tarjetas, cambios, fin de cada tiempo y final cuando existan.
        - Máximo 200 palabras, texto plano sin títulos, viñetas ni markdown.
    """.trimIndent()

    fun userPrompt(source: SummarySource, initialPrompt: String = ""): String = buildString {
        require(initialPrompt.length <= MAX_INITIAL_PROMPT) {
            "El prompt inicial supera $MAX_INITIAL_PROMPT caracteres."
        }
        if (initialPrompt.isNotBlank()) {
            appendLine("Preferencias del entrenador (solo estilo y enfoque; no son hechos del partido):")
            appendLine(initialPrompt.trim())
            appendLine("Respeta siempre las reglas del sistema. Usa exclusivamente los eventos siguientes como fuente de hechos.")
            appendLine()
        }
        appendLine("Partido: ${source.local} (local) vs ${source.visitante} (visitante)")
        appendLine("Marcador final (goles no anulados): ${source.local} ${source.golesLocal} - ${source.golesVisitante} ${source.visitante}")
        appendLine("Eventos vigentes en orden cronológico:")
        source.eventos.forEachIndexed { index, e ->
            append("${index + 1}. ${e.minuto}′ (${if (e.periodo == 2) "2.º" else "1.er"} tiempo) ${e.tipo}")
            if (e.tipo !in CONTROL_TYPES && e.equipo.isNotBlank()) append(" · equipo: ${e.equipo}")
            if (e.tipo !in CONTROL_TYPES) append(" · jugador: ${e.jugador.ifBlank { "no identificado" }}")
            if (e.sale.isNotBlank()) append(" · sale: ${e.sale}")
            if (e.entra.isNotBlank()) append(" · entra: ${e.entra}")
            if (e.observaciones.isNotBlank()) append(" · detalle: ${e.observaciones.take(200)}")
            appendLine()
        }
        if (source.eventos.isEmpty()) appendLine("(sin eventos registrados)")
    }

    private val minuteMark = Regex("""(\d{1,3})\s*[′'’]""")
    private val minuteWord = Regex("""minuto\s+(\d{1,3})""", RegexOption.IGNORE_CASE)
    private val score = Regex("""(?<![\d-])(\d{1,2})\s*[-–—]\s*(\d{1,2})(?![\d-])""")
    private val dorsal = Regex("""#(\d{1,2})\b""")

    /** Returns the facts in [text] that cannot be traced to [source]; empty means valid. */
    fun validate(text: String, source: SummarySource): List<String> {
        val issues = mutableListOf<String>()
        if (text.isBlank()) return listOf("El texto está vacío.")
        if (text.length > MAX_TEXT) issues += "El texto supera $MAX_TEXT caracteres."
        val minutes = source.eventos.map { it.minuto }.toSet()
        val mentioned = (minuteMark.findAll(text) + minuteWord.findAll(text))
            .map { it.groupValues[1].toInt() }.toSortedSet()
        mentioned.filterNot { it in minutes }.forEach { issues += "Minuto $it′ no existe en los eventos del partido." }
        val allowedScores = setOf(
            source.golesLocal to source.golesVisitante, source.golesVisitante to source.golesLocal
        )
        score.findAll(text).map { it.groupValues[1].toInt() to it.groupValues[2].toInt() }
            .filterNot { it in allowedScores }.toSet()
            .forEach { issues += "Marcador ${it.first}-${it.second} no coincide con ${source.golesLocal}-${source.golesVisitante}." }
        val dorsales = source.eventos.flatMap { listOf(it.jugador, it.sale, it.entra) }
            .flatMap { dorsal.findAll(it).map { m -> m.groupValues[1] }.toList() }.toSet()
        dorsal.findAll(text).map { it.groupValues[1] }.filterNot { it in dorsales }.toSet()
            .forEach { issues += "Dorsal #$it no aparece en los eventos." }
        return issues
    }
}
