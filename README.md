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

响应结构同上。

### 断开连接

```
DELETE /api/corba/connection
```

**响应示例**

```json
{
  "status": "DISCONNECTED",
  "config": null
}
```

`status` 枚举值：`CONNECTED` / `CONNECTING` / `DISCONNECTED` / `ERROR`。  
`config` 在已连接时包含 `host`、`nameservicePort`、`username`（密码不返回）；未连接时为 `null`。

### 查询连接状态（详细）

```
GET /api/corba/connection
```

响应结构同上。

---

### 调用 EMS 方法

```
POST /api/corba/invoke
Content-Type: application/json
```

```json
{
  "method": "getAllTopLevelSubnetworks",
  "params": {},
  "maxIterations": 10
}
```

| 字段 | 类型 | 说明 |
|------|------|------|
| `method` | string | 方法名，必须在白名单内（见下文）。同名方法来自不同 Manager 时用 `ManagerName.methodName` 格式 |
| `params` | object | key 为 IDL 参数名，value 为 JSON 值；`out` 参数无需传入 |
| `maxIterations` | integer | Iterator 场景最大翻页轮次，默认 1 |

**成功响应**

```json
{
  "success": true,
  "returnValue": "...",
  "outParams": {
    "subnetworkList": [...]
  },
  "error": null
}
```

**失败响应**

```json
{
  "success": false,
  "returnValue": null,
  "outParams": null,
  "error": {
    "code": "INVALID_METHOD",
    "message": "Method not allowed: deleteNE",
    "detail": null
  }
}
```

| `error.code` | HTTP 状态码 | 含义 |
|---|---|---|
| `INVALID_METHOD` | 405 | 方法不在白名单 |
| `SESSION_UNAVAILABLE` | 503 | CORBA 会话未建立或已断开 |
| `TYPE_CONVERT_ERROR` | 400 | 请求参数无法转换为对应 IDL 类型 |

#### 名称大小写敏感

- `method` 与 `params` 的 key 必须与 IDL 定义**完全一致**（区分大小写）：方法名按 Java 反射注册的原始方法名精确匹配，参数名按 IDL 生成的参数名精确匹配（代码中为 `params.get(pName)`，不做任何忽略大小写处理）。例如 IDL 中是 `how_many`，填 `howMany` 或 `How_Many` 均不生效，该参数会被当作 `null` 传入，可能导致 EMS 侧报错。
- IDL struct 的字段名同样区分大小写，如 `NameAndStringValue_T` 的字段是 `name` / `value`（小写），填 `Name` / `Value` 会转换失败并返回 `TYPE_CONVERT_ERROR`。

#### 具体调用示例

**示例 1：无入参方法 — `getEMS`**

IDL 签名：`void getEMS(out EMS_T emsInfo)`，无 `in` 参数。

```json
POST /api/corba/invoke
{
  "method": "getEMS",
  "params": {}
}
```

响应：

```json
{
  "success": true,
  "returnValue": null,
  "outParams": {
    "emsInfo": {
      "name": [{"name": "EMS", "value": "HUAWEI/NCE"}],
      "userLabel": "NCE",
      "nativeEMSName": "NCE",
      "emsVersion": "V800R022C10",
      "type": "TRANSPORT"
    }
  }
}
```

---

**示例 2：Iterator 分页方法 — `getAllManagedElements`**

IDL 签名：`void getAllManagedElements(in unsigned long how_many, out ManagedElementList_T meList, out ManagedElementIterator_I meIt)`

`how_many` 是每批最多返回条数；`meList` 和 `meIt` 是 `out` 参数，无需传入。`maxIterations` 控制最多翻几批（总条数 ≤ `how_many × maxIterations`）。

```json
POST /api/corba/invoke
{
  "method": "getAllManagedElements",
  "params": {
    "how_many": 100
  },
  "maxIterations": 5
}
```

响应：

```json
{
  "success": true,
  "returnValue": null,
  "outParams": {
    "_batches": [
      [{"name": [...], "userLabel": "NE-001", ...}, ...],
      [...]
    ]
  }
}
```

> `_batches` 是所有批次的合并数组，每个元素是一批 ME 列表。

---

**示例 3：带 NamingAttributes 入参 — `getManagedElement`**

IDL 签名：`void getManagedElement(in NamingAttributes_T managedElementName, out ManagedElement_T me)`

`NamingAttributes_T` 在 IDL 中是 `sequence<NameAndStringValue_T>`（即键值对数组），用于标识对象的层次名称。Java 侧映射为 `NameAndStringValue_T[]`，每个元素有 `name` 和 `value` 两个字段。

```json
POST /api/corba/invoke
{
  "method": "getManagedElement",
  "params": {
    "managedElementName": [
      {"name": "EMS", "value": "HUAWEI/NCE"},
      {"name": "ME",  "value": "NE-001"}
    ]
  }
}
```

响应：

```json
{
  "success": true,
  "returnValue": null,
  "outParams": {
    "me": {
      "name": [{"name": "EMS", "value": "HUAWEI/NCE"}, {"name": "ME", "value": "NE-001"}],
      "userLabel": "NE-001",
      "nativeEMSName": "DEVICE-A",
      "neType": "OSN9800",
      "softwareVersion": "V200R002C50"
    }
  }
}
```

> 具体的层次键（`EMS`、`ME` 等）和取值格式由各厂商 EMS 决定，接入前需向厂商确认对象命名规范（MTNM SD1-25）。

### 查询可调用方法列表

```
GET /api/corba/methods
```

返回当前白名单中所有可调用的方法名集合：

```json
["getAllTopLevelSubnetworks", "getNEs", "EmsInventoryMgr_I.getRoutes", ...]
```

白名单规则：只允许 `get*` / `find*` 前缀方法；告警类批量方法（如 `getAllActiveAlarms`）及 `getEventChannel`、`getEmsSession` 等被内置排除；`application.yml` 中 `ems.corba.exclude-methods` 可追加排除项。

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
