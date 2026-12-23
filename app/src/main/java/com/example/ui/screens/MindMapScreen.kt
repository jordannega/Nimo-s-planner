package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CurriculumSection
import com.example.data.MindMapSide
import com.example.ui.StudyDashboardData
import com.example.ui.TopicItemUi
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentGreen
import com.example.ui.theme.BgCard
import com.example.ui.theme.BgElevated
import com.example.ui.theme.BgPrimary
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.GridDot
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TextMain
import com.example.ui.theme.TextMuted
import kotlin.math.roundToInt

// World coordinate space in dp (dynamically scales height for multi-subject plans)
private const val WORLD_W = 2240f
private const val MIN_WORLD_H = 1280f
private const val CENTER_X = 1120f
private const val CENTER_NODE_W = 240f
private const val CENTER_NODE_H = 74f
private const val BRANCH_W = 240f
private const val BRANCH_H = 68f
private const val BRANCH_OFFSET_X = 320f
private const val LEAF_OFFSET_X = 188f
private const val LEAF_W = 282f
private const val LEAF_H = 30f
private const val LEAF_SPACING = 38f
private const val BRANCH_VERTICAL_GAP = 64f
private const val WORLD_VERTICAL_PAD = 120f

private data class MindMapSideLayout(
    val branchYs: List<Float>,
    val totalHeight: Float
)

private fun computeSideLayout(
    sections: List<CurriculumSection>,
    sectionItems: Map<String, List<TopicItemUi>>,
    collapsedBranches: Set<String>
): MindMapSideLayout {
    if (sections.isEmpty()) return MindMapSideLayout(emptyList(), 0f)
    val heights = sections.map { sec ->
        val itemCount = if (sec.id in collapsedBranches) 0 else sectionItems[sec.id]?.size ?: 0
        val leafSpan = if (itemCount <= 1) LEAF_H else (itemCount - 1) * LEAF_SPACING + LEAF_H
        maxOf(BRANCH_H, leafSpan)
    }
    val totalHeight = heights.sum() + BRANCH_VERTICAL_GAP * (sections.size - 1)
    return MindMapSideLayout(heights, totalHeight)
}

private fun positionBranchYs(
    heights: List<Float>,
    totalSideHeight: Float,
    centerY: Float
): List<Float> {
    if (heights.isEmpty()) return emptyList()
    var cursorY = centerY - totalSideHeight / 2f
    return heights.map { h ->
        val midY = cursorY + h / 2f
        cursorY += h + BRANCH_VERTICAL_GAP
        midY
    }
}

@Composable
fun MindMapScreen(
    data: StudyDashboardData,
    collapsedBranches: Set<String>,
    onToggleBranch: (String) -> Unit,
    onToggleAllBranches: () -> Unit,
    onToggleTopic: (TopicItemUi) -> Unit,
    onOpenNote: (TopicItemUi) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current

    val rightSecs = remember(data.sections) {
        val explicitRight = data.sections.filter { it.side == MindMapSide.RIGHT }
        val explicitLeft = data.sections.filter { it.side == MindMapSide.LEFT }
        if (explicitRight.isEmpty() && explicitLeft.size > 1) {
            data.sections.filterIndexed { idx, _ -> idx % 2 == 0 }
        } else {
            explicitRight
        }
    }
    val leftSecs = remember(data.sections) {
        val explicitRight = data.sections.filter { it.side == MindMapSide.RIGHT }
        val explicitLeft = data.sections.filter { it.side == MindMapSide.LEFT }
        if (explicitRight.isEmpty() && explicitLeft.size > 1) {
            data.sections.filterIndexed { idx, _ -> idx % 2 == 1 }
        } else {
            explicitLeft
        }
    }

    val rightHeights = remember(rightSecs, data.sectionItems, collapsedBranches) {
        computeSideLayout(rightSecs, data.sectionItems, collapsedBranches)
    }
    val leftHeights = remember(leftSecs, data.sectionItems, collapsedBranches) {
        computeSideLayout(leftSecs, data.sectionItems, collapsedBranches)
    }
    val worldH = maxOf(
        MIN_WORLD_H,
        maxOf(rightHeights.totalHeight, leftHeights.totalHeight) + WORLD_VERTICAL_PAD * 2f
    )
    val centerY = worldH / 2f
    val rightYs = remember(rightHeights, centerY) {
        positionBranchYs(rightHeights.branchYs, rightHeights.totalHeight, centerY)
    }
    val leftYs = remember(leftHeights, centerY) {
        positionBranchYs(leftHeights.branchYs, leftHeights.totalHeight, centerY)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(BgSecondary)
            .clipToBounds()
    ) {
        val vpWidthPx = with(density) { maxWidth.toPx() }
        val vpHeightPx = with(density) { maxHeight.toPx() }
        val centerXPx = with(density) { CENTER_X.dp.toPx() }
        val centerYPx = with(density) { centerY.dp.toPx() }

        var scale by remember { mutableFloatStateOf(0.55f) }
        var panX by remember { mutableFloatStateOf(0f) }
        var panY by remember { mutableFloatStateOf(0f) }
        var lastCenteredSubjectId by remember { mutableStateOf<String?>(null) }

        fun centerMap() {
            val targetScale = if (maxWidth < 700.dp) 0.42f else 0.68f
            scale = targetScale
            panX = vpWidthPx / 2f - centerXPx * targetScale
            panY = vpHeightPx / 2f - centerYPx * targetScale
        }

        LaunchedEffect(vpWidthPx, vpHeightPx, data.subject.id) {
            if (vpWidthPx > 0f && vpHeightPx > 0f && lastCenteredSubjectId != data.subject.id) {
                centerMap()
                lastCenteredSubjectId = data.subject.id
            }
        }

        // Dot-grid backdrop (screen-space)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val spacing = 24.dp.toPx()
            val dotRadius = 1.2.dp.toPx()
            val ox = ((panX % spacing) + spacing) % spacing
            val oy = ((panY % spacing) + spacing) % spacing
            var x = ox
            while (x < size.width) {
                var y = oy
                while (y < size.height) {
                    drawCircle(color = GridDot, radius = dotRadius, center = Offset(x, y))
                    y += spacing
                }
                x += spacing
            }
        }

        // Interactive Pan + Pinch-Zoom World Stage
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val oldScale = scale
                        val newScale = (oldScale * zoom).coerceIn(0.28f, 1.5f)
                        val scaleChange = newScale / oldScale
                        panX = centroid.x - (centroid.x - panX) * scaleChange + pan.x
                        panY = centroid.y - (centroid.y - panY) * scaleChange + pan.y
                        scale = newScale
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .size(width = WORLD_W.dp, height = worldH.dp)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        translationX = panX
                        translationY = panY
                        scaleX = scale
                        scaleY = scale
                    }
            ) {
                // Cubic Bézier connector curves drawn in world dp space
                Canvas(modifier = Modifier.fillMaxSize()) {
                    fun drawSideLines(
                        secs: List<CurriculumSection>,
                        yList: List<Float>,
                        isRight: Boolean
                    ) {
                        secs.forEachIndexed { idx, sec ->
                            val branchX = if (isRight) CENTER_X + BRANCH_OFFSET_X else CENTER_X - BRANCH_OFFSET_X
                            val branchY = yList.getOrElse(idx) { centerY }
                            val startX = (if (isRight) CENTER_X + CENTER_NODE_W / 2f else CENTER_X - CENTER_NODE_W / 2f).dp.toPx()
                            val startY = centerY.dp.toPx()
                            val endX = (if (isRight) branchX - BRANCH_W / 2f else branchX + BRANCH_W / 2f).dp.toPx()
                            val endY = branchY.dp.toPx()
                            val c1x = if (isRight) startX + 90.dp.toPx() else startX - 90.dp.toPx()
                            val c2x = if (isRight) endX - 80.dp.toPx() else endX + 80.dp.toPx()

                            val branchPath = Path().apply {
                                moveTo(startX, startY)
                                cubicTo(c1x, startY, c2x, endY, endX, endY)
                            }
                            drawPath(
                                path = branchPath,
                                color = sec.color.copy(alpha = 0.78f),
                                style = Stroke(width = 3.dp.toPx())
                            )

                            if (sec.id !in collapsedBranches) {
                                val items = data.sectionItems[sec.id].orEmpty()
                                val totalH = (items.size - 1) * LEAF_SPACING
                                val topY = branchY - totalH / 2f
                                val leafAnchorX = if (isRight) branchX + LEAF_OFFSET_X else branchX - LEAF_OFFSET_X
                                val exitX = (if (isRight) branchX + BRANCH_W / 2f else branchX - BRANCH_W / 2f).dp.toPx()
                                val lxPx = leafAnchorX.dp.toPx()

                                items.forEachIndexed { i, _ ->
                                    val lyPx = (topY + i * LEAF_SPACING).dp.toPx()
                                    val lc1 = if (isRight) exitX + 34.dp.toPx() else exitX - 34.dp.toPx()
                                    val lc2 = if (isRight) lxPx - 34.dp.toPx() else lxPx + 34.dp.toPx()
                                    val leafPath = Path().apply {
                                        moveTo(exitX, endY)
                                        cubicTo(lc1, endY, lc2, lyPx, lxPx, lyPx)
                                    }
                                    drawPath(
                                        path = leafPath,
                                        color = sec.color.copy(alpha = 0.52f),
                                        style = Stroke(width = 1.6.dp.toPx())
                                    )
                                }
                            }
                        }
                    }
                    drawSideLines(rightSecs, rightYs, isRight = true)
                    drawSideLines(leftSecs, leftYs, isRight = false)
                }

                // Central Node
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(2.dp, data.subject.accentColor),
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = with(density) { (CENTER_X - CENTER_NODE_W / 2f).dp.toPx() }.roundToInt(),
                                y = with(density) { (centerY - CENTER_NODE_H / 2f).dp.toPx() }.roundToInt()
                            )
                        }
                        .size(width = CENTER_NODE_W.dp, height = CENTER_NODE_H.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.horizontalGradient(listOf(BgCard, BgElevated)))
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = data.subject.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = TextMain,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${data.subject.subtitle} · ${data.stats.progressPercent}% complete",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = data.subject.accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Branch Cards & Leaf Topics
                listOf(Triple(rightSecs, rightYs, true), Triple(leftSecs, leftYs, false))
                    .forEach { (secs, yList, isRight) ->
                        secs.forEachIndexed { idx, sec ->
                            val branchX = if (isRight) CENTER_X + BRANCH_OFFSET_X else CENTER_X - BRANCH_OFFSET_X
                            val branchY = yList.getOrElse(idx) { centerY }
                            val items = data.sectionItems[sec.id].orEmpty()
                            val done = items.count { it.completed }
                            val isCollapsed = sec.id in collapsedBranches

                            Surface(
                                onClick = { onToggleBranch(sec.id) },
                                shape = RoundedCornerShape(14.dp),
                                color = BgCard,
                                border = BorderStroke(2.dp, sec.color),
                                shadowElevation = 6.dp,
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            x = with(density) { (branchX - BRANCH_W / 2f).dp.toPx() }.roundToInt(),
                                            y = with(density) { (branchY - BRANCH_H / 2f).dp.toPx() }.roundToInt()
                                        )
                                    }
                                    .size(width = BRANCH_W.dp, height = BRANCH_H.dp)
                                    .testTag("mm_branch_${sec.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = sec.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextMain,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isCollapsed) "+" else "−",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 13.sp,
                                            color = TextMuted
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(5.dp),
                                            color = sec.color.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = sec.tag,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp,
                                                color = sec.color,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.weight(1f))
                                        Text(
                                            text = "$done/${items.size}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            color = AccentGreen
                                        )
                                    }
                                }
                            }

                            if (!isCollapsed) {
                                val totalH = (items.size - 1) * LEAF_SPACING
                                val topY = branchY - totalH / 2f
                                val leafAnchorX = if (isRight) branchX + LEAF_OFFSET_X else branchX - LEAF_OFFSET_X
                                val leafLeft = if (isRight) leafAnchorX else leafAnchorX - LEAF_W

                                items.forEachIndexed { i, item ->
                                    val ly = topY + i * LEAF_SPACING
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = BgPrimary.copy(alpha = 0.96f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (item.completed) AccentGreen.copy(alpha = 0.55f) else BorderSlate
                                        ),
                                        modifier = Modifier
                                            .offset {
                                                IntOffset(
                                                    x = with(density) { leafLeft.dp.toPx() }.roundToInt(),
                                                    y = with(density) { (ly - LEAF_H / 2f).dp.toPx() }.roundToInt()
                                                )
                                            }
                                            .size(width = LEAF_W.dp, height = LEAF_H.dp)
                                            .clickable { onToggleTopic(item) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(if (item.completed) AccentGreen else BgPrimary)
                                                    .border(
                                                        1.dp,
                                                        if (item.completed) AccentGreen else BorderSubtle,
                                                        RoundedCornerShape(4.dp)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (item.completed) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = null,
                                                        tint = BgPrimary,
                                                        modifier = Modifier.size(10.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(7.dp))
                                            Text(
                                                text = item.title,
                                                fontSize = 11.sp,
                                                color = if (item.completed) TextMuted else TextMain,
                                                textDecoration = if (item.completed) TextDecoration.LineThrough else TextDecoration.None,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (item.note.isNotBlank()) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .background(com.example.ui.theme.AccentYellow, RoundedCornerShape(3.dp))
                                                        .clickable { onOpenNote(item) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
            }
        }

        // Floating Toolbar (top-left)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = BgCard.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, BorderSlate),
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                IconButton(
                    onClick = { scale = (scale - 0.14f).coerceIn(0.28f, 1.5f) },
                    modifier = Modifier.testTag("mm_zoom_out")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Remove,
                        contentDescription = stringResource(R.string.cd_zoom_out),
                        tint = TextMain,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = "${(scale * 100f).roundToInt()}%",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentBlue
                )
                IconButton(
                    onClick = { scale = (scale + 0.14f).coerceIn(0.28f, 1.5f) },
                    modifier = Modifier.testTag("mm_zoom_in")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = stringResource(R.string.cd_zoom_in),
                        tint = TextMain,
                        modifier = Modifier.size(18.dp)
                    )
                }
                HorizontalDivider(
                    modifier = Modifier
                        .height(22.dp)
                        .width(1.dp),
                    color = BorderSlate
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { centerMap() }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("mm_center_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.mind_map_center),
                        style = MaterialTheme.typography.labelLarge,
                        color = TextMain
                    )
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AccentBlue.copy(alpha = 0.18f))
                        .clickable(onClick = onToggleAllBranches)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("mm_toggle_all_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.mind_map_toggle_all),
                        style = MaterialTheme.typography.labelLarge,
                        color = AccentBlue
                    )
                }
            }
        }

        // Subtle Gesture Hint (bottom)
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = BgCard.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, BorderSlate),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp)
        ) {
            Text(
                text = stringResource(R.string.mind_map_hint),
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}
