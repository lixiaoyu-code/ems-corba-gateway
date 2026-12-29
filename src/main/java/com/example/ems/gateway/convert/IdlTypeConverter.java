package com.example.ems.gateway.convert;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Parameter;
import java.util.List;
import java.util.Map;

/**
 * JSON 值 → IDL 强类型对象。
 *
 * 类型路由：
 *  基础类型  → 直接转
 *  数组       → 递归转每元素，反射建数组
 *  IDL enum  → 调 from_string(String)
 *  Holder    → 不处理（Dispatcher 负责 new）
 *  struct    → 反射找全参构造器，按构造器参数名从 JSON Map 取值递归构造
 */
@Component
public class IdlTypeConverter {

    private final ObjectMapper objectMapper;

    @Autowired
    public IdlTypeConverter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @SuppressWarnings("unchecked")
    public Object convert(Object jsonValue, Class<?> targetType) {
        if (jsonValue == null) return null;

        // 基础类型
        if (targetType == String.class)                               return jsonValue.toString();
        if (targetType == int.class || targetType == Integer.class)   return toInt(jsonValue);
        if (targetType == long.class || targetType == Long.class)      return toLong(jsonValue);
        if (targetType == short.class || targetType == Short.class)    return toShort(jsonValue);
        if (targetType == boolean.class || targetType == Boolean.class) return toBool(jsonValue);

        // Holder → Dispatcher 处理
        if (targetType.getSimpleName().endsWith("Holder")) return null;

        // IDL enum：有静态方法 from_string(String)
        if (hasFromString(targetType)) {
            try {
                return targetType.getMethod("from_string", String.class)
                        .invoke(null, jsonValue.toString());
            } catch (Exception e) {
                throw new TypeConvertException(
                        "Cannot convert enum " + targetType.getSimpleName() + ": " + jsonValue, e);
            }
        }

        // 数组（IDL sequence）
        if (targetType.isArray()) {
            List<?> list = toList(jsonValue);
            Class<?> elementType = targetType.getComponentType();
            Object arr = Array.newInstance(elementType, list.size());
            for (int i = 0; i < list.size(); i++) {
                Array.set(arr, i, convert(list.get(i), elementType));
            }
            return arr;
        }

        // IDL struct：找参数最多的构造器，按参数名从 JSON Map 取值
        Map<String, Object> map = toMap(jsonValue);
        Constructor<?> ctor = null;
        for (Constructor<?> c : targetType.getConstructors()) {
            if (ctor == null || c.getParameterCount() > ctor.getParameterCount()) {
                ctor = c;
            }
        }
        if (ctor == null) throw new TypeConvertException("No constructor for " + targetType.getSimpleName());

        Parameter[] params = ctor.getParameters();
        Object[] args = new Object[params.length];
        for (int i = 0; i < params.length; i++) {
            args[i] = convert(map.get(params[i].getName()), params[i].getType());
        }
        try {
            return ctor.newInstance(args);
        } catch (Exception e) {
            throw new TypeConvertException("Cannot construct " + targetType.getSimpleName(), e);
        }
    }

    private boolean hasFromString(Class<?> type) {
        try {
            type.getMethod("from_string", String.class);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private List<?> toList(Object v) {
        if (v instanceof List) return (List<?>) v;
        throw new TypeConvertException("Expected JSON array but got: " + v.getClass().getSimpleName());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> toMap(Object v) {
        if (v instanceof Map) return (Map<String, Object>) v;
        throw new TypeConvertException("Expected JSON object but got: " + v.getClass().getSimpleName());
    }

    private int toInt(Object v) {
        if (v instanceof Number n) return n.intValue();
        return Integer.parseInt(v.toString());
    }

    private long toLong(Object v) {
        if (v instanceof Number n) return n.longValue();
        return Long.parseLong(v.toString());
    }

    private short toShort(Object v) {
        if (v instanceof Number n) return n.shortValue();
        return Short.parseShort(v.toString());
    }

    private boolean toBool(Object v) {
        if (v instanceof Boolean b) return b;
        return Boolean.parseBoolean(v.toString());
    }

    public static class TypeConvertException extends RuntimeException {
        public TypeConvertException(String msg) { super(msg); }
        public TypeConvertException(String msg, Throwable cause) { super(msg, cause); }
    }
}
