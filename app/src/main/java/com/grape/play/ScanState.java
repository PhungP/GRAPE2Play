package com.grape.play;

import java.util.Locale;

/**
 * Trạng thái của MỘT nguồn nhạc từ xa (SMB/WebDAV/DLNA/đám mây), thuần Java, có test.
 * IDLE = chưa quét trong lần chạy này (thư viện lấy từ bản đã lưu). OFFLINE/AUTH_FAILED/FAILED là các dạng "quét lỗi" tách riêng
 * để người dùng biết vì sao; trong MỌI trạng thái lỗi, bản đã lưu vẫn được giữ và hiển thị.
 */
public final class ScanState {
    private ScanState() {}
    public enum State { IDLE, CONNECTING, SCANNING, READY, PARTIAL, OFFLINE, AUTH_FAILED, FAILED }

    /** Phân loại lỗi quét theo tên lớp ngoại lệ và thông điệp (smbj ghi mã NTSTATUS trong thông điệp). */
    public static State classifyError(String className, String message) {
        String c = className == null ? "" : className, m = message == null ? "" : message.toLowerCase(Locale.ROOT);
        if (m.contains("logon_failure") || m.contains("wrong_password") || m.contains("account_disabled") || m.contains("account_locked")
            || m.contains("authentication") || m.contains("401") || m.contains("unauthorized") || m.contains("access_denied") && m.contains("logon")) return State.AUTH_FAILED;
        if (c.contains("ConnectException") || c.contains("SocketTimeout") || c.contains("UnknownHost") || c.contains("NoRouteToHost") || c.contains("TransportException")
            || c.contains("SocketException") || c.contains("ConnectionException") || c.contains("ConnectionClosed") || c.contains("TimeoutException")
            || m.contains("timed out") || m.contains("timeout") || m.contains("unable to connect") || m.contains("connection refused") || m.contains("unreachable")
            || m.contains("failed to connect") || m.contains("connection reset")) return State.OFFLINE;
        return State.FAILED;
    }

    /** Nhãn ngắn hiển thị (tiếng Việt). [tracks] = số bài đang có trong thư viện của nguồn. */
    public static String label(State s, int tracks) {
        switch (s) {
            case CONNECTING: return "Đang kết nối…";
            case SCANNING: return "Đang quét…";
            case READY: return "Sẵn sàng";
            case PARTIAL: return "Sẵn sàng · quét chưa đầy đủ";
            case OFFLINE: return tracks > 0 ? "Ngoại tuyến — dùng bản đã lưu" : "Ngoại tuyến";
            case AUTH_FAILED: return tracks > 0 ? "Sai tài khoản/mật khẩu — dùng bản đã lưu" : "Sai tài khoản/mật khẩu";
            case FAILED: return tracks > 0 ? "Quét lỗi — dùng bản đã lưu" : "Quét lỗi";
            default: return tracks > 0 ? "Bản đã lưu" : "Chưa quét";
        }
    }
}
