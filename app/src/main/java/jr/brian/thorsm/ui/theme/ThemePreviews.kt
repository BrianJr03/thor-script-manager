package jr.brian.thorsm.ui.theme

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Preview

/** Light and dark previews for a composable; wrap the content in [PreviewSurface]. */
@Preview(name = "Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 640)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 640)
annotation class ThemePreviews

/** Light and dark previews at the size of the Thor's bottom screen, for the control panel. */
@Preview(name = "Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 620, heightDp = 540)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 620, heightDp = 540)
annotation class BottomScreenPreviews
