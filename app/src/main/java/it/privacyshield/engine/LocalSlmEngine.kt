package it.privacyshield.engine

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import it.privacyshield.domain.model.DetectionSource
import it.privacyshield.domain.model.EntityCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class LocalSlmStatus(
    val modelPresent: Boolean,
    val modelFileName: String?,
    val expectedDirectory: String,
    val isInitialized: Boolean
)

class LocalSlmEngine(private val context: Context) {

    companion object {
        const val MODELS_SUBDIR = "models"
        const val PREFERRED_MODEL_NAME = "gemma-2b-it-gpu-int4.bin"
    }

    private var llmInference: LlmInference? = null
    private var loadedModelPath: String? = null

    fun modelsDirectory(): File = File(context.filesDir, MODELS_SUBDIR).apply {
        if (!exists()) mkdirs()
    }

    fun findModelFile(): File? {
        val dir = modelsDirectory()
        val preferred = File(dir, PREFERRED_MODEL_NAME)
        if (preferred.exists() && preferred.isFile && preferred.length() > 1024L) {
            return preferred
        }
        return dir.listFiles()
            ?.firstOrNull { it.isFile && (it.name.endsWith(".bin") || it.name.endsWith(".task")) && it.length() > 1024L }
    }

    fun getStatus(): LocalSlmStatus {
        val file = findModelFile()
        return LocalSlmStatus(
            modelPresent = file != null,
            modelFileName = file?.name,
            expectedDirectory = modelsDirectory().absolutePath,
            isInitialized = llmInference != null
        )
    }

    suspend fun detectEntitiesWithSlm(text: String): Pair<Boolean, List<RawCandidate>> = withContext(Dispatchers.IO) {
        val modelFile = findModelFile() ?: return@withContext (false to emptyList())
        if (text.isBlank()) return@withContext (true to emptyList())

        val inference = ensureInitialized(modelFile) ?: return@withContext (false to emptyList())
        val clipped = if (text.length > 2500) text.substring(0, 2500) else text
        val prompt = """
            Estrai esclusivamente le entità sensibili presenti nel testo italiano seguente.
            Rispondi SOLO con righe nel formato: CATEGORIA|VALORE_ESATTO
            Categorie ammesse: PERSONA, AZIENDA, INDIRIZZO, RUOLO
            Testo:
            $clipped
        """.trimIndent()

        val response = runCatching { inference.generateResponse(prompt) }.getOrNull().orEmpty()
        if (response.isBlank()) return@withContext (true to emptyList())

        val results = mutableListOf<RawCandidate>()
        response.lineSequence().forEach { line ->
            val parts = line.split("|", limit = 2)
            if (parts.size == 2) {
                val cat = when (parts[0].trim().uppercase()) {
                    "PERSONA", "NOME", "PERSON" -> EntityCategory.PERSONA
                    "AZIENDA", "ENTE", "ORG", "ORGANIZATION" -> EntityCategory.AZIENDA
                    "INDIRIZZO", "ADDRESS" -> EntityCategory.INDIRIZZO
                    "RUOLO", "CARICA", "ROLE" -> EntityCategory.RUOLO
                    else -> null
                }
                val term = parts[1].trim().trim('"', '\'')
                if (cat != null && term.length >= 3) {
                    var idx = text.indexOf(term, ignoreCase = false)
                    while (idx >= 0) {
                        results += RawCandidate(
                            start = idx,
                            end = idx + term.length,
                            text = text.substring(idx, idx + term.length),
                            category = cat,
                            source = DetectionSource.SLM_NER
                        )
                        idx = text.indexOf(term, idx + term.length)
                    }
                }
            }
        }
        true to results
    }

    @Synchronized
    private fun ensureInitialized(modelFile: File): LlmInference? {
        if (llmInference != null && loadedModelPath == modelFile.absolutePath) {
            return llmInference
        }
        return runCatching {
            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(modelFile.absolutePath)
                .setMaxTokens(512)
                .build()
            val instance = LlmInference.createFromOptions(context, options)
            llmInference = instance
            loadedModelPath = modelFile.absolutePath
            instance
        }.getOrNull()
    }
}
