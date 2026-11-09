package com.bustramnantes.app.presentation.common.map

import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.RectF
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.eq
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.step
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.expressions.Expression.switchCase
import org.maplibre.android.style.expressions.Expression.toColor
import org.maplibre.android.style.expressions.Expression.zoom
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconPadding
import org.maplibre.android.style.layers.PropertyFactory.symbolSortKey
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/**
 * [MapBubble]s on a MapLibre map: one GeoJSON source, a dot at each bubble's exact point, the bubbles
 * as symbol icons drawn by [MapBubbleIcons] (added on top of the style: a bubble wins its place over
 * the line labels underneath, which give way to it).
 *
 * **Collisions and detail by zoom.** Below [fullFromZoom] a bubble shows its compact icon (badges
 * only), from it the full one (with the directions) - a step on the zoom (MapLibre evaluates it per
 * integer tile zoom). Ordinary bubbles never overlap: on a collision the one with the higher
 * [MapBubble.priority] (lower sort key) stays and the other is hidden until the map is zoomed in -
 * its dot stays, so every boarding point is still marked. Emphasised bubbles are in a layer of their
 * own on top, placed first and allowed to overlap, so they always show (full) and the others make
 * room for them. Nothing shows below [minZoom].
 *
 * One instance per map: it remembers which icons it added, to remove those no longer used.
 */
class MapBubbleLayers(private val fullFromZoom: Float, private val minZoom: Float) {
    private var imageIds: Set<String> = emptySet()

    /** Bubbles turned into icons and features, ready for [show] (built off the main thread by [render]). */
    class Rendered(val images: Map<String, Bitmap>, val features: FeatureCollection)

    /** Adds the (empty) source and the layers, on top of everything already in [style]. */
    fun addTo(style: Style) {
        style.addSource(GeoJsonSource(SOURCE, FeatureCollection.fromFeatures(emptyList())))
        style.addLayer(
            CircleLayer(LAYER_DOTS, SOURCE).apply {
                minZoom = this@MapBubbleLayers.minZoom
                setProperties(
                    circleRadius(4.5f),
                    circleColor(toColor(literal("#FFFFFF"))),
                    circleStrokeColor(switchCase(eq(get(PROP_EMPHASIS), literal(true)), toColor(literal(MapBubbleIcons.EMPHASIS_COLOR)), toColor(literal(DOT_COLOR)))),
                    circleStrokeWidth(2.5f),
                )
            },
        )
        style.addLayer(
            SymbolLayer(LAYER_BUBBLES, SOURCE).apply {
                minZoom = this@MapBubbleLayers.minZoom
                setFilter(eq(get(PROP_EMPHASIS), literal(false)))
                setProperties(
                    iconImage(step(zoom(), get(PROP_ICON_COMPACT), stop(fullFromZoom, get(PROP_ICON_FULL)))),
                    iconAnchor(get(PROP_ANCHOR)),
                    iconAllowOverlap(false),
                    iconIgnorePlacement(false),
                    iconPadding(1f),
                    symbolSortKey(get(PROP_SORT)),
                )
            },
        )
        style.addLayer(
            SymbolLayer(LAYER_EMPHASISED, SOURCE).apply {
                minZoom = this@MapBubbleLayers.minZoom
                setFilter(eq(get(PROP_EMPHASIS), literal(true)))
                setProperties(
                    iconImage(get(PROP_ICON_FULL)),
                    iconAnchor(get(PROP_ANCHOR)),
                    iconAllowOverlap(true),
                    iconIgnorePlacement(false),
                    symbolSortKey(get(PROP_SORT)),
                )
            },
        )
    }

    /** Puts [rendered] on the map (main thread): its icons in, the previous ones no longer used out. */
    fun show(style: Style, rendered: Rendered) {
        for ((id, bitmap) in rendered.images) style.addImage(id, bitmap)
        style.getSourceAs<GeoJsonSource>(SOURCE)?.setGeoJson(rendered.features)
        for (id in imageIds - rendered.images.keys) style.removeImage(id)
        imageIds = rendered.images.keys
    }

    companion object {
        const val SOURCE = "bubbles-source"
        const val LAYER_DOTS = "bubbles-dots-layer"
        const val LAYER_BUBBLES = "bubbles-layer"
        const val LAYER_EMPHASISED = "bubbles-emphasised-layer"

        /** [MapBubble.key] on each feature, for taps. */
        const val PROP_KEY = "bubble"
        private const val PROP_ICON_FULL = "iconFull"
        private const val PROP_ICON_COMPACT = "iconCompact"
        private const val PROP_ANCHOR = "anchor"
        private const val PROP_SORT = "sort"
        private const val PROP_EMPHASIS = "emphasis"
        private const val DOT_COLOR = "#263238"

        /** Draws [bubbles]' icons (full and compact) and features; pure Android drawing, fine off the main thread. */
        fun render(bubbles: List<MapBubble>, density: Float): Rendered {
            val images = HashMap<String, Bitmap>()
            val features = bubbles.map { b ->
                val full = "bubble-${b.key}-full"
                val compact = "bubble-${b.key}-compact"
                images[full] = MapBubbleIcons.draw(b, compact = false, density = density)
                images[compact] = MapBubbleIcons.draw(b, compact = true, density = density)
                Feature.fromGeometry(Point.fromLngLat(b.lon, b.lat)).apply {
                    addStringProperty(PROP_KEY, b.key)
                    addStringProperty(PROP_ICON_FULL, full)
                    addStringProperty(PROP_ICON_COMPACT, compact)
                    addStringProperty(PROP_ANCHOR, b.side.iconAnchor)
                    addNumberProperty(PROP_SORT, b.priority)
                    addBooleanProperty(PROP_EMPHASIS, b.emphasised)
                }
            }
            return Rendered(images, FeatureCollection.fromFeatures(features))
        }

        /**
         * The key of the bubble (or bubble dot) under the screen point [p], within [tolerancePx]: an
         * emphasised bubble first, then a shown one, then a dot. Null when there is none.
         */
        fun keyAt(map: MapLibreMap, p: PointF, tolerancePx: Float): String? {
            val box = RectF(p.x - tolerancePx, p.y - tolerancePx, p.x + tolerancePx, p.y + tolerancePx)
            for (layer in listOf(LAYER_EMPHASISED, LAYER_BUBBLES, LAYER_DOTS)) {
                // The bubbles themselves: the exact point is enough (they are big); the dots: the box.
                val hits = if (layer == LAYER_DOTS) map.queryRenderedFeatures(box, layer) else map.queryRenderedFeatures(p, layer)
                hits.firstNotNullOfOrNull { it.getStringProperty(PROP_KEY) }?.let { return it }
            }
            return null
        }
    }
}
