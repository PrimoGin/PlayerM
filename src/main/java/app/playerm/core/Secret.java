package app.playerm.core;

import com.sun.jna.platform.win32.Crypt32Util;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Mã hoá mật khẩu bằng DPAPI của Windows (thay Android Keystore trong readerPM).
 * Chỉ tài khoản Windows hiện tại giải mã được. Giá trị có tiền tố "enc1:".
 */
public final class Secret {

    private static final String PREFIX = "enc1:";

    private Secret() { }

    /** Trả về chuỗi đã mã hoá, hoặc "" nếu không mã hoá được (không bao giờ lưu mật khẩu dạng rõ). */
    public static String enc(String plain) {
        if (plain == null || plain.isEmpty()) return "";
        try {
            byte[] c = Crypt32Util.cryptProtectData(plain.getBytes(StandardCharsets.UTF_8));
            return PREFIX + Base64.getEncoder().encodeToString(c);
        } catch (Exception e) {
            return "";
        }
    }

    /** Giải mã; chuỗi không có tiền tố (bản lưu cũ) trả về nguyên văn; lỗi thì "". */
    public static String dec(String stored) {
        if (stored == null || stored.isEmpty()) return "";
        if (!stored.startsWith(PREFIX)) return stored;
        try {
            byte[] c = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            return new String(Crypt32Util.cryptUnprotectData(c), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }
}
