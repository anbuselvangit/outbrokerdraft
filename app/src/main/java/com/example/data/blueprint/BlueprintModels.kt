package com.example.data.blueprint

enum class EvidenceTag(val label: String) {
    VERIFIED_FACT("Verified Public Fact"),
    TECHNICAL_INFERENCE("Technical Inference"),
    OUTBROKER_SPEC("OUTBROKER Spec")
}

data class BlueprintBlock(
    val heading: String,
    val tag: EvidenceTag,
    val summary: String,
    val bullets: List<String> = emptyList(),
    val tableHeaders: List<String> = emptyList(),
    val tableRows: List<List<String>> = emptyList(),
    val codeTitle: String? = null,
    val codeSnippet: String? = null
)

data class BlueprintSection(
    val number: Int,
    val deliverableCode: String,
    val title: String,
    val category: String,
    val overview: String,
    val blocks: List<BlueprintBlock>
)

data class RoadmapPhase(
    val phaseNumber: Int,
    val title: String,
    val dependencies: String,
    val expectedOutput: String,
    val completionCriteria: String,
    val tasks: List<String>
)
