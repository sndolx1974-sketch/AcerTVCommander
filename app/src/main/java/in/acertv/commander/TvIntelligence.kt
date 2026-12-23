package `in`.acertv.commander

/**
 * Local, evidence-grounded retrieval layer for TV guidance.
 * Retrieval and ranking happen on-device; no TV diagnostics are sent to a cloud model.
 * A future generative layer may consume retrieved passages, but must preserve evidence and safety limits.
 */
internal data class TvDiagnostics(
    val model: String = "",
    val androidVersion: String = "",
    val memTotalKb: Long = 0L,
    val memAvailableKb: Long = 0L,
    val dataTotalKb: Long = 0L,
    val dataAvailableKb: Long = 0L,
    val userAppCount: Int = 0
) {
    val memoryPercentAvailable: Int?
        get() = if (memTotalKb > 0L) ((memAvailableKb * 100L) / memTotalKb).toInt() else null
    val storagePercentAvailable: Int?
        get() = if (dataTotalKb > 0L) ((dataAvailableKb * 100L) / dataTotalKb).toInt() else null
}

internal data class TvRecommendation(
    val title: String,
    val explanation: String,
    val benefit: String,
    val risk: String,
    val priority: Int,
    val confidence: String,
    val evidence: List<String>,
    val action: String = "review"
)

internal object TvGuidanceEngine {
    private data class Guidance(
        val id: String,
        val title: String,
        val keywords: Set<String>,
        val body: String,
        val benefit: String,
        val risk: String
    )

    // Curated Android TV / Google TV guidance. No destructive "cleaner" advice is included.
    private val knowledgeBase = listOf(
        Guidance("memory-low", "Low available memory",
            setOf("memory", "ram", "background apps", "android tv", "google tv"),
            "Android TV manages memory automatically. Low available memory can cause apps to reload, but memory use alone does not identify a faulty app. Review app activity before stopping anything.",
            "May help identify an app that you no longer need running.",
            "Force-stopping system, launcher or streaming services can interrupt TV features; stopped apps may restart."),
        Guidance("storage-low", "Low internal storage",
            setOf("storage", "internal storage", "android tv", "google tv"),
            "Low free space can prevent app updates and downloads. Check the largest apps and their own storage settings before removing anything.",
            "Can restore room for updates and normal app operation.",
            "Clearing app data can remove logins, settings and downloads. Uninstall only apps you recognise and no longer use."),
        Guidance("healthy", "No immediate action indicated",
            setOf("memory", "storage", "android tv", "google tv"),
            "When available memory and internal storage are not low, routine forced cleanup is not indicated. Android TV already manages background memory.",
            "Avoids unnecessary changes and keeps the TV's normal services intact.",
            "Measurements are a snapshot; repeat the check if the TV is slow or apps repeatedly reload."),
        Guidance("incomplete", "Diagnostics incomplete",
            setOf("diagnostics", "connection", "android tv", "google tv"),
            "A recommendation should only be made from readings that the TV actually returned. Missing values must not be treated as healthy or unhealthy.",
            "A fresh scan can provide enough evidence for a useful recommendation.",
            "No TV settings or data are changed by a read-only scan.")
    )

    fun recommend(d: TvDiagnostics): TvRecommendation {
        val memory = d.memoryPercentAvailable
        val storage = d.storagePercentAvailable
        val evidence = mutableListOf<String>()
        if (memory != null) evidence += "Available memory: $memory% (${d.memAvailableKb / 1024} MB of ${d.memTotalKb / 1024} MB)"
        if (storage != null) evidence += "Internal storage free: $storage% (${d.dataAvailableKb / 1024} MB of ${d.dataTotalKb / 1024} MB)"
        if (d.model.isNotBlank()) evidence += "TV model: ${d.model}"
        if (d.androidVersion.isNotBlank()) evidence += "Android: ${d.androidVersion}"
        if (d.userAppCount > 0) evidence += "User-installed apps found: ${d.userAppCount}"

        val candidates = mutableListOf<Pair<Int, Guidance>>()
        if (memory != null && memory < 15) candidates += 100 to knowledgeBase.first { it.id == "memory-low" }
        else if (memory != null && memory < 25) candidates += 75 to knowledgeBase.first { it.id == "memory-low" }
        if (storage != null && storage < 10) candidates += 110 to knowledgeBase.first { it.id == "storage-low" }
        else if (storage != null && storage < 20) candidates += 80 to knowledgeBase.first { it.id == "storage-low" }

        if (memory == null && storage == null) {
            val doc = knowledgeBase.first { it.id == "incomplete" }
            return TvRecommendation("Run a fresh TV check",
                "The TV returned its device details, but not usable memory or storage measurements. Try the check again.",
                doc.benefit, doc.risk, 50, "Limited",
                evidence.ifEmpty { listOf("No usable memory or storage readings were returned.") }, "scan")
        }
        if (memory == null) evidence += "Memory reading unavailable; no memory judgement has been made."
        if (storage == null) evidence += "Storage reading unavailable; no storage judgement has been made."
        val selected = candidates.maxByOrNull { it.first }
        if (selected == null) {
            val doc = knowledgeBase.first { it.id == "healthy" }
            val partial = memory == null || storage == null
            return TvRecommendation(
                if (partial) "Review the available TV readings" else "No action needed right now",
                if (partial) "The readings we could collect do not currently show a warning. One or more checks were unavailable, so this is not a full health clearance."
                else "The latest memory and storage readings do not show a low-space warning. Avoid routine force-stopping or cleanup.",
                doc.benefit, doc.risk, if (partial) 35 else 10,
                if (partial) "Partial check" else "Good", evidence, if (partial) "scan" else "none")
        }
        val doc = selected.second
        val storageIssue = doc.id == "storage-low"
        val percent = if (storageIssue) storage else memory
        return TvRecommendation(
            if (storageIssue) "Review internal storage" else "Review apps and memory",
            if (storageIssue) "Only $percent% of internal storage is free. Check what is taking space before removing anything."
            else "Only $percent% of memory is available. Review apps before deciding whether any action is needed.",
            doc.benefit, doc.risk, selected.first,
            if (selected.first >= 100) "Needs attention" else "Worth reviewing",
            evidence, if (storageIssue) "storage" else "apps")
    }

    /** Return the knowledge passage retrieved for the current diagnostic result. */
    fun retrieve(d: TvDiagnostics): List<String> {
        val topic = when (recommend(d).action) {
            "storage" -> "storage-low"
            "apps" -> "memory-low"
            "none" -> "healthy"
            else -> "incomplete"
        }
        val doc = knowledgeBase.first { it.id == topic }
        return listOf(doc.body, "Benefit: ${doc.benefit}", "Risk: ${doc.risk}")
    }
}
