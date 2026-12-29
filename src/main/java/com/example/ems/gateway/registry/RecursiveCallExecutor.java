package com.example.ems.gateway.registry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * iterator 场景的多轮拉取执行器。
 * 结束条件（或的关系）：
 *  1. next_n 返回 false（服务端无更多数据）
 *  2. 达到 maxIterations
 * 无论哪种结束都必须调 destroy() 释放服务端资源，放 finally。
 *
 * IDL_STUB: iterator 对象以 Object 占位，next_n/destroy 用反射调。
 */
@Component
public class RecursiveCallExecutor {

    private static final Logger log = LoggerFactory.getLogger(RecursiveCallExecutor.class);

    /**
     * @param entry 已定位的方法（如 getAllManagedElements）
     * @param args  Dispatcher 已构造好的完整参数数组（含 Holder）
     * @param iteratorHolderArgs 调用完成后从中提取 iterator 对象继续拉取
     * @param maxIterations 最大轮次
     */
    public List<Object> drainIterator(MethodEntry entry, Object[] args,
                                     List<HolderArg> iteratorHolderArgs, int maxIterations) {
        List<Object> collected = new ArrayList<>();
        if (iteratorHolderArgs == null || iteratorHolderArgs.isEmpty()) return collected;

        for (HolderArg ha : iteratorHolderArgs) {
            try {
                Object iterator = holderValue(ha.holder());
                if (iterator == null) continue;
                collectBatch(collected, ha);
                int iterations = 0;
                while (iterations < maxIterations) {
                    iterations++;
                    Boolean more = callNextN(iterator, collected);
                    if (more == null || !more) break;
                }
                callDestroy(iterator);
            } catch (Exception e) {
                log.warn("Iterator drain failed: {}", e.getMessage());
            }
        }
        return collected;
    }

    /** 判断某出参类型是否为 iterator：类型名含 Iterator_I */
    public static boolean isIteratorType(Class<?> type) {
        return type != null && type.getName().contains("Iterator_I");
    }

    private void collectBatch(List<Object> collected, HolderArg ha) {
        Object v = holderValue(ha.holder());
        if (v != null && !isIteratorValue(v)) collected.add(v);
    }

    private boolean isIteratorValue(Object v) {
        return v.getClass().getName().contains("Iterator_I");
    }

    /**
     * IDL_STUB: next_n(in unsigned long how_many, out ListHolder) → boolean
     * 反射调用 iterator.next_n。
     */
    private Boolean callNextN(Object iterator, List<Object> collected) {
        try {
            Method nextN = findMethod(iterator.getClass(), "next_n");
            if (nextN == null) return null;
            Object[] out = buildNextNArgs(nextN);
            Object result = nextN.invoke(iterator, out);
            extractBatch(out, collected);
            return result instanceof Boolean b ? b : null;
        } catch (Exception e) {
            log.warn("next_n invoke failed: {}", e.getMessage());
            return null;
        }
    }

    private Object[] buildNextNArgs(Method nextN) {
        Object[] args = new Object[nextN.getParameterCount()];
        Class<?>[] types = nextN.getParameterTypes();
        for (int i = 0; i < types.length; i++) {
            if (isHolderType(types[i])) {
                try {
                    args[i] = types[i].getDeclaredConstructor().newInstance();
                } catch (Exception e) {
                    args[i] = null;
                }
            } else if (types[i] == int.class || types[i] == long.class
                    || types[i] == Integer.class || types[i] == Long.class) {
                args[i] = 100; // 每轮拉取批量
            }
        }
        return args;
    }

    private void extractBatch(Object[] args, List<Object> collected) {
        for (Object a : args) {
            if (a != null && isHolderType(a.getClass())) {
                Object v = holderValue(a);
                if (v != null) collected.add(v);
            }
        }
    }

    private void callDestroy(Object iterator) {
        try {
            Method destroy = findMethod(iterator.getClass(), "destroy");
            if (destroy != null) destroy.invoke(iterator);
        } catch (Exception e) {
            log.warn("iterator destroy failed: {}", e.getMessage());
        }
    }

    private Method findMethod(Class<?> clazz, String name) {
        for (Method m : clazz.getMethods()) {
            if (m.getName().equals(name)) return m;
        }
        return null;
    }

    private boolean isHolderType(Class<?> type) {
        return type.getSimpleName().endsWith("Holder");
    }

    private Object holderValue(Object holder) {
        try {
            Field f = holder.getClass().getField("value");
            return f.get(holder);
        } catch (Exception e) {
            return null;
        }
    }

    /** Dispatcher 构造好的 Holder 参数及其参数名 */
    public record HolderArg(String paramName, Object holder) {}
}
