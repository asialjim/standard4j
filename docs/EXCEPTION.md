# 异常体系与统一响应体（`exception` / `result`）

两件事绑在一起说，因为它们是同一个问题的两半：**错误怎么表达**（`exception`）和**错误怎么返回给调用方**（`result`）。

---

## `ResCode`：一个错误码，三个身份

```java
public interface ResCode extends Code {
    int getStatus();                              // HTTP 状态码
    default String getMsg() { return getLabel(); }
    default BusinessException ex() { ... }        // 构造异常
    default BusinessException ex(String message) { ... }
    default void thr() { throw ex(); }            // 直接抛出
    default void thr(String message) { throw ex(message); }
}
```

`ResCode` **继承 `Code`**，所以一个错误码同时是：

1. **字典项** — 有 `getCode()` 和 `getLabel()`，能被统一处理和序列化
2. **HTTP 状态载体** — `getStatus()` 直接对应响应码
3. **异常工厂** — `ex()` / `thr()` 一行抛

这三者绑在一起的价值：**定义错误码就是一处的事**。

```java
public enum UserErrorCode implements ResCode {
    USER_NOT_FOUND("A0201", "用户不存在", 404);

    // getCode / getLabel / getStatus 三步实现
}
```

不用再写：一个常量类、一个 HTTP 状态映射表、一个异常构造器。

---

## 异常层级

```text
RuntimeException
├── BusinessException    业务异常，调用方可以处理（用户不存在、余额不足）
└── SystemException      系统异常，调用方通常处理不了（数据库挂了、配置缺失）
```

两者都 `implements ResCode`，所以异常本身也携带码值和 HTTP 状态。

### `BusinessException`

```java
throw new BusinessException(UserErrorCode.USER_NOT_FOUND);
throw new BusinessException(UserErrorCode.USER_NOT_FOUND, "id=10086 不存在");
throw new BusinessException(UserErrorCode.USER_NOT_FOUND, "自定义消息", cause);
```

构造器接受 `ResCode` 而不是裸字符串——强制每个业务异常都有码值。

### 一行抛出

`ResCode` 的默认方法让抛出变得很短：

```java
// 三个写法，效果相同
throw new BusinessException(UserErrorCode.USER_NOT_FOUND);
throw UserErrorCode.USER_NOT_FOUND.ex();
UserErrorCode.USER_NOT_FOUND.thr();

// 带自定义消息
UserErrorCode.USER_NOT_FOUND.thr("id=10086 不存在");
```

`thr()` 的设计目的：让"校验并抛错"能写成一个表达式，不用在 if 块里 `throw`：

```java
User user = userRepo.findById(id);
if (user == null)
    UserErrorCode.USER_NOT_FOUND.thr();
```

---

## 动态错误码：`SimpleResCode`

不是所有错误都能提前定义成枚举。参数校验失败、第三方接口返回的码值，都是运行时才知道：

```java
public record SimpleResCode(String getCode, String getLabel, int getStatus) implements ResCode {
}
```

注意 record 的组件名是 `getCode` / `getLabel` / `getStatus`——直接满足接口的方法签名，不用写 getter。

用法：

```java
throw new BusinessException(
    new SimpleResCode("V0001", "手机号格式不正确", 400));
```

---

## `Result<T>`：统一响应体

```java
public record Result<T>(boolean success, int status, String code, String message, T data)
```

### 工厂方法

```java
Result.ok()                                    // 成功，无数据
Result.ok(data)                                // 成功，带数据
Result.fail(resCode)                           // 失败，码值消息取自 ResCode
Result.fail(resCode, "自定义消息")
Result.fail(status, code, message)             // 完全自定义
```

### 常量

```java
public static final String SUCCESS_CODE    = "0";
public static final String SUCCESS_MESSAGE = "OK";
```

成功码是 `"0"` 而不是 `"200"`——HTTP 状态已经在 `status` 字段里了，`code` 是业务码，两者职责不同。

### JSON 形态

```json
{
  "success": true,
  "status": 200,
  "code": "0",
  "message": "OK",
  "data": { "id": 1, "name": "张三" }
}
```

失败：

```json
{
  "success": false,
  "status": 404,
  "code": "A0201",
  "message": "用户不存在",
  "data": null
}
```

---

## 为什么不带分页字段

早期版本 `Result` 有个 `page` 字段，后来删了。

**分页是业务语义**，不是所有响应的属性。有的接口返回 `List`，有的返回 `Page<List>`，有的返回聚合结果。把 `page` 塞进 `Result` 会导致：

- 单条查询的响应里永远有个 `page: null`
- 前端必须为"带分页"和"不带分页"写两套解析逻辑
- 分页字段的语义模糊（当前页从 0 还是 1 开始？总页数还是总条数？）

**现在的做法**：分页元数据单独定义成 `PageMeta`，由返回类型显式表达：

```java
public record PageMeta(int currentPage, int pageSize, int totalPages, long totalRecords)
```

业务侧自己组合：

```java
record Page<T>(List<T> items, PageMeta meta) { }

@GetMapping("/users")
Page<User> list(@RequestParam int page) { ... }
```

这样"这个接口有没有分页"一眼就能从返回类型看出来。

---

## 异常到响应的映射

`standard4j` **只定义数据结构**，不负责把异常转成 `Result`——那是 Web 框架的活。

`web4j` 提供了默认的异常处理器：

```text
BusinessException → Result.fail(其 ResCode)      HTTP 状态取自 getStatus()
SystemException   → Result.fail(其 ResCode)      通常 500
其它 Throwable    → Result.fail(500, ...)        不泄露内部信息
```

见 [web4j 的 MVC 文档](../../web4j/docs/MVC.md)。

---

## 完整示例

```java
// 1. 定义错误码
public enum OrderErrorCode implements ResCode {
    ORDER_NOT_FOUND("B0101", "订单不存在", 404),
    ORDER_PAID     ("B0102", "订单已支付", 409),
    STOCK_SHORTAGE ("B0103", "库存不足", 409);

    private final String code;
    private final String label;
    private final int status;

    OrderErrorCode(String code, String label, int status) {
        this.code = code; this.label = label; this.status = status;
    }
    @Override public String getCode()   { return code; }
    @Override public String getLabel()  { return label; }
    @Override public int    getStatus() { return status; }
}

// 2. 业务代码里抛
Order order = orderRepo.findById(id);
if (order == null)
    OrderErrorCode.ORDER_NOT_FOUND.thr();

if (order.isPaid())
    OrderErrorCode.ORDER_PAID.thr("订单 " + id + " 已支付，不能重复支付");

// 3. Controller 正常返回，异常由框架统一处理
return Result.ok(orderService.pay(id));
```

前端拿到的永远是 `Result` 结构，无论是成功还是各种失败。

---

## 相关文档

- [CODES.md](CODES.md) — `ResCode` 继承的 `Code` 接口
- [ARCHITECTURE.md](ARCHITECTURE.md) — 包职责
- [DESIGN.md](DESIGN.md) — 为什么删掉分页字段
