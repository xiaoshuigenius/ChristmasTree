package com.example.christmastree.content

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** 场景统一色板，禁止在别处硬编码颜色。 */
private object Palette {
    const val NIGHT = "#0B1A2E"
    const val STAR = "#EAF2FF"
    const val SNOW_FLAKE = "#FFFFFF"
    const val ISLAND_TOP = "#12402C"
    const val ISLAND_BODY = "#0A2619"
    const val SNOW = "#EDE7DA"
    const val TRUNK = "#4A3421"
    const val TIER_DARK = "#0E5232"
    const val TIER_MID = "#136B41"
    const val TIER_LIGHT = "#1A8450"
    const val GOLD = "#E3B04B"
    const val BERRY = "#B23A3A"
    const val CREAM = "#F1E4C8"
    const val PLUM = "#6B3F69"
    const val DEEP_BLUE = "#2F4E7A"
}

/** 灯带配色方案：暖黄、多彩、冷白、红绿。 */
private val LIGHT_SCHEMES = listOf(
    listOf("#FFD98A", "#FFE3B0", "#FFC46B"),  // 暖黄
    listOf("#FF6B6B", "#4ECDC4", "#45B7D1", "#96CEB4", "#FFEAA7", "#DDA0DD"),  // 多彩
    listOf("#EAF2FF", "#B8D4F0", "#8FB8E0"),  // 冷白
    listOf("#FF4444", "#44FF44", "#FFD700"),  // 红绿金
)

/** 当前灯带配色索引。 */
private var lightSchemeIndex = 0

/** 彩球配色，仅用于程序化回退树。 */
private val ORNAMENT_COLORS = listOf(
    Palette.BERRY, Palette.GOLD, Palette.CREAM, Palette.PLUM, Palette.DEEP_BLUE
)

private data class Tier(
    val radius: Float,
    val height: Float,
    val baseY: Float,
    val color: String,
)

private val TIERS = listOf(
    Tier(radius = 0.78f, height = 0.92f, baseY = 0.30f, color = Palette.TIER_DARK),
    Tier(radius = 0.60f, height = 0.82f, baseY = 0.78f, color = Palette.TIER_MID),
    Tier(radius = 0.42f, height = 0.72f, baseY = 1.26f, color = Palette.TIER_LIGHT),
)

/**
 * 参考图生成的整组场景（树 + 礼物 + 底座）：
 * 包围盒 1.894 × 1.661 × 1.898 m，最低点 y = -0.828。
 */
private const val TREE_MODEL_ASSET = "asset://models/xmas_tree.glb"
private const val TREE_MODEL_WIDTH = 1.894f
private const val TREE_MODEL_MIN_Y = -0.828f

/** 设计空间里模型的目标宽度，窗口体缩放以此为准。 */
private const val DESIGN_WIDTH = 2.55f

/** 设计空间总高度，用于把整棵场景缩进窗口体。 */
private const val DESIGN_HEIGHT = 2.60f

/** 树冠可用高度区间（treeRoot 局部空间），低于底部会飘到礼物区，高于顶部会越过树尖。 */
private const val CANOPY_BOTTOM = 0.46f
private const val CANOPY_TOP = 2.10f

/**
 * 树冠半径剖面：由 xmas_tree.glb 的顶点按高度分带统计出的最大半径，
 * 已换算到 treeRoot 局部空间（模型缩放 1.346）。
 */
private val CANOPY_PROFILE = listOf(
    0.37f to 0.79f,
    0.58f to 0.68f,
    0.72f to 0.65f,
    0.85f to 0.66f,
    0.98f to 0.58f,
    1.12f to 0.55f,
    1.25f to 0.48f,
    1.38f to 0.39f,
    1.52f to 0.36f,
    1.65f to 0.33f,
    1.79f to 0.23f,
    1.92f to 0.15f,
    2.19f to 0.15f,
)

/** 线性插值取指定高度处的树冠半径。 */
internal fun canopyRadius(y: Float): Float {
    val first = CANOPY_PROFILE.first()
    val last = CANOPY_PROFILE.last()
    if (y <= first.first) return first.second
    if (y >= last.first) return last.second
    for (index in 1 until CANOPY_PROFILE.size) {
        val (y1, r1) = CANOPY_PROFILE[index]
        if (y <= y1) {
            val (y0, r0) = CANOPY_PROFILE[index - 1]
            return r0 + (r1 - r0) * ((y - y0) / (y1 - y0))
        }
    }
    return last.second
}

class ChristmasSceneState {
    private var root: Entity? = null
    private var treeModel: Entity? = null
    private val resources = mutableMapOf<String, Any>()

    /** 树根当前的偏航角（度），拖拽旋转时更新。 */
    private var yaw = 0f

    /** 树根在内容空间的位置与缩放，供彩球玩法同步。 */
    private var anchor = Vector3.ZERO
    private var fitScale = 1f

    /** 已挂彩球数量，供 Compose 侧展示。 */
    var placedCount by mutableIntStateOf(0)
        private set

    /** 彩球总数。 */
    var totalCount by mutableIntStateOf(0)
        private set

    /** 挂彩球玩法，场景构建完成后可用。 */
    var game: OrnamentGame? = null
        private set

    /** 飘雪效果。 */
    var snow: SnowEffect? = null
        private set

    private fun mesh(key: String, factory: () -> MeshResource): MeshResource =
        resources.getOrPut("mesh:$key") { factory() } as MeshResource

    private fun material(key: String, hex: String): UnlitMaterial =
        resources.getOrPut("mat:$key") {
            UnlitMaterial.create(BlendingMode.OPAQUE).apply {
                setBaseColor(Color4.fromSRGBHex(hex))
            }
        } as UnlitMaterial

    /** 构建场景；重复调用不会堆叠，已存在时直接返回。 */
    suspend fun build(content: SpatialViewContent): Entity {
        root?.let { return it }

        val treeRoot = Entity().apply { setName("christmas_tree_root") }

        // 星点与飘雪：先做静态分布，动画后续接系统
        val random = kotlin.random.Random(7)
        repeat(12) { index ->
            treeRoot.addChild(
                primitive(
                    meshKey = "star_dot",
                    mesh = { mesh("star_dot") { MeshResource.createSphere(0.014f) } },
                    materialKey = "star_dot",
                    hex = Palette.STAR,
                    position = Vector3(
                        random.nextFloat() * 2.4f - 1.2f,
                        0.4f + random.nextFloat() * 2.1f,
                        -1.47f,
                    ),
                    name = "star_dot_$index",
                )
            )
        }
        repeat(10) { index ->
            treeRoot.addChild(
                primitive(
                    meshKey = "snow",
                    mesh = { mesh("snow") { MeshResource.createSphere(0.020f) } },
                    materialKey = "snow",
                    hex = Palette.SNOW_FLAKE,
                    position = Vector3(
                        random.nextFloat() * 2.2f - 1.1f,
                        0.2f + random.nextFloat() * 2.2f,
                        -1.0f + random.nextFloat() * 1.8f,
                    ),
                    name = "snow_$index",
                )
            )
        }

        // 优先使用参考图生成的整组模型；缺失时退回程序化岛 + 圆锥树
        val model = loadModel(TREE_MODEL_ASSET)
        if (model != null) {
            val scale = DESIGN_WIDTH / TREE_MODEL_WIDTH
            model.components[TransformComponent::class.java]?.apply {
                setScaleVector(Vector3(scale, scale, scale))
                setPosition(Vector3(0f, -TREE_MODEL_MIN_Y * scale, 0f))
            }
            // 给底盘区域生成碰撞体，让整棵树可以被拖拽/旋转
            model.createCollisionShapes(true)
            enableTreeHits(model)
            treeRoot.addChild(model)
            treeModel = model
            addFairyLights(treeRoot)
        } else {
            addIsland(treeRoot)
            addFallbackTree(treeRoot)
        }

        // 三盏暖色补光，供 PBR 资产使用
        listOf(
            Triple(Vector3(-0.90f, 1.70f, 0.70f), Palette.GOLD, 2.4f),
            Triple(Vector3(0.90f, 1.40f, 0.70f), "#FF8A5B", 2.0f),
            Triple(Vector3(0f, 2.40f, 0.60f), Palette.CREAM, 2.6f),
        ).forEachIndexed { index, (position, hex, intensity) ->
            val light = Entity().apply { setName("fill_light_$index") }
            light.components[TransformComponent::class.java]?.setPosition(position)
            light.components.set(PointLightComponent(Color4.fromSRGBHex(hex), intensity, 4.0f))
            treeRoot.addChild(light)
        }

        // 缩放进窗口体积：SpatialView 内容一旦超出容器体就会被整体裁剪
        val localSpace = content.localSpatialCoordinateSpace
        val corner = content.convertPosition(Vector3.ZERO, ViewCoordinateSpace.Local, localSpace)
        val limitY = abs(corner.y) * 0.88f
        fitScale = (limitY * 2f) / DESIGN_HEIGHT
        anchor = Vector3(0f, -limitY, 0f)
        treeRoot.components[TransformComponent::class.java]?.apply {
            setScaleVector(Vector3(fitScale, fitScale, fitScale))
            setPosition(anchor)
        }
        Log.i(
            "ChristmasScene",
            "viewHalfExtent=(${abs(corner.x)}, ${abs(corner.y)}, ${abs(corner.z)}) " +
                "fitScale=$fitScale modelLoaded=${model != null}",
        )

        content.addEntity(treeRoot)
        root = treeRoot

        // 挂彩球玩法：彩球与挂点直挂内容空间，拖拽位移可以直接叠加
        val ornamentGame = OrnamentGame(
            content = content,
            anchor = Vector3(0f, -limitY, 0f),
            scale = fitScale,
            onCountChanged = { placed, total ->
                placedCount = placed
                totalCount = total
            },
            onComplete = { celebrate() },
        )
        ornamentGame.build()
        game = ornamentGame

        // 飘雪效果：默认关闭，由手势或手柄触发
        snow = SnowEffect(content, anchor)
        return treeRoot
    }

    /** 判断目标实体是否是待挂彩球（用于区分拖拽树与拖拽彩球）。 */
    fun isOrnament(target: Entity?): Boolean = game?.isOrnament(target) == true

    /** 判断目标实体是否属于圣诞树（用于区分拖拽树与拖拽彩球）。 */
    fun isTree(target: Entity?): Boolean {
        if (target == null) return false
        // 彩球不是树
        if (isOrnament(target)) return false
        // 其他实体（包括模型、挂点、空白）都视为树，让拖拽可以旋转
        return true
    }

    /** 拖拽树/底部圆盘：按横向拖拽距离旋转整棵树，彩球与挂点同步跟随。 */
    fun onTreeDrag(content: SpatialViewContent, dragAmount: com.pico.spatial.ui.geometry.Offset3D) {
        val treeRoot = root ?: return
        // 横向拖拽转为 Y 轴旋转，灵敏度：每像素 0.5 度
        val rotationDelta = dragAmount.x * 0.5f
        if (rotationDelta != 0f) {
            yaw += rotationDelta
            treeRoot.components[TransformComponent::class.java]
                ?.setEulerAngles(EulerAngles(0f, yaw, 0f))
            game?.updateRootTransform(anchor, fitScale, yaw)
        }
    }

    /** 双指缩放/平移：保留平移功能供需要时使用。 */
    fun onTreePan(content: SpatialViewContent, dragAmount: com.pico.spatial.ui.geometry.Offset3D) {
        val treeRoot = root ?: return
        val transform = treeRoot.components[TransformComponent::class.java] ?: return
        val localSpace = content.localSpatialCoordinateSpace
        val origin = content.convertPosition(Vector3.ZERO, ViewCoordinateSpace.Local, localSpace)
        val end = content.convertPosition(
            Vector3(dragAmount.x, dragAmount.y, dragAmount.z),
            ViewCoordinateSpace.Local,
            localSpace,
        )
        val delta = Vector3(end.x - origin.x, end.y - origin.y, end.z - origin.z)
        val position = transform.position
        anchor = Vector3(position.x + delta.x, position.y + delta.y, position.z + delta.z)
        transform.setPosition(anchor)
        game?.updateRootTransform(anchor, fitScale, yaw)
    }

    /** 旋转树：绕 Y 轴旋转，彩球与挂点同步跟随。 */
    fun onTreeRotate(rotationDegrees: Float) {
        val treeRoot = root ?: return
        yaw += rotationDegrees
        treeRoot.components[TransformComponent::class.java]
            ?.setEulerAngles(EulerAngles(0f, yaw, 0f))
        game?.updateRootTransform(anchor, fitScale, yaw)
    }

    /** 全部挂满：把灯串整体点亮到暖白，作为完成反馈。 */
    private fun celebrate() {
        listOf("fairy_light_0", "fairy_light_1", "fairy_light_2").forEach { key ->
            (resources["mat:$key"] as? UnlitMaterial)?.setBaseColor(Color4.fromSRGBHex("#FFF3CE"))
        }
    }

    /** 暖色灯串：沿树冠表面螺旋分布的小发光球，模拟参考图里的暖黄灯点。 */
    private fun addFairyLights(treeRoot: Entity) {
        val count = 60
        val scheme = LIGHT_SCHEMES[lightSchemeIndex]
        for (index in 0 until count) {
            val t = index / (count - 1f)
            val y = CANOPY_BOTTOM + t * (CANOPY_TOP - CANOPY_BOTTOM)
            // 贴住真实树冠轮廓并略微内收，避免灯点飘在枝叶外侧
            val radius = canopyRadius(y) * 0.95f
            val angle = t * 5f * 2f * Math.PI.toFloat()
            val tone = index % scheme.size
            val color = scheme[tone]
            val lightEntity = primitive(
                meshKey = "fairy_light",
                mesh = { mesh("fairy_light") { MeshResource.createSphere(0.032f) } },
                materialKey = "fairy_light_$index",
                hex = color,
                position = Vector3(
                    cos(angle) * radius,
                    y,
                    sin(angle) * radius,
                ),
                name = "fairy_light_$index",
            )
            treeRoot.addChild(lightEntity)

            // 每 5 颗灯串添加一个真实点光源，让灯带真正发光
            if (index % 5 == 0) {
                val light = Entity().apply {
                    setName("fairy_light_glow_$index")
                    components[TransformComponent::class.java]?.setPosition(Vector3.ZERO)
                    components.set(
                        PointLightComponent(
                            Color4.fromSRGBHex(color),
                            0.35f,
                            0.28f,
                        )
                    )
                }
                lightEntity.addChild(light)
            }
        }
    }

    /** 切换灯带配色。 */
    fun cycleLightScheme() {
        lightSchemeIndex = (lightSchemeIndex + 1) % LIGHT_SCHEMES.size
        val scheme = LIGHT_SCHEMES[lightSchemeIndex]
        root?.let { treeRoot ->
            // 遍历灯串实体，更新颜色
            for (index in 0 until 60) {
                val entity = treeRoot.findEntity("fairy_light_$index") ?: continue
                val tone = index % scheme.size
                val color = scheme[tone]

                // 重新创建材质并设置到 ModelComponent
                val mesh = mesh("fairy_light") { MeshResource.createSphere(0.032f) }
                val material = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
                    setBaseColor(Color4.fromSRGBHex(color))
                }
                entity.components.set(ModelComponent(mesh, material))

                // 同步更新点光源颜色
                entity.findEntity("fairy_light_glow_$index")?.let { light ->
                    light.components.set(
                        PointLightComponent(
                            Color4.fromSRGBHex(color),
                            0.35f,
                            0.28f,
                        )
                    )
                }
            }
        }
    }

    /** 浮动绿岛：仅在回退场景里使用。 */
    private fun addIsland(treeRoot: Entity) {
        treeRoot.addChild(
            primitive(
                meshKey = "island_top",
                mesh = { mesh("island_top") { MeshResource.createCylinder(1.55f, 0.10f) } },
                materialKey = "island_top",
                hex = Palette.ISLAND_TOP,
                position = Vector3(0f, 0.05f, 0f),
                name = "island_top",
            )
        )
        treeRoot.addChild(
            primitive(
                meshKey = "island_body",
                mesh = { mesh("island_body") { MeshResource.createCylinder(1.52f, 0.18f) } },
                materialKey = "island_body",
                hex = Palette.ISLAND_BODY,
                position = Vector3(0f, -0.04f, 0f),
                name = "island_body",
            )
        )
    }

    /** 程序化回退树：三层圆锥 + 彩球 + 交叉薄盒星星。 */
    private fun addFallbackTree(treeRoot: Entity) {
        treeRoot.addChild(
            primitive(
                meshKey = "trunk",
                mesh = { mesh("trunk") { MeshResource.createCylinder(0.10f, 0.40f) } },
                materialKey = "trunk",
                hex = Palette.TRUNK,
                position = Vector3(0f, 0.24f, 0f),
                name = "trunk",
            )
        )
        TIERS.forEachIndexed { index, tier ->
            treeRoot.addChild(
                primitive(
                    meshKey = "cone_$index",
                    mesh = { mesh("cone_$index") { MeshResource.createCone(tier.radius, tier.height) } },
                    materialKey = "cone_$index",
                    hex = tier.color,
                    position = Vector3(0f, tier.baseY + tier.height / 2f, 0f),
                    name = "tier_$index",
                )
            )
        }

        var ornamentIndex = 0
        TIERS.forEachIndexed { tierIndex, tier ->
            val count = 7 - tierIndex
            val ringRadius = tier.radius * 0.72f
            val ringY = tier.baseY + tier.height * 0.46f
            val ballRadius = 0.095f - tierIndex * 0.010f
            for (i in 0 until count) {
                val angle = (i.toFloat() / count) * 2f * Math.PI.toFloat() + tierIndex * 0.6f
                treeRoot.addChild(
                    primitive(
                        meshKey = "ball_$tierIndex",
                        mesh = { mesh("ball_$tierIndex") { MeshResource.createSphere(ballRadius) } },
                        materialKey = "ball_${ornamentIndex % ORNAMENT_COLORS.size}",
                        hex = ORNAMENT_COLORS[ornamentIndex % ORNAMENT_COLORS.size],
                        position = Vector3(cos(angle) * ringRadius, ringY, sin(angle) * ringRadius),
                        name = "ornament_$ornamentIndex",
                    )
                )
                ornamentIndex++
            }
        }

        val starY = TIERS.last().baseY + TIERS.last().height + 0.16f
        repeat(2) { index ->
            val box = primitive(
                meshKey = "star_$index",
                mesh = { mesh("star_$index") { MeshResource.createBox(Vector3(0.30f, 0.30f, 0.05f), 0f) } },
                materialKey = "star",
                hex = Palette.GOLD,
                position = Vector3(0f, starY, 0f),
                name = "star_$index",
            )
            box.components[TransformComponent::class.java]
                ?.setEulerAngles(EulerAngles(0f, index * 45f, 45f))
            treeRoot.addChild(box)
        }
    }

    /** 给模型及其子节点开启交互命中。 */
    private fun enableTreeHits(entity: Entity) {
        if (entity.components.has(CollisionComponent::class.java)) {
            entity.components.set(InteractableComponent())
            entity.components.set(HoverEffectComponent())
        }
        entity.getChildren().forEach { enableTreeHits(it) }
    }

    /** 切换飘雪状态。 */
    fun toggleSnow() {
        snow?.toggle()
    }

    /** 释放场景持有的实体与资源。 */
    fun dispose() {
        snow?.dispose()
        snow = null
        game?.dispose()
        game = null
        root?.takeIf { it.valid }?.destroy()
        root = null
        treeModel = null
        resources.clear()
    }

    private suspend fun loadModel(asset: String): Entity? = try {
        Entity.loadSuspend(asset)
    } catch (error: Throwable) {
        Log.e("ChristmasScene", "load $asset failed", error)
        null
    }

    private fun primitive(
        meshKey: String,
        mesh: () -> MeshResource,
        materialKey: String,
        hex: String,
        position: Vector3,
        name: String,
    ): Entity = Entity().apply {
        setName(name)
        components.set(ModelComponent(mesh(), material(materialKey, hex)))
        components[TransformComponent::class.java]?.setPosition(position)
    }
}
