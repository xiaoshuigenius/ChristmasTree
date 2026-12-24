package com.example.christmastree.content

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialRotateGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialScaleGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.foundation.geometry.RotationAxis3D

@Composable
fun HomeVolume() {
    val scene = remember { ChristmasSceneState() }
    val context = LocalContext.current
    var content: SpatialViewContent? = null

    Box(modifier = Modifier.fillMaxSize()) {
        SpatialView(
            modifier = Modifier
                .fillMaxSize()
                // 拖拽：区分拖树与拖彩球，快速向右拖动视为挥手切换灯带颜色
                .pointerInput(context, scene) {
                    var dragStartTime = 0L
                    var dragTotalX = 0f
                    detectSpatialDragGesture(
                        context = context,
                        targetedToEntity = TargetEntity.any(),
                        onDragStart = { _, value ->
                            dragStartTime = System.currentTimeMillis()
                            dragTotalX = 0f
                            if (!scene.isTree(value.targetEntity)) {
                                scene.game?.onDragStart(value)
                            }
                        },
                        onDrag = { value ->
                            dragTotalX += value.dragAmount.x
                            if (scene.isTree(value.targetEntity)) {
                                content?.let { scene.onTreeDrag(it, value.dragAmount) }
                            } else {
                                scene.game?.onDrag(value)
                            }
                        },
                        onDragEnd = { value ->
                            val duration = System.currentTimeMillis() - dragStartTime
                            // 快速向右挥手：300ms 内横向位移超过 200 像素
                            if (duration < 300 && dragTotalX > 200) {
                                scene.cycleLightScheme()
                                Log.i("HomeVolume", "wave right detected, cycle light")
                            } else if (!scene.isTree(value.targetEntity)) {
                                scene.game?.onDragEnd(value)
                            }
                        },
                        onDragCancel = { value ->
                            if (!scene.isTree(value.targetEntity)) {
                                scene.game?.onDragEnd(value)
                            }
                        },
                    )
                }
                // 旋转：双指/双手柄旋转整棵树
                .pointerInput(context, scene) {
                    detectSpatialRotateGesture(
                        context = context,
                        targetedToEntity = TargetEntity.any(),
                        constraintsRotationAxis = RotationAxis3D.Y,
                    ) { value ->
                        if (scene.isTree(value.targetEntity)) {
                            scene.onTreeRotate(value.rotation.degree)
                        }
                    }
                }
                // 拇指食指捏合：触发/停止飘雪
                .pointerInput(context, scene) {
                    detectSpatialScaleGesture(
                        context = context,
                    ) { value ->
                        Log.i("HomeVolume", "pinch detected, scale=${value.scaleValue}")
                        scene.toggleSnow()
                    }
                }
                // 点一下/捏合：彩球挂树，其他区域（包括树）触发飘雪
                .pointerInput(context, scene) {
                    detectSpatialTapGesture(
                        context = context,
                        targetedToEntity = TargetEntity.any(),
                    ) { value ->
                        Log.i("HomeVolume", "tap target=${value.targetEntity?.getName()}")
                        // 彩球优先挂树
                        val handled = scene.game?.onTap(value) ?: false
                        if (!handled) {
                            // 其他任何地方（包括树、空白）捏合/点击都触发雪花
                            scene.toggleSnow()
                        }
                    }
                },
        ) { viewContent, _ ->
            content = viewContent
            scene.build(viewContent)
        }

        val total = scene.totalCount
        val placed = scene.placedCount
        if (total > 0) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 28.dp)
                    .background(Color(0x99101828), RoundedCornerShape(14.dp))
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(
                    text = if (placed >= total) "圣诞快乐" else "已挂彩球 $placed / $total",
                    style = TextStyle(color = Color(0xFFF6E7C4), fontSize = 40.sp),
                )
                BasicText(
                    text = if (placed >= total) "整棵树都亮起来了" else "点彩球挂树，捏合出雪花，挥手换灯色",
                    style = TextStyle(color = Color(0xE6D6E8DA), fontSize = 22.sp),
                )
            }
        }
    }

    DisposableEffect(scene) {
        onDispose { scene.dispose() }
    }
}
