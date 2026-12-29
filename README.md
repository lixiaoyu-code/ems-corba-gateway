# EMS CORBA Gateway

通过 CORBA/MTNM 协议与厂商 EMS 对接的网关服务。

---

## 环境要求

| 工具 | 版本 |
|------|------|
| JDK  | 17+  |
| Maven | 3.8+ |
| Python | 3.8+（IDL 编译用） |

---

## 快速开始

### 1. IDL 编译（首次或 IDL 有变更时）

```bash
mvn generate-sources
```

JacORB IDL 编译器会读取 `src/main/idl/`，输出到 `target/generated-sources/idl/`。
IDL 未变更时自动跳过（增量检查）。

### 2. 构建

```bash
mvn package -DskipTests
```

产物：`target/ems-corba-gateway-*.jar`

### 3. 运行

```bash
java -jar target/ems-corba-gateway-*.jar
```

默认端口 `8080`，可通过 `--server.port=xxxx` 覆盖：

```bash
java -jar target/ems-corba-gateway-*.jar --server.port=9090
```

### 4. 单元测试

```bash
mvn test
```

---

## 配置

编辑 `src/main/resources/application.yml`，或通过环境变量 / JVM 参数覆盖。

```yaml
ems:
  corba:
    host: ""                          # EMS 地址（留空则不自动连接）
    nameservice-port: 2089            # NameService 端口
    username: ""
    password: ""
    ems-session-factory-name: EmsSessionFactory  # NameService 中的注册条目名
    connect-timeout: 5000             # 连接超时（ms）
    request-timeout: 30000            # 请求超时（ms）
    heartbeat-interval: 30            # 心跳间隔（s）
    max-reconnect-attempts: 3         # 断线重连次数
```

> **联调注意**：`ems-session-factory-name` 各厂商不同。  
> 华为 NCE 等设备请先查询 NameService 实际注册的条目名，再填入此字段，  
> 也可在连接请求体中按次覆盖（见下文 API）。

---

## REST API

### 建立连接

```
POST /api/corba/connection
Content-Type: application/json
```

```json
{
  "host": "192.168.1.100",
  "nameservicePort": 2089,
  "username": "admin",
  "password": "secret",
  "emsSessionFactoryName": "EmsSessionFactory"
}
```

`emsSessionFactoryName` 可选，不传则使用 `application.yml` 中的配置值。

**响应示例**

```json
{
  "status": "CONNECTED",
  "config": {
    "host": "192.168.1.100",
    "nameservicePort": 2089,
    "username": "admin"
  }
}
```

### 查询连接状态

```
GET /api/corba/connection
```

### 断开连接

```
DELETE /api/corba/connection
```

---

## 常用 IDL 脚本

| 脚本 | 用途 |
|------|------|
| `src/main/scripts/compile_idl.py` | 增量 IDL 编译，Maven 自动调用 |
| `src/main/scripts/fix_omg_packages.py` | 修正 OMG 包名冲突，编译后自动执行 |

手动执行 IDL 编译（调试用）：

```bash
python3 src/main/scripts/compile_idl.py \
  src/main/idl \
  target/generated-sources/idl \
  ~/.m2/repository/org/jacorb/jacorb-idl-compiler/3.9/jacorb-idl-compiler-3.9.jar:~/.m2/repository/org/jacorb/jacorb-omgapi/3.9/jacorb-omgapi-3.9.jar
```

---

## 联调排查

| 现象 | 原因 | 处理 |
|------|------|------|
| `org.omg.CosNaming.NamingContextPackage.NotFound` | NameService 中找不到 `emsSessionFactoryName` | 登录 EMS 控制台查询实际注册名，更新配置或请求体 |
| `getEmsSession` 返回异常 / 拒绝 | 部分 EMS 要求 `client`（NmsSession_I）不为 null | 实现 `NmsSession_I` 并在建立会话时传入（待评估） |
| 心跳频繁断连 | `heartbeat-interval` 过短或 EMS 侧会话超时配置不匹配 | 调大 `heartbeat-interval` 或与厂商确认会话保活时间 |
