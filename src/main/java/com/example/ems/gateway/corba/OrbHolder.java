package com.example.ems.gateway.corba;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.omg.CORBA.ORB;
import org.springframework.stereotype.Component;

import java.util.Properties;

/**
 * ORB 单例生命周期管理：init → 守护线程跑 run() → shutdown。
 */
@Component
public class OrbHolder {

    private ORB orb;

    @PostConstruct
    public void init() {
        Properties props = new Properties();
        props.put("org.omg.CORBA.ORBClass", "org.jacorb.orb.ORB");
        props.put("org.omg.CORBA.ORBSingletonClass", "org.jacorb.orb.ORBSingleton");
        orb = ORB.init(new String[]{}, props);
        Thread orbThread = new Thread(orb::run, "orb-runner");
        orbThread.setDaemon(true);
        orbThread.start();
    }

    @PreDestroy
    public void destroy() {
        if (orb != null) {
            orb.shutdown(true);
        }
    }

    public ORB getOrb() {
        return orb;
    }
}
