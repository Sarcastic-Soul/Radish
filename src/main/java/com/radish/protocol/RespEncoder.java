package com.radish.protocol;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Encodes Java objects into standard RESP byte arrays.
 */
public class RespEncoder {

    public static byte[] encode(Object data) {
        StringBuilder sb = new StringBuilder();
        encodeToBuilder(data, sb);
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void encodeToBuilder(Object data, StringBuilder sb) {
        if (data == null) {
            sb.append("$-1\r\n");
        } else if (data instanceof RespSimpleString) {
            sb.append("+").append(((RespSimpleString) data).getValue()).append("\r\n");
        } else if (data instanceof RespError) {
            sb.append("-").append(((RespError) data).getMessage()).append("\r\n");
        } else if (data instanceof Integer || data instanceof Long) {
            sb.append(":").append(data).append("\r\n");
        } else if (data instanceof String) {
            String str = (String) data;
            sb.append("$").append(str.getBytes(StandardCharsets.UTF_8).length).append("\r\n").append(str).append("\r\n");
        } else if (data instanceof byte[]) {
            byte[] bytes = (byte[]) data;
            sb.append("$").append(bytes.length).append("\r\n").append(new String(bytes, StandardCharsets.UTF_8)).append("\r\n");
        } else if (data instanceof List) {
            List<?> list = (List<?>) data;
            sb.append("*").append(list.size()).append("\r\n");
            for (Object item : list) {
                encodeToBuilder(item, sb);
            }
        } else {
            // Fallback to string representation
            String str = data.toString();
            sb.append("$").append(str.getBytes(StandardCharsets.UTF_8).length).append("\r\n").append(str).append("\r\n");
        }
    }
}
