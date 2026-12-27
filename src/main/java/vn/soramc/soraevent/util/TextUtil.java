package vn.soramc.soraevent.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.ArrayList;
import java.util.List;

/**
 * Bộ chuyển đổi màu chữ tương thích cả Java và Bedrock (Geyser) bằng Adventure LegacyComponentSerializer.
 * Hỗ trợ mã & và mã Hex &#RRGGBB, tự tắt italic mặc định trên tên/lore vật phẩm GUI.
 */
public final class TextUtil {

    private static final LegacyComponentSerializer SERIALIZER = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .hexCharacter('#')
            .useUnusualXRepeatedCharacterHexFormat()
            .build();

    private TextUtil() {}

    public static Component color(String text) {
        if (text == null || text.isEmpty()) return Component.empty();
        return SERIALIZER.deserialize(text).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static List<Component> colorList(List<String> lines) {
        List<Component> result = new ArrayList<>();
        if (lines == null) return result;
        for (String line : lines) {
            result.add(color(line));
        }
        return result;
    }

    public static String plain(Component component) {
        if (component == null) return "";
        return LegacyComponentSerializer.legacyAmpersand().serialize(component);
    }
}
