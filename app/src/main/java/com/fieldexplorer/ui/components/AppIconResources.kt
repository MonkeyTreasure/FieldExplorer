package com.fieldexplorer.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import com.fieldexplorer.R

@Composable
fun FieldExplorerCameraIcon(
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    Image(
        painter = painterResource(id = R.drawable.camera),
        contentDescription = contentDescription,
        modifier = modifier,
        colorFilter = null,
    )
}
