package com.example.serialreaderhelper;

public class ByteUtil {
    private static final char[] HEX_CHAR = {'0', '1', '2', '3', '4', '5', '6', '7',
            '8', '9', 'A', 'B', 'C', 'D', 'E', 'F'};

    /**
     * 字节数组转十六进制字符串
     */
    public static String bytesToHexString(byte[] bytes, int length) {
        if (bytes == null || length <= 0) {
            return null;
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            sb.append(HEX_CHAR[(bytes[i] & 0xFF) >>> 4]);
            sb.append(HEX_CHAR[bytes[i] & 0x0F]);
        }
        return sb.toString();
    }

    /**
     * 十六进制字符串转字节数组
     */
    public static byte[] hexStringToBytes(String hexString) {
        if (hexString == null || hexString.trim().equals("")) {
            return new byte[0];
        }

        // 移除可能的xx占位符（如果有）
        hexString = hexString.replace("xx", "00");
        
        int length = hexString.length();
        if (length % 2 != 0) {
            hexString = "0" + hexString;
            length = hexString.length();
        }

        char[] hexChars = hexString.toCharArray();
        byte[] bytes = new byte[length / 2];

        for (int i = 0; i < length; i += 2) {
            bytes[i / 2] = (byte) ((Character.digit(hexChars[i], 16) << 4)
                    + Character.digit(hexChars[i + 1], 16));
        }
        return bytes;
    }
}