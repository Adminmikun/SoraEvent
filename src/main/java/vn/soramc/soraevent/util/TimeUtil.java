package vn.soramc.soraevent.util;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.Duration;
import java.time.format.DateTimeParseException;

/**
 * Tiện ích thời gian chuẩn Việt Nam (UTC+7 / Asia/Ho_Chi_Minh).
 * Đảm bảo reset giới hạn ngày và chuyển pha PREVIEW/ACTIVE/ENDED luôn đúng 00:00 giờ VN
 * dù container Pterodactyl chạy UTC+0.
 */
public final class TimeUtil {

    public static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DAY_KEY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DISPLAY_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private TimeUtil() {}

    public static ZonedDateTime nowVn() {
        return ZonedDateTime.now(VN_ZONE);
    }

    public static String todayKeyVn() {
        return nowVn().format(DAY_KEY_FMT);
    }

    public static ZonedDateTime parseIsoOrNull(String iso) {
        if (iso == null || iso.isBlank()) return null;
        String trimmed = iso.trim();
        try {
            return OffsetDateTime.parse(trimmed).atZoneSameInstant(VN_ZONE);
        } catch (DateTimeParseException e1) {
            try {
                return ZonedDateTime.parse(trimmed).withZoneSameInstant(VN_ZONE);
            } catch (DateTimeParseException e2) {
                try {
                    return LocalDateTime.parse(trimmed).atZone(VN_ZONE);
                } catch (DateTimeParseException e3) {
                    return null;
                }
            }
        }
    }

    public static String formatVn(ZonedDateTime zdt) {
        if (zdt == null) return "Chưa đặt lịch";
        return zdt.withZoneSameInstant(VN_ZONE).format(DISPLAY_FMT) + " (VN)";
    }

    public static String formatRemaining(ZonedDateTime target) {
        if (target == null) return "Không xác định";
        Duration d = Duration.between(nowVn(), target);
        if (d.isNegative() || d.isZero()) return "Đã đến giờ";
        long days = d.toDays();
        long hours = d.toHoursPart();
        long mins = d.toMinutesPart();
        long secs = d.toSecondsPart();
        if (days > 0) return days + " ngày " + hours + " giờ " + mins + " phút";
        if (hours > 0) return hours + " giờ " + mins + " phút";
        if (mins > 0) return mins + " phút " + secs + " giây";
        return secs + " giây";
    }

    public static String formatRemainingMs(long expireEpochMs) {
        long rem = expireEpochMs - Instant.now().toEpochMilli();
        if (rem <= 0) return "Hết hạn";
        long mins = rem / 60000L;
        long secs = (rem % 60000L) / 1000L;
        if (mins > 0) return mins + "p " + secs + "s";
        return secs + "s";
    }
}
