package com.example.ems.gateway.registry;

import java.lang.reflect.Method;

/** 白名单中一条注册方法的完整信息 */
public record MethodEntry(
        Method method,
        Object managerInstance,
        /** IDL 方法参数名，顺序和 method.getParameters() 一致 */
        String[] paramNames
) {}
