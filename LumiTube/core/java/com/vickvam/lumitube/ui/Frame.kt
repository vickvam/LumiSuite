package com.vickvam.lumitube.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size as CoilSize
import com.vickvam.lumitube.Now

/** The still nearest to a moment, cut out of the sheet it's on. */
@Composable
fun Preview(t: Double) { Now.addresses?.board?.let { b -> Frame(b, t, Modifier.padding(bottom = 5.dp).width(160.dp).height((160f * b.h / b.w).dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF0A2354))) } }

@Composable
fun Frame(b: com.vickvam.lumitube.yt.Board, t: Double, modifier: Modifier) {
    val i = (t * 1000 / b.everyMs).toInt().coerceIn(0, b.count - 1)
    val sheet = i / (b.cols * b.rows)
    val (col, row) = i % (b.cols * b.rows) % b.cols to i % (b.cols * b.rows) / b.cols
    Box(modifier.clipToBounds()) {
        AsyncImage(ImageRequest.Builder(LocalContext.current).data(b.url.replace("\$M", "$sheet")).size(CoilSize.ORIGINAL).build(), null, Modifier.layout { m, c ->
            val (w, h) = c.maxWidth to c.maxHeight
            val left = b.count - sheet * b.cols * b.rows
            val rows = minOf(b.rows, (left + b.cols - 1) / b.cols)
            val p = m.measure(Constraints.fixed(w * b.cols, h * rows))
            layout(w, h) { p.place(-w * col, -h * row) }
        }, contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
    }
}

