package com.example.ems.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

@Configuration
@ConfigurationProperties(prefix = "ems.corba")
public class GatewayConfig {
    private String host = "";
    private int port = 2809;
    private int nameservicePort = 2089;
    private String username = "";
    private String password = "";
    private long connectTimeout = 5000;
    private long requestTimeout = 30000;
    private long heartbeatInterval = 30;
    private int maxReconnectAttempts = 3;
    private List<String> excludeMethods = new ArrayList<>();
    private String emsSessionFactoryName = "EmsSessionFactory";

    public String getHost() { return host; }
    public void setHost(String host) { this.host = host; }
    public int getPort() { return port; }
    public void setPort(int port) { this.port = port; }
    public int getNameservicePort() { return nameservicePort; }
    public void setNameservicePort(int nameservicePort) { this.nameservicePort = nameservicePort; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public long getConnectTimeout() { return connectTimeout; }
    public void setConnectTimeout(long connectTimeout) { this.connectTimeout = connectTimeout; }
    public long getRequestTimeout() { return requestTimeout; }
    public void setRequestTimeout(long requestTimeout) { this.requestTimeout = requestTimeout; }
    public long getHeartbeatInterval() { return heartbeatInterval; }
    public void setHeartbeatInterval(long heartbeatInterval) { this.heartbeatInterval = heartbeatInterval; }
    public int getMaxReconnectAttempts() { return maxReconnectAttempts; }
    public void setMaxReconnectAttempts(int maxReconnectAttempts) { this.maxReconnectAttempts = maxReconnectAttempts; }
    public List<String> getExcludeMethods() { return excludeMethods; }
    public void setExcludeMethods(List<String> excludeMethods) { this.excludeMethods = excludeMethods; }
    public String getEmsSessionFactoryName() { return emsSessionFactoryName; }
    public void setEmsSessionFactoryName(String emsSessionFactoryName) { this.emsSessionFactoryName = emsSessionFactoryName; }
}
