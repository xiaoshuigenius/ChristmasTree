package com.example.christmastree.content

import android.util.Log
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.PointLightComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.ViewCoordinateSpace
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.gesture.SpatialDragValue
import com.pico.spatial.ui.foundation.gesture.SpatialTapValue
import com.pico.spatial.ui.geometry.Offset3D
import kotlin.math.cos
import kotlin.math.sin

/** 待挂彩球半径（内容空间，米）。 */
private const val ORNAMENT_RADIUS = 0.014f

/** 挂点圆环半径。 */
private const val HOOK_RADIUS = 0.026f

/** 松手时离挂点多近算吸附成功（米）。 */
private const val SNAP_DISTANCE = 0.10f

/** 拖拽中高亮挂点的触发距离（米）。 */
private const val PREVIEW_DISTANCE = 0.14f

private const val TAG = "OrnamentGame"

/** 彩球配色：避开灯串的奶白，保证一眼能认出待挂的球。 */
private val ORNAMENT_TINTS = listOf("#C8453F", "#8E2F2F", "#3C6BA8", "#7A4A78", "#C74E77", "#D9A32E")

/**
 * 挂彩球玩法：彩球悬在树前待挂，抓住后靠近树冠挂点松手即可挂上。
 *
 * 所有位置都在内容空间（米）里计算，树根只负责把树冠局部坐标换算过来，
 * 这样拖拽量可以直接由 content.convertPosition 转换后加到位置上。
 */
class OrnamentGame(
    private val content: SpatialViewContent,
    /** 树根在内容空间的位移。 */
    private var anchor: Vector3,
    /** 树根整体缩放。 */
    private var scale: Float,
    /** 树根偏航角（度）。 */
    private var yaw: Float = 0f,
    private val onCountChanged: (placed: Int, total: Int) -> Unit,
    private val onComplete: () -> Unit,
) {
    private class Ornament(
        val entity: Entity,
        val localHome: Vector3,
        val label: String,
        val tint: String,
    ) {
        var hanging = false
        var localPosition: Vector3 = localHome
    }

    private class Hook(
        val entity: Entity,
        val material: UnlitMaterial,
        val localPosition: Vector3,
    ) {
        var filled = false
    }

    private val ornaments = mutableListOf<Ornament>()
    private val hooks = mutableListOf<Hook>()
    private var dragging: Ornament? = null
    private var activeHook = -1
    private var placed = 0

    /** 构建待挂彩球与树冠挂点；重复调用会被忽略。 */
    fun build() {
        if (ornaments.isNotEmpty() || hooks.isNotEmpty()) return

        // 树冠挂点：沿树冠高度铺开，全部位于正面扇形区（-60° 到 60°），避免背面看不到
        val heights = listOf(0.80f, 1.00f, 1.20f, 1.40f, 1.58f, 1.74f)
        val angles = listOf(-30f, 35f, -15f, 45f, 10f, -45f)
        heights.forEachIndexed { index, height ->
            // 略微超出树冠外沿，让圆环浮在枝叶外面，看得见也够得着
            val radius = canopyRadius(height) * 1.02f
            val angle = Math.toRadians(angles[index].toDouble()).toFloat()
            val local = Vector3(cos(angle) * radius, height, sin(angle) * radius)
            val position = toContent(local)
            val material = material("#6A5628")
            val marker = sphereEntity(
                name = "hang_hook_$index",
                mesh = MeshResource.createTorus(HOOK_RADIUS, 0.006f),
                material = material,
                position = position,
                colliderRadius = HOOK_RADIUS * 1.4f,
                interactable = false,
            )
            // 圆环转到朝向树下方的外侧，正面才能看到环孔
            marker.components[TransformComponent::class.java]
                ?.setEulerAngles(EulerAngles(90f, angles[index], 0f))
            hooks += Hook(marker, material, local)
        }

        // 待挂彩球：一排悬在树冠前方，伸手就能拿
        val count = ORNAMENT_TINTS.size
        ORNAMENT_TINTS.forEachIndexed { index, tint ->
            val local = Vector3((index - (count - 1) / 2f) * 0.34f, 0.98f, 1.30f)
            val position = toContent(local)
            val entity = sphereEntity(
                name = "ornament_$index",
                mesh = MeshResource.createSphere(ORNAMENT_RADIUS),
                material = material(tint),
                position = position,
                colliderRadius = ORNAMENT_RADIUS * 2.6f,
                interactable = true,
            )
            ornaments += Ornament(entity, local, "ornament_$index", tint)
        }

        onCountChanged(placed, hooks.size)
        Log.i(TAG, "built ornaments=${ornaments.size} hooks=${hooks.size} scale=$scale anchor=$anchor")
    }

    /** 能否由目标实体开始拖动。 */
    fun onDragStart(value: SpatialDragValue) {
        val ornament = ornamentOf(value.targetEntity) ?: return
        if (ornament.hanging) return
        dragging = ornament
        updateActiveHook()
    }

    /** 拖动过程：按指针位移推动彩球，并实时切换高亮挂点。 */
    fun onDrag(value: SpatialDragValue) {
        val ornament = dragging ?: return
        val delta = toContentDelta(value.dragAmount)
        if (delta.x == 0f && delta.y == 0f && delta.z == 0f) return
        moveBy(ornament, delta)
        updateActiveHook()
    }

    /** 松手：够近就吸附挂上，否则回弹到原位。 */
    fun onDragEnd(value: SpatialDragValue) {
        val ornament = dragging ?: return
        dragging = null
        val hookIndex = activeHook
        clearActiveHook()
        if (hookIndex >= 0 && !hooks[hookIndex].filled) {
            place(ornament, hooks[hookIndex])
        } else {
            ornament.localPosition = ornament.localHome
            ornament.entity.components[TransformComponent::class.java]
                ?.setPosition(toContent(ornament.localHome))
        }
    }

    /** 点选彩球直接挂到最近的空挂点，作为拖拽之外的一条稳妥路径。 */
    fun onTap(value: SpatialTapValue): Boolean {
        val ornament = ornamentOf(value.targetEntity) ?: return false
        if (ornament.hanging) return false
        val transform = ornament.entity.components[TransformComponent::class.java] ?: return false
        val current = transform.position
        val hook = hooks.filter { !it.filled }
            .minByOrNull { distance(toContent(it.localPosition), current) }
            ?: return false
        clearActiveHook()
        place(ornament, hook)
        return true
    }

    /** 树被拖拽/旋转后，同步所有彩球与挂点的内容空间位置。 */
    fun updateRootTransform(anchor: Vector3, scale: Float, yaw: Float) {
        this.anchor = anchor
        this.scale = scale
        this.yaw = yaw
        ornaments.forEach { ornament ->
            if (!ornament.hanging) {
                ornament.entity.components[TransformComponent::class.java]
                    ?.setPosition(toContent(ornament.localPosition))
            }
        }
        hooks.forEach { hook ->
            if (!hook.filled) {
                hook.entity.components[TransformComponent::class.java]
                    ?.setPosition(toContent(hook.localPosition))
            }
        }
    }

    fun dispose() {
        ornaments.forEach { it.entity.destroy() }
        hooks.forEach { it.entity.destroy() }
        ornaments.clear()
        hooks.clear()
        dragging = null
        activeHook = -1
    }

    private fun place(ornament: Ornament, hook: Hook) {
        val transform = ornament.entity.components[TransformComponent::class.java] ?: return
        val hookPosition = toContent(hook.localPosition)
        // 稍微推到挂点外侧，让球体贴在树冠表面而不是陷进去
        val outward = run {
            val dx = hookPosition.x - anchor.x
            val dz = hookPosition.z - anchor.z
            val length = kotlin.math.sqrt(dx * dx + dz * dz)
            if (length < 0.0001f) Vector3(0f, 0f, 0f)
            else Vector3(dx / length, 0f, dz / length)
        }
        val offset = ORNAMENT_RADIUS * 0.55f
        val placedPosition = Vector3(
            hookPosition.x + outward.x * offset,
            hookPosition.y - ORNAMENT_RADIUS * 0.8f,
            hookPosition.z + outward.z * offset,
        )
        transform.setPosition(placedPosition)
        ornament.localPosition = toLocal(placedPosition)
        ornament.hanging = true
        ornament.entity.components.remove(InteractableComponent::class.java)
        ornament.entity.components.remove(HoverEffectComponent::class.java)

        hook.filled = true
        hook.entity.components[TransformComponent::class.java]
            ?.setScaleVector(Vector3(0.001f, 0.001f, 0.001f))

        placed++
        onCountChanged(placed, hooks.size)
        if (placed == hooks.size) {
            glowAll()
            onComplete()
        }
        Log.i(TAG, "${ornament.label} hung, $placed/${hooks.size}")
    }

    /** 全部挂满：每颗彩球内部亮起同色系点光源。 */
    private fun glowAll() {
        ornaments.forEach { ornament ->
            val light = Entity().apply {
                setName("${ornament.label}_glow")
                components[TransformComponent::class.java]?.setPosition(Vector3.ZERO)
                components.set(
                    PointLightComponent(
                        Color4.fromSRGBHex(ornament.tint),
                        0.55f,
                        0.35f,
                    )
                )
            }
            ornament.entity.addChild(light)
        }
    }

    private fun updateActiveHook() {
        val ornament = dragging ?: return
        val position = ornament.entity.components[TransformComponent::class.java]?.position ?: return
        var best = -1
        var bestDistance = PREVIEW_DISTANCE
        hooks.forEachIndexed { index, hook ->
            if (hook.filled) return@forEachIndexed
            val d = distance(toContent(hook.localPosition), position)
            if (d < bestDistance) {
                bestDistance = d
                best = index
            }
        }
        if (best == activeHook) return
        clearActiveHook()
        activeHook = best
        if (best >= 0) {
            val hook = hooks[best]
            hook.material.setBaseColor(Color4.fromSRGBHex("#FFD98A"))
            hook.entity.components[TransformComponent::class.java]
                ?.setScaleVector(Vector3(1.7f, 1.7f, 1.7f))
        }
    }

    private fun clearActiveHook() {
        if (activeHook < 0) return
        val hook = hooks[activeHook]
        hook.material.setBaseColor(Color4.fromSRGBHex("#6A5628"))
        hook.entity.components[TransformComponent::class.java]
            ?.setScaleVector(Vector3(1f, 1f, 1f))
        activeHook = -1
    }

    private fun moveBy(ornament: Ornament, delta: Vector3) {
        val transform = ornament.entity.components[TransformComponent::class.java] ?: return
        val position = transform.position
        transform.setPosition(
            Vector3(position.x + delta.x, position.y + delta.y, position.z + delta.z)
        )
    }

    /** 指针位移在内容空间里的等价偏移。 */
    private fun toContentDelta(offset: Offset3D): Vector3 {
        val localSpace = content.localSpatialCoordinateSpace
        val origin = content.convertPosition(Vector3(0f, 0f, 0f), ViewCoordinateSpace.Local, localSpace)
        val end = content.convertPosition(
            Vector3(offset.x, offset.y, offset.z),
            ViewCoordinateSpace.Local,
            localSpace,
        )
        return Vector3(end.x - origin.x, end.y - origin.y, end.z - origin.z)
    }

    /** 树冠局部坐标换算到内容空间（含缩放与 Y 轴旋转）。 */
    private fun toContent(local: Vector3): Vector3 {
        val rad = Math.toRadians(yaw.toDouble()).toFloat()
        val cos = cos(rad)
        val sin = sin(rad)
        val x = local.x * scale
        val z = local.z * scale
        return Vector3(
            anchor.x + x * cos - z * sin,
            anchor.y + local.y * scale,
            anchor.z + x * sin + z * cos,
        )
    }

    /** 内容空间坐标换算回树冠局部坐标。 */
    private fun toLocal(world: Vector3): Vector3 {
        val rad = Math.toRadians((-yaw).toDouble()).toFloat()
        val cos = cos(rad)
        val sin = sin(rad)
        val x = world.x - anchor.x
        val z = world.z - anchor.z
        return Vector3(
            (x * cos - z * sin) / scale,
            (world.y - anchor.y) / scale,
            (x * sin + z * cos) / scale,
        )
    }

    /** 判断目标实体是否是待挂彩球。 */
    fun isOrnament(target: Entity?): Boolean {
        if (target == null) return false
        return ornaments.any { it.entity.id == target.id }
    }

    private fun ornamentOf(target: Entity?): Ornament? {
        if (target == null) return null
        return ornaments.firstOrNull { it.entity.id == target.id }
    }

    private fun distance(a: Vector3, b: Vector3): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        val dz = a.z - b.z
        return kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
    }

    private fun material(hex: String): UnlitMaterial =
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4.fromSRGBHex(hex))
        }

    private fun sphereEntity(
        name: String,
        mesh: MeshResource,
        material: UnlitMaterial,
        position: Vector3,
        colliderRadius: Float,
        interactable: Boolean,
    ): Entity {
        val entity = Entity().apply {
            setName(name)
            components.set(ModelComponent(mesh, material))
            components[TransformComponent::class.java]?.setPosition(position)
            components.set(
                CollisionComponent(
                    collisionShape = listOf(ShapeResource.createSphere(colliderRadius)),
                    physicsMaterial = PhysicsMaterialResource(),
                )
            )
            if (interactable) {
                components.set(InteractableComponent())
                components.set(HoverEffectComponent())
            }
        }
        content.addEntity(entity)
        return entity
    }
}
