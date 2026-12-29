package com.example.ems.gateway.mock;

import org.omg.CORBA.ORB;
import org.omg.CORBA.Object;

import java.util.Properties;

/**
 * 本地 Mock EMS 服务端骨架。
 *
 * IDL_STUB: 当前无法继承 skeleton（无编译产物），以骨架形式保留启动逻辑。
 * 真实接入 IDL stub 后：
 *  1. MockManagedElementMgr 继承 _ManagedElementManager_ISkeleton
 *  2. 从 mock-data/managed-elements.json 读取 ManagedElement_T 列表返回
 *  3. 在 setup() 中通过 NameService 注册各 Manager
 *
 * 本类在单测中用 @BeforeAll/@AfterAll 管理生命周期。
 */
public class MockEmsServer {

    private static ORB orb;
    private static String nameServiceIor;

    public static void setup() throws Exception {
        Properties props = new Properties();
        props.put("org.omg.CORBA.ORBClass", "org.jacorb.orb.ORB");
        props.put("org.omg.CORBA.ORBSingletonClass", "org.jacorb.orb.ORBSingleton");
        // IDL_STUB: 启动 JacORB 内嵌 NameService，拿到 IOR
        // org.jacorb.naming.NameServer.main(new String[]{"-port", "0"});
        // nameServiceIor = ...; // 从内嵌 NameServer 取 IOR
        orb = ORB.init(new String[]{}, props);
        Thread t = new Thread(orb::run, "mock-orb");
        t.setDaemon(true);
        t.start();
    }

    public static void shutdown() {
        if (orb != null) orb.shutdown(true);
    }

    /** 返回客户端连接时 ORB.init 需要的参数 */
    public static String[] getClientOrbArgs() {
        // IDL_STUB: 返回 -ORBInitRef NameService=<IOR>
        return new String[]{};
    }

    // IDL_STUB: 以下 MockManagedElementMgr 在获得 stub 后继承 skeleton 并实现接口
    // static class MockManagedElementMgr extends _ManagedElementManager_ISkeleton {
    //     public void getAllManagedElements(int howMany, ManagedElementListHolder list,
    //                                       ManagedElementIterator_IHolder iterator) {
    //         // 从 managed-elements.json 构造 ManagedElement_T[] 返回
    //     }
    // }
}
