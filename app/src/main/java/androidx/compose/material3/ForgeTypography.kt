package androidx.compose.material3

import androidx.compose.ui.text.TextStyle

/**
 * Forge typography vocabulary mapped onto Material3's Typography slots.
 * ForgeType.toMaterial() fills these slots; these properties expose them
 * under the Forge names so UI code can write MaterialTheme.typography.title
 * instead of .titleMedium, .body instead of .bodyMedium, etc.
 *
 * Lives in the androidx.compose.material3 package on purpose — every UI file
 * already wildcard-imports that package, so the extensions resolve without
 * extra imports per file.
 */
val Typography.title: TextStyle get() = titleMedium
val Typography.titleLg: TextStyle get() = titleLarge
val Typography.body: TextStyle get() = bodyMedium
val Typography.bodyLg: TextStyle get() = bodyLarge
val Typography.bodySm: TextStyle get() = bodySmall
val Typography.headline: TextStyle get() = headlineSmall
val Typography.display: TextStyle get() = displayMedium
val Typography.displayLg: TextStyle get() = displayLarge
