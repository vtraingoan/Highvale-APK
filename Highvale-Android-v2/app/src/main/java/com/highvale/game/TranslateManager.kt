package com.highvale.game

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class TranslateManager(context: Context) {

    companion object {
        private const val PREF_CACHE = "highvale_vi_cache_v1"
        private const val KEY_CACHE_JSON = "entries"
        private const val MAX_CACHE_ENTRIES = 4500
        private const val BATCH_MAX_CHARS = 1400
        private const val SEPARATOR = "\n‖HV‖\n"

        // Từ điển game tinh gọn: ngắn gọn, chuẩn thuật ngữ game, không làm vỡ nút/HUD
        private val COMPACT_GLOSSARY: Map<String, String> = mapOf(
            "play" to "Chơi",
            "play now" to "Chơi ngay",
            "start" to "Bắt đầu",
            "start game" to "Vào game",
            "new game" to "Chơi mới",
            "continue" to "Tiếp tục",
            "resume" to "Tiếp tục",
            "pause" to "Tạm dừng",
            "paused" to "Đang tạm dừng",
            "restart" to "Chơi lại",
            "retry" to "Thử lại",
            "quit" to "Thoát",
            "exit" to "Thoát",
            "back" to "Quay lại",
            "close" to "Đóng",
            "next" to "Tiếp",
            "previous" to "Trước",
            "skip" to "Bỏ qua",
            "confirm" to "Xác nhận",
            "cancel" to "Hủy",
            "yes" to "Có",
            "no" to "Không",
            "ok" to "OK",
            "done" to "Xong",
            "apply" to "Áp dụng",
            "reset" to "Đặt lại",
            "save" to "Lưu",
            "saved" to "Đã lưu",
            "load" to "Tải",
            "loading" to "Đang tải",
            "loading..." to "Đang tải...",
            "menu" to "Menu",
            "main menu" to "Menu chính",
            "settings" to "Cài đặt",
            "options" to "Tùy chọn",
            "controls" to "Điều khiển",
            "audio" to "Âm thanh",
            "sound" to "Âm thanh",
            "music" to "Nhạc nền",
            "volume" to "Âm lượng",
            "mute" to "Tắt tiếng",
            "graphics" to "Đồ họa",
            "quality" to "Chất lượng",
            "fullscreen" to "Toàn màn hình",
            "language" to "Ngôn ngữ",
            "help" to "Hướng dẫn",
            "tutorial" to "Hướng dẫn",
            "guide" to "Chỉ dẫn",
            "credits" to "Tác giả",
            "about" to "Thông tin",
            "profile" to "Hồ sơ",
            "inventory" to "Túi đồ",
            "bag" to "Túi",
            "equipment" to "Trang bị",
            "equip" to "Trang bị",
            "unequip" to "Tháo",
            "use" to "Dùng",
            "drop" to "Bỏ",
            "sell" to "Bán",
            "buy" to "Mua",
            "trade" to "Giao dịch",
            "shop" to "Cửa hàng",
            "store" to "Cửa hàng",
            "market" to "Chợ",
            "craft" to "Chế tạo",
            "crafting" to "Chế tạo",
            "build" to "Xây dựng",
            "building" to "Công trình",
            "buildings" to "Công trình",
            "upgrade" to "Nâng cấp",
            "upgrades" to "Nâng cấp",
            "repair" to "Sửa chữa",
            "demolish" to "Phá bỏ",
            "destroy" to "Phá hủy",
            "collect" to "Thu thập",
            "gather" to "Thu hoạch",
            "harvest" to "Thu hoạch",
            "mine" to "Khai thác",
            "chop" to "Chặt gỗ",
            "farm" to "Nông trại",
            "explore" to "Khám phá",
            "travel" to "Di chuyển",
            "map" to "Bản đồ",
            "world" to "Thế giới",
            "world map" to "Bản đồ thế giới",
            "town" to "Thị trấn",
            "village" to "Ngôi làng",
            "city" to "Thành phố",
            "castle" to "Lâu đài",
            "camp" to "Trại",
            "home" to "Nhà",
            "base" to "Căn cứ",
            "quest" to "Nhiệm vụ",
            "quests" to "Nhiệm vụ",
            "mission" to "Nhiệm vụ",
            "missions" to "Nhiệm vụ",
            "objective" to "Mục tiêu",
            "objectives" to "Mục tiêu",
            "reward" to "Phần thưởng",
            "rewards" to "Phần thưởng",
            "claim" to "Nhận",
            "completed" to "Hoàn thành",
            "complete" to "Hoàn thành",
            "in progress" to "Đang làm",
            "locked" to "Đã khóa",
            "unlocked" to "Đã mở",
            "unlock" to "Mở khóa",
            "character" to "Nhân vật",
            "characters" to "Nhân vật",
            "hero" to "Anh hùng",
            "heroes" to "Anh hùng",
            "party" to "Đội hình",
            "team" to "Đội",
            "units" to "Quân lính",
            "unit" to "Đơn vị",
            "workers" to "Dân thường",
            "villagers" to "Dân làng",
            "population" to "Dân số",
            "morale" to "Tinh thần",
            "happiness" to "Hạnh phúc",
            "stats" to "Chỉ số",
            "status" to "Trạng thái",
            "skills" to "Kỹ năng",
            "skill" to "Kỹ năng",
            "abilities" to "Kỹ năng",
            "talents" to "Thiên phú",
            "magic" to "Phép thuật",
            "spells" to "Phép",
            "level" to "Cấp",
            "lvl" to "Cấp",
            "lv" to "Cấp",
            "exp" to "KN",
            "xp" to "KN",
            "experience" to "Kinh nghiệm",
            "health" to "Máu",
            "hp" to "Máu",
            "mana" to "Năng lượng",
            "mp" to "NL",
            "energy" to "Thể lực",
            "stamina" to "Sức bền",
            "hunger" to "Độ no",
            "food" to "Lương thực",
            "water" to "Nước",
            "wood" to "Gỗ",
            "lumber" to "Gỗ",
            "stone" to "Đá",
            "iron" to "Sắt",
            "ore" to "Quặng",
            "gold" to "Vàng",
            "coins" to "Xu",
            "coin" to "Xu",
            "gems" to "Ngọc",
            "crystals" to "Pha lê",
            "resources" to "Tài nguyên",
            "materials" to "Nguyên liệu",
            "items" to "Vật phẩm",
            "item" to "Vật phẩm",
            "weapons" to "Vũ khí",
            "weapon" to "Vũ khí",
            "armor" to "Giáp",
            "shield" to "Khiên",
            "potion" to "Thuốc",
            "potions" to "Thuốc",
            "attack" to "Tấn công",
            "atk" to "Công",
            "damage" to "Sát thương",
            "dmg" to "ST",
            "defense" to "Phòng thủ",
            "def" to "Thủ",
            "speed" to "Tốc độ",
            "spd" to "Tốc",
            "range" to "Tầm đánh",
            "crit" to "Chí mạng",
            "critical" to "Chí mạng",
            "accuracy" to "Chính xác",
            "dodge" to "Né tránh",
            "fight" to "Chiến đấu",
            "battle" to "Trận chiến",
            "combat" to "Chiến đấu",
            "defend" to "Phòng thủ",
            "flee" to "Rút lui",
            "retreat" to "Rút lui",
            "surrender" to "Đầu hàng",
            "victory" to "Chiến thắng",
            "defeat" to "Thất bại",
            "game over" to "Kết thúc",
            "win" to "Thắng",
            "lose" to "Thua",
            "score" to "Điểm",
            "high score" to "Điểm cao",
            "rank" to "Hạng",
            "tier" to "Bậc",
            "wave" to "Đợt",
            "round" to "Vòng",
            "turn" to "Lượt",
            "end turn" to "Hết lượt",
            "next turn" to "Lượt sau",
            "day" to "Ngày",
            "night" to "Đêm",
            "morning" to "Sáng",
            "evening" to "Tối",
            "spring" to "Mùa xuân",
            "summer" to "Mùa hạ",
            "autumn" to "Mùa thu",
            "fall" to "Mùa thu",
            "winter" to "Mùa đông",
            "weather" to "Thời tiết",
            "time" to "Thời gian",
            "cost" to "Chi phí",
            "price" to "Giá",
            "free" to "Miễn phí",
            "owned" to "Đang có",
            "max" to "Tối đa",
            "min" to "Tối thiểu",
            "all" to "Tất cả",
            "none" to "Không",
            "info" to "Thông tin",
            "details" to "Chi tiết",
            "log" to "Nhật ký",
            "journal" to "Nhật ký",
            "history" to "Lịch sử",
            "achievements" to "Thành tựu",
            "leaderboard" to "Bảng xếp hạng",
            "research" to "Nghiên cứu",
            "technology" to "Công nghệ",
            "tech" to "Công nghệ",
            "recruit" to "Chiêu mộ",
            "train" to "Huấn luyện",
            "heal" to "Hồi máu",
            "rest" to "Nghỉ ngơi",
            "sleep" to "Ngủ",
            "talk" to "Nói chuyện",
            "inspect" to "Kiểm tra",
            "open" to "Mở",
            "enter" to "Vào",
            "leave" to "Rời khỏi",
            "select" to "Chọn",
            "selected" to "Đã chọn",
            "sort" to "Sắp xếp",
            "filter" to "Lọc",
            "search" to "Tìm kiếm",
            "enable" to "Bật",
            "disable" to "Tắt",
            "on" to "Bật",
            "off" to "Tắt",
            "auto" to "Tự động",
            "manual" to "Thủ công",
            "fast" to "Nhanh",
            "normal" to "Thường",
            "slow" to "Chậm",
            "easy" to "Dễ",
            "medium" to "Trung bình",
            "hard" to "Khó",
            "delete" to "Xóa",
            "remove" to "Gỡ bỏ",
            "rename" to "Đổi tên",
            "export" to "Xuất",
            "import" to "Nhập"
        )
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_CACHE, Context.MODE_PRIVATE)
    private val cache = ConcurrentHashMap<String, String>()
    private val executor = Executors.newFixedThreadPool(2)
    private val dirty = AtomicBoolean(false)

    init {
        loadCacheFromDisk()
    }

    private fun loadCacheFromDisk() {
        val raw = prefs.getString(KEY_CACHE_JSON, null) ?: return
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k, "")
                if (k.isNotEmpty() && v.isNotEmpty()) {
                    cache[k] = v
                }
            }
        } catch (_: Exception) {
            // Bỏ qua nếu bộ đệm cũ bị lỗi định dạng
        }
    }

    fun getInitialCacheJson(): String {
        val merged = JSONObject()
        for ((k, v) in COMPACT_GLOSSARY) {
            merged.put(k, v)
        }
        for ((k, v) in cache) {
            merged.put(k, v)
        }
        return merged.toString()
    }

    fun clearCache() {
        cache.clear()
        dirty.set(false)
        prefs.edit().remove(KEY_CACHE_JSON).apply()
    }

    fun flushCacheToDisk() {
        if (!dirty.compareAndSet(true, false)) return
        executor.execute {
            try {
                val obj = JSONObject()
                var count = 0
                for ((k, v) in cache) {
                    if (count >= MAX_CACHE_ENTRIES) break
                    obj.put(k, v)
                    count++
                }
                prefs.edit().putString(KEY_CACHE_JSON, obj.toString()).apply()
            } catch (_: Exception) {
            }
        }
    }

    fun translateBatchAsync(
        texts: List<String>,
        onResult: (Map<String, String>) -> Unit
    ) {
        if (texts.isEmpty()) {
            onResult(emptyMap())
            return
        }

        executor.execute {
            val result = LinkedHashMap<String, String>()
            val pending = ArrayList<String>()

            for (raw in texts) {
                val key = raw.trim()
                if (key.isEmpty()) continue

                val glossaryHit = lookupGlossary(key)
                if (glossaryHit != null) {
                    result[key] = glossaryHit
                    continue
                }

                val cachedHit = cache[key]
                if (cachedHit != null) {
                    result[key] = cachedHit
                    continue
                }

                if (!pending.contains(key)) {
                    pending.add(key)
                }
            }

            if (pending.isNotEmpty()) {
                val chunks = buildChunks(pending)
                for (chunk in chunks) {
                    val translatedChunk = translateChunkWithFallback(chunk)
                    for ((orig, vi) in translatedChunk) {
                        val cleaned = postProcess(orig, vi)
                        cache[orig] = cleaned
                        result[orig] = cleaned
                        dirty.set(true)
                    }
                }
                flushCacheToDisk()
            }

            onResult(result)
        }
    }

    private fun lookupGlossary(text: String): String? {
        val lower = text.lowercase()
        val hit = COMPACT_GLOSSARY[lower] ?: return null
        return matchCase(text, hit)
    }

    private fun matchCase(original: String, translated: String): String {
        if (translated.isEmpty()) return translated
        val letters = original.filter { it.isLetter() }
        if (letters.length >= 2 && letters.all { it.isUpperCase() }) {
            return translated.uppercase()
        }
        if (original.firstOrNull()?.isLowerCase() == true) {
            return translated.replaceFirstChar { it.lowercase() }
        }
        return translated
    }

    private fun postProcess(original: String, translated: String): String {
        var out = translated.trim()
        // Nếu chuỗi gốc ngắn (nhãn nút/UI) không có dấu chấm cuối câu thì lược bỏ dấu chấm thừa
        if (original.length <= 36 && !original.endsWith(".") && out.endsWith(".")) {
            out = out.dropLast(1).trim()
        }
        return out.ifEmpty { original }
    }

    private fun buildChunks(items: List<String>): List<List<String>> {
        val chunks = ArrayList<List<String>>()
        var current = ArrayList<String>()
        var currentLen = 0
        for (item in items) {
            val addLen = item.length + SEPARATOR.length
            if (current.isNotEmpty() && (currentLen + addLen > BATCH_MAX_CHARS || current.size >= 18)) {
                chunks.add(current)
                current = ArrayList()
                currentLen = 0
            }
            current.add(item)
            currentLen += addLen
        }
        if (current.isNotEmpty()) {
            chunks.add(current)
        }
        return chunks
    }

    private fun translateChunkWithFallback(chunk: List<String>): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        if (chunk.size == 1) {
            val single = requestGoogleTranslate(chunk[0])
            if (single != null) {
                out[chunk[0]] = single
            }
            return out
        }

        val joined = chunk.joinToString(SEPARATOR)
        val joinedVi = requestGoogleTranslate(joined)
        if (joinedVi != null) {
            val parts = joinedVi.split(Regex("\\s*‖\\s*HV\\s*‖\\s*", RegexOption.IGNORE_CASE))
            if (parts.size == chunk.size) {
                for (i in chunk.indices) {
                    val v = parts[i].trim()
                    if (v.isNotEmpty()) {
                        out[chunk[i]] = v
                    }
                }
                return out
            }
        }

        // Fallback an toàn từng câu nếu bộ tách bị thay đổi, tránh lệch dòng
        for (item in chunk) {
            val single = requestGoogleTranslate(item)
            if (single != null) {
                out[item] = single
            }
        }
        return out
    }

    private fun requestGoogleTranslate(text: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            val encoded = URLEncoder.encode(text, "UTF-8")
            val endpoint =
                "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=vi&dt=t&q=$encoded"
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 8000
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
                )
            }

            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null

            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use {
                it.readText()
            }
            val root = JSONArray(body)
            val segments = root.optJSONArray(0) ?: return null
            val sb = StringBuilder()
            for (i in 0 until segments.length()) {
                val seg = segments.optJSONArray(i) ?: continue
                val piece = seg.optString(0, "")
                sb.append(piece)
            }
            sb.toString().trim().ifEmpty { null }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun shutdown() {
        flushCacheToDisk()
        executor.shutdown()
    }
}
