# 脱敏规则契约（`sensitive`）

`standard4j` 里这一包**只定义"哪一段要遮"，不负责执行**。真正的脱敏实现、注解、Jackson 集成在 [`sensitive4j`](../../sensitive4j/)。

---

## 核心模型：三段式

一条敏感数据被分成三段：

```text
  sensitiveLeft   ← 左边保留几位
┌──────────────┬────────────────────┬──────────────┐
│   前缀保留    │      敏感段（遮）    │   后缀保留    │
└──────────────┴────────────────────┴──────────────┘
                 sensitiveRight → 右边保留几位
```

以手机号 `13812345678` 为例（规则 `MOBILE`：左 3 右 4）：

```text
138 1234 5678
└┬┘ └──┬──┘ └┬┘
 保留   遮掉   保留
138 **** 5678
```

---

## `MaskRule`

```java
public interface MaskRule extends Code {       // 继承 Code，所以规则本身也是字典项
    int sensitiveLeft();                        // 左边保留几位
    int sensitiveRight();                       // 右边保留几位
    default char maskChar() { return '*'; }     // 掩码字符
    default SensitiveSegment sensitiveSegment(String rawValue) { ... }
    default String maskedValue(String rawValue) { ... }
}
```

**关键设计：`MaskRule` 继承 `Code`。**

所以规则可以像字典一样被声明、序列化、传递：

```java
enum MyMaskRule implements MaskRule {
    PHONE("PHONE", "手机号", 3, 4);
    // 有 getCode() / getLabel()，能存库、能配置化
}
```

业务代码里可以这样用：

```java
@Sensitive(MaskRule.PHONE)              // sensitive4j 的注解
private String mobile;
```

规则的码值存进配置表，改脱敏策略不用改代码。

---

## `SensitiveSegment`

敏感段用**下标区间**表示，而不是"左边的长度 + 右边的长度"：

```java
public record SensitiveSegment(int start, int end) {
    public SensitiveSegment {
        if (start < 0) throw new IllegalArgumentException("敏感段起始下标不能为负数");
        if (end < start) throw new IllegalArgumentException("敏感段结束下标不能小于起始下标");
    }
    public static SensitiveSegment whole(String rawValue) { ... }
}
```

**为什么用区间**：默认规则是"去掉左右两头，遮中间"，但有些数据的敏感部分不在中间。比如银行卡号前面的发卡行标识、邮箱 `@` 前的用户名——用区间能精确表达。

默认实现 `sensitiveSegment(rawValue)` 返回整段：

```java
return SensitiveSegment.whole(rawValue);        // [0, length)
```

子类/枚举可以覆盖来精确指定。

---

## `Masker`：执行 SPI

```java
public interface Masker {
    boolean supports(MaskRule rule);
    String mask(String rawValue, MaskRule rule);
}
```

内置两个：

| 实现 | 行为 |
|---|---|
| `Masker.STANDARD` | 按规则遮，`rule` 为 `null` 时原样返回 |
| `Masker.NONE` | 不遮，原样返回（测试、调试用） |

**为什么是 SPI 而不是静态方法**：脱敏策略可能因租户、环境、角色而不同。管理员看到完整号码、普通用户看到掩码，这类需求需要替换 `Masker` 实现。

---

## `CommonMaskRule`：常用规则

```java
public enum CommonMaskRule implements MaskRule {
    UNKNOWN ("-",        "未知",     0, 0),
    ID_CARD ("ID_CARD",  "身份证号", 6, 4),
    MOBILE  ("MOBILE",   "手机号",   3, 4),
    BANK_CARD("BANK_CARD","银行卡号", 4, 4),
    NAME    ("NAME",     "姓名",     1, 1),
    EMAIL   ("EMAIL",    "邮箱地址", 1, 0),
}
```

效果：

```java
ID_CARD.maskedValue("110101199001011234");    // 110101********1234
MOBILE.maskedValue("13812345678");            // 138****5678
BANK_CARD.maskedValue("6222021234561234");    // 6222********1234
NAME.maskedValue("张三丰");                    // 张*丰
EMAIL.maskedValue("zhangsan@example.com");    // z********n@example.com
```

`EMAIL` 的 `sensitiveRight = 0`——因为邮箱的敏感部分延伸到 `@` 前，右边不保留。实际实现会先定位 `@` 再把前缀遮掉。

---

## `Maskable`：能力接口

```java
public interface Maskable {
    // 标记"这个对象可脱敏"
}
```

配合 `entity` 包的可组合接口使用：

```java
class Employee implements Nameable, Contactable, Certifiable, Maskable {
    // sensitive4j 可以批量处理所有实现 Maskable 的对象
}
```

---

## `IdCardType` 的特殊身份

`human.IdCardType` 同时实现了两个接口：

```java
public enum IdCardType implements Code, MaskRule {
    ID_CARD("01", "居民身份证", 6, 4),
    PASSPORT("02", "护照", 1, 1),
    // ...
}
```

每种证件类型知道自己的敏感段——身份证遮中间 8 位，护照只保留首尾各 1 位（因为护照号本身就很短）。

这样一处定义、两处使用：

```java
// 作为字典
IdCardType type = IdCardType.of("01");

// 作为脱敏规则
type.maskedValue("E12345678");       // E*******8
```

---

## 与 sensitive4j 的分工

| | `standard4j` | `sensitive4j` |
|---|---|---|
| 规则定义 | `MaskRule` 接口 + `CommonMaskRule` 枚举 | — |
| 注解 | — | `@Sensitive`、`@Masked` |
| 执行 | `Masker` SPI 定义 | `SensitiveHandler` 具体实现（8 种类型） |
| Jackson | — | `SensitiveModule` 序列化/反序列化 |
| 加密 | — | `_mask|` 信封、`_st:` 存储加密 |
| 日志 | — | `SensitiveLog` |
| 前端 | — | `sensitive4j-js` |

**分界理由**：`standard4j` 零依赖，不能引入 Jackson；脱敏的执行必然要绑定具体框架（Jackson 注解、Logback converter、MyBatis 拦截器），这些都在 `sensitive4j`。

---

## 相关文档

- [DICTIONARIES.md](DICTIONARIES.md) — `IdCardType` 的标准依据
- [CODES.md](CODES.md) — `MaskRule` 继承的 `Code` 接口
- [sensitive4j 文档](../../sensitive4j/docs/) — 完整实现
