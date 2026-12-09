package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.swordfish.lemuroid.app.shared.covers.GameCovers
import com.swordfish.lemuroid.lib.library.db.entity.Game
import java.io.File

/**
 * Red Emulator: shows the first picture that loads from [GameCovers.candidates]
 * (database box art, then the icon inside the game file, then box art guessed from the file name),
 * and the placeholder when none does.
 */
@Composable
fun GameCoverImage(
    modifier: Modifier = Modifier,
    game: Game,
    colorFilter: ColorFilter? = null,
    onAspectRatio: ((Float) -> Unit)? = null,
    placeholder: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val iconsVersion by GameCovers.iconsVersion.collectAsState()
    val candidates =
        remember(game.fileUri, game.coverFrontUrl, game.systemId, iconsVersion) {
            GameCovers.candidates(context, game)
        }
    var index by remember(candidates) { mutableIntStateOf(0) }

    val model = candidates.getOrNull(index)
    if (model == null) {
        Box(modifier = modifier) { placeholder() }
        return
    }

    SubcomposeAsyncImage(
        model =
            ImageRequest.Builder(context)
                .data(model)
                .build(),
        contentDescription = game.title,
        modifier = modifier,
        // Icons from inside PSP files are wide (144x80): show them whole instead of cropping.
        contentScale = if (model is File) ContentScale.Fit else ContentScale.Crop,
        colorFilter = colorFilter,
        loading = { placeholder() },
        error = { placeholder() },
        onError = { index += 1 },
        onSuccess = { state ->
            // PurplePad: report the real box-art shape (width / height) so the tile can follow it.
            val size = state.painter.intrinsicSize
            if (model !is File && size.width > 0f && size.height > 0f) {
                onAspectRatio?.invoke(size.width / size.height)
            }
        },
    )
}
