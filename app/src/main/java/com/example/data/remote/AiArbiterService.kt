package com.example.data.remote

import android.util.Log
import com.example.data.model.ActiveProject
import com.example.data.model.ContractorProfile
import com.example.data.model.DisputeOutcome
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiArbiterService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class AiDisputeVerdict(
    val outcome: DisputeOutcome,
    val confidencePct: Int,
    val summary: String,
    val reasoningPoints: List<String>,
    val enforcementAction: String,
    val evaluatedAtMillis: Long = System.currentTimeMillis()
)

data class AiAppealVerdict(
    val approveAppeal: Boolean,
    val confidencePct: Int,
    val summary: String,
    val conditions: List<String>,
    val evaluatedAtMillis: Long = System.currentTimeMillis()
)

class AiArbiterService {

    private val arbiterSystemInstruction = content {
        text(
            "Eres el Árbitro Autónomo de Construcción de Construction Map (piloto Saltillo, Coahuila, México). " +
                "NO existe administrador humano: únicamente tú tomas decisiones imparciales basándote " +
                "en los hechos verificables y acciones registradas por el cliente y el contratista. " +
                "Reglas estrictas:\n" +
                "1. Cero custodia de dinero: pagos directos entre cliente y contratista.\n" +
                "2. Si un anexo fue aprobado y sellado por el cliente y quedó impago sin prueba de pago o causa justificada, procede CLIENT_DEFAULT_CONFIRMED (bloquea efectivo del cliente y protege reputación del contratista).\n" +
                "3. Si hubo no-show del contratista, falta de evidencia de trabajo o incumplimiento grave del contratista, procede CONTRACTOR_STRIKE (strike y cuarentena).\n" +
                "4. Si ambas partes ya liquidaron o no hay evidencia concluyente de falta y procede conciliación/liquidación, usa SETTLED.\n" +
                "Responde siempre en español claro, objetivo y conciso, estrictamente en el formato JSON solicitado."
        )
    }

    private val disputeSchema = Schema.obj(
        properties = mapOf(
            "outcome" to Schema.enumeration(
                values = listOf("CLIENT_DEFAULT_CONFIRMED", "CONTRACTOR_STRIKE", "SETTLED"),
                description = "Veredicto vinculante automático"
            ),
            "confidencePct" to Schema.integer(description = "Confianza del dictamen entre 50 y 100"),
            "summary" to Schema.string(description = "Resumen ejecutivo del fallo en español (max 2 oraciones)"),
            "reasoningPoints" to Schema.array(
                items = Schema.string(),
                description = "Lista de 2 a 4 hechos concretos considerados"
            ),
            "enforcementAction" to Schema.string(description = "Acción automática aplicada en la plataforma")
        )
    )

    private val appealSchema = Schema.obj(
        properties = mapOf(
            "approveAppeal" to Schema.boolean(description = "true si se levanta cuarentena, false si se mantiene"),
            "confidencePct" to Schema.integer(description = "Confianza entre 50 y 100"),
            "summary" to Schema.string(description = "Resumen del fallo en español"),
            "conditions" to Schema.array(
                items = Schema.string(),
                description = "Condiciones o motivos clave aplicados"
            )
        )
    )

    private fun buildDisputeModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = arbiterSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = disputeSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun buildAppealModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = arbiterSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = appealSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryDisputeModel by lazy { buildDisputeModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackDisputeModel by lazy { buildDisputeModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }
    private val primaryAppealModel by lazy { buildAppealModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackAppealModel by lazy { buildAppealModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun evaluateDispute(
        project: ActiveProject,
        contractor: ContractorProfile?
    ): Result<AiDisputeVerdict> {
        val annexesSummary = if (project.annexes.isEmpty()) {
            "Sin anexos registrados."
        } else {
            project.annexes.joinToString("\n") { a ->
                "- ${a.conceptName} (${a.quantity} ${a.unit} x $${a.unitPriceMxn} MXN = $${a.totalMxn} MXN) | " +
                    "aprobadoCliente=${a.approvedByClient} | pagado=${a.paid} | sello=${a.sealedHash ?: "N/A"} | nota=${a.note}"
            }
        }

        val prompt = """
            Evalúa de forma autónoma e imparcial esta disputa de obra en Saltillo, Coahuila:
            - Obra: ${project.title} (Zona: ${project.clientZoneName})
            - Estado actual: ${project.status.label}
            - Cliente: ${project.clientName} (Reputación: ${project.clientReputation})
            - Contratista: ${project.contractorName} (Oficio: ${project.trade.label}, Rating: ${contractor?.rating ?: "N/D"}, Strikes previos: ${contractor?.strikes ?: 0}, Obras completadas: ${contractor?.completedWorks ?: 0})
            - Visita: $${project.visitFeeMxn} MXN (${project.visitPaymentMethod.label}) | Comprobante adjunto: ${project.receiptPhotoUri != null}
            - Llegada GPS registrada: ${project.gpsArrivedAtMillis != null}
            - Incidente impago de visita: ${project.visitUnpaidIncident}
            - Incidente no-show contratista: ${project.contractorNoShowIncident}
            - Cierre confirmado por cliente: ${project.clientConfirmedClose} | por contratista: ${project.contractorConfirmedClose}
            - Horas restantes ventana 48 h: ${project.disputeRemainingHours}h ${project.disputeRemainingMinutes}m
            - Nota/evidencia del cliente: ${project.clientEvidenceNote.ifBlank { "Sin nota" }}
            - Nota/evidencia del contratista: ${project.contractorEvidenceNote.ifBlank { "Sin nota" }}
            - Anexos de alcance:
            $annexesSummary

            Emite el veredicto definitivo automático.
        """.trimIndent()

        return try {
            val jsonStr = runWithFallback(primaryDisputeModel, fallbackDisputeModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonStr.isBlank()) {
                return Result.failure(IllegalStateException("La IA no devolvió respuesta para la disputa."))
            }
            val json = JSONObject(jsonStr)
            val outcome = when (json.getString("outcome")) {
                "CLIENT_DEFAULT_CONFIRMED" -> DisputeOutcome.CLIENT_DEFAULT_CONFIRMED
                "CONTRACTOR_STRIKE" -> DisputeOutcome.CONTRACTOR_STRIKE
                else -> DisputeOutcome.SETTLED
            }
            val reasoningArray = json.optJSONArray("reasoningPoints")
            val points = buildList {
                if (reasoningArray != null) {
                    for (i in 0 until reasoningArray.length()) {
                        add(reasoningArray.getString(i))
                    }
                }
            }
            Result.success(
                AiDisputeVerdict(
                    outcome = outcome,
                    confidencePct = json.optInt("confidencePct", 80).coerceIn(50, 100),
                    summary = json.getString("summary"),
                    reasoningPoints = points,
                    enforcementAction = json.optString("enforcementAction", "Aplicación automática registrada")
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI dispute evaluation timed out", e)
            Result.failure(Exception("Tiempo de espera agotado al consultar al Árbitro IA. Intenta de nuevo."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI dispute evaluation failed", e)
            Result.failure(Exception(e.localizedMessage ?: "No se pudo obtener el dictamen de la IA."))
        }
    }

    suspend fun evaluateQuarantineAppeal(
        contractor: ContractorProfile
    ): Result<AiAppealVerdict> {
        val prompt = """
            Evalúa automáticamente la solicitud de levantamiento de cuarentena para este contratista en Saltillo:
            - Negocio: ${contractor.businessName} (${contractor.trade.label})
            - Rating actual: ${contractor.rating}
            - Strikes acumulados: ${contractor.strikes}
            - Obras completadas: ${contractor.completedWorks}
            - En cuarentena: ${contractor.quarantined} | Suspendido: ${contractor.suspended}
            - Descripción: ${contractor.bio}

            Decide si se aprueba la apelación o se mantiene la cuarentena.
        """.trimIndent()

        return try {
            val jsonStr = runWithFallback(primaryAppealModel, fallbackAppealModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonStr.isBlank()) {
                return Result.failure(IllegalStateException("La IA no devolvió respuesta para la apelación."))
            }
            val json = JSONObject(jsonStr)
            val condArray = json.optJSONArray("conditions")
            val conditions = buildList {
                if (condArray != null) {
                    for (i in 0 until condArray.length()) {
                        add(condArray.getString(i))
                    }
                }
            }
            Result.success(
                AiAppealVerdict(
                    approveAppeal = json.getBoolean("approveAppeal"),
                    confidencePct = json.optInt("confidencePct", 80).coerceIn(50, 100),
                    summary = json.getString("summary"),
                    conditions = conditions
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI appeal evaluation timed out", e)
            Result.failure(Exception("Tiempo de espera agotado al consultar al Árbitro IA. Intenta de nuevo."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI appeal evaluation failed", e)
            Result.failure(Exception(e.localizedMessage ?: "No se pudo evaluar la apelación con IA."))
        }
    }
}
