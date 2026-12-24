package ci.kz.kotiya.admin.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.PI

/**
 * 背景淡平面世界地图（点阵图）：120 列点阵大陆轮廓，Canvas 自绘圆点，
 * 主要显示在右上角，右侧略出血，透明度向左、向下渐淡，不抢内容。
 * 点阵由等距圆柱投影下的大陆多边形采样生成（经度 -180..180，纬度约 84..-58）。
 *
 * 温度色：打开时用 Open-Meteo（免费、无 key）批量拉全球主要城市实时气温，
 * 每个点按最近城市的气温上色——越热红点越重（更红、更大、更实），越冷越蓝；
 * 没网/请求失败时退回按纬度+季节模拟的温度，之后每 30 分钟重试刷新。
 */
@Composable
fun WorldDotMapBackdrop(
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    // null = 还没拉到实时气温，先用纬度模拟色，拉到后整图换色
    var cityTemps by remember { mutableStateOf<List<Double>?>(null) }
    // 只在前台可见时拉天气（旧版锁屏/后台也每 30 分钟联网）；
    // 回前台若距上次成功不足 30 分钟不重复拉。
    val resumed = rememberIsResumed()
    var lastFetchAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(resumed) {
        while (resumed) {
            val waitMs = 30 * 60 * 1000L - (System.currentTimeMillis() - lastFetchAt)
            if (lastFetchAt > 0L && waitMs > 0L) delay(waitMs)
            if (!resumed) break
            val fetched = fetchCityTemperatures()
            if (fetched != null) {
                cityTemps = fetched
                lastFetchAt = System.currentTimeMillis()
                delay(30 * 60 * 1000L)
            } else {
                delay(2 * 60 * 1000L)
            }
        }
    }

    // 点颜色与几何在后台线程计算，不阻塞首帧；气温刷新时旧点先保留、新点算好整图替换不闪烁。
    var dots by remember { mutableStateOf<List<TemperatureDot>>(emptyList()) }
    LaunchedEffect(cityTemps) {
        dots = withContext(Dispatchers.Default) { buildTemperatureDots(cityTemps) }
    }

    // 点阵位图缓存：只在尺寸/深浅/气温变化时录成半分辨率位图。
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val dotBitmap = remember(canvasSize, darkTheme, dots) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0 || dots.isEmpty()) {
            null
        } else {
            renderDotBitmap(canvasSize, darkTheme, dots, density.density)
        }
    }
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { canvasSize = it },
    ) {
        dotBitmap?.let { bitmap ->
            drawImage(
                image = bitmap,
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(kotlin.math.round(size.width).toInt(), kotlin.math.round(size.height).toInt()),
            )
        }
    }
}

/** 把点阵录成半分辨率位图：几何与旧逐点绘制一致（右上角、右出血 6%）。 */
private fun renderDotBitmap(
    canvasSize: IntSize,
    darkTheme: Boolean,
    dots: List<TemperatureDot>,
    density: Float,
): androidx.compose.ui.graphics.ImageBitmap? {
    val scale = 0.5f
    val width = (canvasSize.width * scale).toInt().coerceAtLeast(1)
    val height = (canvasSize.height * scale).toInt().coerceAtLeast(1)
    val bitmap = try {
        android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
    } catch (_: OutOfMemoryError) {
        return null
    }
    val canvas = android.graphics.Canvas(bitmap)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    val cols = DOT_MAP_ROWS.first().length
    // 地图占屏宽约八成（平板封顶 980dp），右上角对齐并向右出血 6%
    val mapWidth = minOf(canvasSize.width * 0.80f, 980f * density) * scale
    val cell = mapWidth / cols
    val originX = (canvasSize.width * scale) - mapWidth + mapWidth * 0.06f
    val originY = 6f * density * scale
    val dotRadius = cell * 0.34f
    val maxAlpha = if (darkTheme) 0.62f else 0.50f
    dots.forEach { dot ->
        paint.color = dot.color
            .copy(alpha = (maxAlpha * dot.alphaFactor).coerceIn(0f, 0.75f))
            .toArgb()
        canvas.drawCircle(
            originX + (dot.col + 0.5f) * cell,
            originY + (dot.row + 0.5f) * cell,
            dotRadius * dot.radiusScale,
            paint,
        )
    }
    return bitmap.asImageBitmap()
}

private data class TemperatureDot(
    val col: Int,
    val row: Int,
    val color: Color,
    val alphaFactor: Float,
    val radiusScale: Float,
)

private data class WeatherCity(val lat: Double, val lon: Double)

/** 全球主要城市坐标（覆盖各大洲），一次批量请求全部实时气温。 */
private val WEATHER_CITIES = listOf(
    // 北美
    WeatherCity(64.84, -147.72), // Fairbanks
    WeatherCity(61.22, -149.90), // Anchorage
    WeatherCity(62.45, -114.37), // Yellowknife
    WeatherCity(64.18, -51.72), // Nuuk
    WeatherCity(49.28, -123.12), // Vancouver
    WeatherCity(51.05, -114.07), // Calgary
    WeatherCity(43.65, -79.38), // Toronto
    WeatherCity(45.50, -73.57), // Montreal
    WeatherCity(47.61, -122.33), // Seattle
    WeatherCity(37.77, -122.42), // San Francisco
    WeatherCity(34.05, -118.24), // Los Angeles
    WeatherCity(39.74, -104.99), // Denver
    WeatherCity(41.88, -87.63), // Chicago
    WeatherCity(40.71, -74.01), // New York
    WeatherCity(33.75, -84.39), // Atlanta
    WeatherCity(29.76, -95.37), // Houston
    WeatherCity(25.76, -80.19), // Miami
    WeatherCity(19.43, -99.13), // Mexico City
    WeatherCity(21.16, -86.85), // Cancun
    // 南美
    WeatherCity(4.71, -74.07), // Bogota
    WeatherCity(-0.18, -78.47), // Quito
    WeatherCity(-12.05, -77.04), // Lima
    WeatherCity(-23.55, -46.63), // Sao Paulo
    WeatherCity(-22.91, -43.17), // Rio de Janeiro
    WeatherCity(-34.60, -58.38), // Buenos Aires
    WeatherCity(-33.45, -70.67), // Santiago
    WeatherCity(-53.16, -70.91), // Punta Arenas
    // 欧洲
    WeatherCity(64.15, -21.94), // Reykjavik
    WeatherCity(69.65, 18.96), // Tromso
    WeatherCity(59.91, 10.75), // Oslo
    WeatherCity(59.33, 18.07), // Stockholm
    WeatherCity(60.17, 24.94), // Helsinki
    WeatherCity(51.51, -0.13), // London
    WeatherCity(53.35, -6.26), // Dublin
    WeatherCity(48.86, 2.35), // Paris
    WeatherCity(52.52, 13.41), // Berlin
    WeatherCity(40.42, -3.70), // Madrid
    WeatherCity(41.90, 12.50), // Rome
    WeatherCity(37.98, 23.73), // Athens
    WeatherCity(41.01, 28.98), // Istanbul
    WeatherCity(55.76, 37.62), // Moscow
    WeatherCity(68.97, 33.07), // Murmansk
    // 非洲 / 中东
    WeatherCity(33.59, -7.62), // Casablanca
    WeatherCity(30.04, 31.24), // Cairo
    WeatherCity(24.71, 46.68), // Riyadh
    WeatherCity(25.20, 55.27), // Dubai
    WeatherCity(6.52, 3.37), // Lagos
    WeatherCity(9.03, 38.74), // Addis Ababa
    WeatherCity(-1.29, 36.82), // Nairobi
    WeatherCity(-26.20, 28.05), // Johannesburg
    WeatherCity(-33.92, 18.42), // Cape Town
    WeatherCity(-18.91, 47.52), // Antananarivo
    // 亚洲
    WeatherCity(35.69, 51.39), // Tehran
    WeatherCity(24.86, 67.00), // Karachi
    WeatherCity(19.08, 72.88), // Mumbai
    WeatherCity(28.61, 77.21), // Delhi
    WeatherCity(13.08, 80.27), // Chennai
    WeatherCity(23.81, 90.41), // Dhaka
    WeatherCity(13.76, 100.50), // Bangkok
    WeatherCity(1.35, 103.82), // Singapore
    WeatherCity(-6.21, 106.85), // Jakarta
    WeatherCity(14.60, 120.98), // Manila
    WeatherCity(22.32, 114.17), // Hong Kong
    WeatherCity(31.23, 121.47), // Shanghai
    WeatherCity(39.90, 116.40), // Beijing
    WeatherCity(37.57, 126.98), // Seoul
    WeatherCity(35.68, 139.69), // Tokyo
    WeatherCity(43.12, 131.89), // Vladivostok
    WeatherCity(62.03, 129.73), // Yakutsk
    WeatherCity(55.03, 82.92), // Novosibirsk
    WeatherCity(56.84, 60.65), // Yekaterinburg
    WeatherCity(43.24, 76.89), // Almaty
    // 大洋洲
    WeatherCity(-31.95, 115.86), // Perth
    WeatherCity(-33.87, 151.21), // Sydney
    WeatherCity(-37.81, 144.96), // Melbourne
    WeatherCity(-27.47, 153.03), // Brisbane
    WeatherCity(-12.46, 130.84), // Darwin
    WeatherCity(-36.85, 174.76), // Auckland
    WeatherCity(-43.53, 172.64), // Christchurch
    WeatherCity(21.31, -157.86), // Honolulu
)

/**
 * Open-Meteo 批量坐标请求：latitude/longitude 逗号分隔，current=temperature_2m，
 * 多地点时返回 JSON 数组，顺序与请求坐标一致。失败返回 null（退回纬度模拟）。
 */
private suspend fun fetchCityTemperatures(): List<Double>? = withContext(Dispatchers.IO) {
    var connection: HttpURLConnection? = null
    try {
        val latitudes = WEATHER_CITIES.joinToString(",") { it.lat.toString() }
        val longitudes = WEATHER_CITIES.joinToString(",") { it.lon.toString() }
        val url = URL(
            "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$latitudes&longitude=$longitudes&current=temperature_2m",
        )
        connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 6_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", "kotiya-admin-android")
        }
        if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
        // 限量读取（80 城正常响应仅数十 KB）：异常大响应不无上限读进内存
        val body = connection.inputStream.bufferedReader().use { reader ->
            val builder = StringBuilder()
            val buffer = CharArray(8192)
            while (true) {
                val read = reader.read(buffer)
                if (read < 0) break
                if (builder.length + read > 1024 * 1024) return@withContext null
                builder.append(buffer, 0, read)
            }
            builder.toString()
        }
        val array = JSONArray(body)
        if (array.length() != WEATHER_CITIES.size) return@withContext null
        val temps = ArrayList<Double>(array.length())
        for (i in 0 until array.length()) {
            val current = array.optJSONObject(i)?.optJSONObject("current")
                ?: return@withContext null
            if (!current.has("temperature_2m") || current.isNull("temperature_2m")) {
                return@withContext null
            }
            temps.add(current.optDouble("temperature_2m", Double.NaN))
        }
        if (temps.any { it.isNaN() }) null else temps
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        null
    } finally {
        connection?.disconnect()
    }
}

/** 点的静态几何：位置 + 最近城市索引。城市与点阵不变，只算一次并缓存，
 * 之后每次气温刷新只做查表，不再做 1785 点 × 80 城的距离匹配。 */
private class DotGeometry(
    val col: Int,
    val row: Int,
    val lat: Double,
    val nearestCityIndex: Int,
)

private val DOT_GEOMETRY: List<DotGeometry> by lazy {
    val cols = DOT_MAP_ROWS.first().length
    val rows = DOT_MAP_ROWS.size
    buildList {
        DOT_MAP_ROWS.forEachIndexed { rowIndex, row ->
            // 等距圆柱投影：纬度约 84..-58，经度 -180..180
            val lat = 84.0 - (rowIndex + 0.5) * (142.0 / rows)
            row.forEachIndexed { colIndex, mark ->
                if (mark == '#') {
                    val lon = -180.0 + (colIndex + 0.5) * (360.0 / cols)
                    add(DotGeometry(colIndex, rowIndex, lat, nearestCityIndex(lat, lon)))
                }
            }
        }
    }
}

private fun buildTemperatureDots(cityTemps: List<Double>?): List<TemperatureDot> {
    val cols = DOT_MAP_ROWS.first().length
    val rows = DOT_MAP_ROWS.size
    // 季节赤纬只算一次（旧实现每点建一个 Calendar）；模拟气温只随纬度变，
    // 同行点共用，逐行缓存
    val declination = if (cityTemps == null) solarDeclination() else 0.0
    val simulatedByRow = HashMap<Int, Double>()
    return DOT_GEOMETRY.map { dot ->
        val temp = if (cityTemps != null) {
            cityTemps[dot.nearestCityIndex]
        } else {
            simulatedByRow.getOrPut(dot.row) { simulatedTemp(dot.lat, declination) }
        }
        val rowFade = 1f - 0.45f * (dot.row.toFloat() / (rows - 1).coerceAtLeast(1))
        // 越靠右越实，左侧淡出融入背景（原有渐淡保留）
        val colFade = 0.30f + 0.70f * (dot.col.toFloat() / (cols - 1).coerceAtLeast(1))
        // 热得越厉害红点越重：更实、更大；冷点偏蓝、略收
        val heat = ((temp - 15.0) / 25.0).coerceIn(0.0, 1.0).toFloat()
        TemperatureDot(
            col = dot.col,
            row = dot.row,
            color = temperatureColor(temp),
            alphaFactor = colFade * rowFade * (0.80f + 0.70f * heat),
            radiusScale = 0.90f + 0.50f * heat,
        )
    }
}

/** 最近城市索引：经度差按纬度余弦缩放并处理跨日界线。 */
private fun nearestCityIndex(lat: Double, lon: Double): Int {
    var bestIndex = 0
    var bestDistance = Double.MAX_VALUE
    WEATHER_CITIES.forEachIndexed { index, city ->
        var dLon = abs(lon - city.lon)
        if (dLon > 180.0) dLon = 360.0 - dLon
        val scaledDLon = dLon * cos((lat + city.lat) / 2.0 * PI / 180.0)
        val dLat = lat - city.lat
        val distance = dLat * dLat + scaledDLon * scaledDLon
        if (distance < bestDistance) {
            bestDistance = distance
            bestIndex = index
        }
    }
    return bestIndex
}

/** 太阳赤纬（按一年中的天数），模拟气温用，只需算一次。 */
private fun solarDeclination(): Double {
    val dayOfYear = Calendar.getInstance().get(Calendar.DAY_OF_YEAR).toDouble()
    return -23.44 * cos(2.0 * PI * (dayOfYear + 10.0) / 365.0)
}

/** 没网退回：按纬度 + 季节（太阳赤纬）模拟气温。 */
private fun simulatedTemp(lat: Double, declination: Double): Double =
    32.0 - abs(lat - declination) * 0.70

/** 温度色标：深蓝（严寒）→ 蓝 → 天蓝 → 青 → 黄 → 橙 → 红 → 深红（酷热）。 */
private val TEMPERATURE_STOPS = listOf(
    -30.0 to Color(0xFF1D4ED8),
    -15.0 to Color(0xFF3B82F6),
    0.0 to Color(0xFF38BDF8),
    10.0 to Color(0xFF2DD4BF),
    20.0 to Color(0xFFFACC15),
    28.0 to Color(0xFFFB923C),
    36.0 to Color(0xFFEF4444),
    45.0 to Color(0xFFB91C1C),
)

private fun temperatureColor(temp: Double): Color {
    val stops = TEMPERATURE_STOPS
    if (temp <= stops.first().first) return stops.first().second
    if (temp >= stops.last().first) return stops.last().second
    for (i in 0 until stops.size - 1) {
        val (t0, c0) = stops[i]
        val (t1, c1) = stops[i + 1]
        if (temp in t0..t1) {
            val fraction = ((temp - t0) / (t1 - t0)).toFloat()
            return Color(
                red = c0.red + (c1.red - c0.red) * fraction,
                green = c0.green + (c1.green - c0.green) * fraction,
                blue = c0.blue + (c1.blue - c0.blue) * fraction,
            )
        }
    }
    return stops.last().second
}

private val DOT_MAP_ROWS = listOf(
        "............................................#####.......................................................................",
        "..........................................#########.....................................................................",
        ".........................................###########.......................................####.........................",
        ".........................................###########.................................#######################............",
        "........##############...................###########..............####............###############################.......",
        "....##########################............#########..##.........######....#############################################.",
        "....############################..........#######..............####...#################################################.",
        ".....#####.######################..........###................#####...###############################################...",
        "...............###################............................####....############################################......",
        "................####################......................##...........##########################################.......",
        ".................#####################...................#.#.######...######################################...##.......",
        "..................#######################...................#########.#####################################.............",
        "...................#####################...................################################################.............",
        "...................##################......................######...#######################################.............",
        "...................#################.....................####...##..#######################################.............",
        "...................################......................###.....#...######################################.............",
        "...................################.........................###.......##..##########################..###.#.............",
        ".....................#############........................######...........#########################...#................",
        "......................###########........................##############.###.#########################...................",
        ".......................#####............................###############.####.#######################....................",
        ".......................#####...........................######################....##################.....................",
        ".........................###...........................#################.#######...###############......................",
        "..........................##..#.......................#########################.....#####..######.......................",
        "...........................####.......................###################.####......####....####........................",
        "..............................#.......................###################.###........##.....####........................",
        "................................#......................###################..#........#.......###........................",
        "..................................######................####################.................##.........................",
        "..................................########...............###################.................##.........................",
        "..................................########.....................############.............................................",
        ".................................##########....................############.................#...####....................",
        ".................................############..................###########...................##.###.##..##..............",
        ".................................##############................###########....................##........####............",
        "..................................##############...............##########..................................##...........",
        "..................................##############................#########...............................................",
        "...................................#############................#########..............................##...............",
        "...................................############.................#########.###........................#####.#............",
        "....................................###########.................#########..#........................#########...........",
        ".....................................##########.................########...#......................############..........",
        ".....................................########....................#######...#......................############..........",
        "....................................########.....................######...........................#############.........",
        "....................................#######......................######...........................#############.........",
        "....................................#######.......................####............................#############.........",
        "....................................#####..........................................................#.....#####..........",
        "....................................#####..................................................................##...........",
        "...................................####...............................................................................#.",
        "...................................####..............................................................................#..",
        "...................................###..............................................................................#...",
        "....................................##..................................................................................",
        "....................................#...................................................................................",
        "....................................#...................................................................................",
)
