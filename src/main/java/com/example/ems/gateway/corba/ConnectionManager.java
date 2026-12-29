package com.example.ems.gateway.corba;

import com.example.ems.gateway.config.GatewayConfig;
import com.example.ems.gateway.model.ConnectionRequest;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class ConnectionManager {

    private static final Logger log = LoggerFactory.getLogger(ConnectionManager.class);

    private final EmsSessionKeeper sessionKeeper;
    private final GatewayConfig config;

    /** 当前生效的连接参数（密码不存储） */
    private volatile ConnectionInfo currentInfo;

    @Autowired
    public ConnectionManager(EmsSessionKeeper sessionKeeper, GatewayConfig config) {
        this.sessionKeeper = sessionKeeper;
        this.config = config;
    }

    @PostConstruct
    public void autoConnect() {
        if (StringUtils.hasText(config.getHost()) && StringUtils.hasText(config.getUsername())) {
            log.info("Auto-connecting to EMS {}:{}", config.getHost(), config.getNameservicePort());
            connect(config.getHost(), config.getNameservicePort(),
                    config.getUsername(), config.getPassword(), config.getEmsSessionFactoryName());
        }
    }

    public void connect(ConnectionRequest req) {
        String factoryName = StringUtils.hasText(req.getEmsSessionFactoryName())
                ? req.getEmsSessionFactoryName()
                : config.getEmsSessionFactoryName();
        connect(req.getHost(),
                req.getNameservicePort() != null ? req.getNameservicePort() : config.getNameservicePort(),
                req.getUsername(), req.getPassword(), factoryName);
    }

    public void disconnect() {
        sessionKeeper.close();
        currentInfo = null;
    }

    public StatusInfo getStatus() {
        return new StatusInfo(sessionKeeper.getStatus().name(), currentInfo);
    }

    private void connect(String host, int nsPort, String user, String password, String factoryName) {
        sessionKeeper.connect(host, nsPort, user, password, factoryName);
        currentInfo = new ConnectionInfo(host, nsPort, user); // 密码不存入 currentInfo
    }

    public static class ConnectionInfo {
        private final String host;
        private final int nameservicePort;
        private final String username;

        public ConnectionInfo(String host, int nameservicePort, String username) {
            this.host = host;
            this.nameservicePort = nameservicePort;
            this.username = username;
        }

        public String getHost() { return host; }
        public int getNameservicePort() { return nameservicePort; }
        public String getUsername() { return username; }
    }

    public static class StatusInfo {
        private final String status;
        private final ConnectionInfo config;

        public StatusInfo(String status, ConnectionInfo config) {
            this.status = status;
            this.config = config;
        }

        public String getStatus() { return status; }
        public ConnectionInfo getConfig() { return config; }
    }
}
