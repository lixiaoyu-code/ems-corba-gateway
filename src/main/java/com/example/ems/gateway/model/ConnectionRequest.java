package com.example.ems.gateway.model;

public class ConnectionRequest {
    private String host;
    private Integer nameservicePort;
    private String username;
    private String password;
    private Long connectTimeoutMs;
    private Long requestTimeoutMs;
    /** NameService 中 EmsSessionFactory 的注册条目名，各厂商可能不同，默认 "EmsSessionFactory" */
    private String emsSessionFactoryName;

    public String getHost() { return host; }
    public void setHost(String host) { this.host = host; }
    public Integer getNameservicePort() { return nameservicePort; }
    public void setNameservicePort(Integer nameservicePort) { this.nameservicePort = nameservicePort; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public Long getConnectTimeoutMs() { return connectTimeoutMs; }
    public void setConnectTimeoutMs(Long connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }
    public Long getRequestTimeoutMs() { return requestTimeoutMs; }
    public void setRequestTimeoutMs(Long requestTimeoutMs) { this.requestTimeoutMs = requestTimeoutMs; }
    public String getEmsSessionFactoryName() { return emsSessionFactoryName; }
    public void setEmsSessionFactoryName(String emsSessionFactoryName) { this.emsSessionFactoryName = emsSessionFactoryName; }
}
