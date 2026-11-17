package com.zsy.wordmemoryapp;

import android.content.Context;
import android.net.Uri;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 词库导入：读取本地 JSON（assets 内置词库或用户选择的文件），解析成 Word 列表。
 *
 * <p>支持的 JSON 结构：</p>
 * <ul>
 *     <li>根数组：[{"word":"abandon","meaning":"v. 放弃","difficulty":3}, ...]</li>
 *     <li>对象：{"words":[ ... ]}</li>
 * </ul>
 */
public final class WordBankImporter {

    public static final String DEFAULT_ASSET = "word_bank.json";

    private WordBankImporter() {
    }

    /** 读取 assets 中的内置词库。 */
    public static List<Word> readFromAssets(Context context, String assetName) throws IOException {
        try (InputStream input = context.getAssets().open(assetName)) {
            return parse(readAll(input));
        }
    }

    /** 读取用户通过系统文件选择器选择的 JSON 文件（SAF 授权，无需存储权限）。 */
    public static List<Word> readFromUri(Context context, Uri uri) throws IOException {
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) {
                throw new IOException("无法打开所选文件");
            }
            return parse(readAll(input));
        }
    }

    /** 解析 JSON 文本，过滤空单词，非法条目跳过。 */
    public static List<Word> parse(String json) throws IOException {
        if (json == null || json.trim().isEmpty()) {
            throw new IOException("词库内容为空");
        }

        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (Exception e) {
            throw new IOException("JSON 解析失败：" + e.getMessage(), e);
        }

        JsonArray array;
        if (root.isJsonArray()) {
            array = root.getAsJsonArray();
        } else if (root.isJsonObject() && root.getAsJsonObject().has("words")
                && root.getAsJsonObject().get("words").isJsonArray()) {
            array = root.getAsJsonObject().getAsJsonArray("words");
        } else {
            throw new IOException("JSON 格式不正确：需要数组或包含 words 字段的对象");
        }

        List<Word> words = new ArrayList<>();
        for (JsonElement element : array) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject object = element.getAsJsonObject();
            String word = optString(object, "word");
            if (word == null || word.trim().isEmpty()) {
                continue;
            }
            String meaning = optString(object, "meaning");
            if (meaning == null || meaning.trim().isEmpty()) {
                meaning = "（暂无释义）";
            }
            int difficulty = 3;
            if (object.has("difficulty") && object.get("difficulty").isJsonPrimitive()) {
                try {
                    difficulty = object.get("difficulty").getAsInt();
                } catch (Exception ignored) {
                    difficulty = 3;
                }
            }
            words.add(new Word(word.trim(), meaning.trim(), difficulty, Word.STATE_LEARNING));
        }

        if (words.isEmpty()) {
            throw new IOException("词库中没有有效的单词");
        }
        return words;
    }

    private static String optString(JsonObject object, String key) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return null;
        }
        try {
            return object.get(key).getAsString();
        } catch (Exception e) {
            return null;
        }
    }

    private static String readAll(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int length;
        while ((length = input.read(buffer)) != -1) {
            output.write(buffer, 0, length);
        }
        return new String(output.toByteArray(), StandardCharsets.UTF_8);
    }
}
