package com.radish.protocol;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Encodes Java objects into standard RESP2 and RESP3 byte arrays.
 */
public class RespEncoder {

    public static byte[] encode(Object data) {
        return encode(data, 2);
    }

    public static byte[] encode(Object data, int version) {
        if (data instanceof RespRawPayload) {
            return ((RespRawPayload) data).getRawBytes();
        }
        StringBuilder sb = new StringBuilder();
        encodeToBuilder(data, sb, version);
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void encodeToBuilder(Object data, StringBuilder sb, int version) {
        if (data == null) {
            if (version == 3) {
                sb.append("_\r\n");
            } else {
                sb.append("$-1\r\n");
            }
        } else if (data instanceof Boolean b) {
            if (version == 3) {
                sb.append(b ? "#t\r\n" : "#f\r\n");
            } else {
                sb.append(":").append(b ? 1 : 0).append("\r\n");
            }
        } else if (data instanceof Double || data instanceof Float) {
            if (version == 3) {
                sb.append(",").append(data).append("\r\n");
            } else {
                String str = data.toString();
                sb.append("$").append(str.getBytes(StandardCharsets.UTF_8).length).append("\r\n").append(str).append("\r\n");
            }
        } else if (data instanceof RespSimpleString) {
            sb.append("+").append(((RespSimpleString) data).getValue()).append("\r\n");
        } else if (data instanceof RespError) {
            sb.append("-").append(((RespError) data).getMessage()).append("\r\n");
        } else if (data instanceof Integer || data instanceof Long) {
            sb.append(":").append(data).append("\r\n");
        } else if (data instanceof RespMap map) {
            if (version == 3) {
                sb.append("%").append(map.size()).append("\r\n");
                for (Map.Entry<Object, Object> entry : map.getEntries().entrySet()) {
                    encodeToBuilder(entry.getKey(), sb, version);
                    encodeToBuilder(entry.getValue(), sb, version);
                }
            } else {
                // RESP2 fallback: flat array [k1, v1, k2, v2...]
                sb.append("*").append(map.size() * 2).append("\r\n");
                for (Map.Entry<Object, Object> entry : map.getEntries().entrySet()) {
                    encodeToBuilder(entry.getKey(), sb, version);
                    encodeToBuilder(entry.getValue(), sb, version);
                }
            }
        } else if (data instanceof RespSet set) {
            if (version == 3) {
                sb.append("~").append(set.size()).append("\r\n");
                for (Object item : set.getMembers()) {
                    encodeToBuilder(item, sb, version);
                }
            } else {
                sb.append("*").append(set.size()).append("\r\n");
                for (Object item : set.getMembers()) {
                    encodeToBuilder(item, sb, version);
                }
            }
        } else if (data instanceof RespPush push) {
            if (version == 3) {
                sb.append(">").append(push.size()).append("\r\n");
                for (Object item : push.getElements()) {
                    encodeToBuilder(item, sb, version);
                }
            } else {
                sb.append("*").append(push.size()).append("\r\n");
                for (Object item : push.getElements()) {
                    encodeToBuilder(item, sb, version);
                }
            }
        } else if (data instanceof String str) {
            sb.append("$").append(str.getBytes(StandardCharsets.UTF_8).length).append("\r\n").append(str).append("\r\n");
        } else if (data instanceof byte[] bytes) {
            sb.append("$").append(bytes.length).append("\r\n").append(new String(bytes, StandardCharsets.UTF_8)).append("\r\n");
        } else if (data instanceof List<?> list) {
            sb.append("*").append(list.size()).append("\r\n");
            for (Object item : list) {
                encodeToBuilder(item, sb, version);
            }
        } else {
            String str = data.toString();
            sb.append("$").append(str.getBytes(StandardCharsets.UTF_8).length).append("\r\n").append(str).append("\r\n");
        }
    }
}
