package com.mami.app

// ============================================================================
// CreativeSpec — סטודיו קריאייטיב: פוסטרים/פליירים/באנרים/אייקונים/מצגות בעברית
// (RTL תקין, טיפוגרפיה נקייה, פלטת צבעים מפרופיל ערכת הנושא המאושר).
// 3 וריאציות מהירות + ייצוא. readiness = PREVIEW_OR_COMING_SOON עד שמחולל
// התמונות מחובר (ImageIndex/יצירת תמונות הקיים יכול לשמש בסיס).
// ============================================================================

enum class CreativeKind { POSTER, FLYER, BANNER, ICON, CATALOG, DECK }
enum class CreativeVariant { CLEAN_LUX, BOLD_MARKETING, MINIMAL }
enum class ExportFormat { PNG, PDF, EDITABLE_TEMPLATE }

data class CreativeSpec(
    val id: String,
    val kind: CreativeKind,
    val headlineHe: String,
    val bodyHe: String = "",
    val variant: CreativeVariant = CreativeVariant.CLEAN_LUX,
    val accentArgb: Int? = null,     // מפרופיל ערכת הנושא (StyleProfile.themeAccentArgb)
    val isRtl: Boolean = true,
    val exports: List<ExportFormat> = listOf(ExportFormat.PNG, ExportFormat.PDF),
    val readiness: FeatureReadiness = FeatureReadiness.PREVIEW_OR_COMING_SOON
)

object CreativeStudio {
    // שלוש וריאציות מהירות מאותו בריף, יורשות accent מפרופיל ערכת הנושא.
    fun threeVariants(base: CreativeSpec, themeAccentArgb: Int?): List<CreativeSpec> =
        CreativeVariant.values().map { v ->
            base.copy(
                id = base.id + "_" + v.name.lowercase(),
                variant = v,
                accentArgb = base.accentArgb ?: themeAccentArgb
            )
        }
}
