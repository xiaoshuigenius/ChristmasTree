package com.example.christmastree.content

import android.util.Log
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

/** 雪花数量。 */
private const val SNOW_COUNT = 50

/** 雪花半径（米）。 */
private const val FLAKE_RADIUS = 0.025f

/** 雪花下落速度（米/秒）。 */
private const val FALL_SPEED = 0.25f

/** 雪花横向漂移幅度。 */
private const val DRIFT_RANGE = 0.15f

/** 雪花活动范围（内容空间，米）。 */
private const val SNOW_AREA_WIDTH = 1.6f
private const val SNOW_AREA_DEPTH = 1.2f
private const val SNOW_TOP = 1.2f
private const val SNOW_BOTTOM = -0.6f

/**
 * 飘雪效果：触发后雪花从树顶落下，落到底部后循环回顶部。
 * 再次触发可停止。
 */
class SnowEffect(
    private val content: SpatialViewContent,
    private val anchor: Vector3,
) {
    private val flakes = mutableListOf<Entity>()
    private val velocities = mutableListOf<Vector3>()
    private var updateJob: Job? = null
    private var running = false

    val isRunning: Boolean get() = running

    /** 切换飘雪状态。 */
    fun toggle() {
        Log.i("SnowEffect", "toggle called, running=$running")
        if (running) stop() else start()
    }

    private fun start() {
        if (running) return
        running = true
        if (flakes.isEmpty()) createFlakes()
        flakes.forEach { it.components[TransformComponent::class.java]?.setScaleVector(Vector3.ONE) }
        Log.i("SnowEffect", "started, flakes=${flakes.size}")
        updateJob = CoroutineScope(Dispatchers.Main).launch {
            while (isActive && running) {
                updatePositions()
                delay(16)
            }
        }
    }

    private fun stop() {
        running = false
        updateJob?.cancel()
        updateJob = null
        flakes.forEach { it.components[TransformComponent::class.java]?.setScaleVector(Vector3.ZERO) }
    }

    private fun createFlakes() {
        val random = Random(42)
        val material = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4.fromSRGBHex("#FFFFFF"))
        }
        // 六角形雪花：3 个交叉扁平盒子，旋转 0°/60°/120°
        val mesh = MeshResource.createBox(Vector3(FLAKE_RADIUS * 2, 0.003f, FLAKE_RADIUS * 0.3f), 0f)
        repeat(SNOW_COUNT) { index ->
            val flake = Entity().apply {
                setName("snowflake_$index")
                // 3 个交叉盒子组成六角形
                repeat(3) { arm ->
                    val armEntity = Entity().apply {
                        components.set(ModelComponent(mesh, material))
                        components[TransformComponent::class.java]
                            ?.setEulerAngles(com.pico.spatial.core.math.EulerAngles(0f, arm * 60f, 0f))
                    }
                    addChild(armEntity)
                }
                components[TransformComponent::class.java]?.setPosition(randomPosition(random))
            }
            content.addEntity(flake)
            flakes += flake
            velocities += Vector3(
                (random.nextFloat() - 0.5f) * DRIFT_RANGE,
                -FALL_SPEED * (0.7f + random.nextFloat() * 0.6f),
                (random.nextFloat() - 0.5f) * DRIFT_RANGE,
            )
        }
    }

    private fun updatePositions() {
        val random = Random(System.currentTimeMillis())
        flakes.forEachIndexed { index, flake ->
            val transform = flake.components[TransformComponent::class.java] ?: return@forEachIndexed
            val pos = transform.position
            val vel = velocities[index]
            var y = pos.y + vel.y * 0.016f
            var x = pos.x + vel.x * 0.016f
            var z = pos.z + vel.z * 0.016f
            if (y < anchor.y + SNOW_BOTTOM) {
                y = anchor.y + SNOW_TOP
                x = anchor.x + (random.nextFloat() - 0.5f) * SNOW_AREA_WIDTH
                z = anchor.z + (random.nextFloat() - 0.5f) * SNOW_AREA_DEPTH
            }
            transform.setPosition(Vector3(x, y, z))
        }
    }

    private fun randomPosition(random: Random): Vector3 = Vector3(
        anchor.x + (random.nextFloat() - 0.5f) * SNOW_AREA_WIDTH,
        anchor.y + SNOW_BOTTOM + random.nextFloat() * (SNOW_TOP - SNOW_BOTTOM),
        anchor.z + (random.nextFloat() - 0.5f) * SNOW_AREA_DEPTH,
    )

    /** 树移动后同步雪花区域。 */
    fun updateAnchor(anchor: Vector3) {
        // 雪花位置已经在 updatePositions 中基于 anchor 计算，无需额外处理
    }

    fun dispose() {
        stop()
        flakes.forEach { it.destroy() }
        flakes.clear()
        velocities.clear()
    }
}
