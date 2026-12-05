package com.orokichi.pixeloperator.model

enum class ModelSpec(
    val id: String,
    val title: String,
    val repo: String,
    val fileName: String,
    val sizeBytes: Long,
    val recommendedRamGb: Int,
    val tagline: String,
) {
    E2B(
        id = "gemma-4-e2b",
        title = "Gemma 4 E2B",
        repo = "litert-community/gemma-4-E2B-it-litert-lm",
        fileName = "gemma-4-E2B-it.litertlm",
        sizeBytes = 2_588_147_712L,
        recommendedRamGb = 8,
        tagline = "推奨。速くて軽く、ほとんどの Pixel で快適に動きます。",
    ),
    E4B(
        id = "gemma-4-e4b",
        title = "Gemma 4 E4B",
        repo = "litert-community/gemma-4-E4B-it-litert-lm",
        fileName = "gemma-4-E4B-it.litertlm",
        sizeBytes = 3_659_530_240L,
        recommendedRamGb = 12,
        tagline = "より賢いが重め。RAM 12GB 以上の Pixel（Pro など）向け。",
    );

    val url: String get() = "https://huggingface.co/$repo/resolve/main/$fileName"

    companion object {
        fun byId(id: String): ModelSpec = entries.firstOrNull { it.id == id } ?: E2B
    }
}

fun formatBytes(bytes: Long): String {
    val gb = bytes / 1_000_000_000.0
    if (gb >= 1) return "%.2f GB".format(gb)
    val mb = bytes / 1_000_000.0
    return "%.0f MB".format(mb)
}
