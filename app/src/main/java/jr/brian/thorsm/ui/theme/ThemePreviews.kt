package jr.brian.thorsm.ui.theme

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Preview

/** Light and dark previews for a composable; wrap the content in [PreviewSurface]. */
@Preview(name = "Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 640)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 640)
annotation class ThemePreviews
