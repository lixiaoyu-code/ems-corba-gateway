package com.example.ems.gateway.corba;

import com.example.ems.gateway.convert.IdlResultSerializer;
import com.example.ems.gateway.convert.IdlTypeConverter;
import com.example.ems.gateway.model.InvokeResponse;
import com.example.ems.gateway.registry.MethodEntry;
import com.example.ems.gateway.registry.RecursiveCallExecutor;
import com.example.ems.gateway.registry.RecursiveCallExecutor.HolderArg;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 反射调用核心。职责：
 *  1. 按方法签名构造参数（in 走 IdlTypeConverter，out/inout new Holder）
 *  2. invoke
 *  3. 收集返回值 + Holder.value 组装 InvokeResponse
 *
 * IDL_STUB: ProcessingFailureException 以反射判断类名，真实接入时可强类型 catch。
 */
@Component
public class CorbaDispatcher {

    private static final Logger log = LoggerFactory.getLogger(CorbaDispatcher.class);

    private final IdlTypeConverter typeConverter;
    private final IdlResultSerializer serializer;
    private final RecursiveCallExecutor recursiveExecutor;

    @Autowired
    public CorbaDispatcher(IdlTypeConverter typeConverter,
                            IdlResultSerializer serializer,
                            RecursiveCallExecutor recursiveExecutor) {
        this.typeConverter = typeConverter;
        this.serializer = serializer;
        this.recursiveExecutor = recursiveExecutor;
    }

    public InvokeResponse dispatch(MethodEntry entry, Map<String, Object> params, int maxIterations) {
        Method method = entry.method();
        Parameter[] parameters = method.getParameters();
        Class<?>[] paramTypes = method.getParameterTypes();
        String[] paramNames = entry.paramNames();

        Object[] args = new Object[parameters.length];
        List<HolderArg> holderArgs = new ArrayList<>();
        List<HolderArg> iteratorHolderArgs = new ArrayList<>();

        // 1. 构造入参：in 参数按名取值转换，out/inout new Holder
        for (int i = 0; i < parameters.length; i++) {
            Class<?> type = paramTypes[i];
            String pName = paramNames.length > i ? paramNames[i] : parameters[i].getName();

            if (isHolderType(type)) {
                Object holder = newHolder(type);
                args[i] = holder;
                HolderArg ha = new HolderArg(pName, holder);
                holderArgs.add(ha);
                if (RecursiveCallExecutor.isIteratorType(type)) {
                    iteratorHolderArgs.add(ha);
                }
            } else {
                Object rawValue = params != null ? params.get(pName) : null;
                args[i] = typeConverter.convert(rawValue, type); // 转换失败抛 TypeConvertException 由 Controller 捕获
            }
        }

        // 2. invoke
        Object returnValue;
        try {
            returnValue = method.invoke(entry.managerInstance(), args);
        } catch (java.lang.reflect.InvocationTargetException ite) {
            return toCorbaError(ite.getCause());
        } catch (Exception e) {
            return InvokeResponse.fail("CORBA_EXCEPTION", e.getMessage(), e.toString());
        }

        // 3. 组装结果
        Map<String, Object> outParams = new LinkedHashMap<>();

        // iterator 场景：多轮拉取合并
        if (!iteratorHolderArgs.isEmpty()) {
            List<Object> batches = recursiveExecutor.drainIterator(entry, args, iteratorHolderArgs, maxIterations);
            outParams.put("_batches", serializer.serialize(batches.toArray()));
        }

        // 非 iterator Holder 的 .value
        for (HolderArg ha : holderArgs) {
            Object holder = ha.holder();
            Class<?> holderValueType = holderValueFieldType(holder);
            if (holderValueType == null || !RecursiveCallExecutor.isIteratorType(holderValueType)) {
                outParams.put(ha.paramName(), serializer.serialize(holderValue(holder)));
            }
        }

        Object serializedReturn = method.getReturnType() == void.class
                ? null : serializer.serialize(returnValue);

        return InvokeResponse.ok(serializedReturn, outParams.isEmpty() ? null : outParams);
    }

    private boolean isHolderType(Class<?> type) {
        return type.getSimpleName().endsWith("Holder");
    }

    private Object newHolder(Class<?> holderType) {
        try {
            return holderType.getDeclaredConstructor().newInstance();
        } catch (Exception e) {
            throw new RuntimeException("Cannot instantiate Holder: " + holderType.getSimpleName(), e);
        }
    }

    private Object holderValue(Object holder) {
        try {
            Field f = holder.getClass().getField("value");
            return f.get(holder);
        } catch (Exception e) {
            return null;
        }
    }

    private Class<?> holderValueFieldType(Object holder) {
        try {
            Field f = holder.getClass().getField("value");
            return f.getType();
        } catch (Exception e) {
            return null;
        }
    }

    /** IDL_STUB: 真实接入替换为 catch ProcessingFailureException e */
    private InvokeResponse toCorbaError(Throwable cause) {
        if (cause == null) return InvokeResponse.fail("CORBA_EXCEPTION", "unknown", null);
        String className = cause.getClass().getName();
        if (className.contains("ProcessingFailureException")) {
            String reason = getField(cause, "errorReason");
            String code = getField(cause, "errorCode");
            return InvokeResponse.fail("CORBA_EXCEPTION",
                    "EMS ProcessingFailure: " + reason, "errorCode=" + code);
        }
        return InvokeResponse.fail("CORBA_EXCEPTION", cause.getMessage(), cause.toString());
    }

    private String getField(Object obj, String fieldName) {
        try {
            Field f = obj.getClass().getField(fieldName);
            Object v = f.get(obj);
            return v != null ? v.toString() : "";
        } catch (Exception e) {
            return "";
        }
    }
}
