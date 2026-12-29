package com.example.ems.gateway.corba;

import com.example.ems.gateway.config.GatewayConfig;
import com.example.ems.gateway.registry.MethodManager;
import emsSession.EmsSession_I;
import emsSession.EmsSession_IHolder;
import emsSessionFactory.EmsSessionFactory_I;
import emsSessionFactory.EmsSessionFactory_IHelper;
import mtnmVersion.Version_I;
import mtnmVersion.Version_IHelper;
import org.omg.CORBA.ORB;
import org.omg.CosNaming.NamingContextExt;
import org.omg.CosNaming.NamingContextExtHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.atomic.AtomicReference;

/**
 * EMS 会话生命周期：连接、心跳保活、失效重连。
 */
@Component
public class EmsSessionKeeper {

    private static final Logger log = LoggerFactory.getLogger(EmsSessionKeeper.class);

    public enum Status { DISCONNECTED, CONNECTED, RECONNECTING }

    private final OrbHolder orbHolder;
    private final GatewayConfig config;
    private MethodManager methodManager; // 延迟注入，避免循环依赖

    private final AtomicReference<EmsSession_I> session = new AtomicReference<>();
    private final AtomicReference<Status> status = new AtomicReference<>(Status.DISCONNECTED);
    private final ReentrantLock reconnectLock = new ReentrantLock();

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "ems-heartbeat");
        t.setDaemon(true);
        return t;
    });
    private ScheduledFuture<?> heartbeatFuture;

    private String currentHost;
    private int currentNsPort;
    private String currentUser;
    private String currentPassword; // 只存内存，不落盘不打日志
    private String currentFactoryName;

    @Autowired
    public EmsSessionKeeper(OrbHolder orbHolder, GatewayConfig config) {
        this.orbHolder = orbHolder;
        this.config = config;
    }

    // 延迟注入避免 Spring 循环依赖
    @Autowired
    public void setMethodManager(MethodManager methodManager) {
        this.methodManager = methodManager;
    }

    public void connect(String host, int nsPort, String user, String password, String factoryName) {
        reconnectLock.lock();
        try {
            doDisconnect();
            currentHost = host;
            currentNsPort = nsPort;
            currentUser = user;
            currentPassword = password;
            currentFactoryName = factoryName;
            doConnect();
            scheduleHeartbeat();
        } finally {
            reconnectLock.unlock();
        }
    }

    public void close() {
        reconnectLock.lock();
        try {
            doDisconnect();
        } finally {
            reconnectLock.unlock();
        }
    }

    /** 获取会话；无连接时抛出异常，调用方直接返回 SESSION_UNAVAILABLE */
    public EmsSession_I getSession() {
        EmsSession_I s = session.get();
        if (s == null || status.get() != Status.CONNECTED) {
            throw new SessionUnavailableException("EMS session not available, status=" + status.get());
        }
        return s;
    }

    public Status getStatus() {
        return status.get();
    }

    // ── 内部 ───────────────────────────────────────────────────────

    private void doConnect() {
        try {
            ORB orb = orbHolder.getOrb();
            // 1. 解析 NameService
            String corbaloc = "corbaloc:iiop:" + currentHost + ":" + currentNsPort + "/NameService";
            org.omg.CORBA.Object nsRef = orb.string_to_object(corbaloc);
            NamingContextExt nc = NamingContextExtHelper.narrow(nsRef);
            // 2. 拿 EmsSessionFactory
            org.omg.CORBA.Object factoryRef = nc.resolve_str(currentFactoryName);
            EmsSessionFactory_I factory = EmsSessionFactory_IHelper.narrow(factoryRef);
            // 3. 登录拿 EmsSession；client 传 null 表示本端不实现告警推送回调
            EmsSession_IHolder sessionHolder = new EmsSession_IHolder();
            factory.getEmsSession(currentUser, currentPassword, null, sessionHolder);
            EmsSession_I s = sessionHolder.value;
            session.set(s);
            status.set(Status.CONNECTED);
            log.info("EMS session connected to {}:{} (factory={})", currentHost, currentNsPort, currentFactoryName);
            if (methodManager != null) {
                methodManager.refresh(s);
            }
        } catch (Exception e) {
            status.set(Status.DISCONNECTED);
            session.set(null);
            throw new SessionUnavailableException("Connect failed: " + e.getMessage(), e);
        }
    }

    private void doDisconnect() {
        if (heartbeatFuture != null) {
            heartbeatFuture.cancel(false);
            heartbeatFuture = null;
        }
        EmsSession_I s = session.getAndSet(null);
        if (s != null) {
            try { s.endSession(); } catch (Exception ignored) {}
        }
        status.set(Status.DISCONNECTED);
    }

    private void scheduleHeartbeat() {
        long interval = config.getHeartbeatInterval();
        heartbeatFuture = scheduler.scheduleAtFixedRate(this::heartbeat, interval, interval, TimeUnit.SECONDS);
    }

    private void heartbeat() {
        if (status.get() != Status.CONNECTED) return;
        try {
            EmsSession_I s = session.get();
            if (s == null) throw new IllegalStateException("session is null");
            // narrow 成 Version_I 做轻量心跳（EmsSession_I 继承链上有 Version_I）
            Version_I ver = Version_IHelper.narrow(s);
            ver.getVersion();
        } catch (Exception e) {
            log.warn("Heartbeat failed, triggering reconnect: {}", e.getMessage());
            triggerReconnect();
        }
    }

    private void triggerReconnect() {
        status.set(Status.RECONNECTING);
        reconnectLock.lock();
        try {
            if (status.get() != Status.RECONNECTING) return; // 已被其他线程恢复
            int attempts = config.getMaxReconnectAttempts();
            for (int i = 1; i <= attempts; i++) {
                try {
                    doConnect();
                    log.info("Reconnected on attempt {}", i);
                    return;
                } catch (Exception e) {
                    log.warn("Reconnect attempt {}/{} failed: {}", i, attempts, e.getMessage());
                    sleepQuietly(2000);
                }
            }
            log.error("All reconnect attempts exhausted, staying DISCONNECTED");
            status.set(Status.DISCONNECTED);
        } finally {
            reconnectLock.unlock();
        }
    }

    private void sleepQuietly(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
    }
}
