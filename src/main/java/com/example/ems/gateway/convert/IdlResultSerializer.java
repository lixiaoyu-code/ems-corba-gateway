package com.example.ems.gateway.convert;

import org.springframework.stereotype.Component;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * IDL 对象 → Jackson 可序列化的 Map/List/基础类型。
 *
 * 路由：
 *  null             → null
 *  基础类型/String  → 原样
 *  数组             → List，元素递归
 *  IDL enum         → toString()（有 value() 方法返回 int）
 *  struct/其他      → Map<字段名, 递归值>，只取 public 非 static 字段
 */
@Component
public class IdlResultSerializer {

    public Object serialize(Object obj) {
        if (obj == null) return null;
        Class<?> type = obj.getClass();

        // 基础类型和 String
        if (isPrimitive(type)) return obj;

        // 数组
        if (type.isArray()) {
            int len = Array.getLength(obj);
            List<Object> list = new ArrayList<>(len);
            for (int i = 0; i < len; i++) {
                list.add(serialize(Array.get(obj, i)));
            }
            return list;
        }

        // Iterable（防御）
        if (obj instanceof Iterable<?> iter) {
            List<Object> list = new ArrayList<>();
            for (Object item : iter) list.add(serialize(item));
            return list;
        }

        // IDL enum：有 value() 返回 int 的方法
        if (isIdlEnum(type)) {
            return obj.toString();
        }

        // struct / 其他 CORBA 对象：反射所有 public 非 static 字段
        Map<String, Object> map = new LinkedHashMap<>();
        for (Field f : type.getFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            try {
                map.put(f.getName(), serialize(f.get(obj)));
            } catch (IllegalAccessException ignored) {
                // public 字段不应发生，记个占位
                map.put(f.getName(), null);
            }
        }
        return map;
    }

    private boolean isPrimitive(Class<?> type) {
        return type.isPrimitive()
                || type == String.class
                || type == Integer.class || type == Long.class
                || type == Short.class || type == Double.class
                || type == Float.class || type == Boolean.class
                || type == Byte.class || type == Character.class;
    }

    private boolean isIdlEnum(Class<?> type) {
        try {
            Method m = type.getMethod("value");
            return m.getReturnType() == int.class;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }
}
