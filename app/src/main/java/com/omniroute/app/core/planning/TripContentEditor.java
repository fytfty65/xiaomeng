package com.omniroute.app.core.planning;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.omniroute.app.core.network.AppJson;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 已保存行程 content 与路线编辑页之间的桥。
 *
 * <p>content 是 Web 端行程详情页直接解析的同一份 JSON。这里不回读整份内容重建，
 * 而是复用原始 route 对象，只把用户改动的 day / 顺序 / 备注写回去，避免丢掉
 * 客户端并不认识的字段（duration_minutes、source_label 等）。
 */
public final class TripContentEditor {

    private static final String NOTE_PREFIX = "备注：";
    private static final String NOTE_PREFIX_ALT = "备注:";

    private TripContentEditor() {
    }

    /** 把 content 里的 routes 转成编辑页使用的节点列表，保持原始顺序。 */
    public static List<RouteNode> readNodes(String content) {
        JsonObject root = object(content);
        List<RouteNode> nodes = new ArrayList<>();
        if (root == null) {
            return nodes;
        }
        int index = 0;
        for (Stored stored : collectStored(root)) {
            index++;
            RouteNode node = RouteNode.parse(stored.json, stored.fallbackDay);
            if (node != null) {
                node.setOrigin(index - 1);
                nodes.add(node);
            }
        }
        return nodes;
    }

    /** 读回已存在的备注，key 与编辑页一致（名称|时间）。 */
    public static Map<String, String> readNotes(String content) {
        JsonObject root = object(content);
        Map<String, String> notes = new LinkedHashMap<>();
        if (root == null) {
            return notes;
        }
        for (Stored stored : collectStored(root)) {
            String name = nameOf(stored.json);
            if (name.isEmpty()) {
                continue;
            }
            String note = text(stored.json, "note");
            if (note == null) {
                note = noteFromDesc(text(stored.json, "desc"));
            }
            if (note != null) {
                notes.put(name + "|" + textOrEmpty(stored.json, "time"), note);
            }
        }
        return notes;
    }

    /**
     * 把编辑结果写回 content。
     *
     * <p>day &lt; 1 的节点属于「待排池」，与保存链路一致：不写入行程。
     * 原本的 summary / 城市 / 天数 / 未知字段全部保留，只替换 routes 的顺序与归属天。
     */
    public static String apply(
            String content,
            String city,
            List<RouteNode> nodes,
            Map<String, String> notes,
            int dayCount) {
        JsonObject root = object(content);
        if (root == null) {
            root = new JsonObject();
        }

        List<Stored> originals = collectStored(root);
        JsonArray routes = new JsonArray();
        int maxDay = Math.max(1, dayCount);
        for (RouteNode node : nodes) {
            if (node.getDay() < 1) {
                continue;
            }
            maxDay = Math.max(maxDay, node.getDay());
            String key = node.getName() + "|" + node.getTime();
            Integer index = node.getOrigin();
            JsonObject route = index != null && index >= 0 && index < originals.size()
                    ? originals.get(index).json.deepCopy() : null;
            if (route == null) {
                route = new JsonObject();
                route.addProperty("name", node.getName());
                String category = node.getCategory();
                if (!category.isEmpty()) {
                    route.addProperty("type", category);
                }
                if (!node.getTime().isEmpty()) {
                    route.addProperty("time", node.getTime());
                }
                if (node.hasCoordinate()) {
                    route.addProperty("lng", node.getLng());
                    route.addProperty("lat", node.getLat());
                }
                if (!node.getAddress().isEmpty()) {
                    route.addProperty("address", node.getAddress());
                }
            }
            route.addProperty("day", node.getDay());
            if (!node.getTime().isEmpty()) route.addProperty("time", node.getTime());
            if (node.getDurationMinutes() > 0) {
                route.addProperty("duration_minutes", node.getDurationMinutes());
                if (route.has("duration_min")) route.addProperty("duration_min", node.getDurationMinutes());
            }
            if (node.getTransitMinutes() == 0) {
                route.remove("travel_minutes");
                route.remove("transit_minutes");
            }
            if (node.isLocked() || route.has("is_locked")) route.addProperty("is_locked", node.isLocked());
            if (route.has("isLocked")) route.addProperty("isLocked", node.isLocked());
            if (notes != null) {
                String originalKey = index != null && index >= 0 && index < originals.size()
                        ? node.getName() + "|" + textOrEmpty(originals.get(index).json, "time") : key;
                applyNote(route, notes.getOrDefault(key, notes.get(originalKey)));
            }
            routes.add(route);
        }

        root.add("routes", routes);
        List<Stored> written = new ArrayList<>();
        appendRoutes(written, routes, 1);
        assignVisitKeys(written);
        root.add("days", buildDays(root, maxDay));
        String safeCity = city == null ? "" : city.trim();
        if (!safeCity.isEmpty()) {
            root.addProperty("city", safeCity);
        }
        if (!root.has("summary")) {
            root.addProperty("summary", "");
        }
        return AppJson.gson().toJson(root);
    }

    private static JsonArray buildDays(JsonObject root, int maxDay) {
        JsonArray source = array(root, "days");
        int sourceCount = source == null ? 0 : source.size();
        int total = Math.max(maxDay, sourceCount);
        JsonArray days = new JsonArray();
        for (int index = 0; index < total; index++) {
            JsonObject day;
            if (index < sourceCount && source.get(index).isJsonObject()) {
                day = source.get(index).getAsJsonObject();
                // routes 统一提到顶层，避免同一节点被解析两次。
                day.remove("routes");
            } else {
                day = new JsonObject();
            }
            if (!day.has("day") || day.get("day").isJsonNull()) {
                day.addProperty("day", index + 1);
            }
            days.add(day);
        }
        return days;
    }

    private static void applyNote(JsonObject route, String note) {
        String clean = note == null ? "" : note.trim();
        String base = stripNoteLines(text(route, "desc"));
        if (clean.isEmpty()) {
            route.remove("note");
        } else {
            route.addProperty("note", clean);
        }
        String next = clean.isEmpty()
                ? base
                : (base.isEmpty() ? NOTE_PREFIX + clean : base + "\n" + NOTE_PREFIX + clean);
        if (next.isEmpty()) {
            route.remove("desc");
        } else {
            route.addProperty("desc", next);
        }
    }

    static List<Stored> collectStored(JsonObject root) {
        List<Stored> stops = flatten(root);
        assignVisitKeys(stops);
        return stops;
    }

    // The server accepts day:name. Reserve the unsuffixed key for the original visit,
    // and persist an occurrence discriminator so drag/reorder doesn't swap check-ins.
    private static void assignVisitKeys(List<Stored> stops) {
        java.util.Set<String> reserved = new java.util.HashSet<>();
        for (Stored s : stops) {
            String saved = textOrEmpty(s.json, "omni_visit");
            if (!saved.isEmpty() && !reserved.add(saved)) s.json.remove("omni_visit");
        }
        for (Stored s : stops) {
            String name = nameOf(s.json);
            if (name.isEmpty() || !textOrEmpty(s.json, "omni_visit").isEmpty()) continue;
            int day = integer(s.json, "day", s.fallbackDay);
            String base = (day < 1 ? s.fallbackDay : day) + ":" + name;
            if (base.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 180)
                base = "visit:" + java.util.UUID.nameUUIDFromBytes(base.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            String key = base;
            int occurrence = 1;
            while (!reserved.add(key)) key = base + "#" + (++occurrence);
            s.json.addProperty("omni_visit", key);
        }
    }

    private static List<Stored> flatten(JsonObject root) {
        List<Stored> top = new ArrayList<>();
        appendRoutes(top, root.get("routes"), 1);
        JsonArray days = array(root, "days");
        if (days == null) return top;
        List<Stored> nested = new ArrayList<>();
        for (int index = 0; index < days.size(); index++) {
            JsonElement element = days.get(index);
            if (!element.isJsonObject()) continue;
            JsonObject day = element.getAsJsonObject();
            appendRoutes(nested, day.get("routes"), integer(day, "day", index + 1));
        }
        if (top.isEmpty()) return nested;
        if (nested.isEmpty()) return top;

        // Some Web exports mirror stops under both routes and days. Match each occurrence
        // once: repeated visits on the same day still belong to the user's itinerary.
        Map<List<String>, Deque<JsonObject>> byStop = new LinkedHashMap<>();
        for (Stored stop : top) {
            byStop.computeIfAbsent(stop.identity(), unused -> new ArrayDeque<>()).add(stop.json);
        }
        for (Stored stop : nested) {
            Deque<JsonObject> matches = byStop.get(stop.identity());
            JsonObject primary = matches == null ? null : matches.pollFirst();
            if (primary == null) {
                top.add(stop);
            } else {
                for (Map.Entry<String, JsonElement> field : stop.json.entrySet()) {
                    if (!primary.has(field.getKey()) || primary.get(field.getKey()).isJsonNull()) {
                        primary.add(field.getKey(), field.getValue());
                    }
                }
            }
        }
        return top;
    }

    private static void appendRoutes(List<Stored> list, JsonElement value, int day) {
        if (value == null) return;
        if (value.isJsonObject()) {
            list.add(new Stored(value.getAsJsonObject(), day));
        } else if (value.isJsonArray()) {
            for (JsonElement route : value.getAsJsonArray()) {
                if (route.isJsonObject()) list.add(new Stored(route.getAsJsonObject(), day));
            }
        }
    }

    private static JsonObject object(String content) {
        String raw = content == null ? "" : content.trim();
        if (raw.isEmpty() || !raw.startsWith("{")) {
            return null;
        }
        try {
            JsonElement element = JsonParser.parseString(raw);
            return element.isJsonObject() ? element.getAsJsonObject() : null;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static String stripNoteLines(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (String line : value.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith(NOTE_PREFIX) || trimmed.startsWith(NOTE_PREFIX_ALT)) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(line);
        }
        return builder.toString().trim();
    }

    private static String noteFromDesc(String desc) {
        if (desc == null || desc.isEmpty()) {
            return null;
        }
        StringBuilder builder = new StringBuilder();
        for (String line : desc.split("\n")) {
            String trimmed = line.trim();
            String value = null;
            if (trimmed.startsWith(NOTE_PREFIX)) {
                value = trimmed.substring(NOTE_PREFIX.length()).trim();
            } else if (trimmed.startsWith(NOTE_PREFIX_ALT)) {
                value = trimmed.substring(NOTE_PREFIX_ALT.length()).trim();
            }
            if (value == null || value.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(value);
        }
        return builder.length() == 0 ? null : builder.toString();
    }

    private static String nameOf(JsonObject route) {
        return RouteNode.storedName(route);
    }

    private static String text(JsonObject source, String key) {
        if (source == null) {
            return null;
        }
        JsonElement element = source.get(key);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            return null;
        }
        String value = element.getAsString();
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    private static String textOrEmpty(JsonObject source, String key) {
        String value = text(source, key);
        return value == null ? "" : value;
    }

    private static int integer(JsonObject source, String key, int fallback) {
        JsonElement element = source.get(key);
        if (element == null || !element.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return element.getAsInt();
        } catch (NumberFormatException | UnsupportedOperationException ignored) {
            return fallback;
        }
    }

    private static JsonArray array(JsonObject source, String key) {
        if (source == null) {
            return null;
        }
        JsonElement element = source.get(key);
        return element != null && element.isJsonArray() ? element.getAsJsonArray() : null;
    }

    static final class Stored {
        final JsonObject json;
        final int fallbackDay;

        List<String> identity() {
            int day = integer(json, "day", fallbackDay);
            return java.util.Arrays.asList(String.valueOf(day > 0 ? day : fallbackDay),
                    nameOf(json), textOrEmpty(json, "time"));
        }

        Stored(JsonObject json, int fallbackDay) {
            this.json = json;
            this.fallbackDay = fallbackDay;
        }
    }
}
