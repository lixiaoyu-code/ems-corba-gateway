package com.example.ems.gateway.registry;

import com.example.ems.gateway.config.GatewayConfig;
import emsSession.EmsSession_I;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 白名单方法注册表。
 * 启动后调用 refresh() 扫描 EmsSession 拿到的所有 Manager，
 * 过滤出允许调用的 get/find 方法，建立方法名 → MethodEntry 映射。
 */
@Component
public class MethodManager {

    private static final Logger log = LoggerFactory.getLogger(MethodManager.class);

    private static final Set<String> EXCLUDE_METHODS = Set.of(
            "getEventChannel", "getEmsSession",
            "getAllActiveAlarms", "getAllUnacknowledgedActiveAlarms",
            "getAllEMSAndMEActiveAlarms", "getAllEMSSystemActiveAlarms",
            "getAllEMSAndMEUnacknowledgedActiveAlarms",
            "getAllEMSSystemUnacknowledgedActiveAlarms",
            "getHistoryAlarmDataByPull"
    );

    private final GatewayConfig config;

    /** 方法名 → MethodEntry；冲突时 key 为 SimpleManagerName.methodName */
    private final Map<String, MethodEntry> registry = new ConcurrentHashMap<>();

    @Autowired
    public MethodManager(GatewayConfig config) {
        this.config = config;
    }

    /**
     * 由 EmsSessionKeeper 在连接成功后调用。
     */
    public synchronized void refresh(EmsSession_I session) {
        registry.clear();
        Map<String, Object> managers = getManagers(session);
        Map<String, String> nameToManager = new HashMap<>();

        for (Map.Entry<String, Object> e : managers.entrySet()) {
            String managerName = e.getKey();
            Object manager = e.getValue();
            for (Method method : manager.getClass().getMethods()) {
                String mName = method.getName();
                if (!isAllowed(mName)) continue;

                String[] paramNames = Arrays.stream(method.getParameters())
                        .map(Parameter::getName)
                        .toArray(String[]::new);

                if (registry.containsKey(mName)) {
                    // 冲突：把已有的和当前的都改用限定名
                    String existingManager = nameToManager.get(mName);
                    MethodEntry existing = registry.remove(mName);
                    registry.put(existingManager + "." + mName, existing);
                    registry.put(managerName + "." + mName,
                            new MethodEntry(method, manager, paramNames));
                } else {
                    registry.put(mName, new MethodEntry(method, manager, paramNames));
                    nameToManager.put(mName, managerName);
                }
            }
        }
        log.info("MethodManager refreshed: {} methods registered", registry.size());
    }

    public Optional<MethodEntry> lookup(String methodName) {
        return Optional.ofNullable(registry.get(methodName));
    }

    public Set<String> listAll() {
        return Collections.unmodifiableSet(registry.keySet());
    }

    private boolean isAllowed(String name) {
        if (EXCLUDE_METHODS.contains(name)) return false;
        if (config.getExcludeMethods().contains(name)) return false;
        return name.startsWith("get") || name.startsWith("find");
    }

    /**
     * 真实实现：getSupportedManagers() 枚举 manager 名，
     * getManager() 拿 Common_I，再按 manager 名反射 narrow 成具体 Manager 接口。
     */
    private Map<String, Object> getManagers(EmsSession_I session) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            emsSession.EmsSession_IPackage.managerNames_THolder namesHolder =
                    new emsSession.EmsSession_IPackage.managerNames_THolder();
            session.getSupportedManagers(namesHolder);

            for (String managerName : namesHolder.value) {
                try {
                    common.Common_IHolder h = new common.Common_IHolder();
                    session.getManager(managerName, h);
                    Object narrowed = narrowManager(managerName, h.value);
                    if (narrowed != null) {
                        result.put(managerName, narrowed);
                    }
                } catch (Exception e) {
                    log.warn("Failed to get manager {}: {}", managerName, e.getMessage());
                }
            }
        } catch (Exception e) {
            log.error("getSupportedManagers failed: {}", e.getMessage());
        }
        return result;
    }

    /**
     * 按 manager 名在已知包里反射找 XxxMgr_IHelper.narrow()。
     * shortcut: 包列表手工维护，新增 manager 模块的 IDL 时需同步补包名
     */
    private Object narrowManager(String managerName, common.Common_I commonObj) {
        String[] packages = {
                "managedElementManager", "multiLayerSubnetwork", "emsMgr", "equipment",
                "flowDomain", "flowDomainFragment", "topologicalLink", "terminationPoint",
                "subnetworkConnection", "mLSNPP", "mLSNPPLink", "protection",
                "trafficDescriptor", "transmissionDescriptor", "trafficConditioningProfile",
                "softwareAndDataManager", "maintenanceOps", "guiCutThrough", "aSAP", "callSNC"
        };
        for (String pkg : packages) {
            try {
                Class<?> helperClass = Class.forName(pkg + "." + managerName + "Helper");
                Method narrow = helperClass.getMethod("narrow", org.omg.CORBA.Object.class);
                return narrow.invoke(null, commonObj);
            } catch (ClassNotFoundException ignored) {
                // 不在这个包里，试下一个
            } catch (Exception e) {
                log.debug("narrow {} in {} failed: {}", managerName, pkg, e.getMessage());
            }
        }
        log.warn("No Helper found for manager: {}", managerName);
        return null;
    }
}
